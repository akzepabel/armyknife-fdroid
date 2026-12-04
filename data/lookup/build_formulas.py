"""build_formulas.py zip out_dir: the Formelsammlung's formulas (chapters 1–3) and its electronegativities.

zip is calc-specs/Formelsammlung_barrierefrei.zip; its "Formel-Editor" edition is read through pandoc's JSON
(`pandoc` must be on the path), the Braille edition beside it only to cross-check. Beside this script:
  formulas_fixes.tsv   id-or-*, what, by: corrections to the source, applied to lines and headings (" ¶ " splits a line)
  formulas_solve.tsv   what can be worked out: a relation per line with its quantities (see the file)
Out: out_dir/formulas.tsv, one line per piece (see Formulas.kt):
  E id path - title -    an entry; the path's parts joined by " › "
  F tex -                a formula
  T text -               a line of text, $…$ for math in it
  L sym - name -         a legend line: the quantity's symbol (tex) and what it is
  P text -               a picture's description
  H cell - cell - …      a table's head; R cell cell …: its rows (mixed text)
The columns marked - stay empty: the collection is German only (no translation of the source's text).
and electronegativity.tsv (number, Pauling value) for build_elements.py.
"""
import json, re, subprocess, sys, tempfile, unicodedata, zipfile, os

src, out = sys.argv[1:3]
here = os.path.dirname(os.path.abspath(__file__))
FE = 'Formelsammlung barrierefrei/IQB-Formelsammlung-Gymnasium-Formel-Editor/'


def ast(z, name):
    with tempfile.TemporaryDirectory() as d:
        p = os.path.join(d, 'in.docx')
        open(p, 'wb').write(z.read(FE + name))
        return json.loads(subprocess.run(['pandoc', p, '-t', 'json'], check=True, capture_output=True).stdout)


def tsv(name, cols):
    p = os.path.join(here, name)
    if not os.path.exists(p):
        return []
    rows = []
    for line in open(p, encoding='utf-8'):
        if line.strip() and not line.startswith('#'):
            r = line.rstrip('\n').split('\t')
            rows.append((r + [''] * cols)[:cols])
    return rows


def tidy(s):
    """The text between formulas as a book sets it: "t = 0 s", "298,15 K", not "t =0s", "298,15K"."""
    parts = re.split(r'(\$[^$]*\$)', s)
    for i in range(0, len(parts), 2):
        # no-break spaces: "t = 0 s" stays on one line
        p = re.sub(r'(?<=\S) ?= ?(?=\S)', '\u00a0=\u00a0', parts[i])
        parts[i] = re.sub(r'(?<=\d)(s|K|kPa)\b', '\u00a0\\1', p)
    return ''.join(parts)


# names that keep their capital in a legend line ("Planck constant", "Coulomb force")
PROPER = set('''Planck Coulomb Lorentz Hall Faraday Avogadro Rydberg Stefan Stefan–Boltzmann Wien Hubble Compton Schwarzschild
Kepler Newton Hooke Stokes Brewster Bragg Rayleigh Moseley Ohm Kirchhoff Doppler Nernst Gibbs Henderson Lambert Beer Thomson
Galilei Heisenberg Schrödinger Earth Sun Moon X-ray Q RMS Red Ox'''.split())


def title_case(s):
    if s[1:2].isupper():
        return s  # "pH and pOH", "pKS": a symbol, not a word
    return s[:1].upper() + s[1:]


FIXES = tsv('formulas_fixes.tsv', 3)
used_fixes = set()


def fix(entry_id, s):
    for i, (scope, what, by) in enumerate(FIXES):
        if scope in ('*', entry_id) and what in s:
            s = s.replace(what, by)
            used_fixes.add(i)
    return s


# --- pandoc inlines to lines of runs: ('t', text) or ('m', tex) ---

def lines_of(inlines):
    lines = [[]]

    def walk(xs):
        for x in xs:
            t = x['t']
            if t == 'Str':
                lines[-1].append(('t', x['c']))
            elif t in ('Space', 'SoftBreak'):
                lines[-1].append(('t', ' '))
            elif t == 'LineBreak':
                lines.append([])
            elif t == 'Math':
                # an equation over several lines: "{a\n}{= b}"
                lines[-1].append(('m', re.sub(r'\s*\n\s*', r' \\\\ ', x['c'][1])))
            elif t in ('Strong', 'Emph', 'Underline', 'SmallCaps'):
                walk(x['c'])
            elif t == 'Superscript':
                lines[-1].append(('m', '^{' + plain(x['c']) + '}'))
            elif t == 'Subscript':
                lines[-1].append(('m', '_{' + plain(x['c']) + '}'))
            elif t == 'Quoted':
                lines[-1].append(('t', '„'))
                walk(x['c'][1])
                lines[-1].append(('t', '“'))
            elif t == 'Span':
                walk(x['c'][1])
            else:
                sys.exit('inline ' + t)
    walk(inlines)
    return [merge(l) for l in lines]


