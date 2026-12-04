"""Builds plates.tsv for the app: sign, code, place, region, status (c current, o old/expiring), note.

Sources: KBA list (DE, with origins from Wikipedia), INSEE/geo.api.gouv.fr (FR), ISTAT (IT), DVLA INF104 (UK),
the official schemes for CH, CZ and XK, and German Wikipedia (CC BY-SA 4.0) for the rest.
"""
import csv, io, json, re, sys
import os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import wikitable as w

D = sys.argv[1]  # the plates work folder
OUT = sys.argv[2]
rows = []


def add(sign, code, place, region='', status='c', note=''):
    code = code.strip()
    place = re.sub(r'\s+', ' ', place).strip(' ,;')
    if not code or not place:
        return
    rows.append((sign, code, place, re.sub(r'\s+', ' ', region).strip(' ,;'), status, re.sub(r'\s+', ' ', note).strip(' ,;')))


def wiki(cc):
    return json.load(open(f'{D}/wiki/{cc}.json'))['text']


def unbold_case(s):
    """'ALFeld' → 'Alfeld', 'TauBerBischofsheim' → 'Tauberbischofsheim' (bold letters were capitals)."""
    return ' '.join(x[0] + x[1:].lower() if len(x) > 1 and not x.isupper() and any(c.isupper() for c in x[1:]) else x for x in s.split(' '))


def link_or_text(raw):
    m = re.search(r'\[\[([^\]|]+)(?:\|[^\]]*)?\]\]', raw)
    if m and not m.group(1).startswith(('Datei:', 'File:')):
        return re.sub(r'\s*\([^)]*\)$', '', m.group(1).split('#')[-1]).strip()
    return unbold_case(w.plain(raw))


# --- Germany: KBA decides which codes exist; Wikipedia adds what each code stands for and the state ---
origin = {}
for h, r in w.tables(wiki('DE')):
    for row in r:
        if len(row) == 4 and re.fullmatch(r'[A-ZÄÖÜ]{1,3}', row[0]):
            o = origin.setdefault(row[0], {'districts': [], 'from': row[2], 'state': row[3]})
            o['districts'].append(row[1])
# raw origin cells, to keep proper case (link targets)
for m in re.finditer(r"^\|\s*(?:rowspan=\"\d+\"\s*\|\s*)?'''(?:\[\[[^\]|]*\|)?([A-ZÄÖÜ]{1,3})(?:\]\])?'''\s*\n\|[^\n]*\n\|\s*(?:rowspan=\"\d+\"\s*\|\s*)?([^\n]*)", wiki('DE'), re.M):
    if m.group(1) in origin:
        origin[m.group(1)]['from'] = link_or_text(m.group(2))
groups = {}
for h, r in w.tables(wiki('DE')):
    for row in r:
        if len(row) == 4 and re.fullmatch(r'[A-ZÄÖÜ]{1,3}', row[0]):
            groups.setdefault(row[0], []).append(row)
for line in open(f'{D}/de_kba.tsv'):
    code, status, place, note = (line.rstrip('\n').split('\t') + [''])[:4]
    code = code.rstrip('*')
    place = place.replace('Raststatt', 'Rastatt').replace('Aisch- Bad Winsheim', 'Aisch-Bad Windsheim')  # typos in the KBA list
    place = re.sub(r', Stadt\b', '', place)
    if code == 'SB':
        place = 'Regionalverband Saarbrücken (ohne Völklingen)'
    note = note.replace('Zulassungs- behörde', 'Zulassungsbehörde')
    if status != 'current':
        frm = re.sub(r'^.* in ', '', place) if ' in ' in place else place
        add('D', code, frm, note, 'o')
        continue
    rowsfor = groups.get(code, [])
    froms = {}
    for row in rowsfor:
        f = unbold_case(row[2])
        froms.setdefault(f, {'districts': [], 'state': row[3]})['districts'].append(re.sub(r'^(Stadt|Landkreis|Kreis) ', '', row[1]))
    if len(froms) > 1:
        for f, g in froms.items():
            add('D', code, f, ', '.join(dict.fromkeys(g['districts'])) + ' · ' + g['state'], 'c')
        continue
    o = origin.get(code)
    frm = o['from'] if o else ''
    same = frm and (frm == place or place.startswith(frm + ','))
    add('D', code, frm if frm and not same else place, (place + ' · ' if frm and not same else '') + (o['state'] if o else ''), 'c',
        'Kreis auslaufend' if note.startswith('auslaufend') else '')

