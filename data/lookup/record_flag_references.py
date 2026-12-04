"""Record the licences and hashes of the downloaded Commons reference thumbnails.

These images are used only to check the Compose designs and are never packaged.
The thumbnail files live in ignored raw/flags/reference/.
"""
from __future__ import annotations

import hashlib
from pathlib import Path
import time

import requests

HERE = Path(__file__).resolve().parent
RAW = HERE / "raw/flags/reference"
OUT = HERE / "flags_reference_sources.tsv"
HEADERS = {"User-Agent": "ArmyKnifeDataBuild/1.0 (build script)"}


def main() -> None:
    files = sorted(RAW.glob("*.svg.png"))
    assert len(files) >= 40, "Download the Commons reference thumbnails first"
    records = []
    for start in range(0, len(files), 18):
        group = files[start:start + 18]
        names = [path.name.removesuffix(".png").replace("_", " ") for path in group]
        response = requests.get(
            "https://commons.wikimedia.org/w/api.php",
            params={"action": "query", "prop": "imageinfo", "iiprop": "sha1|extmetadata",
                    "titles": "|".join("File:" + name for name in names), "format": "json"},
            headers=HEADERS, timeout=30,
        )
        response.raise_for_status()
        by_name = {item["title"].removeprefix("File:"): item["imageinfo"][0]
                   for item in response.json()["query"]["pages"].values()}
        for path, name in zip(group, names):
            info = by_name[name]
            records.append((name, info["sha1"],
                            info["extmetadata"]["LicenseShortName"]["value"],
                            hashlib.sha256(path.read_bytes()).hexdigest()))
        time.sleep(1)
    OUT.write_text("file\toriginal_sha1\tlicence\tthumbnail_sha256\n" +
                   "\n".join("\t".join(row) for row in records) + "\n", encoding="utf-8")
    print(f"Wrote {OUT} ({len(records)} files)")


if __name__ == "__main__":
    main()
