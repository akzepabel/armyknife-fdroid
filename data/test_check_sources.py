"""Offline tests for the source-check pipeline: python3 -I data/test_check_sources.py (from the repo root)."""
import ast
import importlib.util
import json
import os
import subprocess
import sys
import tempfile
import unittest
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, ROOT / path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


cs = load("check_sources", "data/check_sources.py")
mp = load("merge_plates", "data/lookup/merge_plates.py")


class CheckMethods(unittest.TestCase):
    def test_pinned_and_age(self):
        self.assertEqual(cs.check_one({"check": "pinned", "check_arg": "", "used": "", "id": "x"}, {}, {})[0], "PINNED")
        today = date.today()
        recent = f"{today.year}-{today.month:02d}-01/12"
        self.assertEqual(cs.check_one({"check": "age", "check_arg": recent, "used": "", "id": "x"}, {}, {})[0], "UNCHANGED")
        self.assertEqual(cs.check_one({"check": "age", "check_arg": "2020-01-01/12", "used": "", "id": "x"}, {}, {})[0], "CHANGED")

    def test_page_text_ignores_markup_scripts_and_menus(self):
        page = b"<html><head><title>t</title><script>var a=1</script></head><body><nav>Menu</nav><form><p>Holiday: <b>1 May</b></p></form><!-- c --></body></html>"
        self.assertEqual(cs.page_text(page, {"Content-Type": "text/html; charset=utf-8"}), "Holiday: 1 May")

    def test_page_text_latin1(self):
        self.assertEqual(cs.page_text("<p>Frühling</p>".encode("latin-1"), {"Content-Type": "text/html; charset=iso-8859-1"}), "Frühling")


class Provenance(unittest.TestCase):
    def test_fingerprint_equals_download_hash_and_respects_no_record(self):
        with tempfile.TemporaryDirectory() as tmp:
            data = Path(tmp) / "input.xml"
            data.write_bytes(b"<x>upstream</x>")
            state = Path(tmp) / "state.json"
            env = {**os.environ, "ARMYKNIFE_STATE": str(state)}
            code = ("import sys; sys.path.insert(0, 'data'); import provenance; "
                    f"print(provenance.record('libphone-long', {str(data)!r}))")
            subprocess.run([sys.executable, "-I", "-c", code], cwd=ROOT, env=env, check=True, capture_output=True)
            import hashlib
            self.assertEqual(json.loads(state.read_text())["libphone-long"], hashlib.sha256(b"<x>upstream</x>").hexdigest())
            state.write_text("{}")
            subprocess.run([sys.executable, "-I", "-c", code], cwd=ROOT, env={**env, "ARMYKNIFE_NO_RECORD": "1"}, check=True, capture_output=True)
            self.assertEqual(json.loads(state.read_text()), {})

    def test_only_content_hash_rows_can_be_recorded(self):
        with self.assertRaises(ValueError):
            cs.fingerprint_file({"id": "x", "check": "http-meta", "check_arg": ""}, "/dev/null")


class MergePlates(unittest.TestCase):
    def test_merge_changes_inserts_and_keeps_extras(self):
        shipped = ["D\tTHL\tThüringen, Landesregierung\tThüringen\tc\t\t50.9\t11.0\tD:16051",
                   "RUS\t05\tRepublik Dagestan\tNordkaukasus\tc\t\t42.98\t47.50\tRUS:DA\tMachatschkala",
                   "RUS\t94\tAußerhalb\t\tc"]
        pinned = ["D\tTHL\tThüringen, Landesregierung\tThüringen\tc\t", "RUS\t05\tRepublik Dagestan\tNordkaukasus\tc\t"]
        latest = ["D\tTHL\tThüringen, Landesregierung und Polizei\tThüringen\tc\t",
                  "RUS\t05\tRepublik Dagestan\tNordkaukasus\tc\t",
                  "RUS\t105\tRepublik Dagestan\tNordkaukasus\tc\tzweite Nummernvergabe nach 05"]
        rows, report = mp.merge(shipped, pinned, latest)
        self.assertEqual(rows[0][2], "Thüringen, Landesregierung und Polizei")
        self.assertEqual(rows[0][6:9], ["50.9", "11.0", "D:16051"])  # coordinates and area kept
        self.assertEqual([r[1] for r in rows if r[0] == "RUS"], ["05", "105", "94"])  # inserted after its predecessor
        self.assertEqual(len(report["inserted"]), 1)
        self.assertEqual(report["conflict"], [])
        done = mp.derive(rows, {("RUS", "105")}, Path(tempfile.gettempdir()))
        self.assertEqual(done, [])
        self.assertEqual(rows[1][6:10], ["42.98", "47.50", "RUS:DA", "Machatschkala"])  # from the subject's first number

    def test_conflict_when_a_later_step_renamed_the_shipped_row(self):
        shipped = ["D\tMTK\tMain-Taunus-Kreis\tHessen\tc\t"]
        rows, report = mp.merge(shipped, ["D\tMTK\tMain\tHessen\tc\t"], ["D\tMTK\tMain (Taunus)\tHessen\tc\t"])
        self.assertEqual(rows[0][2], "Main-Taunus-Kreis")
        self.assertEqual(len(report["conflict"]), 1)


class AreasGeometry(unittest.TestCase):
    def test_shared_functions_are_identical_to_plate_areas(self):
        """areas_geom.py repeats plate_areas.py's geometry so that single countries can be refreshed; the copies must not drift."""
        def functions(path):
            text = (ROOT / path).read_text(encoding="utf-8")
            return {n.name: ast.get_source_segment(text, n) for n in ast.parse(text).body if isinstance(n, ast.FunctionDef)}
        theirs, ours = functions("data/lookup/plate_areas.py"), functions("data/lookup/areas_geom.py")
        for name in ("simplify", "ring_area", "inside", "outline_km2"):
            self.assertEqual(theirs[name], ours[name], name)

    def test_areas_bin_round_trip(self):
        geom = load("areas_geom", "data/lookup/areas_geom.py")
        ring = [(19.0, 52.0), (19.5, 52.0), (19.5, 52.4), (19.0, 52.4)]
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "areas.bin"
            path.write_bytes(geom.encode_area("PL:1465", 0, [ring]) + geom.encode_area("PL:1466", 1, [ring, ring[::-1]]))
            read = geom.read_areas(str(path))
        self.assertEqual(list(read), ["PL:1465", "PL:1466"])
        self.assertEqual(read["PL:1466"][0], 1)
        self.assertEqual(len(read["PL:1466"][1]), 2)
        self.assertEqual(read["PL:1465"][1][0], ring)
        self.assertEqual(geom.encode_area("PL:1465", 0, read["PL:1465"][1]), read["PL:1465"][2])


class IgnoredChanges(unittest.TestCase):
    def test_ignored_fingerprint_only(self):
        with tempfile.TemporaryDirectory() as tmp:
            original = cs.IGNORED
            cs.IGNORED = Path(tmp) / "ignored.tsv"
            try:
                self.assertEqual(cs.load_ignored(), {})
                cs.add_ignored("commons-x", "sha256:aaa", "one byte,\tnot worth it")
                ignored = cs.load_ignored()
                self.assertIn(("commons-x", "sha256:aaa"), ignored)
                self.assertNotIn(("commons-x", "sha256:bbb"), ignored)  # the next change is reported again
                self.assertEqual(ignored[("commons-x", "sha256:aaa")][1], "one byte, not worth it")
            finally:
                cs.IGNORED = original


if __name__ == "__main__":
    unittest.main()
