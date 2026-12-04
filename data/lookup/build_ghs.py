"""build_ghs.py clp_en.html clp_de.html hp.wiki ghs.tsv: the hazard (H, EUH) and precautionary (P) statements on chemical labels, code, English,
German, as the EU's CLP regulation (No 1272/2008, Annexes III and IV) words them.

clp.html: the regulation's consolidated text as XHTML from the EU Publications Office. Find the current consolidated
version with the SPARQL endpoint (publications.europa.eu/webapi/rdf/sparql): works with cdm:resource_legal_id_celex
"02008R1272-YYYYMMDD", then its English xhtml manifestation's DOC_1 (…/resource/cellar/<id>.<expr>.03/DOC_1). Each
statement there is a table: its code, then one row per EU language; the few without one (P503) are taken from the
first table of the English and the German version (clp_de.html, the German manifestation's DOC_1); the codes for
one route or one effect (H350i, H360F … H361fd) from Annex VI's table of them.

A fourth column, the pictograms an H statement usually comes with (GHS01 … GHS09), from German Wikipedia "H- und
P-Sätze" (hp.wiki, `action=raw`); the regulation sets them by hazard category, so these are the usual ones. Reuse of EU legal texts: Commission Decision
2011/833/EU (source credited in the app).
"""
import html, re, sys



def annexes(path, first, last):
    text = open(path, encoding='utf-8').read()
    return text[text.index(first):text.index(last)]


body = annexes(sys.argv[1], 'ANNEX III</p>', 'ANNEX V</p>')


def cell_text(c):
    c = re.sub(r'<img[^>]*>', '', c)
    c = re.sub(r'<[^>]+>', ' ', c)
    return re.sub(r'\s+', ' ', html.unescape(c)).strip()


CODE = re.compile(r'^((?:EU)?[HP]\d{3}[A-Za-z]{0,2}(?:\s*\+\s*(?:EU)?[HP]\d{3}[A-Za-z]{0,2})*)$')
out, seen = [], set()
for table in re.findall(r'<table\b.*?</table>', body, flags=re.S):
    rows = [[cell_text(c) for c in re.findall(r'<td\b[^>]*>(.*?)</td>', r, flags=re.S)] for r in re.findall(r'<tr\b.*?</tr>', table, flags=re.S)]
    code, texts = None, {}
    for r in rows:
        r = [c for c in r if c and not re.fullmatch(r'▼\w+|►\w+|◄', c)]
        if not r:
            continue
        m = CODE.match(r[0].replace(' ', '').replace('+', ' + '))
        if m and len(r) <= 3:
            if code and texts:
                break
            code = re.sub(r'\s*\+\s*', ' + ', r[0].strip()).replace('EUH ', 'EUH')
            continue
        if code and len(r) >= 2 and r[0] in ('EN', 'DE'):
            texts[r[0]] = re.sub(r'\s*[▼►◄]\w*\s*', ' ', ' '.join(r[1:])).strip()
    if code and 'EN' in texts and 'DE' in texts and code not in seen:
        seen.add(code)
        out.append((code, texts['EN'], texts['DE']))



def first_table(body):
    """Code → statement from the tables listing each statement with its hazard classes (code, statement, …)."""
    found = {}
    for r in re.findall(r'<tr\b.*?</tr>', body, flags=re.S):
        cells = [cell_text(c) for c in re.findall(r'<td\b[^>]*>(.*?)</td>', r, flags=re.S)]
        cells = [c for c in cells if c and not re.fullmatch(r'▼\w+|►\w+|◄', c)]
        if len(cells) >= 3 and CODE.match(cells[0].replace(' ', '')) and cells[1] not in ('EN', 'DE'):
            found.setdefault(re.sub(r'\s*\+\s*', ' + ', cells[0]).replace('EUH ', 'EUH'), cells[1])
    return found


en_first = first_table(body)
de_first = first_table(annexes(sys.argv[2], 'ANHANG III</p>', 'ANHANG V</p>'))
for code, en in en_first.items():
    if code not in seen and code in de_first:
        print('  from the first table:', code)
        seen.add(code)
        out.append((code, en, de_first[code]))
# H350i, H360F, H361fd …: one route of exposure, one effect, in Annex VI
def sub_codes(path, annex):
    text = open(path, encoding='utf-8').read()
    seg = text[text.index(annex):][:600000]
    found = {}
    for r in re.findall(r'<tr\b.*?</tr>', seg, flags=re.S):
        cells = [c for c in (cell_text(c) for c in re.findall(r'<td\b[^>]*>(.*?)</td>', r, flags=re.S)) if c]
        if len(cells) >= 2 and re.fullmatch(r'H3[3-7]\d[A-Za-z]+', cells[0]):
            found.setdefault(cells[0], cells[1])
    return found


de_sub = sub_codes(sys.argv[2], 'ANHANG VI</p>')
for code, en in sub_codes(sys.argv[1], 'ANNEX VI</p>').items():
    if code not in seen and code in de_sub:
        seen.add(code)
        out.append((code, en, de_sub[code]))
out.sort(key=lambda r: (re.match(r'EUH|H|P', r[0]).group(0) == 'P', re.sub(r'^EU', '', r[0])))



def tidy(t):
    """The notes for label makers ("<state route of exposure …>") in square brackets; stray spaces out."""
    t = re.sub(r'\s*<\s*([^>]*?)\s*>\s*', r' [\1] ', t)
    t = re.sub(r'/\s+', '/', t)
    t = re.sub(r'\s+([.,;:])', r'\1', t)
    return re.sub(r'\s+', ' ', t).strip()


# the usual pictograms, by H number ("H360FD" and "H300 + H310" by their first three digits)
ICON = {'explos': 'GHS01', 'flamme': 'GHS02', 'rondflam': 'GHS03', 'bottle': 'GHS04', 'acid': 'GHS05', 'skull': 'GHS06',
        'exclam': 'GHS07', 'silhouette': 'GHS08', 'pollu': 'GHS09'}
pictos = {}
for line in open(sys.argv[3], encoding='utf-8'):
    m = re.match(r"^\|\s*(?:style=[^|]*\|)?\s*'*(H\d{3})'*\s*\|\|(.*)$", line)
    if m:
        pictos.setdefault(m.group(1), list(dict.fromkeys(ICON[x] for x in re.findall(r'GHS-pictogram-(\w+)\.svg', m.group(2)) if x in ICON)))
out = [(c, tidy(en), tidy(de), ' '.join(pictos.get(c[:4], []) if c.startswith('H') else [])) for c, en, de in out]
with open(sys.argv[4], 'w', encoding='utf-8') as f:
    for r in out:
        f.write('\t'.join(r) + '\n')
kinds = {}
for c, *_ in out:
    k = re.match(r'(EUH|H|P)', c).group(1) + ('+' if '+' in c else '')
    kinds[k] = kinds.get(k, 0) + 1
print(len(out), 'statements', kinds)
