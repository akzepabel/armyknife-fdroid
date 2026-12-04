#!/usr/bin/env python3
"""Report upstream changes to the data shipped by Army Knife; never rebuild data."""

import argparse
import collections
import csv
import difflib
import gzip
import hashlib
import html
import json
import os
import re
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor
import urllib.error
import urllib.parse
import urllib.request
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCES = ROOT / "data/sources.tsv"
STATE = ROOT / "data/sources_state.json"
IGNORED = ROOT / "data/sources_ignored.tsv"
UA = "ArmyKnifeDataBuild/1.0 (build script)"
CATEGORIES = ("CHANGED", "ADVISORY", "UNCHANGED", "PINNED", "MANUAL", "ERROR")
last_request = {}
host_locks = collections.defaultdict(threading.Lock)  # one request at a time per host, hosts in parallel
locks_guard = threading.Lock()


def request(url, *, method="GET", limit=20_000_000, headers=None):
    host = urllib.parse.urlsplit(url).netloc
    req = urllib.request.Request(url, method=method, headers={"User-Agent": UA, **(headers or {})})
    with locks_guard:
        lock = host_locks[host]
    for attempt in range(2):
        with lock:
            wait = 1 - (time.monotonic() - last_request.get(host, 0))
            if wait > 0:
                time.sleep(wait)
            try:
                with urllib.request.urlopen(req, timeout=35) as response:
                    if method == "HEAD":
                        return b"", dict(response.headers)
                    data = response.read(limit + 1)
                    if len(data) > limit:
                        raise ValueError(f"response exceeds {limit} bytes")
                    if response.headers.get("Content-Encoding") == "gzip" or data[:2] == b"\x1f\x8b" and "json" in response.headers.get("Content-Type", ""):
                        # Some servers gzip without being asked.
                        data = gzip.decompress(data)
                    return data, dict(response.headers)
            except urllib.error.HTTPError as exc:
                if exc.code != 429 or attempt:
                    raise
                # One server-directed retry, never a polling loop.
                time.sleep(min(max(int(exc.headers.get("Retry-After", "15")), 1), 60) + 1)
            finally:
                last_request[host] = time.monotonic()


def api(host, params):
    url = f"https://{host}/w/api.php?" + urllib.parse.urlencode({**params, "format": "json", "formatversion": 2})
    data, _ = request(url, limit=8_000_000)
    result = json.loads(data)
    if "error" in result:
        raise ValueError(result["error"])
    return result


def wiki_items(row):
    arg = row["check_arg"]
    if arg.startswith("manifest:"):
        path = ROOT / arg[9:]
        items = []
        with path.open(encoding="utf-8") as f:
            for cells in csv.reader(f, delimiter="\t"):
                if not cells or cells[0].startswith("#"):
                    continue
                items.append(("de.wikibooks.org" if cells[0].startswith("wikibooks:") else "de.wikipedia.org",
                              cells[1], cells[2]))
                for match in re.finditer(r"wikibooks:([^:\t]+):(\d+)", "\t".join(cells[3:])):
                    items.append(("de.wikibooks.org", "Formelsammlung " + match[1], match[2]))
        return list(dict.fromkeys(items))
    if arg.startswith("licence-text:"):
        # Credit lines like „Unicodeblock Adlam“, Version 256630376 (de.wikipedia.org).
        text = (ROOT / arg[13:]).read_text(encoding="utf-8")
        return list(dict.fromkeys(("de.wikipedia.org", title, rev)
                                  for title, rev in re.findall(r"„([^“]+)“, Version (\d+)", text)))
    if arg.startswith("commons-tsv:"):
        # A TSV with a "page" column like "https://commons.wikimedia.org/wiki/File:X.jpg (revision 123)".
        items = []
        with (ROOT / arg[12:]).open(encoding="utf-8", newline="") as f:
            for record in csv.DictReader(f, delimiter="\t"):
                match = re.search(r"/wiki/(File:\S+) \(revision (\d+)\)", record["page"])
                if match:
                    items.append(("commons.wikimedia.org", urllib.parse.unquote(match[1]).replace("_", " "), match[2]))
        return list(dict.fromkeys(items))
    if arg.startswith("inline:"):
        return [(host, title, rev) for host, title, rev in
                (part.split("@", 2) for part in arg[7:].split(";"))]
    host, title, rev = arg.split("@", 2)
    return [(host, title, rev)]


