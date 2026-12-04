#!/usr/bin/env python3
"""Copy published school holidays from four education authorities into an offline asset.

Run with the KMK pdfplumber venv and python -I. Any unknown shape or conflicting
official dates is an error; this script never supplies calendar dates of its own.
"""
from __future__ import annotations

import datetime as dt
import gzip
import html
import json
import pathlib
import re
import time
import urllib.request
from collections import defaultdict
from zoneinfo import ZoneInfo

import pdfplumber

ROOT = pathlib.Path(__file__).resolve().parents[2]
RAW = ROOT / 'data/dates/raw'
OUT = ROOT / 'app/src/main/assets/dates/school_holidays_world.tsv'
UA = 'ArmyKnifeDataBuild/1.0 (build script)'
FR_META = 'https://data.education.gouv.fr/api/explore/v2.1/catalog/datasets/fr-en-calendrier-scolaire'
FR_DATA = FR_META + '/exports/json'
NL_DATA = 'https://opendata.rijksoverheid.nl/v1/infotypes/schoolholidays'
AT_BASE = 'https://www.bmb.gv.at/Themen/schule/schulpraxis/termine/ferientermine_{}.html'
PT_PDF = 'https://files.diariodarepublica.pt/2s/2024/07/143000000/0016600171.pdf'
PT_AMEND_2025 = 'https://files.diariodarepublica.pt/2s/2025/08/160000000/0015600156.pdf'
PT_AMEND_2026 = 'https://files.diariodarepublica.pt/2s/2026/08/162000000/0003800039.pdf'
AT_STATES = {'Burgenland': 'AT-1', 'Kärnten': 'AT-2', 'Niederösterreich': 'AT-3',
             'Oberösterreich': 'AT-4', 'Salzburg': 'AT-5', 'Steiermark': 'AT-6',
             'Tirol': 'AT-7', 'Vorarlberg': 'AT-8', 'Wien': 'AT-9'}
MONTHS = {'janeiro': 1, 'fevereiro': 2, 'março': 3, 'abril': 4, 'maio': 5,
          'junho': 6, 'julho': 7, 'agosto': 8, 'setembro': 9, 'outubro': 10,
          'novembro': 11, 'dezembro': 12}
AT_MONTHS = {'Jänner': 1, 'Februar': 2, 'März': 3, 'April': 4, 'Mai': 5,
             'Juni': 6, 'Juli': 7, 'August': 8, 'September': 9, 'Oktober': 10,
             'November': 11, 'Dezember': 12}
last_request = 0.0


def fetch(url: str, filename: str) -> bytes:
    global last_request
    path = RAW / filename
    if path.exists():
        return path.read_bytes()
    time.sleep(max(0, 1.0 - (time.monotonic() - last_request)))
    with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': UA}), timeout=45) as response:
        data = response.read()
    last_request = time.monotonic()
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)
    return data


def decoded(data: bytes) -> bytes:
    return gzip.decompress(data) if data[:2] == b'\x1f\x8b' else data


def row(region, year, kind, first, last, name):
    assert region and re.fullmatch(r'[A-Z]{2}(?:-[A-Z0-9]+)?', region)
    assert first <= last and name and not any(c in name for c in '\t\r\n')
    assert kind in {'autumn', 'christmas', 'winter', 'easter', 'whitsun', 'summer'}
    return (region, year, kind, first, last, name)