# --- Germany: tidy the rows. The Hanseatic cities by name ("Wismar, Hansestadt", not the "Hansestadt" their code comes
# from); old codes' places as the towns, not the KBA's shorthand; codes issued again since the liberalisation of 2012
# (Wikipedia's overview of the Bundesanzeiger notices) marked "r" with the year ---
OLD_PLACES = {'Alsfeld Oberhessen': 'Alsfeld', 'Ehingen Donau': 'Ehingen (Donau)', 'Münsingen Württemberg': 'Münsingen',
              'Niebüll Schleswig': 'Niebüll', 'Tönning Nordseebad': 'Tönning', 'Villingen Schwarzwald': 'Villingen',
              'Westerburg Westerwald': 'Westerburg', 'Sinsheim Elsenz': 'Sinsheim', 'Lauterbach Hessen': 'Lauterbach (Hessen)',
              'Oldenburg/Holstein': 'Oldenburg in Holstein', 'Frankfurt Main-Höchst': 'Frankfurt-Höchst', 'Papenburg-Aschendorf': 'Aschendorf',
              'Bergzabern': 'Bad Bergzabern', ('SF', 'Oberallgäu'): 'Sonthofen', ('WEM', 'Bremerhaven'): 'Wesermünde'}
# places the origin column's links got wrong: a fragment ("Spree") or the link's target ("Grafschaft Mark") for the district's own code
OWN_PLACES = {'ERH': 'Erlangen-Höchstadt', 'FRG': 'Freyung-Grafenau', 'IGB': 'St. Ingbert', 'LUP': 'Ludwigslust-Parchim', 'MK': 'Märkischer Kreis',
              'MOL': 'Märkisch-Oderland', 'MSH': 'Mansfeld-Südharz', 'MYK': 'Mayen-Koblenz', 'OPR': 'Ostprignitz-Ruppin', 'SPN': 'Spree-Neiße',
              'SÜW': 'Südliche Weinstraße', 'ROW': 'Rotenburg (Wümme)', 'NOL': 'Niederschlesischer Oberlausitzkreis'}
again = {}
for m in re.finditer(r'^\|\s*(?:rowspan="\d+"\s*\|\s*)?([A-ZÄÖÜ]{1,3})\s*\|\|\s*\d{5}(.*)$', wiki('LIB'), re.M):
    years = re.findall(r'\d\d\.\d\d\.(\d{4})', m.group(2))  # notice, then in force from
    if years:
        again[m.group(1)] = min(again.get(m.group(1), 9999), int(years[-1]))
for i, (sign, code, place, region, status, note) in enumerate(rows):
    if sign != 'D':
        continue
    if place == 'Hansestadt':
        town, _, rest = region.partition(' · ')
        place, region = re.sub(r'^(?:Freie (?:und )?)?Hansestadt\s+', '', town) + ', Hansestadt', rest
    if code in OWN_PLACES:
        place = OWN_PLACES[code]
        district, _, state = region.rpartition(' · ')
        region = state if district and (place.startswith(district) or district.startswith(place.split(' (')[0])) else region
    if status == 'o':
        place = OLD_PLACES.get((code, place)) or OLD_PLACES.get(place) or place
    # issued again; also those back after the KBA list of April 2026 (SNH since October 2026)
    if code in again and (status == 'c' or again[code] >= 2026):
        status = f'r{again[code]}'
    if note == 'Kreis auslaufend':  # the KBA's mark that a district with this code is gone; the code itself is issued
        note = ''
    rows[i] = (sign, code, place, region, status, note)

