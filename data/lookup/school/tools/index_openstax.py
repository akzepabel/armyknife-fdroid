"""Index OpenStax CNXML: book -> module -> sections -> paragraphs (raw XML kept for exact cutting)."""
import os, re, json, subprocess, xml.etree.ElementTree as ET
D = os.path.join(os.path.dirname(__file__), '..', 'openstax')
NS = {'c': 'http://cnx.rice.edu/cnxml', 'm': 'http://www.w3.org/1998/Math/MathML', 'col': 'http://cnx.rice.edu/collxml', 'md': 'http://cnx.rice.edu/mdml'}
out = {}
def text(el):
    s = []
    for n in el.iter():
        if n.tag.endswith('}math'):
            s.append(' ⟨' + ''.join(n.itertext()).strip() + '⟩ ')
        elif n.text and not any(n is m or m in [] for m in []):
            pass
    return re.sub(r'\s+', ' ', ''.join(el.itertext())).strip()
for repo in sorted(os.listdir(D)):
    rp = os.path.join(D, repo)
    sha = subprocess.run(['git', '-C', rp, 'rev-parse', 'HEAD'], capture_output=True, text=True).stdout.strip()
    for col in os.listdir(os.path.join(rp, 'collections')):
        tree = ET.parse(os.path.join(rp, 'collections', col)); root = tree.getroot()
        book = root.find('.//md:title', NS).text
        slug = root.find('.//md:slug', NS); slug = slug.text if slug is not None else col.split('.')[0]
        for mod in root.iter('{http://cnx.rice.edu/collxml}module'):
            mid = mod.get('document')
            f = os.path.join(rp, 'modules', mid, 'index.cnxml')
            if not os.path.exists(f): continue
            raw = open(f, encoding='utf-8').read()
            try: m = ET.fromstring(raw)
            except ET.ParseError: continue
            title = m.find('c:title', NS).text if m.find('c:title', NS) is not None else mid
            secs = []
            intro = [dict(tag=c.tag.split('}')[1], id=c.get('id'), text=re.sub(r'\s+', ' ', ''.join(c.itertext())).strip()[:3000]) for c in m.find('c:content', NS) if c.tag.split('}')[1] in ('para','equation','note','list','example')] if m.find('c:content', NS) is not None else []
            if intro: secs.append(dict(id='intro', title='(Einleitung)', paras=intro))
            for sec in m.iter('{http://cnx.rice.edu/cnxml}section'):
                st = sec.find('c:title', NS)
                paras = []
                for child in sec:
                    tag = child.tag.split('}')[1]
                    if tag in ('para', 'equation', 'note', 'list', 'example'):
                        paras.append(dict(tag=tag, id=child.get('id'), text=re.sub(r'\s+', ' ', ''.join(child.itertext())).strip()[:3000]))
                secs.append(dict(id=sec.get('id'), title=(''.join(st.itertext()) if st is not None else ''), paras=paras))
            out[f'{slug}/{mid}'] = dict(repo=repo, sha=sha, book=book, slug=slug, module=mid, title=title, file=os.path.relpath(f, D), secs=secs)
json.dump(out, open(os.path.join(D, '..', 'openstax.json'), 'w'), ensure_ascii=False)
print(len(out), 'modules', sorted({v['book'] for v in out.values()}))
