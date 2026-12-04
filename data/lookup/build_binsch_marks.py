"""build_binsch_marks.py ANLAGE3_HTML ANLAGE6_HTML IMG_DIR OUT_DIR: the marks of inland vessels and the sound signals,
from the Binnenschifffahrtsstraßen-Ordnung (official work, § 5 UrhG) as gesetze-im-internet.de prints it:

  binschstro_2012/anlage_3.html  Bezeichnung der Fahrzeuge: per Bild its night and day pictures and the paragraphs
  binschstro_2012/anlage_6.html  Schallzeichen: per signal its tones, wording, meaning, who gives it, paragraphs

IMG_DIR holds the pictures both pages show (normengrafiken/*/*.jpg, by file name). Writes into OUT_DIR:

  binsch_marks.tsv   legend|bild  number  night pictures (;)  day pictures (;)  caption lines (" / " between); the
                     legend row's caption is the Anlage's notes on reading the pictures
  binsch_marks/*.webp  each picture as printed, cut to its frame
  binsch_sounds.tsv  section letter, section title, heading, case (Normalfall/Abweichung), tones, wording, meaning,
                     who, paragraphs; first a row "note" with the Vorbemerkung (what short and long tones are)

tones, read from the wording: S a short tone (1 s), L a long one (4 s), V a series of very short tones, B a group of
bell strokes, "*" after them: repeated; empty: no signal ("Kein Zeichen").
"""
import html, os, re, subprocess, sys, tempfile
from PIL import Image, ImageChops

A3, A6, IMG, OUT = sys.argv[1:5]
PICS = os.path.join(OUT, 'binsch_marks')
os.makedirs(PICS, exist_ok=True)


def text(s):
    s = re.sub(r'<br\s*/?>', ' ', s)
    s = re.sub(r'<[^>]+>', ' ', s)
    return ' '.join(html.unescape(s).replace('', ' ').split())


def cells(row):
    return re.findall(r'(?s)<td[^>]*>(.*?)</td>', row)


def pics(s):
    return re.findall(r'normengrafiken/[^/"]+/([^"]+)\.jpg', s)


def save(name):
    """The picture as printed, without the white page around its frame."""
    im = Image.open(os.path.join(IMG, name + '.jpg')).convert('RGB')
    diff = ImageChops.difference(im, Image.new('RGB', im.size, 'white')).convert('L').point(lambda v: 255 if v > 40 else 0)
    box = diff.getbbox()
    if box:
        im = im.crop(box)
    with tempfile.TemporaryDirectory() as d:
        png = os.path.join(d, 'p.png')
        im.save(png)
        subprocess.run(['cwebp', '-quiet', '-q', '88', '-m', '6', png, '-o', os.path.join(PICS, name + '.webp')], check=True)
    return name


# Anlage 3: the legend, then rows "night pictures | number | day pictures" with the caption row(s) after them
t = open(A3, encoding='latin1').read()
plain_page = text(t)
notes = [re.search(r'Die nachstehenden Bilder dienen nur zur Erläuterung\..*?Geltung hat\.', plain_page).group(0),
         re.search(r'Ein Licht, das dem Blick.*?bei Nacht\.', plain_page).group(0)]
t = t[t.index('Zeichenerkl'):]
marks, pending = [], []
legend = pics(t[:t.index('Nachtbezeichnung')])
marks.append(['legend', '', '', ';'.join(save(p) for p in legend), ' / '.join(notes)])
for row in re.findall(r'(?s)<tr[^>]*>(.*?)</tr>', t[t.index('Nachtbezeichnung'):]):
    cs = cells(row)
    plain = [text(c) for c in cs]
    numbers = [p for p in plain if re.fullmatch(r'\d+[a-z]?(/\d+)?', p)]
    if numbers:
        number = numbers[0]
        at = plain.index(number)
        # the table's columns: night before the number, day after it (boards like Bild 60 look alike in both)
        n = [p for c in cs[:at] for p in pics(c)]
        d = [p for c in cs[at + 1:] for p in pics(c)]
        pending.append(['bild', number, ';'.join(save(p) for p in n), ';'.join(save(p) for p in d), ''])
        continue
    caption = ' '.join(p for p in plain if p)
    if caption.startswith('§') and pending:
        for m in pending:
            m[4] = caption
        marks.extend(pending)
        pending = []
    elif caption.startswith('§') and marks:
        # a second paragraph for the same Bild (§ 3.28 and § 3.28a)
        marks[-1][4] += ' / ' + caption
