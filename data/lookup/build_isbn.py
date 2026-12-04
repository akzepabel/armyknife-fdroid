"""build_isbn.py RangeMessage.xml isbn_ranges.tsv: the ISBN registration groups and how long each publisher's part is.

RangeMessage.xml is the International ISBN Agency's range file (isbn-international.org/export_rangemessage.xml).
Out: prefix digits (9783), the agency's name for the group, the rules as first-last:length,… over the seven digits after
the prefix; a length of 0 is a range not given out yet.
"""
import sys
import xml.etree.ElementTree as ET

src, out = sys.argv[1:3]
from pathlib import Path as _P; sys.path.insert(0, str(_P(__file__).resolve().parents[1])); import provenance  # data/provenance.py
provenance.record('isbn-range', src)
root = ET.parse(src).getroot()
rows = []
for g in root.find('RegistrationGroups').findall('Group'):
    rules = []
    for r in g.find('Rules').findall('Rule'):
        first, last = r.find('Range').text.split('-')
        rules.append(f"{first}-{last}:{r.find('Length').text}")
    rows.append([g.find('Prefix').text.replace('-', ''), g.find('Agency').text.strip(), ','.join(rules)])
with open(out, 'w', encoding='utf-8', newline='\n') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(len(rows), 'groups,', root.find('MessageDate').text)