def plain(xs):
    return ''.join(r[1] for l in lines_of(xs) for r in l)


def merge(runs):
    out = []
    for k, v in runs:
        if out and out[-1][0] == k == 't':
            out[-1] = ('t', out[-1][1] + v)
        else:
            out.append((k, v))
    return out


def mixed(runs):
    """One line as text with $…$ around its math."""
    # "mit $: \\omega_{D} = …$": the colon belongs to the text
    runs = [r for k, v in runs for r in ([('t', ': '), (k, v.lstrip()[1:])] if k == 'm' and v.lstrip().startswith(':') else [(k, v)])]
    s = ''.join(v if k == 't' else '$' + re.sub(r'(\\\s*)+$', '', v.replace('\\$', '').strip()) + '$' for k, v in runs)
    s = re.sub(r'\s+', ' ', s).strip()
    s = s.replace(' $:$', ':').replace('$:$', ':').replace('$$', '').strip()
    return re.sub(r'(?<![A-Za-z$])([A-Za-z])\$([_^])', r'$\1\2', s)  # x$_{1}$: the index with its letter


GERMAN_WORD = re.compile(r'[A-Za-zÄÖÜäöüß]{3,}')
NOT_WORDS = {'sin', 'cos', 'tan', 'log', 'lim', 'max', 'min', 'Var', 'mol', 'Mpc', 'Bq', 'kg', 'cd', 'lg', 'ln',
             'mathrm', 'frac', 'left', 'right', 'sqrt', 'overline', 'overrightarrow', 'dot', 'ddot', 'mathbf', 'mathbb',
             'int', 'sum', 'binom', 'circ', 'cdot', 'approx', 'ldots', 'rightarrow', 'rightleftharpoons', 'leq', 'geq', 'perp',
             'lbrack', 'rbrack', 'notin', 'cap', 'cup', 'land', 'vee', 'smallsetminus', 'backslash', 'times', 'sim',
             'infty', 'parallel', 'bot', 'partial', 'text'} | set('alpha beta gamma delta epsilon varepsilon zeta eta theta vartheta iota kappa lambda mu nu xi pi rho sigma tau upsilon phi varphi chi psi omega Gamma Delta Theta Lambda Xi Pi Sigma Phi Psi Omega'.split())


def looks_formula(runs):
    """A line typed without the formula editor: "p *V =n *R *T", "M =$\\frac{m}{n}$"."""
    text = ''.join(v for k, v in runs if k == 't')
    if not re.search(r'[=<>≈]', text + ''.join(v for k, v in runs if k == 'm')):
        return False
    words = re.findall(r'[A-Za-zÄÖÜäöüß]+', text)
    if any(w in SENTENCE_WORDS for w in words):
        return False
    return len([w for w in words if len(w) > 3]) <= 1


def plain_tex(text):
    """Text as TeX: its braces are the "numerical value of" braces, {c(Ox)}, not groups."""
    return text.replace('{', r'\{').replace('}', r'\}').replace('%', r'\%')


def tex_of(runs):
    return ' '.join(v.strip() if k == 'm' else plain_tex(v.strip()) for k, v in runs if v.strip())


def top_words(tex, in_args=False):
    """Spans of German words in a formula outside braces, scripts and commands: "Für", "gilt", "konstant";
    [in_args]: inside a command's arguments too (V(Lsg) in a fraction), only scripts left out."""
    spans, depth, i = [], 0, 0
    # braces around an argument (x_{…}, \\frac{…}{…}) count; bare ones that only group ({a \\ }{= b}) do not
    stack, last = [], None
    while i < len(tex):
        c = tex[i]
        if c == '\\':
            m = re.match(r'\\[A-Za-z]+|\\.', tex[i:])
            i += len(m.group(0)) if m else 1  # a backslash at the very end
            continue
        if c in '_^' and i + 1 < len(tex) and tex[i + 1] != '{':
            i += 2  # x_0: a one-letter script
            continue
        if c == '{':
            prev = tex[:i].rstrip()[-1:] if tex[:i].rstrip() else ''
            arg = prev in ('_', '^') or prev.isalpha() and re.search(r'\\[A-Za-z]+$', tex[:i].rstrip()) or prev == '}' and last == 'a'
            script = prev in ('_', '^')
            stack.append('a' if arg else 'g')
            counts = bool(arg) and (script or not in_args)
            stack[-1] += '+' if counts else ''
            depth += counts and 1 or 0
        elif c == '}':
            top = stack.pop() if stack else 'g'
            last = top[0]
            depth -= top.endswith('+') and 1 or 0
        elif depth == 0 and c.isalpha():
            m = GERMAN_WORD.match(tex, i)
            if m and (i == 0 or not tex[i - 1].isalpha()) and m.group(0) not in NOT_WORDS:
                end = m.end()
                if end == len(tex) or not tex[end].isalpha():
                    spans.append((i, end))
                    i = end
                    continue
            while i < len(tex) and tex[i].isalpha():
                i += 1
            continue
        i += 1
    return spans