if pending:
    sys.exit('Bild without caption: ' + ', '.join(m[1] for m in pending))
# rows that shared a caption before a second paragraph was added keep it in step
for i in range(len(marks) - 1, 0, -1):
    a, b = marks[i - 1], marks[i]
    if a[0] == b[0] == 'bild' and b[4].startswith(a[4] + ' / '):
        a[4] = b[4]

with open(os.path.join(OUT, 'binsch_marks.tsv'), 'w', encoding='utf-8') as f:
    for m in marks:
        f.write('\t'.join(m) + '\n')


# Anlage 6: sections A.–G., headings inside them, then signal rows: tones' wording and „meaning“, with the rest of the
# wording, who gives it and the paragraphs in the rows after
t = open(A6, encoding='latin1').read()
t = t[t.index('Vorbemerkung'):]
note = re.search(r'Die Schallzeichen, ausgenommen.*?gleicher Dauer ersetzt werden\.', text(t)).group(0)


def tones(wording):
    w = wording.lower()
    if 'kein' in w and 'zeichen' in w:
        return ''
    if 'glockenschl' in w:
        return 'B' + ('*' if 'wiederholt' in w else '')
    if 'sehr kurzer' in w:
        return 'V'
    if 'wiederholte lange' in w:
        return 'L*'
    if 'abwech' in w and 'kurzen' in w and 'langen' in w:
        return 'SL*'
    out = ''
    for n, kind in re.findall(r'(\d+)\s+(lange|kurze)', w):
        out += ('L' if kind == 'lange' else 'S') * int(n)
    if not out:
        sys.exit('tones not read: ' + wording)
    return out + ('*' if 'wiederholt' in w else '')


sounds, letter, title, heading, case = [], '', '', '', ''
for m in re.finditer(r'(?s)<dt><span[^>]*>([A-G])\.</span></dt>\s*<dd[^>]*>\s*<div>\s*<span[^>]*>(.*?)</span>|<tr[^>]*>(.*?)</tr>', t):
    if m.group(1):
        letter, title, heading, case = m.group(1), text(m.group(2)), '', ''
        continue
    plain = [text(c) for c in cells(m.group(3))]
    if not any(plain):
        continue
    meaning = next((p for p in plain if p.startswith('„')), '')
    refs = next((p for p in plain if p.startswith('§')), '')
    words = [p for p in plain if p and not p.startswith('§')]
    if not meaning and refs and re.match(r'[a-z]\) ', heading) and any(re.match(r'\d+ (langer|kurze|Gruppe)', w) for w in words):
        # section G: no meaning in quotes, the heading above says when it is given ("d) Stillliegendes Fahrzeug")
        wording = next(w for w in words if re.match(r'\d+ (langer|kurze|Gruppe)', w))
        sounds.append([letter, title, heading, '', '', wording, '', '', refs])
        continue
    if not meaning:
        if sounds and sounds[-1][0] == letter and (refs or words) and not (len(words) == 1 and plain[0] == words[0] and len(plain) <= 3):
            s = sounds[-1]
            for w in words:
                if w.startswith('des ') or w.startswith('der '):
                    s[7] = w
                else:
                    s[5] = (s[5] + ' ' + w).strip()
            if refs:
                s[8] = (s[8] + ' / ' + refs).strip(' /')
        elif words and words[0] != 'b) (ohne Inhalt)':
            # a heading inside the section ("Vorbeifahrt an Backbord verlangt", "a) Stillliegendes Fahrzeug")
            heading, case = words[0], ''
        continue
    if plain[0].endswith(':'):
        case = plain[0][:-1]
    at = plain.index(meaning)
    wording = ' '.join(p for p in plain[:at] if p and not p.endswith(':') and not re.fullmatch(r'[■▬▪\s]+', p) and not p.startswith('§'))
    sounds.append([letter, title, heading, case, '', wording, meaning.strip('„“'), '', refs])
for s in sounds:
    s[5] = s[5].replace('abwech- selnd', 'abwechselnd').rstrip(',')
    s[4] = tones(s[5])
with open(os.path.join(OUT, 'binsch_sounds.tsv'), 'w', encoding='utf-8') as f:
    f.write('\t'.join(['note', '', '', '', '', note, '', '', '']) + '\n')
    for s in sounds:
        f.write('\t'.join(s) + '\n')
print(len(marks) - 1, 'Bilder,', len(os.listdir(PICS)), 'pictures;', len(sounds), 'sound signals')
