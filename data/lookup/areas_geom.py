"""Geometry shared by the areas tools: the same functions as in plate_areas.py (data/test_check_sources.py checks the copies are identical),
and the reader and writer of areas.bin (format: see plate_areas.py's docstring)."""
import struct


# Douglas–Peucker, as in data/sun/build_land.py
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


def ring_area(r):
    return sum(x0 * y1 - x1 * y0 for (x0, y0), (x1, y1) in zip(r, r[1:] + r[:1])) / 2


def inside(pt, rings):
    """Even-odd over all rings, so a hole doesn't count."""
    x, y = pt
    hit = False
    for r in rings:
        for (x0, y0), (x1, y1) in zip(r, r[1:] + r[:1]):
            if (y0 > y) != (y1 > y) and x < x0 + (y - y0) * (x1 - x0) / (y1 - y0):
                hit = not hit
    return hit


def outline_km2(rings):
    """The area's size from its outline, for areas Wikidata has none for: rings inside an even number of others
    count, the others (holes) don't."""
    from pyproj import Geod
    geod = Geod(ellps='WGS84')
    total = 0.0
    for i, r in enumerate(rings):
        depth = sum(1 for j, o in enumerate(rings) if j != i and inside(r[0], [o]))
        a = abs(geod.polygon_area_perimeter([x for x, _ in r], [y for _, y in r])[0])
        total += a if depth % 2 == 0 else -a
    return total / 1e6


def encode_area(key, flags, rings):
    """One area as areas.bin writes it: rings as lists of (lon, lat) degrees."""
    k = key.encode('utf-8')
    out = struct.pack('>B', len(k)) + k + struct.pack('>BH', flags, len(rings))
    for ring in rings:
        pts = [(round(x * 1e4), round(y * 1e4)) for x, y in ring]
        # steps longer than an i16 holds (Russia's coarse Arctic coast): in pieces
        split = pts[:1]
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            n = max(abs(x1 - x0), abs(y1 - y0)) // 32767 + 1
            split += [(x0 + (x1 - x0) * i // n, y0 + (y1 - y0) * i // n) for i in range(1, n + 1)]
        pts = split
        out += struct.pack('>Hii', len(pts), *pts[0])
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            out += struct.pack('>hh', x1 - x0, y1 - y0)
    return out


def read_areas(path):
    """areas.bin as {key: (flags, rings in degrees, the entry's bytes)} in file order."""
    data = open(path, 'rb').read()
    i, found = 0, {}
    while i < len(data):
        start = i
        n = data[i]
        key = data[i + 1:i + 1 + n].decode('utf-8')
        i += 1 + n
        flags, count = struct.unpack_from('>BH', data, i)
        i += 3
        rings = []
        for _ in range(count):
            npts, x, y = struct.unpack_from('>Hii', data, i)
            i += 10
            pts = [(x, y)]
            for _ in range(npts - 1):
                dx, dy = struct.unpack_from('>hh', data, i)
                i += 4
                x, y = x + dx, y + dy
                pts.append((x, y))
            rings.append([(px / 1e4, py / 1e4) for px, py in pts])
        found[key] = (flags, rings, data[start:i])
    return found
