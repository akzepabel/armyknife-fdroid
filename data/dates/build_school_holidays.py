#!/usr/bin/env python3
"""Build school_holidays.tsv solely from KMK PDF calendars; check current-year iCal."""
from __future__ import annotations
import collections
import datetime as dt
import html
from html.parser import HTMLParser
import pathlib
import re
import time
import urllib.parse
import urllib.request
import pdfplumber

ROOT = pathlib.Path(__file__).resolve().parents[2]
RAW = pathlib.Path(__file__).with_name('raw')
OUT = ROOT / 'app/src/main/assets/dates/school_holidays.tsv'
BASE = 'https://www.kmk.org'
UA = 'ArmyKnifeDataBuild/1.0 (build script)'
NAMES = ['Baden-Württemberg', 'Bayern', 'Berlin', 'Brandenburg', 'Bremen', 'Hamburg', 'Hessen', 'Mecklenburg-Vorpommern', 'Niedersachsen', 'Nordrhein-Westfalen', 'Rheinland-Pfalz', 'Saarland', 'Sachsen', 'Sachsen-Anhalt', 'Schleswig-Holstein', 'Thüringen']
STATES = 'BW BY BE BB HB HH HE MV NI NW RP SL SN ST SH TH'.split()
KINDS = 'autumn christmas winter easter whitsun summer'.split()
DATE = re.compile(r'\d{2}\.\d{2}\.')

class Links(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links = []
    def handle_starttag(self, tag, attrs):
        if tag == 'a':
            href = dict(attrs).get('href', '')
            self.links.append(html.unescape(href))

last_request = 0.0
def fetch(url, path, refresh=False):
    global last_request
    if path.exists() and not refresh:
        return path.read_bytes()
    time.sleep(max(0, 1 - (time.monotonic() - last_request)))
    req = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(req, timeout=45) as response:
        data = response.read()
    last_request = time.monotonic()
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)
    return data

def date(token, year):
    day, month = map(int, token.rstrip('.').split('.'))
    return dt.date(year, month, day)

def parse_pdf(path, school_year):
    page = pdfplumber.open(path).pages[0]
    text = page.extract_text()
    stand = re.search(r'Stand:\s*(\d\d\.\d\d\.\d{4})', text).group(1)
    words = page.extract_words(extra_attrs=['fontname'])
    labels = []
    for name, state in zip(NAMES, STATES):
        matches = [w for w in words if w['x0'] < 170 and w['text'] == name.split()[0] and w['top'] > 75]
        if len(matches) != 1:
            raise ValueError(f'{path}: state row {name}: {matches}')
        labels.append((matches[0]['top'], state))
    if labels != sorted(labels):
        raise ValueError(f'{path}: state rows out of order')
    bounds = [(labels[i-1][0] + labels[i][0])/2 if i else labels[i][0]-11 for i in range(16)]
    bounds.append(labels[-1][0]+11)
    # Header positions differ slightly across PDFs; date columns remain in these six bands.
    columns = [180, 270, 360, 450, 540, 630, 730]
    rows = []
    for i, (_, state) in enumerate(labels):
        for col, kind in enumerate(KINDS):
            cell = [w for w in words if bounds[i] <= w['top'] < bounds[i+1] and columns[col] <= w['x0'] < columns[col+1]]
            cell.sort(key=lambda w: (round(w['top']/3), w['x0']))
            # Preserve line order but group tokens into each visual line.
            lines = collections.defaultdict(list)
            for w in cell:
                lines[round(w['top']/4)*4].append(w)
            for line in sorted(lines):
                ws = sorted(lines[line], key=lambda w:w['x0'])
                tokens = [w for w in ws if DATE.fullmatch(w['text'])]
                if not tokens:
                    continue
                # Ranges have a dash between dates, 'und' joins separate one-day periods.
                chunks = re.split(r'\bund\b', ' '.join(w['text'] for w in ws))
                for chunk in chunks:
                    ds = DATE.findall(chunk)
                    if not ds:
                        continue
                    if len(ds) > 2:
                        raise ValueError(f'{path} {state} {kind}: {chunk}')
                    start_year = school_year if col in (0, 1) else school_year+1
                    a = date(ds[0], start_year)
                    b = date(ds[-1], start_year)
                    if b < a:
                        b = date(ds[-1], start_year+1)
                    free = int(any('F3' in w['fontname'] for w in tokens if w['text'] in ds))
                    rows.append((state, kind, a, b, free))
    return stand, rows

