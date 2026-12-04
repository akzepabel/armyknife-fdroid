"""Regression checks for the PDF-only outdoor reference builder."""
import csv
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_outdoors as builder


class OutdoorsBuildTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.rows = builder.build(check_only=True)

    def test_exact_pdf_coverage_after_exclusions(self):
        for tool in builder.TOOLS:
            with self.subTest(tool=tool):
                parsed, dropped, coverage = builder.parse(builder.PDF, tool)
                actual = builder.norm(" ".join(r.text for r in parsed
                                               if r.kind != "fig" and not r.block))
                self.assertEqual(actual, coverage.strict)
                for block, source in coverage.tables.items():
                    if block != "water6-1":
                        rebuilt = " ".join(r.text for r in parsed if r.block == block)
                        self.assertEqual(builder.words(rebuilt), builder.words(source))
                self.assertEqual(sum(r.tool == tool for r in self.rows), len(parsed) - (2 if tool == "shelter" else 0))  # two soldier-only list items are dropped by NEUTRAL
                self.assertTrue(all(row.kind in builder.KINDS for row in parsed))
                if tool == "shelter":
                    self.assertEqual([r.num for r in dropped], ["5-15"])

    def test_figure_counts_and_files(self):
        for tool, expected in builder.FIG_COUNTS.items():
            with self.subTest(tool=tool):
                figs = [r for r in self.rows if r.tool == tool and r.kind == "fig"]
                self.assertEqual(len(figs), expected)
                names = [f"{tool}{n:02d}" for n in range(1, builder.TOOLS[tool][2] + 1)]
                if tool == "water":
                    names += [f"water_table{n:02d}" for n in range(1, 3)]
                self.assertEqual(sorted(r.fig for r in figs), sorted(names))
                for row in figs:
                    self.assertGreater((builder.IMAGES / (row.fig + ".webp")).stat().st_size, 2048)

    def test_rebuilt_table_structure(self):
        for page, counts in ((108, (8, 6, 4)), (109, (14, 0, 4))):
            rows = [r for r in self.rows if r.block == "fire7-4" and r.page == page]
            groups = []
            for row in rows:
                if row.kind == "th":
                    groups.append([row.text, 0])
                else:
                    self.assertEqual(row.kind, "li")
                    groups[-1][1] += 1
            self.assertEqual(groups, [["Tinder", counts[0]], ["Kindling", counts[1]],
                                      ["Fuel", counts[2]]])
        water = [r for r in self.rows if r.block == "water6-2"]
        self.assertEqual([r.kind for r in water], ["rowh"] + ["row"] * 4)
        self.assertEqual(water[0].text, "Fluid | Remarks")

    def test_third_level_headings_and_multiline_captions(self):
        self.assertEqual(
            [(r.tool, r.text) for r in self.rows if r.kind == "h3"],
            [("fire", text) for text in (
                "Matches", "Convex Lens", "Metal Match", "Battery",
                "Gunpowder", "Flint and Steel", "Fire-Plow", "Bow and Drill",
            )],
        )
        caps = [r.text for r in self.rows if r.kind == "cap"]
        self.assertIn("Figure G-12. Bowline and Bowline Finished With an Overhand Knot", caps)
        self.assertIn("Figure 6-9. Belowground Still to Get Potable Water From Polluted Water", caps)
        self.assertFalse(any(r.kind == "p" and r.text in (
            "With an Overhand Knot", "From Polluted Water", "Metal Match", "Bow and Drill",
        ) for r in self.rows))

    def test_numbered_paragraphs_are_unique_and_ordered(self):
        for tool in builder.TOOLS:
            with self.subTest(tool=tool):
                nums = [r.num for r in self.rows if r.tool == tool and r.kind == "p" and r.num]
                self.assertEqual(len(nums), len(set(nums)))
                self.assertEqual(nums, sorted(nums, key=lambda n: int(n.split("-")[1])))

    def test_tsv_shape(self):
        with builder.OUTPUT.open(encoding="utf-8", newline="") as stream:
            reader = csv.reader(stream, delimiter="\t")
            self.assertEqual(next(reader), ["tool", "kind", "num", "text", "fig"])
            self.assertTrue(all(len(row) == 5 for row in reader))


class OutdoorsTranslationTest(unittest.TestCase):
    """The German file is keyed by a hash of each English row (tool|kind|num|text)."""

    NUMBER = __import__("re").compile(r"\d+(?:[.,]\d+)?(?:/\d+)?")

    @staticmethod
    def key(row):
        import hashlib
        return hashlib.sha1("|".join(row[:4]).encode()).hexdigest()[:8]

    @classmethod
    def setUpClass(cls):
        root = Path(__file__).resolve().parents[2]
        with (root / "app/src/main/assets/lookup/outdoors_en.tsv").open(encoding="utf-8", newline="") as f:
            cls.english = {cls.key(r): r for r in list(csv.reader(f, delimiter="\t", quoting=csv.QUOTE_NONE))[1:]
                           if r[3].strip()}
        with (root / "data/lookup/outdoors_de.tsv").open(encoding="utf-8") as f:
            lines = f.read().splitlines()
        assert lines[0] == "key\tde"
        cls.german = dict(line.split("\t", 1) for line in lines[1:])

    def test_every_english_row_has_a_translation_and_none_is_stale(self):
        self.assertEqual(set(self.english), set(self.german))

    def test_no_military_wording(self):
        import re
        bad = re.compile(r"soldier|army|armee|enemy|feind|militär|military|tactical|taktisch|camouflag|getarnt"
                         r"|your uniform|deine uniform|SHELTER—UNIFORM", re.I)
        for key, row in self.english.items():
            with self.subTest(row=row[3][:50]):
                self.assertIsNone(bad.search(row[3]))
                self.assertIsNone(bad.search(self.german[key]))

    def test_numbers_are_preserved(self):
        import collections
        import re

        def numbers(text):
            return collections.Counter(self.NUMBER.findall(re.sub(r"(\d),(\d)", r"\1.\2", text)))

        for key, row in self.english.items():
            if "igure 8" in row[3]:  # "Figure 8" becomes "Achterknoten"
                continue
            with self.subTest(row=row[3][:50]):
                self.assertEqual(numbers(row[3]), numbers(self.german[key]))


if __name__ == "__main__":
    unittest.main()
