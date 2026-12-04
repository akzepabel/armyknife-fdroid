#!/usr/bin/env python3
"""Build assets/sun/meteor_showers.tsv from the IMO Meteor Shower Calendar and German Wikipedia's names.

    pdftotext -layout cal2027.pdf cal2027.txt
    python3 build_showers.py cal2027.txt de_liste.json meteor_showers.tsv

See README.md for where the two inputs come from. Columns: IAU number + code, English name, German
name, active from, active to (MM-DD), peak in the calendar's year (MM-DD), solar longitude of the
peak (J2000), whether the calendar's figures give the peak an hour (1/0), radiant RA and Dec (degrees), ZHR.
"""
import json
import re
import sys

# Left out on purpose: the Antihelion Source (no single maximum), the daytime showers (radiant in
# the daylight sky) and the Puppid-Velids (the calendar's date is "for the radiant only, not
# necessarily a true maximum").
LEFT_OUT = {"ANT", "ARI", "DSX", "PUP"}

# The table abbreviates some names. English: as the calendar's own text writes them, German: as the
# link text in de.wikipedia "Liste von Meteorströmen". Both are checked against the inputs below.
NAMES = {
    "QUA": ("Quadrantids", "Quadrantiden"),
    "GUM": ("γ-Ursae Minorids", "Gamma-Ursae-Minoriden"),
    "ACE": ("α-Centaurids", "Alpha-Centauriden"),
    "LYR": ("April Lyrids", "Lyriden"),
    "PPU": ("π-Puppids", "Pi-Puppiden"),
    "ETA": ("η-Aquariids", "Eta-Aquariiden"),
    "ELY": ("η-Lyrids", "Eta-Lyriden"),
    "JBO": ("June Bootids", "Juni-Bootiden"),
    "JPE": ("July Pegasids", "Pegasiden"),
    "GDR": ("July γ-Draconids", "Juli-Gamma-Draconiden"),
    "CAP": ("α-Capricornids", "Alpha-Capricorniden"),
    "SDA": ("Southern δ-Aquariids", "Südliche Delta-Aquariiden"),
    "ERI": ("η-Eridanids", "Eta-Eridaniden"),
    "PER": ("Perseids", "Perseiden"),
    "KCG": ("κ-Cygnids", "Kappa-Cygniden"),
    "AUR": ("Aurigids", "Alpha-Aurigiden"),
    "SPE": ("September ε-Perseids", "September-epsilon-Perseiden"),
    "SLY": ("September Lyncids", "September-Lynciden"),
    "OCT": ("October Camelopardalids", "Oktober-Camelopardaliden"),
    "DRA": ("Draconids", "Draconiden"),
    "EGE": ("ε-Geminids", "Epsilon-Geminiden"),
    "ORI": ("Orionids", "Orioniden"),
    "LMI": ("Leonis Minorids", "Leo-Minoriden"),
    "STA": ("Southern Taurids", "Südliche Tauriden"),
    "NTA": ("Northern Taurids", "Nördliche Tauriden"),
    "LEO": ("Leonids", "Leoniden"),
    "AMO": ("α-Monocerotids", "Alpha-Monocerotiden"),
    "NOO": ("November Orionids", "November-Orioniden"),
    "PHO": ("Phoenicids", "Dezember-Phöniciniden"),
    "AND": ("Andromedids", "Andromediden"),
    "MON": ("Monocerotids", "Monocerotiden"),
    "HYD": ("σ-Hydrids", "Sigma-Hydriden"),
    "GEM": ("Geminids", "Geminiden"),
    "URS": ("Ursids", "Ursiden"),
    "COM": ("Comae Berenicids", "Coma-Bereniciden"),
}
# Not in the list article; this is the title of its own de.wikipedia article.
DE_NOT_IN_LIST = {"Andromediden"}

MONTHS = {m: i + 1 for i, m in enumerate("Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split())}

ROW = re.compile(
    r"^\s*(?P<table>.+?)\s*\((?P<num>\d{3}) (?P<code>[A-Z]{3})\)\s+"
    r"(?P<m1>[A-Z][a-z]{2}) (?P<d1>\d{2})–(?P<m2>[A-Z][a-z]{2}) (?P<d2>\d{2})\s+"
    r"\(?(?P<pm>[A-Z][a-z]{2}) (?P<pd>\d{2})\)?\s+"
    r"\(?(?P<lam>\d+)\s*◦\s*(?:\.\s*(?P<frac>\d+))?\s*\)?\s+"
    r"(?P<ra>\d+)◦\s+(?P<dec>[+−]\d+)◦\s+\d+\s+[\d.]+\s+(?P<zhr>\S+)\s*$"
)


def mmdd(month, day):
    return f"{MONTHS[month]:02d}-{day}"


def has_hour(calendar, num, code, frac):
    """A λ⊙ with a real decimal pins the peak to a few hours; so does a section's "Maximum: August 13, 08h to 10h UT"."""
    if frac and frac.strip("0"):
        return True
    lines = calendar.splitlines()
    for i, line in enumerate(lines):
        if line.strip().endswith(f"({num} {code})"):
            for j in range(i + 1, min(i + 4, len(lines))):
                if "Maximum:" in lines[j]:
                    return bool(re.search(r"Maximum:[^;(]*\d\dh", lines[j]))
    return False


def main(calendar_path, wiki_path, out_path):
    calendar = open(calendar_path, encoding="utf-8").read()
    wiki = json.load(open(wiki_path, encoding="utf-8"))["parse"]["wikitext"]
    table = calendar[calendar.index("Table 5. Working List"):calendar.index("Table 6 (next page)")]
    rows = []
    seen = set()
    for line in table.splitlines():
        m = ROW.match(line)
        if not m:
            if re.search(r"\(\d{3} [A-Z]{3}\)", line):
                sys.exit(f"table row not understood: {line}")
            continue
        code = m["code"]
        seen.add(code)
        if code in LEFT_OUT:
            continue
        en, de = NAMES[code]
        short = en.replace("Southern", "S.").replace("Northern", "N.").replace("September", "Sep.").replace("November", "Nov.")
        if en not in calendar and short not in calendar:
            sys.exit(f"English name not in the calendar: {en}")
        if de not in wiki and de not in DE_NOT_IN_LIST:
            sys.exit(f"German name not in the Wikipedia list: {de}")
        lam = m["lam"] + ("." + m["frac"] if m["frac"] else "")
        dec = m["dec"].replace("−", "-")
        rows.append([
            f'{m["num"]} {code}', en, de, mmdd(m["m1"], m["d1"]), mmdd(m["m2"], m["d2"]), mmdd(m["pm"], m["pd"]),
            lam, "1" if has_hour(calendar, m["num"], code, m["frac"]) else "0", m["ra"], dec, m["zhr"],
        ])
    missing = (set(NAMES) | LEFT_OUT) - seen - {"ANT"}
    extra = seen - set(NAMES) - LEFT_OUT
    if missing or extra:
        sys.exit(f"names and table differ: missing {missing}, new {extra}")
    with open(out_path, "w", encoding="utf-8") as f:
        for r in rows:
            f.write("\t".join(r) + "\n")
    print(f"{len(rows)} showers; hour given for {sum(r[7] == '1' for r in rows)}")


if __name__ == "__main__":
    main(*sys.argv[1:4])
