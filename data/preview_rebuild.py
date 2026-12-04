#!/usr/bin/env python3
"""Show what an upstream Wikipedia change would change in a shipped asset, without touching the app.

    python3 -I data/preview_rebuild.py plates|enumbers [--work DIR] [--full]

Run it when check_sources.py reports CHANGED or ADVISORY for a `wiki-*` source. It runs the real builder twice on
identical inputs: once with every Wikipedia page at the revision pinned in data/sources.tsv, once with every page at
its latest revision. Everything else (KBA, DVLA, INSEE, ISTAT for plates; the EU regulation for E numbers) is the same
in both runs, so the diff shows only what the Wikipedia edits do. The shipped asset is never written.

Downloads are cached by revision ID under --work (default data/lookup/raw/preview/, git-ignored), so a second run
needs no network except for resolving the latest revision.

Limits: for `plates` the non-Wikipedia inputs are empty stand-ins, so rows that come from the KBA list, the DVLA list,
INSEE or ISTAT are absent from both outputs; the diff covers the countries built from Wikipedia plus the German origins.
The post-build steps in data/lookup/README.md (coordinates, areas) are not run.
"""

import argparse
import ast
import contextlib
import csv
import email.utils
import datetime
import difflib
import importlib.util
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOOKUP = ROOT / "data/lookup"
UA = {"User-Agent": "ArmyKnifeDataBuild/1.0 (build script)"}

spec = importlib.util.spec_from_file_location("check_sources", ROOT / "data/check_sources.py")
cs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cs)


def rows():
    with cs.SOURCES.open(encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f, delimiter="\t"))


def wiki_pins(builder):
    """(host, title) -> pinned revision for every wikipedia-rev source built by this builder."""
    pins = {}
    for row in rows():
        if row["check"] == "wikipedia-rev" and builder in row["build"]:
            for host, title, rev in cs.wiki_items(row):
                pins[(host, title)] = rev
    return pins


def latest_revisions(pins):
    latest = {}
    by_host = {}
    for host, title in pins:
        by_host.setdefault(host, []).append(title)
    for host, titles in by_host.items():
        for offset in range(0, len(titles), 25):
            batch = titles[offset:offset + 25]
            result = cs.api(host, {"action": "query", "prop": "revisions", "rvprop": "ids",
                                   "titles": "|".join(batch), "redirects": 1})["query"]
            aliases = {p["from"]: p["to"] for kind in ("normalized", "redirects") for p in result.get(kind, [])}
            ids = {p["title"]: str(p["revisions"][0]["revid"]) for p in result["pages"] if p.get("revisions")}
            for title in batch:
                target = aliases.get(title, title)
                target = aliases.get(target, target)
                if target not in ids:
                    raise SystemExit(f"{host}: {title} has no revision")
                latest[(host, title)] = ids[target]
    return latest


def revision_text(work, host, revid):
    """Wikitext of one revision, cached by revision ID as MediaWiki's own answer."""
    path = work / "revisions" / host / f"{revid}.json"
    if not path.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        url = f"https://{host}/w/api.php?" + urllib.parse.urlencode({
            "action": "query", "prop": "revisions", "revids": revid, "rvprop": "content|ids|timestamp",
            "rvslots": "main", "format": "json", "formatversion": 2})
        for attempt in range(6):
            try:
                with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as response:
                    data = response.read()
                break
            except urllib.error.HTTPError as exc:
                if exc.code != 429 or attempt == 5:
                    raise
                time.sleep(min(int(exc.headers.get("Retry-After") or 30), 120) + 5)
        json.loads(data)
        path.write_bytes(data)
        time.sleep(3)
    return json.loads(path.read_text(encoding="utf-8"))


def page_json(answer, host, title):
    page = answer["query"]["pages"][0]
    rev = page["revisions"][0]
    return {"title": title, "lang": host.split(".")[0], "revid": rev["revid"], "timestamp": rev["timestamp"],
            "text": rev["slots"]["main"]["content"]}


def page_content(work, host, revid):
    return revision_text(work, host, revid)["query"]["pages"][0]["revisions"][0]["slots"]["main"]["content"]


def single_page(revs, title=None):
    (host, found), revid = next((k, v) for k, v in revs.items() if title in (None, k[1]))
    return host, found, revid


def prepare_letterfreq(folder, revs, work):
    folder.mkdir(parents=True)
    host, _, revid = single_page(revs)
    (folder / "letterfreq.wiki").write_text(page_content(work, host, revid), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_letterfreq.py"), str(folder / "letterfreq.wiki"), str(folder / "out.tsv")],
            folder / "out.tsv")


