"""Build the canvas boards for the school helper (Formelsammlung · Mathe/Physik/Chemie/Elemente).

Writes <root>/project/School.dc.html (the interactive component) and its wrapper boards.
Formulas and quoted maths are prerendered to MathML with KaTeX (mathml.ts via Deno), so they stay literal
markup; the live Rechenweg uses a fixed MathML skeleton with holes for the numbers.
Usage: python3 -I tools/build_canvas.py <root>
"""
import json, re, sys, html as H, subprocess, collections, pathlib

ROOT = pathlib.Path(sys.argv[1]); PROJ = ROOT / 'project'; PROJ.mkdir(parents=True, exist_ok=True)
SCR = ROOT.parent
O = json.load(open('overview.json'))
KEYS = {}
for line in open('topics.tsv').read().splitlines()[1:]:
    c = line.split('\t'); KEYS[c[2]] = c[5].split('|') if len(c) > 5 and c[5] else []
SAMPLES = ['quadrat', 'pythagoras', 'geschw', 'lgs', 'lc']
CALC = {'quadrat'}
SUBJ = [('Mathe', 'Maths'), ('Physik', 'Physics'), ('Chemie', 'Chemistry')]

# ---------- TeX → MathML, all in one Deno run ----------
TEX = []
def m(tex, display=False):
    TEX.append((tex, display)); return f'\x00{len(TEX)-1}\x00'
def tex_unescape(s):
    s = H.unescape(H.unescape(s))
    return s
def quote_html(h):
    """Source HTML of a quote → x-dc markup with MathML placeholders."""
    def rep(mo):
        mode, tex = mo.group(1), tex_unescape(mo.group(2))
        return m(tex, mode == 'block')
    h = re.sub(r'<span class="tex" data-mode="(inline|block)">(.*?)</span>', rep, h, flags=re.S)
    h = re.sub(r'<div class="dm">\s*(\x00\d+\x00)\s*</div>', lambda mo: f'<div class="dm">{mo.group(1)}</div>', h)
    h = h.replace('<br>', '<br/>').replace(' class="d1"', '')
    return h
def slug(s): return re.sub(r'[^a-z0-9]', '', s.lower().replace('ä', 'ae').replace('ö', 'oe').replace('ü', 'ue').replace('&', 'und'))

rows = []; areas = collections.OrderedDict()
for r in O:
    areas.setdefault((r['s'], r['a']), {'de': r['a'], 'en': r['ena'], 'slug': slug(r['s'] + r['a']), 'ids': []})['ids'].append(r['id'])
    rows.append(r)
ROWF = {r['id']: m(r['f']) for r in rows}
BOXF = {i: m(next(r for r in rows if r['id'] == i)['f'], True) for i in SAMPLES}

def credit_de(q):
    pre = 'Übersetzt aus' if q.get('tr') else 'Quelle'
    sec = f', Abschnitt „{H.escape(q["section"])}“' if q.get('section') else ''
    ver = 'Commit' if q.get('tr') else 'Version'
    return (f'{pre}: {q["site"]}, „<a href="{H.escape(q["url"])}" target="_blank" rel="noopener">{H.escape(q["page"])}</a>“'
            f'{sec}, {ver} {q["rev"]}, {q["lic"]}{", gekürzt" if q.get("cut") else ""}')
def credit_en(b):
    sec = f', section “{H.escape(b["section"])}”' if b.get('section') else ''
    return (f'Source: OpenStax, “<a href="{H.escape(b["url"])}" target="_blank" rel="noopener">{H.escape(b["page"])}</a>”'
            f'{sec}, commit {b["rev"]}, CC BY 4.0')
def legend(s):
    out = []
    for part in s.split('; '):
        sym, _, name = part.partition(': ')
        out.append(f'<div class="lg"><span class="sym">{H.escape(sym)}</span><span>{H.escape(name)}</span></div>')
    return '<div class="legend">' + ''.join(out) + '</div>'

