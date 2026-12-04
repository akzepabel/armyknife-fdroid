"""Build the offline colour index from pinned Wikipedia RAL tables, CSS Color 4 and xkcd."""

import re
import sys
import html
from pathlib import Path
from urllib.request import Request, urlopen

SOURCES = {
    "de": "https://de.wikipedia.org/w/index.php?oldid=270348504&action=raw",
    "en": "https://en.wikipedia.org/w/index.php?oldid=1369650571&action=raw",
    "css": "https://www.w3.org/TR/2026/CRD-css-color-4-20261029/",
    "xkcd": "https://xkcd.com/color/rgb.txt",
}
HEX = re.compile(r"#[0-9A-F]{6}\Z")
ODD = re.compile(r"[\[\]{}<>|=]")


def fetch(key):
    with urlopen(Request(SOURCES[key], headers={"User-Agent": "ArmyKnife-colours-builder/1.0"}), timeout=40) as response:
        return response.read().decode("utf-8")


def clean(text):
    text = re.sub(r"<ref[^>]*?/>|<ref.*?</ref>|<!--.*?-->", "", text, flags=re.S)
    text = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", text)
    return html.unescape(text).replace("\u00ad", "").strip().strip("'").strip()


def section(text, start, end):
    a, b = text.find(start), text.find(end)
    assert 0 <= a < b, (start, end)
    return text[a:b]


def check(rows, expected):
    assert len(rows) == expected, (len(rows), expected)
    for row in rows:
        assert all(value and not ODD.search(value) and "\t" not in value and "\n" not in value for value in row[:-1]), row
        assert HEX.fullmatch(row[-1]), row


def build():
    de, en, css_html, xkcd_text = (fetch(key) for key in SOURCES)
    assert "Viele RAL-Farben sind auf Monitoren und Druckern aufgrund der unterschiedlichen Gerätefarbräume nicht einheitlich darstellbar und nur in Näherung angegeben." in clean(de)
    assert "The visual samples are approximate and informative only." in clean(en)
    assert xkcd_text.splitlines()[0] == "# License: https://creativecommons.org/publicdomain/zero/1.0/"
    de = section(de, "RAL Classic Farbtabelle", "Weitere RAL-Farben")
    en = section(en, "==RAL Classic==", "=== Overview ===")
    # Hex values and German names: German Wikipedia. English names: English Wikipedia (its hex values differ and are not used).
    german = {m[1]: (clean(m[2]).split("|")[-1].strip(), "#" + m[3].upper()) for m in re.finditer(r"!\s*RAL (\d{4})\s*\n\|\s*(.*?)\s*(?:\|\||\n\|)\s*\{\{[Cc]oltit\|\s*([0-9A-Fa-f]{6})", de)}
    english = {m[1]: clean(m[3].split("||")[0]) for m in re.finditer(r"vanchor\|RAL (\d{4})\}\}\s*\|\|\s*\{\{#invoke:biglist\|coltit\|([0-9A-Fa-f]{6})\}\}\s*\|\|\s*([^\n]*)", en)}
    assert len(german) == 216 and len(english) == 217 and set(english) - set(german) == {"6031"} and not set(german) - set(english)
    ral = [["ral", code, english[code], german[code][0], german[code][1]] for code in sorted(german)]
    css = [["css", name, name, name, "#" + value.upper()] for name, value in re.findall(r'id="valdef-color-([a-z]+)">[a-z]+</dfn>\s*<td>#([0-9a-f]{6})', css_html)]
    xkcd = []
    for line in xkcd_text.splitlines():
        if line.startswith("#"):
            continue
        name, value = line.split("\t")[:2]
        xkcd.append(["xkcd", name, name, name, value.upper()])
    for rows, count in ((ral, 216), (css, 148), (xkcd, 949)):
        check(rows, count)
    assert len({row[1] for row in ral}) == 216
    assert len({row[1] for row in css}) == 148
    assert len({row[1] for row in xkcd}) == 949
    return ral + css + xkcd


def main():
    rows = build()
    output = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("app/src/main/assets/lookup/colours.tsv")
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("\n".join("\t".join(row) for row in rows) + "\n", encoding="utf-8")
    print(f"RAL 216, CSS 148, xkcd 949; wrote {len(rows)} rows to {output}")


if __name__ == "__main__":
    main()