def prepare_iban(folder, revs, work):
    folder.mkdir(parents=True)
    host, _, revid = single_page(revs)
    (folder / "iban.json").write_text(json.dumps(revision_text(work, host, revid)), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_iban.py"), str(folder / "iban.json"), str(folder / "out.tsv")], folder / "out.tsv")


def prepare_alphabets(folder, revs, work):
    folder.mkdir(parents=True)
    source = (LOOKUP / "build_alphabet_ipa.py").read_text(encoding="utf-8")
    for page in sorted(set(re.findall(r"\(\s*'([A-Za-z_]+)',\s*lambda", source))):
        host, _, revid = single_page(revs, page.replace("_", " "))
        (folder / f"{page}.json").write_text(json.dumps(revision_text(work, host, revid)), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_alphabet_ipa.py"), "build", str(folder), str(folder / "out.tsv")], folder / "out.tsv")


def prepare_ship_ids(folder, revs, work):
    folder.mkdir(parents=True)
    for code in ("MID", "ITU", "ENI"):
        host, title = plate_pages()[code]
        _, _, revid = single_page(revs, title)
        (folder / f"{code}.json").write_text(json.dumps(page_json(revision_text(work, host, revid), host, title), ensure_ascii=False), encoding="utf-8")
    (folder / "names.tsv").write_text(run(["java", str(LOOKUP / "CountryNames.java")], folder), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_ship_ids.py"), str(folder), str(folder / "names.tsv"), str(folder / "out.tsv")], folder / "out.tsv")


def prepare_elements(folder, revs, work):
    """PubChem's table is fetched once per day and shared by both builds. If PubChem has changed what the build reads since the
    asset was made, the pinned build differs from the shipped file and --apply refuses."""
    folder.mkdir(parents=True)
    cache = work / f"pubchem-{datetime.date.today().isoformat()}.csv"
    if not cache.exists():
        data, _ = cs.request("https://pubchem.ncbi.nlm.nih.gov/rest/pug/periodictable/CSV", limit=2_000_000)
        cache.write_bytes(data)
    (folder / "pubchem.csv").write_bytes(cache.read_bytes())
    host, _, revid = single_page(revs)
    (folder / "elements.wiki").write_text(page_content(work, host, revid), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_elements.py"), str(folder / "pubchem.csv"), str(folder / "elements.wiki"),
             str(folder / "out.tsv")], folder / "out.tsv")


def bulk_revisions(work, host, revids):
    """Wikitext of many revisions, 50 a request, cached per revision ID in the same shape revision_text() uses."""
    texts = {}
    missing = []
    for revid in revids:
        path = work / "revisions" / host / f"{revid}.json"
        if path.exists():
            texts[revid] = json.loads(path.read_text(encoding="utf-8"))["query"]["pages"][0]["revisions"][0]["slots"]["main"]["content"]
        else:
            missing.append(revid)
    for offset in range(0, len(missing), 50):
        batch = missing[offset:offset + 50]
        answer = cs.api(host, {"action": "query", "prop": "revisions", "revids": "|".join(map(str, batch)),
                               "rvprop": "content|ids|timestamp", "rvslots": "main"})
        for page in answer["query"]["pages"]:
            for rev in page["revisions"]:
                path = work / "revisions" / host / f"{rev['revid']}.json"
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(json.dumps({"query": {"pages": [{"title": page["title"], "revisions": [rev]}]}}, ensure_ascii=False), encoding="utf-8")
                texts[str(rev["revid"])] = rev["slots"]["main"]["content"]
                texts[rev["revid"]] = texts[str(rev["revid"])]
    return texts


def new_unicode_pages(host):
    """Pages 'Unicodeblock …' that use the table template now, as fetch_unicode_de.py finds them."""
    titles, cont = [], {}
    while True:
        d = cs.api(host, {"action": "query", "list": "embeddedin", "eititle": "Vorlage:Unicodetabelle/Zeile",
                          "einamespace": 0, "eilimit": 500, **cont})
        titles += [p["title"] for p in d["query"]["embeddedin"] if p["title"].startswith("Unicodeblock ")]
        if "continue" not in d:
            return titles
        cont = d["continue"]


def prepare_unicode(folder, revs, work):
    """German names from the Unicodeblock pages at their pinned or latest revisions; the Unicode, CLDR and WHATWG files are the
    versions recorded in sources.tsv (all fetched once and shared)."""
    folder.mkdir(parents=True)
    host = "de.wikipedia.org"
    by_title = {title: str(revid) for (_, title), revid in revs.items()}
    texts = bulk_revisions(work, host, list(by_title.values()))
    pages = {title: texts[revid] for title, revid in by_title.items()}
    if folder.name == "latest":
        extra = [t for t in new_unicode_pages(host) if t not in pages]
        for offset in range(0, len(extra), 50):
            answer = cs.api(host, {"action": "query", "prop": "revisions", "titles": "|".join(extra[offset:offset + 50]),
                                   "rvprop": "content|ids", "rvslots": "main"})
            for page in answer["query"]["pages"]:
                pages[page["title"]] = page["revisions"][0]["slots"]["main"]["content"]
        if extra:
            print(f"  {len(extra)} new Unicodeblock pages in the latest build: {', '.join(extra[:5])}")
    (folder / "wp_de.json").write_text(json.dumps(pages, ensure_ascii=False, sort_keys=True), encoding="utf-8")
    versions = {r["id"]: r["used"] for r in rows()}
    ucd = f"https://www.unicode.org/Public/{versions['unicode-ucd']}/ucd/"
    cldr = f"https://raw.githubusercontent.com/unicode-org/cldr/{versions['cldr-annotations']}/common/annotations/"
    for name, url in (("UnicodeData.txt", ucd + "UnicodeData.txt"), ("NameAliases.txt", ucd + "NameAliases.txt"), ("Blocks.txt", ucd + "Blocks.txt"),
                      ("ann_en.xml", cldr + "en.xml"), ("ann_de.xml", cldr + "de.xml"),
                      ("entities.json", "https://html.spec.whatwg.org/entities.json")):
        (folder / name).write_bytes(download(work, f"{versions['unicode-ucd'] if 'Data' in name or 'Alias' in name or 'Blocks' in name else 'other'}-{name}", url).read_bytes())
    return ([sys.executable, "-I", str(LOOKUP / "build_unicode.py"), str(folder), str(folder / "out.tsv"), str(folder / "blocks.tsv")],
            folder / "out.tsv")


def prepare_un(folder, revs, work):
    """UN numbers with their hazard numbers: German Wikipedia's list and English Wikipedia's lists at their pinned or latest
    revisions, and the repo's hazard.tsv (the ADR list) as it stands."""
    folder.mkdir(parents=True)
    for (host, title), revid in revs.items():
        name = "de.wiki" if host.startswith("de.") else f"en_{title.split()[-3]}.wiki"
        (folder / name).write_text(page_content(work, host, revid), encoding="utf-8")
    hazard = ROOT / "app/src/main/assets/lookup/hazard.tsv"
    return ([sys.executable, "-I", str(LOOKUP / "build_un.py"), str(folder), str(hazard), str(folder / "out.tsv")], folder / "out.tsv")


def prepare_ghs(folder, revs, work):
    """Hazard and precautionary statements: the newest consolidated CLP regulation (both builds share it: its version was never
    recorded for the shipped file) and German Wikipedia's "H- und P-Sätze" at its pinned or latest revision."""
    folder.mkdir(parents=True)
    regulation = eu_regulation(work, cs.eurlex_latest("02008R1272"))
    host, _, revid = single_page(revs)
    (folder / "hp.wiki").write_text(page_content(work, host, revid), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_ghs.py"), str(regulation["en"]), str(regulation["de"]),
             str(folder / "hp.wiki"), str(folder / "out.tsv")], folder / "out.tsv")


def prepare_scripts(folder, revs, work):
    """Romanisation tables (Hepburn, Revised Romanization of Korean, Georgian, Armenian) from the pinned or the latest revisions."""
    folder.mkdir(parents=True)
    (folder / "revisions.json").write_text(json.dumps({title: revid for (_, title), revid in revs.items()}), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_scripts.py"), str(folder / "out.kt"), str(folder / "revisions.json")], folder / "out.kt")


def main_tablediff(args):
    """For a hand-transcribed source: the table rows that differ between the pinned and the latest revision of its page,
    with a mark where the row mentions something the app's file also names (the transcription's words)."""
    row = next((r for r in rows() if r["id"] == args.target), None)
    if row is None or row["check"] != "wikipedia-rev":
        raise SystemExit(f"{args.target}: not a wikipedia-rev source")
    (host, title, pinned), = cs.wiki_items(row)
    latest = latest_revisions({(host, title): pinned})[(host, title)]
    spec = importlib.util.spec_from_file_location("wikitable", LOOKUP / "wikitable.py")
    wikitable = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(wikitable)
    args.work.mkdir(parents=True, exist_ok=True)

    def flat(revid):
        lines = []
        for number, (header, table) in enumerate(wikitable.tables(page_content(args.work, host, revid))):
            lines += [f"T{number} | " + " | ".join(cells) if isinstance(cells, list) else f"T{number} | {cells}" for cells in table]
        return lines

    old, new = flat(pinned), flat(latest)
    app = ROOT / row["assets"].split(",")[0].strip()
    app_text = app.read_text(encoding="utf-8").lower() if app.exists() else ""
    print(f"{title}: {pinned} -> {latest}  https://{host}/w/index.php?diff={latest}&oldid={pinned}")
    diff = [l for l in difflib.unified_diff(old, new, "pinned", "latest", lineterm="", n=0) if l[:1] in "+-" and l[:3] not in ("+++", "---")]
    print(f"{len(old)} table rows pinned, {len(new)} latest; {len(diff)} changed lines")
    for line in diff[:60]:
        cells = [c.strip() for c in line[1:].split("|")[1:3] if c.strip()]
        mark = "  <- in the app" if any(c.lower() in app_text for c in cells if len(c) > 1) else ""
        print(f"  {line[:170]}{mark}")
    if args.apply:
        if diff:
            raise SystemExit("table rows changed: transcribe what concerns the app by hand, then move the pin; not moving it")
        print(f"no table row changed: moved {move_pins({(host, title): (pinned, latest)}, 'preview_rebuild.py tablediff')} pin in data/sources.tsv")
        return 0
    return 1 if diff else 0


# Credit texts in the app that name the date of a source, filled in by --apply so that they cannot go stale:
# (strings file, string name, pattern whose group 1 is kept, language, date from: a page title or the CELEX of a source row)
STRINGS = ROOT / "app/src/main/res"
CREDITS = {
    "enumbers": [
        (STRINGS / "values-de/strings.xml", "enumbers_source", r"(Version vom )\d{2}\.\d{2}\.\d{4}", "de", ("page", "Liste der Lebensmittelzusatzstoffe")),
        (STRINGS / "values/strings.xml", "enumbers_source", r"(revision of )\d{1,2} \w{3} \d{4}", "en", ("page", "Liste der Lebensmittelzusatzstoffe")),
        (STRINGS / "values-de/strings.xml", "enumbers_source", r"(konsolidierte Fassung vom )\d{2}\.\d{2}\.\d{4}", "de", ("celex", "eu-additives")),
        (STRINGS / "values/strings.xml", "enumbers_source", r"(consolidated version of )\d{1,2} \w{3} \d{4}", "en", ("celex", "eu-additives")),
    ],
    "isbn": [
        (STRINGS / "values-de/strings.xml", "isbn_source", r"(Internationale ISBN-Agentur, )\d{1,2}\.\d{1,2}\.\d{4}", "de-short", ("date", "isbn")),
        (STRINGS / "values/strings.xml", "isbn_source", r"(International ISBN Agency, )\d{1,2} \w{3} \d{4}", "en", ("date", "isbn")),
    ],
    "banks": [
        (STRINGS / "values-de/strings.xml", "banks_source", r"(gültig bis )\d{1,2}\.\d{1,2}\.\d{4}", "de-short", ("date", "blz_end")),
        (STRINGS / "values/strings.xml", "banks_source", r"(valid to )\d{1,2} \w{3} \d{4}", "en", ("date", "blz_end")),
        (STRINGS / "values-de/strings.xml", "banks_source", r"(OeNB, )\d{1,2}\.\d{1,2}\.\d{4}", "de-short", ("date", "oenb")),
        (STRINGS / "values/strings.xml", "banks_source", r"(OeNB, )\d{1,2} \w{3} \d{4}", "en", ("date", "oenb")),
        (STRINGS / "values-de/strings.xml", "banks_source", r"(SIX Bank Master, )\d{1,2}\.\d{1,2}\.\d{4}", "de-short", ("date", "six")),
        (STRINGS / "values/strings.xml", "banks_source", r"(SIX Bank Master, )\d{1,2} \w{3} \d{4}", "en", ("date", "six")),
    ],
}
MONTHS = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split()


def format_date(day, language):
    if language == "de-short":
        return f"{day.day}.{day.month}.{day.year}"
    return f"{day.day:02d}.{day.month:02d}.{day.year}" if language == "de" else f"{day.day} {MONTHS[day.month - 1]} {day.year}"


def update_credits(recipe, work, revs):
    """Write the dates of the revisions just built into the credit texts; stop if a text no longer has its place for one."""
    sources = {r["id"]: r for r in rows()}
    changed_files = []
    for path, name, pattern, language, (kind, ref) in CREDITS.get(recipe, []):
        if kind == "page":
            (host, title), revid = next((k, v) for k, v in revs.items() if k[1] == ref)
            stamp = revision_text(work, host, revid)["query"]["pages"][0]["revisions"][0]["timestamp"]
            day = datetime.date.fromisoformat(stamp[:10])
        elif kind == "date":
            day = DATES[ref]
        else:
            day = datetime.datetime.strptime(sources[ref]["used"][-8:], "%Y%m%d").date()
        text = path.read_text(encoding="utf-8")
        start = text.index(f'<string name="{name}">')
        end = text.index("</string>", start)
        new, count = re.subn(pattern, lambda m: m.group(1) + format_date(day, language), text[start:end])
        if count != 1:
            raise SystemExit(f"{path.relative_to(ROOT)}: string {name} has no single place for '{pattern}'; update the credit text by hand")
        if new != text[start:end]:
            path.write_text(text[:start] + new + text[end:], encoding="utf-8")
            changed_files.append(f"{path.relative_to(ROOT)} ({format_date(day, language)})")
    return changed_files


def run(cmd, cwd):
    # a preview builds from inputs that are not the shipped data's: builders must not record them as provenance
    result = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True, env={**os.environ, "ARMYKNIFE_NO_RECORD": "1"})
    if result.returncode:
        raise SystemExit(f"{' '.join(map(str, cmd))} failed:\n{result.stderr[-1500:]}")
    return result.stdout


def plate_pages():
    """Page code (DE, MK, ...) -> (host, title) as wiki_fetch.py defines it, read without running that script."""
    tree = ast.parse((LOOKUP / "wiki_fetch.py").read_text(encoding="utf-8"))
    for node in tree.body:
        if isinstance(node, ast.Assign) and getattr(node.targets[0], "id", "") == "PAGES":
            return {code: (f"{lang}.wikipedia.org", title) for code, (lang, title) in ast.literal_eval(node.value).items()}
    raise SystemExit("PAGES not found in wiki_fetch.py")


def prepare_plates(folder, revs, work):
    pins = wiki_pins("build_plates.py")
    (folder / "wiki").mkdir(parents=True)
    (folder / "dl").mkdir()
    for code, (host, title) in plate_pages().items():
        if (host, title) not in revs:
            continue
        answer = revision_text(work, host, revs[(host, title)])
        (folder / "wiki" / f"{code}.json").write_text(json.dumps(page_json(answer, host, title), ensure_ascii=False), encoding="utf-8")
    (folder / "de_kba.tsv").write_text("")
    (folder / "uk.tsv").write_text("")
    (folder / "dl/fr_reg.json").write_text("[]")
    (folder / "dl/fr_dep.json").write_text("[]")
    (folder / "dl/it_comuni.csv").write_text("header\n")
    (folder / "dl/iso3.tsv").write_text(run(["java", str(LOOKUP / "CountryNames.java"), "iso3"], folder))
    return [sys.executable, "-I", str(LOOKUP / "build_plates.py"), str(folder), str(folder / "out.tsv")], folder / "out.tsv"


def eu_regulation(work, celex):
    """The consolidated regulation as XHTML (English and German), found by CELEX as build_ghs.py describes."""
    files = {}
    for lang, uri in (("en", "ENG"), ("de", "DEU")):
        path = work / "eu" / f"{celex}.{lang}.html"
        if not path.exists():
            query = ('PREFIX cdm: <http://publications.europa.eu/ontology/cdm#> SELECT ?m WHERE { ?w cdm:resource_legal_id_celex '
                     f'"{celex}"^^<http://www.w3.org/2001/XMLSchema#string> . ?e cdm:expression_belongs_to_work ?w ; '
                     f'cdm:expression_uses_language <http://publications.europa.eu/resource/authority/language/{uri}> . '
                     '?m cdm:manifestation_manifests_expression ?e ; cdm:manifestation_type ?t . '
                     'FILTER(CONTAINS(STR(?t),"xhtml")) }')
            data, _ = cs.request("https://publications.europa.eu/webapi/rdf/sparql?" + urllib.parse.urlencode(
                {"query": query}), headers={"Accept": "application/sparql-results+json"}, limit=1_000_000)
            found = json.loads(data)["results"]["bindings"]
            if not found:
                raise SystemExit(f"no xhtml manifestation for {celex} in {lang}")
            body, _ = cs.request(found[0]["m"]["value"] + "/DOC_1", limit=40_000_000)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(body)
        files[lang] = path
    return files


def prepare_enumbers(folder, revs, work):
    # the pinned build uses the consolidated version recorded in sources.tsv, the latest build the newest one
    celex = next(r["used"] for r in rows() if r["id"] == "eu-additives")
    if folder.name == "latest":
        celex = cs.eurlex_latest(celex.split("-")[0])
    regulation = eu_regulation(work, celex)
    folder.mkdir(parents=True, exist_ok=True)
    names = {"Liste der Lebensmittelzusatzstoffe": "additives.json", "E number": "enumber.json"}
    for (host, title), revid in revs.items():
        (folder / names[title]).write_text(json.dumps(revision_text(work, host, revid)), encoding="utf-8")
    return ([sys.executable, "-I", str(LOOKUP / "build_enumbers.py"), str(regulation["de"]), str(regulation["en"]),
             str(folder / "additives.json"), str(folder / "enumber.json"), str(folder / "out.tsv")], folder / "out.tsv")


# builder, preparation, and the shipped asset when the pinned build reproduces it byte for byte (None: use the recipe's own merge)
RECIPES = {
    "plates": ("build_plates.py", prepare_plates, None),
    "enumbers": ("build_enumbers.py", prepare_enumbers, ROOT / "app/src/main/assets/lookup/enumbers.tsv"),
    "letterfreq": ("build_letterfreq.py", prepare_letterfreq, ROOT / "app/src/main/assets/lookup/letterfreq.tsv"),
    "iban": ("build_iban.py", prepare_iban, ROOT / "app/src/main/assets/lookup/iban_formats.tsv"),
    "alphabets": ("build_alphabet_ipa.py", prepare_alphabets, ROOT / "app/src/main/assets/lookup/alphabet_ipa.tsv"),
    "unicodede": ("fetch_unicode_de.py", prepare_unicode, ROOT / "app/src/main/assets/lookup/unicode.tsv"),
    "un": ("build_un.py", prepare_un, ROOT / "app/src/main/assets/lookup/un.tsv"),
    "ghs": ("build_ghs.py", prepare_ghs, ROOT / "app/src/main/assets/lookup/ghs.tsv"),
    "scripts": ("build_scripts.py", prepare_scripts, ROOT / "app/src/main/java/de/akzepabel/armyknife/tools/lookup/ScriptRomanizationData.kt"),
    "elements": ("build_elements.py", prepare_elements, ROOT / "app/src/main/assets/lookup/elements.tsv"),
    "shipids": ("build_ship_ids.py", prepare_ship_ids, ROOT / "app/src/main/assets/lookup/ship_ids.tsv"),
}


# --- recipes without pinned inputs: a fresh download is built into a temp folder and compared with the shipped asset ---

INPUTS = []   # (source id, downloaded file) of the last fresh build: recorded as provenance by --apply
DATES = {}    # credit-text dates found while preparing a fresh build


def download(work, name, url, headers=None, limit=60_000_000):
    """A file cached under work/downloads/<date>/ so that one run (and a rerun the same day) uses the same bytes."""
    path = work / "downloads" / datetime.date.today().isoformat() / name
    if not path.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        data, _ = cs.request(url, headers=headers, limit=limit)
        path.write_bytes(data)
    return path


def fresh_isbn(folder, work):
    folder.mkdir(parents=True)
    source = download(work, "RangeMessage.xml", "https://www.isbn-international.org/export_rangemessage.xml")
    INPUTS.append(("isbn-range", source))
    stamp = re.search(rb"<MessageDate>([^<]+)</MessageDate>", source.read_bytes())
    DATES["isbn"] = email.utils.parsedate_to_datetime(stamp[1].decode()).date()
    return [sys.executable, "-I", str(LOOKUP / "build_isbn.py"), str(source), str(folder / "out.tsv")], folder / "out.tsv"


def fresh_banks(folder, work):
    folder.mkdir(parents=True)
    page = next(r["url"] for r in rows() if r["id"] == "bundesbank-banks")
    main_page, _ = cs.request(page, limit=5_000_000)
    link = re.search(r'href="([^"]*/download-bankleitzahlen[^"]*)"', main_page.decode("utf-8", "replace"))
    if not link:
        raise SystemExit("the Bundesbank page no longer links its download page")
    listing, _ = cs.request(urllib.parse.urljoin(page, link[1]), limit=5_000_000)
    # "neu" holds the data of the next period (valid from the first Monday after the quarter's first Saturday); "aktuell" the current one.
    # A refresh wants the file that will be valid next, so "neu" is preferred.
    listing_text = listing.decode("utf-8", "replace")
    csv_link = re.search(r'href="([^"]*blz-neu-csv-data\.csv)"', listing_text) or re.search(r'href="([^"]*blz-aktuell-csv-data\.csv)"', listing_text)
    if not csv_link:
        raise SystemExit("neither blz-neu-csv-data.csv nor blz-aktuell-csv-data.csv found on the Bundesbank download page")
    print(f"Bundesbank file: {csv_link[1].rsplit('/', 1)[-1]}")
    period = re.search(r"bis (\d{1,2})\. (\w+) (\d{4}) gültigen Daten", cs.page_text(main_page, {}))
    german = ["Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember"]
    if period:
        DATES["blz_end"] = datetime.date(int(period[3]), german.index(period[2]) + 1, int(period[1]))
        DATES["blz_end_text"] = f"{period[1]}. {period[2]} {period[3]}"
    blz = download(work, "blz.csv", urllib.parse.urljoin(page, csv_link[1]))
    oenb = download(work, "oenb.csv", next(r["url"] for r in rows() if r["id"] == "oenb-banks"))
    six = download(work, "six.csv", next(r["url"] for r in rows() if r["id"] == "six-banks"))
    INPUTS.extend([("oenb-banks", oenb), ("six-banks", six)])
    DATES["oenb"] = datetime.date.today()  # refreshed daily, no date in the file: the day of the download
    header = six.read_text(encoding="utf-8", errors="replace").splitlines()[0]
    DATES["six"] = datetime.datetime.strptime(header.split(";")[-1][:8], "%Y%m%d").date()  # the header's last field: YYYYMMDDhhmmss…
    return ([sys.executable, "-I", str(LOOKUP / "build_banks.py"), str(blz), str(oenb), str(six), str(folder / "out.tsv")],
            folder / "out.tsv")


def fresh_calling_codes(folder, work):
    folder.mkdir(parents=True)
    source = download(work, "PhoneNumberMetadata.xml", "https://raw.githubusercontent.com/google/libphonenumber/master/resources/PhoneNumberMetadata.xml")
    return [sys.executable, "-I", str(LOOKUP / "build_calling_codes.py"), str(source), str(folder / "out.tsv")], folder / "out.tsv"


def fresh_emergency(folder, work):
    """Fresh libphonenumber short-number data with the Wikipedia list at its pinned revision."""
    (folder / "wiki").mkdir(parents=True)
    (folder / "dl").mkdir()
    (host, title), revid = next(iter(wiki_pins("build_emergency.py").items()))
    (folder / "wiki/EMERGENCY.json").write_text(json.dumps(revision_text(work, host, revid)), encoding="utf-8")
    (folder / "dl/ShortNumberMetadata.xml").write_bytes(download(work, "ShortNumberMetadata.xml",
        "https://raw.githubusercontent.com/google/libphonenumber/master/resources/ShortNumberMetadata.xml").read_bytes())
    (folder / "dl/country_names.tsv").write_text(run(["java", str(LOOKUP / "CountryNames.java")], folder), encoding="utf-8")
    return [sys.executable, "-I", str(LOOKUP / "build_emergency.py"), str(folder), str(folder / "out.tsv")], folder / "out.tsv"


def fresh_hazard(folder, work):
    """The orange plates' hazard numbers from the ADR's part 5 (ASTRA's Swiss German translation of Band II)."""
    folder.mkdir(parents=True)
    url = next(r["url"] for r in rows() if r["id"] == "adr-hazard")
    pdf = download(work, "adr-band-2.pdf", url, limit=100_000_000)
    INPUTS.append(("adr-hazard", pdf))
    run(["pdftotext", "-layout", str(pdf), str(folder / "adr.txt")], folder)
    return [sys.executable, "-I", str(LOOKUP / "build_hazard.py"), str(folder / "adr.txt"), str(folder / "out.tsv")], folder / "out.tsv"


FRESH = {
    "isbn": ("build_isbn.py", fresh_isbn, ROOT / "app/src/main/assets/lookup/isbn_ranges.tsv"),
    "banks": ("build_banks.py", fresh_banks, ROOT / "app/src/main/assets/lookup/banks.tsv"),
    "hazard": ("build_hazard.py", fresh_hazard, ROOT / "app/src/main/assets/lookup/hazard.tsv"),
    "callingcodes": ("build_calling_codes.py", fresh_calling_codes, ROOT / "app/src/main/assets/lookup/calling_codes.tsv"),
    "emergency": ("build_emergency.py", fresh_emergency, ROOT / "app/src/main/assets/lookup/emergency.tsv"),
}


def main_fresh(args):
    builder, prepare, asset = FRESH[args.recipe]
    args.work.mkdir(parents=True, exist_ok=True)
    if args.refetch:
        shutil.rmtree(args.work / "downloads" / datetime.date.today().isoformat(), ignore_errors=True)
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp) / "latest"
        cmd, out = prepare(folder, args.work)
        run(cmd, folder)
        built = out.read_text(encoding="utf-8").splitlines()
    if args.apply:
        # the rebuilt file, the fingerprints of the inputs it came from, and the dates in the credit texts
        shipped_before = asset.read_text(encoding="utf-8").splitlines()
        if built != shipped_before:
            asset.write_text("\n".join(built) + "\n", encoding="utf-8")
        for source_id, path in INPUTS:
            print(f"provenance: {source_id} {cs.record_build_input(source_id, str(path))[:12]}…")
        if args.recipe == "banks" and "blz_end_text" in DATES:
            state = json.loads(cs.STATE.read_text(encoding="utf-8"))
            state["bundesbank-banks"] = DATES["blz_end_text"]
            cs.STATE.write_text(json.dumps(state, indent=2, ensure_ascii=False, sort_keys=True) + "\n", encoding="utf-8")
            print(f"provenance: bundesbank-banks {DATES['blz_end_text']}")
        for note in update_credits(args.recipe, args.work, {}):
            print(f"credit text updated: {note}")
        print(f"wrote {asset.relative_to(ROOT)}: {len(built)} rows ({'changed' if built != shipped_before else 'unchanged'})")
        return 0
    shipped = asset.read_text(encoding="utf-8").splitlines()
    diff = list(difflib.unified_diff(shipped, built, "shipped asset", "fresh build", lineterm="", n=0))
    added = sum(l.startswith("+") and not l.startswith("+++") for l in diff)
    removed = sum(l.startswith("-") and not l.startswith("---") for l in diff)
    print(f"{builder}: {len(shipped)} rows shipped, {len(built)} from today's download; {added} lines added, {removed} removed")
    if not diff:
        print("No difference.")
        return 0
    shown = diff if args.full else diff[:60]
    print("\n".join(shown))
    if len(shown) < len(diff):
        print(f"... {len(diff) - len(shown)} more lines (--full)")
    return 1