def topic_block(r):
    i = r['id']; parts = []
    parts.append(f'<div class="box" style="background: {{{{p.tint}}}}">{BOXF[i]}</div>')
    if r.get('fig'):
        fig = re.sub(r'<(\w+)([^<>]*?)/>', r'<\1\2></\1>', r['fig'])
        parts.append(f'<div class="fig" style="background: {{{{t.surface}}}}" aria-hidden="false">{fig}</div>')
    de = []
    for q in r['q']:
        blk = f'<section class="q"><span class="lab" style="color: {{{{t.muted}}}}">{H.escape(q["label"])}</span><div class="txt">{quote_html(q["html"])}</div>'
        if q.get('tr'):
            ex = ''.join(f'<li>{H.escape(e)}</li>' for e in q['en'])
            blk += (f'<button type="button" class="fold" onClick="{{{{toggleOrig}}}}" aria-expanded="{{{{orig}}}}" style="color: {{{{p.ink}}}}; box-shadow: inset 0 0 0 1px {{{{t.outline}}}}">'
                    f'Englisches Original<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><path d="{{{{chev}}}}"></path></svg></button>'
                    f'<sc-if value="{{{{orig}}}}" hint-placeholder-val="{{{{ false }}}}"><ul class="orig" lang="en" style="background: {{{{t.surface}}}}">{ex}</ul></sc-if>')
        blk += f'<p class="credit" style="color: {{{{t.muted}}}}">{credit_de(q)}</p></section>'
        de.append(blk)
    if not r['q'] and r.get('leg'): de.append(legend(r['leg']))
    en = []
    for b in r['en']:
        en.append(f'<section class="q"><div class="txt">{quote_html(b["html"])}</div><p class="credit" style="color: {{{{t.muted}}}}">{credit_en(b)}</p></section>')
    if not r['en'] and r.get('legen'): en.append(legend(r['legen']))
    parts.append(f'<sc-if value="{{{{de}}}}" hint-placeholder-val="{{{{ true }}}}"><div lang="de" class="blocks">{"".join(de)}</div></sc-if>')
    parts.append(f'<sc-if value="{{{{en}}}}" hint-placeholder-val="{{{{ false }}}}"><div lang="en" class="blocks">{"".join(en)}</div></sc-if>')
    return f'<sc-if value="{{{{tp.{i}}}}}" hint-placeholder-val="{{{{ false }}}}">' + ''.join(parts) + '</sc-if>'

# ---------- list markup ----------
def list_markup():
    out = []
    for s, s_en in SUBJ:
        out.append(f'<sc-if value="{{{{sub.{s}}}}}" hint-placeholder-val="{{{{ true }}}}">')
        out.append(f'<sc-if value="{{{{searching}}}}" hint-placeholder-val="{{{{ false }}}}"><span class="subj" style="color: {{{{p.ink}}}}; font-size: {{{{z.s14}}}}">{{{{sn.{s}}}}}</span></sc-if>')
        for (ss, a), ar in areas.items():
            if ss != s: continue
            out.append(f'<sc-if value="{{{{va.{ar["slug"]}}}}}" hint-placeholder-val="{{{{ true }}}}"><span class="area" style="color: {{{{t.muted}}}}; font-size: {{{{z.s12}}}}">{{{{an.{ar["slug"]}}}}}</span></sc-if>')
            for i in ar['ids']:
                out.append(f'<sc-if value="{{{{v.{i}}}}}" hint-placeholder-val="{{{{ true }}}}"><button type="button" class="row" onClick="{{{{op.{i}}}}}" style="background: {{{{t.surface}}}}; color: {{{{t.text}}}}">'
                           f'<span class="rt" style="font-size: {{{{z.s15}}}}">{{{{rt.{i}}}}}</span><span class="rf" style="color: {{{{t.muted}}}}; font-size: {{{{z.s15}}}}">{ROWF[i]}</span></button></sc-if>')
        out.append('</sc-if>')
    return '\n'.join(out)

