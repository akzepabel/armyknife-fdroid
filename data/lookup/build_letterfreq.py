"""build_letterfreq.py letterfreq.wiki letterfreq.tsv: how often each letter a–z occurs in English and German text.

letterfreq.wiki is English Wikipedia "Letter frequency" (index.php?title=Letter_frequency&action=raw, CC BY-SA 4.0), its
table "Relative frequencies of letters in other languages": English (Lewand, Cryptological Mathematics) and German
(Beutelspacher, Kryptologie). Out: letter, English %, German %. The cipher guesser ranks candidates by these.
"""
import re, sys

src, out = sys.argv[1:3]
text = open(src, encoding='utf-8').read()
table = text[text.index('==Relative frequencies of letters in other languages=='):]
head = table[:table.index("|'''a'''")]
langs = re.findall(r'^!data-sort-type=number\|\[\[(\w+) language', head, re.M)
en, de = langs.index('English'), langs.index('German')
rows = re.findall(r"^\|'''([a-z])'''\n\|(.+)$", table, re.M)
with open(out, 'w', encoding='utf-8') as f:
    for letter, cells in rows:
        vals = [c.strip().rstrip('%') for c in cells.split('||')]
        f.write('%s\t%s\t%s\n' % (letter, vals[en], vals[de]))
print(len(rows), 'letters')
