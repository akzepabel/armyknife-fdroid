#!/usr/bin/env python3
"""Generate the offline GS1 AI table from the pinned GS1 Syntax Dictionary."""

import re
import csv
import urllib.request
from pathlib import Path

RELEASE = "2026-01-27"
URL = f"https://raw.githubusercontent.com/gs1/gs1-syntax-dictionary/{RELEASE}/gs1-syntax-dictionary.txt"
OUT = Path(__file__).resolve().parents[2] / "app/src/main/java/de/akzepabel/armyknife/tools/codes/Gs1AiTable.kt"
GERMAN = Path(__file__).with_name("gs1_de_titles.tsv")


def rules(source):
    for line in source.splitlines():
        if not line or line.startswith("#"):
            continue
        head, _, title = line.partition("#")
        parts = head.split()
        if not parts:
            continue
        ai = parts.pop(0)
        predefined = bool(parts and "*" in parts[0])
        if parts and re.fullmatch(r"[*!?]+", parts[0]):
            parts.pop(0)
        components = [p for p in parts if re.fullmatch(r"\[?[NXYZ](?:\d+|\.\.\d+)(?:,[^\]\s]+)*\]?", p)]
        if not components:
            raise ValueError(line)
        low = high = 0
        numeric = True
        for component in components:
            optional = component.startswith("[")
            token = component.strip("[]").split(",", 1)[0]
            numeric &= token.startswith("N")
            if ".." in token:
                minimum, maximum = 1, int(token.split("..", 1)[1])
            else:
                minimum = maximum = int(token[1:])
            low += 0 if optional else minimum
            high += maximum
        start, _, end = ai.partition("-")
        for number in range(int(start), int(end or start) + 1):
            yield str(number).zfill(len(start)), predefined, low, high, numeric, title.strip()


def main():
    request = urllib.request.Request(URL, headers={"User-Agent": "ArmyKnifeDataBuild/1.0"})
    source = urllib.request.urlopen(request, timeout=35).read().decode("utf-8")
    if f"Release: {RELEASE}" not in source:
        raise ValueError("Unexpected GS1 Syntax Dictionary release")
    rows = list(rules(source))
    with GERMAN.open(encoding="utf-8") as file:
        german = dict(csv.reader((line for line in file if not line.startswith("#")), delimiter="\t"))
    def german_title(ai):
        if ai in german:
            return german[ai]
        for pattern, title in german.items():
            if len(ai) == len(pattern) and pattern[-1:] in ("n", "s") and ai.startswith(pattern[:-1]):
                return title
            if "-" in pattern:
                start, end = pattern.split("-", 1)
                if len(ai) == len(start) and int(start) <= int(ai) <= int(end):
                    return title
        raise ValueError(f"German title missing for AI {ai}")
    def quoted(s):
        return '"' + s.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"'
    body = "\n".join(f"    {quoted(ai)} to Gs1AiRule({str(fixed).lower()}, {low}, {high}, {str(numeric).lower()}, {quoted(title or ai)}, {quoted(german_title(ai))}),"
                     for ai, fixed, low, high, numeric, title in rows)
    OUT.write_text("""package de.akzepabel.armyknife.tools.codes

// Generated from GS1 Barcode Syntax Dictionary, release 2026-01-27 (Apache-2.0).
// https://github.com/gs1/gs1-syntax-dictionary/tree/2026-01-27
// German labels: GS1 Application Identifier Tool, https://ref.gs1.org/ai/, snapshot 2026-11-07.
// Rebuild: python3 -I data/codes/build_gs1_ai.py
data class Gs1AiRule(val predefined: Boolean, val min: Int, val max: Int, val numeric: Boolean,
    val title: String, val germanTitle: String)

val gs1AiRules = mapOf(
""" + body + "\n)\n", encoding="utf-8")
    print(f"Wrote {len(rows)} AI rules to {OUT}")


if __name__ == "__main__":
    main()
