"""build_kvr.py RULES_DIR SBF_HTML SKS_HTML IMG_DIR OUT_DIR [KVR_EN_TSV]: lights, shapes and sound signals at sea.

The wording is the Kollisionsverhütungsregeln (KVR), Rules 20-37, as gesetze-im-internet.de prints them
(seestro_1972/regel_NN.html, saved in RULES_DIR; official work, § 5 UrhG). The KVR has no pictures; those come from the
official question catalogues for the recreational licences on ELWIS (open data, www.elwis.de named), each with the
catalogue's own answer:

  SBF_HTML  Fragenkatalog See, Spezifische Fragen See: the first of the four answers is the right one
  SKS_HTML  Fragenkatalog SKS, Schifffahrtsrecht: the first line of the model answer

data/lookup/kvr_pictures.tsv (rule, catalogue, question) puts a question's picture under its rule; IMG_DIR holds the
catalogues' pictures under their file names. Writes OUT_DIR/kvr.tsv, one row per piece in order:

  rule  23  Maschinenfahrzeuge in Fahrt
  text  23  a) Ein Maschinenfahrzeug in Fahrt muß führen / i) ein Topplicht vorn; / …
  pic   23  kvr_sbf_91  Maschinenfahrzeug in Fahrt von weniger als 50 m Länge.  (SBF See 91)

and OUT_DIR/kvr/<name>.webp (lossless).

KVR_EN_TSV (build_kvr_en.py's kvr_en.tsv) adds after them the U.S. Coast Guard's drawings (public domain) for the same
rule, with the German caption from data/lookup/kvr_en_de.tsv (translated from the handbook's English caption, marked
"(übersetzt)"); their asset is "kvr_en/<name>", the English app's picture.
"""
import html, os, re, subprocess, sys, tempfile
from PIL import Image

RULES, SBF, SKS, IMG, OUT = sys.argv[1:6]
KVR_EN = sys.argv[6] if len(sys.argv) > 6 else None
MAP = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'kvr_pictures.tsv')
PICS = os.path.join(OUT, 'kvr')
os.makedirs(PICS, exist_ok=True)


def lines_of(t, start=None):
    t = re.sub(r'(?s)<(script|style).*?</\1>', '', t)
    t = re.sub(r'<img[^>]*src="([^"]+)"[^>]*>', lambda m: '\n[IMG ' + m.group(1).split('/')[-1].split('?')[0] + ']\n', t)
    t = re.sub(r'<br\s*/?>', '\n', t)
    t = re.sub(r'</(p|li|div|dd|dt|h\d|tr)>', '\n', t)
    t = html.unescape(re.sub(r'<[^>]+>', ' ', t))
    return [' '.join(l.split()) for l in t.split('\n') if l.strip()]


def rule(n):
    """Rule n's title and its paragraphs, an item's "i)" joined to its words."""
    lines = lines_of(open(os.path.join(RULES, f'regel_{n}.html'), encoding='latin1').read())
    head = next(i for i, l in enumerate(lines) if re.search(rf'\bRegel {n} \S', l) and 'KVR - Einzelnorm' not in l)
    title = re.search(rf'Regel {n} (.*)', lines[head]).group(1)
    body = []
    for l in lines[head + 1:]:
        if l.startswith('zum Seitenanfang'):
            break
        if body and re.fullmatch(r'[ivx]+\)|-', body[-1]):
            body[-1] += ' ' + l
        else:
            body.append(l)
    return title, body


def sbf_answers(path):
    """SBF See: question number → (pictures, first answer)."""
    lines = lines_of(open(path, encoding='utf-8').read())
    out, n, imgs, answers = {}, None, [], []
    for l in lines + ['999. Ende der Liste?']:
        m = re.match(r'^(\d+)\.\s+\S.{8,}', l)
        if m:
            if n is not None:
                out[n] = (imgs, answers[0] if answers else '')
            n, imgs, answers = int(m.group(1)), [], []
        elif n is not None:
            if l.startswith('[IMG'):
                imgs.append(l[5:-1])
            else:
                answers.append(l)
    return out


def sks_answers(path):
    """SKS: question number → (pictures, first line of the answer after the question)."""
    lines = lines_of(open(path, encoding='utf-8').read())
    out, n, block = {}, None, []

    def done():
        imgs = [l[5:-1] for l in block if l.startswith('[IMG')]
        asked = max((i for i, l in enumerate(block) if '?' in l), default=-1)
        answer = next((l for l in block[asked + 1:] if not l.startswith('[IMG')), '')
        out[n] = (imgs, answer)

    for l in lines + ['Nummer 999:']:
        m = re.match(r'^Nummer (\d+):', l)
        if m:
            if n is not None:
                done()
            n, block = int(m.group(1)), []
        elif n is not None:
            block.append(l)
    return out


def save(file, name):
    # through RGBA onto white: some GIFs have a transparent colour, which a straight RGB conversion scrambles
    rgba = Image.open(os.path.join(IMG, file)).convert('RGBA')
    im = Image.new('RGB', rgba.size, 'white')
    im.paste(rgba, mask=rgba.getchannel('A'))
    with tempfile.TemporaryDirectory() as d:
        png = os.path.join(d, 'p.png')
        im.save(png)
        subprocess.run(['cwebp', '-quiet', '-lossless', '-m', '6', png, '-o', os.path.join(PICS, name + '.webp')], check=True)
    return name


catalogue = {'sbf': sbf_answers(SBF), 'sks': sks_answers(SKS)}
label = {'sbf': 'SBF See', 'sks': 'SKS'}
pictures = {}
for l in open(MAP, encoding='utf-8'):
    if l.startswith('rule\t') or not l.strip():
        continue
    r, cat, q = l.rstrip('\n').split('\t')
    imgs, answer = catalogue[cat][int(q)]
    # the first picture is the vessel (SKS 21 shows its fog signal after it)
    if not imgs or not answer:
        sys.exit(f'{cat} {q}: no picture or answer')
    pictures.setdefault(int(r), []).append([save(imgs[0], f'kvr_{cat}_{q}'), answer, f'{label[cat]} {q}'])

if KVR_EN:
    here = os.path.dirname(os.path.abspath(__file__))
    german = {l.split('\t')[0]: l.rstrip('\n').split('\t')[1] for l in open(os.path.join(here, 'kvr_en_de.tsv'), encoding='utf-8')
              if l.strip() and not l.startswith('asset\t')}
    for l in open(KVR_EN, encoding='utf-8'):
        r = l.rstrip('\n').split('\t')
        if r[0] != 'pic':
            continue
        if r[2] not in german:
            sys.exit(f'{r[2]}: no German caption in kvr_en_de.tsv')
        page = r[4].replace('USCG p.', 'USCG S.')
        pictures.setdefault(int(r[1]), []).append([f'kvr_en/{r[2]}', german[r[2]] + ' (übersetzt)', page])

rows = []
for n in range(20, 38):
    title, body = rule(n)
    rows.append(['rule', str(n), title])
    rows.append(['text', str(n), ' / '.join(body)])
    for name, answer, source in pictures.get(n, []):
        rows.append(['pic', str(n), name, answer, source])
with open(os.path.join(OUT, 'kvr.tsv'), 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(18, 'rules,', sum(len(v) for v in pictures.values()), 'pictures')
