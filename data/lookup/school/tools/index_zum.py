import json, re, sys, os
sys.path.insert(0, os.path.dirname(__file__)); from wp import api, allpages
Z = 'unterrichten.zum.de'
pages = allpages(Z, 'Chemie-Lexikon') + allpages(Z, 'Signifikanztest für binomialverteilte') + [
 'Beschreibende Statistik/Absolute und Relative Häufigkeiten', 'Die Ableitung als Steigung der Tangente',
 'Einführung in die Differentialrechnung/Von der Sekante zur Tangente', 'Geometrische Grundbegriffe/Geraden zueinander',
 'Achsensymmetrische Vierecke und Dreiecke', 'Lernpfad Energie/Leistung: Zeit spielt manchmal eine Rolle']
out = {}
for t in pages:
    if re.search(r'Aufgabe|Übung|Lösung|Klausur|Quiz', t): continue
    try: d = api(Z, action='parse', page=t, prop='wikitext|revid|sections')['parse']
    except Exception as e: print('ERR', t, e); continue
    out[t] = dict(rev=d['revid'], wt=d['wikitext'], host=Z)
    print(len(out), t, flush=True)
json.dump(out, open(os.path.join(os.path.dirname(__file__), '..', 'zum.json'), 'w'), ensure_ascii=False)