def ical_days(data):
    text = data.decode('utf-8-sig').replace('\r\n ', '').replace('\r\n\t', '')
    events = re.findall(r'BEGIN:VEVENT(.*?)END:VEVENT', text, re.S)
    days = set()
    for event in events:
        a = re.search(r'^DTSTART[^:]*:(\d{8})', event, re.M)
        b = re.search(r'^DTEND[^:]*:(\d{8})', event, re.M)
        if not a or not b:
            raise ValueError('iCal missing DTSTART/DTEND')
        first = dt.datetime.strptime(a.group(1), '%Y%m%d').date()
        end = dt.datetime.strptime(b.group(1), '%Y%m%d').date()
        days.update(first + dt.timedelta(days=n) for n in range((end-first).days))
    return days

def expanded(rows):
    return {a+dt.timedelta(days=n) for _,_,a,b,_ in rows for n in range((b-a).days+1)}

def main():
    RAW.mkdir(parents=True, exist_ok=True)
    page = fetch(BASE+'/service/ferienregelung.html', RAW/'ferienregelung.html', refresh=True).decode('utf-8')
    links = Links(); links.feed(page)
    pdfs = {int(m.group(1)): urllib.parse.urljoin(BASE, link) for link in links.links if (m := re.search(r'FER(20\d{2})_\d{2}\.pdf', link)) and int(m.group(1)) >= 2025}
    if not pdfs:
        raise ValueError('No KMK school-year PDF links')
    all_rows = []
    stands = {}
    by_year = {}
    for year, url in sorted(pdfs.items()):
        path = RAW / pathlib.Path(urllib.parse.urlparse(url).path).name
        fetch(url, path)
        stand, rows = parse_pdf(path, year)
        stands[year] = stand
        by_year[year] = rows
        all_rows.extend(rows)
    calendar_page = fetch(BASE+'/service/ferienregelung/ferienkalender.html', RAW/'ferienkalender.html', refresh=True).decode('utf-8')
    current = int(re.search(r'Schuljahr\s+(20\d{2})/(20\d{2})', re.sub('<[^>]*>', ' ', calendar_page)).group(1))
    links = Links(); links.feed(calendar_page)
    feeds = {int(q['state'][0]):urllib.parse.urljoin(BASE, link) for link in links.links if 'ical' in link and (q := urllib.parse.parse_qs(urllib.parse.urlparse(link).query)) and 'state' in q}
    if len(feeds) != 16 or current not in by_year:
        raise ValueError(f'Expected 16 iCal links and PDF for {current}: {len(feeds)}')
    for number, state in enumerate(STATES, 1):
        feed = fetch(feeds[number], RAW/f'{current}_{state}.ics')
        pdf_days = expanded([r for r in by_year[current] if r[0] == state])
        feed_days = ical_days(feed)
        if pdf_days != feed_days:
            raise ValueError(f'{state} {current}: PDF/iCal difference, only PDF {sorted(pdf_days-feed_days)}, only iCal {sorted(feed_days-pdf_days)}')
    for year, rows in by_year.items():
        for state in STATES:
            rs = sorted((r for r in rows if r[0] == state), key=lambda r:r[2])
            if not any(r[1] == 'summer' for r in rs):
                raise ValueError(f'{year} {state}: no summer')
            for j, r in enumerate(rs):
                if r[2] > r[3] or j and rs[j-1][3] >= r[2]:
                    raise ValueError(f'{year} {state}: overlapping/inverted {r}')
    for state in STATES:
        rs = sorted((r for r in all_rows if r[0] == state), key=lambda r:r[2])
        for left, right in zip(rs, rs[1:]):
            if left[3] >= right[2]:
                raise ValueError(f'{state}: overlapping school years: {left}, {right}')
    OUT.parent.mkdir(parents=True, exist_ok=True)
    header = ['# source: https://www.kmk.org/service/ferienregelung.html'] + [f'# {year}/{str(year+1)[-2:]} Stand: {stands[year]}' for year in sorted(stands)]
    lines = header + ['state\tkind\tfirst\tlast\tfree']
    lines += ['\t'.join(map(str, r)) for r in sorted(all_rows, key=lambda r:(r[2],r[0],KINDS.index(r[1])))]
    OUT.write_text('\n'.join(lines)+'\n')
    print(f'Wrote {len(all_rows)} periods: ' + ', '.join(f'{y}: {len(r)}' for y,r in sorted(by_year.items())))
    print('Stand: '+str(stands))

if __name__ == '__main__': main()
