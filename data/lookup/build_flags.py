"""Build offline flag names and single-letter meanings from pinned source documents.

Run from the repository root: python3 data/lookup/build_flags.py
The cached inputs under data/lookup/raw/flags are ignored by git.
"""
from __future__ import annotations

import hashlib
import html
import re
import subprocess
from pathlib import Path

import requests

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "data/lookup/raw/flags"
OUTPUT = ROOT / "app/src/main/assets/lookup/flags.tsv"
HEADERS = {"User-Agent": "ArmyKnifeDataBuild/1.0 (build script)"}
PDF_URL = "https://msi.nga.mil/api/publications/download?key=16694273%2FSFH00000%2FPub102.pdf&type=view"
PDF_SHA256 = "5bf811f941b2fd70d6842fd4718432152cf6d9e54c8ea7d084b81c558f85ea60"
DE_REVISION = 268373663  # de.wikipedia Flaggenalphabet, 2026-07-01


def download_pdf() -> str:
    RAW.mkdir(parents=True, exist_ok=True)
    pdf = RAW / "Pub102.pdf"
    if not pdf.exists():
        response = requests.get(PDF_URL, headers=HEADERS, timeout=90)
        response.raise_for_status()
        pdf.write_bytes(response.content)
    assert hashlib.sha256(pdf.read_bytes()).hexdigest() == PDF_SHA256, "Pub. 102 changed"
    return subprocess.check_output(["pdftotext", "-layout", str(pdf), "-"], text=True)


def wiki_revision(revision: int, pageid: str) -> str:
    response = requests.get(
        "https://de.wikipedia.org/w/api.php",
        params={"action": "query", "prop": "revisions", "revids": revision,
                "rvprop": "content", "rvslots": "main", "format": "json"},
        headers=HEADERS, timeout=30,
    )
    response.raise_for_status()
    return response.json()["query"]["pages"][pageid]["revisions"][0]["slots"]["main"]["*"]


def clean_wiki(value: str) -> str:
    value = re.sub(r"<ref\b[^>]*>.*?</ref>|<ref\b[^>]*/>", "", value, flags=re.S)
    value = re.sub(r"\{\{Anker\|[^}]+}}", "", value)
    value = re.sub(r"\[\[[^]|]+\|([^]]+)]]", r"\1", value)
    value = re.sub(r"\[\[([^]]+)]]", r"\1", value)
    value = re.sub(r"<br\s*/?>", " ", value)
    value = re.sub(r"<[^>]+>", "", value)
    value = value.replace("'''", "").replace("''", "")
    return " ".join(html.unescape(value).split()).strip()


def german_rows(wikitext: str) -> dict[str, str]:
    table = wikitext.split('class="wikitable" style="line-height:140%"', 1)[1].split("|}", 1)[0]
    result = {}
    for row in table.split("|-\n"):
        match = re.match(r"\| ([A-Z]) \|\|", row)
        if not match:
            continue
        # The fifth table column is the single-flag signal, not the racing or sound signal.
        meaning_line = next((line for line in row.splitlines() if line.startswith("|„") or line.startswith("| {{Anker|P}}") or line.startswith("|{{Anker|Q}}") or line.startswith("|''Hat")), "")
        if match[1] == "R":
            result[match[1]] = ""  # article explicitly says this single flag has no current meaning
        elif match[1] == "P":
            result[match[1]] = clean_wiki(meaning_line.lstrip("|").split("||", 1)[0])
        elif match[1] == "Z":
            result[match[1]] = " / ".join(clean_wiki(value) for value in re.findall(r"„[^“]+“", meaning_line))
        else:
            quoted = re.search(r"„[^“]+“", meaning_line)
            result[match[1]] = clean_wiki(quoted[0]) if quoted else ""
    assert len(result) == 26, len(result)
    return result


def english_rows(pdf: str) -> tuple[dict[str, str], dict[str, str]]:
    names_section = pdf.split("LETTER SPELLING TABLE", 1)[1].split("Note: The Boldfaced", 1)[0]
    names = dict(re.findall(r"^\s+([A-Z])\s{2,}([A-Za-z-]+)\s{2,}", names_section, re.M))
    assert len(names) == 26, len(names)
    section = pdf.split("SINGLE LETTER SIGNALS\n", 1)[1].split("Notes:", 1)[0]
    meanings: dict[str, str] = {}
    current = None
    for line in section.splitlines():
        entry = re.match(r"^\s+\*?([A-Z])\s{3,}(.+)$", line)
        if entry:
            current = entry[1]
            meanings[current] = entry[2].strip()
        elif current and line.strip() and not line.lstrip().startswith("May be"):
            meanings[current] += " " + line.strip()
    assert len(meanings) == 25 and "R" not in meanings, meanings.keys()
    return names, meanings


def figure_names(pdf: str) -> dict[str, str]:
    section = pdf.split("FIGURE SPELLING TABLE", 1)[1].split("DECIMAL", 1)[0]
    names = dict(re.findall(r"^\s+([0-9])\s{2,}([A-Z]+)\s{2,}", section, re.M))
    assert len(names) == 10, names
    return {key: value.title() for key, value in names.items()}


def main() -> None:
    pdf = download_pdf()
    names, en = english_rows(pdf)
    de = german_rows(wiki_revision(DE_REVISION, "108633"))
    rows = ["key\tword\ten\tde"]
    for letter in names:
        rows.append("\t".join((letter, names[letter], en.get(letter, ""), de.get(letter, ""))))
    for digit, name in figure_names(pdf).items():
        rows.append("\t".join((digit, name, "", "")))
    # These labels are printed in the pinned German article's auxiliary-pennant rows.
    wiki = wiki_revision(DE_REVISION, "108633")
    auxiliary = re.findall(r"\|\| (AP|[123](?:st|nd|rd) Substitute)\n", wiki)
    assert auxiliary == ["AP", "1st Substitute", "2nd Substitute", "3rd Substitute"], auxiliary
    for key, name in zip(("AP", "S1", "S2", "S3"), auxiliary):
        rows.append("\t".join((key, name, "", "")))
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text("\n".join(rows) + "\n", encoding="utf-8")
    print(f"Wrote {OUTPUT} ({len(rows) - 1} letters)")


if __name__ == "__main__":
    main()
