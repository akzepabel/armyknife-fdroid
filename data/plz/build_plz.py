"""build_plz.py OSM_PBF BNETZA_DIR WORK_DIR [OUT_DIR]: German postcodes, streets and Vorwahlen for the
offline PLZ und Vorwahlen section.

Inputs:
- OSM_PBF: Geofabrik's germany-latest.osm.pbf (© OpenStreetMap contributors, ODbL). Used: Gemeinden
  (boundary=administrative with de:amtlicher_gemeindeschluessel), PLZ areas (boundary=postal_code), named roads
  and paths (highway=* + name) and address street names (addr:street, addr:place, addr:postcode).
- BNETZA_DIR: the Bundesnetzagentur's Vorwahlverzeichnis (vwv/NVONB.INTERNET.*.ONB.csv, Datenlizenz Deutschland –
  Namensnennung – 2.0) and its Ortsnetzbereich outlines (onb/ONB_BnetzA_DHDN_Gauss3d-3.shp). The outlines are only
  used here, to tell which Vorwahl a street, PLZ and Gemeinde has; they are not shipped.
- WORK_DIR: caches of the slow steps (the boundaries, the street points, which area each point lies in), reused
  when present; delete them to rebuild from a new extract.

Needs osmium (pyosmium), shapely 2, numpy, pyshp and pyproj, e.g. in a venv:
  python3 -m venv ~/lab/plz-streets/.venv && ~/lab/plz-streets/.venv/bin/pip install osmium shapely numpy pyshp pyproj
  ~/lab/plz-streets/.venv/bin/python -I data/plz/build_plz.py germany-latest.osm.pbf bnetza work
Reading the extract takes about 15 minutes and 8 GB of disk for the node index (deleted after).

Writes OUT_DIR (default app/src/main/assets/plz), all big-endian:

places.bin: "PLZ1", the data's date (UTF), then
  Länder: u8 count; each: two-digit key (UTF), name (UTF)
  Kreise: u16 count; each: five-digit key (UTF), name (UTF)
  Gemeinden: u16 count, sorted by AGS; each: AGS (UTF), name (UTF), Kreis index (u16), a spot inside it as
    lat, lon × 10^5 (i32 each), its PLZ (u8 count, u16 indices), its Vorwahlen, most streets first (u8 count, u16 indices)
  PLZ: u16 count, by code; each: code (i32), the post's place name (UTF), a spot inside it (i32 lat, lon × 10^5),
    its Gemeinden (u8 count, u16 indices), its Vorwahlen (u8 count, u16 indices)
  Vorwahlen: u16 count, by code; each: code without the leading 0 (UTF), place name (UTF), its Gemeinden (u16 count,
    u16 indices), its PLZ (u16 count, u16 indices)
streets.bin: "STR1", u32 name count, then each name (u8 length, UTF-8), sorted by fold() (the app's search
  key), then per name: varint street count, and per street (sorted by Gemeinde): varint Gemeinde index delta; when
  the Gemeinde has more than one PLZ, varint count and varint indices into the Gemeinde's PLZ list; when it has
  more than one Vorwahl, varint index into the Gemeinde's Vorwahl list; then the street's middle as zigzag
  varints of lat and lon × 10^4 from the Gemeinde's spot.
plz_shapes.bin, gem_shapes.bin: outlines in the format of lookup/areas.bin (key = PLZ code or AGS).
"""
import array
import collections
import csv
import glob
import os
import pickle
import struct
import sys
import unicodedata

import numpy as np
import osmium
import osmium.filter
import pyproj
import shapefile
import shapely
from shapely.strtree import STRtree

OSM, BNA, WORK = sys.argv[1], sys.argv[2], sys.argv[3]
OUT = sys.argv[4] if len(sys.argv) > 4 else os.path.join(os.path.dirname(__file__), '..', '..', 'app', 'src', 'main', 'assets', 'plz')
os.makedirs(WORK, exist_ok=True)
os.makedirs(OUT, exist_ok=True)


def work(name):
    return os.path.join(WORK, name)


# --- 1. boundaries ------------------------------------------------------------------------------------------------

def wanted(tags):
    b = tags.get('boundary')
    if b == 'administrative':
        return 'de:amtlicher_gemeindeschluessel' in tags or 'de:regionalschluessel' in tags
    return b == 'postal_code' and 'postal_code' in tags


