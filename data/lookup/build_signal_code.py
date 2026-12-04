"""Build the offline International Code of Signals code book from NGA Pub. 102.

Run from the repository root: python3 data/lookup/build_signal_code.py [--pages]
(--pages also renders the table of lifesaving signals and Table M-1's two figures as images)
Pub. 102 (US edition, public domain) is cached by build_flags.py under data/lookup/raw/flags.
Every meaning is copied from the PDF text; the script only removes page furniture,
joins wrapped lines and drops dot leaders.

Output: app/src/main/assets/lookup/signal_code.tsv with columns
  kind   procedure | complement | general | medical | table
  code   the signal group without spaces (AE1, MAA, K) or, for kind=table, "<table>:<number>"
  text   the meaning; inline tables keep one row per line, joined with "\\n"
"""
from __future__ import annotations

import hashlib
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PDF = ROOT / "data/lookup/raw/flags/Pub102.pdf"
PDF_SHA256 = "5bf811f941b2fd70d6842fd4718432152cf6d9e54c8ea7d084b81c558f85ea60"
OUTPUT = ROOT / "app/src/main/assets/lookup/signal_code.tsv"

CODE = re.compile(r"^(\s{0,2})(\*?)([A-Z]{2,3})(?: (\d{1,2}))?(\s{2,})(\S.*)$")
SUB = re.compile(r"^(\s{3,16}\*?)([A-Z]{2,3}) (\d{1,2})(\s{2,})(\S.*)$")
ROW = re.compile(r"^\s+(\d{1,2})\.?\s+(\S.*)$")
TOC = re.compile(r"(\. ?){5,}\s*\d+\s*$")
LEADER = re.compile(r"(\s?\.){4,}")
ELLIPSIS = re.compile(r"\s?\. \. \.|\.\.\.")
CROSSREF = re.compile(r"(?:\. ?){3,}\s*[A-Z]{1,3}(?: \d{1,2})?\*?\s*$|\s{6,}[A-Z]{1,3}(?: \d{1,2})?\*?\s*$|(?:\. ){5,}\.?\s*$")
FURNITURE = re.compile(
    r"^\s*(\d{1,3}|Cross|Code\s+Meaning\s+Reference|CHAPTER \d.*|SECTION \d+.*|Code|Meaning|Reference)\s*$"
)


def pdf_text(raw: bool = False) -> list[str]:
    assert hashlib.sha256(PDF.read_bytes()).hexdigest() == PDF_SHA256, "run build_flags.py first / Pub. 102 changed"
    flag = "-raw" if raw else "-layout"
    return subprocess.check_output(["pdftotext", flag, str(PDF), "-"], text=True).splitlines()


def clean(text: str) -> str:
    text = LEADER.sub(" ", text)  # dot leaders in tables: four or more dots
    text = ELLIPSIS.sub("…", text)  # ". . ." in the meaning is an ellipsis
    return " ".join(text.split()).strip()


def join(parts: list[str]) -> str:
    out = ""
    for part in parts:
        if not out:
            out = part
        elif out.endswith("-") and not out.endswith(" -") and part[:1].islower():
            out = out[:-1] + part  # hyphenated line break: "aban-" + "doned"
        else:
            out += " " + part
    return out


def block(lines: list[str], start: str, end: str) -> list[str]:
    first = next(i for i, line in enumerate(lines) if re.match(start, line.strip()) and not TOC.search(line))
    last = next(i for i, line in enumerate(lines) if i > first and re.match(end, line.strip()) and not TOC.search(line))
    return lines[first + 1:last]


