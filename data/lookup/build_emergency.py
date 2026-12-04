"""Emergency numbers per country → emergency.tsv: iso, police, ambulance, fire, extras ("kind=number;…").

Source: English Wikipedia "List of emergency telephone numbers" (CC BY-SA 4.0). Every main number is
checked against libphonenumber's ShortNumberMetadata emergency patterns (Apache 2.0); disagreements are
printed for review and a number is kept only if libphonenumber confirms it. Where it confirms none of a country's
numbers (a new 112 or 911 that libphonenumber doesn't know yet, as in Ghana or Peru), Wikipedia's are kept and
printed. Per-service numbers named in the notes ("Police – 191") are added where libphonenumber confirms them.
"""
import json, os, re, sys
import xml.etree.ElementTree as ET
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import wikitable as w

D, OUT = sys.argv[1], sys.argv[2]
from pathlib import Path as _P; sys.path.insert(0, str(_P(__file__).resolve().parents[1])); import provenance  # data/provenance.py
provenance.record('libphone-short', f'{D}/dl/ShortNumberMetadata.xml')
text = json.load(open(f'{D}/wiki/EMERGENCY.json'))['query']['pages'][0]['revisions'][0]['slots']['main']['content']
names = {}
for line in open(f'{D}/dl/country_names.tsv'):
    iso, name = line.rstrip('\n').split('\t')
    names[name.lower()] = iso
    names[name.lower().replace('&', 'and').replace('st. ', 'saint ')] = iso
ALIAS = {'czech republic': 'CZ', 'ivory coast': 'CI', "côte d'ivoire": 'CI', 'republic of ireland': 'IE', 'ireland': 'IE',
         'vatican city': 'VA', 'turkey': 'TR', 'türkiye': 'TR', 'the gambia': 'GM', 'gambia': 'GM',
         'democratic republic of the congo': 'CD', 'dr congo': 'CD', 'republic of the congo': 'CG', 'congo': 'CG',
         'east timor': 'TL', 'timor-leste': 'TL', 'cape verde': 'CV', 'eswatini': 'SZ', 'swaziland': 'SZ',
         'federated states of micronesia': 'FM', 'micronesia': 'FM', 'palestine': 'PS', 'state of palestine': 'PS',
         'hong kong': 'HK', 'macau': 'MO', 'macao': 'MO', 'taiwan': 'TW', 'kosovo': 'XK', 'north korea': 'KP', 'south korea': 'KR',
         'united states': 'US', 'united kingdom': 'GB', 'russia': 'RU', 'the bahamas': 'BS', 'bahamas': 'BS', 'myanmar': 'MM', 'burma': 'MM',
         'são tomé and príncipe': 'ST', 'sao tome and principe': 'ST', 'saint kitts and nevis': 'KN', 'saint lucia': 'LC',
         'saint vincent and the grenadines': 'VC', 'brunei': 'BN', 'laos': 'LA', 'syria': 'SY', 'iran': 'IR', 'vietnam': 'VN',
         'moldova': 'MD', 'bosnia and herzegovina': 'BA', 'north macedonia': 'MK', 'curaçao': 'CW', 'curacao': 'CW',
         'faroe islands': 'FO', 'greenland': 'GL', 'åland': 'AX', 'aland islands': 'AX', 'united states virgin islands': 'VI',
         'british virgin islands': 'VG', 'united states of america': 'US', "people's republic of china": 'CN', 'republic of china': 'TW',
         'republic of congo': 'CG', 'democratic republic of congo': 'CD', 'turks and caicos': 'TC', 'ascension island': 'AC', 'falkland islands': 'FK', 'guernsey': 'GG', 'jersey': 'JE', 'isle of man': 'IM'}

# libphonenumber: emergency number pattern per territory
emerg = {}
for te in ET.parse(f'{D}/dl/ShortNumberMetadata.xml').getroot().iter('territory'):
    e = te.find('emergency')
    if e is not None and e.find('nationalNumberPattern') is not None:
        emerg[te.get('id')] = re.compile(re.sub(r'\s+', '', e.find('nationalNumberPattern').text))

SERVICE = r'(police|ambulance[^–:-]*|fire)\s*[–:-]\s*'  # a note naming one of the three services

EXTRA = [  # (kind, words that name it in the notes)
    ('mountain', r'mountain'), ('sea', r'coast ?guard|sea rescue|maritime|search and rescue at sea'), ('tourist', r'tourist'),
    ('doctor', r'doctor|physician|medical (?:on call|advice)|non-emergency medical'), ('poison', r'poison'), ('gas', r'\bgas\b'),
]