if not os.path.exists(work('boundaries.pkl')):
    cut = work('boundaries.osm.pbf')
    with osmium.BackReferenceWriter(cut, ref_src=OSM, overwrite=True) as w:
        for r in osmium.FileProcessor(OSM, osmium.osm.RELATION):
            if wanted(r.tags):
                w.add_relation(r)
    wkb = osmium.geom.WKBFactory()
    admin, plz = [], []
    for a in osmium.FileProcessor(cut).with_areas():
        if not isinstance(a, osmium.osm.Area) or a.from_way() or not wanted(a.tags):
            continue
        t = a.tags
        try:
            g = shapely.wkb.loads(wkb.create_multipolygon(a), hex=True)
        except Exception as e:
            print('skipped broken area', a.orig_id(), t.get('name'), e)
            continue
        if t.get('boundary') == 'postal_code':
            plz.append(dict(plz=t['postal_code'], note=t.get('note', ''), geom=g))
        else:
            admin.append(dict(ags=t.get('de:amtlicher_gemeindeschluessel', ''), rs=t.get('de:regionalschluessel', ''),
                              level=int(t.get('admin_level', '0') or 0), name=t.get('name', ''), geom=g))
    pickle.dump(dict(admin=admin, plz=plz), open(work('boundaries.pkl'), 'wb'))

# --- 2. street names and their points -----------------------------------------------------------------------------

ROAD = {'residential', 'living_street', 'pedestrian', 'unclassified', 'tertiary', 'secondary', 'primary', 'trunk',
        'road', 'tertiary_link', 'secondary_link', 'primary_link', 'busway'}
SERVICE = {'service'}
PATH = {'track', 'footway', 'path', 'cycleway', 'bridleway', 'steps'}

if not os.path.exists(work('streets.npz')):
    strings, sid = [], {}

    def s(v):
        i = sid.get(v)
        if i is None:
            i = sid[v] = len(strings)
            strings.append(v)
        return i

    rec_name, rec_kind, rec_pc, rec_city = array.array('i'), array.array('b'), array.array('i'), array.array('i')
    px, py, prec = array.array('f'), array.array('f'), array.array('i')

    def add(name, kind, pc, city, coords):
        r = len(rec_name)
        rec_name.append(s(name))
        rec_kind.append(kind)
        rec_pc.append(s(pc) if pc else -1)
        rec_city.append(s(city) if city else -1)
        for x, y in coords:
            px.append(x)
            py.append(y)
            prec.append(r)

    def way_coords(w, cap):
        pts = [(n.location.lon, n.location.lat) for n in w.nodes if n.location.valid()]
        if len(pts) > cap:
            step = (len(pts) - 1) / (cap - 1)
            pts = [pts[round(i * step)] for i in range(cap)]
        return pts

    store = work('nodes.idx')
    fp = (osmium.FileProcessor(OSM, osmium.osm.NODE | osmium.osm.WAY)
          .with_locations('sparse_file_array,' + store)
          .with_filter(osmium.filter.KeyFilter('highway', 'addr:street', 'addr:place')))
    for o in fp:
        t = o.tags
        street, place = t.get('addr:street') or None, t.get('addr:place') or None
        if street or place:
            if o.is_node():
                c = [(o.location.lon, o.location.lat)] if o.location.valid() else []
            else:
                pts = way_coords(o, 10_000)
                c = [(sum(p[0] for p in pts) / len(pts), sum(p[1] for p in pts) / len(pts))] if pts else []
            if c:
                if street:
                    add(street, 3, t.get('addr:postcode'), t.get('addr:city'), c)
                if place:
                    add(place, 4, t.get('addr:postcode'), t.get('addr:city'), c)
        if o.is_way():
            hw, name = t.get('highway'), t.get('name')
            if hw and name:
                kind = 0 if hw in ROAD else 1 if hw in SERVICE else 2 if hw in PATH else None
                if kind is not None:
                    c = way_coords(o, 16)
                    if c:
                        add(name, kind, t.get('postal_code') or t.get('addr:postcode'), None, c)
    np.savez(work('streets.npz'), rec_name=np.frombuffer(rec_name, dtype=np.int32),
             rec_kind=np.frombuffer(rec_kind, dtype=np.int8), rec_pc=np.frombuffer(rec_pc, dtype=np.int32),
             rec_city=np.frombuffer(rec_city, dtype=np.int32), px=np.frombuffer(px, dtype=np.float32),
             py=np.frombuffer(py, dtype=np.float32), prec=np.frombuffer(prec, dtype=np.int32))
    pickle.dump(strings, open(work('strings.pkl'), 'wb'))
    os.remove(store)