def words_in_tex(tex):
    return [tex[a:b] for a, b in top_words(tex, in_args=True)]


FORMULA_WORDS = {'konstant'}
SENTENCE_WORDS = {'Für', 'für', 'gilt', 'bei', 'und', 'mit', 'wenn', 'Wenn', 'Ist', 'ist', 'Unter', 'Bei', 'Im', 'im'}


def math_line(tex):
    """A line all in the formula editor: a formula, or text with formulas in it ("Für HA + H₂O ⇌ … gilt:")."""
    spans = top_words(tex)
    if all(tex[a:b] in FORMULA_WORDS for a, b in spans):
        return ('f', tex)
    out, at = [], 0
    for a, b in spans:
        out.append(('m', tex[at:a]))
        out.append(('t', ' ' + tex[a:b] + ' '))
        at = b
    out.append(('m', tex[at:]))
    runs = [(k, re.sub(r'(\\\s)+', ' ', v).strip() if k == 'm' else v) for k, v in out]
    runs = [(k, v) for k, v in runs if v.strip()]
    return ('t', mixed(merge(runs)).replace(' :', ':'))


def decimal_dots(tex):
    """1,602 → 1.602 in formulas; the app shows the locale's sign."""
    return re.sub(r'(?<=\d),(?=\d)', '.', tex)


# --- documents to entries ---

def tex_pair(tex):
    # "I_\\{zu\\}": a subscript whose braces came through escaped
    return re.sub(r'_\\\{([^{}\\]*)\\\}', r'_{\1}', decimal_dots(tex)), ''


def slug(s):
    s = unicodedata.normalize('NFKD', re.sub(r'\$[^$]*\$', '', s).replace('ß', 'ss')).encode('ascii', 'ignore').decode()
    return re.sub(r'[^a-z0-9]+', '-', s.lower()).strip('-')[:40] or 'x'


def heading_text(inlines):
    s = fix('*', mixed(lines_of(inlines)[0]))
    s = re.sub(r'^\d+(\.\d+)*\s+', '', s)  # "1.2 Analysis"
    s = s.replace('\\mathbf', '')
    return s.replace(' -- ', ' – ').strip().rstrip(':').strip()


entries, ids = [], set()


def new_entry(path, title):
    base = slug(title)
    i, eid = 1, base
    while eid in ids:
        i += 1
        eid = f'{base}-{i}'
    ids.add(eid)
    e = {'id': eid, 'path': list(path), 'title': title, 'blocks': []}
    entries.append(e)
    return e


LEGEND = re.compile(r'^(?P<sym>\$[^$]+\$|[^\s:$][^:$]{0,14}?)\s*:\s*(?P<name>\S.*)$')
LEGEND_MATH_COLON = re.compile(r'^\$(?P<sym>[^$]+?)\s*:\s*\$\s*(?P<name>\S.*)$')  # "$F_{G}:$ Gewichtskraft"


def legend_of(line):
    m = re.match(r'^(?P<sym>[A-Za-z]\$[^$]+\$)\s*:\s*(?P<name>\S.*)$', line)
    if m:
        return m['sym'].replace('$', ''), m['name'].rstrip(';')
    line = re.sub(r'^([A-Za-z]) \(', r'\1(', line)
    m = LEGEND_MATH_COLON.match(line)
    if m:
        return m['sym'], m['name'].rstrip(';')
    m = LEGEND.match(line)
    if not m:
        return None
    sym = m['sym'].strip()
    if sym.startswith('$'):
        return sym.strip('$'), m['name'].rstrip(';')
    # "mit", "für gerade Kegel", "Legende" are words, not symbols
    if re.fullmatch(r'[a-zäöüß]{3,}.*', sym) or ' ' in sym.replace(', ', ''):
        return None
    return plain_tex(sym), m['name'].rstrip(';')


