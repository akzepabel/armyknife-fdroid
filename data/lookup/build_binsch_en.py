"""build_binsch_en.py: the English app's inland waterway signs, vessel marks and sound signals, from the German ones.

The English app shows the same regulation as the German one, the Binnenschifffahrtsstraßen-Ordnung (Anlage 7 signs,
Anlage 3 vessel marks, Anlage 6 sound signals), with the same codes, numbers and pictures, in our own English: the
German wording is an official work (§ 5 UrhG), our translation of it is ours. It reads the app's German tables

  app/src/main/assets/lookup/binsch_signs.tsv, binsch_marks.tsv, binsch_sounds.tsv

and writes binsch_signs_en.tsv, binsch_marks_en.tsv and binsch_sounds_en.tsv next to them, the same rows with every
German text replaced by its English from data/lookup/binsch_en.tsv (de, en; one row per distinct German text). A German
text without a row there, or a row no German text uses any more, stops the build: after a rebuild of the German
tables, translate what changed in binsch_en.tsv. The paragraphs ("§ 6.04 Nummer 4 Buchstabe a") are translated by
rule ("§ 6.04 no. 4 (a)").

Eleven pictures have German words drawn in; the English rows name copies with English words instead, written here:
A.11, B.10 and E.1 (lookup/binsch/en_*.webp: the German words painted out, the English set in their place) and the
eight symbols of Anlage 3's key (lookup/binsch_marks/en_*.webp: the symbol with its English name below). All eleven
are the regulation's own pictures, none from ELWIS (whose terms ask for them unchanged).

Usage: python3 -I data/lookup/build_binsch_en.py   (from the repo root; Pillow and the Liberation fonts)
"""
import os, re, sys
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
LOOKUP = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'lookup')
TABLE = os.path.join(ROOT, 'data', 'lookup', 'binsch_en.tsv')
FONTS = '/usr/share/fonts/truetype/liberation'
INK = (35, 35, 35)


def read(name):
    with open(os.path.join(LOOKUP, name), encoding='utf-8') as f:
        return [l.rstrip('\n').split('\t') for l in f if l.strip()]


def write(name, rows):
    with open(os.path.join(LOOKUP, name), 'w', encoding='utf-8') as f:
        f.writelines('\t'.join(r) + '\n' for r in rows)


table = {}
for de, en in (l.rstrip('\n').split('\t') for l in list(open(TABLE, encoding='utf-8'))[1:] if l.strip()):
    assert de not in table, f'binsch_en.tsv: {de!r} twice'
    table[de] = en
used, missing = set(), []


def en(s):
    s = s.strip()
    if not s:
        return s
    if s not in table:
        missing.append(s)
        return s
    used.add(s)
    return table[s]


REFS = [(r'Dreifachbuchstabe (\w+)', r'(\1)'), (r'Doppelbuchstabe (\w+)', r'(\1)'), (r'Buchstabe (\w+)', r'(\1)'),
        (r'Nummer', 'no.'), (r'Satz', 'sentence'), (r'jeweils in Verbindung mit', 'each with'),
        (r'auch in Verbindung mit', 'also with'), (r'in Verbindung mit', 'with'), (r'\bund\b', 'and'), (r'\bbis\b', 'to')]


def refs(s):
    for a, b in REFS:
        s = re.sub(a, b, s)
    left = set(re.findall(r'[A-Za-zÄÖÜäöüß]{2,}', s)) - {'no', 'sentence', 'and', 'also', 'with', 'each', 'to'}
    assert not left or all(re.fullmatch(r'[a-z]{2,3}', w) for w in left), f'untranslated paragraph words {left} in {s!r}'
    return s


# ---- pictures with German words --------------------------------------------------------------------------------

def font(name, size):
    return ImageFont.truetype(os.path.join(FONTS, name), size)


def fitted(name, height):
    """The font size whose "d" (ascender to baseline) is [height] px high, as the German word's ink is."""
    size = height
    while size > 4 and font(name, size).getbbox('d')[3] - font(name, size).getbbox('d')[1] > height:
        size -= 1
    while font(name, size + 1).getbbox('d')[3] - font(name, size + 1).getbbox('d')[1] <= height:
        size += 1
    return font(name, size)


def ink_box(im, box):
    """The dark pixels' bounds inside box (x, y, w, h): the German word as printed."""
    x, y, w, h = box
    g = im.convert('L').crop((x, y, x + w, y + h))
    px = g.load()
    pts = [(i, j) for i in range(w) for j in range(h) if px[i, j] < 140]
    assert pts, f'no word in {box}'
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    return x + min(xs), y + min(ys), x + max(xs) + 1, y + max(ys) + 1


def replace_words(src, out, face, words):
    """Paints out each German word (its box) and sets the English in its place: same height, left or centred."""
    im = Image.open(os.path.join(LOOKUP, src)).convert('RGB')
    d = ImageDraw.Draw(im)
    for box, text, align in words:
        x0, y0, x1, y1 = ink_box(im, box)
        f = fitted(face, y1 - y0)
        d.rectangle((x0 - 2, y0 - 2, x1 + 2, y1 + 2), fill='white')
        l, t, r, b = d.textbbox((0, 0), text, font=f)
        # the English word's "d"-height sits where the German word's top was
        top = y0 - (f.getbbox('d')[1])
        x = x0 - l if align == 'left' else (x0 + x1) // 2 - (r - l) // 2 - l
        assert align == 'center' or x + r <= im.width, f'{text!r} runs off {src}'
        d.text((x, top), text, font=f, fill=INK)
    im.save(os.path.join(LOOKUP, out), 'WEBP', quality=90, method=6)