def raw_rows(raw: list[str], code: str) -> list[str]:
    """Inline table rows as the raw extraction gives them (layout mode breaks fractions
    and can put a page break between a group and its table)."""
    letters = code.rstrip("0123456789")
    head = letters + (" " + code[len(letters):] if code != letters else "") + " "
    i = next(i for i, line in enumerate(raw) if line.startswith(head))
    rows = []
    for line in raw[i + 1:]:
        if re.match(r"^\d [A-Za-z]", line):
            rows.append(clean(line))
        elif rows and line[:1].islower():
            rows[-1] = join([rows[-1], clean(line)])  # wrapped row
        elif rows or re.match(r"^\*?[A-Z]{2,3}( \d{1,2})? ", line):
            break
    return rows


def parse_groups(lines: list[str], raw: list[str], letters: int) -> list[tuple[str, str]]:
    entries: list[list] = []  # [code, [lines], meaning column, [rows]]
    current = None

    def following(i: int) -> str:
        return next((l for l in lines[i + 1:] if l.strip() and not FURNITURE.match(l)), "")

    for i, line in enumerate(lines):
        if not line.strip() or FURNITURE.match(line):
            continue
        if line.strip().startswith("*") and not CODE.match(line) and not SUB.match(line):
            current = None  # footnote such as "* Procedural signals for repetition."
            continue
        m = CODE.match(line)
        s = SUB.match(line)
        if m and len(m[3]) == letters and not CROSSREF.search(line):
            code = m[3] + (m[4] or "")
            column = len(m[1]) + len(m[2]) + len(m[3]) + (len(m[4]) + 1 if m[4] else 0) + len(m[5])
            current = [code, [clean(m[6])], column, []]
            entries.append(current)
        elif s and len(s[2]) == letters and not CROSSREF.search(line):
            column = len(s[1]) + len(s[2]) + 1 + len(s[3]) + len(s[4])
            current = [s[2] + s[3], [clean(s[5])], column, []]
            entries.append(current)
        elif CROSSREF.search(line):
            if current is not None:
                current.append(clean(CROSSREF.sub("", line)))  # may finish a cross-reference begun on the code line
            current = None
        elif current is not None and current[3] and not re.search(r"[A-Za-z]", line):
            continue  # second line of a fraction such as "1 2/3"
        elif current is not None and ROW.match(line) and (current[3] or current[1][-1].endswith(":")):
            r = ROW.match(line)
            current[3].append(clean(f"{r[1]} {r[2]}"))
        elif current is not None and not current[3]:
            indent = len(line) - len(line.lstrip())
            ended = current[1][-1].endswith((".", "?", "!", "”", ")", "]"))
            nxt = following(i)
            starts_crossref = ended and CROSSREF.search(nxt) and not CODE.match(nxt) and not SUB.match(nxt)
            heading = ended and not re.search(r"[a-z]", line)
            if abs(indent - current[2]) <= 3 and not starts_crossref and not heading:
                current[1].append(clean(line))
            else:
                current = None  # a two-line cross-reference, a heading or other centred text
        else:
            current = None
    result = []
    meanings = {join(e[1]) for e in entries}
    for code, parts, _, rows, *tail in entries:
        text = join(parts)
        if tail:
            # Pub. 102 sometimes sets the start of a cross-reference on the code's own line (AQ … AZ 1).
            for cut in range(len(text) - 1, 0, -1):
                if text[cut - 1] == " " and text[:cut - 1].endswith((".", "?")) and join([text[cut:], tail[0]]).rstrip(".") + "." in meanings:
                    text = text[:cut - 1]
                    break
        if rows or text.endswith("following table):"):
            # Prefer the raw extraction for rows: layout mode splits fractions over two lines.
            better = raw_rows(raw, code)
            assert len(better) >= len(rows), (code, rows, better)
            text += "\n" + "\n".join(better)
        result.append((code, text))
    return result


def check_order(entries: list[tuple[str, str]]) -> None:
    def key(code: str):
        letters = code.rstrip("0123456789")
        return letters, int(code[len(letters):] or -1)
    for (a, _), (b, _) in zip(entries, entries[1:]):
        assert key(a) < key(b), f"out of order: {a} then {b}"


