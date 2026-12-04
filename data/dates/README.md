# KMK school holiday data

The [data source index](../SOURCES.md) lists all upstreams and the quarterly update check.

`build_school_holidays.py` downloads the school-year PDF calendars linked on the [KMK Ferienregelung page](https://www.kmk.org/service/ferienregelung.html), from 2025/26 onward. It also downloads the 16 state iCal feeds linked by the [current KMK calendar](https://www.kmk.org/service/ferienregelung/ferienkalender.html). The PDFs provide the app's periods and school-free italic flag; the feeds provide a strict day-by-day cross-check for the current school year. iCal `DTEND` is exclusive. The script stops if any state's days differ, or if periods overlap or a school year lacks summer dates.

Downloads are cached in `data/dates/raw/` (gitignored). Delete that directory to refresh cached source files. Requests use `ArmyKnifeDataBuild/1.0 (build script)` and are spaced at least one second apart. The output is `app/src/main/assets/dates/school_holidays.tsv`.

```sh
python3 -m venv ~/.cache/armyknife-kmk-venv
~/.cache/armyknife-kmk-venv/bin/pip install pdfplumber
~/.cache/armyknife-kmk-venv/bin/python -I data/dates/build_school_holidays.py
```

KMK PDF Stand dates in the current asset:

| School year | Stand |
|---|---|
| 2025/26 | 09.10.2025 |
| 2026/27 | 09.10.2025 |
| 2027/28 | 09.10.2025 |
| 2028/29 | 09.10.2025 |

# Foreign public holidays

`build_world_holidays.py` builds `app/src/main/assets/dates/public_holidays.tsv` and `holiday_subdivisions.tsv` from [python-holidays](https://github.com/vacanza/holidays), **version 0.109 (MIT)**. The script asserts this version. The asset covers 2025–2035 for FR, ES, PT, DK, SE, NO, FI, IS, AT, CH, IT, NL, BE and HR. It contains national holidays, plus the library's Spanish autonomous communities, Austrian states, Swiss cantons, and French Alsace (`FR-6AE`) and Moselle (`FR-57`). Italy, Portugal and Belgium are national only. Country labels in the app come from Java/CLDR; subdivision labels come from the library's aliases or its source comments. The extra `de_name` column is filled only where the library supports German.

Only public holidays are emitted. The library's ordinary Swedish Sundays are omitted; Belgium's Easter and Pentecost Sundays are omitted because [Belgium's statutory list](https://www.belgium.be/fr/emploi/conges_et_interruption_de_carriere/jours_feries) has ten other days; Finland's Midsummer and Christmas Eves are omitted because they are outside [the statutory church holiday list](https://www.finlex.fi/fi/lainsaadanto/saadoskokoelma/2023/652). Observed substitutes and optional/bank holidays are disabled. The library [marks Spanish regional holidays as checked against official sources only through 2026](https://github.com/vacanza/holidays/blob/v0.108/holidays/countries/spain.py), so Spanish regional rows stop at 2026. From 2027, a Spanish subdivision uses the national calendar in the app. Revisit this cutoff when updating the library and BOE resolution.

Rebuild and check from the repository root:

```sh
python3 -m venv ~/.cache/armyknife-holidays-venv
~/.cache/armyknife-holidays-venv/bin/pip install 'holidays==0.109'
~/.cache/armyknife-holidays-venv/bin/python -I data/dates/build_world_holidays.py
```

The script downloads the **current year's** [French metropolitan](https://calendrier.api.gouv.fr/jours-feries/metropole/2026.json) and [Alsace-Moselle](https://calendrier.api.gouv.fr/jours-feries/alsace-moselle/2026.json) JSON into `data/dates/raw/` (gitignored), with `ArmyKnifeDataBuild/1.0 (build script)` as User-Agent and at least one second between requests. URLs are constructed with the current year, not fixed at 2026. It compares exact date sets for FR, FR-6AE and FR-57 and exits non-zero on any mismatch or download failure. These are the only **automated official cross-checks**. The Dutch government's [official holiday page](https://www.government.nl/home/question-and-answer/work/public-holidays-in-the-netherlands) has a 2026 date list, but no open machine-readable holiday feed was found; its 2026 dates were checked by hand against the asset.

Official pages **checked by hand** for the other countries (2026 spot checks; **not** a script-enforced, date-by-date check):

| Country | Official reference |
|---|---|
| ES | [BOE 2026 yearly resolution](https://www.boe.es/buscar/doc.php?id=BOE-A-2025-21667) |
| PT | [Diário da República, Labour Code art. 234](https://diariodarepublica.pt/dr/legislacao-consolidada/lei/2009-34546475-46746675) |
| DK | [borger.dk holiday list](https://www.borger.dk/arbejde-dagpenge-ferie/Oversigt-ferie/loenmodtager-og-ferie) |
| SE | [Government 2026 holiday circular](https://www.government.se/press-releases/2025/11/circular-note-22025-public-holidays-in-sweden-2026/) |
| NO | [Lovdata holiday law](https://lovdata.no/dokument/NL/lov/1995-02-24-12) and [1/17 May law](https://lovdata.no/dokument/NL/lov/1947-04-26-1) |
| FI | [Finlex church holidays](https://www.finlex.fi/fi/lainsaadanto/saadoskokoelma/2023/652) and [Helsinki Almanac Office](https://almanakka.helsinki.fi/fi/liputus-ja-juhlapaivat/) |
| IS | [Central Bank of Iceland 2026 holidays](https://indicators.cb.is/about-the-bank/public-holidays-in-iceland/) |
| AT | [Austrian labour inspectorate](https://www.arbeitsinspektion.gv.at/arbeitsschutz/arbeitszeit/arbeitszeit_arbeitsruhe/feiertagsruhe.html) |
| CH | [Swiss SECO public holiday guidance](https://www.seco.admin.ch/de/faq-freizeit-und-feiertage) |
| IT | [Official tourism holiday list](https://www.italia.it/it/italia/informazioni-per-viaggiare/orari-e-festivita-in-italia) and [2026 St Francis law](https://www.gazzettaufficiale.it/eli/id/2025/10/10/25G00153/sg) |
| BE | [Belgium.be statutory holiday list](https://www.belgium.be/fr/emploi/conges_et_interruption_de_carriere/jours_feries) |
| HR | [Croatian ministry 2026 list](https://mvep.gov.hr/print.aspx?id=179949&url=print) |

On every rebuild, update the pinned version and the Spanish cutoff only after reviewing the library's source notes, compare the current year's official references, and rerun the script and date tests. Future years are projections until official annual calendars are published.

# Foreign school holidays

`build_world_school_holidays.py` writes `app/src/main/assets/dates/school_holidays_world.tsv`. It leaves the KMK asset and its builder unchanged. All rows contain the source's period name and inclusive first and last free day. Downloads are cached in `data/dates/raw/`; delete the relevant cached file to refresh it. Requests use `ArmyKnifeDataBuild/1.0 (build script)` and are spaced at least one second apart. The script fails on missing periods, duplicate or overlapping dates, an unknown source shape, or a missing summer period.

```sh
python3 -m venv ~/.cache/armyknife-kmk-venv
~/.cache/armyknife-kmk-venv/bin/pip install pdfplumber
~/.cache/armyknife-kmk-venv/bin/python -I data/dates/build_world_school_holidays.py
```

## France (FR-ZA, FR-ZB, FR-ZC)

Source: [Ministry of Education open dataset `fr-en-calendrier-scolaire`](https://data.education.gouv.fr/explore/dataset/fr-en-calendrier-scolaire/), [JSON export](https://data.education.gouv.fr/api/explore/v2.1/catalog/datasets/fr-en-calendrier-scolaire/exports/json), [metadata](https://data.education.gouv.fr/api/explore/v2.1/catalog/datasets/fr-en-calendrier-scolaire). Licence Ouverte 2.0. Dataset Stand: **2026-10-01**. Complete school years: **2025/26–2026/27**. The 2027/28 dataset has only a start marker for summer, with no end date, so that school year is omitted. Zones A, B and C are included; Corsica and overseas regions are excluded.

The source records the end of classes as `start_date` and the morning classes resume as `end_date`. The asset uses the day after the local Paris `start_date` as the first full free day and the day before `end_date` as the last. A one-day `Pont de l'Ascension` marker is treated as that free day. The builder selects pupil summer dates (`population = Élèves`) rather than the teacher end date. It asserts Zone C Toussaint 2026/27 against the [ministry calendar](https://www.education.gouv.fr/calendrier-scolaire-toutes-les-dates-des-cours-et-des-vacances-100148): classes end 17 October, so the full free days are 18 October through 1 November, with classes resuming 2 November. Pupils without Saturday classes may leave on Friday after class, as the ministry notes.

## Netherlands (NL-N, NL-M, NL-Z)

Source: [Rijksoverheid schoolvakanties open data](https://www.rijksoverheid.nl/opendata/schoolvakanties), [JSON API](https://opendata.rijksoverheid.nl/v1/infotypes/schoolholidays). Licence **CC0 1.0**. Last modified/Stand: **2025-05-07**. School years: **2025/26–2029/30**. `heel Nederland` periods are copied to all three regions. The API dates are inclusive. Herfstvakantie and Voorjaarsvakantie are advisory; schools may differ, as the [ministry explains](https://www.rijksoverheid.nl/themas/onderwijs/schoolvakanties/vaststellen-data-schoolvakanties).

## Austria (AT-1 through AT-9)

Source: Austrian Federal Ministry of Education [2025/26 Ferientermine](https://www.bmb.gv.at/Themen/schule/schulpraxis/termine/ferientermine_25_26.html) and [2026/27 Ferientermine](https://www.bmb.gv.at/Themen/schule/schulpraxis/termine/ferientermine_26_27.html). Official ministry calendar; no separate open-data licence is stated on the pages. Stand is the **school year shown by each ministry page** (2025/26 or 2026/27); the pages do not give a dated revision. School years: **2025/26–2026/27**. The script parses the HTML sections, including state-specific Semesterferien and Sommerferien. [Herbstferien have been nationwide since 2020/21](https://www.bmb.gv.at/Themen/schule/schulpraxis/termine/hf.html). Some school types and individual schools can differ, per the ministry's footnote.

## Portugal (PT)

Source: [Despacho n.º 8368/2024](https://files.diariodarepublica.pt/2s/2024/07/143000000/0016600171.pdf), with [2025 amendment n.º 9989/2025](https://files.diariodarepublica.pt/2s/2025/08/160000000/0015600156.pdf) and [2026 amendment n.º 10430/2026](https://files.diariodarepublica.pt/2s/2026/08/162000000/0003800039.pdf), in Diário da República. Official legal publications; no separate open-data licence is stated. Stand: **2025-08-21** for 2025/26, **2026-08-21** for 2026/27. School years: **2025/26–2026/27**. The 2025 amendment changes the Christmas interruption to 17 December–2 January. The 2026 amendment changes the first school day for some secondary courses, not the interruptions. The order's annex II numbers the three interruptions (1.ª, 2.ª, 3.ª) and names them no further, so the app shows "1.ª interrupção" and so on; the summer break is "férias" as the order words it (capitalised).

The official order gives different summer end-of-term dates by grade and a range for each school's September return. The PT summer row contains only the days guaranteed free for all grades: the day after the latest June end through the day before the earliest possible September start. The 2027/28 order has no published 2028/29 return date, so the script does not emit a 2027/28 summer period. Schools using the permitted semester schedule can vary from the national interruption dates.