# --- Germany: codes for authorities, not in the KBA list (Wikipedia's table: institution, origin, state or "bundesweit") ---
kba = {l.split('\t')[0].rstrip('*') for l in open(f'{D}/de_kba.tsv')}
for code, rs in groups.items():
    if code not in kba:
        add('D', code, rs[0][1], rs[0][3], 'c')
for code, place in [('0', 'Diplomatisches Korps'), ('0-1', 'Bundespräsident'), ('0-2', 'Bundeskanzler'), ('0-3', 'Bundesaußenminister'),
                    ('0-4', 'Erster Staatssekretär im Auswärtigen Amt'), ('1-1', 'Bundestagspräsident'), ('Y', 'Bundeswehr'),
                    ('Y-1', 'Generalinspekteur der Bundeswehr')]:
    add('D', code, place, 'bundesweit', 'c')
# diplomats: "| 18 || {{ARG}}" (ISO alpha-3 flag templates); "@AR" is shown as the country's name in the phone's language
iso3 = dict(l.rstrip('\n').split('\t')[::-1] for l in open(f'{D}/dl/iso3.tsv'))
iso3.update({'KOS': 'XK', 'VAT': 'VA'})
diplo = wiki('DIPLO')
# a number shared by two states has "|rowspan="2"| 160 || {{UZB}} (seit 1991)" and, on the next row, the former state, which is skipped
for num, cell in re.findall(r'^\|\s*(?:rowspan="\d+"\s*\|\s*)?(\d+)\s*\|\|\s*(.*)$', diplo, re.M):
    t = re.findall(r'\{\{([A-Z]{3})\}\}', cell)
    if t and t[0] in iso3:  # the first flag is today's state: "{{BFA}} (früher {{HVO}})"
        add('D', '0 ' + num, '@' + iso3[t[0]], 'Diplomatisches Korps', 'c')
    elif cell.strip() != 'frei':
        print('? diplomat', num, cell)
# international organisations with diplomatic plates: "| [[Europäische Zentralbank]] (EZB)|| Frankfurt am Main|| 0-171-||"
for name, seat, num in re.findall(r'^\|\s*(.+?)\|\|\s*([^|]*?)\s*\|\|\s*0-(\d+)-', diplo, re.M):
    add('D', '0 ' + num, w.plain(re.sub(r'<br\s*/?>.*', '', name)).rstrip(' –−-'), (w.plain(seat) + ' · ' if w.plain(seat) else '') + 'Internationale Organisation', 'c')

# --- Austria: "* <code>VB</code> [[Datei:<state> Wappen.svg]] [[Bezirk Vöcklabruck|Vöcklabruck]]" ---
STATE = [('Kaernten', 'Kärnten'), ('Kärnten', 'Kärnten'), ('Oberoesterreich', 'Oberösterreich'), ('Oberösterreich', 'Oberösterreich'),
         ('Niederösterreich', 'Niederösterreich'), ('Niederoesterreich', 'Niederösterreich'), ('Steiermark', 'Steiermark'), ('Salzburg', 'Salzburg'),
         ('Tirol', 'Tirol'), ('Vorarlberg', 'Vorarlberg'), ('Burgenland', 'Burgenland'), ('Wien', 'Wien')]