# --- 3. which Gemeinde, PLZ and Vorwahl each point lies in --------------------------------------------------------

B = pickle.load(open(work('boundaries.pkl'), 'rb'))
S = np.load(work('streets.npz'))
strings = pickle.load(open(work('strings.pkl'), 'rb'))
gems_all = [a for a in B['admin'] if len(a['ags']) == 8]
plzs_all = B['plz']

vwv = sorted(glob.glob(os.path.join(BNA, 'vwv', '*.csv')))[-1]
onb_name = {r['Ortsnetzkennzahl']: r['Ortsnetzname'] for r in csv.DictReader(open(vwv, encoding='utf-8-sig'), delimiter=';')
            if r.get('KennzeichenAktiv', '1') == '1'}
shp = glob.glob(os.path.join(BNA, 'onb', '*.shp'))[0]
to_wgs = pyproj.Transformer.from_crs(open(shp[:-4] + '.prj').read(), 'EPSG:4326', always_xy=True)
onbs = []
for sr in shapefile.Reader(shp).iterShapeRecords():
    code = sr.record[0].strip()
    g = shapely.geometry.shape(sr.shape.__geo_interface__)
    g = shapely.transform(g, lambda xy: np.column_stack(to_wgs.transform(xy[:, 0], xy[:, 1])))
    onbs.append(dict(code=code, geom=shapely.make_valid(g)))
print('Vorwahlen', len(onb_name), 'outlines', len(onbs), 'without a name', [o['code'] for o in onbs if o['code'] not in onb_name])


def assign(px, py, polys, prefer=None):
    tree = STRtree([p['geom'] for p in polys])
    out = np.full(len(px), -1, dtype=np.int32)
    best = np.full(len(px), -1, dtype=np.int32)
    for s0 in range(0, len(px), 1_000_000):
        pi, gi = tree.query(shapely.points(px[s0:s0 + 1_000_000], py[s0:s0 + 1_000_000]), predicate='within')
        if prefer is None:
            out[s0 + pi] = gi
            continue
        for p, g in zip(pi, gi):
            k = prefer(polys[g])
            if out[s0 + p] < 0 or k > best[s0 + p]:
                out[s0 + p], best[s0 + p] = g, k
        print('  ', s0 + len(pi), flush=True)
    return out


px, py, prec = S['px'], S['py'], S['prec']
q = np.round(px.astype(np.float64) * 1e5).astype(np.int64) * 100_000_000 + np.round(py.astype(np.float64) * 1e5).astype(np.int64)
uq, inv = np.unique(q, return_inverse=True)
first = np.zeros(len(uq), dtype=np.int64)
first[inv] = np.arange(len(q))
ux, uy = px[first], py[first]
if os.path.exists(work('assign.npz')):
    A = np.load(work('assign.npz'))
    ug, up = A['ug'], A['up']
else:
    ug = assign(ux, uy, gems_all, prefer=lambda a: a['level'])
    up = assign(ux, uy, plzs_all)
    np.savez(work('assign.npz'), ug=ug, up=up)
if os.path.exists(work('assign_onb.npy')):
    uo = np.load(work('assign_onb.npy'))
else:
    uo = assign(ux, uy, onbs)
    np.save(work('assign_onb.npy'), uo)
pg, pp, po = ug[inv], up[inv], uo[inv]
del q, uq, first, ux, uy, inv, ug, up, uo

# --- 4. tables ----------------------------------------------------------------------------------------------------

DATE = osmium.io.Reader(OSM, osmium.osm.NOTHING).header().get('osmosis_replication_timestamp', '')[:10] or 'unrecorded'

land_name, kreis_name = {}, {}
for a in B['admin']:
    key = a['ags'] or a['rs'][:5]
    if a['level'] == 4 and len(key) >= 2:
        land_name.setdefault(key[:2], a['name'])
    if a['level'] in (5, 6) and len(key) == 5:
        kreis_name.setdefault(key, a['name'])
    if a['level'] == 6 and len(a['ags']) == 8:
        kreis_name.setdefault(a['ags'][:5], a['name'])

