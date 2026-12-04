"""Build the countries' flags as Android vector drawables from Wikimedia Commons.

Run from the repository root: python3 data/lookup/build_country_flags.py
Reads data/lookup/country_flags_sources.tsv (written by record_country_flags.py) and writes
app/src/main/res/drawable/flag_<iso>.xml plus CountryFlagRes.kt (each flag and its width:height).
A flag whose vector would be heavy (a coat of arms: over 8 KB compressed) is rendered instead
as a picture, res/drawable-nodpi/flag_<iso>.webp, 432 px wide (the largest the app shows a flag
is about 142 dp), by Inkscape from the Commons original; that keeps all flags under 1 MB.

Each file is downloaded once into data/lookup/raw/country_flags (ignored by git) and checked
against the recorded SHA-1; if Commons has a newer revision the build stops, so run
record_country_flags.py again and look at what changed.

Each SVG goes plain_svg.py (copies, markers, CSS, units) → picosvg (Google, Apache 2.0: clips
applied as path intersections, strokes as outlines, every transform resolved) → Svg2Vector, the
converter Android Studio uses. Needs Java 17+, a Gradle cache holding Android's sdk-common and
picosvg 0.23.0, Inkscape and cwebp: python3 -m venv /tmp/pico && /tmp/pico/bin/pip install picosvg==0.23.0, then
PICOSVG=/tmp/pico/bin/picosvg python3 data/lookup/build_country_flags.py
"""
from __future__ import annotations

import csv
import os
import hashlib
import math
import re
import subprocess
import sys
import tempfile
import time
import urllib.parse
import zlib
from pathlib import Path

import requests

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "data/lookup/raw/country_flags"
OUT = ROOT / "app/src/main/res/drawable"
PICTURES = ROOT / "app/src/main/res/drawable-nodpi"
HEAVY = 8000  # compressed bytes of a vector drawable above which the flag ships as a picture
PICTURE_WIDTH = 432
SOURCES = ROOT / "data/lookup/country_flags_sources.tsv"
LICENCE = ROOT / "app/src/main/assets/licenses/country-flags.txt"
LICENCE_URLS = {
    "CC0": "https://creativecommons.org/publicdomain/zero/1.0/",
    "CC BY 2.5": "https://creativecommons.org/licenses/by/2.5/",
    "CC BY-SA 3.0": "https://creativecommons.org/licenses/by-sa/3.0/",
    "CC BY-SA 4.0": "https://creativecommons.org/licenses/by-sa/4.0/",
    "OGL-om 1.0": "https://commons.wikimedia.org/wiki/Template:OGL-om",
}
KOTLIN = ROOT / "app/src/main/java/de/akzepabel/armyknife/tools/lookup/CountryFlagRes.kt"
HEADERS = {"User-Agent": "ArmyKnifeDataBuild/1.0 (build script)"}
GRADLE = Path.home() / ".gradle/caches/modules-2/files-2.1"
JARS = ["com.android.tools/sdk-common/32.4.1", "com.android.tools/common/32.4.1",
        "com.google.guava/guava/33.3.1-jre", "org.jetbrains.kotlin/kotlin-stdlib/2.2.21"]
PICOSVG = os.environ.get("PICOSVG", "picosvg")
# flags that aren't rectangles: drawn without an outline or rounded corners
SHAPED = {"NP"}
NUMBER = r"-?\d*\.?\d+(?:[eE]-?\d+)?"


def commons_url(title: str) -> str:
    name = title.replace(" ", "_")
    md5 = hashlib.md5(name.encode()).hexdigest()
    return f"https://upload.wikimedia.org/wikipedia/commons/{md5[0]}/{md5[:2]}/{urllib.parse.quote(name)}"


def download(title: str, sha1: str) -> Path:
    RAW.mkdir(parents=True, exist_ok=True)
    path = RAW / f"{sha1}.svg"
    if not path.exists():
        for attempt in range(8):
            response = requests.get(commons_url(title), headers=HEADERS, timeout=60)
            if response.status_code != 429:
                break
            time.sleep(int(response.headers.get("Retry-After", 0)) or 10 * (attempt + 1))
        response.raise_for_status()
        path.write_bytes(response.content)
        time.sleep(1)  # Commons rate-limits quick downloads
    assert hashlib.sha1(path.read_bytes()).hexdigest() == sha1, \
        f"{title} changed on Commons; run record_country_flags.py again and check it"
    return path


def classpath() -> str:
    jars = []
    for jar in JARS:
        found = [p for p in (GRADLE / jar).rglob("*.jar") if "sources" not in p.name]
        assert found, f"{jar} is not in the Gradle cache; build the app once"
        jars.append(str(found[0]))
    return ":".join(jars)


def prepare(svg: Path, work: Path, iso: str) -> Path:
    """Plain filled paths only, which Svg2Vector converts faithfully."""
    plain, pico = work / f"{iso}.plain.svg", work / f"{iso}.svg"
    subprocess.run([sys.executable, "-I", str(ROOT / "data/lookup/plain_svg.py"), str(svg), str(plain)], check=True)
    with pico.open("w") as out:
        subprocess.run([PICOSVG, str(plain)], check=True, stdout=out)
    return pico