def france():
    meta = json.loads(decoded(fetch(FR_META, 'fr_school_metadata.json')))
    details = meta['metas']['default']
    assert details['license'] == 'Licence Ouverte v2.0 (Etalab)'
    stand = details['modified'][:10]
    records = json.loads(decoded(fetch(FR_DATA, 'fr_school.json')))
    grouped = defaultdict(set)
    for item in records:
        zone, year, name = item['zones'], item['annee_scolaire'], item['description']
        if zone not in ('Zone A', 'Zone B', 'Zone C') or not re.fullmatch(r'20\d{2}-20\d{2}', year):
            continue
        if name not in {"Vacances de la Toussaint", 'Vacances de Noël', "Vacances d'Hiver",
                        'Vacances de Printemps', "Pont de l'Ascension", "Vacances d'Été"}:
            continue
        if name == "Vacances d'Été" and item['population'] != 'Élèves':
            continue
        if name != "Vacances d'Été" and item['population'] not in ('-', 'Élèves'):
            continue
        start = dt.datetime.fromisoformat(item['start_date']).astimezone(ZoneInfo('Europe/Paris')).date()
        resume = dt.datetime.fromisoformat(item['end_date']).astimezone(ZoneInfo('Europe/Paris')).date()
        # The source's start is "fin des cours" and end is "reprise des cours".
        # Classes end on that day (a Saturday; most schools have no Saturday
        # lessons), so it is shown as the first free day, like the Saturday
        # start of Dutch and German holidays. Zone C Toussaint 2026/27:
        # fin des cours 17 Oct, reprise 2 Nov, so 17 Oct through 1 Nov.
        # A same-day "Pont" marker denotes that one free day itself.
        first = start
        last = resume - dt.timedelta(days=1) if resume > start else start
        grouped[(zone, int(year[:4]), name)].add((first, last))
    kinds = {"Vacances de la Toussaint": 'autumn', 'Vacances de Noël': 'christmas',
             "Vacances d'Hiver": 'winter', 'Vacances de Printemps': 'easter',
             "Pont de l'Ascension": 'whitsun', "Vacances d'Été": 'summer'}
    years = sorted({y for _, y, _ in grouped if y >= 2025})
    complete = []
    for year in years:
        if all((z, year, n) in grouped for z in ('Zone A', 'Zone B', 'Zone C') for n in kinds):
            complete.append(year)
    assert complete and complete == list(range(complete[0], complete[-1] + 1))
    result = []
    for zone in ('Zone A', 'Zone B', 'Zone C'):
        for year in complete:
            for name, kind in kinds.items():
                dates = grouped[(zone, year, name)]
                assert len(dates) == 1, f'FR {zone} {year} {name}: {dates}'
                first, last = dates.pop()
                result.append(row('FR-Z' + zone[-1], year, kind, first, last, name))
    assert next(r[3:5] for r in result if r[0] == 'FR-ZC' and r[1] == 2026 and r[2] == 'autumn') == (dt.date(2026, 10, 17), dt.date(2026, 11, 1))
    return result, {y: stand for y in complete}


def netherlands():
    blocks = json.loads(decoded(fetch(NL_DATA, 'nl_school.json')))
    result, stands = [], {}
    kinds = {'Herfstvakantie': 'autumn', 'Kerstvakantie': 'christmas',
             'Voorjaarsvakantie': 'winter', 'Meivakantie': 'easter', 'Zomervakantie': 'summer'}
    regions = {'noord': 'NL-N', 'midden': 'NL-M', 'zuid': 'NL-Z'}
    for block in blocks:
        year = int(block['content'][0]['schoolyear'].strip()[:4])
        if year < 2025:
            continue
        assert block['license'].startswith('CC0')
        stands[year] = block['lastmodified'][:10]
        found = set()
        for period in block['content'][0]['vacations']:
            name = period['type'].strip()
            assert name in kinds, f'NL unknown period: {name}'
            for place in period['regions']:
                codes = regions.values() if place['region'].strip() == 'heel Nederland' else (regions[place['region'].strip()],)
                # ISO timestamps are UTC representations of local calendar dates;
                # convert to Europe/Amsterdam before taking their inclusive day.
                first = dt.datetime.fromisoformat(place['startdate'].replace('Z', '+00:00')).astimezone(ZoneInfo('Europe/Amsterdam')).date()
                last = dt.datetime.fromisoformat(place['enddate'].replace('Z', '+00:00')).astimezone(ZoneInfo('Europe/Amsterdam')).date()
                for code in codes:
                    assert (code, name) not in found
                    found.add((code, name))
                    result.append(row(code, year, kinds[name], first, last, name))
        assert found == {(code, name) for code in regions.values() for name in kinds}, f'NL {year}: {found}'
    assert stands and sorted(stands) == list(range(min(stands), max(stands) + 1))
    return result, stands


