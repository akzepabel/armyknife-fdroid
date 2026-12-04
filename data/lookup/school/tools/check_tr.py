import json, sys, os, re, xml.etree.ElementTree as ET
sys.path.insert(0, os.path.dirname(__file__)); from os_text import para_text
D = os.path.join(os.path.dirname(__file__), '..'); O = json.load(open(os.path.join(D, 'openstax.json'))); C = '{http://cnx.rice.edu/cnxml}'
norm = lambda s: re.sub(r'\s+', ' ', s).strip()
bad = 0
for f in sys.argv[1:]:
    for t in json.load(open(f)):
        r = ET.parse(os.path.join(D, 'openstax', O[t['src']]['file'])).getroot()
        sec = r.find(f'{C}content') if t['sec'] == 'intro' else next(s for s in r.iter(f'{C}section') if s.get('id') == t['sec'])
        txt = norm(para_text(sec)) + ' ' + norm(''.join(sec.itertext()))
        for e in t['en']:
            if norm(e) not in txt: bad += 1; print('MISSING', t['id'], repr(e[:70]))
print('bad', bad)