def procedure(lines: list[str]) -> list[tuple[str, str]]:
    part = block(lines, r"^3\. Signals for flags", r"^Notes:")
    entries: list[list] = []
    for line in part:
        if not line.strip() or FURNITURE.match(line) or line.strip().startswith("4. Signals"):
            continue
        m = re.match(r"^\s{10,}([A-Z]{1,3})\s{2,}(\S.*)$", line)
        if m:
            entries.append([m[1], [clean(m[2])]])
        elif entries and not line.strip().startswith("Note:") and not entries[-1][1][-1].startswith("Note:"):
            entries[-1][1].append(clean(line))
        elif entries:
            entries[-1][1].append("Note:")  # stop joining after an inline note
    return [(code, join([p for p in parts if p != "Note:" and not p.startswith("Note:")])) for code, parts in entries]


def complements(lines: list[str]) -> list[tuple[str, str]]:
    part = block(lines, r"^SINGLE LETTER SIGNALS WITH COMPLEMENTS$", r"^AZIMUTH or BEARING\.")
    entries: list[list] = []
    for line in part:
        m = re.match(r"^([A-Z])—(with .+?)\s*\.{3,}\s+(\S.*)$", line)
        if m:
            entries.append([m[1], m[2], [clean(m[3])]])
        elif entries and line.startswith(" " * 40):
            entries[-1][2].append(clean(line))
    return [(f"{letter}", f"{letter} {kind}: {join(parts)}") for letter, kind, parts in entries]


def tables(lines: list[str]) -> list[tuple[str, str]]:
    result = []
    part = block(lines, r"^SECTION 10: TABLES OF COMPLEMENTS$", r"^CHAPTER 3$")
    table = None
    for line in part:
        m = re.match(r"^\s*Table (\d)\s*$", line)
        if m:
            table = m[1]
            continue
        r = re.match(r"^\s*(\d)\. (\S.*)$", line)
        if table and r:
            result.append((f"{table}:{r[1]}", clean(r[2])))
    for name, start, end in [("M-1", r"^TABLE M-1", r"^\* +Indicate side"), ("M-2", r"^TABLE M-2", r"^TABLE M-3|^SECTION 4")]:
        part = block(lines, start, end)
        cells = []
        for line in part:
            for number, text in re.findall(r"\*?(\d{1,3})\.\s+(.+?)(?=\s{2,}\*?\d{1,3}\.|\s*$)", line):
                cells.append([int(number), text.strip()])
            if not re.search(r"\d\.", line) and line.strip() and cells and re.match(r"^\s{30,}\S", line):
                pass
        # A continuation such as "disc (slipped disc)" belongs to the cell above it in that column.
        for line in part:
            m = re.match(r"^\s{60,}(\S[^\d]*)$", line)
            if m and not re.search(r"\d", line):
                prev = max((c for c in cells if c[1].endswith(("intervertebral",))), default=None, key=lambda c: c[0])
                if prev:
                    prev[1] += " " + m[1].strip()
        cells.sort()
        assert [c[0] for c in cells] == list(range(1, len(cells) + 1)), (name, [c[0] for c in cells])
        result += [(f"{name}:{n}", clean(t)) for n, t in cells]
    result += [(f"M-3:{n}", t) for n, t in medicaments(lines)]
    raw = pdf_text(raw=True)
    i = next(i for i, line in enumerate(raw) if line.startswith("Conditions of innocent passage"))
    rows = []
    for line in raw[i + 1:]:
        if re.match(r"^\d [A-Za-z]", line):
            rows.append(clean(line))
        elif rows and line[:1].islower():
            rows[-1] = join([rows[-1], clean(line)])
        else:
            break
    assert len(rows) == 10
    result += [(f"UV:{row[0]}", row[2:]) for row in rows]
    return result


