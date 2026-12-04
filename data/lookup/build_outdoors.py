"""Build the outdoor reference solely from FM 3-05.70 (17 May 2002).

Run: python3 -I data/lookup/build_outdoors.py [--check]
The water-source table is retained as page crops; the other two tables use
their XML column positions.
"""
from __future__ import annotations

import argparse
from collections import Counter
import hashlib
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PDF = ROOT / "sources/public-domain/fm3-05-70/fm3-05-70.pdf"
PDF_SHA256 = "76905fc16b14b2a57eb646adb6f3c238dcfb161d66ff1103a2a7b702e20e0f32"
OUTPUT = ROOT / "app/src/main/assets/lookup/outdoors_en.tsv"
IMAGES = ROOT / "app/src/main/assets/lookup/outdoors"
GERMAN_SOURCE = ROOT / "data/lookup/outdoors_de.tsv"
GERMAN_ASSET = ROOT / "app/src/main/assets/lookup/outdoors_de.tsv"
TOOLS = {
    "knots": (640, 649, 16), "clouds": (650, 654, 16),
    "shelter": (67, 87, 15), "water": (88, 103, 8), "fire": (104, 115, 7),
}
FIG_COUNTS = {**{name: info[2] for name, info in TOOLS.items()}, "water": 10}
# At 130 dpi, these rectangles include the table and caption, excluding furniture.
WATER_CROPS = ((89, 254, 254, 598, 920), (90, 254, 254, 598, 775))
MAJOR_HEADINGS = {
    "knots": {"TERMINOLOGY", "BASIC KNOTS", "VARIOUS CONSTRUCTION LASHINGS"},
    "shelter": {"PRIMARY SHELTER—UNIFORM", "SHELTER SITE SELECTION", "TYPES OF SHELTERS",
                "NATURAL SHELTERS", "DESERT SHELTERS"},
    "water": {"WATER SOURCES", "STILL CONSTRUCTION", "WATER PURIFICATION",
              "WATER FILTRATION DEVICES"},
    "fire": {"BASIC FIRE PRINCIPLES", "SITE SELECTION AND PREPARATION",
             "FIRE MATERIAL SELECTION", "HOW TO BUILD A FIRE", "HOW TO LIGHT A FIRE"},
}
DROP_STARTS = (
    "Fire can cause problems, as well. The enemy can detect",
    "Weigh your need for fire against your need to avoid enemy detection.",
    "Security; how close is the enemy?",
    "To increase your security from enemy observation, lower",
)
# Neutral wording: the app is not military, so soldier-specific words are reworded (user decision,
# 2026-11-09). Each (old, new) must hit exactly once in the book's text; new None drops the row.
NEUTRAL = (
    ("used to be the safety, or finishing, knot for all Army knots.",
     "used to be the standard safety, or finishing, knot."),
    ("hot or cold temperatures, and enemy observation.", "and hot or cold temperatures."),
    ("PRIMARY SHELTER—UNIFORM", "PRIMARY SHELTER—CLOTHING"),
    ("will be your uniform.", "will be your clothing."),
    ("For your uniform to protect you", "For your clothing to protect you"),
    ("your tactical situation and your safety", "your situation and your safety"),
    ("Provides concealment from enemy observation.", None),
    ("Has camouflaged escape routes.", None),
    (", decreasing your reaction time to enemy detection.", "."),
    ("and the tactical situation allows", "and conditions allow"),
    ("(military strength) ", ""),
    ("Often, you will have ammunition with your equipment. If so, carefully extract",
     "If you have cartridges, carefully extract"),
    ("The civilian equivalent is usually 2 percent strength, so 10 drops will be needed.",
     "If yours is 2 percent strength, use 10 drops."),
)
FURNITURE = re.compile(r"^(?:FM 3-05\.70|(?:\d{1,2}|[A-Z])-\d{1,2})$")
NUMBER = re.compile(r"^([567G]-\d+)\.\s*(.*)$")
CAPTION = re.compile(r"^Figure [567G]-\d+\.\s+.*$")
HEADING = re.compile(r"^[A-Z][A-Z\d\s,;:()—–/-]+$")
KINDS = {"h1", "h2", "h3", "p", "li", "li2", "note", "row", "rowh", "th", "cap", "fig"}


