"""build_calling_codes.py PhoneNumberMetadata.xml calling_codes.tsv: each territory's calling code and the prefix for dialling abroad.

PhoneNumberMetadata.xml is Google libphonenumber's resources/PhoneNumberMetadata.xml (Apache 2.0). One row per `territory`
except 001 (non-geographic): ISO 3166 code, country calling code, the preferred international prefix where the file gives one (AU: 0011, BY: 8~10), else its international prefix.
"""
import sys
import xml.etree.ElementTree as ET

src, out = sys.argv[1:3]
from pathlib import Path as _P; sys.path.insert(0, str(_P(__file__).resolve().parents[1])); import provenance  # data/provenance.py
provenance.record('libphone-long', src)
rows = []
for t in ET.parse(src).getroot().iter('territory'):
    if t.get('id') != '001':
        rows.append((t.get('id'), t.get('countryCode'), t.get('preferredInternationalPrefix') or t.get('internationalPrefix') or ''))
with open(out, 'w', encoding='utf-8', newline='\n') as f:
    for r in sorted(rows):
        f.write('\t'.join(r) + '\n')
print(len(rows), 'territories')