def medicaments(lines: list[str]) -> list[tuple[int, str]]:
    """Table M-3 is set in two columns with category headings. Reading order is page by page,
    left column then right column; an item can run on at the top of the next column."""
    part = block(lines, r"^TABLE M-3", r"^CHAPTER 4$")
    pages: list[list[list[tuple[int, str]]]] = [[[], []]]
    for line in part:
        if re.match(r"^\s*\d{3}\s*$", line) or line.strip() == "FOR INTERNAL USE":
            pages.append([[], []])  # a page number or the second part ends a two-column block
            continue
        if not line.strip() or FURNITURE.match(line) or line.strip() == "FOR EXTERNAL USE":
            continue
        if line.strip().startswith(("*", "of uniformity", "tion can be found", "CHAPTER", "SECTION")):
            continue  # page headers and the footnote about substitute preparations
        gaps = [m.start(2) for m in re.finditer(r"(\s{3,})(\S)", line) if m.start(2) >= 50]
        split = gaps[0] if gaps else len(line)
        for col, (text, base) in enumerate([(line[:split], 0), (line[split:], split)]):
            if text.strip():
                pages[-1][col].append((len(text) - len(text.lstrip()) + base, text.strip()))
    items: dict[int, list[str]] = {}
    current = None
    for page in pages:
        for column in page:
            starts = [indent + len(m[1]) for indent, text in column if (m := re.match(r"^(\d+\.\s+)", text))]
            left = min(starts) if starts else min((indent for indent, _ in column), default=0)
            for indent, text in column:
                m = re.match(r"^(\d+)\.\s+(.*)$", text)
                if m:
                    current = int(m[1])
                    items[current] = [m[2]]
                elif indent - left >= 3 and not text.isupper() and not text.startswith("("):
                    continue  # centred category heading such as "Pain"
                elif current is not None:
                    items[current].append(text)
    assert sorted(items) == list(range(1, len(items) + 1)), sorted(items)
    def lines_of(parts: list[str]) -> str:
        out: list[str] = []
        paragraph = False  # CAUTION/NOTE text wraps over several lines
        for part in parts:
            if out and (out[-1].endswith("-") or (paragraph and not out[-1].endswith((".", ":")))):
                out[-1] = join([out[-1], part])
            else:
                out.append(part)
                paragraph = part.startswith(("CAUTION", "NOTE"))
        return "\n".join(out)
    return [(n, lines_of(items[n])) for n in sorted(items)]


# ---------- Chapter 4 and the appendix: text copied as printed, page furniture dropped ----------

PAGE = re.compile(r"^\s*(\d{3}|CHAPTER 4.*|SECTION \d[.:]\s?—?\s?(?:RADIOTELEPHONE PROCEDURES|TABLE OF LIFESAVING SIGNALS))\s*$")


def mend(prev: str, line: str) -> str:
    """A wrapped line joined to the one before: a word split at a hyphen is mended."""
    if prev.endswith("-") and line[:1].islower():
        return prev[:-1] + line
    return prev + " " + line


def distress(lines: list[str]) -> list[tuple[str, str]]:
    """Section 1: the intro, the 14 signals, the notes (a)–(c) and the starred footnotes."""
    part = block(lines, r"^SECTION 1: DISTRESS SIGNALS$", r"^I LANDING SIGNALS")
    rows: list[list[str]] = []
    intro: list[str] = []
    for line in part:
        if not line.strip() or PAGE.match(line):
            continue
        t = line.strip()
        m = re.match(r"^(\d{1,2})\. (.*)$", t)
        n = re.match(r"^(?:NOTES: )?(\([a-z]\))\s*(.*)$", t)
        star = re.match(r"^(\*{1,3})\s+(.*)$", t)
        sub = re.match(r"^(\([ivx]+\.\))\s+(.*)$", t)
        if m:
            rows.append([m.group(1), m.group(2)])
        elif n:
            rows.append([n.group(1), n.group(2)])
        elif star:
            rows.append([star.group(1), star.group(2)])
        elif sub and rows:
            rows[-1][1] += "\n" + sub.group(1) + " " + sub.group(2)
        elif rows:
            rows[-1][1] = mend(rows[-1][1], t)
        else:
            intro.append(t)
    head = " ".join(intro)
    return [("", head)] + [(c, t) for c, t in rows]