@dataclass
class Row:
    tool: str
    kind: str
    num: str = ""
    text: str = ""
    fig: str = ""
    page: int = 0
    block: str = ""


@dataclass
class Coverage:
    strict: str
    tables: dict[str, str]


def norm(s: str) -> str:
    return re.sub(r"[^a-z0-9]", "", s.lower())


def words(s: str) -> Counter[str]:
    return Counter(re.findall(r"[a-z0-9]+", s.lower()))


def source_pages(pdf: Path, first: int, last: int) -> list[list[str]]:
    raw = subprocess.check_output(
        ["pdftotext", "-f", str(first), "-l", str(last), str(pdf), "-"], text=True
    )
    pages = raw.split("\f")
    assert len(pages) == last - first + 2, (first, last, len(pages))
    return [page.splitlines() for page in pages[:-1]]


def xml_metadata(pdf: Path, first: int, last: int) -> tuple[set[str], set[str], set[tuple[int, str]], set[tuple[int, str]]]:
    """Use font, bold, left and top for headings, prose and caption breaks."""
    raw = subprocess.check_output(
        ["pdftohtml", "-xml", "-i", "-f", str(first), "-l", str(last),
         "-stdout", str(pdf)], stderr=subprocess.DEVNULL
    )
    headings, breaks = set(), set()
    third_level: set[tuple[int, str]] = set()
    caption_continuations: set[tuple[int, str]] = set()
    all_fonts: dict[str, str] = {}
    for page in ET.fromstring(raw).findall("page"):
        page_no = int(page.get("number", "0"))
        fonts = {f.get("id"): f.get("family", "") for f in page.findall("fontspec")}
        all_fonts.update(fonts)
        raw_nodes = page.findall("text")
        for current, following in zip(raw_nodes, raw_nodes[1:]):
            caption = "".join(current.itertext()).strip()
            continuation = "".join(following.itertext()).strip()
            gap = int(following.get("top", "0")) - int(current.get("top", "0"))
            if (caption.startswith("Figure ") and 0 < gap <= 22 and
                    current.get("font") == following.get("font") and
                    following.find("b") is not None and
                    int(following.get("left", "0")) >= 260 and continuation):
                caption_continuations.add((page_no, norm(continuation)))
        prior_intro_top = None
        for node in sorted(raw_nodes,
                           key=lambda n: (int(n.get("top", "0")), int(n.get("left", "0")))):
            value = "".join(node.itertext()).strip()
            if not value:
                continue
            family = fonts.get(node.get("font"), "")
            known_family = all_fonts.get(node.get("font"), "")
            left, top = int(node.get("left", "0")), int(node.get("top", "0"))
            bold = node.find("b") is not None or "Bold" in family
            if (node.find("b") is not None and "CenturySchoolbook" in known_family and
                    210 <= left <= 245 and value != value.upper() and
                    len(value.split()) <= 4):
                third_level.add((page_no, norm(value)))
            if bold and ("Arial" in family or HEADING.fullmatch(value)) and left <= 430:
                headings.add(norm(value))
            if "CenturySchoolbook" in family and 265 <= left <= 275 and top < 700:
                if prior_intro_top is not None and top - prior_intro_top >= 28:
                    breaks.add(norm(value))
                prior_intro_top = top
    return headings, breaks, third_level, caption_continuations


