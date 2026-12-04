"""Build monochrome fingerspelling WebP assets from pinned Commons file revisions.

Run --index once to record Commons metadata, then run without arguments to render.
The DGS chart is one consistent Paul Sherman set; its Commons description warns that
S and SCH are reversed, and U and Ü are too (de.wikipedia "Fingeralphabet": Ä, Ö, Ü, ẞ are
A, O, U, S with a short movement; the chart draws the arrow under its "U"), so its chart order
below assigns the cells to the correct signs.
The ASL letter files are one wpclipart.com set, including motion arrows for J and Z.
Requires requests, Pillow and Inkscape. No runtime network access is used by the app.
"""

import argparse
import csv
import hashlib
import subprocess
import tempfile
import time
from pathlib import Path

import requests
from PIL import Image, ImageChops


ROOT = Path(__file__).resolve().parents[2]
MANIFEST = Path(__file__).with_name("hands_sources.tsv")
OUT = ROOT / "app/src/main/res/drawable-nodpi"
RAW = Path(__file__).with_name("raw") / "hands"
API = "https://commons.wikimedia.org/w/api.php"
UA = "ArmyKnifeDataBuild/1.0 (build script)"
ASL = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
# Correct sign order, left-to-right, top-to-bottom (source chart labels S/SCH and U/Ü swapped).
DGS_CHART = ("A", "Ä", "B", "C", "D", "E", "F", "G",
             "H", "I", "J", "K", "L", "M", "N", "Ö",
             "O", "P", "Q", "R", "S", "SCH", "ß", "T",
             "U", "Ü", "V", "W", "X", "Y", "Z")
FIELDS = ["alphabet", "letter", "commons_file", "author", "license", "revision", "sha1", "source_url"]


def metadata():
    titles = [f"File:Sign language {c}.svg" for c in ASL] + ["File:German sign language alphabet.svg"]
    response = requests.get(API, params={"action": "query", "titles": "|".join(titles),
                                         "prop": "imageinfo|revisions", "iiprop": "url|extmetadata|sha1",
                                         "rvprop": "ids", "format": "json"}, headers={"User-Agent": UA}, timeout=40)
    response.raise_for_status()
    pages = {v["title"]: v for v in response.json()["query"]["pages"].values()}
    rows = []
    for alphabet, letters in (("ASL", list(ASL)), ("DGS", DGS_CHART)):
        for letter in letters:
            title = f"File:Sign language {letter}.svg" if alphabet == "ASL" else titles[-1]
            page = pages[title]
            info = page["imageinfo"][0]
            from html import unescape
            import re
            author = unescape(re.sub("<[^>]*>", "", info["extmetadata"]["Artist"]["value"]))
            license_name = info["extmetadata"]["LicenseShortName"]["value"]
            if license_name != "Public domain":
                raise ValueError(f"Unexpected licence: {title}: {license_name}")
            rows.append({"alphabet": alphabet, "letter": letter, "commons_file": page["title"][5:],
                         "author": author, "license": license_name,
                         "revision": page["revisions"][0]["revid"], "sha1": info["sha1"],
                         "source_url": info["url"].split("?")[0]})
    with MANIFEST.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, FIELDS, delimiter="\t")
        writer.writeheader()
        writer.writerows(rows)


def render(svg: bytes, width: int) -> Image.Image:
    with tempfile.TemporaryDirectory() as directory:
        source = Path(directory) / "source.svg"
        output = Path(directory) / "image.png"
        source.write_bytes(svg)
        subprocess.run(["inkscape", str(source), "-o", str(output), "-w", str(width)],
                       check=True, stdout=subprocess.DEVNULL)
        return Image.open(output).convert("RGBA")


def monochrome(image: Image.Image) -> Image.Image:
    # White areas become transparent; Compose tints the remaining ink with appColors.text.
    rgb = image.convert("RGB")
    gray = rgb.convert("L")
    alpha = ImageChops.invert(gray)
    alpha = ImageChops.multiply(alpha, image.getchannel("A"))
    ink = Image.new("RGBA", image.size, (255, 255, 255, 0))
    ink.putalpha(alpha)
    bbox = alpha.getbbox()
    if bbox is None:
        raise ValueError("Empty glyph")
    return ink.crop(bbox)