at_lines = wiki('AT').split('\n')
for i, line in enumerate(at_lines):
    m = re.match(r'^\*\s*<code>([A-ZÄÖÜ]{1,2})</code>[ \t]*(.*)$', line)
    if not m:
        continue
    code, rests = m.group(1), [m.group(2)] if re.sub(r'\[\[Datei:[^\]]*\]\]', '', m.group(2)).strip() else []
    parent = m.group(2)  # "* <code>W</code> [[Datei:Wien Wappen.svg]]": the arms name the state for the "**" lines
    if not rests:  # "* <code>VK</code>" followed by "** ..." lines, one per meaning
        for nxt in at_lines[i + 1:]:
            if not nxt.startswith('**'):
                break
            rests.append(nxt.lstrip('*').strip())
    for rest in rests:
        if re.match(r'\s*(<code>)?\s*-', rest) or 'orps' in rest:
            continue
        st = next((n for k, n in STATE if re.search(r'\[\[Datei:[^\]]*' + k, rest)), '') or \
            next((n for k, n in STATE if re.search(r'\[\[Datei:[^\]]*' + k, parent)), '')
        text = w.plain(re.sub(r'\[\[Datei:[^\]]*\]\]', '', rest))
        place, _, note = text.partition(' (')
        note = note.rstrip(')')
        status = 'o' if re.search(r'bis (?:\w+ )?\d{4}|aufgelassen|ersetzt durch', note) else 'c'
        add('A', code, place, st, status, note)

# --- Switzerland: the 26 cantons (Strassenverkehrsgesetz) ---
for code, name in [('AG', 'Aargau'), ('AI', 'Appenzell Innerrhoden'), ('AR', 'Appenzell Ausserrhoden'), ('BE', 'Bern'), ('BL', 'Basel-Landschaft'),
                   ('BS', 'Basel-Stadt'), ('FR', 'Fribourg / Freiburg'), ('GE', 'Genève / Genf'), ('GL', 'Glarus'), ('GR', 'Graubünden'), ('JU', 'Jura'),
                   ('LU', 'Luzern'), ('NE', 'Neuchâtel / Neuenburg'), ('NW', 'Nidwalden'), ('OW', 'Obwalden'), ('SG', 'St. Gallen'), ('SH', 'Schaffhausen'),
                   ('SO', 'Solothurn'), ('SZ', 'Schwyz'), ('TG', 'Thurgau'), ('TI', 'Ticino / Tessin'), ('UR', 'Uri'), ('VD', 'Vaud / Waadt'),
                   ('VS', 'Valais / Wallis'), ('ZG', 'Zug'), ('ZH', 'Zürich')]:
    add('CH', code, name, 'Kanton')

# --- Czechia: region letter, the second character on plates since 2001 ---
for code, name, seat in [('A', 'Hlavní město Praha', 'Praha'), ('S', 'Středočeský kraj', 'Praha'), ('C', 'Jihočeský kraj', 'České Budějovice'),
                         ('P', 'Plzeňský kraj', 'Plzeň'), ('K', 'Karlovarský kraj', 'Karlovy Vary'), ('U', 'Ústecký kraj', 'Ústí nad Labem'),
                         ('L', 'Liberecký kraj', 'Liberec'), ('H', 'Královéhradecký kraj', 'Hradec Králové'), ('E', 'Pardubický kraj', 'Pardubice'),
                         ('J', 'Kraj Vysočina', 'Jihlava'), ('B', 'Jihomoravský kraj', 'Brno'), ('M', 'Olomoucký kraj', 'Olomouc'),
                         ('Z', 'Zlínský kraj', 'Zlín'), ('T', 'Moravskoslezský kraj', 'Ostrava')]:
    add('CZ', code, name, seat, 'c', '2. Zeichen, z. B. 1' + code + '2 3456')

# --- Poland: "'''DBA''' – [[Powiat Wałbrzyski]]<br />", grouped by voivodeship columns ---
for tm in re.finditer(r'^\{\|.*?^\|\}', wiki('PL'), re.S | re.M):
    body = tm.group(0)
    heads = [w.plain(h) for h in re.findall(r'^!\s*(?:[^|\n]*\|)?\s*([^\n]*)$', body, re.M)]
    if not heads or not any('ie' in h for h in heads):
        continue
    cells = re.split(r'^\|(?!-|\})', body, flags=re.M)[1:]
    # the table runs in rows of four voivodeships; header lines come before each row's cells
    col = 0
    parts = re.split(r'^\|-.*$', body, flags=re.M)
    hdrs = []
    for part in parts:
        hs = [w.plain(h) for h in re.findall(r'^!\s*(?:width="[^"]*"\s*\|)?\s*([^\n]*)$', part, re.M)]
        if hs:
            hdrs = hs
            continue
        cs = re.split(r'^\|', part, flags=re.M)[1:]
        for i, c in enumerate(cs):
            voiv = re.sub(r'\s*\(.*\)$', '', hdrs[i]) if i < len(hdrs) else ''
            for item in re.split(r'<br\s*/?>|\n', c):
                p = w.plain(item)
                m = re.match(r'^([A-Z]{2,3}(?:,\s*[A-Z]{2,3})*)\s+–\s+(.+)$', p)
                if m:
                    for code in re.split(r',\s*', m.group(1)):
                        add('PL', code, m.group(2), voiv)

