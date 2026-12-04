"""build_kvr_en.py HANDBOOK_PDF OUT_DIR: the English lights, shapes and sound signals at sea, for the English app.

The text is the International Regulations for Preventing Collisions at Sea (COLREGs), Rules 20-37, as the U.S. Coast
Guard's Navigation Rules and Regulations Handbook prints them (navcen.uscg.gov, edition of 27 Oct 2022; a work of the
U.S. Government, public domain), with the handbook's drawings and their captions. Only the International pages are used
(odd pages 41-115; the even pages are the U.S. Inland Rules).

On each page the text blocks come from `mutool draw -F stext`; a gap between two blocks is a drawing, and the block
right after it is its caption. The drawing is cut from the page rendered at 216 dpi. A caption's closing remark on the
U.S. Inland Rules ("Same for Inland.", "Same for Inland except …", "International only.") is left out, as those rules
don't apply here.

Writes OUT_DIR/kvr_en.tsv in kvr.tsv's form (rule / text / pic rows; a pic row: name, caption, "USCG p. N") and
OUT_DIR/kvr_en/<name>.webp. Needs mutool and cwebp.
"""
import os, re, subprocess, sys, tempfile
import xml.etree.ElementTree as ET
from PIL import Image, ImageChops

PDF, OUT = sys.argv[1:3]
from pathlib import Path as _P; sys.path.insert(0, str(_P(__file__).resolve().parents[1])); import provenance  # data/provenance.py
provenance.record('uscg-navigation-rules', PDF)
PICS = os.path.join(OUT, 'kvr_en')
os.makedirs(PICS, exist_ok=True)
DPI = 216
SCALE = DPI / 72
GAP = 50          # pt between two text blocks that only a drawing fills
# page furniture: running heads, part headings, page numbers ("72 COLREGS"), the next part's heading in capitals
SKIP = re.compile(r'^(—INTERNATIONAL—|Lights and Shapes|Sound and Light Signals|PART [A-F]\b.*|\d{1,3}|\d{1,3} COLREGS|[A-Z][A-Z \-—]+)$')
ITEM = re.compile(r'^\((?:[a-z]|[ivx]+)\)')


def blocks(page):
    with tempfile.TemporaryDirectory() as d:
        xml = os.path.join(d, 'p.xml')
        subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', xml, PDF, str(page)], check=True, capture_output=True)
        root = ET.parse(xml).getroot()
    out = []
    for b in root.iter('block'):
        lines = [' '.join(''.join(c.get('c', '') for c in l.iter('char')).split()) for l in b.iter('line')]
        lines = [l for l in lines if l]
        if not lines:
            continue
        x0, y0, x1, y1 = map(float, b.get('bbox').split())
        if SKIP.match(' '.join(lines)):
            continue
        out.append((y0, y1, x0, x1, lines))
    return sorted(out)


def render(page):
    with tempfile.TemporaryDirectory() as d:
        png = os.path.join(d, 'p.png')
        subprocess.run(['mutool', 'draw', '-q', '-r', str(DPI), '-o', png, PDF, str(page)], check=True, capture_output=True)
        return Image.open(png).convert('RGB')


def save(im, top, bottom, name):
    part = im.crop((0, int(top * SCALE), im.width, int(bottom * SCALE)))
    box = ImageChops.difference(part, Image.new('RGB', part.size, 'white')).convert('L').point(lambda v: 255 if v > 20 else 0).getbbox()
    part = part.crop(box)
    if part.height > 480:
        part = part.resize((round(part.width * 480 / part.height), 480), Image.LANCZOS)
    with tempfile.TemporaryDirectory() as d:
        png = os.path.join(d, 'p.png')
        part.save(png)
        subprocess.run(['cwebp', '-quiet', '-q', '88', '-m', '6', png, '-o', os.path.join(PICS, name + '.webp')], check=True)
    return name


def paragraphs(lines):
    """The block's lines as paragraphs: a new one at each "(a)", "(i)"; a line broken in a word joined back."""
    out = []
    for l in lines:
        if not out or ITEM.match(l):
            out.append(l)
        elif out[-1].endswith('-') and l[:1].islower():
            out[-1] = out[-1][:-1] + l
        else:
            out[-1] += ' ' + l
    return out


rules, order = {}, []
rule = None
for page in range(41, 116, 2):
    bs = blocks(page)
    if not bs:
        continue
    im = None
    prev_bottom = None
    k = 0
    while k < len(bs):
        y0, y1, x0, x1, lines = bs[k]
        text = ' '.join(lines)
        head = re.match(r'^Rule (\d+)(—CONTINUED)?$', lines[0])
        if head:
            rule = int(head.group(1))
            if rule not in rules:
                # the title: the heading block's other lines (Rule 31's "Seaplanes"), or the centred blocks under it
                rules[rule] = {'title': lines[1:], 'text': [], 'pics': []}
                order.append(rule)
                # the title: the centred lines under the heading, before the first paragraph
                while k + 1 < len(bs) and not ITEM.match(bs[k + 1][4][0]) and abs((bs[k + 1][2] + bs[k + 1][3]) / 2 - 197) < 15 \
                        and bs[k + 1][0] - bs[k][1] < 8:
                    k += 1
                    rules[rule]['title'].append(' '.join(bs[k][4]))
            prev_bottom = bs[k][1]
            k += 1
            continue
        if rule is None:
            k += 1
            continue
        if prev_bottom is not None and y0 - prev_bottom > GAP and not ITEM.match(lines[0]):
            # a drawing above this block, which is its caption; a caption may go on in the block right under it
            top = y0
            while k + 1 < len(bs) and bs[k + 1][0] - y1 < 6 and not ITEM.match(bs[k + 1][4][0]):
                k += 1
                y1 = bs[k][1]
                text += ' ' + ' '.join(bs[k][4])
            prev_bottom_drawing = prev_bottom
            prev_bottom = y1
            k += 1
            if text.strip() == '[BLANK]':
                continue
            im = im or render(page)
            caption = re.sub(r'\s*(Same for Inland\b.*|International only\.)$', '', text).strip()
            name = save(im, prev_bottom_drawing + 2, top - 2, f'kvr_en_{rule}_{len(rules[rule]["pics"]) + 1}')
            rules[rule]['pics'].append([name, caption, f'USCG p. {page}'])
            continue
        rules[rule]['text'].extend(paragraphs(lines))
        prev_bottom = y1
        k += 1

rows = []
for n in range(20, 38):
    r = rules[n]
    rows.append(['rule', str(n), ' '.join(r['title'])])
    rows.append(['text', str(n), ' / '.join(r['text'])])
    for name, caption, source in r['pics']:
        rows.append(['pic', str(n), name, caption, source])
with open(os.path.join(OUT, 'kvr_en.tsv'), 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(len([n for n in range(20, 38) if n in rules]), 'rules,', sum(len(rules[n]['pics']) for n in range(20, 38)), 'drawings')
