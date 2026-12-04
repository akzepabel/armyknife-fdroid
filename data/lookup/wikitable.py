"""Minimal wikitext table parser: tables → header + rows of plain-text cells, rowspans filled in."""
import re


def plain(s):
    s = re.sub(r'<ref[^>]*/>', '', s)
    s = re.sub(r'<ref[^>]*>.*?</ref>', '', s, flags=re.S)
    s = re.sub(r'<!--.*?-->', '', s, flags=re.S)
    s = re.sub(r'<br\s*/?>', ' ', s)
    s = re.sub(r'<[^>]+>', '', s)
    # templates: keep the last plain argument of simple ones like {{lang|pl|Kraków}}, drop the rest
    for _ in range(3):
        s = re.sub(r'\{\{(?:lang|Lang|lang-[a-z]+|Sprache|nowrap|Nowrap|nobr|Nobr)\|(?:[^{}|]*\|)?([^{}|]*)\}\}', r'\1', s)
        s = re.sub(r'\{\{[^{}]*\}\}', '', s)
    s = re.sub(r'\[\[(?:Datei|File|Bild|Image):[^\]]*\]\]', '', s)
    s = re.sub(r'\[\[[^\]|]*\|([^\]]*)\]\]', r'\1', s)
    s = re.sub(r'\[\[(?:[^\]#]*#)?([^\]]*)\]\]', r'\1', s)  # [[Steinfurt#Burgsteinfurt]]: the section names the place
    s = re.sub(r'\[https?://\S+\s([^\]]*)\]', r'\1', s)
    s = s.replace("'''", '').replace("''", '')
    s = s.replace('&nbsp;', ' ').replace('&#160;', ' ')
    return re.sub(r'\s+', ' ', s).strip()


def _cells(line, sep):
    # "| a || b" or "! a !! b"; drop attribute parts "style=... | text"
    out = []
    for part in re.split(r'\s*' + re.escape(sep * 2) + r'\s*', line[1:]):
        attrs, text = '', part
        m = re.match(r'^([^|\[{]*?=[^|\[{]*)\|(?!\|)(.*)$', part)
        if m:
            attrs, text = m.group(1), m.group(2)
        out.append((attrs, text))
    return out


def tables(text):
    result = []
    for body in re.findall(r'^\{\|.*?^\|\}', text, flags=re.S | re.M):
        rows, header, cur = [], [], None
        for raw in body.split('\n')[1:-1]:
            line = raw.strip()
            if line.startswith('|+'):
                continue
            if line.startswith('|-'):
                cur = None
                continue
            if line.startswith('!'):
                header += [plain(t) for _, t in _cells(line, '!')]
                continue
            if line.startswith('|'):
                if cur is None:
                    cur = []
                    rows.append(cur)
                cur += _cells(line, '|')
            elif cur:
                a, t = cur[-1]
                cur[-1] = (a, t + ' ' + line)
        # fill rowspans
        out, carry = [], {}
        for r in rows:
            row, i, j = [], 0, 0
            while j < len(r) or i in carry:
                if i in carry:
                    txt, left = carry[i]
                    row.append(txt)
                    carry[i] = (txt, left - 1)
                    if left - 1 == 0:
                        del carry[i]
                else:
                    a, t = r[j]
                    j += 1
                    txt = plain(t)
                    m = re.search(r'rowspan\s*=\s*"?(\d+)', a)
                    if m and int(m.group(1)) > 1:
                        carry[i] = (txt, int(m.group(1)) - 1)
                    row.append(txt)
                i += 1
            out.append(row)
        result.append((header, out))
    return result
