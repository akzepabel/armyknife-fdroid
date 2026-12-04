"""build_binsch_pictures.py SIGNS_TSV OFFICIAL_DIR ELWIS_DIR ELWIS_MAP OUT_TSV OUT_DIR: the signs' pictures, official.

Where the Wasserstraßen- und Schifffahrtsverwaltung offers a sign in print quality (ELWIS, Downloadbereich
Schifffahrtszeichen: www.elwis.de/DE/Service/Downloadbereich/Schifffahrtszeichen/, reuse allowed with www.elwis.de named),
that picture is used: ELWIS_MAP (data/lookup/binsch_elwis.tsv) names it for the regulation's file it replaces, and
ELWIS_DIR holds the downloads under those names (.jpg or .png). The rest, and the variants ELWIS doesn't draw (A.1's
lights and flags, D.1's lights, the pairs of A.10 and D.2), are the regulation's own pictures:

SIGNS_TSV is build_binsch_signs.py's output; its pictures column names the regulation's JPEGs
(gesetze-im-internet.de/binschstro_2012/normengrafiken/bgbl1_2012/<file>.jpg, saved in OFFICIAL_DIR) as
"file=caption", ";" between them. Each is cleaned (the page's frame lines and the "oder"/"a)" text between and beside
the drawings taken out), trimmed to the drawing and saved 256 px high as OUT_DIR/<name>.webp (cwebp).

A picture that shows variants side by side ("A oder B oder C") is cut into one picture per variant where SPLIT names
it; the pictures whose words belong to the sign (B.10's "Schallzeichen", E.23's "Bezugswasserstand", A.11's and E.1's
light panels) are kept whole as printed.

OUT_TSV is the app's binsch_signs.tsv: SIGNS_TSV with its pictures column replaced by "name=caption", ";" between
pictures; a split picture's caption goes on its first part.
"""
import os, re, subprocess, sys, tempfile
from PIL import Image, ImageFilter

SIGNS, OFFICIAL, ELWIS, ELWIS_MAP, OUT_TSV, OUT_DIR = sys.argv[1:7]
os.makedirs(OUT_DIR, exist_ok=True)
Image.MAX_IMAGE_PIXELS = None  # ELWIS's downloads are print size (8000 px and more)
HEIGHT = 360
FROM_ELWIS = {f: name for _, f, name in (l.rstrip('\n').split('\t') for l in open(ELWIS_MAP, encoding='utf-8') if not l.startswith('id\t'))}
INK = 40  # how far below white a pixel must be to count as drawing
# variants side by side, cut apart: file -> number of parts expected
SPLIT = {'j0001_0324_ab1': 3, 'j0001_0325_ab1': 2, 'j0001_0335_ab1': 2, 'j0001_0370_ab1': 2,
         'j0001_0371_ab1': 2, 'j0001_0372_ab1': 2}
# words that are part of the sign: nothing is dropped
WHOLE = {'j0001_0337_ab1', 'j0001_0359_ab1', 'j0001_0376_ab1', 'j0001_0420_ab1', 'j0001_0421_ab1'}
# a panel inside the page's frame (E.10's "a)" and "b)"): cut to the coloured sign and its rim
NESTED = {'j0001_0405_ab1', 'j0001_0406_ab1'}


def asset_name(id_, n):
    return re.sub(r'[^a-z0-9]+', '_', id_.lower()).strip('_') + (f'_{n}' if n else '')


def clean(im):
    """The picture with its frame (grey or black lines along the edges) painted white."""
    w, h = im.size
    px = im.load()
    line = lambda p: max(p) < 200 and max(p) - min(p) < 40
    for y in [*range(min(14, h)), *range(max(0, h - 14), h)]:
        if sum(line(px[x, y]) for x in range(w)) > 0.5 * w:
            for x in range(w):
                px[x, y] = (255, 255, 255)
    for x in [*range(min(20, w)), *range(max(0, w - 20), w)]:
        if sum(line(px[x, y]) for y in range(h)) > 0.5 * h:
            for y in range(h):
                px[x, y] = (255, 255, 255)
    return im


def ink(im):
    return im.convert('L').point(lambda v: 255 if v < 255 - INK else 0)