def clean_lines(pages: list[list[str]], tool: str) -> list[tuple[int, str]]:
    result = []
    for page_no, page in enumerate(pages, TOOLS[tool][0]):
        for raw in page:
            line = raw.strip()
            if FURNITURE.fullmatch(line):
                continue
            if tool == "clouds" and line in (
                "NATIONAL OCEANIC AND ATMOSPHERIC", "ADMINISTRATION"
            ):
                continue
            result.append((page_no, line))
    return result


def join_line(before: str, after: str, vocabulary: set[str]) -> str:
    """Mend a split word only if the joined form occurs elsewhere in the PDF."""
    if before.endswith("-") and after[:1].islower():
        left = re.search(r"([A-Za-z]+)-$", before)
        right = re.match(r"([a-z]+)", after)
        if left and right and (left[1] + right[1]).lower() in vocabulary:
            return before[:-1] + after
    return before + " " + after


def picture_caption(tool: str, text: str) -> bool:
    match = re.match(r"Figure [567G]-(\d+)\.", text)
    if not match:
        return False
    n = int(match[1])
    return (tool in ("knots", "shelter") or
            tool == "water" and n >= 3 or tool == "fire" and n != 4)


def xml_nodes(pdf: Path, page: int) -> list[tuple[int, int, str]]:
    raw = subprocess.check_output(
        ["pdftohtml", "-xml", "-i", "-f", str(page), "-l", str(page),
         "-stdout", str(pdf)], stderr=subprocess.DEVNULL
    )
    return [(int(n.get("top", "0")), int(n.get("left", "0")),
             "".join(n.itertext()).strip())
            for n in ET.fromstring(raw).find("page").findall("text")]


def fire_table(pdf: Path, page: int) -> list[Row]:
    """Read bullets down each printed column instead of PDF text extraction order."""
    nodes = xml_nodes(pdf, page)
    start, end = (639, 914) if page == 108 else (225, 697)
    result = []
    for title, low, high in (("Tinder", 220, 390), ("Kindling", 390, 585),
                             ("Fuel", 585, 710)):
        result.append(Row("fire", "th", text=title, page=page, block="fire7-4"))
        items: list[list[str]] = []
        for top, left, text in sorted(nodes):
            if not (start + 20 <= top < end and low <= left < high) or not text:
                continue
            if text == "•":
                items.append([])
            elif items:
                items[-1].append(text)
        result.extend(Row("fire", "li", text=" ".join(item), page=page,
                          block="fire7-4") for item in items)
    expected = (8, 6, 4) if page == 108 else (14, 0, 4)
    groups: list[list[object]] = []
    for row in result:
        if row.kind == "th":
            groups.append([row.text, 0])
        else:
            groups[-1][1] += 1
    assert [g[0] for g in groups] == ["Tinder", "Kindling", "Fuel"]
    counts = tuple(g[1] for g in groups)
    assert counts == expected, (page, counts)
    assert all(r.text for r in result)
    return result


def fluid_table(pdf: Path) -> list[Row]:
    nodes = xml_nodes(pdf, 91)
    result = [Row("water", "rowh", text="Fluid | Remarks", page=91,
                  block="water6-2")]
    for low, high in ((290, 320), (320, 360), (360, 420), (420, 540)):
        fluid = " ".join(text for top, left, text in sorted(nodes)
                         if low <= top < high and 220 <= left < 440 and text)
        remarks = " ".join(text for top, left, text in sorted(nodes)
                           if low <= top < high and 440 <= left < 710 and text)
        assert fluid and remarks, (low, fluid, remarks)
        result.append(Row("water", "row", text=f"{fluid} | {remarks}",
                          page=91, block="water6-2"))
    return result


