"""Record which Wikimedia Commons file is each country's flag, for build_country_flags.py.

Run from the repository root: python3 data/lookup/record_country_flags.py
Writes data/lookup/country_flags_sources.tsv: ISO, Commons file, SHA-1 of the current revision,
its upload time, width × height, licence (as Commons states it) and author line.

The flag is the one Wikidata gives as the country's "flag image" (P41). Where Wikidata gives
several, the territory's own flag wins over its parent state's. OVERRIDES replace Wikidata's file
where a second source disagrees; NONE lists countries Wikidata gives no flag for. Each ratio is
compared with Wikidata's "aspect ratio" (P2061) of the country's flag (P163); disagreements are
printed for a third look (English Wikipedia's flag article).
"""
from __future__ import annotations

import collections
import re
import time
import urllib.parse
from pathlib import Path

import requests

ROOT = Path(__file__).resolve().parents[2]
CODES = ROOT / "app/src/main/assets/lookup/country_codes.tsv"
OUT = ROOT / "data/lookup/country_flags_sources.tsv"
HEADERS = {"User-Agent": "ArmyKnifeDataBuild/1.0 (build script)"}
PARENT_FLAGS = {"Flag of France.svg", "Flag of the United States.svg", "Flag of Norway.svg"}

OVERRIDES = {
    # Wikidata's file is 10:17. en.wikipedia "Flag of Cape Verde": the constitution gives no ratio,
    # the government's 2009 guide to national symbols and its website use 2:3; Wikidata's own
    # P2061 for the flag says 3:2.
    "CV": "Flag of Cape Verde.svg",
}


def sparql(query: str) -> list[dict]:
    response = requests.get("https://query.wikidata.org/sparql", params={"query": query, "format": "json"},
                            headers=HEADERS, timeout=90)
    response.raise_for_status()
    return response.json()["results"]["bindings"]


def ratio_of(label: str) -> float | None:
    try:
        a, b = (float(x) for x in label.split(":"))
        return a / b
    except ValueError:
        return None


def main() -> None:
    codes = [line.split("\t")[0] for line in CODES.read_text().splitlines() if line.strip()]
    files: dict[str, set[str]] = collections.defaultdict(set)
    for row in sparql("SELECT ?iso ?img WHERE { ?c wdt:P297 ?iso; wdt:P41 ?img. }"):
        files[row["iso"]["value"]].add(urllib.parse.unquote(row["img"]["value"].rsplit("/", 1)[1]))
    ratios: dict[str, list[float]] = collections.defaultdict(list)
    for row in sparql('SELECT ?iso ?rl WHERE { ?c wdt:P297 ?iso; wdt:P163 ?f. ?f wdt:P2061 ?r. '
                      '?r rdfs:label ?rl. FILTER(LANG(?rl) = "en") }'):
        if (r := ratio_of(row["rl"]["value"])) is not None:
            ratios[row["iso"]["value"]].append(r)

    chosen: dict[str, str] = {}
    for iso in codes:
        if iso in OVERRIDES:
            chosen[iso] = OVERRIDES[iso]
            continue
        own = sorted(files[iso] - PARENT_FLAGS) or sorted(files[iso])
        if not own:
            print(f"{iso}: Wikidata gives no flag; left without one")
            continue
        if len(own) > 1:
            print(f"{iso}: several flags {own}; took the first")
        chosen[iso] = own[0]

    info = {}
    titles = sorted(set(chosen.values()))
    for i in range(0, len(titles), 50):
        response = requests.get("https://commons.wikimedia.org/w/api.php", params={
            "action": "query", "prop": "imageinfo", "format": "json",
            "iiprop": "sha1|size|timestamp|extmetadata", "iiextmetadatafilter": "LicenseShortName|Artist",
            "titles": "|".join("File:" + t for t in titles[i:i + 50]),
        }, headers=HEADERS, timeout=60)
        response.raise_for_status()
        query = response.json()["query"]
        back = {n["to"]: n["from"] for n in query.get("normalized", [])}
        for page in query["pages"].values():
            title = back.get(page["title"], page["title"]).removeprefix("File:")
            info[title] = page["imageinfo"][0]
        time.sleep(1)

    lines = ["iso\tfile\tsha1\ttimestamp\twidth\theight\tlicence\tartist"]
    for iso, title in chosen.items():
        ii = info[title]
        meta = ii.get("extmetadata", {})
        artist = " ".join(meta.get("Artist", {}).get("value", "").split())
        artist = re.sub(r"<[^>]+>", "", artist).replace("\t", " ")
        lines.append("\t".join([iso, title, ii["sha1"], ii["timestamp"], str(ii["width"]), str(ii["height"]),
                                meta.get("LicenseShortName", {}).get("value", ""), artist]))
        r = ii["width"] / ii["height"]
        if ratios[iso] and not any(abs(r - w) / r < 0.02 or abs(r - 1 / w) / r < 0.02 for w in ratios[iso]):
            print(f"{iso}: {title} is {r:.4f}, Wikidata's ratio {ratios[iso]}; check the Wikipedia article")
    OUT.write_text("\n".join(lines) + "\n")
    print(f"{len(chosen)} flags recorded in {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
