#!/usr/bin/env python3
"""Bring the Polish areas of areas.bin and areas.tsv up to the GUGiK PRG outlines, without the other countries' inputs.

    ~/lab/plz-streets/.venv/bin/python -I data/lookup/refresh_poland.py [--shp A02_Granice_powiatow.shp] [--apply]

plate_areas.py builds areas.bin for every country at once from inputs that are not stored. The Polish powiats come from one
file, so they can be rebuilt alone: the same simplification (areas_geom.py), the same file layout. Without --apply it only
reports how the outlines differ from the shipped ones; --apply replaces the changed entries in areas.bin (other countries'
bytes stay as they are) and their km² in areas.tsv, and records the download in data/sources_state.json (pl-outline).
Without --shp it downloads GUGiK's PRG zip (about 380 MB) into data/lookup/raw/preview/downloads/<date>/ and reads
A02_Granice_powiatow from it. Needs pyshp and pyproj (pip install pyshp pyproj).
"""
import argparse
import datetime
import importlib.util
import json
import sys
import zipfile
from pathlib import Path

import shapefile
from pyproj import Transformer

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import areas_geom as geom

BIN = ROOT / "app/src/main/assets/lookup/areas.bin"
TSV = ROOT / "app/src/main/assets/lookup/areas.tsv"
URL = "https://opendata.geoportal.gov.pl/prg/granice/00_jednostki_administracyjne.zip"
TOLERANCE = 0.004  # degrees, as in plate_areas.py
COASTAL = ("PL:22", "PL:28", "PL:32")  # outlines include inner sea waters: Wikidata's land area is kept when the outline is much larger

spec = importlib.util.spec_from_file_location("check_sources", ROOT / "data/check_sources.py")
cs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cs)


def fetch_shapefile(work):
    folder = work / "downloads" / datetime.date.today().isoformat() / "pl"
    shp = folder / "A02_Granice_powiatow.shp"
    if not shp.exists():
        folder.mkdir(parents=True, exist_ok=True)
        archive = folder / "00_jednostki_administracyjne.zip"
        if not archive.exists():
            archive.write_bytes(cs.request(URL, limit=500_000_000)[0])
        with zipfile.ZipFile(archive) as z:
            for name in z.namelist():
                if Path(name).name.startswith("A02_Granice_powiatow."):
                    (folder / Path(name).name).write_bytes(z.read(name))
    return shp


def new_areas(shp):
    """key -> rings (lon, lat), simplified and closed-ring-trimmed as plate_areas.py does for every area."""
    prj = shp.with_suffix(".prj")
    text = prj.read_text(errors="replace").upper() if prj.exists() else ""
    to = Transformer.from_crs("EPSG:2180", "EPSG:4326", always_xy=True) if any(w in text for w in ("PUWG", "ETRF2000-PL", "2180")) else None
    reader = shapefile.Reader(str(shp), encoding="utf-8")
    areas = {}
    for rec, shape in zip(reader.records(), reader.shapes()):
        parts = list(shape.parts) + [len(shape.points)]
        for a, b in zip(parts, parts[1:]):
            xs, ys = [p[0] for p in shape.points[a:b]], [p[1] for p in shape.points[a:b]]
            if to:
                xs, ys = to.transform(xs, ys)
            areas.setdefault("PL:" + rec["JPT_KOD_JE"], []).append(list(zip(xs, ys)))
    result = {}
    for key, rings in areas.items():
        keep = []
        for ring in rings:
            s = geom.simplify(ring, TOLERANCE)
            if len(s) >= 4:
                keep.append(s[:-1] if s[0] == s[-1] else s)
        result[key] = keep
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--shp", type=Path)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--work", type=Path, default=ROOT / "data/lookup/raw/preview")
    args = parser.parse_args()
    shp = args.shp or fetch_shapefile(args.work)
    fresh = new_areas(shp)
    shipped = {k: v for k, v in geom.read_areas(BIN).items() if k.startswith("PL:")}
    facts = [line.rstrip("\n").split("\t") for line in TSV.read_text(encoding="utf-8").splitlines()]
    km2_old = {r[0]: r[4] for r in facts if r[0].startswith("PL:")}
    gone = sorted(set(shipped) - set(fresh))
    added = sorted(set(fresh) - set(shipped))
    changed = []
    for key in sorted(set(shipped) & set(fresh)):
        flags, old_rings, raw = shipped[key]
        if geom.encode_area(key, flags, fresh[key]) != raw:
            old_km2, new_km2 = geom.outline_km2(old_rings), geom.outline_km2(fresh[key])
            changed.append((key, sum(len(r) for r in old_rings), sum(len(r) for r in fresh[key]), old_km2, new_km2))
    print(f"{len(shipped)} Polish areas shipped, {len(fresh)} in {shp.name}: {len(changed)} differ, {len(gone)} gone, {len(added)} not shipped")
    if gone:
        print("  gone:", ", ".join(gone))
    for key, n_old, n_new, a_old, a_new in sorted(changed, key=lambda c: -abs(c[4] - c[3]))[:12]:
        print(f"  {key}: {n_old} -> {n_new} points, {a_old:.1f} -> {a_new:.1f} km² ({(a_new - a_old) / a_old * 100:+.2f}%)")
    if len(changed) > 12:
        print(f"  ... {len(changed) - 12} more")
    if not args.apply:
        print("dry run: nothing written (--apply to write)")
        return 1 if changed or gone else 0
    if gone:
        raise SystemExit("areas that are shipped are missing from the new outlines: a code was dropped or renumbered; not writing")
    data = BIN.read_bytes()
    for key, *_ in changed:
        data = data.replace(shipped[key][2], geom.encode_area(key, shipped[key][0], fresh[key]), 1)
    BIN.write_bytes(data)
    rewritten = []
    for r in facts:
        if r[0] in {c[0] for c in changed}:
            new_km2 = round(geom.outline_km2(fresh[r[0]]))
            if r[0].startswith(COASTAL) and new_km2 > float(km2_old[r[0]]) * 1.1:
                new_km2 = int(km2_old[r[0]])
            r[4] = str(new_km2)
        rewritten.append("\t".join(r))
    TSV.write_text("\n".join(rewritten) + "\n", encoding="utf-8")
    print(f"wrote {BIN.relative_to(ROOT)} and {TSV.relative_to(ROOT)}: {len(changed)} Polish areas replaced")
    return 0


if __name__ == "__main__":
    sys.exit(main())
