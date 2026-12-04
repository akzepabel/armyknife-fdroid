"""Fetch every page of the school books (current revision), store wikitext + revid. Output: books.json"""
import json, re, sys, os
sys.path.insert(0, os.path.dirname(__file__)); from wp import api, allpages
H = 'de.wikibooks.org'
PRE = ['Mathematrix: MA TER/ Theorie', 'Mathematikunterricht', 'Himmelsgesetze der Bewegung', 'Physikunterricht',
       'Anorganische Chemie für Schüler', 'Organische Chemie für Schüler', 'Physik Oberstufe', 'Chemie für Quereinsteiger']
SKIP = re.compile(r'/ Ü/|Aufgaben|Lösung|Übung|Autoren|Spielwiese|Vorlage|Inhaltsverzeichnis|Prüfungsbeispiel', re.I)
out = {}
for pre in PRE:
    for t in allpages(H, pre):
        if SKIP.search(t): continue
        d = api(H, action='parse', page=t, prop='wikitext|revid|sections')['parse']
        out[t] = dict(rev=d['revid'], wt=d['wikitext'], sec=[(s['index'], s['level'], re.sub('<[^>]+>', '', s['line'])) for s in d['sections']])
        print(len(out), t, flush=True)
json.dump(out, open(os.path.join(os.path.dirname(__file__), '..', 'books.json'), 'w'), ensure_ascii=False)
