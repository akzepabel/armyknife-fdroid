"""Cut picked paragraphs from pinned revisions into topics.json.
picks: glm/picks_*.tsv (GLM's first pass), overridden row by row by picks_final.tsv (my decisions).
Every piece is a verbatim slice of the revision's wikitext; gaps become "[…]"."""
import csv, html, json, os, re, sys, glob
D = os.path.join(os.path.dirname(__file__), '..')
sys.path.insert(0, os.path.dirname(__file__)); import match
B = dict(match.B)
for t, v in json.load(open(os.path.join(D, 'zum.json'))).items(): B[t] = v
match.B = B

def sections(t):
    return match.sections(t)

def paras(t, idx):
    for head, lv, body, i in sections(t):
        if i == idx: return head, [p.strip() for p in re.split(r'\n\s*\n', body) if p.strip()]
    raise KeyError(f'{t} §{idx}')

def parse_sel(sel):
    out = []
    for part in sel.replace(' ', '').split(','):
        if not part: continue
        if '.' in part:
            p, ls = part.split('.'); a, _, b = ls.partition('-'); out.append((int(p), int(a), int(b or a)))
        else:
            a, _, b = part.partition('-')
            for p in range(int(a), int(b or a) + 1): out.append((p, None, None))
    return out

FLAGS = []
def unwrap(w):
    """Replace highlight boxes {{…Hervorhebung|Inhalt=X}} / {{…Merksatz…}} by their content X (brace-matched)."""
    out, i = [], 0
    while True:
        j = w.find('{{', i)
        if j < 0: out.append(w[i:]); break
        out.append(w[i:j]); d, k = 0, j
        while k < len(w):
            if w.startswith('{{', k): d += 1; k += 2
            elif w.startswith('}}', k): d -= 1; k += 2
            else: k += 1
            if d == 0: break
        inner = w[j + 2:k - 2] if d == 0 else w[j + 2:]
        name = inner.split('|', 1)[0]
        m = re.search(r'\|\s*(?:Inhalt|Text|text|inhalt|2)\s*=', inner) or re.search(r'\|\s*1\s*=(?=[^|]*$)', inner)
        if m or (re.search(r'Hervorhebung|Merksatz|Merke|Definition|Kasten|Box', name, re.I) and '|' in inner):
            body = inner[m.end():] if m else inner.split('|', 1)[1]
            out.append(unwrap(body))
        else:
            out.append(w[j:k])
        i = k
    return ''.join(out)
def to_html(w, flag):
    maths = []
    def keep(m): maths.append(m.group(1)); return f'\x00{len(maths)-1}\x00'
    w = re.sub(r'<!--.*?-->', '', w, flags=re.S)
    w = re.sub(r'<ref[^>]*>.*?</ref>|<ref[^>]*/>', '', w, flags=re.S)
    w = re.sub(r'<(?:chem|ce)>(.*?)</(?:chem|ce)>', r'<math>\\mathrm{\1}</math>', w, flags=re.S)
    w = re.sub(r'<math[^>]*>(.*?)</math>', keep, w, flags=re.S)
    if re.search(r'\[\[(File|Datei|Bild|Image):', w, re.I): flag('picture dropped')
    if '{|' in w: flag('table dropped')
    w = re.sub(r'\[\[(?:File|Datei|Bild|Image):(?:[^\[\]]|\[\[[^\]]*\]\])*\]\]', '', w, flags=re.I)
    w = re.sub(r'\{\|.*?\|\}', '', w, flags=re.S)
    w = unwrap(w)
    w = re.sub(r'\{\{[^{}|]*(?:Hervorhebung|Merksatz)[^{}|]*\|\s*(?:Inhalt\s*=)?', '', w)
    w = re.sub(r'(?m)^\s*\}\}\s*$', '', w)
    w = re.sub(r'\}\}\s*$', '', w)
    w = re.sub(r'(?m)^\s*\|?\s*(?:Text|Inhalt)\s*=', '', w)
    w = re.sub(r'(?m)^\s*-{4,}\s*$', '', w)
    for _ in range(3): w = re.sub(r'\{\{[^{}]*\}\}', '', w)
    w = re.sub(r'</?(?:section|onlyinclude|noinclude|includeonly|div|span|small|big|center|references|u|s|font|nowiki|br)\b[^>]*/?>', lambda m: '\n' if m.group(0).startswith('<br') else '', w, flags=re.I)
    w = re.sub(r'</br>', '\n', w)
    w = re.sub(r'<(?!/?(?:b|i|sup|sub)>)', '&lt;', w)
    w = re.sub(r'(?<![a-z"/])>', '&gt;', w)
    w = w.replace('&minus;', '−').replace('&nbsp;', '\u00a0').replace('&#8239;', '\u202f')
    w = re.sub(r"'''''(.+?)'''''", r'<b><i>\1</i></b>', w)
    w = re.sub(r"'''(.+?)'''", r'<b>\1</b>', w)
    w = re.sub(r"''(.+?)''", r'<i>\1</i>', w)
    w = re.sub(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]', r'\1', w)
    w = re.sub(r"'{2,}", '', w)
    w = re.sub(r'\[https?://\S+ ([^\]]*)\]', r'\1', w)
    lines = []
    for line in w.split('\n'):
        s = line.strip()
        if lines and s and re.search(r'[A-Za-zäöüß,]$', lines[-1]) and not re.match(r'[*#:;=]|\x00', s):
            lines[-1] += ' ' + s
        else:
            lines.append(s)
    out, lst = [], None
    for line in lines:
        s = line.strip()
        if not s: continue
        h = re.fullmatch(r'(={2,6})\s*(.*?)\s*\1', s)
        if h: out.append(f'<p class="sub">{h.group(2)}</p>'); continue
        m = re.match(r'^([*#:;]+)\s*(.*)', s)
        if m and m.group(1)[0] in '*#':
            out.append(f'<li class="d{len(m.group(1))}{" ol" if m.group(1)[0] == "#" else ""}">{m.group(2)}</li>'); continue
        if m: s = m.group(2)
        if re.fullmatch(r'\s*\x00\d+\x00[\s,.:;]*', s): out.append(f'<div class="dm">{s}</div>')
        else: out.append(f'<p>{s}</p>')
    s = '\n'.join(out)
    s = re.sub(r'((?:<li[^>]*>.*?</li>\n?)+)', r'<ul>\1</ul>', s)
    def put(m):
        tex = maths[int(m.group(1))].strip()
        blk = re.search(r'\\begin\{(align|array|matrix|cases|eqnarray|gather)', tex)
        return f'<span class="tex" data-mode="{"block" if blk else "inline"}">{html.escape(tex)}</span>'
    return re.sub(r'\x00(\d+)\x00', put, s)