def save(image: Image.Image, name: str):
    image.thumbnail((180, 180), Image.Resampling.LANCZOS)
    # Consistent canvas stops a letter's displayed size changing with its source bounds.
    canvas = Image.new("RGBA", (192, 192), (255, 255, 255, 0))
    canvas.alpha_composite(image, ((192 - image.width) // 2, (192 - image.height) // 2))
    canvas.save(OUT / f"hand_{name}.webp", "WEBP", lossless=True, method=6)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--index", action="store_true", help="record source metadata before rendering")
    args = parser.parse_args()
    if args.index:
        metadata()
    rows = list(csv.DictReader(MANIFEST.open(encoding="utf-8"), delimiter="\t"))
    assert len(rows) == 57 and len({(r["alphabet"], r["letter"]) for r in rows}) == 57
    assert {r["letter"] for r in rows if r["alphabet"] == "ASL"} == set(ASL)
    assert {r["letter"] for r in rows if r["alphabet"] == "DGS"} == set(ASL) | {"Ä", "Ö", "Ü", "ß", "SCH"}
    credit = ROOT / "app/src/main/assets/licenses/hands.txt"
    credit.write_text("Fingerspelling pictures from Wikimedia Commons. Public domain.\n\n" +
                      "DGS: German sign language alphabet.svg by Paul Sherman. The Commons file "
                      "description notes that S and SCH are reversed; the chart also has U and Ü the wrong way round "
                      "(the umlaut signs move, per German Wikipedia's \"Fingeralphabet\"). Both pairs are corrected here.\n"
                      "ASL: Sign language A.svg through Sign language Z.svg by wpclipart.com.\n\n" +
                      "File, source page revision, SHA-1:\n" +
                      "\n".join(f"{r['commons_file']} — {r['author']} — {r['license']} — "
                                f"https://commons.wikimedia.org/w/index.php?title=File:{r['commons_file'].replace(' ', '_')}&oldid={r['revision']} "
                                f"— {r['sha1']}" for r in rows if r["alphabet"] == "ASL" or r["letter"] == "A") + "\n",
                      encoding="utf-8")
    cache = {}
    RAW.mkdir(parents=True, exist_ok=True)
    for row in rows:
        url = row["source_url"]
        if url not in cache:
            source = RAW / row["commons_file"].replace(" ", "_")
            if source.exists():
                content = source.read_bytes()
            else:
                for delay in (0, 10, 20, 40, 60):
                    if delay:
                        time.sleep(delay)
                    response = requests.get(url, headers={"User-Agent": UA}, timeout=40)
                    if response.status_code != 429:
                        response.raise_for_status()
                        content = response.content
                        break
                else:
                    raise RuntimeError(f"Commons rate limit did not clear: {url}")
                time.sleep(3)
            if hashlib.sha1(content).hexdigest() != row["sha1"]:
                raise ValueError(f"Source changed: {url}")
            source.write_bytes(content)
            cache[url] = render(content, 1536 if row["alphabet"] == "DGS" else 300)
        image = cache[url]
        if row["alphabet"] == "DGS":
            index = DGS_CHART.index(row["letter"])
            col, row_number = index % 8, index // 8
            # The chart's 8-column cells; exclude the Latin labels beneath each hand.
            y0, y1 = [(0, 211), (281, 490), (565, 781), (871, 1110)][row_number]
            if row_number == 1 and col == 7:
                y1 = 478  # exclude the dots over the printed Ö label
            if row_number == 3:
                x0, x1 = [(0, 180), (185, 380), (405, 595), (610, 795),
                          (820, 1010), (1040, 1260), (1320, 1536)][col]
            elif row_number == 1 and col == 3:  # K's right neighbour enters the cell
                x0, x1 = 582, 746
            elif row_number == 1 and col == 4:  # L's left neighbour enters the cell
                x0, x1 = 780, 954
            else:
                x0, x1 = col * 192 + 8, (col + 1) * 192 - 8
            image = image.crop((x0, y0, x1, y1))
            letter = row["letter"].lower()
        else:
            letter = row["letter"].lower()
        suffix = {"ä": "ae", "ö": "oe", "ü": "ue", "ß": "ss"}.get(letter, letter)
        name = f"{row['alphabet'].lower()}_{suffix}"
        save(monochrome(image), name)


if __name__ == "__main__":
    main()
