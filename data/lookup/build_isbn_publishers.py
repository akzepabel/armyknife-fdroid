"""build_isbn_publishers.py wikidata.tsv dnb_counts.json isbn_ranges.tsv isbn_publishers.txt: publishers' names by their ISBN prefix.

wikidata.tsv is the answer to isbn_publishers.rq (Wikidata property P3035, CC0). A prefix stays only if the range file says
a publisher's part there has exactly that length, so a whole ISBN or a mistyped prefix falls out.

dnb_counts.json comes from scan_dnb_publishers.py (German National Library, CC0) and fills in the German-language group 978-3
where Wikidata has no name. A name is the catalogue's own spelling, chosen by rule, and stays out unless the prefix has at least
5 records, its names agree on at least 40% of them, and it says more than "Selbstverlag". Seven-digit publisher parts stay out:
they mostly belong to self-publishers, often private people. Names sharing their words count together ("Schmidt" and "Verlag Ph.
C.W. Schmidt"), and the most common one with more than one word is shown, if it has a tenth of them.

Out, compact because the prefixes are sorted and the names repeat: one line per prefix, a hex digit for how many leading digits it
shares with the line before, then the rest of its digits; an empty line; then in the same order the German name, and after a tab the
English name if it differs, each falling back on the other or on any language's. Several Wikidata publishers on one prefix are joined by " · ".
"""
import collections, json, os, re, sys, unicodedata

src, dnb, ranges, out = sys.argv[1:5]

groups = {}
for line in open(ranges, encoding='utf-8'):
    prefix, _agency, rules = line.rstrip('\n').split('\t')
    groups[prefix] = [(a, b, int(n)) for a, b, n in (re.split('[-:]', r) for r in rules.split(','))]


def fits(digits):
    for size in range(9, 3, -1):
        rules = groups.get(digits[:size])
        if rules:
            part = digits[size:]
            return bool(part) and any(n == len(part) and a <= part.ljust(7, '0') and part.ljust(7, '9') <= b for a, b, n in rules)
    return False


def label(cell):
    m = re.match(r'"(.*)"@', cell)
    return m.group(1).replace('\\"', '"').replace('\\\\', '\\').strip() if m else ''


names = {}
total = dropped = nameless = 0
lines = open(src, encoding='utf-8').read().split('\n')
for line in lines[1:]:
    if not line.strip():
        continue
    total += 1
    cells = (line.split('\t') + [''] * 6)[:6]
    value = re.match(r'"?([^"]*)', cells[1]).group(1)
    digits = value.replace('-', '')
    if not re.fullmatch(r'97[89](-\d+){2}', value) or not fits(digits):
        dropped += 1
        continue
    de, en, other = label(cells[2]), label(cells[3]), label(cells[4]) or label(cells[5])
    if not (de or en or other):
        nameless += 1
        continue
    names.setdefault(digits, {})[cells[0]] = (de or en or other, en or other or de)

rows = {}
for digits in names:
    people = sorted(names[digits].values())
    de = ' · '.join(dict.fromkeys(p[0] for p in people))
    en = ' · '.join(dict.fromkeys(p[1] for p in people))
    rows[digits] = (de, '' if en == de else en)
print(total, 'Wikidata rows,', dropped, 'not fitting the ranges,', nameless, 'nameless,', len(rows), 'prefixes kept')

# the catalogue's marks around words left out of sorting, as in "\x98de\x9c Gruyter"
MARKS = re.compile('[\x88\x89\x98\x9c]')
FILLER = {'verlag', 'verl', 'verlags', 'gmbh', 'ag', 'kg', 'co', 'und', 'edition', 'ed', 'publ', 'press', 'buchverlag'}
NOBODY = re.compile(r'(?i)selbstverl|eigenverl|selbst|^s\.\s?n\.?$|^\[|^verl\.?$|^verlag$')
# a place or body missing its name: which university, which museum, the catalogue doesn't say here
BARE = re.compile(r'(?i)^(techn\. )?(univ|hochsch|fachhochsch|bibliothek|museum|inst|landesmuseum|stadtarchiv|archiv)[^ ]*( ?-?verl\.?)?$')


def words(name):
    return frozenset(w for w in re.findall(r'\w+', unicodedata.normalize('NFKD', name).casefold()) if w not in FILLER)


def spelled(name):
    return re.sub(r'\s+', ' ', MARKS.sub('', unicodedata.normalize('NFC', name))).strip(' ,:;')


def chosen(found, books):
    counts = collections.Counter()
    for name, n in found:
        counts[spelled(name)] += n
    counts = collections.Counter({k: v for k, v in counts.items() if k and not NOBODY.search(k)})
    if not counts:
        return None
    top = counts.most_common(1)[0][0]
    core = words(top)
    kin = {k: v for k, v in counts.items() if words(k) and (words(k) <= core or core <= words(k))}
    together = sum(kin.values())
    if together < 0.4 * books:
        return None
    # the same name written with other spaces or points counts once
    spellings = collections.Counter()
    first = {}
    for k, v in kin.items():
        key = re.sub(r'\W', '', k.casefold())
        spellings[key] += v
        first.setdefault(key, k)
    fuller = [(v, first[key]) for key, v in spellings.items() if len(first[key].split()) > 1 and v >= 0.1 * together]
    pick = max(fuller)[1] if fuller else top
    return None if BARE.match(pick) else pick


scan = json.load(open(dnb, encoding='utf-8'))
added = thin = unclear = 0
for digits, found in scan['names'].items():
    if not digits.startswith('9783') or digits in rows or len(digits) - 4 >= 7 or not fits(digits):
        continue
    books = scan['books'].get(digits, 0)
    if books < 5:
        thin += 1
        continue
    name = chosen(found, books)
    if name is None:
        unclear += 1
        continue
    rows[digits] = (name, '')
    added += 1
print('DNB:', scan['recs'], 'records,', added, 'prefixes added,', thin, 'with under 5 records,', unclear, 'unclear')

with open(out, 'w', encoding='utf-8', newline='\n') as f:
    previous = ''
    for digits in sorted(rows):
        shared = len(os.path.commonprefix([previous, digits]))
        f.write(f'{shared:x}{digits[shared:]}\n')
        previous = digits
    f.write('\n')
    for digits in sorted(rows):
        de, en = rows[digits]
        f.write(f'{de}\t{en}\n' if en else f'{de}\n')
print(len(rows), 'prefixes in all,', sum(1 for d in rows if d.startswith('9783')), 'in 978-3')