def paragraphs(part: list[str]) -> list[tuple[str, str]]:
    """Headings (lines without small letters) as ("#", text); prose joined into paragraphs as ("", text);
    a line ending in . : ; starts a new paragraph, as does a numbered one."""
    out: list[list[str]] = []
    for line in part:
        if not line.strip() or PAGE.match(line):
            continue
        t = line.strip()
        if not re.search(r"[a-z]", t) and len(t) > 3:
            out.append(["#", t]); continue
        t = re.sub(r"\s{2,}", " ", t)
        label = len(t.split()) <= 3 and not re.search(r"[.:;,]$", t) and t[:1].isupper()
        new = not out or out[-1][0] == "#" or label or re.match(r"^\d+\. |^\(\d\)", t) or re.search(r"[.:;”]$", out[-1][1]) \
            or (len(out[-1][1].split()) <= 3 and not re.search(r"[.:;,]$", out[-1][1])) \
            or (re.match(r"^\(\d\) ", out[-1][1]) and t[:1].isupper())
        if new:
            out.append(["", t])
        else:
            out[-1][1] = mend(out[-1][1], t)
    return [(c, t) for c, t in out]


def radio(lines: list[str]) -> list[tuple[str, str]]:
    """Section 3: safety words, distress procedure and its examples, Tables 2 and 3."""
    first = [i for i, l in enumerate(lines) if l.strip() == "SECTION 3: RADIOTELEPHONE PROCEDURES" and not TOC.search(l)][0]
    end = next(i for i in range(first, len(lines)) if lines[i].strip() == "TABLE 1")
    part = lines[first + 1:end]
    rows: list[tuple[str, str]] = []
    # the three safety words: the word with its kind under it, the meaning beside them
    words = {"MAYDAY", "PAN", "SECURITE"}
    i = 0
    rest: list[str] = []
    while i < len(part):
        m = re.match(r"^\s+(MAYDAY|PAN|SECURITE)\s{2,}(\S.*)$", part[i])
        if m and m.group(1) in words:
            k = re.match(r"^\s+(\([A-Za-z]+\))\s{2,}(\S.*)$", part[i + 1])
            rest.append(f"\x00{m.group(1)} {k.group(1)}\x00{mend(m.group(2), k.group(2))}")
            i += 2; continue
        rest.append(part[i]); i += 1
    for c, t in paragraphs([l for l in rest if not l.startswith("\x00")] and rest):
        if t.startswith("\x00"):
            _, code, text = t.split("\x00"); rows.append((code, text))
        else:
            rows.append((c, t))
    # Tables 2 and 3 follow the spelling table
    t2 = next(i for i, l in enumerate(lines) if l.strip() == "TABLE 2")
    t3 = next(i for i in range(t2, len(lines)) if lines[i].strip() == "TABLE 3")
    app = next(i for i in range(t3, len(lines)) if lines[i].strip() == "APPENDIX")
    rows.append(("#", "TABLE 2 — " + lines[t2 + 1].strip()))
    rows += paragraphs(lines[t2 + 2:t3])
    rows.append(("#", "TABLE 3 — " + lines[t3 + 1].strip()))
    words = "Alfa|Bravo|Charlie|Delta|Echo|Foxtrot|Golf|Hotel|India|Juliett|Kilo|Lima|Mike|November|Oscar|Papa|Quebec|Romeo|Sierra|Tango|Uniform|Victor|Whiskey|X-ray|Yankee|Zulu|Soxisix"
    row = re.compile(rf"^([A-Z]{{2}}\d?)\s+((?:{words})(?: (?:{words}))*)\s+(\S.*)$")
    cur: list[str] | None = None
    for line in lines[t3 + 2:app]:
        t = line.strip()
        if not t or PAGE.match(line) or t.startswith(("Code", "Letters")):
            continue
        m = row.match(line)
        if m:
            cur = [m.group(1), m.group(2), m.group(3)]; rows.append(cur); continue  # type: ignore[arg-type]
        if t.startswith("NOTE"):
            rows.append(("", t)); cur = None; continue
        indent = len(line) - len(line.lstrip())
        if cur is not None and indent < 20 and re.fullmatch(rf"(?:{words})(?: (?:{words}))*", t):
            cur[1] += " " + t; continue
        if cur is not None and not cur[2].endswith("."):
            cur[2] = mend(cur[2], t); continue
        rows.append(("#", t)); cur = None
    dots = lambda t: re.sub(r"\s?\. \. \.\s?", "… ", t).replace("… )", "…)").strip()
    return [(r[0], dots(r[1])) if len(r) == 2 else (r[0], f"{r[1]} · {dots(r[2])}") for r in rows]


