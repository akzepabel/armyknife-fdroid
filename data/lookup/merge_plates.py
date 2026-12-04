#!/usr/bin/env python3
"""Bring the Wikipedia-driven rows of plates.tsv up to the latest revisions of their articles, reproducibly.

    python3 -I data/lookup/merge_plates.py            # dry run: report only
    python3 -I data/lookup/merge_plates.py --apply    # write plates.tsv and move the pins in data/sources.tsv

plates.tsv is built from inputs that are not stored (KBA, DVLA, INSEE, ISTAT) and then gets coordinates and area IDs, so
it cannot be rebuilt in one go. Instead this runs build_plates.py twice (data/preview_rebuild.py: every Wikipedia page at
its pinned revision, then at its latest) and applies only the difference to the shipped file, matched by sign and code:

  - a row that changed gets the new text in the columns that changed, if the shipped row still has the pinned text there;
    a shipped row that was changed since (renamed by plate_areas.py, say) is reported as a conflict and left alone;
  - a row that is gone is deleted; a new row is inserted after the row that precedes it in the builder's output, and then
    gets what the later steps would add: a Russian row the area and dot of its subject's first number (as plate_areas.py
    does by name), any other row a dot from plate_coords.py. `--keys SIGN:CODE,...` does the same for rows already in the file.

The same sed step as in data/lookup/README.md (" (kreis)", " ,") is applied to the builder's rows first.
"""

import argparse
import ast
import collections
import importlib.util
import io
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PLATES = ROOT / "app/src/main/assets/lookup/plates.tsv"
SOURCES = ROOT / "data/sources.tsv"

spec = importlib.util.spec_from_file_location("preview_rebuild", ROOT / "data/preview_rebuild.py")
pr = importlib.util.module_from_spec(spec)
spec.loader.exec_module(pr)


def fix(line):
    return line.replace(" (kreis)", "", 1).replace(" ,", ",")


def cells(line):
    c = line.split("\t")
    return c + [""] * (6 - len(c))


def key(c):
    return c[0], c[1]


def merge(shipped, pinned, latest):
    rows = [l.split("\t") for l in shipped]
    old = collections.Counter(pinned)
    new = collections.Counter(latest)
    removed = list((old - new).elements())  # one entry per surplus occurrence
    added = list((new - old).elements())
    report = {"changed": [], "conflict": [], "deleted": [], "inserted": [], "missing": []}
    unpaired_added = []
    pool = collections.defaultdict(list)
    for r in removed:
        pool[key(r.split("\t"))].append(r)
    for a in added:
        ac = cells(a)
        match = pool[key(ac)].pop(0) if pool[key(ac)] else None
        if match is None:
            unpaired_added.append(a)
            continue
        rc = cells(match)
        index = next((i for i, r in enumerate(rows) if key(r) == key(ac) and cells("\t".join(r)) == rc), None)
        if index is None:
            # the shipped row differs from the pinned build (a later step changed it): change only matching columns
            index = next((i for i, r in enumerate(rows) if key(r) == key(ac)), None)
            if index is None:
                report["missing"].append(a)
                continue
        row = rows[index]
        touched = []
        for i in range(6):
            if rc[i] != ac[i]:
                shown = row[i] if i < len(row) else ""
                if shown == rc[i]:
                    row.extend([""] * (i + 1 - len(row)))
                    row[i] = ac[i]
                    touched.append(i)
                else:
                    report["conflict"].append((key(ac), i, shown, rc[i], ac[i]))
        if touched:
            report["changed"].append((key(ac), [(i, rc[i], ac[i]) for i in touched]))
    for leftovers in pool.values():
        for r in leftovers:
            rc = cells(r)
            index = next((i for i, x in enumerate(rows) if key(x) == key(rc)), None)
            if index is None:
                report["missing"].append(r)
            else:
                report["deleted"].append(rows.pop(index))
    for a in unpaired_added:
        position = latest.index(a)
        anchor = next((key(cells(latest[j])) for j in range(position - 1, -1, -1)
                       if any(key(r) == key(cells(latest[j])) for r in rows)), None)
        after = max((i for i, r in enumerate(rows) if key(r) == anchor), default=-1) + 1
        rows.insert(after, cells(a))
        report["inserted"].append(cells(a))
    return rows, report


def padded(row, n):
    return row + [""] * (n - len(row))


def russian_extras(rows, row):
    """plate_areas.py gives a later issue of a Russian subject's number the subject's area and dot: those of the
    first number (two digits) under the same name. Checked against the 44 later-issue rows already in plates.tsv: all equal."""
    for r in rows:
        if r[0] == "RUS" and len(r[1]) == 2 and r[2] == row[2] and len(r) > 8 and r[8]:
            return padded(r, 10)[6:10]
    return None


