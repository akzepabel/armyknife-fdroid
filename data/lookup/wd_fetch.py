"""wd_fetch.py DIR [NAME…]: the areas behind plate codes from Wikidata (CC0) into DIR/dl/NAME_wd.tsv: German districts and
municipalities, French départements, Austrian districts, Swiss cantons, Italian provinces, Polish powiats.

One row per area and plate code: the area's key (AGS / INSEE département code), its names, own coordinates,
population, area (m²), capital (name, coordinates) and its Wikivoyage and Wikipedia articles in German and English.
"""
import os, sys, time, urllib.error, urllib.parse, urllib.request

UA = {'User-Agent': 'ArmyKnifeDataBuild/1.0 (build script)', 'Accept': 'text/tab-separated-values'}
COMMON = '''
  OPTIONAL { ?k wdt:P625 ?kcoord }
  OPTIONAL { ?k wdt:P1082 ?pop }
  OPTIONAL { ?k p:P2046/psn:P2046/wikibase:quantityAmount ?m2 }  # in m², whatever unit it was entered in
  OPTIONAL { ?k wdt:P36 ?cap. ?cap wdt:P625 ?coord. ?cap rdfs:label ?capname. FILTER(LANG(?capname) = "%s") }
  OPTIONAL { ?k rdfs:label ?name. FILTER(LANG(?name) = "%s") }
  OPTIONAL { ?voyde schema:about ?k; schema:isPartOf <https://de.wikivoyage.org/> }
  OPTIONAL { ?voyen schema:about ?k; schema:isPartOf <https://en.wikivoyage.org/> }
  OPTIONAL { ?wpde schema:about ?k; schema:isPartOf <https://de.wikipedia.org/> }
  OPTIONAL { ?wpen schema:about ?k; schema:isPartOf <https://en.wikipedia.org/> }
}'''
QUERIES = {
    # districts (P440) and district-free cities (AGS P439 of a kreisfreie Stadt), still existing
    'de': '''SELECT ?k ?key ?name ?plate ?kcoord ?pop ?m2 ?capname ?coord ?voyde ?voyen ?wpde ?wpen WHERE {
  { ?k wdt:P440 ?key. } UNION { ?k wdt:P439 ?ags8; wdt:P31/wdt:P279* wd:Q22865. BIND(SUBSTR(?ags8, 1, 5) AS ?key) }
  FILTER(STRLEN(?key) = 5)
  FILTER NOT EXISTS { ?k wdt:P576 ?end }
  OPTIONAL { ?k wdt:P395 ?plate }''' + COMMON % ('de', 'de'),
    'fr': '''SELECT ?k ?key ?name ?kcoord ?pop ?m2 ?capname ?coord ?voyde ?voyen ?wpde ?wpen WHERE {
  VALUES ?type { wd:Q6465 wd:Q202216 }  # départements, overseas ones too
  ?k wdt:P2586 ?key; wdt:P31 ?type.
  FILTER NOT EXISTS { ?k wdt:P576 ?end. FILTER(YEAR(?end) < 2000) }  # Seine (75 until 1968), not Paris (merged 2019)''' + COMMON % ('fr', 'fr'),
    # the others by the key their outlines have: plate code, ISO 3166-2, TERYT powiat
    'at': '''SELECT ?k ?key ?name ?end ?kcoord ?pop ?m2 ?capname ?coord ?voyde ?voyen ?wpde ?wpen WHERE {
  { VALUES ?type { wd:Q871419 wd:Q262882 } ?k wdt:P31 ?type; wdt:P395 ?key. }  # districts, statutory cities
  UNION { VALUES ?k { wd:Q1741 } BIND("W" AS ?key) }  # Vienna
  OPTIONAL { ?k wdt:P576 ?end }''' + COMMON % ('de', 'de'),
    'ch': '''SELECT ?k ?key ?name ?end ?kcoord ?pop ?m2 ?capname ?coord ?voyde ?voyen ?wpde ?wpen WHERE {
  ?k wdt:P31 wd:Q23058; wdt:P300 ?iso. BIND(SUBSTR(?iso, 4) AS ?key)
  OPTIONAL { ?k wdt:P576 ?end }''' + COMMON % ('de', 'de'),
    'it': '''SELECT ?k ?key ?name ?end ?kcoord ?pop ?m2 ?capname ?coord ?voyde ?voyen ?wpde ?wpen WHERE {
  ?k wdt:P17 wd:Q38; wdt:P395 ?key; wdt:P300 ?iso. FILTER(STRSTARTS(?iso, "IT-"))
  OPTIONAL { ?k wdt:P576 ?end }''' + COMMON % ('it', 'it'),
    'pl': '''SELECT ?k ?key ?name ?end ?kcoord ?pop ?m2 ?capname ?coord ?voyde ?voyen ?wpde ?wpen WHERE {
  ?k wdt:P1653 ?key. FILTER(STRLEN(?key) = 4)
  OPTIONAL { ?k wdt:P576 ?end }''' + COMMON % ('pl', 'pl'),
    # German municipalities (AGS P439), for the towns old codes are named after
    'de_gem': '''SELECT ?key ?name ?coord WHERE {
  ?g wdt:P439 ?key; wdt:P625 ?coord; rdfs:label ?name. FILTER(LANG(?name) = "de")
  FILTER NOT EXISTS { ?g wdt:P576 ?end }
}''',
}

out = os.path.join(sys.argv[1], 'dl')
os.makedirs(out, exist_ok=True)
for cc, q in QUERIES.items():
    if len(sys.argv) > 2 and cc not in sys.argv[2:]:
        continue
    url = 'https://query.wikidata.org/sparql?' + urllib.parse.urlencode({'query': q})
    for attempt in range(8):
        try:
            data = urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=180).read()
            break
        except urllib.error.HTTPError as e:  # the query service may allow only one request a minute
            if e.code != 429:
                raise
            print('  429, waiting', e.headers.get('Retry-After'), flush=True)
            time.sleep(int(e.headers.get('Retry-After') or 60) + 5)
    open(os.path.join(out, cc + '_wd.tsv'), 'wb').write(data)
    print(cc, data.count(b'\n'), 'rows', flush=True)
    time.sleep(65)