# ---------- the live Rechenweg (abc-Formel) ----------
def frac(num, den): return f'<mfrac><mrow>{num}</mrow><mrow>{den}</mrow></mfrac>'
X12 = '<msub><mi>x</mi><mrow><mn>1</mn><mi mathvariant="normal">/</mi><mn>2</mn></mrow></msub>'
def xi(n): return f'<msub><mi>x</mi><mn>{n}</mn></msub>'
PM = '<mo>±</mo>'
def M(body, block=True): return f'<math display="{"block" if block else "inline"}"><mrow>{body}</mrow></math>'
# NB: sc-if inside <math> is avoided: each variant below is a complete <math>.
def valmath(lhs, prefix, approx=False):
    rel = '<mo>≈</mo>' if approx else '<mo>=</mo>'
    a = M(lhs + rel + f'<mo>{{{{{prefix}.sgn}}}}</mo>' + frac(f'<mn>{{{{{prefix}.num}}}}</mn>', f'<mn>{{{{{prefix}.den}}}}</mn>'))
    b = M(lhs + rel + f'<mn>{{{{{prefix}.txt}}}}</mn>')
    return (f'<sc-if value="{{{{{prefix}.isFrac}}}}" hint-placeholder-val="{{{{ false }}}}">{a}</sc-if>'
            f'<sc-if value="{{{{{prefix}.isNum}}}}" hint-placeholder-val="{{{{ true }}}}">{b}</sc-if>')

def calc_markup():
    B, A, C = '<mn>{{k.bP}}</mn>', '<mn>{{k.aP}}</mn>', '<mn>{{k.cP}}</mn>'
    disc = M('<mi>D</mi><mo>=</mo><msup><mi>b</mi><mn>2</mn></msup><mo>−</mo><mn>4</mn><mi>a</mi><mi>c</mi>'
             f'<mo>=</mo><msup>{B}<mn>2</mn></msup><mo>−</mo><mn>4</mn><mo>⋅</mo>{A}<mo>⋅</mo>{C}'
             '<mo>=</mo><mn>{{k.D}}</mn><mo>{{k.rel}}</mo><mn>0</mn>')
    form = M(X12 + '<mo>=</mo>' + frac(f'<mo>−</mo>{B}{PM}<msqrt><msup>{B}<mn>2</mn></msup><mo>−</mo><mn>4</mn><mo>⋅</mo>{A}<mo>⋅</mo>{C}</msqrt>',
                                       f'<mn>2</mn><mo>⋅</mo>{A}'))
    s2 = M('<mo>=</mo>' + frac(f'<mn>{{{{k.nb}}}}</mn>{PM}<msqrt><mn>{{{{k.b2}}}}</mn><mo>{{{{k.op}}}}</mo><mn>{{{{k.m4}}}}</mn></msqrt>', '<mn>{{k.den}}</mn>'))
    s3 = M('<mo>=</mo>' + frac(f'<mn>{{{{k.nb}}}}</mn>{PM}<msqrt><mn>{{{{k.D}}}}</mn></msqrt>', '<mn>{{k.den}}</mn>'))
    s4 = M('<mo>=</mo>' + frac(f'<mn>{{{{k.nb}}}}</mn>{PM}<mn>{{{{k.r}}}}</mn>', '<mn>{{k.den}}</mn>'))
    def root_line(n, op):
        lhs_sq = xi(n) + '<mo>=</mo>' + frac(f'<mn>{{{{k.nb}}}}</mn><mo>{op}</mo><mn>{{{{k.r}}}}</mn>', '<mn>{{k.den}}</mn>')
        lhs_irr = xi(n) + '<mo>=</mo>' + frac(f'<mn>{{{{k.nb}}}}</mn><mo>{op}</mo><msqrt><mn>{{{{k.D}}}}</mn></msqrt>', '<mn>{{k.den}}</mn>')
        return (f'<sc-if value="{{{{k.square}}}}" hint-placeholder-val="{{{{ true }}}}">{valmath(lhs_sq, f"k.x{n}")}</sc-if>'
                f'<sc-if value="{{{{k.irr}}}}" hint-placeholder-val="{{{{ false }}}}">{valmath(lhs_irr, f"k.x{n}", True)}</sc-if>')
    one = valmath('<mi>x</mi><mo>=</mo>' + frac('<mn>{{k.nb}}</mn>', '<mn>{{k.den}}</mn>'), 'k.x0')
    return dict(disc=disc, form=form, s2=s2, s3=s3, s4=s4, r1=root_line(1, '−'), r2=root_line(2, '+'), one=one)

CM = calc_markup()
def result_math(n):
    return (f'<sc-if value="{{{{k.x{n}.isFrac}}}}" hint-placeholder-val="{{{{ false }}}}">' + M(xi(n) + '<mo>{{k.rr}}</mo><mo>{{k.x' + str(n) + '.sgn}}</mo>' + frac(f'<mn>{{{{k.x{n}.num}}}}</mn>', f'<mn>{{{{k.x{n}.den}}}}</mn>'), False) + '</sc-if>'
            f'<sc-if value="{{{{k.x{n}.isNum}}}}" hint-placeholder-val="{{{{ true }}}}">' + M(xi(n) + '<mo>{{k.rr}}</mo><mn>{{k.x' + str(n) + '.txt}}</mn>', False) + '</sc-if>')