def rebuild_tables(pdf: Path, tool: str, rows: list[Row],
                   source_text: str) -> tuple[list[Row], Coverage]:
    blocks: dict[str, str] = {}
    result = []
    for page, block in (((89, "water6-1"), (90, "water6-1"), (91, "water6-2"))
                        if tool == "water" else ((108, "fire7-4"), (109, "fire7-4"))
                        if tool == "fire" else ()):
        original = " ".join(r.text for r in rows if r.page == page and r.kind == "li")
        assert original, (tool, page)
        blocks[block] = (blocks.get(block, "") + " " + original).strip()
        token = norm(original)
        assert source_text.count(token) == 1, (tool, page)
        source_text = source_text.replace(token, "", 1)
    for row in rows:
        if tool == "water" and row.page in (89, 90, 91) and row.kind == "li":
            continue
        if tool == "fire" and row.page in (108, 109) and row.kind == "li":
            continue
        if row.kind == "cap" and ((tool == "water" and row.page in (89, 90, 91)) or
                                  (tool == "fire" and row.page in (108, 109)
                                   and row.text.startswith("Figure 7-4."))):
            if tool == "water" and row.page != 91:
                result.append(Row("water", "fig", fig=f"water_table{row.page - 88:02d}",
                                  page=row.page))
            result.append(row)
            if tool == "water" and row.page == 91:
                result.extend(fluid_table(pdf))
            if tool == "fire":
                result.extend(fire_table(pdf, row.page))
            continue
        result.append(row)
    return result, Coverage(source_text, blocks)


def parse(pdf: Path, tool: str) -> tuple[list[Row], list[Row], Coverage]:
    first, last, _ = TOOLS[tool]
    headings, intro_breaks, third_level, caption_continuations = xml_metadata(pdf, first, last)
    source = clean_lines(source_pages(pdf, first, last), tool)
    vocabulary = set(re.findall(r"[a-z]+", " ".join(s for _, s in source).lower()))
    rows, dropped = [], []
    current = None
    table = False
    cloud_photos = 0

    def flush() -> None:
        nonlocal current, cloud_photos
        if current is None:
            return
        current.text = " ".join(current.text.split())
        if any(current.text.startswith(s) for s in DROP_STARTS):
            dropped.append(current)
        else:
            rows.append(current)
            if tool == "clouds" and current.kind == "p" and len(rows) >= 2 and rows[-2].kind == "h2":
                for _ in range(2):
                    cloud_photos += 1
                    rows.append(Row(tool, "fig", fig=f"clouds{cloud_photos:02d}",
                                    page=current.page))
        current = None

    def start(kind: str, text: str, num: str = "") -> None:
        nonlocal current
        flush()
        current = Row(tool, kind, num, text, page=page)

    for page, line in source:
        if not line:
            if current and current.kind in ("p", "note") and not current.num:
                flush()
            if table and current:
                flush()
            continue
        if tool == "water" and ((page == 89 and line == "Sources of") or
                                (page == 90 and line == "Environment") or
                                (page == 91 and line == "Fluid")):
            table = True
        if tool == "fire" and page in (108, 109) and line == "Tinder":
            table = True
        if CAPTION.fullmatch(line):
            table = False
            flush()
            if picture_caption(tool, line):
                count = sum(r.kind == "fig" for r in rows) + 1
                rows.append(Row(tool, "fig", fig=f"{tool}{count:02d}", page=page))
            rows.append(Row(tool, "cap", text=line, page=page))
            continue
        if ((page, norm(line)) in caption_continuations and rows and
                rows[-1].kind == "cap" and rows[-1].page == page):
            rows[-1].text += " " + line
            continue
        if table:
            if current and current.kind == "li":
                current.text = join_line(current.text, line, vocabulary)
            else:
                start("li", line)
            continue
        numbered = NUMBER.match(line)
        if numbered:
            start("p", numbered[2], numbered[1])
            continue
        if line.startswith("• "):
            start("li", line[2:])
            continue
        if line in ("CAUTION", "NOTE", "WARNING"):
            start("note", line + ":")
            continue
        if line.startswith(("CAUTION: ", "NOTE: ", "WARNING: ")):
            start("note", line)
            continue
        if (page, norm(line)) in third_level:
            start("h3", line)
            continue
        if re.fullmatch(r"(?:Chapter \d+|Appendix [A-Z])", line):
            start("h1", line)
            continue
        if tool == "clouds" and line in (
            "Cirrus clouds", "Cumulus clouds", "Stratus clouds", "Nimbus clouds",
            "Cumulonimbus clouds", "Cirrostratus clouds", "Cirrocumulus clouds", "Scuds"
        ):
            start("h2", line)
            continue
        if HEADING.fullmatch(line) and len(line) > 3 or (
            norm(line) in headings and current and current.kind == "h1"
        ):
            start("h1" if line in MAJOR_HEADINGS.get(tool, set()) or
                  current and current.kind == "h1" else "h2", line)
            continue
        if any(line.startswith(s) for s in DROP_STARTS) or (
            norm(line) in intro_breaks and current and not current.num
        ):
            start("p", line)
            continue
        if current is None or current.kind in ("h1", "h2", "h3", "cap"):
            start("p", line)
        else:
            current.text = join_line(current.text, line, vocabulary)
    flush()
    assert tool != "clouds" or cloud_photos == 16, cloud_photos

    # Number labels are represented in the num column, so exclude them here.
    source_text = norm(" ".join(re.sub(r"^[567G]-\d+\.\s*", "", s) for _, s in source))
    for row in dropped:
        token = norm(row.text)
        assert source_text.count(token) >= 1, (tool, row)
        source_text = source_text.replace(token, "", 1)
    rows, coverage = rebuild_tables(pdf, tool, rows, source_text)
    return rows, dropped, coverage