def builder_outputs(recipe, work):
    """Run the recipe's builder on the pinned and on the latest revisions: (pins, latest, {label: output lines})."""
    builder, prepare, _ = RECIPES[recipe]
    pins = wiki_pins(builder)
    latest = latest_revisions(pins)
    work.mkdir(parents=True, exist_ok=True)
    outputs = {}
    with tempfile.TemporaryDirectory() as tmp:
        for label, revs in (("pinned", pins), ("latest", latest)):
            folder = Path(tmp) / label
            cmd, out = prepare(folder, revs, work)
            run(cmd, folder)
            outputs[label] = out.read_text(encoding="utf-8").splitlines()
    return pins, latest, outputs


def move_pins(changed, tool):
    """Point the sources.tsv rows of the rebuilt pages at the revision that was just built."""
    lines = cs.SOURCES.read_text(encoding="utf-8").split("\n")
    moved = 0
    for n, line in enumerate(lines):
        c = line.split("\t")
        if len(c) != 11 or c[8] != "wikipedia-rev":
            continue
        for (host, title), (old, new) in changed.items():
            if c[9] == f"{host}@{title}@{old}":
                c[9] = f"{host}@{title}@{new}"
                c[5] = re.sub(r"\(current at the asset's commit [^)]*\)", f"(merged by {tool})", c[5].replace(old, new))
                lines[n] = "\t".join(c)
                moved += 1
    cs.SOURCES.write_text("\n".join(lines), encoding="utf-8")
    # rows whose revisions are pinned in a credit file (check_arg "licence-text:PATH"): „Title“, Version N, ...oldid=N
    for row in rows():
        if row["check"] == "wikipedia-rev" and row["check_arg"].startswith("licence-text:"):
            path = ROOT / row["check_arg"][13:]
            text = path.read_text(encoding="utf-8")
            for (host, title), (old, new) in changed.items():
                before = f"„{title}“, Version {old}, https://{host}/w/index.php?oldid={old}"
                if before in text:
                    text = text.replace(before, f"„{title}“, Version {new}, https://{host}/w/index.php?oldid={new}")
                    moved += 1
            path.write_text(text, encoding="utf-8")
    regenerate_index()
    return moved