# --- Slovakia: "* '''BJ''' – [[Okres Bardejov|Bardejov]]"; no district codes on new plates since 2023 ---
for m in re.finditer(r"^\*\s*'''([A-Z]{2})'''\s*–\s*(.+)$", wiki('SK'), re.M):
    p = w.plain(m.group(2))
    if 'nicht ausgegeben' in p:
        continue
    place, _, note = p.partition(',')
    add('SK', m.group(1), place, 'Okres', 'o', note)

# --- Croatia, Serbia, North Macedonia, Montenegro, Romania: tables ---
for h, r in w.tables(wiki('HR')):
    if h[:2] == ['Abk.', 'abgeleitet von']:
        for row in r:
            add('HR', row[0], row[1], '', 'c', row[2] if len(row) > 2 and row[2] != row[1] else '')
for h, r in w.tables(wiki('RS')):
    if h[:2] == ['Kürzel', 'Region']:
        for row in r:
            add('SRB', row[0], row[1], '', 'c', row[2] if len(row) > 2 and row[2] != row[1] else '')
for h, r in w.tables(wiki('MK')):
    if h and 'Zulassungsbezirk' in h[0]:
        for row in r:
            add('NMK', row[0], row[1], '', 'o' if re.search(r'bis \d{4}', row[2] if len(row) > 2 else '') else 'c')
for h, r in w.tables(wiki('ME')):
    if h and 'Zulassungsbezirk' in h[0]:
        for row in r:
            add('MNE', row[0], row[1], '', 'c', row[2] if len(row) > 2 and row[2] not in ('-', '–') else '')
for h, r in w.tables(wiki('RO')):
    if h[:2] == ['Kürzel', 'Kreis']:
        for row in r:
            add('RO', row[0], row[1], row[2] if len(row) > 2 else '', 'c')

# --- Bulgaria: Latin look-alike codes since 1992 ---
for h, r in w.tables(wiki('BG')):
    if h[:1] == ['Kürzel ab 1992']:
        for row in r:
            for code in re.split(r'[,/ ]+(?:und\s+)?', row[0]):
                if re.fullmatch(r'[A-Z]{1,2}', code) and not re.search(r'schutz|Polizei|Militär|Armee|Ministerium', row[3]):
                    add('BG', code, row[3], '', 'c')

# --- Slovenia: "* '''CE''' [[Celje]] (''Cilli'')" ---
for m in re.finditer(r"^\*\s*'''([A-Z]{2})'''(?:&nbsp;)?\s*(.+)$", wiki('SI'), re.M):
    p = w.plain(m.group(2))
    place, _, alt = p.partition('(')
    add('SLO', m.group(1), place, '', 'c', alt.rstrip(')'))

