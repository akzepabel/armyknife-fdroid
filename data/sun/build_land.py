"""Builds land.bin for the world map: every country's outline, simplified.

Source: Natural Earth 1:50m admin-0 countries (public domain). Douglas–Peucker to [TOLERANCE]
degrees; rings smaller than that are dropped. Binary, big-endian:
  per ring: country ISO (2 ASCII bytes, "--" unknown), point count (u16), then lon, lat × 100 (i16 each).
"""
import json, struct, sys

SRC, OUT = sys.argv[1], sys.argv[2]
TOLERANCE = float(sys.argv[3]) if len(sys.argv) > 3 else 0.08


def simplify(pts, tol):
    if len(pts) < 3:
        return pts
    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        (ax, ay), (bx, by) = pts[a], pts[b]
        dx, dy = bx - ax, by - ay
        n2 = dx * dx + dy * dy
        best, at = 0.0, -1
        for i in range(a + 1, b):
            px, py = pts[i]
            if n2 == 0:
                d = ((px - ax) ** 2 + (py - ay) ** 2) ** 0.5
            else:
                d = abs(dy * px - dx * py + bx * ay - by * ax) / n2 ** 0.5
            if d > best:
                best, at = d, i
        if best > tol:
            keep[at] = True
            stack += [(a, at), (at, b)]
    return [p for p, k in zip(pts, keep) if k]


g = json.load(open(SRC))
rings = 0
points = 0
with open(OUT, 'wb') as out:
    for f in g['features']:
        p = f['properties']
        iso = p.get('ISO_A2_EH') or p.get('ISO_A2') or '--'
        iso = iso if len(iso) == 2 and iso.isalpha() else '--'
        geom = f['geometry']
        polys = geom['coordinates'] if geom['type'] == 'MultiPolygon' else [geom['coordinates']]
        for poly in polys:
            ring = simplify([tuple(c) for c in poly[0]], TOLERANCE)  # the outline; lakes (holes) left out
            xs = [x for x, _ in ring]
            ys = [y for _, y in ring]
            if len(ring) < 4 or (max(xs) - min(xs) < TOLERANCE * 2 and max(ys) - min(ys) < TOLERANCE * 2):
                continue
            out.write(iso.encode('ascii') + struct.pack('>H', len(ring)))
            for x, y in ring:
                out.write(struct.pack('>hh', round(x * 100), round(y * 100)))
            rings += 1
            points += len(ring)
print(rings, 'rings,', points, 'points')