def round_paths(xml: str) -> str:
    """Path coordinates to 1/5000 of the flag's width or finer: far below a pixel, a lot less to ship."""
    width = float(re.search(r'android:viewportWidth="([^"]+)"', xml).group(1))
    places = max(0, math.ceil(math.log10(5000 / width)))

    def short(m: re.Match) -> str:
        s = f"{round(float(m.group()), places):.{places}f}"
        if "." in s:
            s = s.rstrip("0").rstrip(".")
        return "0" if s in ("-0", "") else re.sub(r"^(-?)0\.", r"\1.", s)

    return re.sub(r'pathData="([^"]*)"', lambda m: f'pathData="{re.sub(NUMBER, short, m.group(1))}"', xml)


def write_licence(rows: list[dict]) -> None:
    """Every flag's Commons file, author line and licence, as Commons states them."""
    used = sorted({r["licence"] for r in rows} - {"Public domain"})
    unknown = [l for l in used if l not in LICENCE_URLS]
    assert not unknown, f"add a link for {unknown}"
    lines = ["Country flags from Wikimedia Commons, the file Wikidata gives as each country's flag. "
             "Changes made for this app: converted to Android vector drawings, or for detailed flags to "
             "432 px wide pictures; these are under the same licence as their originals.", ""]
    lines += [f"{l}: {LICENCE_URLS[l]}" for l in used] + [""]
    for r in rows:
        url = "https://commons.wikimedia.org/wiki/File:" + urllib.parse.quote(r["file"].replace(" ", "_"))
        artist = r["artist"] if not r["artist"].startswith("See File history") else "the authors in its file history"
        by = f" by {artist}" if artist and r["licence"] != "Public domain" else ""
        lines.append(f'{r["iso"]}: "{r["file"]}"{by}, {r["licence"]}, {url}')
    LICENCE.write_text("\n".join(lines) + "\n")


def main() -> None:
    rows = list(csv.DictReader(SOURCES.open(), delimiter="\t"))
    work = Path(tempfile.mkdtemp(prefix="flags-"))
    cp = classpath()
    subprocess.run(["javac", "-d", str(work / "cls"), "-cp", cp, str(ROOT / "data/lookup/SvgToVector.java")], check=True)
    for old in [*OUT.glob("flag_*.xml"), *PICTURES.glob("flag_*.webp")]:
        old.unlink()
    pictures = 0
    entries = []
    for row in rows:
        iso = row["iso"]
        svg = prepare(download(row["file"], row["sha1"]), work, iso)
        target = OUT / f"flag_{iso.lower()}.xml"
        result = subprocess.run(["java", "-cp", f"{work / 'cls'}:{cp}", "SvgToVector", str(svg), str(target)],
                                capture_output=True, text=True)
        errors = [l for l in result.stderr.splitlines() if "ERROR" in l]
        assert result.returncode == 0 and not errors, f"{iso}: {result.stderr}"
        xml = target.read_text()
        vw = float(re.search(r'android:viewportWidth="([^"]+)"', xml).group(1))
        vh = float(re.search(r'android:viewportHeight="([^"]+)"', xml).group(1))
        ratio = vw / vh
        recorded = int(row["width"]) / int(row["height"])
        assert abs(ratio - recorded) / recorded < 0.005, f"{iso}: drawn {ratio:.4f}, Commons says {recorded:.4f}"
        # the drawable's own size (the app always sets the size it draws at): 30 dp high
        xml = re.sub(r'android:width="[^"]+"\s+android:height="[^"]+"',
                     f'android:width="{30 * ratio:.1f}dp"\n    android:height="30dp"', xml, count=1)
        xml = round_paths(xml)
        if len(zlib.compress(xml.encode(), 9)) > HEAVY:
            target.unlink()
            png = work / f"{iso}.png"
            subprocess.run(["inkscape", str(download(row["file"], row["sha1"])), "-w", str(PICTURE_WIDTH),
                            "-h", str(round(PICTURE_WIDTH / ratio)), "-o", str(png)], check=True, capture_output=True)
            subprocess.run(["cwebp", "-quiet", "-q", "80", str(png), "-o", str(PICTURES / f"flag_{iso.lower()}.webp")], check=True)
            pictures += 1
        else:
            target.write_text(xml)
        entries.append(f'    "{iso}" to FlagArt(R.drawable.flag_{iso.lower()}, {ratio:.4f}f'
                       + (", shaped = true" if iso in SHAPED else "") + "),")
    # named in code, so resource shrinking keeps them
    KOTLIN.write_text(
        "package de.akzepabel.armyknife.tools.lookup\n\n"
        "import de.akzepabel.armyknife.R\n\n"
        "// Generated by data/lookup/build_country_flags.py; don't edit by hand.\n\n"
        "/** A flag drawing and its width:height; [shaped] for one that isn't a rectangle (Nepal). */\n"
        "internal class FlagArt(val drawable: Int, val ratio: Float, val shaped: Boolean = false)\n\n"
        "/** Each country's flag from Wikimedia Commons, by ISO code (data/lookup/country_flags_sources.tsv). */\n"
        f"internal val countryFlags: Map<String, FlagArt> = mapOf(\n" + "\n".join(entries) + "\n)\n"
    )
    write_licence(rows)
    print(f"{len(rows)} flags: {len(rows) - pictures} vectors in {OUT.relative_to(ROOT)}, {pictures} pictures in {PICTURES.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
