"""build_plugs.py WIKI_JSON NAMES_TSV plugs.tsv: plug types, voltage and frequency per country, from English Wikipedia's
"Mains electricity by country" (CC BY-SA 4.0, credited in the app) saved by wiki_fetch.py; NAMES_TSV is
`java CountryNames.java` (ISO → English name).

plugs.tsv: ISO, plug types (letters, comma-separated), household voltage ("230"; Brazil "127, 220"), frequencies ("50").
Every country name the table has that isn't matched is printed.
"""
import json, re, sys
sys.path.insert(0, __import__('os').path.dirname(__file__))
import wikitable as w

SRC, NAMES, OUT = sys.argv[1:4]
text = json.load(open(SRC))['text']
iso = {name: code for code, name in (l.rstrip('\n').split('\t') for l in open(NAMES, encoding='utf-8'))}
# Wikipedia's names that differ from Java's
ALIAS = {'Czech Republic': 'CZ', 'Ivory Coast': 'CI', "Côte d'Ivoire": 'CI', 'Democratic Republic of the Congo': 'CD', 'Republic of the Congo': 'CG',
         'East Timor': 'TL', 'Timor-Leste': 'TL', 'Eswatini': 'SZ', 'Swaziland': 'SZ', 'Federated States of Micronesia': 'FM', 'Micronesia': 'FM',
         'Hong Kong': 'HK', 'Macau': 'MO', 'Macao': 'MO', 'Myanmar': 'MM', 'Burma': 'MM', 'North Korea': 'KP', 'South Korea': 'KR',
         'Palestine': 'PS', 'State of Palestine': 'PS', 'Russia': 'RU', 'São Tomé and Príncipe': 'ST', 'Sao Tome and Principe': 'ST',
         'The Bahamas': 'BS', 'Bahamas': 'BS', 'The Gambia': 'GM', 'Gambia': 'GM', 'United States': 'US', 'United Kingdom': 'GB',
         'Vatican City': 'VA', 'Vietnam': 'VN', 'Laos': 'LA', 'Syria': 'SY', 'Iran': 'IR', 'Moldova': 'MD', 'Taiwan': 'TW', 'Tanzania': 'TZ',
         'Venezuela': 'VE', 'Bolivia': 'BO', 'Brunei': 'BN', 'Cape Verde': 'CV', 'Curaçao': 'CW', 'Falkland Islands': 'FK', 'Kosovo': 'XK',
         'North Macedonia': 'MK', 'Turkey': 'TR', 'Türkiye': 'TR', 'Saint Kitts and Nevis': 'KN', 'Saint Lucia': 'LC',
         'Saint Vincent and the Grenadines': 'VC', 'Saint Pierre and Miquelon': 'PM', 'Saint Helena': 'SH', 'Sint Maarten': 'SX',
         'British Virgin Islands': 'VG', 'United States Virgin Islands': 'VI', 'U.S. Virgin Islands': 'VI', 'Wallis and Futuna': 'WF',
         'Réunion': 'RE', 'Caribbean Netherlands': 'BQ', 'Bonaire': 'BQ', 'Pitcairn Islands': 'PN', 'Turks and Caicos Islands': 'TC',
         'Cocos (Keeling) Islands': 'CC', 'Åland': 'AX', 'Svalbard': 'SJ', 'Saint Barthélemy': 'BL', 'Saint Martin': 'MF',
         'Collectivity of Saint Martin': 'MF', 'Western Sahara': 'EH', 'Northern Cyprus': None, 'Abkhazia': None, 'South Ossetia': None,
         'Transnistria': None, 'Somaliland': None, 'Artsakh': None, 'Sahrawi Arab Democratic Republic': 'EH', 'Guinea-Bissau': 'GW',
         'Republic of Ireland': 'IE', 'Antigua and Barbuda': 'AG', 'Congo, Republic of the': 'CG',
         'Congo, Democratic Republic of the': 'CD', 'Saint Helena, Ascension and Tristan da Cunha': 'SH', 'Trinidad and Tobago': 'TT',
         'US Virgin Islands': 'VI', 'Ireland': 'IE', 'Georgia': 'GE', 'Netherlands': 'NL', 'Kyrgyzstan': 'KG', 'Bosnia and Herzegovina': 'BA'}

out, unmatched = {}, []
table = text[text.index('! Country or territory'):]
table = table[:table.index('\n|}')]
for row in re.split(r'\n\|-[^\n]*\n', table)[1:]:
    cells = []
    for line in row.split('\n'):
        if line.startswith('|') or line.startswith('!'):
            cells.append(line[1:].strip())
        elif cells:
            cells[-1] += ' ' + line.strip()
    if len(cells) < 5:
        continue
    m = re.search(r'\{\{flag(?:country)?\|([^|}]+)', cells[0])
    name = m.group(1).strip() if m else w.plain(cells[0])
    code = ALIAS[name] if name in ALIAS else iso.get(name)
    if not code:
        if name not in ALIAS:
            unmatched.append(name)
        continue
    plugs = sorted(set(re.findall(r'\b([A-O])\b', w.plain(cells[1]))))
    volts = []
    for v in re.findall(r'(\d{2,3})(?:/\d+)?\s*V\b', w.plain(cells[3])):
        if v not in volts:
            volts.append(v)
    hz = []
    for f in re.findall(r'(50|60)\s*Hz', w.plain(cells[4])):
        if f not in hz:
            hz.append(f)
    # the household voltage, listed first; the rest are three-phase or commercial (US 277 V). Brazil has both 127 and 220 V
    volts = volts if code == 'BR' else volts[:1]
    if plugs and code not in out:
        out[code] = (', '.join(plugs), ', '.join(volts), ', '.join(hz))
# Gaps in the article, filled by hand: Russia's voltage cell has no plain "230 V" (230 V, GOST 32144);
# Vatican City has no row and runs on Italy's grid.
VOLTS = {'RU': '230'}
SAME_AS = {'VA': 'IT'}
for code, v in VOLTS.items():
    if code in out and not out[code][1]:
        out[code] = (out[code][0], v, out[code][2])
for code, other in SAME_AS.items():
    if code not in out and other in out:
        out[code] = out[other]
print('no voltage:', [c for c in out if not out[c][1]], '· no frequency:', [c for c in out if not out[c][2]])
with open(OUT, 'w', encoding='utf-8') as f:
    for code in sorted(out):
        f.write('\t'.join((code,) + out[code]) + '\n')
print(len(out), 'countries; unmatched:', unmatched)
