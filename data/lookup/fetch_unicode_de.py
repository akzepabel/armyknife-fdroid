#!/usr/bin/env python3
"""German character names from German Wikipedia's "Unicodeblock …" pages.

python3 -I fetch_unicode_de.py OUT.json LICENCE.txt

Every article page that uses {{Unicodetabelle/Zeile}} and is titled "Unicodeblock …" is read
through the MediaWiki API (50 pages a request) and saved raw as {title: wikitext}; LICENCE.txt
(app/src/main/assets/licenses/unicode-de.txt) credits each page by its revision. Text from
German Wikipedia, CC BY-SA 4.0; build_unicode.py takes the rows' Text fields from it.
"""
import json
import sys
import time
import urllib.parse
import urllib.request

API = 'https://de.wikipedia.org/w/api.php'
UA = 'ArmyKnifeDataBuild/1.0 (build script)'


def get(**params):
    params.update(format='json', formatversion='2')
    req = urllib.request.Request(API + '?' + urllib.parse.urlencode(params), headers={'User-Agent': UA})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


titles, cont = [], {}
while True:
    d = get(action='query', list='embeddedin', eititle='Vorlage:Unicodetabelle/Zeile', einamespace=0, eilimit=500, **cont)
    titles += [p['title'] for p in d['query']['embeddedin'] if p['title'].startswith('Unicodeblock ')]
    if 'continue' not in d:
        break
    cont = d['continue']

pages, revs = {}, {}
for i in range(0, len(titles), 50):
    d = get(action='query', prop='revisions', rvprop='content|ids', rvslots='main', titles='|'.join(titles[i:i + 50]))
    for p in d['query']['pages']:
        pages[p['title']] = p['revisions'][0]['slots']['main']['content']
        revs[p['title']] = p['revisions'][0]['revid']
    time.sleep(1)

json.dump(pages, open(sys.argv[1], 'w', encoding='utf-8'), ensure_ascii=False, indent=0, sort_keys=True)
with open(sys.argv[2], 'w', encoding='utf-8') as o:
    o.write('German character names (Unicode look up)\n\n')
    for t in sorted(revs):
        o.write(f'Wikipedia-Autoren, „{t}“, Version {revs[t]}, https://de.wikipedia.org/w/index.php?oldid={revs[t]}\n')
    o.write('\nThese article tables are licensed under Creative Commons Attribution-ShareAlike 4.0 International: '
            'https://creativecommons.org/licenses/by-sa/4.0/\nNames taken from the tables\' Text column by data/lookup/build_unicode.py; '
            'wiki markup, footnotes and pictures removed, rows with characters lost on Wikipedia ("?") left out.\n')
print(len(pages), 'pages')
