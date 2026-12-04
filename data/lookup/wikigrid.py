"""Wikitext tables as grids: rows of cells, colspan and rowspan filled in. No network."""
import re

def _split_cells(line, sep):
    # a cell line "| a || b" or "! a !! b"; cells may carry "attrs | content"
    body = line[1:]
    parts = re.split(r'\|\||!!' if sep == '!' else r'\|\|', body)
    return parts

def _attr_content(cell):
    # "style=..|content" -> (attrs, content); ignore pipes inside templates/links
    depth = 0; i = 0
    while i < len(cell):
        if cell.startswith('{{', i) or cell.startswith('[[', i): depth += 1; i += 2; continue
        if cell.startswith('}}', i) or cell.startswith(']]', i): depth -= 1; i += 2; continue
        if cell[i] == '|' and depth == 0:
            attrs = cell[:i]
            if '=' in attrs or attrs.strip() == '':
                return attrs, cell[i + 1:]
            return '', cell
        i += 1
    return '', cell

def tables(text):
    """Every innermost {| … |} table (layout tables holding others are skipped), as raw text."""
    out = []; stack = []
    for m in re.finditer(r'^\{\||^\|\}', text, re.M):
        if m.group().startswith('{|'):
            stack.append([m.start(), False])
        elif stack:
            start, nested = stack.pop()
            if stack: stack[-1][1] = True
            if not nested: out.append(text[start:m.end()])
    return out

def grid(table):
    """Rows of (is_header, content) with spans expanded."""
    rows = []; cur = None; pending = {}
    lines = table.split('\n')
    cells_raw = []
    for line in lines[1:]:
        if line.startswith('|-') or line.startswith('|}'):
            if cur is not None: cells_raw.append(cur)
            cur = []
            continue
        if line.startswith('|+'): continue
        if cur is None: cur = []
        if line.startswith('!') or line.startswith('|'):
            head = line.startswith('!')
            for c in _split_cells(line, '!' if head else '|'):
                cur.append([head, c])
        elif cur:
            cur[-1][1] += '\n' + line
    out = []; spans = {}
    for raw in cells_raw:
        row = []; col = 0; it = iter(raw)
        queue = list(raw)
        while queue or col in spans:
            if col in spans:
                n, val = spans[col]
                row.append(val)
                if n > 1: spans[col] = (n - 1, val)
                else: del spans[col]
                col += 1; continue
            head, c = queue.pop(0)
            attrs, content = _attr_content(c)
            cs = int(re.search(r'colspan\s*=\s*"?(\d+)', attrs).group(1)) if 'colspan' in attrs else 1
            rs = int(re.search(r'rowspan\s*=\s*"?(\d+)', attrs).group(1)) if 'rowspan' in attrs else 1
            for k in range(cs):
                row.append((head, content.strip()))
                if rs > 1: spans[col] = (rs - 1, (head, content.strip()))
                col += 1
        out.append(row)
    return out

IPA_T = re.compile(r'\{\{(IPAblink|IPAslink|IPAlink|IPA link|IPA)\|([^{}]*?)\}\}')
LANG = re.compile(r'^[a-z]{2,3}(-[A-Za-z]+)?$')

def unlink(s):
    """[[target|shown]] -> shown, [[x]] -> x."""
    return re.sub(r'\[\[(?:[^\[\]|]*\|)?([^\[\]]*)\]\]', r'\1', s)

NOTES = ('refn', 'efn', 'efn-ua', 'efn-la', 'sfn', 'harvnb', 'cn', 'Cn', 'citation needed', 'r')

def strip_refs(cell):
    """Without <ref>s and note or citation templates, nested ones included."""
    cell = re.sub(r'<ref[^>]*/>|<ref[^>]*>.*?</ref>', '', cell, flags=re.S)
    out = []; i = 0
    while i < len(cell):
        m = re.match(r'\{\{\s*([^|{}]+?)\s*[|}]', cell[i:])
        if m and m.group(1) in NOTES:
            depth = 0; j = i
            while j < len(cell):
                if cell.startswith('{{', j): depth += 1; j += 2; continue
                if cell.startswith('}}', j):
                    depth -= 1; j += 2
                    if depth == 0: break
                    continue
                j += 1
            i = j; continue
        out.append(cell[i]); i += 1
    return ''.join(out)

def ipa(cell):
    """The IPA a cell shows, in order: {{IPAblink|ɐ|a}} shows a; {{IPA|[ks]}} shows ks; {{IPA|ru|a}} shows a."""
    seen = []
    cell = unlink(strip_refs(cell)).replace('&nbsp;', '')
    # sounds named as context ("[ɣ] before [a], [o]") aren't the letter's
    cell = re.sub(r'\b(?:before|after)\b[^;\n<]*', '', cell)
    for name, args in IPA_T.findall(cell):
        parts = [a for a in args.split('|') if '=' not in a]
        if name == 'IPA':
            if len(parts) > 1 and LANG.match(parts[0]): parts = parts[1:]
            v = parts[0] if parts else ''
        else:
            v = parts[1] if len(parts) > 1 and parts[1] else (parts[0] if parts else '')
        v = v.strip().strip('[]/').strip()
        for one in [x.strip().strip('[]/') for x in re.split(r'\s*[,~]\s*|\s+', v)]:
            if one and one != '∅' and one not in seen: seen.append(one)
    if not seen:
        # a bare transcription: "[<nowiki/>[[…|χ]]]" or "/x/"
        plain = re.sub(r'<nowiki\s*/>|\{\{[^{}]*\}\}|<[^>]+>', '', cell).strip()
        m = re.fullmatch(r'[\[/]\s*([^\[\]/]+?)\s*[\]/]', plain)
        if m: seen.append(m.group(1))
    return seen