def table_rows(b):
    _, _, _, head, bodies, _ = b['c']

    def cells(row):
        return [mixed([r for l in lines_of([i for blk in cell[4] for i in blk['c']]) for r in l + [('t', ' ')]]) for cell in row[1]]
    h = [cells(r) for r in head[1]]
    rows = [cells(r) for body in bodies for r in body[3]]
    return (h[0] if h else []), rows


def runs_of(s):
    """ "text $tex$ text" back to runs."""
    parts = re.split(r'(\$[^$]*\$)', s)
    return merge([('m', p[1:-1]) if p.startswith('$') else ('t', p) for p in parts if p])


def fixed(cur, runs):
    line = mixed(runs)
    f = fix(cur['id'] if cur else '*', line)
    if f == line:
        return [runs]
    return [runs_of(x) for x in f.split(' ¶ ')]


def read_chapter(doc, chapter_de):
    path, cur, picture = [], None, [False]
    for b in doc['blocks']:
        t = b['t']
        if t == 'Header':
            level, _, inl = b['c']
            path = path[:level - 1] + [heading_text(inl)]
            cur = new_entry(path[:-1], path[-1]) if level > 2 else None
            continue
        if cur is None:
            if not path:
                continue  # the page number above the first heading
            cur = new_entry(path[:-1], path[-1])
        if t == 'Table':
            head, rows = table_rows(b)
            cur['blocks'].append(('tab', head, rows))
            continue
        if t not in ('Para', 'Plain'):
            sys.exit('block ' + t)
        for runs in [r for raw in lines_of(b['c']) for r in fixed(cur, raw)]:
            line = mixed(runs)
            if not line or re.fullmatch(r'\(\(\d+\)\)', line):
                continue
            if line.startswith(('Bild:', '<Bild>')) or picture[0]:
                text = line.removeprefix('Bild:').removeprefix('<Bild>')
                picture[0] = '</Bild>' not in text and (line.startswith('<Bild>') or picture[0])
                text = text.replace('</Bild>', '').strip()
                if text:
                    cur['blocks'].append(('pic', text))
                continue
            if line.startswith('- '):
                item = line[2:].strip()
                if item.endswith('.') or re.match(r'\$', item):
                    cur['blocks'].append(('t', '• ' + item))  # "- Die Dreiecke sind ähnlich.": a point in a list
                    continue
                if re.match(r'(Für|Wenn|Im|Bei|Unter|allgemein)\b', item) or 'gilt' in item:
                    cur['blocks'].append(('t', item))  # "- Für eine Spule gilt:": the case the next formula is for
                    continue
                # "- mittlere Geschwindigkeit", "- Reihenschaltung:": an entry of its own under the heading
                if cur.get('sub'):
                    parent = cur['path']
                else:
                    parent = cur['path'] + [cur['title']]
                    if not cur['blocks']:
                        entries.remove(cur)
                cur = new_entry(parent, item.rstrip(':').strip())
                cur['sub'] = True
                continue
            nonmath = ''.join(v for k, v in runs if k == 't').strip()
            if all(k == 'm' or not v.strip() for k, v in runs):
                cur['blocks'].append(math_line(' '.join(v for k, v in runs if k == 'm')))
                continue
            lg = legend_of(line)
            if lg:
                cur['blocks'].append(('leg', lg[0], lg[1]))
                continue
            if looks_formula(runs):
                cur['blocks'].append(('f', tex_of(runs)))
                continue
            cur['blocks'].append(('t', line))
    for e in entries:
        e.setdefault('chapter', chapter_de)


# --- the appendix: tables ---