def extract_images(pdf: Path, tool: str, dest: Path) -> list[Path]:
    first, last, expected = TOOLS[tool]
    dest.mkdir(parents=True, exist_ok=True)
    subprocess.run(["pdfimages", "-j", "-f", str(first), "-l", str(last),
                    str(pdf), str(dest / "i")], check=True)
    images = sorted(p for p in dest.iterdir() if p.suffix.lower() in (".jpg", ".jpeg"))
    assert len(images) == expected, (tool, len(images), expected)
    return images


def check_rows(tool: str, rows: list[Row], coverage: Coverage, image_dir: Path) -> None:
    actual = norm(" ".join(r.text for r in rows if r.kind != "fig" and not r.block))
    if actual != coverage.strict:
        i = next((i for i, (a, b) in enumerate(zip(actual, coverage.strict)) if a != b),
                 min(len(actual), len(coverage.strict)))
        raise AssertionError(
            f"{tool} text mismatch at {i}: "
            f"rows={actual[max(0, i-30):i+50]!r}, "
            f"pdf={coverage.strict[max(0, i-30):i+50]!r}"
        )
    for block, source in coverage.tables.items():
        if block == "water6-1":  # the three page crops replace this text
            assert not any(r.block == block for r in rows)
            continue
        rebuilt = " ".join(r.text for r in rows if r.block == block)
        source_words, rebuilt_words = words(source), words(rebuilt)
        assert source_words == rebuilt_words, (
            block, "missing", source_words - rebuilt_words,
            "extra", rebuilt_words - source_words,
        )
    figs = [r for r in rows if r.kind == "fig"]
    assert len(figs) == FIG_COUNTS[tool], (tool, len(figs))
    assert all(r.fig and (image_dir / (r.fig + ".webp")).stat().st_size > 2048 for r in figs)
    nums = [r.num for r in rows if r.kind == "p" and r.num]
    assert len(nums) == len(set(nums)), (tool, "duplicate paragraph number")
    assert nums == sorted(nums, key=lambda n: int(n.split("-")[1])), (tool, "paragraph order")
    assert all(r.kind in KINDS for r in rows)


