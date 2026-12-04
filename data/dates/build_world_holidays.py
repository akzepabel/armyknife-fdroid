#!/usr/bin/env python3
"""Build the offline public-holiday asset. Run with pinned holidays==0.109 and python -I."""
import json
import re
import sys
import time
from datetime import date
from pathlib import Path
from urllib.request import Request, urlopen

import holidays

VERSION = "0.109"
assert holidays.__version__ == VERSION, f"Install holidays=={VERSION} (found {holidays.__version__})"
ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "data/dates/raw"
OUT = ROOT / "app/src/main/assets/dates"
COUNTRIES = ("FR", "ES", "PT", "DK", "SE", "NO", "FI", "IS", "AT", "CH", "IT", "NL", "BE", "HR")
# Spain's 2026 BOE resolution is the last year explicitly checked in holidays 0.108.
ES_LAST_REGIONAL_YEAR = 2026
SUBDIVISIONS = {
    "FR": ("6AE", "57"),
    "ES": tuple(code for code in holidays.country_holidays("ES").subdivisions if re.fullmatch(r"[A-Z0-9]{1,4}", code)),
    "AT": tuple(holidays.country_holidays("AT").subdivisions),
    "CH": tuple(code for code in holidays.country_holidays("CH").subdivisions if re.fullmatch(r"[A-Z0-9]{1,4}", code)),
}
LANGUAGE = {"FR": "fr", "ES": "es", "PT": "pt_PT", "DK": "da", "SE": "sv", "NO": "no", "FI": "fi", "IS": "is", "AT": "de", "CH": "de", "IT": "it_IT", "NL": "nl", "BE": "nl", "HR": "hr"}
last_request = 0.0

def download(url, filename):
    global last_request
    RAW.mkdir(parents=True, exist_ok=True)
    target = RAW / filename
    time.sleep(max(0, 1.0 - (time.monotonic() - last_request)))
    request = Request(url, headers={"User-Agent": "ArmyKnifeDataBuild/1.0 (build script)"})
    with urlopen(request, timeout=30) as response:
        target.write_bytes(response.read())
    last_request = time.monotonic()
    return target.read_bytes()

def calendar(country, year, subdiv=None, language=None):
    return holidays.country_holidays(country, subdiv=subdiv, years=year, observed=False,
                                     language=language or LANGUAGE[country])

def check_france(year):
    for zone, subdivs in (("metropole", (None,)), ("alsace-moselle", ("6AE", "57"))):
        url = f"https://calendrier.api.gouv.fr/jours-feries/{zone}/{year}.json"
        official = set(json.loads(download(url, f"fr_{zone}_{year}.json")))
        for subdiv in subdivs:
            ours = {day.isoformat() for day in calendar("FR", year, subdiv)}
            if official != ours:
                raise ValueError(f"France {zone} {subdiv or 'national'} {year}: only official={sorted(official - ours)}, only holidays={sorted(ours - official)}")
        print(f"Checked France {zone} {year} against {url}")

def clean(value):
    return re.sub(r"[\t\r\n]+", " ", value).strip()

def subdivision_name(country, code):
    aliases = holidays.country_holidays(country).subdivisions_aliases
    candidates = [name for name, target in aliases.items() if target == code and len(name) > len(code) and not name.isupper()]
    if not candidates:
        # The library's country source lists the name in its subdivisions tuple comment.
        source = Path(sys.modules[type(holidays.country_holidays(country)).__module__].__file__).read_text()
        match = re.search(rf'^\s*"{re.escape(code)}",?\s*#\s*([^\n.]+)', source, re.M)
        candidates = [match.group(1).strip()] if match else []
    return candidates[0] if candidates else code

def build():
    check_france(date.today().year)
    rows = []
    names = []
    for country in COUNTRIES:
        regions = (None,) + SUBDIVISIONS.get(country, ())
        for subdiv in regions:
            region = country + (f"-{subdiv}" if subdiv else "")
            if subdiv:
                names.append((region, clean(subdivision_name(country, subdiv))))
            for year in range(2025, 2036):
                if country == "ES" and subdiv and year > ES_LAST_REGIONAL_YEAR:
                    continue
                base = calendar(country, year)
                language = ("it" if country == "CH" and subdiv == "TI" else
                            "fr" if country == "CH" and subdiv in {"FR", "GE", "JU", "NE", "VD", "VS"} else
                            "ca" if country == "ES" and subdiv == "CT" else None)
                local = calendar(country, year, subdiv, language)
                english = calendar(country, year, subdiv, "en_US")
                german = calendar(country, year, subdiv, "de") if "de" in local.supported_languages else {}
                for day, title in sorted(local.items()):
                    # The library includes ordinary Sundays as public holidays for Sweden. They are
                    # statutory, but listing every Sunday makes the holiday feature unusable.
                    if country == "SE" and title in ("Söndag", "Sunday"):
                        continue
                    if country == "BE" and english.get(day) in ("Easter Sunday", "Pentecost"):
                        continue
                    if country == "FI" and english.get(day) in ("Midsummer Eve", "Christmas Eve"):
                        continue
                    scope = "national" if day in base else "regional"
                    rows.append((region, day.isoformat(), clean(title), clean(english.get(day, title)), scope, clean(german.get(day, ""))))
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "public_holidays.tsv").write_text("region\tdate\tlocal_name\ten_name\tscope\tde_name\n" +
        "\n".join("\t".join(row) for row in rows) + "\n", encoding="utf-8")
    (OUT / "holiday_subdivisions.tsv").write_text("region\tname\n" +
        "\n".join("\t".join(row) for row in names) + "\n", encoding="utf-8")
    print(f"Wrote {len(rows)} public-holiday rows and {len(names)} subdivision names")

if __name__ == "__main__":
    build()
