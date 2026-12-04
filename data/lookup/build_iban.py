"""build_iban.py iban.wiki iban_formats.tsv: every country's IBAN length and fields.

iban.wiki is English Wikipedia "International Bank Account Number" (wikitext, or the API's JSON answer), whose table
"formats by country" follows SWIFT's IBAN Registry. Out: country code, length, the fields after the check digits as
letter and count, "b8 c10": b bank, s branch, c account, x national check digits, o anything else.
"""
import json, re, sys

src, out = sys.argv[1:3]
text = open(src, encoding='utf-8').read()
if text.lstrip().startswith('{'):
    text = json.loads(text)['query']['pages'][0]['revisions'][0]['slots']['main']['content']

start = text.index('International Bank Account Number formats by country')
rows = []
problems = 0
for row in text[start:text.index('\n|}', start)].split('\n|-')[2:]:
    cells = re.split(r'\n\|\s*', row)
    length = re.search(r'\d+', cells[2])
    fields = re.search(r'<code>(.*?)</code>', row)
    if not length or not fields:
        continue
    # coloured runs, and letters outside them that have no colour of their own (Ireland's "qqqq", Costa Rica's "0")
    runs = re.findall(r'\{\{color\|\w+\|([^}]*)\}\}|([^{}\s\']+)', fields.group(1))
    # the country and the check digits come first ("AL", "kk"; a few countries print their fixed check digits)
    cc = runs[0][0]
    parts = []
    for coloured, plain in runs[2:]:
        for ch in (coloured or plain).replace(' ', ''):
            kind = ch if coloured and ch in 'bscx' else 'o'
            if parts and parts[-1][0] == kind:
                parts[-1][1] += 1
            else:
                parts.append([kind, 1])
    total = 4 + sum(n for _, n in parts)
    if not re.fullmatch('[A-Z]{2}', cc) or total != int(length.group()):
        print('skipped', cc, length.group(), fields.group(1)[:80])
        problems += 1
        continue
    rows.append([cc, length.group(), ' '.join(f'{k}{n}' for k, n in parts)])

with open(out, 'w', encoding='utf-8', newline='\n') as f:
    for r in sorted(rows):
        f.write('\t'.join(r) + '\n')
print(len(rows), 'countries,', problems, 'skipped')