# names short enough for the table picker; the full title stands above the table
SHORT = {
    'Größen, Einheiten und ihre Beziehungen untereinander': 'Größen und Einheiten',
    'Naturkonstanten und Näherungswerte wichtiger Größen': 'Naturkonstanten',
    'Permeabilitätszahl (relative Permeabilität) bei 20°C': 'Permeabilitätszahl',
    'Spezifischer elektrischer Widerstand bei 20°C': 'Spezifischer Widerstand',
    'Längenausdehnungs- und Volumenausdehnungskoeffizienten': 'Ausdehnungskoeffizienten',
    'Schmelztemperatur und spezifische Schmelzwärme': 'Schmelzen',
    'Siedetemperatur und spezifische Verdampfungswärme': 'Sieden',
    'Spektrum der elektromagnetischen Strahlung': 'Elektromagnetisches Spektrum',
    'Wellenlängen ausgewählter Spektrallinien': 'Spektrallinien',
    'Typische Werte für Qualitätsfaktoren q': 'Qualitätsfaktoren',
    'Säureexponent pKS und Basenexponent pKB': 'pKS und pKB',
    'Auszug aus der Nuklidkarte': 'Nuklidkarte',
    'Kernmassen ausgewählter Nuklide': 'Kernmassen',
    'Atommassen ausgewählter Nuklide': 'Atommassen',
    'Astronomische Entfernungsangaben': 'Astronomische Entfernungen',
    'Elektron, Proton, Neutron, α-Teilchen': 'Elektron, Proton, Neutron',
    'Dielektrizitätszahl bei 20°C': 'Dielektrizitätszahl',
}


def numbers(s):
    """German numbers as the app keeps them: 31.558.149,54 → 31 558 149.54, 2,70 → 2.70."""
    s = re.sub(r'\d{1,3}(?:\.\d{3})+(?=,\d|\D|$)', lambda m: m.group(0).replace('.', '\u202f'), s)
    return re.sub(r'(?<=\d),(?=\d)', '.', s)


def cell_pair(c):
    """A cell, numbers as the app keeps them."""
    de = numbers(tidy(fix('*', c.strip())))
    # "$\\rho\\ in\\ \\frac{g}{cm^{3}}$": the word between two formulas ("ρ in g/cm³")
    de = re.sub(r'\$[^$]*\$', lambda m: re.sub(r'(?:\\ |(?<=\}))(in|bei)\\ ', r'$ \1 $', m.group(0)), de)
    de = re.sub(r'\$\s*\$', '', de).replace('$ $', ' ')
    # "e =$1,6…$", "$m_{e}$ =$9,1…$": one formula
    de = re.sub(r'\$[\s\u00a0]*=[\s\u00a0]*\$', ' = ', de)
    de = re.sub(r'^([A-Za-z]{1,2})[\s\u00a0]*=[\s\u00a0]*\$', r'$\1 = ', de)
    de = re.sub(r'\$[\s\u00a0]*=[\s\u00a0]*(-?[\d.]+[\s\u00a0]?[A-Za-z]{0,2})$', r' = \1$', de)  # "$q_{e}$ =-1e"
    # "5,25E4a", the calculator's way: 5.25 · 10⁴ a
    de = ''.join(p if p.startswith('$') else re.sub(r'(\d+(?:\.\d+)?)E(-?\d+)(?=([A-Za-z]?))', lambda m: f'${m[1]}\\cdot 10^{{{m[2]}}}$' + (' ' if m[3] else ''), p) for p in re.split(r'(\$[^$]*\$)', de))
    # "25d", "10,25min": a space before the unit, outside the formulas
    de = ''.join(p if p.startswith('$') else re.sub(r'(?<=\d)(min|ms|µs|ns|ps|s|h|d|a|nm|km|kg|kJ|kPa|MeV|keV|eV)\b', '\u00a0\\1', p)
                 for p in re.split(r'(\$[^$]*\$)', de))
    return de, ''


tables = []