# Gemeinden that have streets, by AGS; the most specific polygon of an AGS
used_g = sorted({int(g) for g in np.unique(pg) if g >= 0}, key=lambda g: (gems_all[g]['ags'], -gems_all[g]['level']))
gem_of_ags = {}
for g in used_g:
    gem_of_ags.setdefault(gems_all[g]['ags'], g)
GEMS = sorted(gem_of_ags.values(), key=lambda g: gems_all[g]['ags'])
gidx_of = {g: i for i, g in enumerate(GEMS)}
for g in used_g:  # a second polygon with the same AGS maps onto the first
    gidx_of.setdefault(g, gidx_of[gem_of_ags[gems_all[g]['ags']]])
kreise = sorted({gems_all[g]['ags'][:5] for g in GEMS})
kidx = {k: i for i, k in enumerate(kreise)}
laender = sorted({k[:2] for k in kreise})
PLZ = sorted({p['plz'] for p in plzs_all if p['plz'].isdigit() and len(p['plz']) == 5})
pidx = {c: i for i, c in enumerate(PLZ)}
plz_geom = collections.defaultdict(list)
plz_note = {}
for p in plzs_all:
    if p['plz'] in pidx:
        plz_geom[p['plz']].append(p['geom'])
        n = p['note'].strip()
        if n.startswith(p['plz']):
            n = n[len(p['plz']):].strip(' ,')
        if n:
            plz_note.setdefault(p['plz'], n)
ONB = sorted(onb_name)
oidx = {c: i for i, c in enumerate(ONB)}

rec_name, rec_kind, rec_pc = S['rec_name'], S['rec_kind'], S['rec_pc']
lut_g = np.full(len(gems_all), -1, dtype=np.int32)
for g, i in gidx_of.items():
    lut_g[g] = i