def austria():
    result, stands = [], {}
    date_re = re.compile(r'(\d{1,2})\.\s*(Jänner|Februar|März|April|Mai|Juni|Juli|August|September|Oktober|November|Dezember)\s+(20\d{2})\s+bis\s+(\d{1,2})\.\s*(Jänner|Februar|März|April|Mai|Juni|Juli|August|September|Oktober|November|Dezember)\s+(20\d{2})')
    for year in (2025, 2026):
        url = AT_BASE.format(f'{str(year)[-2:]}_{str(year + 1)[-2:]}')
        source = decoded(fetch(url, f'at_school_{year}.html')).decode('utf-8')
        # The ministry's HTML exposes each vacation in its own h3 section.
        main = re.search(r'<main\b.*?</main>', source, re.S | re.I)
        assert main, f'AT {year}: no main'
        parts = re.split(r'<h3\b[^>]*>(.*?)</h3>', main.group(), flags=re.S | re.I)
        seen = set()
        for i in range(1, len(parts), 2):
            name = html.unescape(re.sub(r'<[^>]+>', '', parts[i])).strip()
            name = re.sub(r'\s*[¹1)]*\s*Hauptferien\s*$', '', name).strip()
            name = re.sub(r'\s*[¹1)]*\s*$', '', name).strip()
            kinds = {'Herbstferien': 'autumn', 'Weihnachtsferien': 'christmas',
                     'Semesterferien': 'winter', 'Osterferien': 'easter',
                     'Pfingstferien': 'whitsun', 'Sommerferien': 'summer'}
            if name not in kinds:
                continue
            text = html.unescape(re.sub(r'<[^>]+>', ' ', parts[i + 1])).replace('\xa0', ' ')
            text = re.sub(r'\s+', ' ', text)
            matches = list(date_re.finditer(text))
            assert matches, f'AT {year} {name}: no dates'
            for j, match in enumerate(matches):
                a, am, ay, b, bm, by = match.groups()
                first, last = dt.date(int(ay), AT_MONTHS[am], int(a)), dt.date(int(by), AT_MONTHS[bm], int(b))
                place = text[match.end():matches[j + 1].start() if j + 1 < len(matches) else len(text)]
                if 'alle Bundesländer' in place:
                    codes = AT_STATES.values()
                else:
                    codes = [code for state, code in AT_STATES.items() if re.search(r'(?<!\w)' + state + r'(?!\w)', place)]
                assert codes, f'AT {year} {name}: no states in {place}'
                for code in codes:
                    assert (code, name) not in seen, f'AT duplicate {year} {code} {name}'
                    seen.add((code, name))
                    result.append(row(code, year, kinds[name], first, last, name))
        assert seen == {(code, name) for code in AT_STATES.values() for name in kinds}, f'AT {year}: {seen}'
        stands[year] = f'{year}/{str(year + 1)[-2:]}'
    return result, stands


def portuguese_date(value):
    m = re.search(r'(\d{1,2}) de (' + '|'.join(MONTHS) + r') de (20\d{2})', value)
    assert m, f'PT date: {value}'
    return dt.date(int(m[3]), MONTHS[m[2]], int(m[1]))