REGULATIONS = {"enumbers": "eu-additives", "ghs": "eu-clp"}  # recipe -> the source row holding the regulation version


def move_regulation(row_id):
    """Record the newest consolidated CELEX of the regulation as the version the data was built from."""
    lines = cs.SOURCES.read_text(encoding="utf-8").split("\n")
    for n, line in enumerate(lines):
        c = line.split("\t")
        if len(c) == 11 and c[0] == row_id:
            latest = cs.eurlex_latest(c[9] or c[5].split("-")[0])  # check_arg holds the base act's CELEX
            moved = f"{c[5]} -> {latest}" if c[5] != latest else f"already {latest}"
            c[5] = latest
            lines[n] = "\t".join(c)
    cs.SOURCES.write_text("\n".join(lines), encoding="utf-8")
    regenerate_index()
    return moved


def regenerate_index():
    """data/SOURCES.md is generated from sources.tsv; keep it in step when a pin moves."""
    buffer = io.StringIO()
    with contextlib.redirect_stdout(buffer):
        cs.markdown(rows())
    (ROOT / "data/SOURCES.md").write_text(buffer.getvalue(), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("recipe", choices=sorted(set(RECIPES) | set(FRESH) | {"tablediff"}))
    parser.add_argument("target", nargs="?", help="with tablediff: the wikipedia-rev source ID")
    parser.add_argument("--work", type=Path, default=LOOKUP / "raw/preview", help="download cache")
    parser.add_argument("--full", action="store_true", help="print the whole diff, not the first 120 lines")
    parser.add_argument("--apply", action="store_true",
                        help="write the rebuilt asset and move the pins in data/sources.tsv (only for a recipe whose pinned build reproduces the shipped asset)")
    parser.add_argument("--refetch", action="store_true", help="download again even if today's downloads are cached (upstream files can change during the day)")
    parser.add_argument("--force-asset", action="store_true",
                        help="with --apply: write even though the pinned build differs from the shipped asset, when a builder input outside "
                             "the recipe changed on purpose (the printed pinned-to-shipped difference is what gets written too)")
    args = parser.parse_args()
    if args.recipe == "tablediff":
        return main_tablediff(args)
    if args.recipe in FRESH:
        return main_fresh(args)
    builder, _, asset = RECIPES[args.recipe]
    if args.apply and asset is None:
        parser.error(f"{args.recipe} cannot be rebuilt from stored inputs; use data/lookup/merge_plates.py")
    pins, latest, outputs = builder_outputs(args.recipe, args.work)
    changed = {key: (pins[key], latest[key]) for key in pins if int(latest[key]) > int(pins[key])}
    print(f"{len(pins)} Wikipedia pages feed {builder}; {len(changed)} have a newer revision:")
    for (host, title), (old, new) in changed.items():
        print(f"  {title}: {old} -> {new}  https://{host}/w/index.php?diff={new}&oldid={old}")
    if args.apply and not args.force_asset and asset.read_text(encoding="utf-8").splitlines() != outputs["pinned"]:
        raise SystemExit(f"{asset.relative_to(ROOT)} is not what the pinned revisions build: it was changed by hand or by another step; not writing")
    diff = list(difflib.unified_diff(outputs["pinned"], outputs["latest"], "pinned revisions", "latest revisions", lineterm="", n=0))
    added = sum(l.startswith("+") and not l.startswith("+++") for l in diff)
    removed = sum(l.startswith("-") and not l.startswith("---") for l in diff)
    print(f"\n{builder}: {len(outputs['pinned'])} rows from pinned revisions, {len(outputs['latest'])} from latest; "
          f"{added} lines added, {removed} removed")
    if args.apply:
        if outputs["latest"] != asset.read_text(encoding="utf-8").splitlines():
            asset.write_text("\n".join(outputs["latest"]) + "\n", encoding="utf-8")
            print(f"\nwrote {asset.relative_to(ROOT)}", end="")
        else:
            print("\nno difference in the asset", end="")
        if changed:
            print(f"; moved {move_pins(changed, 'preview_rebuild.py')} pins in data/sources.tsv")
        if args.recipe in REGULATIONS:
            print(f"\nregulation: {move_regulation(REGULATIONS[args.recipe])}")
        for note in update_credits(args.recipe, args.work, latest):
            print(f"credit text updated: {note}")
        return 0
    if not diff:
        print("No difference: the newer revisions change nothing the builder reads.")
        return 0
    shown = diff if args.full else diff[:120]
    print("\n".join(shown))
    if len(shown) < len(diff):
        print(f"... {len(diff) - len(shown)} more lines (--full)")
    return 1


if __name__ == "__main__":
    sys.exit(main())