# --- Greece: Greek letters that look Latin; write them as the Latin letters people see ---
GR2LAT = str.maketrans('ΑΒΕΖΗΙΚΜΝΟΡΤΥΧ', 'ABEZHIKMNOPTYX')
# the list, then some districts' own letters for motorcycles: those marked, unless the list has them for the place too
gr_cars, _, gr_motorcycles = wiki('GR').partition('=== Motorräder ===')
gr_seen = set()
for text, note in [(gr_cars, ''), (gr_motorcycles, 'Motorräder')]:
    for m in re.finditer(r"^\*\s*'''([^']+)'''\s*(.+)$", text, re.M):
        place = w.plain(m.group(2))
        place = re.sub(r'\s*\(.*\)$', '', place)
        for code in re.split(r'\s*,\s*', m.group(1)):
            code = code.strip().translate(GR2LAT)
            if re.fullmatch(r'[A-Z]{2}', code) and (code, place) not in gr_seen:
                gr_seen.add((code, place))
                add('GR', code, unbold_case(place), '', 'c', note)

# --- Ireland: county codes; LK, TN, TS and WD were replaced by L, T and W in 2014 ---
seen = set()
for h, r in w.tables(wiki('IE')):
    if h[:2] == ['Countykennung', 'Countyname']:
        for row in r:
            for code in re.split(r'[,/ ]+', row[0]):
                if re.fullmatch(r'[A-Z]{1,2}', code) and code not in seen:
                    seen.add(code)
                    ga, _, en = row[1].partition('/')
                    add('IRL', code, f'{en} ({ga})' if en else ga, '', 'o' if code in ('LK', 'TN', 'TS', 'WD') else 'c', 'bis 2013' if code in ('LK', 'TN', 'TS', 'WD') else '')

# --- Turkey: the 81 provinces' numbers in front, 01 to 81 (alphabetical, later ones appended) ---
for h, r in w.tables(wiki('TR')):
    if h and h[0].startswith('Provinz'):  # "! Provinz || Nr. || …": one header cell
        for row in r:
            for name, num in zip(row[::2], row[1::2]):
                if re.fullmatch(r'\d{2}', num.strip()):
                    add('TR', num.strip(), name, '', 'c')

# --- Ukraine: two letter pairs per region, from 2004 and from 2013; Crimea's (in italics) not issued since 2014 ---
ua = wiki('UA').partition('== Aktuelle Regionalkennzeichen ==')[2].partition('\n== ')[0]
for m in re.finditer(r"^\*\s*(''\s*)?([A-Z]{2}(?:,\s*[A-Z]{2})*):(.*)$", ua, re.M):
    place = w.plain(m.group(3)).strip()
    place = place[:1].upper() + place[1:]
    for code in re.split(r',\s*', m.group(2)):
        if m.group(1):
            add('UA', code, place, '', 'o', 'seit 2014 nicht mehr vergeben: die Krim ist von Russland besetzt')
        else:
            add('UA', code, place, '', 'c')

# --- Russia: the federal subject's number on the right; retired numbers in italics; numbers Russia gives out in the
# Ukrainian territory it occupies, marked so (they get no place on Russia's map) ---
ru = wiki('RU').partition('== Liste der Kfz-Kennzeichen Russlands ==')[2].partition('\n== ')[0]
for row in re.split(r'\n\|-[^\n]*\n', re.search(r'^\{\|.*?^\|\}', ru, re.S | re.M).group(0))[1:]:
    cells = []
    for line in row.split('\n'):
        if line.startswith('|}'):
            break
        if line.startswith('|'):
            cells.append(line[1:].strip())
        elif cells:
            cells[-1] += ' ' + line.strip()
    if len(cells) < 2:
        continue
    m = re.match(r"^('+)(\d+)'+", cells[0])
    if not m:
        continue
    code, retired = m.group(2), len(m.group(1)) == 2
    subject = re.sub(r"(^''|''$)", '', cells[1].strip())
    notes = [w.plain(x).replace('[', '').replace(']', '') for x in re.findall(r'\(((?:[^()]|\([^()]*\))*)\)', re.sub(r'\[\[[^\]]*\]\]', lambda x: x.group(0).replace('(', '\x01').replace(')', '\x02'), subject))]
    notes = [n.replace('\x01', '(').replace('\x02', ')') for n in notes]
    place = w.plain(re.sub(r'\s*\((?:[^()]|\([^()]*\))*\)', '', re.sub(r'\[\[[^\]]*\]\]', lambda x: x.group(0).replace('(', '\x01').replace(')', '\x02'), subject))).replace('\x01', '(').replace('\x02', ')').strip()
    district = w.plain(cells[2]) if len(cells) > 2 else ''
    if 'Besetztes Gebiet' in district:
        add('RUS', code, place, 'Besetztes Gebiet der Ukraine', 'c', 'von Russland in besetztem ukrainischem Gebiet ausgegeben, international nicht anerkannt')
    elif not district:  # 94: Baikonur, peacekeepers abroad
        add('RUS', code, 'Außerhalb Russlands (Baikonur, Friedenstruppen)', '', 'c', place)
    else:
        add('RUS', code, place, district, 'o' if retired else 'c', ', '.join(n for n in notes if n and n not in place))

