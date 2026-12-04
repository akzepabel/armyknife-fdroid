"""build_see_signs.py ANLAGE_I_HTML IMG_DIR OUT_DIR: the sea signs, buoys and sound signals of the
Seeschifffahrtsstraßen-Ordnung, Anlage I, as ELWIS prints them (Wasserstraßen- und Schifffahrtsverwaltung des Bundes;
open data: reuse allowed, content unchanged, www.elwis.de named):

  www.elwis.de/DE/Schifffahrtsrecht/Seeschifffahrtsrecht/SeeSchStrO/Anlagen/Anlage-I/Anlage-I-node

IMG_DIR holds the page's pictures under their file names (Gebotszeichen-A01a.gif …). Writes OUT_DIR/see_signs.tsv,
one row per piece in the page's order:

  group  A  Gebots- und Verbotszeichen
  sign   A.1  Überholverbot
  text   A.1  für alle Fahrzeuge / rechteckige weiße Tafel … (" / " where the page breaks the line)
  pic    A.1  see_gebotszeichen_a01a

and OUT_DIR/see_signs/<name>.webp, each picture as printed (lossless).
"""
import html, os, re, subprocess, sys, tempfile
from PIL import Image

SRC, IMG, OUT = sys.argv[1:4]
PICS = os.path.join(OUT, 'see_signs')
os.makedirs(PICS, exist_ok=True)

t = open(SRC, encoding='utf-8').read()
t = t[t.index('id="content"'):]
t = t[:t.index('id="navFunctionsWrapper"')] if 'id="navFunctionsWrapper"' in t else t
t = re.sub(r'(?s)<(script|style).*?</\1>', '', t)
t = re.sub(r'(?s)<h3[^>]*>(.*?)</h3>', lambda m: '\n\x01G' + m.group(1) + '\n', t)
t = re.sub(r'(?s)<h4[^>]*>(.*?)</h4>', lambda m: '\n\x01S' + m.group(1) + '\n', t)
t = re.sub(r'<img[^>]*src="[^"]*/Anlage-I/([^"?/]+)\?[^"]*"[^>]*>', lambda m: '\n\x01P' + m.group(1) + '\n', t)
t = re.sub(r'<li[^>]*>', '\n\x01L\n', t)  # each variant (a), b) …) starts its own text
t = re.sub(r'<br\s*/?>', ' / ', t)
t = re.sub(r'</(p|li|div|h\d)>', '\n', t)
t = html.unescape(re.sub(r'<[^>]+>', ' ', t))


def save(name):
    out = 'see_' + re.sub(r'[^a-z0-9]+', '_', os.path.splitext(name)[0].lower()).strip('_')
    im = Image.open(os.path.join(IMG, name)).convert('RGB')
    with tempfile.TemporaryDirectory() as d:
        png = os.path.join(d, 'p.png')
        im.save(png)
        subprocess.run(['cwebp', '-quiet', '-lossless', '-m', '6', png, '-o', os.path.join(PICS, out + '.webp')], check=True)
    return out


rows, code, text = [], '', []


def fields(lines):
    """The page's lines with each label joined to its value ("Farbe:" + "grün" → "Farbe: grün")."""
    # " / " is a line break on the page; several in a row are one ("und/oder" has no spaces and stays)
    parts = [p.strip() for p in re.split(r'(?:\s/)+\s', ' ' + ' / '.join(lines) + ' ') if p.strip(' /')]
    out = []
    for p in parts:
        if out and out[-1].endswith(':') and not p.endswith(':'):
            out[-1] += ' ' + p
        else:
            out.append(p)
    return out


def flush():
    if text and code:
        rows.append(['text', code, ' / '.join(fields(text))])
    text.clear()


for line in t.split('\n'):
    line = ' '.join(line.split()).strip(' /')
    if line.startswith('Stand:'):
        break  # the page's footer
    if not line or line in ('Zum Seitenanfang', 'Vorbemerkung'):
        continue
    if line == '\x01L':
        flush()
        continue
    if line.startswith('\x01G'):
        flush()
        m = re.match(r'([A-C])[.:]\s*(.*)', line[2:].strip())
        if m:
            rows.append(['group', m.group(1), m.group(2)])
        continue
    if line.startswith('\x01S'):
        flush()
        m = re.match(r'([A-C]\.\d+)\s+(.*)', line[2:].strip())
        code = m.group(1)
        rows.append(['sign', code, m.group(2)])
        continue
    if line.startswith('\x01P'):
        flush()
        if code:
            rows.append(['pic', code, save(line[2:].strip())])
        continue
    if line.startswith('Abschnitt '):
        continue
    if code:
        text.append(line)
flush()

with open(os.path.join(OUT, 'see_signs.tsv'), 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(sum(r[0] == 'sign' for r in rows), 'signs,', sum(r[0] == 'pic' for r in rows), 'pictures,',
      sum(r[0] == 'group' for r in rows), 'groups')