def coordinates(rows, wanted, work):
    """plate_coords.py's dots for the wanted rows, from GeoNames' country files (cached under work): (sign, code) -> (lat, lon)."""
    tree = ast.parse((ROOT / "data/lookup/plate_coords.py").read_text(encoding="utf-8"))
    sign_iso = next(ast.literal_eval(n.value) for n in tree.body
                    if isinstance(n, ast.Assign) and getattr(n.targets[0], "id", "") == "SIGN_ISO")
    todo = [r for r in rows if key(r) in wanted and r[0] in sign_iso]
    folder = work / "geonames" / "countries"
    folder.mkdir(parents=True, exist_ok=True)
    for iso in {sign_iso[r[0]] for r in todo}:
        path = folder / f"{iso}.txt"
        if not path.exists():
            data, _ = pr.cs.request(f"https://download.geonames.org/export/dump/{iso}.zip", limit=400_000_000)
            with zipfile.ZipFile(io.BytesIO(data)) as z:
                path.write_bytes(z.read(f"{iso}.txt"))
    found = {}
    if todo:
        with tempfile.TemporaryDirectory() as tmp:
            sample = Path(tmp) / "plates.tsv"
            sample.write_text("\n".join("\t".join(padded(r, 6)[:6]) for r in todo) + "\n", encoding="utf-8")
            subprocess.run([sys.executable, "-I", str(ROOT / "data/lookup/plate_coords.py"), str(work / "geonames"), str(sample)],
                           check=True, capture_output=True, text=True)
            for line in sample.read_text(encoding="utf-8").splitlines():
                c = line.split("\t")
                if len(c) >= 8 and c[6]:
                    found[key(c)] = (c[6], c[7])
    return found


def derive(rows, wanted, work):
    """Give the wanted rows the dot and area the later steps of data/lookup/README.md would: Russian rows from their
    subject's first number, the others a dot from plate_coords.py. Returns the keys that got nothing."""
    dots = coordinates(rows, wanted, work)
    left = []
    for i, r in enumerate(rows):
        if key(r) not in wanted:
            continue
        if r[0] == "RUS":
            extras = russian_extras(rows, r)
            if extras:
                rows[i] = padded(r, 6)[:6] + extras
                continue
        elif key(r) in dots:
            rows[i] = padded(r, 6)[:6] + list(dots[key(r)])
            continue
        left.append(key(r))
    return left


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--apply", action="store_true", help="write plates.tsv and the pins in data/sources.tsv")
    parser.add_argument("--keys", default="", help="SIGN:CODE,... rows already in plates.tsv to give a dot and an area, as for new rows")
    parser.add_argument("--work", type=Path, default=ROOT / "data/lookup/raw/preview")
    args = parser.parse_args()
    wanted_extra = {tuple(k.split(":", 1)) for k in args.keys.split(",") if k}
    pins, latest, outputs = pr.builder_outputs("plates", args.work)
    changed = {k: (pins[k], latest[k]) for k in pins if int(latest[k]) > int(pins[k])}
    if not changed and not wanted_extra:
        print("Every page is at its pinned revision: nothing to merge.")
        return 0
    shipped = PLATES.read_text(encoding="utf-8").split("\n")
    trailing = shipped[-1] == ""
    shipped = [l for l in shipped if l] if trailing else shipped
    if changed:
        rows, report = merge(shipped, [fix(l) for l in outputs["pinned"]], [fix(l) for l in outputs["latest"]])
        print(f"{len(changed)} pages with a newer revision: {', '.join(t for _, t in changed)}")
    else:
        rows, report = [l.split("\t") for l in shipped], {k: [] for k in ("changed", "conflict", "deleted", "inserted", "missing")}
    wanted = {key(r) for r in report["inserted"]} | wanted_extra
    left = derive(rows, wanted, args.work)
    for label in ("changed", "deleted", "inserted", "conflict", "missing"):
        print(f"\n{label}: {len(report[label])}")
        for item in report[label]:
            print("  ", item if label in ("changed", "conflict") else "\t".join(item) if isinstance(item, list) else item)
    print(f"\n{len(wanted) - len(left)} of {len(wanted)} new rows got a dot and area" + (f"; without: {sorted(left)}" if left else ""))
    if args.apply:
        PLATES.write_text("\n".join("\t".join(r) for r in rows) + ("\n" if trailing else ""), encoding="utf-8")
        moved = pr.move_pins(changed, "merge_plates.py") if changed else 0
        print(f"\nwrote {PLATES.relative_to(ROOT)}: {len(rows)} rows; moved {moved} pins in data/sources.tsv")
    else:
        print("\ndry run: nothing written (--apply to write)")
    return 1 if report["conflict"] or report["missing"] else 0


if __name__ == "__main__":
    sys.exit(main())