# --- Kosovo: district numbers 01-07 on plates since 2010 ---
for code, name in [('01', 'Prishtinë / Priština'), ('02', 'Mitrovicë / Mitrovica'), ('03', 'Pejë / Peć'), ('04', 'Prizren'),
                   ('05', 'Ferizaj / Uroševac'), ('06', 'Gjilan / Gnjilane'), ('07', 'Gjakovë / Đakovica')]:
    add('RKS', code, name, 'Rajon')

# --- France: département number on the right-hand badge (geo.api.gouv.fr, Licence Ouverte) ---
regs = {x['code']: x['nom'] for x in json.load(open(f'{D}/dl/fr_reg.json'))}
for x in json.load(open(f'{D}/dl/fr_dep.json')):
    add('F', x['code'], x['nom'], regs.get(x['codeRegion'], ''), 'c', 'Département, rechts auf dem Schild')
# special series (German Wikipedia "Kfz-Kennzeichen (Frankreich)"); "@PM" is shown as the territory's name
for code, place, region, note in [
    ('W', 'Händlerkennzeichen', 'landesweit', 'für Probe- und Überführungsfahrten'),
    ('WW', 'Provisorisches Kennzeichen', 'landesweit', 'seit 2026 rosa Grund mit Ablaufdatum'),
    ('CMD', 'Botschafter', 'Diplomatisches Korps', 'Chef de Mission diplomatique; grünes Schild, orange Schrift'),
    ('CD', 'Diplomat', 'Diplomatisches Korps', 'grünes Schild, orange Schrift'),
    ('C', 'Konsul', 'Diplomatisches Korps', 'grünes Schild, silberne Schrift, am Ende das Département'),
    ('K', 'Mitarbeiter einer Vertretung', 'Diplomatisches Korps', 'grünes Schild, silberne Schrift'),
    ('E', 'OECD', 'Internationale Organisation', 'vor dem Ländercode, der dann um 200 höher ist'),
    ('S', 'Europarat', 'Internationale Organisation', 'vor dem Ländercode, der dann um 200 höher ist'),
    ('U', 'UNESCO', 'Internationale Organisation', 'vor dem Ländercode, der dann um 200 höher ist'),
    ('DF', 'Deutsche Streitkräfte in Frankreich', 'landesweit', 'schwarzes Schild, silberne Schrift'),
    ('RF', 'Französische Streitkräfte in Deutschland', 'in Deutschland', ''),
    ('SPM', '@PM', 'Überseegebiet', 'vorn auf dem Schild'),
    ('NC', '@NC', 'Überseegebiet', 'hinten auf dem Schild'),
    ('P', '@PF', 'Überseegebiet', 'hinten auf dem Schild'),
    ('WF', '@WF', 'Überseegebiet', 'hinten auf dem Schild')]:
    add('F', code, place, region, 'c', note)