def read_appendix(doc):
    """Every section of the appendix but the periodic table, as tables: real ones, and the lists of values
    ("- Masse: $1,9894 *10^{30}kg$") as two columns; a caption line ("Daten der Erde:") starts a group."""
    cur = None

    def group(caption=''):
        g = {'caption': caption, 'head': [], 'rows': []}
        cur['groups'].append(g)
        return g

    for b in doc['blocks']:
        t = b['t']
        if t == 'Header':
            level, _, inl = b['c']
            title = heading_text(inl)
            if title.startswith(('Anhang', 'Tabellierte Werte')) or level == 1:
                continue
            if title.startswith('Periodensystem') or (cur is None and level > 3):
                cur = None
                continue
            if level == 4 and cur is not None:
                if cur.get('skip'):
                    continue
                group(title)  # "Z 0 bis 8": a part of the table above
                continue
            cur = {'title': title, 'notes': [], 'groups': []}
            tables.append(cur)
            continue
        if cur is None:
            continue
        if t == 'Table':
            head, rows = table_rows(b)
            # the chart of nuclides' second part heads its neutrons "O"; the first says "N"
            head = ['N' if h.strip() == 'O' and head[:2] == ['Z', 'Nuklid'] else h for h in head]
            g = cur['groups'][-1] if cur['groups'] and not cur['groups'][-1]['head'] and not cur['groups'][-1]['rows'] else group()
            g['head'] = head
            g['rows'] = rows
            continue
        lines = [fix('*', mixed(r)) for r in lines_of(b['c'])]
        lines = [l for l in lines if l]
        if not lines or lines[0].startswith('Anmerkung'):
            continue  # about reading the tables in Word
        # a legend explains the next table: notes, without the column numbers the screen reader needed
        def explains(l):
            l = re.sub(r'\s*\(Spalte \d+\)', '', l)
            return l.startswith(('Legende', 'Die Brechzahlen', 'bei ')) or re.match(r'^[^=:$]{1,25}\s=\s[A-Za-zÄÖÜäöü]', l)
        if any(explains(l) for l in lines):
            for l in lines:
                note = re.sub(r'\s*\(Spalte \d+\)', '', re.sub(r'^Legende[^:]*:\s*', '', l))
                if note and note not in cur['notes']:
                    cur['notes'].append(note)
            continue
        # "- Avogadro-Konstante:" with its value on the next lines: one line
        joined = []
        for line in lines:
            if joined and joined[-1].startswith('- ') and joined[-1].endswith(':') and not line.startswith('- ') and len(lines) > 1 and lines[0].startswith('- '):
                joined[-1] = joined[-1] + ' ' + line
            elif joined and joined[-1].startswith('- ') and ':' in joined[-1] and not joined[-1].endswith(':') and line.startswith('='):
                joined[-1] = joined[-1] + ' ' + line  # "$\varepsilon_{0} = \frac{1}{…}$" then "=$8,85…$"
            else:
                joined.append(line)
        for line in joined:
            item = line[2:].strip() if line.startswith('- ') else line
            m = re.match(r'^(?P<name>(?:[^:$]|\$[^$]*\$)+?)\s*:\s*(?P<value>\S.*)$', item)
            if m and not line.endswith(':'):
                g = cur['groups'][-1] if cur['groups'] and not cur['groups'][-1]['head'] else group()
                g['rows'].append([m['name'], m['value']])
            elif line.startswith('- ') and '=' in item:
                # "- 1Lj =$9,46 *10^{15}m$": the two sides; "- $V_{m} = 22,4 …$ bei T =273,15K": the formula and its condition
                outside = re.split(r'(\$[^$]*\$)', item)
                at = next((i for i, part in enumerate(outside) if not part.startswith('$') and '=' in part), None)
                if at is not None and not item.startswith('$'):
                    left = ''.join(outside[:at]) + outside[at].split('=', 1)[0]
                    right = outside[at].split('=', 1)[1] + ''.join(outside[at + 1:])
                else:
                    left, _, right = item.partition(' bei ')
                    right = ('bei ' + right) if right else ''
                g = cur['groups'][-1] if cur['groups'] and not cur['groups'][-1]['head'] else group()
                g['rows'].append([left.strip(), right.strip()])
            else:
                group(item.rstrip(':'))  # "Daten der Erde:", "Metalle", "- Elektron"


def electronegativities(doc):
    """The appendix's periodic table (and its lanthanide and actinide tables): number → Pauling value."""
    out, inside = {}, False
    for b in doc['blocks']:
        if b['t'] == 'Header':
            title = heading_text(b['c'][2])
            inside = title.startswith('Periodensystem') or (inside and b['c'][0] > 3)
        elif b['t'] == 'Table' and inside:
            head, rows = table_rows(b)
            col = next(i for i, h in enumerate(head) if h.strip() == 'eN')
            for r in rows:
                if r[0].strip().isdigit() and re.fullmatch(r'\d,\d', r[col].strip()):
                    out[int(r[0])] = r[col].strip().replace(',', '.')
    return out


z = zipfile.ZipFile(src)
names = [n.removeprefix(FE) for n in z.namelist() if n.startswith(FE) and n.endswith('.docx')]
for n in sorted(names):
    if n[0] in '123':
        read_chapter(ast(z, n), n)
    elif n[0] == '4':
        appendix = ast(z, n)
        en_values = electronegativities(appendix)
        read_appendix(appendix)
entries = [e for e in entries if e['blocks']]

# --- write ---

def legend_sym(s):
    return re.sub(r'(\\\s*|\s)+$', '', s.strip())  # "R_{1},\ R_{2},\ \ldots\ " ends with a space