def spelling(lines: list[str]) -> list[tuple[str, str]]:
    """Table 1: letters and figures, each with its word and how it is said. The page sets two tables side by
    side; each line is cut where the right-hand table's first column starts."""
    first = next(i for i, l in enumerate(lines) if l.strip() == "PHONETIC ALPHABET AND FIGURE SPELLING TABLES")
    end = next(i for i in range(first, len(lines)) if lines[i].strip() == "TABLE 2")
    entries: list[list[str]] = []
    notes: list[str] = []
    cut = 0
    open_ = [None, None]  # the last entry of the left and right table, for continuation lines
    for line in lines[first + 1:end]:
        t = line.strip()
        if not t or PAGE.match(line) or t.startswith(("(May be", "Figure or", "Transmitted")):
            continue
        heads = [m.start() for m in re.finditer(r"Letter|Mark to be", line)]
        if len(heads) == 2:
            cut = heads[1] - 3; open_ = [None, None]; continue
        if t.startswith("NOTE"):
            # the letters' note points to syllables set in bold, which plain text can't show
            if "boldfaced" not in t:
                notes.append(t)
            continue
        for side, half in enumerate((line[:cut], line[cut:])):
            if not half.strip():
                continue
            m = re.match(r"^\s*(\S|Decimal|Full stop|Full)\s+([A-Z][A-Za-z-]+)\s+(\S.*)$", half)
            if m:
                e = [m.group(1), m.group(2), m.group(3).strip()]
                entries.append(e); open_[side] = e
                continue
            e = open_[side]
            piece = half.strip()
            if e is None:
                continue
            if piece[:1].islower():
                e[0] += " " + piece          # "Decimal" / "point"
            else:
                e[2] += piece if e[2].endswith("-") else " " + piece
    letters = sorted((e for e in entries if e[0].isalpha() and len(e[0]) == 1), key=lambda e: e[0])
    figures = [e for e in entries if not (e[0].isalpha() and len(e[0]) == 1)]
    figures.sort(key=lambda e: (not e[0].isdigit(), e[0]))
    return [(e[0], f"{e[1]} · {e[2]}") for e in letters + figures] + [("", n) for n in notes]


def appendix(lines: list[str]) -> list[tuple[str, str]]:
    """US/Russia supplementary signals: groups with their meanings, the special warning signals, the notes."""
    part = block(lines, r"^US/RUSSIA SUPPLEMENTARY SIGNALS FOR NAVAL VESSELS$", r"^INDEXES$")
    rows: list[list[str]] = []
    for line in part:
        t = line.strip()
        if not t or PAGE.match(line):
            continue
        m = re.match(r"^([A-Z]{2})\s+(\d{1,2})\s{2,}(\S.*)$", line)
        sn = re.match(r"^\s+(SN[A-Z])\s{3,}(\S.*)$", line)
        if m:
            rows.append([m.group(1) + m.group(2), m.group(3)])
        elif sn:
            rows.append([sn.group(1), sn.group(2)])
        elif line.startswith(" " * 20) and t.endswith(":"):
            rows.append(["#", t])
        elif re.match(r"^ {1,3}\S", line):
            rows.append(["", t])
        elif rows:
            rows[-1][1] = mend(rows[-1][1], t)
    return [(c, re.sub(r"\s*\. \. \. ?\.?|\.\s?\.\s?\.\s?\.?", " …", t).replace(" …", "…").strip()) for c, t in rows]