def wikipedia(rows):
    by_host = collections.defaultdict(list)
    for row in rows:
        for host, title, rev in wiki_items(row):
            by_host[host].append((row["id"], title, rev))
    results = collections.defaultdict(list)
    for host, items in by_host.items():
        # Titles may repeat across sources. MediaWiki permits at most 50 titles here.
        unique = list(dict.fromkeys(title for _, title, _ in items))
        latest = {}
        for offset in range(0, len(unique), 25):
            batch = unique[offset:offset + 25]
            try:
                api_result = api(host, {"action": "query", "prop": "revisions", "rvprop": "ids",
                                        "titles": "|".join(batch), "redirects": 1})
                pages = api_result["query"]["pages"]
                for page in pages:
                    if "missing" not in page and page.get("revisions"):
                        latest[page["title"]] = str(page["revisions"][0]["revid"])
                # Preserve the input titles when MediaWiki normalizes or redirects them.
                aliases = {pair["from"]: pair["to"] for kind in ("normalized", "redirects")
                           for pair in api_result.get("query", {}).get(kind, [])}
                for title in batch:
                    if title not in latest:
                        target = aliases.get(title, title)
                        target = aliases.get(target, target)
                        match = next((p for p in pages if p.get("title", "").replace("_", " ") == target.replace("_", " ")), None)
                        if match and match.get("revisions"):
                            latest[title] = str(match["revisions"][0]["revid"])
            except Exception as exc:
                for rid, title, _ in items:
                    if title in batch:
                        results[rid].append((title, None, str(exc)))
        for rid, title, old in items:
            if any(t == title and err for t, _, err in results[rid]):
                continue
            new = latest.get(title) or latest.get(title.replace("_", " "))
            results[rid].append((title, old, new))
    return results


