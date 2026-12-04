"""scan_dnb_publishers.py isbn_ranges.tsv dnb_counts.json dnb_all_dnbmarc_YYYYMMDD.{1..5}.mrc.gz: publishers' names per ISBN prefix.

Reads the German National Library's title dumps (data.dnb.de/DNB/, MARC 21, CC0 1.0; about 14 GB, not committed; about 8 minutes).
For each record: the ISBNs in 020 $a, their publisher prefixes by the range file, and the first publisher named in 264 or 260 $b.
Out: the number of records per prefix and its six most common names, for build_isbn_publishers.py. Text stays as the dump has it.
"""
import collections, gzip, json, re, sys, time
ranges,out=sys.argv[1:3]
groups={}
for l in open(ranges,encoding='utf-8'):
    p,_,r=l.rstrip('\n').split('\t')
    groups[p]=[(a,b,int(n)) for a,b,n in (re.split('[-:]',x) for x in r.split(','))]
def prefix(isbn):
    if len(isbn)==10: isbn='978'+isbn[:9]+'0'
    if len(isbn)!=13 or not isbn.isdigit(): return None
    for s in range(9,3,-1):
        g=groups.get(isbn[:s])
        if g:
            seven=isbn[s:12].ljust(7,'0')
            for a,b,n in g:
                if a<=seven<=b and n: return isbn[:s+n]
            return None
counts=collections.defaultdict(collections.Counter); books=collections.Counter()
recs=0;t0=time.time()
def fields(rec):
    base=int(rec[12:17]); d=rec[24:base-1]
    for i in range(0,len(d),12):
        tag=d[i:i+3]
        if tag in (b'020',b'264',b'260'):
            n=int(d[i+3:i+7]);o=int(d[i+7:i+12]); yield tag,rec[base+o:base+o+n-1]
for url in sys.argv[3:]:
    with gzip.open(url,'rb') as z:
        buf=b''
        while True:
            c=z.read(1<<22)
            if not c: break
            buf+=c; parts=buf.split(b'\x1d'); buf=parts.pop()
            for rec in parts:
                recs+=1
                try:
                    isbns=[];names=[]
                    for tag,v in fields(rec):
                        subs=v.split(b'\x1f')[1:]
                        if tag==b'020':
                            isbns+=[s[1:].decode('utf8','replace').split()[0].replace('-','') for s in subs if s[:1]==b'a' and len(s)>1]
                        else:
                            names+=[s[1:].decode('utf8','replace').strip(' ,:;') for s in subs if s[:1]==b'b']
                except Exception: continue
                ks={prefix(i.upper()) for i in isbns}-{None}
                for k in ks:
                    books[k]+=1
                    for n in names[:1]:
                        if n: counts[k][n]+=1
    json.dump({'recs':recs,'secs':time.time()-t0,'books':books,'names':{k:c.most_common(6) for k,c in counts.items()}},open(out,'w'),ensure_ascii=False)
    print(url.split('/')[-1],recs,int(time.time()-t0),'s',len(counts),'prefixes',flush=True)
