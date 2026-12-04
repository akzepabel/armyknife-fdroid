"""Export the reviewed topic list (overview.json, built by build_overview.py) into the app's data file.

Output: <out>/school.json — {"topics": [...]} in topics.tsv order. Per topic:
  id, subject (Mathe|Physik|Chemie), area {de,en}, title {de,en}, keys [..], tex (rule box, TeX),
  fig (sketch id or null), calc (engine id or null),
  de / en: [block], each block {label|null, body: [para], credit: {text, url}, orig: [english excerpts] (translations only)}
  legend {de: [[sym, text]], en: [[sym, text]]} — the app shows it only where that language has no block.
A para is {k: p|h|li|math|elide, runs?, tex?, lv?, n?}; runs are [kind, text] with kind t|m|b|i|sup|sub|br
(m = inline TeX). Usage: python3 -I tools/build_school.py <out-dir>
"""
import json, re, sys, html as H, pathlib
from html.parser import HTMLParser

OUT = pathlib.Path(sys.argv[1])
O = json.load(open('overview.json'))
KEYS = {}
for line in open('topics.tsv').read().splitlines()[1:]:
    c = line.split('\t'); KEYS[c[2]] = [k for k in (c[5].split('|') if len(c) > 5 else []) if k]
SUBJ_EN = {'Mathe': 'Maths', 'Physik': 'Physics', 'Chemie': 'Chemistry'}
CALC = {'quadrat': 'abc', 'biquad': 'biquad', 'quadfkt': 'vertex', 'ableitregeln': 'derive', 'kurven': 'curve', 'skalar': 'dot', 'gleichung': 'balance', 'stoffmenge': 'molar'}

class Paras(HTMLParser):
    """The cut quote HTML → paragraphs of runs."""
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.paras, self.cur, self.fmt, self.tex, self.texbuf = [], None, [], None, ''
        self.lists, self.indm = [], False
    def open(self, k, **kw):
        self.close(); self.cur = {'k': k, 'runs': [], **kw}
    def close(self):
        if self.cur is not None:
            runs = self.cur['runs']
            while runs and runs[-1][0] == 't' and not runs[-1][1].strip(): runs.pop()
            while runs and runs[-1][0] == 'br': runs.pop()
            if runs and runs[0][0] == 't': runs[0][1] = runs[0][1].lstrip()
            if runs and runs[-1][0] == 't': runs[-1][1] = runs[-1][1].rstrip()
            if runs: self.paras.append(self.cur)
        self.cur = None
    def add(self, kind, text):
        if self.cur is None: self.open('p')
        r = self.cur['runs']
        if kind == 't': text = re.sub(r'\s+', ' ', text)
        if r and r[-1][0] == kind and kind in ('t', 'b', 'i'): r[-1][1] += text
        else: r.append([kind, text])
    def handle_starttag(self, tag, attrs):
        a = dict(attrs); cls = a.get('class', '') or ''
        if tag == 'span' and cls == 'tex':
            self.tex = a.get('data-mode'); self.texbuf = ''; return
        if tag == 'div' and cls == 'dm': self.close(); self.indm = True; return
        if tag == 'p':
            if cls == 'elide': self.close(); self.paras.append({'k': 'elide'}); self.cur = {'k': '_skip', 'runs': []}; return
            self.open('h' if cls == 'sub' else 'p'); return
        if tag in ('ul', 'ol'): self.close(); self.lists.append([tag == 'ol', 0]); return
        if tag == 'li':
            lv = 2 if 'd2' in cls else 1
            ordered = 'ol' in cls.split() or (self.lists and self.lists[-1][0])
            n = None
            if ordered:
                if self.lists: self.lists[-1][1] += 1; n = self.lists[-1][1]
            self.open('li', lv=lv, **({'n': n} if n else {})); return
        if tag == 'br': self.add('br', ''); return
        if tag in ('b', 'i', 'sup', 'sub'): self.fmt.append(tag); return
    def handle_endtag(self, tag):
        if tag == 'span' and self.tex is not None:
            tex = H.unescape(self.texbuf).strip()
            if self.tex == 'block' or self.indm:
                self.close(); self.paras.append({'k': 'math', 'tex': tex})
            else: self.add('m', tex)
            self.tex = None; return
        if tag == 'div' and self.indm: self.close(); self.indm = False; return
        if tag in ('p', 'li'):
            if self.cur and self.cur['k'] == '_skip': self.cur = None
            else: self.close()
            return
        if tag in ('ul', 'ol'):
            self.close()
            if self.lists: self.lists.pop()
            return
        if tag in ('b', 'i', 'sup', 'sub') and self.fmt: self.fmt.pop()
    def handle_data(self, data):
        if self.tex is not None: self.texbuf += data; return
        if self.cur is not None and self.cur['k'] == '_skip': return
        if not data.strip() and (self.cur is None): return
        kind = self.fmt[-1] if self.fmt else 't'
        if self.indm and data.strip():  # plain text inside a display block: keep it as its own paragraph
            self.add(kind, data); return
        self.add(kind, data)