def runs(flags, gap):
    """Index ranges where flags is set, joined across gaps shorter than gap."""
    out, start, last = [], None, None
    for i, f in enumerate(flags):
        if f:
            if start is None:
                start = i
            elif i - last > gap:
                out.append((start, last + 1))
                start = i
            last = i
    if start is not None:
        out.append((start, last + 1))
    return out


def pieces(im, axis):
    """The drawing's pieces along axis (0: side by side, 1: one above another) with text-sized ones left out."""
    g = ink(im).load()
    w, h = im.size
    if axis == 0:
        spans = runs([any(g[x, y] for y in range(h)) for x in range(w)], 3)
        boxes = [(a, 0, b, h) for a, b in spans]
    else:
        spans = runs([any(g[x, y] for x in range(w)) for y in range(h)], 3)
        boxes = [(0, a, w, b) for a, b in spans]
    out = []
    for b in boxes:
        p = im.crop(b)
        bb = ink(p).getbbox()
        if not bb:
            continue
        size = (bb[3] - bb[1]) / h if axis == 0 else (bb[2] - bb[0]) / w
        if size >= 0.45:
            out.append((b[0] + bb[0], b[1] + bb[1], b[0] + bb[2], b[1] + bb[3]))
    return out


def union(boxes):
    return (min(b[0] for b in boxes), min(b[1] for b in boxes), max(b[2] for b in boxes), max(b[3] for b in boxes))


def from_elwis(name):
    """ELWIS's picture of the sign, without the white around it."""
    path = next(os.path.join(ELWIS, name + e) for e in ('.png', '.jpg') if os.path.exists(os.path.join(ELWIS, name + e)))
    im = Image.open(path).convert('RGB')
    im.thumbnail((1200, 1200), Image.LANCZOS)
    return im.crop(ink(im).getbbox())


def drawings(file):
    if file in FROM_ELWIS and file not in SPLIT:
        return [from_elwis(FROM_ELWIS[file])]
    if file in FROM_ELWIS:
        # ELWIS draws the board; the variants beside it (A.9's lights) stay the regulation's
        return [from_elwis(FROM_ELWIS[file])] + regulation(file)[1:]
    return regulation(file)


def regulation(file):
    im = clean(Image.open(os.path.join(OFFICIAL, file + '.jpg')).convert('RGB'))
    im = im.crop(ink(im).getbbox())
    if file in NESTED:
        colour = im.convert('HSV').getchannel('S').point(lambda v: 255 if v > 100 else 0).filter(ImageFilter.MinFilter(5)).getbbox()
        rim = round(0.06 * (colour[3] - colour[1]))
        box = (colour[0] - rim, colour[1] - rim, colour[2] + rim, colour[3] + rim)
        im = im.crop(box)
        im = im.crop(ink(im).getbbox())
    if file in WHOLE:
        return [im]
    cols = pieces(im, 0)
    if file in SPLIT:
        if len(cols) != SPLIT[file]:
            sys.exit(f'{file}: {len(cols)} parts, expected {SPLIT[file]}')
        return [im.crop(b) for b in cols]
    im = im.crop(union(cols))
    return [im.crop(union(pieces(im, 1)))]


def webp(im, out):
    im = im.resize((max(1, round(im.width * HEIGHT / im.height)), HEIGHT), Image.LANCZOS)
    with tempfile.TemporaryDirectory() as d:
        png = os.path.join(d, 'p.png')
        im.save(png)
        subprocess.run(['cwebp', '-quiet', '-q', '90', '-m', '6', png, '-o', out], check=True)


rows, count = [], 0
for line in open(SIGNS, encoding='utf-8'):
    r = line.rstrip('\n').split('\t')
    out = []
    for p in r[5].split(';'):
        file, _, caption = p.partition('=')
        for k, im in enumerate(drawings(file)):
            name = asset_name(r[0], len(out))
            webp(im, os.path.join(OUT_DIR, name + '.webp'))
            out.append(f'{name}={caption if k == 0 else ""}')
            count += 1
    r[5] = ';'.join(out)
    rows.append(r)
with open(OUT_TSV, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(len(rows), 'signs,', count, 'pictures')