def numbers(cell, spaced=False):
    """The numbers in a cell's bold text, also "112 or 192" and a link such as [[9-1-1 (Philippines)|911]]."""
    out = []
    for bold in re.findall(r"'''(.*?)'''", cell):
        bold = re.sub(r'<ref[^>]*/>|<ref.*?</ref>', '', bold)
        bold = re.sub(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]', r'\1', bold)
        for part in re.split(r'\s+or\s+|/|,', bold):
            if re.fullmatch(r'\s*(\d[\d \-]*\d|\d)\s*', part):
                out.append(' '.join(part.split()) if spaced else re.sub(r'[\s-]', '', part))
    return out


rows, problems = {}, []
for body in re.findall(r'^\{\|.*?^\|\}', text, flags=re.S | re.M):
    for raw in re.split(r'^\|-.*$', body, flags=re.M)[1:]:
        m = re.search(r'\{\{\s*(?:[Ff]lag(?:country|icon)?|[Ff]lagu)\s*\|\s*([^|}]+)', raw)
        if not m:
            continue
        name = m.group(1).strip()
        iso = ALIAS.get(name.lower()) or names.get(name.lower())
        if not iso:
            problems.append(f'? no ISO for {name}')
            continue
        lines = [l for l in raw.split('\n') if l.startswith('|')]
        cells = []
        for l in lines[1:]:
            span = re.search(r'colspan\s*=\s*"?(\d)', l)
            content = l.split('|', 2)[-1] if re.match(r'^\|\s*[a-z]+\s*=', l) or 'colspan' in l or 'align' in l else l[1:]
            cells += [content] * (int(span.group(1)) if span else 1)
        if len(cells) < 3:
            continue
        # longer "numbers" are dates out of a citation
        police, amb, fire = ([n for n in numbers(c) if len(n) <= 6] for c in cells[:3])
        notes = cells[3] if len(cells) > 3 else ''
        extras, noted = [], {'police': [], 'ambulance': [], 'fire': []}
        for part in re.split(r';|\n|<br\s*/?>', notes):
            ns = numbers(part, spaced=True)
            if not ns:
                continue
            label = w.plain(re.sub(r"'''.*", '', part)).lower()
            service = re.fullmatch(SERVICE, label.strip() + ' ')
            if service:
                noted['police' if service.group(1) == 'police' else 'fire' if service.group(1) == 'fire' else 'ambulance'] += [re.sub(r'[\s-]', '', n) for n in ns]
                continue
            for kind, rx in EXTRA:
                if re.search(rx, label):
                    # the service's own number, not a general one beside it ("112 or 195")
                    extras.append((kind, next((n for n in ns if n not in ('112', '911', '999')), ns[0])))
                    break
        mains = {n for n in police + amb + fire}
        bad = [n for n in mains if iso in emerg and not emerg[iso].fullmatch(n)]
        if bad:
            problems.append(f'{iso} {name}: not emergency in libphonenumber: {bad} (police {police} amb {amb} fire {fire})')
        confirmed = lambda n: iso not in emerg or bool(emerg[iso].fullmatch(n))
        if any(confirmed(n) for n in mains):
            police, amb, fire = ([n for n in x if confirmed(n)] for x in (police, amb, fire))
        elif mains:
            problems.append(f'{iso} {name}: kept unconfirmed {police} {amb} {fire}')
        # the services' own numbers from the notes, after the general one
        police, amb, fire = (x + [n for n in noted[k] if confirmed(n) and iso in emerg and n not in x]
                             for x, k in ((police, 'police'), (amb, 'ambulance'), (fire, 'fire')))
        # a service left without a number: 112 where libphonenumber confirms it
        general = [n for n in ('112', '911', '999') if any(n in x for x in (police, amb, fire))]
        if general and (police or amb or fire):
            police, amb, fire = (x or [general[0]] for x in (police, amb, fire))
        if not (police or amb or fire):
            continue
        rows[iso] = (police, amb, fire, extras)

with open(OUT, 'w') as f:
    for iso in sorted(rows):
        p, a, fi, ex = rows[iso]
        f.write('\t'.join([iso, ' '.join(p), ' '.join(a), ' '.join(fi), ';'.join(f'{k}={n}' for k, n in dict(ex).items())]) + '\n')
print(len(rows), 'countries')
print('\n'.join(problems))