def cut(row):
    t = next(p for p in B if p == row['page'])
    head, ps = paras(t, int(row['section']))
    flags = []
    parts, last = [], None
    for p, a, b in parse_sel(row['select']):
        if p < 1 or p > len(ps): raise IndexError(f"{row['id']}: paragraph {p} of {len(ps)}")
        lines = ps[p - 1].split('\n')
        if a is None: piece, lines_cut = ps[p - 1], False
        else: piece, lines_cut = '\n'.join(lines[a - 1:b]), (a > 1 or b < len(lines))
        assert piece in B[t]['wt']
        if last is not None and (p != last[0] + 1 or lines_cut and a > 1) and not (p == last[0] and a == (last[2] or 0) + 1):
            parts.append('<p class="elide">[…]</p>')
        parts.append(to_html(piece, flags.append))
        last = (p, a, b)
    host = B[t].get('host', 'de.wikibooks.org')
    url = (f'https://{host}/w/index.php?oldid={B[t]["rev"]}' if 'wikibooks' in host else f'https://{host}/index.php?oldid={B[t]["rev"]}')
    url += '#' + head.replace(' ', '_') if not head.startswith('(') else ''
    return dict(label=row.get('label') or 'Erklärung', html='\n'.join(parts), page=t, section=('' if head.startswith('(') else head),
                rev=B[t]['rev'], url=url, site='Wikibooks' if 'wikibooks' in host else 'ZUM Unterrichten',
                lic='CC BY-SA 4.0', cut='[…]' in ''.join(parts), flags=sorted(set(flags)))

if __name__ == '__main__':
    rows = {}
    for f in sorted(glob.glob(os.path.join(D, 'glm', 'norm_*.tsv'))):
        for r in csv.DictReader(open(f), delimiter='\t'): rows.setdefault(r['id'], []).append(dict(r, src='glm'))
    fin = os.path.join(D, 'picks_final.tsv')
    if os.path.exists(fin):
        over = {}
        for r in csv.DictReader(open(fin), delimiter='\t'): over.setdefault(r['id'], []).append(dict(r, src='final'))
        rows.update(over)
    res = {}
    for tid, rs in rows.items():
        qs, errs = [], []
        for r in rs:
            if not r.get('page') or r['page'] == 'none' or not r.get('select'): continue
            try: qs.append(dict(cut(r), skipped=r.get('skipped', ''), confidence=r.get('confidence', ''), src=r['src']))
            except Exception as e: errs.append(repr(e))
        res[tid] = dict(quotes=qs, errors=errs)
    json.dump(res, open(os.path.join(D, 'topics.json'), 'w'), ensure_ascii=False, indent=1)
    print(len(res), 'topics,', sum(1 for v in res.values() if v['quotes']), 'with text,', sum(len(v['errors']) for v in res.values()), 'errors')
