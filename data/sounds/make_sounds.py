"""make_sounds.py IN_DIR OUT_DIR [--synth-only]: the timer's own sounds, as res/raw/*.ogg (needs ffmpeg with libvorbis).

- timer_siren: "WWS Policecarsiren.ogg", the Martinshorn of a police car in Essen (circa 2010), by Work With Sounds /
  Konrad Gutkowski (CC BY 4.0, credited in the app), from Wikimedia Commons
  (upload.wikimedia.org/wikipedia/commons/7/76/WWS_Policecarsiren.ogg) saved in IN_DIR: four of its 1.4638 s
  cycles, cut where the recording repeats itself, so it loops without a jump
- timer_beeps: an alarm clock's beep-beep-beep-beep, synthesised: a hard square-ish tone at 3.2 kHz, where ears
  are most sensitive, in quick bursts
- timer_chime: two soft bell tones (C6 then G6), synthesised, played once between Pomodoro phases
- timer_rooster: "Medium rooster crowing" by alys (pdsounds.org no. 539, public domain), from Wikimedia Commons
  (upload.wikimedia.org/wikipedia/commons/0/0d/Medium_rooster_crowing.ogg) saved in IN_DIR: the crow cut out
  of the hens around it, a pause after it so it loops as crow, wait, crow
"""
import math, re, struct, subprocess, sys, wave

IN, OUT = sys.argv[1], sys.argv[2]
RATE = 44100


def write(name, samples):
    wav = f'{OUT}/{name}.wav'
    with wave.open(wav, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b''.join(struct.pack('<h', int(max(-1, min(1, s)) * 32767)) for s in samples))
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '4', f'{OUT}/{name}.ogg'], check=True)
    subprocess.run(['rm', wav], check=True)


def tone(freq, secs, harmonics, ramp=0.02, gain=0.8):
    n = int(secs * RATE)
    norm = sum(harmonics)
    out = []
    for i in range(n):
        t = i / RATE
        env = min(1, t / ramp, (secs - t) / ramp)
        out.append(gain * env * sum(a * math.sin(2 * math.pi * freq * (k + 1) * t) for k, a in enumerate(harmonics)) / norm)
    return out


def silence(secs):
    return [0.0] * int(secs * RATE)


# odd harmonics: a square wave's edge, as a piezo beeper has
beep = tone(3200, 0.065, [1, 0, 1 / 3, 0, 1 / 5], 0.002, 0.95)
write('timer_beeps', (beep + silence(0.055)) * 4 + silence(0.3))


def bell(freq, secs, gain=0.6):
    """A struck bell: the tone and a few partials, dying away; 5 ms attack so it doesn't click."""
    partials = [(1, 1.0, 2.2), (2.0, 0.35, 3.5), (3.0, 0.15, 5.0)]  # (multiple, level, decay per second)
    out = []
    for i in range(int(secs * RATE)):
        t = i / RATE
        attack = min(1, t / 0.005)
        out.append(gain * attack * sum(a * math.exp(-d * t) * math.sin(2 * math.pi * freq * m * t) for m, a, d in partials) / 1.5)
    return out


# the second tone starts 0.22 s after the first, both ringing out together
first, second = bell(1046.5, 1.6), bell(1568.0, 1.38)
offset = int(0.22 * RATE)
chime = [first[i] + (second[i - offset] if 0 <= i - offset < len(second) else 0) for i in range(len(first))]
write('timer_chime', chime)

if '--synth-only' in sys.argv:
    sys.exit()

# from 1.27 s (56007 samples at 44.1 kHz), four cycles of 64554 samples; the street's rumble filtered out; peaks
# raised to −1 dB (not loudnorm, which pads the end and would break the loop)
start, length = 56007, 4 * 64554
cut = f'aresample=44100,pan=mono|c0=0.5*c0+0.5*c1,highpass=f=200,atrim=start_sample={start}:end_sample={start + length},asetpts=N/SR/TB'
probe = subprocess.run(['ffmpeg', '-i', f'{IN}/WWS_Policecarsiren.ogg', '-af', cut + ',volumedetect', '-f', 'null', '-'],
                       capture_output=True, text=True).stderr
peak = float(re.search(r'max_volume: (-?[\d.]+) dB', probe).group(1))
subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', f'{IN}/WWS_Policecarsiren.ogg', '-af', f'{cut},volume={-1 - peak}dB',
                '-ar', str(RATE), '-c:a', 'libvorbis', '-q:a', '4', f'{OUT}/timer_siren.ogg'], check=True)

# the crow from 2.75 s to 5.45 s, faded in and out, normalised, then 1.5 s of quiet
subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', f'{IN}/Medium_rooster_crowing.ogg', '-af',
                'atrim=2.75:5.45,asetpts=N/SR/TB,afade=t=in:d=0.08,afade=t=out:st=2.45:d=0.25,loudnorm=I=-14:TP=-1,apad=pad_dur=1.5',
                '-ar', str(RATE), '-ac', '1', '-c:a', 'libvorbis', '-q:a', '4', f'{OUT}/timer_rooster.ogg'], check=True)
