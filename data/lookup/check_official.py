#!/usr/bin/env python3
"""check_official.py NAMES_TSV [WORK_DIR]: compare the country tables Army Knife ships (built from Wikipedia) with the
official lists, and print where they differ. It changes nothing; a difference is fixed in the builder.

  ship_ids.tsv MIDs        ITU, Table of Maritime Identification Digits   www.itu.int/gladapp/Allocation/MIDs
  ship_ids.tsv call series ITU, Table of allocation of call sign series   www.itu.int/gladapp/Allocation/CallSigns
  marks.tsv                ICAO, Supplement to Annex 7 (nationality marks as notified to ICAO)

ITU's and ICAO's own tables may be read, not shipped (ITU: personal and non-commercial use only), so they serve only as
this check. NAMES_TSV is `java CountryNames.java` (ISO → English name); official names it can't match are listed, and
OFFICIAL_ALIAS below takes them. WORK_DIR keeps the downloads (default: a temporary folder). Needs pdftotext.
"""
import html, os, re, subprocess, sys, tempfile, time, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from country_alias import ALIAS

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, 'app/src/main/assets/lookup')
UA = 'ArmyKnifeDataBuild/1.0 (build script)'
MIDS = 'https://www.itu.int/gladapp/Allocation/MIDs'
CALLS = 'https://www.itu.int/gladapp/Allocation/CallSigns'
ICAO = 'https://www.icao.int/sites/default/files/airnavigation/Nationality_Marks_unedited_en.pdf'

# ITU's and ICAO's formal names that neither Java nor country_alias.py knows
OFFICIAL_ALIAS = {
    'Korea': 'KR', "Democratic People's Republic of Korea": 'KP', 'Lao People\'s Democratic Republic': 'LA',
    'Iran': 'IR', 'Islamic Republic of Iran': 'IR', 'Syrian Arab Republic': 'SY', 'Russian Federation': 'RU',
    'United Kingdom of Great Britain and Northern Ireland': 'GB', 'United States of America': 'US', 'United States': 'US',
    'Viet Nam': 'VN', 'Republic of Türkiye': 'TR', 'Türkiye': 'TR', 'Republic of Naoero': 'NR', 'Republic of Moldova': 'MD',
    'United Republic of Tanzania': 'TZ', 'Tanzania': 'TZ', 'Bolivia (Plurinational State of)': 'BO', 'Venezuela (Bolivarian Republic of)': 'VE',
    'Micronesia (Federated States of)': 'FM', 'Brunei Darussalam': 'BN', 'Czechia': 'CZ', 'Cabo Verde': 'CV',
    'Congo': 'CG', 'Democratic Republic of the Congo': 'CD', 'Côte d’Ivoire': 'CI', 'Netherlands (Kingdom of the)': 'NL',
    'Kingdom of the Netherlands': 'NL', 'Vatican City State': 'VA', 'Holy See': 'VA', 'Eswatini': 'SZ', 'Myanmar': 'MM',
    'Gambia': 'GM', 'Bahamas': 'BS', 'North Macedonia': 'MK', 'Republic of North Macedonia': 'MK', 'Palestine': 'PS',
    'Timor-Leste': 'TL', 'Kyrgyz Republic': 'KG', 'Slovak Republic': 'SK', 'Sao Tome and Principe': 'ST',
    'China': 'CN', 'Hongkong': 'HK', 'Hong Kong, China': 'HK', 'Macao, China': 'MO', 'Taiwan (Province of China)': 'TW',
    'Argentine Republic': 'AR', 'Gabonese Republic': 'GA', 'Togolese Republic': 'TG', 'Bailiwick of Guernsey': 'GG',
    'Pitcairn Island': 'PN', 'Niue': 'NU', 'Cook Islands': 'CK', 'American Samoa': 'AS', 'Northern Mariana Islands': 'MP',
    'United States Virgin Islands': 'VI', 'Christmas Island': 'CX', 'Cocos (Keeling) Islands': 'CC', 'Anguilla': 'AI',
    'St. Helena/Ascension': 'SH', 'Virgin Islands': 'VG', 'Adelie Land': 'TF', 'Saint Paul and Amsterdam Islands': 'TF', 'Reunion': 'RE', 'Wallis and Futuna Islands': 'WF',
}

# differences known and kept: (kind, code or mark) -> why
KNOWN = {
    ('call', 'HBL'): "Liechtenstein's by agreement with Switzerland, inside ITU's HB",
    ('call', 'BMA'): "ITU lists Taiwan's series under China; the app names Taiwan",
    ('call', 'PJA'): 'shared by the former Netherlands Antilles (Curaçao, Sint Maarten, Caribbean Netherlands); here the Netherlands',
    ('mark', 'PJ'): 'Curaçao and Sint Maarten share it; here one row for both',
}


def fetch(url, path):
    if not os.path.exists(path):
        with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': UA}), timeout=60) as r:
            open(path, 'wb').write(r.read())
        time.sleep(1)
    return path


def table_rows(path):
    t = open(path, encoding='utf-8').read()
    rows = [[html.unescape(re.sub(r'<[^>]+>', '', c)).strip() for c in re.findall(r'(?s)<td[^>]*>(.*?)</td>', r)]
            for r in re.findall(r'(?s)<tr[^>]*>(.*?)</tr>', t)]
    return [r for r in rows if len(r) >= 2]