# diplomats: "9 {{ARG}}<br />" for countries, "440 [[Eutelsat]]<br />" for organisations, one number per line
iso3.update({'TAN': 'TZ', 'NEP': 'NP'})
for num, cell in re.findall(r'^(\d+) (.+?)(?:<br\s*/?>)?\s*$', wiki('FR'), re.M):
    if 'frei' in cell or cell.strip() in ('?', ''):
        continue
    t = re.findall(r'\{\{([A-Z]{3})\}\}', cell)
    if t and t[0] in iso3:
        add('F', num + ' CD', '@' + iso3[t[0]], 'Diplomatisches Korps', 'c')
    elif not t or t[0] == 'ARL':
        add('F', num + ' CD', 'Arabische Liga' if t else w.plain(cell), 'Internationale Organisation', 'c')
    else:
        print('? French diplomat', num, cell)

# --- Italy: province codes (ISTAT), optional on the right-hand band since 1999 ---
it = list(csv.reader(io.StringIO(open(f'{D}/dl/it_comuni.csv', encoding='latin1').read()), delimiter=';'))[1:]
prov = {}
for r in it:
    if len(r) > 14 and r[14]:
        p = prov.setdefault(r[14], {'unit': r[11], 'region': r[10], 'capital': ''})
        if r[13] == '1':
            p['capital'] = r[6]
for code, p in sorted(prov.items()):
    name = p['capital'] if p['capital'] and p['capital'] in p['unit'] else p['unit']
    add('I', code, name, p['region'], 'c', '' if name == p['unit'] else p['unit'])
# Sardinia's provinces since 2026 (ISTAT's boundaries of 1 Jan 2026), not yet in the list of comuni
if 'SU' in prov:
    rows[:] = [r if r[:2] != ('I', 'SU') else (*r[:4], 'o', 'bis 2025') for r in rows]
    for code, name in [('CI', 'Sulcis Iglesiente'), ('OG', 'Ogliastra'), ('OT', 'Gallura Nord-Est Sardegna'), ('VS', 'Medio Campidano')]:
        add('I', code, name, 'Sardegna', 'c', '')

# --- United Kingdom: DVLA memory tags (INF104) ---
for line in open(f'{D}/uk.tsv'):
    tag, office, region = line.rstrip('\n').split('\t')
    note = {'HW': 'Isle of Wight', 'MN': 'reserved for the Isle of Man'}.get(tag, '')
    add('UK', tag, office, region, 'c', note)

# --- tidy: line-break hyphens, remarks in brackets, "formerly X → Y", phased-out codes, non-places ---
NOT_PLACE = re.compile(r'Lastkraftwagen|Streitkräfte|Armee|Militär')
tidy = []
for sign, code, place, region, status, note in rows:
    place = re.sub(r'(\w)- (?!und |oder )(\w)', lambda m: m.group(1) + ('' if m.group(2).islower() else '-') + m.group(2), place)
    m = re.match(r'^früher (.+?) → (.+)$', place)
    if m:
        place, status, note = m.group(1), 'o', ('jetzt ' + m.group(2) + (' · ' + note if note else ''))
    if sign in ('SK', 'SRB', 'HR', 'MNE', 'NMK', 'BG', 'GR', 'UA') and ' (' in place:
        place, _, extra = place.partition(' (')
        extra = re.sub(r'\)\s*\(', ', ', extra).replace(')', '').replace('(', '').strip()
        if extra:
            note = extra + (' · ' + note if note else '')
    place = re.sub(r'\s*\(\)', '', place).strip(' ,')
    if 'auslaufend' in note and sign != 'D':
        status = 'o'
    if place.startswith('im alten System '):
        place, note = place[len('im alten System '):], 'bis 2022' + (' · ' + note if note else '')
    if NOT_PLACE.search(place) and sign not in ("D", "F"):  # their special series are written in on purpose
        continue
    tidy.append((sign, code, place, region, status, note))
rows = tidy

# --- de-duplicate and write ---
out, seen = [], set()
for r in rows:
    k = (r[0], r[1], r[2])
    if k not in seen:
        seen.add(k)
        out.append(r)
with open(OUT, 'w') as f:
    for r in out:
        f.write('\t'.join(r) + '\n')
from collections import Counter
print(len(out), 'rows', sorted(Counter(r[0] for r in out).items()))
