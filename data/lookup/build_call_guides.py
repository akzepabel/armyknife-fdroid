"""What to say when calling 112 and the Giftnotruf → assets/lookup/call_guides.tsv: group, kind (title or item), text, detail.
The lists are our own wording (since 2026-12-03), not quotes, so the app can be published as free software.
They follow what the sources ask for, without copying their text:
- "112": the questions of the DRK first aid handbook's "Notruf 112" (where, what, how many, which injuries,
  dangers, stay on the line).
- "poison": the details the Mainz poison centre's flyer "Erste Hilfe bei Vergiftungen" asks callers to have ready.
- "mainz_name": the centre's official name, the heading (h1 since 2026-10, h2 before) naming Saarland on
  https://www.unimedizin-mainz.de/giz/; a name, checked against the page.
A "title" row per group holds the heading above its list. Edit the wording here, never in the TSV.
Usage: python3 -I data/lookup/build_call_guides.py   (downloads to the ignored data/lookup/raw/callguides/)
"""
import html, os, re, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.join(HERE, 'raw', 'callguides')
OUT = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'assets', 'lookup', 'call_guides.tsv')
GIZ = 'https://www.unimedizin-mainz.de/giz/'

EMERGENCY = ('Notruf 112', [
    ('Sag, wo du bist', '(Adresse, Stockwerk, Gebäude; auf der Autobahn Richtung und Kilometer)'),
    ('Sag, was passiert ist', ''),
    ('Sag, wie viele Menschen betroffen sind', ''),
    ('Beschreib Verletzungen oder Beschwerden', '(z. B. bewusstlos, atmet nicht, blutet stark)'),
    ('Nenne Gefahren vor Ort', '(z. B. Feuer, Rauch, Gas, Strom, Verkehr)'),
    ('Bleib am Telefon', '(die Leitstelle beendet das Gespräch und hat oft noch Fragen)'),
])

POISON = ('Das solltest du sagen können', [
    ('Wer?', '(Alter und ungefähres Gewicht)'),
    ('Was?', '(Produkt, Pflanze oder Medikament; Packung bereithalten)'),
    ('Wie viel?', ''),
    ('Wann?', ''),
    ('Wie?', '(geschluckt, eingeatmet, auf die Haut oder in die Augen)'),
    ('Welche Beschwerden?', '(Atmung, Bewusstsein, Erbrechen, Aussehen)'),
    ('Rückrufnummer', '(unter der du erreichbar bist)'),
])


def fetch(url, name):
    path = os.path.join(RAW, name)
    if not os.path.exists(path):
        os.makedirs(RAW, exist_ok=True)
        req = urllib.request.Request(url, headers={'User-Agent': 'ArmyKnifeDataBuild/1.0 (build script)'})
        with urllib.request.urlopen(req, timeout=60) as r, open(path, 'wb') as f:
            f.write(r.read())
    return path


def clean(s):
    return ' '.join(html.unescape(s).split())


rows = []
for group, (title, items) in (('112', EMERGENCY), ('poison', POISON)):
    rows.append((group, 'title', title, ''))
    rows += [(group, 'item', text, detail) for text, detail in items]

giz = open(fetch(GIZ, 'giz.html'), encoding='utf-8').read()
name = [clean(n) for n in re.findall(r'<h[12][^>]*>([^<]*Saarland[^<]*)</h[12]>', giz)]
assert name == ['Giftinformationszentrum der Länder Rheinland-Pfalz und Hessen sowie für das Saarland'], name
rows.append(('mainz_name', 'title', name[0], ''))

with open(OUT, 'w', encoding='utf-8') as f:
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(len(rows), 'rows →', os.path.relpath(OUT))