def main():
    names_tsv = sys.argv[1]
    work = sys.argv[2] if len(sys.argv) > 2 else tempfile.mkdtemp()
    os.makedirs(work, exist_ok=True)
    iso = {name: code for code, name in (l.rstrip('\n').split('\t') for l in open(names_tsv, encoding='utf-8'))}
    iso.update(ALIAS)
    iso.update(OFFICIAL_ALIAS)
    unknown = set()

    def code(name):
        name = name.replace('’', "'").strip().rstrip('*').strip()
        if ' - ' in name:  # "France - Martinique (French Department of)": the place after the State
            name = name.split(' - ', 1)[1]
        for n in (name, re.sub(r'\s*\([^)]*\)', '', name).strip(), re.sub(r'^(Republic of|Kingdom of|State of)\s+', '', name)):
            if n in iso:
                return iso[n]
        unknown.add(name)
        return '?' + name

    ours = [l.rstrip('\n').split('\t') for l in open(os.path.join(ASSETS, 'ship_ids.tsv'), encoding='utf-8')]
    found = 0

    # MIDs: the same numbers, each to the same country
    off = {}
    for r in table_rows(fetch(MIDS, os.path.join(work, 'mids.html'))):
        for mid in re.findall(r'\b\d{3}\b', r[0]):
            off[mid] = code(r[1])
    mine = {}
    for r in ours:
        if r[0] == 'mid':
            mine.setdefault(r[1], set()).add(r[3])
    for mid in sorted(set(off) | set(mine)):
        if mid not in mine:
            print(f'MID {mid}: ITU {off[mid]}, missing here'); found += 1
        elif mid not in off:
            print(f'MID {mid}: here {sorted(mine[mid])}, not in ITU\'s table'); found += 1
        elif not off[mid].startswith('?') and off[mid] not in mine[mid]:
            print(f'MID {mid}: ITU {off[mid]}, here {sorted(mine[mid])}'); found += 1

    # call sign series: every three-character beginning, to the same country
    alpha = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ'
    key = lambda s: tuple(alpha.index(c) for c in s)

    def spread(a, b):
        a, b = (a + '000')[:3], (b + 'ZZZ')[:3]
        return [x + y + z for x in alpha for y in alpha for z in alpha if key(a) <= key(x + y + z) <= key(b)]

    off = {}
    for r in table_rows(fetch(CALLS, os.path.join(work, 'calls.html'))):
        for a, b in re.findall(r'(\w+)\s*-\s*(\w+)', r[0]):
            for c in spread(a, b):
                off[c] = code(r[1])
    mine = {}
    for r in sorted((r for r in ours if r[0] == 'call'), key=lambda r: -len(r[1])):
        for c in spread(r[1], r[2] or r[1]):
            mine.setdefault(c, r[3])
    diff = {}
    for c in sorted(set(off) | {c for c in mine if c[2].isalpha()}, key=key):
        here, there = mine.get(c), off.get(c)
        if there and there.startswith('?'):
            continue
        if here != there:
            diff.setdefault((here, there), []).append(c)
    for (here, there), cs in diff.items():
        if there is None and not re.fullmatch(r'[A-Z0-9][A-Z]{2}', cs[0]):
            continue  # a form ITU doesn't allocate (a digit after the first character's series)
        if ('call', cs[0]) in KNOWN:
            continue
        print(f'call {cs[0]}–{cs[-1]} ({len(cs)}): ITU {there or "none"}, here {here or "none"}'); found += 1

    # aircraft nationality marks: each state's marks
    pdf = fetch(ICAO, os.path.join(work, 'icao.pdf'))
    text = subprocess.run(['pdftotext', '-raw', pdf, '-'], capture_output=True, text=True, check=True).stdout
    text = text[text.index('Nationality marks arranged alphabetically by State'):]
    text = text[:text.index('Nationality marks arranged alphabetically by mark')] if 'arranged alphabetically by mark' in text else text
    off = set()
    for name, marks in re.findall(r'^(.+?)\s*\.{3,}\s*([A-Z0-9][A-Z0-9, -]*?)(?: plus national emblem)?\s*$', text, re.M):
        for m in re.split(r'[,\s]+', marks.strip()):
            if m.strip('-'):
                off.add((m.split('-')[0], code(name)))
    # ours split some marks by registration (VP-A Anguilla, 3A-M Monaco): compare the mark before the hyphen
    mine = {(r[2].split('-')[0], r[0]) for r in (l.rstrip('\n').split('\t') for l in open(os.path.join(ASSETS, 'marks.tsv'), encoding='utf-8')) if r[0]}
    # one mark inside the other for the same place (3D here, 3DC at ICAO) is the same allocation
    near = lambda a, b: a[1] == b[1] and (a[0].startswith(b[0]) or b[0].startswith(a[0]))
    for m, c in sorted(off - mine):
        if not c.startswith('?') and not any(near((m, c), x) for x in mine) and ('mark', m) not in KNOWN:
            print(f'mark {m}: ICAO {c}, not here'); found += 1
    off_marks = {m for m, _ in off}
    # Wikipedia lists more than the marks notified to ICAO (state aircraft, territories' own registers, States
    # that never notified ICAO): shown for a look, not counted
    extra = [f'{m} {c}' + (' (ICAO: another place)' if m in off_marks else '')
             for m, c in sorted(mine - off) if not any(near((m, c), x) for x in off)]
    if extra:
        print('marks here that ICAO does not list for that place:', ', '.join(extra))

    for n in sorted(unknown):
        print('official name not matched:', n)
    print(found, 'differences')


if __name__ == '__main__':
    main()