lines = []
for e in entries:
    eid = e['id']
    path = [p for p in e['path']]
    title = fix(eid, e['title'])
    lines.append(['E', eid, ' › '.join(path), '', title_case(tidy(title)), ''])
    for b in e['blocks']:
        if b[0] == 'f':
            lines.append(['F', *tex_pair(fix(eid, b[1]))])
        elif b[0] == 't':
            s = fix(eid, b[1])
            # a line that is a formula and nothing else ("pOH = -lg{c(OH-)}") is shown as one
            alone = re.fullmatch(r'\$([^$]*)\$', s.strip())
            if alone:
                lines.append(['F', *tex_pair(alone.group(1))])
            else:
                lines.append(['T', tidy(s), ''])
        elif b[0] == 'pic':
            s = fix(eid, b[1])
            lines.append(['P', tidy(s), ''])
        elif b[0] == 'leg':
            name = fix(eid, b[2])
            lines.append(['L', *tex_pair(legend_sym(fix(eid, b[1]))), tidy(name), ''])
        elif b[0] == 'tab':
            head, rows = b[1], b[2]
            lines.append(['H'] + [x for c in head for x in (fix(eid, c), '')])
            for r in rows:
                lines.append(['R'] + [decimal_dots(fix(eid, c)) if '$' in c or not re.search('[a-zäöü]{4}', c) else fix(eid, c) for c in r])

UNITS_TABLE = 'Größen, Einheiten und ihre Beziehungen untereinander'


def unit_rows(r):
    """A row of the units table, tidied: the "*" a merged quantity cell leaves on its name goes (the app
    groups a quantity's rows), "K; °C" and "m³; l, L" become a row per unit (the relation on the last),
    and the symbols get their spaces and dots: "1Nm *s" reads "1 N·m·s"."""
    q, sym, name, unit, rel = (c.strip() for c in r)
    q = q.rstrip('*').rstrip()
    sym = sym.replace(';', ',')

    def tidy_units(c):
        out = []
        for part in re.split(r'(\$[^$]*\$)', c):
            if part.startswith('$'):
                part = re.sub(r'(\d)([A-Za-z])', r'\1\\ \2', part)  # "1000L" in a formula
                part = re.sub(r'\}([A-Za-z])', r'}\\ \1', part)  # "10^{5}Pa"
                part = re.sub(r'(?<![\\A-Za-z])(N|W|A|V)(m|s)\b', r'\1\\ *\2', part)  # "\frac{As}{m^{2}}"
            else:
                part = re.sub(r'\s*\*\s*', '·', part)
                part = re.sub(r'(\d)([A-Za-zΩ°])', r'\1 \2', part)
                part = re.sub(r'\b(N|W|A|V)(m|s)\b', r'\1·\2', part)  # N·m, W·s, A·s, V·s
                part = re.sub(r'\s*=\s*', ' = ', part)
                part = re.sub(r'(\d)$', r'\1 ', part)  # "1$\Omega$": the unit is the formula after it
            out.append(part)
        return re.sub(r' {2,}', ' ', ''.join(out)).strip()
    unit, rel = tidy_units(unit), tidy_units(rel)
    names, units = name.split(';'), unit.split(';')
    if len(names) > 1 and len(names) == len(units):
        return [[q, sym, n.strip(), u.strip(), rel if i == len(names) - 1 else '--'] for i, (n, u) in enumerate(zip(names, units))]
    return [[q, sym, name, unit, rel]]


table_lines = []
for tb in tables:
    title = fix('*', tb['title'])
    short = SHORT.get(title, title)
    table_lines.append(['X', slug(title), title, '', short, ''])
    for n in tb['notes']:
        table_lines.append(['N', *cell_pair(n)])
    for g in tb['groups']:
        if not g['rows']:
            continue
        if g['caption']:
            table_lines.append(['G', *cell_pair(g['caption'])])
        if g['head']:
            table_lines.append(['H'] + [x for c in g['head'] for x in cell_pair(c)])
        for r in (unit_rows(r) for r in g['rows']) if title == UNITS_TABLE else ([r] for r in g['rows']):
          for r in r:
            cells = [cell_pair(c) for c in r]
            # the name a row starts with, as a name: "Elektrische Feldkonstante"; "n 1" stays a nuclide
            if cells and re.search(r'[a-zäöü]{4,}', cells[0][0]):
                cells[0] = tuple(title_case(x) for x in cells[0])
            table_lines.append(['R'] + [x for c in cells for x in c])

# --- what can be worked out ---