RES1 = (f'<sc-if value="{{{{k.x0.isFrac}}}}" hint-placeholder-val="{{{{ false }}}}">' + M('<mi>x</mi><mo>=</mo><mo>{{k.x0.sgn}}</mo>' + frac('<mn>{{k.x0.num}}</mn>', '<mn>{{k.x0.den}}</mn>'), False) + '</sc-if>'
        f'<sc-if value="{{{{k.x0.isNum}}}}" hint-placeholder-val="{{{{ true }}}}">' + M('<mi>x</mi><mo>=</mo><mn>{{k.x0.txt}}</mn>', False) + '</sc-if>')
EQ = m('ax^2+bx+c=0', True)

TOPICS = '\n'.join(topic_block(r) for r in rows if r['id'] in SAMPLES)
LISTM = list_markup()
# ---------- render MathML ----------
jin, jout = SCR / 'tex_in.json', SCR / 'tex_out.json'
jin.write_text(json.dumps(TEX))
subprocess.run([str(pathlib.Path.home() / '.deno/bin/deno'), 'run', '-A', str(SCR / 'mathml.ts'), str(jin), str(jout)], check=True)
MML = json.loads(jout.read_text())
def fill(s): return re.sub(r'\x00(\d+)\x00', lambda mo: MML[int(mo.group(1))], s)

DATA = {'rows': {r['id']: {'s': r['s'], 'de': r['t'], 'en': r['ent'], 'k': ' '.join([r['t'], r['ent']] + KEYS.get(r['id'], [])).lower(),
                           'kicker_de': r['s'] + ' · ' + r['a'], 'kicker_en': dict(SUBJ)[r['s']] + ' · ' + r['ena']} for r in rows},
        'areas': {ar['slug']: {'s': s, 'de': ar['de'], 'en': ar['en'], 'ids': ar['ids']} for (s, a), ar in areas.items()},
        'samples': SAMPLES, 'calc': sorted(CALC)}

TEMPLATE = (pathlib.Path(__file__).parent / 'canvas_template.html').read_text()
page = TEMPLATE.replace('@@LIST@@', LISTM).replace('@@TOPICS@@', TOPICS)
for k, v in CM.items(): page = page.replace('@@' + k.upper() + '@@', v)
page = page.replace('@@R1@@', result_math(1)).replace('@@R2@@', result_math(2)).replace('@@RES1@@', RES1).replace('@@EQ@@', EQ)
page = page.replace('@@DATA@@', json.dumps(DATA, ensure_ascii=False))
page = fill(page)
assert '@@' not in page, re.findall(r'@@\w+@@', page)
(PROJ / 'School.dc.html').write_text(page)
print('School.dc.html', len(page.encode()) // 1024, 'KB')

# ---------- wrapper boards ----------
WR = '''<!doctype html>
<html lang="{lang}">
<head>
<meta charset="utf-8">
<title>{name}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Manrope:wght@400;500;600;700;800&amp;family=Space+Grotesk:wght@400;500;600;700&amp;display=swap">
<style>body{{margin:0}}</style>
</helmet>
<div style="width: {w}px; height: {h}px">
  <dc-import name="School" {attrs} hint-size="{w}px,{h}px"></dc-import>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":{w},"height":{h}}}}}'>
class Component extends DCLogic {{
  renderVals() {{ return {{}}; }}
}}
</script>
</body>
</html>
'''
BOARDS = json.load(open(pathlib.Path(__file__).parent / 'canvas_boards.json'))
for b in BOARDS:
    if b['file'] == 'School.dc.html': continue
    attrs = ' '.join(f'{k}="{v}"' if isinstance(v, str) else f'{k}="{{{{ {json.dumps(v)} }}}}"' for k, v in b['props'].items())
    (PROJ / b['file']).write_text(WR.format(lang='en' if b['props'].get('english') else 'de', name=b['file'][:-8], w=b['w'], h=b['h'], attrs=attrs))
print(len(BOARDS), 'boards')