def paras(h):
    p = Paras(); p.feed(h); p.close()
    return p.paras

def join_soft_breaks(paras):
    """OpenStax summaries put each inline formula on a line of its own; a break inside a sentence becomes a space."""
    for p in paras:
        runs = p.get('runs')
        if not runs: continue
        out = []
        for i, r in enumerate(runs):
            if r[0] == 'br':
                prev = next((x for x in reversed(out) if x[0] != 'br' and x[1].strip()), None)
                nxt = next((x for x in runs[i + 1:] if x[0] != 'br' and x[1].strip()), None)
                ends = prev is not None and prev[1].rstrip()[-1:] in '.:!?'
                starts_upper = nxt is not None and nxt[0] != 'm' and nxt[1].strip()[:1].isupper()
                if prev is not None and nxt is not None and not ends and not starts_upper and not (out and out[-1][0] == 'br'):
                    out.append(['t', ' ']); continue
            out.append(r)
        # merge text runs and collapse doubled spaces
        merged = []
        for r in out:
            if merged and r[0] == 't' and merged[-1][0] == 't': merged[-1][1] = re.sub(r'\s+', ' ', merged[-1][1] + r[1])
            else: merged.append(list(r))
        p['runs'] = merged
    return paras

def credit_de(q):
    pre = 'Übersetzt aus' if q.get('tr') else 'Quelle'
    sec = f', Abschnitt „{q["section"]}“' if q.get('section') else ''
    ver = 'Commit' if q.get('tr') else 'Version'
    return f'{pre}: {q["site"]}, „{q["page"]}“{sec}, {ver} {q["rev"]}, {q["lic"]}{", gekürzt" if q.get("cut") else ""}'
def credit_en(b):
    sec = f', section “{b["section"]}”' if b.get('section') else ''
    return f'Source: OpenStax, “{b["page"]}”{sec}, commit {b["rev"]}, CC BY 4.0'
def legend(s):
    out = []
    for part in (s or '').split('; '):
        if not part: continue
        sym, _, text = part.partition(': ')
        out.append([sym, text])
    return out

LEG = {l.split('\t')[0]: l.rstrip('\n').split('\t')[1] for l in open('legends.tsv') if '\t' in l}
LEGEN = {l.split('\t')[0]: l.rstrip('\n').split('\t')[1] for l in open('legends_en.tsv') if '\t' in l}

IMG = json.load(open('samples.json'))
TEXEN = {l.split('\t')[0]: l.rstrip('\n').split('\t')[1] for l in open('en_formulas.tsv') if '\t' in l}
def tex_en(i, tex):
    """English rule box: words translated (en_formulas.tsv), symbols kept; decimal point; log for lg."""
    return TEXEN.get(i) or tex.replace('{,}', '.').replace('\\lg', '\\log')
topics = []
for r in O:
    de = []
    for q in r['q']:
        b = {'label': q['label'] or None, 'body': paras(q['html']), 'credit': {'text': credit_de(q), 'url': q['url']}}
        if q.get('tr'): b['orig'] = q['en']
        if r['id'] == 'bruch' and q is r['q'][0]:  # the arrow picture the quote talks about, with its own credit
            c = IMG['_img_bruch_credit']
            b['img'] = {'file': 'school_bruch.jpg', 'alt': 'Brüche mit Pfeilen: Zähler und Nenner werden erweitert',
                        'credit': {'text': f'Bild: „{c["file"]}“ von {c["author"]}, Wikimedia Commons, {c["lic"]}', 'url': c['url']}}
        de.append(b)
    en = [{'label': None, 'body': join_soft_breaks(paras(b['html'])), 'credit': {'text': credit_en(b), 'url': b['url']}} for b in r['en']]
    topics.append({
        'id': r['id'], 'subject': r['s'], 'area': {'de': r['a'], 'en': r['ena']}, 'title': {'de': r['t'], 'en': r['ent']},
        'keys': KEYS.get(r['id'], []), 'tex': r['f'], 'texEn': tex_en(r['id'], r['f']), 'fig': r['id'] if r.get('fig') else None, 'calc': CALC.get(r['id']),
        'de': de, 'en': en, 'legend': {'de': legend(LEG.get(r['id'])), 'en': legend(LEGEN.get(r['id']))},
    })
OUT.mkdir(parents=True, exist_ok=True)
import base64
(OUT / 'school_bruch.jpg').write_bytes(base64.b64decode(IMG['_img_bruch'].split(',', 1)[1]))
(OUT / 'school.json').write_text(json.dumps({'topics': topics}, ensure_ascii=False, separators=(',', ':')))
print(len(topics), 'topics,', sum(1 for t in topics if t['de']), 'with German text,', sum(1 for t in topics if t['en']), 'with English text,',
      (OUT / 'school.json').stat().st_size // 1024, 'KB')
