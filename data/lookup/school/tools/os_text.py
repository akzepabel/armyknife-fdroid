"""Readable text for an OpenStax paragraph (MathML -> linear TeX-ish)."""
import re, xml.etree.ElementTree as ET, json, os, sys
M = '{http://www.w3.org/1998/Math/MathML}'
def mm(e):
    t = e.tag.replace(M, '')
    k = [mm(c) for c in e]
    if t in ('mi', 'mn', 'mo', 'mtext'): return (e.text or '').strip()
    if t == 'mfrac': return '\\frac{%s}{%s}' % (k[0], k[1])
    if t == 'msup': return '%s^{%s}' % (k[0], k[1])
    if t == 'msub': return '%s_{%s}' % (k[0], k[1])
    if t == 'msubsup': return '%s_{%s}^{%s}' % (k[0], k[1], k[2])
    if t == 'msqrt': return '\\sqrt{%s}' % ''.join(k)
    if t == 'mroot': return '\\sqrt[%s]{%s}' % (k[1], k[0])
    if t in ('mover',): return '\\overline{%s}' % k[0] if len(k) > 1 and k[1] in ('¯', '―', '—', '_') else '%s' % ''.join(k)
    if t == 'mtable': return ' \\\\ '.join(mm(r) for r in e)
    if t in ('mtr',): return ' & '.join(mm(c) for c in e)
    if t == 'mspace': return ' '
    return ''.join(k)
def para_text(el):
    out = [el.text or '']
    for c in el:
        tag = c.tag.split('}')[1]
        if c.tag.startswith(M) and tag == 'math': out.append(' $' + mm(c).replace('  ', ' ') + '$ ')
        elif tag in ('title',): out.append('')
        elif tag == 'newline': out.append('\n')
        elif tag in ('figure', 'media', 'image'): out.append(' [FIGURE] ')
        else: out.append(para_text(c))
        out.append(c.tail or '')
    return re.sub(r'[ \t]+', ' ', ''.join(out)).strip()
