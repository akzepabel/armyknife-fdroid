import json, csv, glob, collections
T=json.load(open('topics.json')); TOP=list(csv.DictReader(open('topics.tsv'),delimiter='\t'))
glm={}
for f in glob.glob('glm/norm_*.tsv'):
    for r in csv.DictReader(open(f),delimiter='\t'): glm.setdefault(r['id'],r)
fin=collections.defaultdict(list)
for r in csv.DictReader(open('picks_final.tsv'),delimiter='\t'): fin[r['id']].append(r)
CALC={k:'decided' for k in ['quadrat','quadfkt','kurven','ableitregeln','biquad','skalar','gleichung','stoffmenge']}
CAND={'quadfkt':'Scheitelpunktform per quadratischer Ergänzung','kurven':'Kurvendiskussion für Polynome (Nullstellen, Extrema, Wendepunkte)','ableitregeln':'Ableitung eines Polynoms Term für Term','biquad':'Substitution z = x², dann abc-Formel','skalar':'Skalarprodukt und Winkel zweier Vektoren','gleichung':'Reaktionsgleichung ausgleichen','stoffmenge':'Molare Masse aus einer Summenformel (H₂SO₄) mit den Daten der Elemente'}
NOTE={'biquad':'MathGymOS (Achsenschnittpunkte) explains the substitution, but: "Polynomen 4. Grades", "setzt man sich ein z=x² … ein", "f(x)=az²+bz+c" (mixes x and z), missing commas; it also uses the pq-Formel'}
import re, html as H, sys
sys.path.insert(0, '.'); from figures import FIG
LEG={l.split('\t')[0]:l.rstrip('\n').split('\t')[1] for l in open('legends.tsv') if '\t' in l}
OS=json.load(open('openstax.json'))
TR=collections.defaultdict(list)
for f in sorted(glob.glob('tr_*.json')):
    for x in json.load(open(f)): TR[x['id']].append(x)
def texify(s): return re.sub(r'\$(.+?)\$', lambda m: '<span class="tex" data-mode="inline">'+H.escape(m.group(1))+'</span>', s)
def trq(x):
    m=OS[x['src']]
    sec=next((s['title'] for s in m['secs'] if s['id']==x['sec']), '')
    return dict(label=x['label'], html=texify(x['de']), page=m['book']+' · '+m['title'], section=sec, rev=m['sha'][:10],
                url=f"https://github.com/openstax/{m['repo']}/blob/{m['sha']}/{m['file'].split('/',1)[1]}", site='OpenStax', lic='CC BY 4.0', cut=False, tr=True, en=x['en'])
import xml.etree.ElementTree as ET
sys.path.insert(0,'tools'); from os_text import para_text
CX='{http://cnx.rice.edu/cnxml}'
ENT={l.split('\t')[0]:l.rstrip('\n').split('\t')[1] for l in open('en_titles.tsv') if '\t' in l}
AREA={'Zahlen & Rechnen':'Numbers & arithmetic','Terme & Gleichungen':'Terms & equations','Funktionen':'Functions','Geometrie':'Geometry','Daten & Zufall':'Data & probability','Analysis':'Calculus','Vektoren':'Vectors','Mechanik':'Mechanics','Energie':'Energy','Wärme':'Heat','Elektrizität':'Electricity','Optik':'Optics','Schwingungen und Wellen':'Oscillations and waves','Atom- und Kernphysik':'Atomic and nuclear physics','Quanten':'Quantum physics','Astrophysik':'Astrophysics','Stoffmenge':'Amount of substance','Reaktionen':'Reactions','Lösungen':'Solutions','Säuren und Basen':'Acids and bases','Gleichgewicht':'Equilibrium','Energetik':'Energetics','Elektrochemie':'Electrochemistry','Analytik':'Analysis (chemistry)'}
ENA=json.load(open('en_auto.json'))
def items_of(src, sec):
    r=ET.parse(os.path.join('openstax',OS[src]['file'])).getroot()
    s=r.find(f'{CX}content') if sec=='intro' else next(x for x in r.iter(f'{CX}section') if x.get('id')==sec)
    out=[]
    for c in s.iter():
        if c.tag in (f'{CX}item', f'{CX}para'):
            tx=para_text(c)
            if tx and '[FIGURE]' not in tx and not any(tx in o for o in out): out.append(tx)
    return [re.sub(r'\s*See\s*(,?\s*(and)?\s*)*\.\s*$','.',o).strip() for o in out]
def norm(s): return re.sub(r'\s+',' ',s).strip()
def enblock(src, sec, its):
    m=OS[src]; title=next((s['title'] for s in m['secs'] if s['id']==sec), '')
    body='<ul>'+''.join('<li>'+texify(H.escape(i).replace('\n','<br>'))+'</li>' for i in its)+'</ul>'
    return dict(html=body, page=m['book']+' · '+m['title'], section=title, rev=m['sha'][:10], url=f"https://github.com/openstax/{m['repo']}/blob/{m['sha']}/{m['file'].split('/',1)[1]}")
import os
out=[]
for r in TOP:
    tid=r['id']; q=T.get(tid,{}).get('quotes',[])
    if tid in NOTE: reason=NOTE[tid]
    elif tid in fin: reason='; '.join(x['skipped'] for x in fin[tid] if x['skipped'])
    elif tid in glm: reason=glm[tid].get('skipped','')
    else: reason='no candidate in the school books or ZUM'
    cand_txt=CAND.get(tid)
    enb=[]
    for x in TR.get(tid,[]):
        its=items_of(x['src'],x['sec']); full=[i for i in its if any(norm(e) in norm(i) for e in x['en'])]
        if full: enb.append(enblock(x['src'],x['sec'],full))
    if not enb and ENA.get(tid,{}).get('items'):
        enb.append(enblock(ENA[tid]['src'],ENA[tid]['sec'],ENA[tid]['items']))
    rep=[x for x in TR.get(tid,[]) if x.get('mode')=='replace']
    if rep:
        reason=('Ersetzt (deutsches Zitat war lückenhaft): '+'; '.join(sorted({x['page'] for x in q})) ) if q else reason
        q=[]
    out.append(dict(id=tid,s=r['subject'],a=r['area'],t=r['title'],ent=ENT.get(tid,r['title']),ena=AREA.get(r['area'],r['area']),en=enb,f=r['formula'],q=[{k:x[k] for k in ('label','html','page','section','rev','url','site','lic','cut')} for x in q]+[trq(x) for x in TR.get(tid,[])],leg='',fig=FIG.get(tid,''),note=reason,calc=CALC.get(tid),cand=None,calcnote=cand_txt))
LEGEN={l.split('\t')[0]:l.rstrip('\n').split('\t')[1] for l in open('legends_en.tsv') if '\t' in l} if os.path.exists('legends_en.tsv') else {}
for o in out:
    if not o['q']: o['leg']=LEG.get(o['id'],'')
    if not o['en']: o['legen']=LEGEN.get(o['id'],'')
json.dump(out,open('overview.json','w'),ensure_ascii=False)
S=json.load(open('samples.json')); img=dict(S['_img_bruch_credit'], src=S['_img_bruch'])
t=open('overview_template.html').read().replace('/*DATA*/',json.dumps(out,ensure_ascii=False).replace('</script','<\\/script')).replace('/*IMG*/',json.dumps(img))
open('schulhelfer-themenliste.html','w').write(t)
print(len(out), sum(1 for o in out if o['q']))