def relabel_symbol(src, out, lines):
    """Anlage 3's key: the symbol (down to the first white rows under it) with its English name below, centred."""
    im = Image.open(os.path.join(LOOKUP, src)).convert('RGB')
    g = im.convert('L')
    px = g.load()
    blank = [all(px[x, y] > 200 for x in range(im.width)) for y in range(im.height)]
    end = next(y for y in range(1, im.height) if blank[y] and not blank[y - 1])
    label_top = next(y for y in range(end, im.height) if not blank[y])
    symbol = im.crop((0, 0, im.width, end))
    f = font('LiberationSans-Regular.ttf', 18)  # the key's words: 13 px capitals
    gap, lead = label_top - end, 20
    widths = [f.getbbox(t)[2] - f.getbbox(t)[0] for t in lines]
    w = max(im.width, max(widths) + 2)
    h = end + gap + lead * len(lines)
    new = Image.new('RGB', (w, h), 'white')
    new.paste(symbol, ((w - im.width) // 2, 0))
    d = ImageDraw.Draw(new)
    for i, (t, tw) in enumerate(zip(lines, widths)):
        d.text(((w - tw) // 2 - f.getbbox(t)[0], end + gap + i * lead - f.getbbox('L')[1]), t, font=f, fill=INK)
    new.save(os.path.join(LOOKUP, out), 'WEBP', lossless=True, method=6)


SIGN_WORDS = {  # picture → its German words (box x, y, w, h around each) and the English for them
    'a_11': ('LiberationSans-Regular.ttf', [((0, 44, 312, 24), 'This red light is off.', 'left'),
                                             ((386, 75, 54, 25), 'or', 'center'),
                                             ((386, 186, 54, 25), 'or', 'center')]),
    'b_10': ('LiberationSerif-Regular.ttf', [((0, 0, 220, 30), 'Sound signal:', 'left'),
                                              ((5, 255, 206, 32), 'Light signal:', 'left')]),
    'e_1': ('LiberationSans-Regular.ttf', [((224, 161, 63, 30), 'or', 'center'),
                                            ((86, 265, 63, 28), 'or', 'center'),
                                            ((323, 265, 62, 28), 'or', 'center')]),
}
KEY_WORDS = {  # Anlage 3's key: symbol → its English name, by line
    'j0001_0204_ab1': ['Light', 'visible from', 'all sides'],
    'j0001_0205_ab1': ['Light', 'visible over a limited', 'arc of the horizon'],
    'j0001_0206_ab1': ['Scintillating', 'light'],
    'j0001_0207_ab1': ['Flag or board'],
    'j0001_0208_ab1': ['Ball'],
    'j0001_0209_ab1': ['Cylinder'],
    'j0001_0210_ab1': ['Cone'],
    'j0001_0211_ab1': ['Double cone'],
}
for name, (face, words) in SIGN_WORDS.items():
    replace_words(f'binsch/{name}.webp', f'binsch/en_{name}.webp', face, words)
for name, lines in KEY_WORDS.items():
    relabel_symbol(f'binsch_marks/{name}.webp', f'binsch_marks/en_{name}.webp', lines)

# ---- the tables ------------------------------------------------------------------------------------------------

signs = []
for f in read('binsch_signs.tsv'):
    f += [''] * (6 - len(f))
    pics = []
    for p in filter(None, f[5].split(';')):
        asset, _, caption = p.partition('=')
        pics.append(('en_' + asset if asset in SIGN_WORDS else asset) + '=' + en(caption))
    signs.append([f[0], f[1], f[2], en(f[3]), refs(f[4]), ';'.join(pics)])
assert {a for a in SIGN_WORDS} <= {p.split('=')[0] for r in read('binsch_signs.tsv') for p in r[5].split(';')}

marks = []
for f in read('binsch_marks.tsv'):
    f += [''] * (5 - len(f))
    if f[0] == 'legend':
        legend = f[3].split(';')
        assert legend == list(KEY_WORDS), f'the key changed: {legend}'
        marks.append([f[0], f[1], f[2], ';'.join('en_' + p for p in legend), ' / '.join(en(n) for n in f[4].split(' / '))])
    else:
        marks.append([f[0], f[1], f[2], f[3], en(f[4])])

sounds = []
for f in read('binsch_sounds.tsv'):
    f += [''] * (9 - len(f))
    if f[0] == 'note':
        sounds.append(f[:5] + [en(f[5])] + f[6:9])
    else:
        sounds.append([f[0], en(f[1]), en(f[2]), en(f[3]), f[4], en(f[5]), en(f[6]), en(f[7]), refs(f[8])])

stale = sorted(set(table) - used)
if missing or stale:
    for s in dict.fromkeys(missing):
        print('untranslated:', s, file=sys.stderr)
    for s in stale:
        print('no longer used:', s, file=sys.stderr)
    sys.exit('build_binsch_en.py: update data/lookup/binsch_en.tsv')

write('binsch_signs_en.tsv', signs)
write('binsch_marks_en.tsv', marks)
write('binsch_sounds_en.tsv', sounds)
print(f'{len(signs)} signs, {len(marks) - 1} figures, {len(sounds) - 1} sound signals, '
      f'{len(SIGN_WORDS) + len(KEY_WORDS)} pictures in English')