def wiki_summary(host, title, old, new):
    """Describe the edits between a pinned and the latest revision; trivial means ADVISORY, not CHANGED."""
    result = api(host, {"action": "query", "prop": "revisions", "titles": title, "redirects": 1,
                        "rvprop": "ids|size|flags|user|tags", "rvstartid": new, "rvendid": old, "rvlimit": 50})
    revisions = result["query"]["pages"][0].get("revisions", [])
    pinned = next((r for r in revisions if str(r["revid"]) == str(old)), None)
    edits = [r for r in revisions if r["revid"] > int(old)]
    if not edits:
        return False, ""
    delta = edits[0]["size"] - pinned["size"] if pinned else None

    def trivial_edit(r):
        return r.get("minor") or "bot" in r.get("user", "").lower() or {"mw-reverted", "mw-undo", "mw-rollback"} & set(r.get("tags", []))

    trivial = all(trivial_edit(r) for r in edits) or (
        delta is not None and abs(delta) <= max(2, edits[0]["size"] // 1000))
    more = "+" if len(revisions) == 50 else ""
    text = f"{len(edits)}{more} edits, net {delta:+d} bytes, " if delta is not None else f"{len(edits)}{more} edits, "
    return trivial, text + f"https://{host}/w/index.php?diff={new}&oldid={old}"


def commons(row):
    if row["check_arg"].startswith("inline:"):
        name, sha1 = row["check_arg"][7:].split("@", 1)
        records = {name: sha1}
    else:
        path = ROOT / row["check_arg"]
        with path.open(encoding="utf-8", newline="") as f:
            source = csv.DictReader(f, delimiter="\t")
            records = {r.get("file") or r.get("commons_file"): r.get("sha1") or r.get("original_sha1") for r in source}
    changes = []
    current = {}
    for offset in range(0, len(records), 50):
        names = list(records)[offset:offset + 50]
        pages = api("commons.wikimedia.org", {"action": "query", "prop": "imageinfo",
                                                "iiprop": "sha1|timestamp", "titles": "|".join("File:" + n for n in names)})["query"]["pages"]
        found = {p["title"].removeprefix("File:").replace("_", " "): p["imageinfo"][0]
                 for p in pages if p.get("imageinfo")}
        for name in names:
            info = found.get(name.replace("_", " "))
            if not info:
                raise ValueError(f"Commons file missing: {name}")
            current[name] = info["sha1"].lower()
            if records[name].lower() != info["sha1"].lower():
                changes.append(f"{name}: {records[name]} → {info['sha1']} ({info['timestamp']})")
    if len(current) == 1:
        fingerprint = next(iter(current.values()))
    else:
        fingerprint = "sha256:" + hashlib.sha256(json.dumps(current, sort_keys=True).encode()).hexdigest()
    return changes, fingerprint


def metadata(url):
    try:
        _, headers = request(url, method="HEAD")
    except (urllib.error.HTTPError, ValueError):
        _, headers = request(url, headers={"Range": "bytes=0-0"}, limit=4096)
    parts = [f"{key}={headers[key]}" for key in ("ETag", "Last-Modified", "Content-Length") if key in headers]
    if not parts:
        raise ValueError("no ETag, Last-Modified or Content-Length")
    return "; ".join(parts)


def page_text(data, headers):
    """The visible text of an HTML page: no scripts, styles, navigation or markup, whitespace collapsed."""
    content_type = next((v for k, v in headers.items() if k.lower() == "content-type"), "")
    charset = re.search(r"charset=([\w-]+)", content_type) or re.search(rb"<meta[^>]+charset=[\"']?([\w-]+)", data[:4096], re.I)
    name = charset[1].decode() if charset and isinstance(charset[1], bytes) else charset[1] if charset else "utf-8"
    try:
        text = data.decode(name, errors="replace")
    except LookupError:
        text = data.decode("utf-8", errors="replace")
    text = re.sub(r"(?is)<(script|style|noscript|svg|head|nav|footer|header)\b.*?</\1>", " ", text)
    text = re.sub(r"(?s)<!--.*?-->", " ", text)
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", text))).strip()


def eurlex_latest(celex, upcoming=False):
    """The consolidated version of a regulation in force today: the largest YYYYMMDD among its CELEX numbers 'celex-YYYYMMDD' that
    is not in the future. With upcoming=True: (that one, the versions dated after today, which apply later)."""
    query = ('PREFIX cdm: <http://publications.europa.eu/ontology/cdm#> SELECT ?c WHERE { ?w cdm:resource_legal_id_celex ?c . '
             f'FILTER(STRSTARTS(STR(?c), "{celex}-")) }}')
    data, _ = request("https://publications.europa.eu/webapi/rdf/sparql?" + urllib.parse.urlencode({"query": query}),
                      headers={"Accept": "application/sparql-results+json"}, limit=2_000_000)
    found = sorted(b["c"]["value"] for b in json.loads(data)["results"]["bindings"]
                   if re.fullmatch(re.escape(celex) + r"-\d{8}", b["c"]["value"]))
    today = date.today().strftime("%Y%m%d")
    in_force = [c for c in found if c[-8:] <= today]
    if not in_force:
        raise ValueError(f"no consolidated version in force found for {celex}")
    return (in_force[-1], [c for c in found if c[-8:] > today]) if upcoming else in_force[-1]


def check_one(row, state, wiki):
    method = row["check"]
    old = row["used"]
    arg = row["check_arg"]
    if method == "manual":
        return "MANUAL", "inspect source", None
    if method == "pinned":
        # The version or date is part of the URL or the document is final: nothing upstream can change.
        return "PINNED", "version fixed in the URL or document; nothing to check", None
    if method == "age":
        # check_arg: YYYY-MM-DD/N = build date and months after which a refresh is due.
        built, months = arg.split("/")
        born = date.fromisoformat(built)
        today = date.today()
        elapsed = (today.year - born.year) * 12 + today.month - born.month - (today.day < born.day)
        due = elapsed >= int(months)
        detail = (f"built {built}, {elapsed} months ago; refresh due after {months}" if due
                  else f"built {built}, refresh due after {months} months")
        return "CHANGED" if due else "UNCHANGED", detail, None
    if method == "wikipedia-rev":
        items = wiki[row["id"]]
        errors = [f"{title}: {new}" for title, pinned, new in items if pinned is None or new is None]
        if errors:
            raise ValueError("; ".join(errors[:3]))
        if len(items) == 1 and not items[0][1]:
            # No pinned revision in the repo: compare with the baseline recorded by --baseline.
            title, _, new = items[0]
            baseline = state.get(row["id"])
            if baseline is None:
                return "MANUAL", f"no baseline revision; current {new}", new
            items = [(title, baseline, new)]
        hosts = {title: host for host, title, _ in wiki_items(row)}
        changes = []
        trivial = True
        for title, pinned, new in items:
            if int(new) > int(pinned):
                try:
                    if len(changes) >= 8:  # a manifest of hundreds of pages: describe the first few
                        raise ValueError("not summarised")
                    is_trivial, summary = wiki_summary(hosts[title], title, pinned, new)
                except Exception as exc:
                    is_trivial, summary = False, f"details unavailable: {exc}"
                trivial = trivial and is_trivial
                changes.append(f"{title + ': ' if len(items) > 1 else ''}{pinned} → {new} ({summary})")
        fingerprint = items[0][2] if len(items) == 1 else "sha256:" + hashlib.sha256(
            json.dumps({title: new for title, _, new in items}, sort_keys=True).encode()).hexdigest()
        return (("ADVISORY" if trivial else "CHANGED") if changes else "UNCHANGED", "; ".join(changes) if changes else f"{len(items)} revision(s) match", fingerprint)
    if method == "commons-file":
        changes, fingerprint = commons(row)
        return ("CHANGED" if changes else "UNCHANGED", "; ".join(changes) if changes else "all file SHA-1s match", fingerprint)
    if method == "pypi":
        package = arg
        data, _ = request(f"https://pypi.org/pypi/{urllib.parse.quote(package)}/json", limit=2_000_000)
        new = json.loads(data)["info"]["version"]
        # Package versions here have numeric dot components; compare numerically.
        changed = tuple(map(int, re.findall(r"\d+", new))) > tuple(map(int, re.findall(r"\d+", old)))
        return "CHANGED" if changed else "UNCHANGED", f"{old} → {new}" if changed else f"version {new}", new
    if method == "sha256":
        data, _ = request(row["url"], limit=20_000_000)
        new = hashlib.sha256(data).hexdigest()
        changed = new.lower() != old.lower().removeprefix("sha256:")
        return "CHANGED" if changed else "UNCHANGED", f"{old} → {new}" if changed else "SHA-256 matches", new
    if method == "dataset-meta":
        data, _ = request(arg or row["url"], limit=3_000_000)
        obj = json.loads(data)
        if "data.education.gouv.fr" in (arg or row["url"]):
            new = obj["metas"]["default"]["modified"][:10]
        elif "rijksoverheid" in (arg or row["url"]):
            new = max(x.get("lastmodified", "")[:10] for x in obj)
        else:
            raise ValueError("dataset metadata parser missing")
        changed = new > old
        return "CHANGED" if changed else "UNCHANGED", f"{old} → {new}" if changed else f"modified {new}", new
    if method == "page-text":
        pattern = arg
        data, _ = request(row["url"], limit=5_000_000)
        matches = re.findall(pattern, data.decode("utf-8", errors="replace"), re.I)
        if not matches:
            raise ValueError(f"pattern missing: {pattern}")
        new = max("".join(m) if isinstance(m, tuple) else m for m in matches)
        if row["id"] == "kmk":
            pinned = re.findall(r"(20\d{2})/(\d{2})", old)
            if not pinned:
                raise ValueError("no school year in pinned version")
            previous = max(f"{year}_{end}" for year, end in pinned)
            changed = new > previous
            return "CHANGED" if changed else "UNCHANGED", f"{previous} → {new}" if changed else f"latest school year {new}; PDF Stand needs manual review", new
        changed = new > old if re.fullmatch(r"\d{4}(?:[-/]\d+)*", old) else new != old
        return "CHANGED" if changed else "UNCHANGED", f"{old} → {new}" if changed else f"version {new}", new
    if method == "content-hash":
        # Small files and JSON APIs without useful headers: hash the body, compare with the baseline.
        # check_arg: another URL to fetch, or strip=<regex> for parts that change on every download.
        strip = arg[6:] if arg.startswith("strip=") else None
        data, _ = request(row["url"] if strip is not None else arg or row["url"], limit=20_000_000)
        if strip is not None:
            data = re.sub(strip.encode(), b"", data)
        new = hashlib.sha256(data).hexdigest()
        baseline = state.get(row["id"])
        if baseline is None:
            return "MANUAL", f"no baseline SHA-256; current {new}", new
        changed = new != baseline
        return "CHANGED" if changed else "UNCHANGED", f"{baseline[:12]}… → {new[:12]}…" if changed else "SHA-256 matches baseline", new
    if method == "http-meta":
        new = metadata(arg or row["url"])
        baseline = state.get(row["id"])
        if baseline is None:
            return "MANUAL", f"no baseline HTTP fingerprint; current {new}", new
        changed = new != baseline
        return "CHANGED" if changed else "UNCHANGED", f"{baseline} → {new}" if changed else new, new
    if method == "page-match":
        # check_arg: a regex over the page's visible text; its match (or its groups) is the fingerprint, compared with the baseline.
        # check_arg may start with "url=<other URL> || " when the page to read is not the one the row cites.
        url, pattern = row["url"], arg
        if arg.startswith("url=") and " || " in arg:
            url, pattern = arg[4:].split(" || ", 1)
        data, headers = request(url, limit=5_000_000)
        found = re.search(pattern, page_text(data, headers))
        if not found:
            raise ValueError(f"pattern missing: {pattern}")
        new = " ".join(g or "" for g in found.groups()) if found.groups() else found.group(0)
        baseline = state.get(row["id"])
        if baseline is None:
            return "MANUAL", f"no baseline; current '{new}'", new
        changed = new != baseline
        return "CHANGED" if changed else "UNCHANGED", f"'{baseline}' → '{new}'" if changed else f"still '{new}'", new
    if method == "text-hash":
        # Visible text of a page, for pages with menus, dates and cookie banners that change without the content changing.
        # check_arg: optional "url=<other URL>" and "strip=<regex>" parts, separated by " || ". Reported as ADVISORY.
        options = dict(part.split("=", 1) for part in arg.split(" || ") if "=" in part)
        data, headers = request(options.get("url", row["url"]), limit=20_000_000)
        text = page_text(data, headers)
        if "strip" in options:
            text = re.sub(options["strip"], "", text)
        if len(text) < 200:
            raise ValueError(f"only {len(text)} characters of text (page needs scripts?)")
        new = hashlib.sha256(text.encode()).hexdigest()
        baseline = state.get(row["id"])
        if baseline is None:
            return "MANUAL", f"no baseline text hash; {len(text)} characters, current {new[:12]}…", new
        changed = new != baseline
        return "ADVISORY" if changed else "UNCHANGED", f"text changed ({baseline[:12]}… → {new[:12]}…)" if changed else "page text matches baseline", new
    if method == "eurlex":
        # check_arg: the CELEX of the base act ("02008R1333"); `used` holds the consolidated CELEX the data was built from, or
        # nothing, then the fingerprint recorded by --baseline is used.
        latest, later = eurlex_latest(arg, upcoming=True)
        heads_up = f"; {later[-1]} applies from {later[-1][-8:-4]}-{later[-1][-4:-2]}-{later[-1][-2:]}" if later else ""
        built = old if re.fullmatch(re.escape(arg) + r"-\d{8}", old) else state.get(row["id"])
        if built is None:
            return "MANUAL", f"no baseline consolidated version; in force {latest}{heads_up}", latest
        changed = latest > built
        return ("CHANGED" if changed else "UNCHANGED",
                f"{built} → {latest}{heads_up}" if changed else f"consolidated version in force {latest}{heads_up}", latest)
    if method == "github":
        # blob:<repo>@<path>: the file's git blob hash upstream against the shipped file's (exact, no baseline needed);
        # commit:<repo>@<path>: the latest commit touching the path; release:<repo>: the latest release tag. The last two
        # compare with the fingerprint recorded by --baseline.
        mode, _, spec = arg.partition(":")
        repo, _, path = spec.partition("@")
        base = f"https://api.github.com/repos/{repo}"
        gh = {"Accept": "application/vnd.github+json"}
        if mode == "blob":
            branch = json.loads(request(base, headers=gh, limit=2_000_000)[0])["default_branch"]
            info = json.loads(request(f"{base}/contents/{urllib.parse.quote(path)}?ref={branch}", headers=gh, limit=2_000_000)[0])
            local = (ROOT / row["assets"].split(",")[0].strip()).read_bytes()
            shipped = hashlib.sha1(b"blob %d\0" % len(local) + local).hexdigest()
            changed = info["sha"] != shipped
            return ("CHANGED" if changed else "UNCHANGED",
                    f"upstream {info['sha'][:10]} differs from the shipped file {shipped[:10]}" if changed
                    else f"identical to upstream {path}", info["sha"])
        if mode == "commit":
            commits = json.loads(request(f"{base}/commits?path={urllib.parse.quote(path)}&per_page=1", headers=gh, limit=2_000_000)[0])
            new = commits[0]["sha"]
            detail = f"{new[:10]} ({commits[0]['commit']['committer']['date'][:10]})"
        elif mode == "release":
            new = json.loads(request(f"{base}/releases/latest", headers=gh, limit=2_000_000)[0])["tag_name"]
            detail = new
        else:
            raise ValueError(f"unknown github mode {mode}")
        baseline = state.get(row["id"])
        if baseline is None:
            return "MANUAL", f"no baseline; current {detail}", new
        changed = new != baseline
        return "CHANGED" if changed else "UNCHANGED", f"{baseline[:10]} → {detail}" if changed else f"unchanged since baseline ({detail})", new
    if method == "commons-pages":
        # inline:File:A;File:B or text:<file naming Commons files by URL>; compares each file page's latest revision with the baseline.
        kind, _, spec = arg.partition(":")
        if kind == "inline":
            titles = spec.split(";")
        else:
            text = urllib.parse.unquote((ROOT / spec).read_text(encoding="utf-8"))
            titles = [t.rstrip(".;").replace("_", " ") for t in dict.fromkeys(re.findall(r"commons\.wikimedia\.org/wiki/(File:[^\s,]+)", text))]
        current = {}
        for offset in range(0, len(titles), 40):
            batch = titles[offset:offset + 40]
            result = api("commons.wikimedia.org", {"action": "query", "prop": "revisions", "rvprop": "ids",
                                                    "titles": "|".join(batch), "redirects": 1})["query"]
            aliases = {p["from"]: p["to"] for k in ("normalized", "redirects") for p in result.get(k, [])}
            ids = {p["title"]: str(p["revisions"][0]["revid"]) for p in result["pages"] if p.get("revisions")}
            for title in batch:
                target = aliases.get(title, title)
                target = aliases.get(target, target)
                if target not in ids:
                    raise ValueError(f"Commons file missing: {title}")
                current[title] = ids[target]
        new = json.dumps(current, sort_keys=True, ensure_ascii=False)
        baseline = state.get(row["id"])
        if baseline is None:
            return "MANUAL", f"no baseline; {len(current)} file pages", new
        old_ids = json.loads(baseline)
        changes = [t.removeprefix("File:") for t in current if old_ids.get(t) != current[t]]
        return (("CHANGED", f"{len(changes)} of {len(current)} file pages have a newer revision: " + ", ".join(changes[:6]) + (" …" if len(changes) > 6 else ""), new)
                if changes else ("UNCHANGED", f"{len(current)} file pages unchanged since baseline", new))
    if method == "wikidata":
        # Hash sorted bindings so the endpoint's row order cannot create a false alert.
        if arg.startswith("entities:"):
            ids = arg[9:].split(",")
            current = {}
            for offset in range(0, len(ids), 50):
                entities = api("www.wikidata.org", {"action": "wbgetentities",
                                                    "ids": "|".join(ids[offset:offset + 50]),
                                                    "props": "info"})["entities"]
                current.update({qid: entity["lastrevid"] for qid, entity in entities.items()})
            canonical = json.dumps(current, sort_keys=True).encode()
        else:
            data, _ = request(arg or row["url"], limit=10_000_000)
            result = json.loads(data)
            bindings = result["results"]["bindings"]
            canonical = json.dumps(sorted(bindings, key=lambda item: json.dumps(item, sort_keys=True)),
                                   sort_keys=True, separators=(",", ":")).encode()
        new = hashlib.sha256(canonical).hexdigest()
        baseline = state.get(row["id"])
        if baseline is None:
            return "MANUAL", f"query has no baseline fingerprint; current SHA-256 {new}", new
        changed = new != baseline
        return "CHANGED" if changed else "UNCHANGED", f"{baseline} → {new}" if changed else "query hash matches", new
    raise ValueError(f"unknown check method {method}")


def load_ignored():
    """(source id, upstream fingerprint) -> (date, reason): changes accepted as too small to act on. A different upstream
    fingerprint (the next change) is reported again."""
    ignored = {}
    if IGNORED.exists():
        with IGNORED.open(encoding="utf-8", newline="") as f:
            for record in csv.DictReader(f, delimiter="\t"):
                ignored[(record["id"], record["fingerprint"])] = (record["date"], record["reason"])
    return ignored


def add_ignored(source_id, fingerprint, reason):
    new = not IGNORED.exists()
    with IGNORED.open("a", encoding="utf-8", newline="") as f:
        if new:
            f.write("id\tfingerprint\tdate\treason\n")
        f.write(f"{source_id}\t{fingerprint}\t{date.today().isoformat()}\t{reason.replace(chr(9), ' ').replace(chr(10), ' ')}\n")


def fingerprint_file(row, path):
    """The fingerprint the check would compute for a content-hash row, from the file a build actually used."""
    if row["check"] != "content-hash":
        raise ValueError(f"{row['id']}: only content-hash rows can be recorded from a file (this one is {row['check']})")
    data = Path(path).read_bytes()
    if data[:2] == b"\x1f\x8b" and path.endswith(".gz"):
        data = gzip.decompress(data)
    arg = row["check_arg"]
    if arg.startswith("strip="):
        data = re.sub(arg[6:].encode(), b"", data)
    return hashlib.sha256(data).hexdigest()


def record_build_input(source_id, path):
    """Store the fingerprint of the input a build used as the baseline of its source (what builders call through provenance.py)."""
    with SOURCES.open(encoding="utf-8", newline="") as f:
        row = next((r for r in csv.DictReader(f, delimiter="\t") if r["id"] == source_id), None)
    if row is None:
        raise ValueError(f"unknown source ID {source_id}")
    state_path = Path(os.environ.get("ARMYKNIFE_STATE", STATE))
    state = json.loads(state_path.read_text(encoding="utf-8")) if state_path.exists() else {}
    state[source_id] = fingerprint_file(row, path)
    state_path.write_text(json.dumps(state, indent=2, ensure_ascii=False, sort_keys=True) + "\n", encoding="utf-8")
    return state[source_id]


def stability(row, wait):
    """Fetch a text-hash page twice and print what differs, to choose a strip= pattern for the parts that change on every load."""
    options = dict(part.split("=", 1) for part in row["check_arg"].split(" || ") if "=" in part)
    url = options.get("url", row["url"])
    texts = []
    for attempt in range(2):
        if attempt:
            time.sleep(wait)
        data, headers = request(url, limit=20_000_000)
        text = page_text(data, headers)
        texts.append(re.sub(options["strip"], "", text) if "strip" in options else text)
    a, b = (t.split(" ") for t in texts)
    changes = [(" ".join(a[i1:i2])[:100], " ".join(b[j1:j2])[:100], " ".join(a[max(0, i1 - 4):i1])[-40:])
               for tag, i1, i2, j1, j2 in difflib.SequenceMatcher(None, a, b, autojunk=False).get_opcodes() if tag != "equal"]
    print(f"{row['id']}: {'stable' if not changes else str(len(changes)) + ' differing fragments'} ({len(texts[0])} characters)")
    for before, after, context in changes[:8]:
        print(f"    ...{context} | {before!r} -> {after!r}")
    return not changes


def markdown(rows):
    print("# Downloaded data sources\n")
    print("This index lists upstream data used by the offline app. Run `python3 -I data/check_sources.py` quarterly. The check only reports; review changes, then rebuild and review the affected assets. Run `python3 -I data/check_sources.py --update-state` only after reviewing the report; it records UNCHANGED sources only. After you review a CHANGED source and rebuild its assets, run `--accept ID` to record its new fingerprint. For Wikipedia pages, a newer revision comes with its edit count, net byte change and a diff link; it is ADVISORY (never fails the run) when every edit is minor, by a bot or reverted, or the net change is at most 0.1% of the page. A same-size edit can still change a value, so open the ADVISORY diffs when you have time. For a changed `wiki-*` source, `python3 -I data/preview_rebuild.py plates` (or `enumbers`) runs the real builder on the pinned and on the latest revisions and prints what the edits would change in the asset; it never writes the app. `text-hash` sources (pages with menus and dates) hash the visible text and report ADVISORY; `python3 -I data/check_sources.py --stability 30 --only ID` fetches such a page twice and shows what differs, to choose a `strip=` pattern. `page-match` compares one phrase of a page (a validity date, say) with its baseline. Builders call `provenance.record(ID, input_file)` (data/provenance.py) so that the baseline of a content-hash source is the input the data was built from; `--record ID=FILE` does the same by hand for a hand-made asset. A change too small to act on is ignored with `--ignore ID --reason TEXT`: it is recorded with its upstream fingerprint in data/sources_ignored.tsv, so the next, different change reports again. PINNED sources have a fixed version in their URL or are final documents. A source checked by `age` reports CHANGED once its build date is older than the interval in `check_arg`; that is a refresh reminder, not an upstream signal. For a new source without a recorded version, `--baseline` stores its current fingerprint once, so later runs report changes from that day on.\n")
    print("Generated from `data/sources.tsv` with `python3 -I data/check_sources.py --markdown > data/SOURCES.md`.\n")
    print("| Source | Publisher | Used | Check | Assets | Rebuild |")
    print("|---|---|---|---|---|---|")
    for row in rows:
        escape = lambda x: x.replace("|", "\\|").replace("\n", " ")
        link = f"[{escape(row['name'])}]({row['url']})"
        print("| " + " | ".join((link, escape(row["publisher"]), escape(row["used"]), row["check"],
                                 escape(row["assets"]), "`" + escape(row["build"]) + "`")) + " |")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--only", help="comma-separated source IDs")
    parser.add_argument("--json", action="store_true")
    parser.add_argument("--markdown", action="store_true")
    parser.add_argument("--update-state", action="store_true",
                        help="after review: record the current fingerprint of every UNCHANGED source")
    parser.add_argument("--baseline", action="store_true",
                        help="record a first fingerprint for sources that have none yet (MANUAL with a current value)")
    parser.add_argument("--stability", type=int, metavar="SECONDS",
                        help="for the text-hash rows chosen with --only: fetch each page twice, SECONDS apart, and print what differs")
    parser.add_argument("--ignore", metavar="ID", help="accept the current upstream change of one source as too small to act on (needs --reason)")
    parser.add_argument("--reason", help="why a change is ignored (with --ignore)")
    parser.add_argument("--record", metavar="ID=FILE",
                        help="record the fingerprint of the input file a build used as the baseline of a content-hash source")
    parser.add_argument("--accept", help="comma-separated source IDs: after reviewing a CHANGED source and rebuilding its assets, record its current fingerprint")
    args = parser.parse_args()
    if args.ignore:
        if not args.reason:
            parser.error("--ignore needs --reason")
        args.only = args.ignore
    if args.record:
        source_id, _, path = args.record.partition("=")
        print(f"{source_id}: baseline {record_build_input(source_id, path)[:16]}… from {path}")
        return 0
    if args.accept and (args.markdown or args.update_state or args.baseline or args.only):
        parser.error("--accept stands alone")
    if args.markdown and (args.json or args.update_state or args.baseline or args.only):
        parser.error("--markdown stands alone")
    with SOURCES.open(encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f, delimiter="\t"))
    if len({r["id"] for r in rows}) != len(rows):
        parser.error("duplicate source ID")
    if args.markdown:
        markdown(rows)
        return 0
    if args.accept:
        args.only = args.accept
    if args.only:
        wanted = set(args.only.split(","))
        unknown = wanted - {r["id"] for r in rows}
        if unknown:
            parser.error("unknown ID(s): " + ", ".join(sorted(unknown)))
        rows = [r for r in rows if r["id"] in wanted]
    if args.stability is not None:
        for row in rows:
            if row["check"] == "text-hash":
                try:
                    stability(row, args.stability)
                except Exception as exc:
                    print(f"{row['id']}: ERROR {exc}")
        return 0
    state = json.loads(STATE.read_text(encoding="utf-8")) if STATE.exists() else {}
    wiki_rows = [r for r in rows if r["check"] == "wikipedia-rev"]
    wiki = wikipedia(wiki_rows) if wiki_rows else {}
    report = collections.defaultdict(list)

    ignored = load_ignored()

    def safe_check(row):
        try:
            category, detail, fingerprint = check_one(row, state, wiki)
        except Exception as exc:
            return "ERROR", str(exc), None
        if category in ("CHANGED", "ADVISORY") and fingerprint is not None and (row["id"], fingerprint) in ignored:
            when, why = ignored[(row["id"], fingerprint)]
            return "UNCHANGED", f"change ignored since {when}: {why}", fingerprint
        return category, detail, fingerprint

    # Different hosts are checked in parallel; request() still allows one request per second per host.
    with ThreadPoolExecutor(max_workers=8) as pool:
        results = list(pool.map(safe_check, rows))
    for row, (category, detail, fingerprint) in zip(rows, results):
        report[category].append({"id": row["id"], "name": row["name"], "detail": detail,
                                 "url": row["url"], "build": row["build"]})
        if args.update_state and category == "UNCHANGED" and fingerprint is not None:
            state[row["id"]] = fingerprint
        if args.ignore:
            if category not in ("CHANGED", "ADVISORY") or fingerprint is None:
                parser.error(f"{row['id']}: nothing to ignore ({category}: {detail})")
            add_ignored(row["id"], fingerprint, args.reason)
            print(f"{row['id']}: change ignored ({detail})")
        if args.accept:
            if fingerprint is None:
                parser.error(f"{row['id']}: no fingerprint to record ({category}: {detail})")
            state[row["id"]] = fingerprint
        if args.baseline and category == "MANUAL" and fingerprint is not None and row["id"] not in state:
            state[row["id"]] = fingerprint
    if args.update_state or args.baseline or args.accept:
        STATE.write_text(json.dumps(state, indent=2, ensure_ascii=False, sort_keys=True) + "\n", encoding="utf-8")
    if args.json:
        print(json.dumps({category: report[category] for category in CATEGORIES},
                         ensure_ascii=False, indent=2))
    else:
        for category in CATEGORIES:
            print(f"{category} ({len(report[category])})")
            for item in report[category]:
                print(f"  {item['id']} — {item['name']}: {item['detail']} | {item['url']} | {item['build']}")
    return 2 if report["ERROR"] else 1 if report["CHANGED"] else 0


if __name__ == "__main__":
    sys.exit(main())