UNITS = set('''m m2 m3 kg s mps mps2 N J W Pa K dK deg Hz radps V A Ohm C Fd H T Wb mol molpL molpLs kgpm3 1 Npm kgm2 Nm Js Ns
Pas Vpm Apm Cpm2 Wpm2 Ohmm JpkgK Jpkg WpmK pK Gy Sv Bq pm pm3 m3pC ps kgpmol m3pmol JpmolK Cpmol JpK Jpmol dist
Nm2pkg2 AspVm VspAm Wpm2K4 mK pmol Lpmolcm'''.split())
FUNCTIONS = {'sqrt', 'sin', 'cos', 'tan', 'asin', 'acos', 'atan', 'exp', 'ln', 'lg', 'abs', 'pi'}


def sym_name(tex):
    """A legend symbol as a quantity's name: F_{G} → F_G, \\rho → rho, \\mathrm{\\Delta}E → DeltaE."""
    t = re.sub(r'\\(mathrm|mathbf|overrightarrow|overline)\{([^{}]*)\}', r'\2', tex)
    return t.replace('\\ ', '').replace('{', '').replace('}', '').replace('\\', '').replace(' ', '')


legends, formula_count = {}, {}
eid = None
for l in lines:
    if l[0] == 'E':
        eid = l[1]
        legends[eid], formula_count[eid] = {}, 0
    elif l[0] == 'F':
        formula_count[eid] += 1
    elif l[0] == 'L':
        legends[eid].setdefault(sym_name(l[1]), (l[1], l[2], l[3], l[4]))

solve_lines, problems = [], []
for row in tsv('formulas_solve.tsv', 5):
    sid, idx, eq, qs, names = row
    if sid not in formula_count or not idx.isdigit() or int(idx) >= formula_count[sid]:
        problems.append(f'{sid} {idx}: no such formula')
        continue
    if eq.count('=') != 1:
        problems.append(f'{sid}: {eq}: one "=" please')
    given = {}
    for part in [n for n in names.split(';') if n]:
        name, _, rest = part.partition('=')
        tex, de = (rest.split('|') + ['', ''])[:2]
        given[name.strip()] = (tex, de)
    quantities = []
    for q in qs.split():
        q, _, legend = q.partition('@')
        q, _, default = q.partition('=')
        name, _, unit = q.partition(':')
        if unit not in UNITS and not (unit.startswith("'") and unit.endswith("'")):
            problems.append(f'{sid}: unit {unit}')
        if name in given:
            tex, de = given[name]
            tex = tex or name
        elif (legend or name) in legends[sid]:
            tex, _, de, _ = legends[sid][legend or name]
        else:
            problems.append(f'{sid}: {name} is in no legend; name it')
            continue
        quantities.append('\u00a6'.join([name, unit, default, tex, '', de, '']))
    used = set(re.findall(r'[A-Za-z][A-Za-z0-9_]*', re.sub(r'\d+(\.\d+)?e-?\d+', '', eq))) - FUNCTIONS
    declared = {o.split('\u00a6')[0] for o in quantities}
    if used != declared:
        problems.append(f'{sid}: {eq}: uses {sorted(used - declared)}, never uses {sorted(declared - used)}')
    solve_lines.append(['S', sid, idx, eq] + quantities)
if problems:
    sys.exit('formulas_solve.tsv:\n  ' + '\n  '.join(problems))

unused = [FIXES[i] for i in range(len(FIXES)) if i not in used_fixes]
if unused:
    print('unused fixes:', unused, file=sys.stderr)
with open(os.path.join(out, 'formulas.tsv'), 'w', encoding='utf-8') as f:
    for l in lines:
        if any('\t' in c or '\n' in c for c in l):
            sys.exit(f'tab in {l}')
        f.write('\t'.join(l) + '\n')
with open(os.path.join(out, 'formula_solve.tsv'), 'w', encoding='utf-8') as f:
    for l in solve_lines:
        f.write('\t'.join(l) + '\n')
with open(os.path.join(out, 'formula_tables.tsv'), 'w', encoding='utf-8') as f:
    for l in table_lines:
        if any('\t' in c or '\n' in c for c in l):
            sys.exit(f'tab in {l}')
        f.write('\t'.join(l) + '\n')
with open(os.path.join(out, 'electronegativity.tsv'), 'w', encoding='utf-8') as f:
    for zn in sorted(en_values):
        f.write(f'{zn}\t{en_values[zn]}\n')
print(len(solve_lines), 'relations to work out,', len(tables), 'tables,', sum(1 for l in table_lines if l[0] == 'R'), 'rows,', len(en_values), 'electronegativities,', len(entries), 'entries,', sum(1 for l in lines if l[0] == 'F'), 'formulas,', sum(1 for l in lines if l[0] == 'L'), 'legend lines')