lut_p = np.array([pidx.get(p['plz'], -1) for p in plzs_all], dtype=np.int32)
lut_o = np.array([oidx.get(o['code'], -1) for o in onbs], dtype=np.int32)
P_G = np.where(pg >= 0, lut_g[np.maximum(pg, 0)], -1).astype(np.int32)
ok = P_G >= 0
print('points', len(P_G), 'outside Gemeinden', int((~ok).sum()), flush=True)
P_G = P_G[ok]
P_P = np.where(pp >= 0, lut_p[np.maximum(pp, 0)], -1).astype(np.int32)[ok]
P_O = np.where(po >= 0, lut_o[np.maximum(po, 0)], -1).astype(np.int32)[ok]
del pg, pp, po
P_R = prec[ok]
P_X, P_Y = px[ok], py[ok]
del px, py, prec, ok
P_N = rec_name[P_R]
P_K = rec_kind[P_R]
# a street = a name in a Gemeinde
NN = int(rec_name.max()) + 1
pair_key, P_S = np.unique(P_G.astype(np.int64) * NN + P_N, return_inverse=True)
P_S = P_S.astype(np.int32)
pair_g, pair_n = (pair_key // NN).astype(np.int32), (pair_key % NN).astype(np.int32)
del pair_key, P_N
print('streets', len(pair_g), flush=True)


def counts(a, b, mask=None):
    """{a: Counter(b)} over the points where both are known"""
    m = (a >= 0) & (b >= 0)
    if mask is not None:
        m &= mask
    k, n = np.unique(a[m].astype(np.int64) * 1_000_000 + b[m], return_counts=True)
    out = collections.defaultdict(collections.Counter)
    for kk, nn in zip(k.tolist(), n.tolist()):
        out[kk // 1_000_000][kk % 1_000_000] = nn
    return out


# the postcode an address gives, as a PLZ index
pc_idx = np.full(len(strings), -1, dtype=np.int64)
for i, v in enumerate(strings):
    c = v.strip()
    if c in pidx:
        pc_idx[i] = pidx[c]
pcs = rec_pc[P_R]
P_A = np.where((P_K >= 3) & (pcs >= 0), pc_idx[np.maximum(pcs, 0)], -1).astype(np.int32)
del pcs, P_K, P_R
pair_poly = counts(P_S, P_P)
pair_addr = counts(P_S, P_A)
pair_onb = counts(P_S, P_O)
gem_plz_n = counts(P_G, P_P)
gem_onb_n = counts(P_G, P_O)
plz_gem_n = counts(P_P, P_G)
plz_onb_n = counts(P_P, P_O)
onb_gem_n = counts(P_O, P_G)
onb_plz_n = counts(P_O, P_P)
# each street's middle: its point nearest the mean of its points
cnt = np.bincount(P_S)
mx, my = (np.bincount(P_S, P_X) / cnt).astype(np.float32), (np.bincount(P_S, P_Y) / cnt).astype(np.float32)
d = (P_X - mx[P_S]) ** 2 + (P_Y - my[P_S]) ** 2
order = np.lexsort((d, P_S))
del d
firsts = order[np.r_[0, np.nonzero(np.diff(P_S[order]))[0] + 1]]
del order
mid_x, mid_y = P_X[firsts].astype(np.float64), P_Y[firsts].astype(np.float64)
del P_X, P_Y, P_G, P_P, P_O, P_A, P_S
print('middles done', flush=True)


def keep(counter, share, at_least_one=True):
    tot = sum(counter.values())
    got = [k for k, n in counter.most_common() if n >= share * tot]
    return got or ([counter.most_common(1)[0][0]] if at_least_one and counter else [])


gem_plz = {g: sorted(keep(gem_plz_n[g], 0.002)) for g in range(len(GEMS))}
gem_onb = {g: keep(gem_onb_n[g], 0.01) for g in range(len(GEMS))}
pair_plz = {}
for k in range(len(pair_g)):
    a = pair_addr.get(k)
    got = set(keep(a, 0.02)) if a else set(keep(pair_poly.get(k, collections.Counter()), 0.2))
    g = int(pair_g[k])
    if not got <= set(gem_plz[g]):
        gem_plz[g] = sorted(set(gem_plz[g]) | got)
    pair_plz[k] = got

# a spot inside each Gemeinde and PLZ, and the post's names
spot = {}
for i, g in enumerate(GEMS):
    rp = gems_all[g]['geom'].representative_point()
    spot[i] = (rp.y, rp.x)
plz_spot = {}
for c in PLZ:
    rp = shapely.union_all(plz_geom[c]).representative_point()
    plz_spot[c] = (rp.y, rp.x)


def fold(s):
    s = s.lower().replace('ß', 'ss')
    s = ''.join(ch for ch in unicodedata.normalize('NFD', s) if unicodedata.category(ch) != 'Mn')
    s = s.replace('strasse', 'str')
    return ''.join(ch for ch in s if ch.isascii() and ch.isalnum())


# --- 5. write -----------------------------------------------------------------------------------------------------

def utf(s):
    b = s.encode('utf-8')
    return struct.pack('>H', len(b)) + b


def varint(n, out):
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return


def zig(n):
    return (n << 1) ^ (n >> 63) if n < 0 else n << 1


o = bytearray(b'PLZ1') + utf(DATE)
o += struct.pack('>B', len(laender))
for l in laender:
    o += utf(l) + utf(land_name.get(l, l))
o += struct.pack('>H', len(kreise))
for k in kreise:
    o += utf(k) + utf(kreis_name.get(k, k))
o += struct.pack('>H', len(GEMS))
for i, g in enumerate(GEMS):
    a = gems_all[g]
    o += utf(a['ags']) + utf(a['name']) + struct.pack('>Hii', kidx[a['ags'][:5]], round(spot[i][0] * 1e5), round(spot[i][1] * 1e5))
    o += struct.pack('>B', len(gem_plz[i])) + b''.join(struct.pack('>H', p) for p in gem_plz[i])
    o += struct.pack('>B', len(gem_onb[i])) + b''.join(struct.pack('>H', x) for x in gem_onb[i])
gem_tree = STRtree([gems_all[g]['geom'] for g in GEMS])
o += struct.pack('>H', len(PLZ))
for c in PLZ:
    p = pidx[c]
    gl = keep(plz_gem_n[p], 0.02, at_least_one=True)
    if not gl:  # no streets: the Gemeinden its area overlaps
        area = shapely.union_all(plz_geom[c])
        gl = [gidx_of[GEMS[i]] for i in gem_tree.query(area) if gems_all[GEMS[i]]['geom'].intersection(area).area > 0.05 * area.area]
    ol = keep(plz_onb_n[p], 0.02, at_least_one=True)
    o += struct.pack('>i', int(c)) + utf(plz_note.get(c, '')) + struct.pack('>ii', round(plz_spot[c][0] * 1e5), round(plz_spot[c][1] * 1e5))
    o += struct.pack('>B', min(len(gl), 255)) + b''.join(struct.pack('>H', x) for x in gl[:255])
    o += struct.pack('>B', min(len(ol), 255)) + b''.join(struct.pack('>H', x) for x in ol[:255])
o += struct.pack('>H', len(ONB))
for c in ONB:
    x = oidx[c]
    gl = sorted(keep(onb_gem_n[x], 0.0, at_least_one=False), key=lambda g: -onb_gem_n[x][g])
    gl = [g for g in gl if onb_gem_n[x][g] >= 0.05 * sum(gem_onb_n[g].values())]
    pl = sorted(p for p in onb_plz_n[x] if onb_plz_n[x][p] >= 0.05 * sum(plz_onb_n[p].values()))
    o += utf(c) + utf(onb_name[c]) + struct.pack('>H', len(gl)) + b''.join(struct.pack('>H', g) for g in gl)
    o += struct.pack('>H', len(pl)) + b''.join(struct.pack('>H', p) for p in pl)
open(os.path.join(OUT, 'places.bin'), 'wb').write(bytes(o))

by_name = collections.defaultdict(list)
for k in range(len(pair_g)):
    by_name[int(pair_n[k])].append(k)
names = sorted((n for n in by_name if 0 < len(strings[n].encode('utf-8')) < 256 and fold(strings[n])),
               key=lambda n: (fold(strings[n]), strings[n]))
o = bytearray(b'STR1') + struct.pack('>I', len(names))
for n in names:
    b = strings[n].encode('utf-8')
    o += struct.pack('>B', len(b)) + b
for n in names:
    keys = sorted(by_name[n], key=lambda k: pair_g[k])
    varint(len(keys), o)
    last = 0
    for key in keys:
        g = int(pair_g[key])
        varint(g - last, o)
        last = g
        if len(gem_plz[g]) > 1:
            local = sorted(gem_plz[g].index(p) for p in pair_plz[key] if p in gem_plz[g])
            varint(len(local), o)
            for x in local:
                varint(x, o)
        if len(gem_onb[g]) > 1:
            best = pair_onb[key].most_common(1)
            varint(gem_onb[g].index(best[0][0]) if best and best[0][0] in gem_onb[g] else 0, o)
        varint(zig(round((mid_y[key] - spot[g][0]) * 1e4)), o)
        varint(zig(round((mid_x[key] - spot[g][1]) * 1e4)), o)
open(os.path.join(OUT, 'streets.bin'), 'wb').write(bytes(o))


def shapes(items, tol, path):
    o = bytearray()
    for key, geom in items:
        g = shapely.simplify(geom, tol, preserve_topology=True)
        rings = []
        for p in getattr(g, 'geoms', [g]):
            if p.geom_type != 'Polygon' or p.is_empty:
                continue
            rings += [p.exterior.coords, *[r.coords for r in p.interiors]]
        rings = [r for r in rings if len(r) >= 4][:65535]
        k = key.encode()
        o += struct.pack('>B', len(k)) + k + struct.pack('>BH', 0, len(rings))
        for r in rings:
            xy = np.round(np.array(r) * 1e4).astype(np.int64)
            d = np.diff(xy, axis=0)
            assert np.abs(d).max(initial=0) < 32768, key
            o += struct.pack('>Hii', len(xy), xy[0][0], xy[0][1]) + d.astype('>i2').tobytes()
    open(path, 'wb').write(bytes(o))


shapes([(c, shapely.union_all(plz_geom[c])) for c in PLZ], 0.0005, os.path.join(OUT, 'plz_shapes.bin'))
shapes([(gems_all[g]['ags'], gems_all[g]['geom']) for g in GEMS], 0.0008, os.path.join(OUT, 'gem_shapes.bin'))
for f in sorted(os.listdir(OUT)):
    print(f, os.path.getsize(os.path.join(OUT, f)))
print('Länder', len(laender), 'Kreise', len(kreise), 'Gemeinden', len(GEMS), 'PLZ', len(PLZ), 'Vorwahlen', len(ONB), 'names', len(names))
