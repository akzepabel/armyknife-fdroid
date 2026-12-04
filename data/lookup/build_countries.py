"""Builds country_codes.tsv for the app: iso2, iso3, internet domain, vehicle signs, IOC code, FIFA codes.

ISO 3166 from Java's Locale (dl/iso3.tsv, see README). Vehicle signs: English Wikipedia "International vehicle
registration code", current codes; IOC: German Wikipedia "Liste der IOC-Ländercodes" (current teams); FIFA:
German Wikipedia "FIFA-Ländercode" (all CC BY-SA 4.0). Several codes for one country are space-separated.
"""
import json, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import wikitable as w

D, OUT = sys.argv[1], sys.argv[2]
iso2to3 = dict(l.rstrip('\n').split('\t') for l in open(f'{D}/dl/iso3.tsv'))
iso3 = {v: k for k, v in iso2to3.items()}
# flag templates that aren't ISO alpha-3
iso3.update({'KOS': 'XK', 'TAN': 'TZ', 'NEP': 'NP', 'ENG': 'GB', 'SCO': 'GB', 'WAL': 'GB', 'NIR': 'GB', 'UK': 'GB', 'HON': 'HN', 'MGL': 'MN',
             'ROK': 'KR', 'TPE': 'TW', 'NCLfifa': 'NC', 'TAH': 'PF', 'CTA': 'CF', 'NL-BON': 'BQ'})
NAMED = {'Taiwan': 'TW', 'Kosovo': 'XK', 'Syria': 'SY'}
problems = []


def iso_of(template, dated=False):
    t = template.split('|')[0].strip()
    if dated:  # IOC: {{COG-1959}}, a flag of that year for a team that still competes
        t = re.sub(r'-\d{4}$', '', t)
    if t in iso3:
        return iso3[t]
    if re.fullmatch(r'[A-Z]{2}-[A-Z]{2}', t):  # {{US-AS}}: American Samoa
        return t[3:]
    if re.fullmatch(r'[A-Z]{2}', t) and t in iso2to3:
        return t
    return iso3.get(t)


def text(name):
    return json.load(open(f'{D}/wiki/{name}.json'))['text']


codes = {iso: {'vehicle': [], 'ioc': [], 'fifa': []} for iso in iso2to3}


def put(iso, kind, code):
    if iso in codes and code not in codes[iso][kind]:
        codes[iso][kind].append(code)


# vehicle signs: "|A\n|{{AUT}}\n|1911\n|…" in the "Current codes" table
signs = text('SIGNS')
current = signs[signs.index('== Current codes =='):signs.index('==Codes no longer in use==')]
for row in current.split('\n|-')[1:]:
    cells = [l[1:].strip() for l in row.strip().split('\n') if l.startswith('|') and not l.startswith('|}')]
    if len(cells) < 2:
        continue
    code = re.sub(r'\{\{[^}]*\}\}|<ref.*', '', cells[0]).strip()
    m = re.match(r'\{\{([A-Z]{2,3}(?:-[A-Z]{2})?)\}\}', cells[1])
    iso = iso_of(m.group(1)) if m else next((v for k, v in NAMED.items() if k in cells[1]), None)
    if iso and re.fullmatch(r'[A-Z]{1,3}', code):
        put(iso, 'vehicle', code)
    else:
        problems.append(f'vehicle? {code} {cells[1][:60]}')

# IOC: "| '''AFG''' || … '''{{AFG|Olympische Geschichte Afghanistans}}''' || seit 1936 ||"
for code, tpl, since in re.findall(r"^\|\s*'''([A-Z]{3})'''\s*\|\|[^\n]*?\{\{([^}|]+)[^}]*\}\}[^\n]*?\|\|\s*([^|\n]*)", text('IOC'), re.M):
    if not since.strip().startswith('seit'):
        continue
    iso = iso_of(tpl, dated=True)
    if iso:
        put(iso, 'ioc', code)
    else:
        problems.append(f'ioc? {code} {tpl}')

# FIFA: "|{{AFG}}\n|AFG", members and non-members, not the former codes
fifa = text('FIFA')
for tpl, code in re.findall(r'^\|\{\{([^}]+)\}\}\s*\n\|([A-Z]{3})\s*$', fifa[:fifa.index('== Ehemalige Ländercodes ==')], re.M):
    iso = iso_of(tpl)
    if iso:
        put(iso, 'fifa', code)
    else:
        problems.append(f'fifa? {code} {tpl}')

with open(OUT, 'w') as f:
    for iso in sorted(codes):
        c = codes[iso]
        domain = {'GB': '.uk', 'XK': ''}.get(iso, '.' + iso.lower())
        f.write('\t'.join([iso, iso2to3[iso] if iso != 'XK' else 'XKX', domain, ' '.join(c['vehicle']), ' '.join(c['ioc']), ' '.join(c['fifa'])]) + '\n')
print(len(codes), 'countries;', sum(1 for c in codes.values() if c['vehicle']), 'with vehicle signs,',
      sum(1 for c in codes.values() if c['ioc']), 'IOC,', sum(1 for c in codes.values() if c['fifa']), 'FIFA')
print('\n'.join(problems))