def portugal():
    path = RAW / 'pt_school_8368_2024.pdf'
    fetch(PT_PDF, path.name)
    with pdfplumber.open(path) as pdf:
        text = '\n'.join(page.extract_text() for page in pdf.pages)
    fetch(PT_AMEND_2025, 'pt_school_9989_2025.pdf')
    fetch(PT_AMEND_2026, 'pt_school_10430_2026.pdf')
    with pdfplumber.open(RAW / 'pt_school_9989_2025.pdf') as pdf:
        amendment_2025 = '\n'.join(page.extract_text() for page in pdf.pages)
    with pdfplumber.open(RAW / 'pt_school_10430_2026.pdf') as pdf:
        amendment_2026 = '\n'.join(page.extract_text() for page in pdf.pages)
    assert '2025-2026' in amendment_2025 and 'ANEXO II' in amendment_2025
    assert '2026-2027' in amendment_2026 and 'ANEXO I' in amendment_2026
    assert '21 de setembro de 2026' in amendment_2026
    first = text.split('ANEXO I\n', 1)[1].split('ANEXO II\n', 1)[0]
    second = text.split('ANEXO II\n', 1)[1].split('ANEXO III\n', 1)[0]
    years = (2025, 2026, 2027)
    starts, ends, interruptions = {}, {}, {}
    for year in years:
        a = first.split(f'Ano letivo de {year}-{year + 1}', 1)[1].split('Ano letivo de ', 1)[0]
        # "Entre 11 e 15 de setembro" gives the earliest possible return;
        # use it to bound days when every school is still on summer break.
        m = re.search(r'Entre (\d{1,2}) e (\d{1,2}) de setembro de (20\d{2})', a)
        assert m and int(m[3]) == year
        starts[year] = dt.date(year, 9, int(m[1]))
        third = a.split('3.º', 1)[1]
        june = re.findall(r'\d{1,2} de junho de 20\d{2}', third)
        assert june, f'PT {year}: no last school day'
        ends[year] = max(portuguese_date(x) for x in june)
        b = second.split(f'Ano letivo de {year}-{year + 1}', 1)[1].split('Ano letivo de ', 1)[0]
        items = re.findall(r'([123])\.ª\s+(\d{1,2} de \w+ de 20\d{2})\.\s+(\d{1,2} de \w+ de 20\d{2})', b)
        assert len(items) == 3, f'PT {year}: {items}'
        interruptions[year] = items
    amended = re.search(r'1\.ª\s+(\d{1,2} de \w+ de 20\d{2})\.\s+(\d{1,2} de \w+ de 20\d{2})', amendment_2025)
    assert amended, 'PT 2025: amended Christmas dates missing'
    interruptions[2025][0] = ('1', *amended.groups())
    # The Despacho's annex II heads the breaks "Interrupções" and numbers them "1.ª", "2.ª",
    # "3.ª"; it gives them no other names, so the app shows that numbering.
    assert 'Interrupções Início Termo' in second, 'PT: annex II heading missing'
    summer_name = re.search(r'encerram para (férias) durante', text)
    assert summer_name, 'PT source lacks a summer-break name'
    result = []
    # 2027/28 has no published 2028/29 start, so its summer end cannot be bounded.
    for year in (2025, 2026):
        for number, a, b in interruptions[year]:
            kind = {'1': 'christmas', '2': 'winter', '3': 'easter'}[number]
            name = f'{number}.ª interrupção'
            result.append(row('PT', year, kind, portuguese_date(a), portuguese_date(b), name))
        result.append(row('PT', year, 'summer', ends[year] + dt.timedelta(days=1),
                          starts[year + 1] - dt.timedelta(days=1), summer_name[1].capitalize()))
    return result, {2025: '21.08.2025', 2026: '21.08.2026'}


def main():
    sources = {'FR': france(), 'NL': netherlands(), 'AT': austria(), 'PT': portugal()}
    rows = [r for periods, _ in sources.values() for r in periods]
    by_region = defaultdict(list)
    for r in rows:
        by_region[r[0]].append(r)
    for region, periods in by_region.items():
        periods.sort(key=lambda r: r[3])
        assert periods == sorted(set(periods), key=lambda r: r[3]), f'{region}: duplicate rows'
        for left, right in zip(periods, periods[1:]):
            assert left[4] < right[3], f'{region}: overlap {left} {right}'
        for year in {r[1] for r in periods}:
            assert any(r[1] == year and r[2] == 'summer' for r in periods), f'{region} {year}: no summer'
    headers = ['# Foreign school holidays; inclusive first and last free day.']
    urls = {'FR': FR_DATA, 'NL': NL_DATA, 'AT': AT_BASE, 'PT': PT_PDF}
    for country, (periods, stands) in sources.items():
        for year, stand in sorted(stands.items()):
            source = urls[country].format(f'{str(year)[-2:]}_{str(year + 1)[-2:]}') if country == 'AT' else urls[country]
            headers.append(f'# {country} {year}/{str(year + 1)[-2:]} Stand: {stand} source: {source}')
    headers.append(f'# PT amendment 2025: {PT_AMEND_2025}')
    headers.append(f'# PT amendment 2026: {PT_AMEND_2026}')
    lines = headers + ['region\tschool_year\tkind\tfirst\tlast\tname']
    lines += ['\t'.join(map(str, r)) for r in sorted(rows, key=lambda r: (r[3], r[0], r[2]))]
    OUT.write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(f'Wrote {len(rows)} foreign school periods')
    for country, (_, stands) in sources.items():
        print(f'{country}: {min(stands)}/{str(min(stands)+1)[-2:]}–{max(stands)}/{str(max(stands)+1)[-2:]}; Stand {set(stands.values())}')


if __name__ == '__main__':
    main()
