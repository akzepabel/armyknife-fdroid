"""build_banks.py blz.csv oenb.csv six.csv banks.tsv: the banks of Germany, Austria and Switzerland.

blz.csv is the Bundesbank's Bankleitzahlen file (bundesbank.de, "Download Bankleitzahlen", CSV), oenb.csv the OeNB's
SEPA-Verzeichnis (oenb.at/docroot/downloads_observ/sepa-zv-vz_gesamt.csv), six.csv the SIX Bank Master
(api.six-group.com/api/epcd/bankmaster/v3/bankmaster_V3.csv; it has Liechtenstein's banks too).
Out: list (DE, AT, CH), code as the list writes it, name, postcode, place, country of the address, BICs joined by ",".
A German bank's branches share its code and add only BICs; they get no row of their own.
"""
import csv, sys

blz, oenb, six, out = sys.argv[1:5]
from pathlib import Path as _P; sys.path.insert(0, str(_P(__file__).resolve().parents[1])); import provenance  # data/provenance.py
provenance.record('oenb-banks', oenb)
provenance.record('six-banks', six)
rows = []

# Bankleitzahl;Merkmal;Bezeichnung;PLZ;Ort;Kurzbezeichnung;PAN;BIC;…; Merkmal 1 is the bank itself
lines = open(blz, encoding='cp1252').read().splitlines()
de = {}
bics = {}
for r in csv.reader(lines[1:], delimiter=';'):
    bics.setdefault(r[0], [])
    if r[7].strip() and r[7] not in bics[r[0]]:
        bics[r[0]].append(r[7])
    if r[1] == '1':
        de[r[0]] = r
for code, r in de.items():
    # its own BIC first
    own = [b for b in bics[code] if b == r[7]] + [b for b in bics[code] if b != r[7]]
    rows.append(['DE', code, r[2].strip(), r[3], r[4].strip(), 'DE', ','.join(own)])

# a notice, then Kennzeichen;Identnummer;Bankleitzahl;…;Bankenname;Straße;PLZ;Ort;…;SWIFT-Code;…
lines = open(oenb, encoding='cp1252').read().splitlines()
head = next(i for i, l in enumerate(lines) if l.startswith('Kennzeichen'))
table = list(csv.reader(lines[head:], delimiter=';'))
c = {n: i for i, n in enumerate(table[0])}
for r in table[1:]:
    if len(r) > c['SWIFT-Code'] and r[c['Bankleitzahl']].strip():
        rows.append(['AT', r[c['Bankleitzahl']].strip(), r[c['Bankenname']].strip(), r[c['PLZ']].strip(), r[c['Ort']].strip(), 'AT', r[c['SWIFT-Code']].strip()])

table = list(csv.reader(open(six, encoding='utf-8-sig').read().splitlines(), delimiter=';'))
c = {n: i for i, n in enumerate(table[0])}
n = 'Name of bank/institution'
for r in table[1:]:
    # an IID that has merged into another carries no name of its own
    if len(r) > c['BIC'] and r[c[n]].strip():
        rows.append(['CH', r[0].strip(), r[c[n]].strip(), r[c['Post Code']].strip(), r[c['Town Name']].strip(), r[c['Country']].strip() or 'CH', r[c['BIC']].strip()])

if any('\t' in cell or '\n' in cell for row in rows for cell in row):
    sys.exit('a tab or line break in a field')
with open(out, 'w', encoding='utf-8', newline='\n') as f:
    for row in rows:
        f.write('\t'.join(row) + '\n')
for s in ('DE', 'AT', 'CH'):
    print(s, sum(1 for r in rows if r[0] == s), 'rows,', sum(1 for r in rows if r[0] == s and not r[6]), 'without a BIC')