PAGES = ROOT / "app/src/main/assets/lookup/lifesaving"


def lifesaving_pages() -> None:
    """Section 2 (the table of lifesaving signals, printed pages 140–146 = PDF pages 139–145) as page images:
    its tables set text in four columns beside drawings, which text alone would garble. Needs pdftoppm,
    ImageMagick and cwebp."""
    import tempfile
    PAGES.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.check_call(["pdftoppm", "-f", "139", "-l", "145", "-r", "160", "-png", str(PDF), f"{tmp}/p"])
        for n, png in enumerate(sorted(Path(tmp).glob("p-*.png")), start=140):
            subprocess.check_call(["convert", str(png), "-trim", "+repage", "-bordercolor", "white", "-border", "24", str(png)])
            subprocess.check_call(["cwebp", "-quiet", "-q", "72", str(png), "-o", str(PAGES / f"p{n}.webp")])
    print(f"pages 140–146 -> {PAGES.relative_to(ROOT)}")
    # Table M-1's Figures 1 and 2 (the body, front and back, its regions numbered): printed pages 131–132 = PDF 132–133
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.check_call(["pdftoppm", "-f", "132", "-l", "133", "-r", "130", "-gray", "-png", str(PDF), f"{tmp}/f"])
        for n, png in enumerate(sorted(Path(tmp).glob("f-*.png")), start=1):
            subprocess.check_call(["convert", str(png), "-trim", "+repage", "-bordercolor", "white", "-border", "24", str(png)])
            subprocess.check_call(["cwebp", "-quiet", "-q", "72", str(png), "-o", str(PAGES.parent / f"m1_figure{n}.webp")])
    print("Table M-1 figures -> app/src/main/assets/lookup/m1_figure1.webp, m1_figure2.webp")


def main() -> None:
    lines = pdf_text()
    raw = pdf_text(raw=True)
    general = parse_groups(block(lines, r"^SECTION 1: DISTRESS—EMERGENCY$", r"^SECTION 10: TABLES OF COMPLEMENTS$"), raw, 2)
    check_order(general)
    medical = parse_groups(block(lines, r"^SECTION 2: REQUEST FOR MEDICAL ASSISTANCE$", r"^SECTION 4: TABLES OF COMPLEMENTS$"), raw, 3)
    check_order(medical)
    rows = [("procedure", c, t) for c, t in procedure(lines)]
    rows += [("complement", c, t) for c, t in complements(lines)]
    rows += [("general", c, t) for c, t in general]
    rows += [("medical", c, t) for c, t in medical]
    rows += [("table", c, t) for c, t in tables(lines)]
    rows += [("distress", c, t) for c, t in distress(lines)]
    rows += [("radio", c, t) for c, t in radio(lines)]
    rows += [("spelling", c, t) for c, t in spelling(lines)]
    rows += [("appendix", c, t) for c, t in appendix(lines)]
    for kind, code, text in rows:
        assert text and "\t" not in text, (kind, code)
    OUTPUT.write_text("kind\tcode\ttext\n" + "".join(f"{k}\t{c}\t{t.replace(chr(10), chr(92) + 'n')}\n" for k, c, t in rows))
    print(f"{len(general)} general, {len(medical)} medical, {len(rows)} rows -> {OUTPUT.relative_to(ROOT)}")


if __name__ == "__main__":
    import sys
    main()
    if "--pages" in sys.argv:
        lifesaving_pages()