def render_water_tables(pdf: Path, image_dir: Path) -> None:
    image_dir.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for n, (page, x, y, width, height) in enumerate(WATER_CROPS, 1):
            stem = Path(tmp) / f"crop{n:02d}"
            subprocess.run([
                "pdftoppm", "-f", str(page), "-l", str(page), "-r", "130",
                "-x", str(x), "-y", str(y), "-W", str(width), "-H", str(height),
                "-singlefile", "-png", str(pdf), str(stem),
            ], check=True)
            subprocess.run([
                "cwebp", "-quiet", "-q", "82", str(stem.with_suffix(".png")),
                "-o", str(image_dir / f"water_table{n:02d}.webp"),
            ], check=True)


def neutralize(rows: list[Row]) -> list[Row]:
    out = [Row(**vars(r)) for r in rows]
    for old, new in NEUTRAL:
        hits = [r for r in out if old in r.text]
        assert len(hits) == 1, (old, len(hits))
        if new is None:
            assert hits[0].text == old, old
            out.remove(hits[0])
        else:
            hits[0].text = hits[0].text.replace(old, new)
    return out


def build(pdf: Path = PDF, output: Path = OUTPUT, image_dir: Path = IMAGES,
          check_only: bool = False) -> list[Row]:
    assert hashlib.sha256(pdf.read_bytes()).hexdigest() == PDF_SHA256, "PDF hash changed"
    rows, dropped, sources = [], [], {}
    for tool in TOOLS:
        part, gone, source = parse(pdf, tool)
        rows.extend(part)
        dropped.extend(gone)
        sources[tool] = source
    checked, rows = rows, neutralize(rows)
    if not check_only:
        GERMAN_ASSET.write_bytes(GERMAN_SOURCE.read_bytes())
        image_dir.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory() as tmp:
            for tool in TOOLS:
                for n, src in enumerate(extract_images(pdf, tool, Path(tmp) / tool), 1):
                    subprocess.run(["cwebp", "-quiet", "-q", "82", str(src), "-o",
                                    str(image_dir / f"{tool}{n:02d}.webp")], check=True)
        render_water_tables(pdf, image_dir)
        output.parent.mkdir(parents=True, exist_ok=True)
        with output.open("w", encoding="utf-8", newline="\n") as stream:
            stream.write("tool\tkind\tnum\ttext\tfig\n")
            for r in rows:
                stream.write("\t".join(re.sub(r"[\t\r\n]+", " ", x) for x in
                                       (r.tool, r.kind, r.num, r.text, r.fig)) + "\n")
    else:
        assert GERMAN_ASSET.read_bytes() == GERMAN_SOURCE.read_bytes(), "German asset is stale"
        expected = ["tool\tkind\tnum\ttext\tfig"] + [
            "\t".join((r.tool, r.kind, r.num, r.text, r.fig)) for r in rows
        ]
        assert output.read_text(encoding="utf-8").splitlines() == expected, "TSV is stale"
    for tool in TOOLS:
        check_rows(tool, [r for r in checked if r.tool == tool], sources[tool], image_dir)
    assert len(dropped) == 4, [(r.tool, r.num, r.text[:60]) for r in dropped]
    print("dropped rows: " + "; ".join(f"{r.tool} {r.num or r.text[:45]}" for r in dropped))
    print(f"checked {len(rows)} rows and {sum(r.kind == 'fig' for r in rows)} figures")
    print("Water table crops: pages 89-90 Figure 6-1 (Figure 6-2 is text rows)")
    print("coverage exempt: Figure 6-1 table text, represented by two page crops")
    print("h3 rows: " + "; ".join(f"{r.tool}: {r.text}" for r in rows if r.kind == "h3"))
    print("unnumbered prose outside knots/clouds: " + "; ".join(
        f"{r.tool}: {r.text[:65]}..." for r in rows
        if r.kind == "p" and not r.num and r.tool not in ("knots", "clouds")
    ))
    return rows


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    build(check_only=args.check)


if __name__ == "__main__":
    main()
