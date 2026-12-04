"""build_elements.py pubchem.csv elements.wiki elements.tsv: the 118 elements with their facts and German names.

pubchem.csv is PubChem's periodic table (pubchem.ncbi.nlm.nih.gov/rest/pug/periodictable/CSV; the atomic mass column is called AtomicWeight since 2026-11, AtomicMass before: both are read); elements.wiki is
German Wikipedia "Liste der chemischen Elemente" (index.php?title=…&action=raw), read for the German names only.
Out: number, symbol, English name, German name, atomic mass, PubChem's group block, state at room temperature (a * when only expected),
melting and boiling point in °C, density in g/cm³, electron configuration, year discovered; empty where PubChem
has nothing.
"""
import csv, re, sys

src, wiki, out = sys.argv[1:4]
from pathlib import Path as _P; sys.path.insert(0, str(_P(__file__).resolve().parents[1])); import provenance  # data/provenance.py
provenance.record('pubchem-elements', src)

# "| 26\n| style=… | Fe\n| style=… | [[Eisen]]…": number, symbol, name in the first table only
text = open(wiki, encoding='utf-8').read()
german = {}
# (a renamed element carries its old names struck through, a number a footnote: "104{{FN|7}}", "Rf<br /><s>Ku…")
for m in re.finditer(r'\|- style="text-align:center"\n\| (\d+)[^\n]*\n\|[^|\n]*\| (\w+)[^\n]*\n\|[^|\n]*\| ?\[\[([^|\]]*)', text):
    german.setdefault(int(m.group(1)), (m.group(2), re.sub(r' \(.*\)$', '', m.group(3))))  # [[Titan (Element)]]


def celsius(kelvin):
    if not kelvin:
        return ''
    c = float(kelvin) - 273.15
    return f'{c:.1f}'.rstrip('0').rstrip('.') if abs(c) < 1000 else f'{c:.0f}'


rows = []
for e in csv.DictReader(open(src, encoding='utf-8')):
    z = int(e['AtomicNumber'])
    sym, de = german.get(z, (None, None))
    if sym != e['Symbol']:
        sys.exit(f'{z}: Wikipedia has {sym}, PubChem {e["Symbol"]}')
    # "Expected to be a Solid": a * after the state
    state = e['StandardState'].replace('Expected to be a ', '').lower() + ('*' if 'Expected' in e['StandardState'] else '')
    rows.append([str(z), e['Symbol'], e['Name'], de, e.get('AtomicWeight') or e['AtomicMass'], e['GroupBlock'], state,
                 celsius(e['MeltingPoint']), celsius(e['BoilingPoint']), e['Density'], e['ElectronConfiguration'],
                 e['YearDiscovered']])
if len(rows) != 118:
    sys.exit(f'{len(rows)} elements')
with open(out, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(len(rows), 'elements;', 'blocks:', sorted({r[5] for r in rows}), 'states:', sorted({r[6] for r in rows}))
