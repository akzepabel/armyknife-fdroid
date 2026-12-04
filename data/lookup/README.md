# Look up data

The [data source index](../SOURCES.md) lists all upstreams and the quarterly update check.

**More scripts in Alphabete**: `python3 build_scripts.py` copies table cells from four pinned
English Wikipedia revisions (CC BY-SA 4.0) into `ScriptRomanizationData.kt`:
Hepburn romanization 1381583755 (hiragana, katakana, modified Hepburn),
Revised Romanization of Korean 1382445815 (vowels), Romanization of Georgian
1358408336 (national system, 2002), and Romanization of Armenian 1374531934
(ISO 9985:1996, as that revision labels it). The script downloads the four oldid HTML files with an
`ArmyKnifeDataBuild/1.0 (build script)` User-Agent to ignored `raw/scripts/`.
Hangul consonant initial/final values and Hepburn context rules are implemented
in `MoreScripts.kt` with revision citations; Hangul syllable arithmetic follows
Unicode Standard 17.0 §3.12. `assets/licenses/scripts.txt` credits the sources.


**Signal flags** (`assets/lookup/flags.tsv`): `python3 build_flags.py` extracts the
letter and numeral spelling words and English single-letter meanings from the
NGA public-domain *International Code of Signals*, Pub. 102 (1969, revised 2003),
PDF SHA-256 `5bf811f941b2fd70d6842fd4718432152cf6d9e54c8ea7d084b81c558f85ea60`.
The German meanings come from the Einflaggensignal column of de.wikipedia
"Flaggenalphabet", revision 268373663 (CC BY-SA 4.0). The raw PDF is cached in
`raw/flags/`, ignored by git. The app never downloads data. The Compose flag
drawings follow the same article's linked Commons SVGs and the blazons in
en.wikipedia "International maritime signal flags", revision 1374387135.
`python3 build_semaphore.py` extracts the 26 viewer-facing semaphore arm pairs
from Michi83's Commons "International Code of Signals.svg" chart (file revision
2026-04-05, CC BY-SA 4.0), pinned by SHA-256 of its rendered thumbnail. It writes
`SemaphorePositions.kt`. The 30 Commons figures listed in en.wikipedia "Flag
semaphore", revision 1356721739, give the signs' labels and control positions.
The Scout Association's *Semaphore signals* (2020), page 2, is a cross-check;
its copyrighted PDF is not shipped.
`record_flag_references.py` records each downloaded Commons inspection thumbnail's
source SVG SHA-1, licence and thumbnail SHA-256 in `flags_reference_sources.tsv`.
Those PNGs and the five original Semaphore SVGs inspected are not shipped.

**Country flags** (`res/drawable/flag_*.xml`, `res/drawable-nodpi/flag_*.webp`, `CountryFlagRes.kt`,
`assets/licenses/country-flags.txt`): each country's flag at its own ratio, from Wikimedia Commons.
`python3 record_country_flags.py` takes the file Wikidata gives as the country's flag image (P41;
a territory's own flag over its parent state's) and records it with its revision's SHA-1, size,
licence and author in `country_flags_sources.tsv`. It compares each ratio with Wikidata's aspect
ratio (P2061) and prints disagreements; on 2026-11-03 English Wikipedia's flag articles settled them
(Belize 3:5, Cambodia 16:25, Syria 2:3 since 2025, Vanuatu 3:5, Togo 2:3, New Caledonia's FLNKS
flag 1:2). Cape Verde is overridden to the 2:3 file (Wikidata names a 10:17 one; Wikipedia: the
government's 2009 guide uses 2:3). Wikidata names no flag for BQ and EH; they have none in the app.
`PICOSVG=… python3 build_country_flags.py` (see its docstring) downloads the recorded files, checks
their SHA-1, makes them plain (`plain_svg.py`: copies, markers, CSS, units, stretched viewBoxes),
reduces them to filled paths with picosvg and converts them with Android Studio's converter
(`SvgToVector.java`). Flags heavier than 8 KB as vectors (55, with coats of arms) ship as 432 px
WebP pictures. Each vector was checked against Inkscape's rendering of its original (largest mean
difference 0.8 %).

**Hand alphabets** (`res/drawable-nodpi/hand_*.webp`): `python3 build_hands.py` downloads
the pinned Wikimedia Commons SVGs listed in `hands_sources.tsv`, verifies their SHA-1,
and renders them as monochrome WebP pictures. The 26 ASL letters are the wpclipart.com
public-domain "Sign language A.svg" through "Sign language Z.svg" set. The 31 DGS
signs come from Paul Sherman's public-domain "German sign language alphabet.svg" chart.
The Commons description notes that S and SCH are reversed in that chart, and its U and Ü
are reversed too (Ä, Ö, Ü, ẞ are A, O, U, S with a short movement, per de.wikipedia
"Fingeralphabet"); the script corrects both pairs. Both sources include movement arrows. Raw downloads are
cached under `raw/hands/` and not committed. The script writes the app's credit file
at `assets/licenses/hands.txt`; no download is made by the app.

`app/src/main/assets/lookup/` is built from these scripts; nothing is fetched by the app.

**plates.tsv** (sign, code, place, region, status `c`/`o`, note):

1. `dl/kba.pdf`: the KBA leaflet "Kfz-Kennzeichen und auslaufende Kennzeichen in Deutschland"
   (kba.de, Stand 16.04.2026) → `python3 kba.py dl/kba.pdf de_kba.tsv`
2. `dl/inf104.pdf`: DVLA INF104 (gov.uk) → `pdftotext -layout`, then `python3 uk.py dl/inf104.txt uk.tsv`
3. `dl/fr_dep.json`, `dl/fr_reg.json`: geo.api.gouv.fr `/departements` and `/regions` (Licence Ouverte)
4. `dl/it_comuni.csv`: ISTAT "Elenco comuni italiani"
5. `python3 wiki_fetch.py wiki`: German Wikipedia articles (CC BY-SA 4.0; credited in the app), among them
   "Diplomatenkennzeichen (Deutschland)" for the diplomats' country numbers
6. `java CountryNames.java iso3 > dl/iso3.tsv` (diplomats' flags are ISO alpha-3), then
   `python3 build_plates.py . plates.tsv`, then `sed -i 's/ (kreis)//; s/ ,/,/g' plates.tsv`, then the
   coordinates with `plate_coords.py` (see `data/sun/README.md`)
7. German and French codes as areas (`areas.bin`) with a few facts each (`areas.tsv`): `python3 wd_fetch.py .`
   (Wikidata, CC0: districts with their codes, capitals, inhabitants, km² and Wikipedia titles; municipalities;
   départements; the query service may rate-limit for a while), `dl/fr_dep.geojson` and `dl/fr_971-guadeloupe.geojson`
   … `dl/fr_976-mayotte.geojson` from github.com/gregoiredavid/france-geojson (`departements-version-simplifiee.geojson`
   and `departements/<code>-<name>/departement-<code>-<name>.geojson`; IGN Admin Express, Licence Ouverte), and
   `vg2500_01-01-2026.utm32s.shape.zip` from daten.gdz.bkg.bund.de/produkte/vg/vg2500/aktuell/ unzipped into `bkg/`
   (© GeoBasis-DE / BKG, dl-de/by-2-0). Then, with `pip install pyshp pyproj`:
   `python3 plate_areas.py . plates.tsv areas.bin areas.tsv`. It prints which codes it placed by location, moved
   to their district's capital or renamed ("MTK Main" → "Main-Taunus-Kreis")
8. The other countries' areas, into the same files: `python3 wd_api.py . at ch it pl tr ua ru` (Wikidata's API rather than
   its query service, which blocks for many minutes after a few queries; `wd_fetch.py . at ch it pl` gives the same
   tables when it doesn't), Italy's inhabitants from ISTAT's `POSAS_2026_it_Province.zip`
   (demo.istat.it/data/posas/, CC BY 4.0) unzipped into `itpop/`, and
   - `dl/at_bez.geojson`: Statistik Austria's WFS (statistik.at/gs-open/GEODATA/ows), layer
     `GEODATA:STATISTIK_AUSTRIA_POLBEZ_20260101`, `outputFormat=application/json&srsName=EPSG:4326` (CC BY 4.0)
   - `ch/`: swissBOUNDARIES3D from data.geo.admin.ch (`swissboundaries3d_2026-01_2056_5728.shp.zip`, open use, source required)
   - `it/`: ISTAT's `Limiti01012026_g.zip` (istat.it/storage/cartografia/confini_amministrativi/generalizzati/2026/, CC BY 4.0)
   - `ne1/`: Natural Earth's `ne_10m_admin_1_states_provinces.zip` (naciscdn.org/naturalearth/10m/cultural/, public domain)
     for Turkey's provinces and Ukraine's and Russia's regions, by ISO 3166-2 code (Moscow's two codes are swapped there;
     the script swaps them back). Crimea and Sevastopol keep their Ukrainian codes. Russia's numbers for the Ukrainian
     territory it occupies (82, 92, 180, 181, 184, 185) and 94 get no area and no dot
   - `pl/`: the `A02_Granice_powiatow.*` files from GUGiK's opendata.geoportal.gov.pl/prg/granice/00_jednostki_administracyjne.zip

   then step 7's `plate_areas.py` again, on the plates file from step 6. Austrian codes go to their districts by a table in
   the script (old ones to the district their office's town is in now), Polish ones by the powiat's name within the
   voivodeship, Ukrainian letter pairs and Russian numbers by tables in the script. km² come from the official outlines
   (Wikidata's are often stale), except for Polish coastal powiats, whose outlines take in inner sea waters, and the
   Natural Earth regions, whose outlines are generalised: there Wikidata's.
9. The same script moves the dots in `dot_fixes.tsv` (found by checking every dot of the countries without areas
   against the Wikidata items holding its code: GeoNames' first match for a name was a namesake elsewhere), takes the
   dots off authorities (state governments, the federal railways) and joins Eisenstadt and Rust under one E.

CH, CZ and XK are written into `build_plates.py` from the official schemes.

**plugs.tsv** (ISO, plug types, household voltage, frequency): `python3 wiki_fetch.py wiki` saves English Wikipedia
"Mains electricity by country" as `wiki/PLUGS.json`; then `java CountryNames.java > dl/country_names.tsv` and
`python3 build_plugs.py wiki/PLUGS.json dl/country_names.tsv plugs.tsv`. It prints the country names it can't match.

**calling_codes.tsv** (ISO, code, prefix for abroad): from Google libphonenumber's
`resources/PhoneNumberMetadata.xml` (Apache 2.0), one row per `territory` except `001`: `python3 -I build_calling_codes.py PhoneNumberMetadata.xml calling_codes.tsv`.

**call_guides.tsv** (group, title or item, text, detail): what to say on the phone, shown folded on the
Notruf screen. The lists are our own wording, kept in `build_call_guides.py` itself: the 112 list follows the
questions of the DRK first aid handbook's "Notruf 112", the poison list the details the Mainz poison centre's flyer
"Erste Hilfe bei Vergiftungen" asks callers to have ready; neither is quoted. `python3 -I build_call_guides.py`
writes them and adds the Mainz centre's official name, checked against https://www.unimedizin-mainz.de/giz/
(downloaded to ignored `raw/callguides/`).

**emergency.tsv** (ISO, police, ambulance, fire, extras `kind=number;…`): English Wikipedia
"List of emergency telephone numbers" saved as `wiki/EMERGENCY.json` (the API's raw answer:
`https://en.wikipedia.org/w/api.php?action=query&prop=revisions&rvprop=content|timestamp&rvslots=main&format=json&formatversion=2&titles=List_of_emergency_telephone_numbers`),
plus libphonenumber's `resources/ShortNumberMetadata.xml` as `dl/ShortNumberMetadata.xml`, and `dl/country_names.tsv`
from `java CountryNames.java` (ISO → English name). `python3 build_emergency.py . emergency.tsv`
keeps the numbers libphonenumber also lists as emergency numbers; where it confirms none of a country's (a new 112
or 911 it doesn't know yet), Wikipedia's are kept. Every disagreement and every unconfirmed country is printed.
Last built 21 Oct 2026 from the revision of 16 Oct 2026: 240 countries.

**country_codes.tsv** (ISO, ISO alpha-3, domain, vehicle signs, IOC, FIFA; several codes space-separated):
`python3 wiki_fetch.py wiki` also saves English Wikipedia "International vehicle registration code" (current codes),
German "Liste der IOC-Ländercodes" (current teams) and "FIFA-Ländercode" (members and non-members, not former codes);
`java CountryNames.java iso3 > dl/iso3.tsv`; then `python3 build_countries.py . country_codes.tsv`. Every flag template
that isn't an ISO code is printed; the known ones are mapped in the script.

**countries.tsv** (the Countries card's facts: capital, its position and time zone, inhabitants and their year, km²,
currencies, official languages in English and German, driving side; then the size references Berlin, Saarland, Bavaria,
Germany and the EU as `*` rows): `python3 build_almanac.py ../../app/src/main/assets/sun/places.tsv countries.tsv`, from
Wikidata (CC0; one query-service request for the items, then the API). The capital's time zone is that of the nearest
place in places.tsv. `countries_fixes.tsv` overrides single cells (the US languages); the script maps NL to the
Netherlands rather than the Kingdom. Gaps (no capital, area…) are printed. Last built 29 Oct 2026: 250 countries.

**hazard.tsv** (hazard number, English, German): the ADR's part 5 as gefahrgutshop.de publishes it
(`Gefahrgutshop-ADR_2021_Teil_5_Vorschriften_fuer_den_Versand.pdf`, the official Swiss translation) →
`pdftotext -layout` → `python3 build_hazard.py adr.txt hazard.tsv`. The English wording is in the script; it stops
if the two lists differ.

**un.tsv** (UN number, class, hazard numbers joined by "+", German, English): German Wikipedia "Liste der UN-Nummern"
as `wiki/de.wiki` and English "List of UN numbers 0001 to 0100" … "3501 to 3600" as `wiki/en_0001.wiki` …
(`index.php?title=…&action=raw`), then `python3 build_un.py wiki hazard.tsv un.tsv`. It prints the hazard numbers it
drops because the ADR doesn't have them.

**res/raw/timer_*.ogg**: `data/sounds/make_sounds.py` (sources in its docstring).

**ghs.tsv** (code, English, German, usual pictograms): the CLP regulation's current consolidated text from the EU
Publications Office (see `build_ghs.py`'s docstring for finding it), English and German XHTML, plus German Wikipedia
"H- und P-Sätze" for the pictograms: `python3 build_ghs.py clp_en.html clp_de.html hp.wiki ghs.tsv`.

**res/drawable-nodpi/ghs01…09.webp, adr_*.webp**: the GHS pictograms (`GHS-pictogram-*.svg`) and ADR danger labels
(`ADR_*.svg`) from Wikimedia Commons, public domain, rendered with Inkscape at 288 px and `cwebp -q 90`; 6.1 and 9A from
Commons' 500 px thumbnails of `Klasa_6.1_ADR.svg` and `ADR_9A.svg`; `adr_env` is GHS09 with a black border instead of red.

**unicode.tsv**, **unicode_blocks.tsv** (code point or run, name, general category, abbreviation, other names, HTML
entity, CLDR's English short name and keywords, the German ones; blocks: first, last, name): `UnicodeData.txt`,
`NameAliases.txt` and `Blocks.txt` from unicode.org/Public/17.0.0/ucd/, CLDR release-48's
`common/annotations/en.xml` and `de.xml` as `ann_en.xml`, `ann_de.xml`, and html.spec.whatwg.org/entities.json, all in
one folder; then `python3 build_unicode.py DIR unicode.tsv unicode_blocks.tsv` (© Unicode, Inc., Unicode License v3;
credited in the app). Runs named by their code point (CJK UNIFIED IDEOGRAPH-4E00) become ranges; the app names Hangul
syllables itself.

**airports.tsv**, **airport_details.tsv** (see `build_airports.py`'s docstring for the columns): OurAirports'
`airports.csv`, `runways.csv` and `airport-frequencies.csv` (davidmegginson.github.io/ourairports-data/, public domain) in
one folder, and the app's `assets/sun/places.tsv` for the time zones →
`python3 build_airports.py DIR ../../app/src/main/assets/sun/places.tsv airports.tsv airport_details.tsv`. Every airport,
airfield and seaplane base with an IATA or ICAO code, and heliports with scheduled flights.
Last built 25 Oct 2026: 11,374 airports, 11,879 runways, 20,494 frequencies.

**airlines.tsv**: Wikidata (CC0), the query in `airlines.rq` sent to query.wikidata.org/sparql with
`Accept: text/tab-separated-values` and the User-Agent "ArmyKnifeDataBuild/1.0 (build script)" (it may rate-limit
for a few minutes), then `python3 build_airlines.py wikidata.tsv airlines.tsv`. Last built 24 Oct 2026: 1,806 airlines.

**aircraft.tsv** (ICAO, IATA, model): English Wikipedia "List of aircraft type designators" (`index.php?title=…&action=raw`,
CC BY-SA 4.0) → `python3 build_aircraft.py aircraft.wiki aircraft.tsv`. Last built 24 Oct 2026: 283 types.

**marks.tsv** (ISO, country, nationality mark, the list's lines for it): English Wikipedia "List of aircraft registration
prefixes", its "Current allocations" table (CC BY-SA 4.0), fetched by `wiki_fetch.py` as MARKS.json →
`python3 build_marks.py MARKS.json names.tsv marks.tsv` (names.tsv from `java CountryNames.java`). The lines stay
in English, as the list has them. A row with two marks ("EI, EJ") gives one row each; Palau, Jersey's ZJ, DR Congo's
9Q and Vietnam's XV, missing from the article's current table, come from ICAO's list without lines. Last built 13 Nov
2026 from revision 1382438235: 253 marks.

**check_official.py** compares marks.tsv and ship_ids.tsv's MIDs and call series with the official lists (ICAO's
Supplement to Annex 7; ITU's MID and call sign series tables, which may be read but not shipped) and prints where they
differ: `python3 -I check_official.py names.tsv [WORK_DIR]`. Run it with the quarterly source check; fix a difference in
the builder (with a comment naming the official list), or add it to KNOWN with the reason it stays.

**ship_ids.tsv** (`mid` MID, `call` first and last call sign series, `eni` first and last ENI prefix; then ISO and English
name): English Wikipedia "Maritime identification digits", "ITU prefix" (the RR Appendix 42 table) and "ENI number"
(CC BY-SA 4.0), fetched by `wiki_fetch.py` as MID.json, ITU.json, ENI.json → `python3 build_ship_ids.py DIR names.tsv
ship_ids.tsv`. Names Java doesn't know are in `country_alias.py`, shared with build_marks.py. MMSI kinds (ITU-R M.585)
and the IMO check digit are in ShipIds.kt. Last built 13 Nov 2026: 294 MIDs, 314 call sign series, 56 ENI ranges.

**binsch_signs.tsv** + **binsch/*.webp** (inland waterway signs): the wording is BinSchStrO Anlage 7, Abschnitt I, as
gesetze-im-internet.de prints it (official work, quoted as it stands) → `python3 build_binsch_signs.py anlage_7.html
signs.tsv`; E.9 takes its 2012 corrected pictures, which the web text shows under E.5.9 (left out). Pictures:
where ELWIS's Downloadbereich Schifffahrtszeichen offers the sign in print quality (www.elwis.de, reuse allowed with
the source named), that picture (`binsch_elwis.tsv` maps the regulation's file to ELWIS's name); otherwise, and for the
variants ELWIS doesn't draw (A.1's lights and flags, A.9's lights, D.1, the pairs of A.10 and D.2), the regulation's own
JPEGs (normengrafiken, the files signs.tsv names), frame and "oder" text taken out, variants side by side cut apart →
`python3 build_binsch_pictures.py signs.tsv OFFICIAL_DIR ELWIS_DIR binsch_elwis.tsv binsch_signs.tsv binsch/` (Pillow,
cwebp); check a contact sheet after a rebuild.

**binsch_marks.tsv** + **binsch_marks/*.webp** (inland vessel marks) and **binsch_sounds.tsv** (inland sound signals):
BinSchStrO Anlage 3 and Anlage 6 as gesetze-im-internet.de prints them (official work), with the pictures both pages
show (normengrafiken, by file name, in IMG_DIR) → `python3 build_binsch_marks.py anlage_3.html anlage_6.html IMG_DIR
OUT_DIR`. Anlage 3: the legend and its notes, then per Bild its night pictures (left of the number), day pictures
(right of it) and the paragraphs. Anlage 6: the Vorbemerkung, then per signal its tones read from the wording (S, L, V,
B, "*" repeated), wording, meaning, who gives it and the paragraphs. Last built 13 Nov 2026: 72 Bilder (119 pictures),
34 signals.

**see_signs.tsv** + **see_signs/*.webp** (sea signs, buoys and sound signals): SeeSchStrO Anlage I as ELWIS prints it
(www.elwis.de, open data; gesetze-im-internet.de has the text but shows "(Abb.)" for the pictures), the page and its
pictures (by file name in IMG_DIR) → `python3 build_see_signs.py Anlage-I-node.html IMG_DIR OUT_DIR`. One row per piece in
the page's order (group, sign, text with " / " for the page's line breaks and each label joined to its value, pic).
Last built 13 Nov 2026: 48 signs, 123 pictures.

**kvr.tsv** + **kvr/*.webp** (lights, shapes and sound signals at sea): KVR Rules 20-37 as gesetze-im-internet.de prints
them (seestro_1972/regel_NN.html; official work). The KVR has no pictures; 28 come from the official licence catalogues on
ELWIS (SBF See "Spezifische Fragen See", SKS "Schifffahrtsrecht"; open data), each with the catalogue's own answer (SBF:
the first of the four answers, which is the right one; SKS: the first line of the model answer). `kvr_pictures.tsv`
(rule, catalogue, question) puts each under its rule → `python3 build_kvr.py RULES_DIR SBF_HTML SKS_HTML IMG_DIR
OUT_DIR kvr_en.tsv`; the last argument adds the U.S. Coast Guard's 27 drawings (public domain, the English app's
pictures) under their rules, with German captions from `kvr_en_de.tsv` (translated by us, marked "(übersetzt)"). GIFs go through RGBA onto white (a transparent colour scrambles in a straight RGB conversion). Last built
14 Nov 2026: 18 rules, 55 pictures (28 + 27).

**kvr_en.tsv** + **kvr_en/*.webp** (the English app's lights, shapes and sound signals): the COLREGs, Rules 20-37, as the
U.S. Coast Guard's Navigation Rules and Regulations Handbook prints them (edition 27 Oct 2022, public domain), from its
International pages with their drawings and captions → `python3 build_kvr_en.py handbook.pdf OUT_DIR` (mutool, cwebp).
A gap between text blocks is a drawing, the block under it its caption; captions' remarks on the U.S. Inland Rules
("Same for Inland …", "International only.") are left out. Last built 14 Nov 2026: 18 rules, 27 drawings.

**vhf.tsv** (VHF channels: channel, ship's transmit and receive MHz, conditions at sea, conditions inland): the
Bundesnetzagentur's VVSB (Verwaltungsvorschriften für Frequenzzuteilungen im See- und Binnenschifffahrtsfunk, Stand
31.08.2023; official work), tables 1.4.1 and 2.1.1 → `python3 build_vhf.py VVSB.pdf vhf.tsv` (pdftotext -raw; a condition
running over two lines is joined). The VVSB's own spelling stays ("Selekivruf"). Last built 13 Nov 2026: 59 channels.

**binsch_signs_en.tsv**, **binsch_marks_en.tsv** and **binsch_sounds_en.tsv** (the English app's inland waterway signs,
vessel marks and sound signals): the German tables above with every text in our English, from `binsch_en.tsv` (German →
English, one row per distinct German text) → `python3 -I build_binsch_en.py` (from the repo root). Same codes, numbers
and pictures as the German app: German waters follow the BinSchStrO, and the English app shows it, not UNECE's CEVNI
model code (© United Nations, used until 2026-12-03). A German text without a translation, or a translation no German
text uses any more, stops the build: after rebuilding the German tables, translate what changed. Paragraphs are
translated by rule ("§ 6.04 Nummer 4 Buchstabe a" → "§ 6.04 no. 4 (a)"). Eleven pictures have German words drawn in:
A.11, B.10, E.1 and Anlage 3's eight key symbols; the builder writes English copies (`binsch/en_*.webp`,
`binsch_marks/en_*.webp`; Liberation fonts) and the English rows name those. All eleven are the regulation's own
pictures, none from ELWIS. Last built 3 Dec 2026: 94 signs, 72 figures, 34 sound signals.

**elements.tsv** (number, symbol, English, German, mass, PubChem group, state with `*` when only expected, melting and
boiling point °C, density g/cm³, electron configuration, year discovered): PubChem's periodic table
(`pubchem.ncbi.nlm.nih.gov/rest/pug/periodictable/CSV`) and German Wikipedia "Liste der chemischen Elemente"
(`index.php?title=…&action=raw`, for the German names only) → `python3 build_elements.py pubchem.csv elements.wiki elements.tsv`.
It stops if the two disagree on a symbol.

**electronegativity.tsv**: from the IQB/KMK "Mathematisch-naturwissenschaftliche Formelsammlung" (Stand 04.01.2024),
accessible editions, `calc-specs/Formelsammlung_barrierefrei.zip` (not committed). With `pandoc` on the path:
`python3 build_formulas.py ../../calc-specs/Formelsammlung_barrierefrei.zip ../../app/src/main/assets/lookup`. Only the
electronegativity values are shipped (Elements tab): the formula collection itself was removed with the school-helper rebuild,
so delete the `formulas.tsv` and `formula_tables.tsv` the script also writes. `formulas_fixes.tsv` and `formulas_solve.tsv`
are its inputs.

**letterfreq.tsv** (letter, English %, German %): English Wikipedia "Letter frequency" (`index.php?title=Letter_frequency&action=raw`,
CC BY-SA 4.0), its table of other languages (English after Lewand, German after Beutelspacher) →
`python3 build_letterfreq.py letterfreq.wiki letterfreq.tsv`. The cipher guesser ranks its readings by these.

Battery sizes (`Batteries.kt`) are typed in from English Wikipedia "List of battery sizes" (CC BY-SA 4.0); braille
(`Braille.kt`) follows German Wikipedia "Brailleschrift" (code table for German) and English "English Braille".

The IPA (`Ipa.kt`) is typed in from the IPA chart (International Phonetic Association, revised 2020, CC BY-SA 3.0):
its letters and marks, English names from each letter's cell (voicing, place, manner; vowels height, backness,
rounding). German names are German Wikipedia's "Liste der IPA-Zeichen" (`index.php?title=Liste_der_IPA-Zeichen&action=raw`,
CC BY-SA 4.0), the second column of each row; ⱱ, missing there, from its article "Stimmhafter labiodentaler Flap". The
keyboard's long-press lists follow SIL's IPA keyboard (github.com/keymanapp/keyboards, `release/sil/sil_ipa/source/
sil_ipa.keyman-touch-layout`, MIT), kept to the chart's letters, its Shift small capitals folded in.

**school.json**, **school_bruch.jpg**: the Formelsammlung's school helper (Mathe, Physik, Chemie). Built from the
working files in `school/` (see `school/README.md`); every text in it is quoted word for word from a pinned source or
translated from OpenStax, never written by hand.

**colours.tsv** (system, code, English name, German name, `#RRGGBB`):
`python3 data/lookup/build_colours.py` from the repo root fetches the sources and writes
`app/src/main/assets/lookup/colours.tsv`. It checks every name and hex and the counts of 216 RAL Classic, 148 CSS and
949 xkcd colours. The app never fetches these sources. Last built 17 Nov 2026.

- RAL Classic hex values and German names: [German Wikipedia, "RAL-Farbe"](https://de.wikipedia.org/wiki/RAL-Farbe), revision 270348504; English names: [English Wikipedia, "List of RAL colours"](https://en.wikipedia.org/wiki/List_of_RAL_colours), revision 1369650571 (CC BY-SA 4.0).
  Both pages call the values approximations. English Wikipedia's hex values differ (121 of 216; RAL 6037 and 6038 are far off) and are not used. The values are the owner's choice over RAL's own list, which says its values need a user agreement with RAL gGmbH.
- CSS named colours: [W3C CSS Color Module Level 4, 29 October 2026](https://www.w3.org/TR/2026/CRD-css-color-4-20261029/) (Copyright © 2026 World Wide Web Consortium, [W3C Document License](https://www.w3.org/copyright/document-license-2023/)).
- xkcd names and RGB values: [xkcd color survey, rgb.txt](https://xkcd.com/color/rgb.txt) (CC0, stated in the file's header). All 949 names are kept, the rude ones too.

**banks.tsv** (list, code, name, postcode, place, country, BICs): `python3 build_banks.py blz.csv oenb.csv six.csv banks.tsv`, from the
Bundesbank's Bankleitzahlen CSV (bundesbank.de, "Download Bankleitzahlen"; new every three months), the OeNB's SEPA-Verzeichnis
(oenb.at/docroot/downloads_observ/sepa-zv-vz_gesamt.csv) and the SIX Bank Master
(api.six-group.com/api/epcd/bankmaster/v3/bankmaster_V3.csv). The dates in `banks_source` are written by hand: change them with the data.

**iban_formats.tsv** (country, length, fields): `python3 build_iban.py iban.json iban_formats.tsv`, from English Wikipedia
"International Bank Account Number" (the API's raw answer), whose table follows SWIFT's IBAN Registry.

**isbn_ranges.tsv** (prefix, group, rules): `python3 build_isbn.py RangeMessage.xml isbn_ranges.tsv`, from
isbn-international.org/export_rangemessage.xml. The agency's terms don't allow reproducing the file, so the file itself isn't
shipped: only its facts, the ranges and the groups' names, in a table of our own. python-stdnum ships the same facts
(`stdnum/isbn.dat`, generated from this file, LGPL-2.1+), and Debian carries it in main with no exception for that data
(checked 2026-12-04). The date in `isbn_source` is written by hand.

**isbn_publishers.txt** (prefixes, then names; see the script's docstring), from two sources (both CC0):
1. `isbn_publishers.rq` sent to query.wikidata.org/sparql with `Accept: text/tab-separated-values` and the User-Agent
   "ArmyKnifeDataBuild/1.0 (build script)", saved as `wikidata.tsv` (property P3035).
2. The German National Library's title dumps, `dnb_all_dnbmarc_YYYYMMDD.{1..5}.mrc.gz` from data.dnb.de/DNB/ (about 14 GB; last 20261013, kept
   outside the repo in `~/lab/dnb-titles`, never committed) → `python3 scan_dnb_publishers.py isbn_ranges.tsv dnb_counts.json FILES…`.

Then `python3 build_isbn_publishers.py wikidata.tsv dnb_counts.json isbn_ranges.tsv isbn_publishers.txt`. Wikidata's name wins where it has one; the DNB
fills in group 978-3 by the rules in the script's docstring. Coverage is good for German-language publishers with a few books, not for
self-publishers. The dates in `isbn_source` are written by hand.

**enumbers.tsv** (code, German name, English name, classes, ADI, note, struck, footnote in German and English, other names):
`python3 build_enumbers.py reg_de.html reg_en.html additives.json enumber.json enumbers.tsv`. Numbers, names and whether an additive may be used come
from Regulation (EC) No 1333/2008's consolidated text (see the script's docstring for finding it; last 02008R1333-20260818), Annex II Part B. Classes,
ADI and notes come from the raw API answers for German Wikipedia "Liste der Lebensmittelzusatzstoffe" and the names off the list
also from English Wikipedia "E number" (revisions pinned in `data/sources.tsv`), in the articles' words with the markup taken off. The article gives no date for its ADI values,
and its notes may lag the regulation. To update the revisions, run `python3 -I data/preview_rebuild.py enumbers --apply`: it rebuilds the file (and refuses unless the pinned revisions still build the shipped file exactly), moves the pins, regenerates `data/SOURCES.md` and writes the German article's revision date and the regulation's date into the `enumbers_source` credit texts (it stops if a text no longer has its place for them).

**Previewing a Wikipedia update** (recipes `plates`, `enumbers`, `letterfreq`, `iban`, `alphabets`, `shipids`, `elements`, `un`, `ghs`, `scripts`): when `data/check_sources.py` reports a `wiki-*` page as CHANGED or
ADVISORY, run `python3 -I data/preview_rebuild.py plates` or `enumbers`. It builds twice, once with every Wikipedia page at the
revision pinned in `data/sources.tsv` and once at the latest revision, and prints the difference. Downloads are cached by
revision ID in `data/lookup/raw/preview/`. For plates the KBA, DVLA, INSEE and ISTAT inputs are empty stand-ins, so the
diff covers only what Wikipedia drives.

**Merging a Wikipedia update into plates.tsv**: `python3 -I data/lookup/merge_plates.py` (dry run) and `--apply`. It takes the
difference between the builds on the pinned and on the latest revisions (see above) and applies it to the shipped file by
sign and code, keeping coordinates and area IDs, and moves the pins in `data/sources.tsv`. A shipped row that a later step
changed is reported as a conflict, not overwritten. New rows get what the later steps would add: a Russian row the area and dot of
its subject's first number (what `plate_areas.py` does by name), any other row a dot from `plate_coords.py` (GeoNames' country file,
cached in `data/lookup/raw/preview/geonames/`). `--keys SIGN:CODE,...` does that for rows already in the file. The full file still cannot be rebuilt in one go: the KBA, DVLA, INSEE and ISTAT inputs are not stored.

Recipes whose pinned build reproduces the shipped asset exactly (all but `plates`) take `--apply`: it moves the pins when the
latest revisions build the same file, and writes the new file when they don't. `ghs` builds with the consolidated CLP regulation in force today (`eurlex_latest` ignores versions dated in the future, which are reported
as "applies from") and records it as `eu-clp`'s version. `scripts` reads its pinned revisions from `data/sources.tsv`. The battery table is
typed by hand: `python3 -I data/preview_rebuild.py tablediff wiki-batteries` lists the table rows that differ between the pinned and the latest
revision (marking those the app names), and with `--apply` moves the pin only if none did.

**Provenance of the source check**: `data/check_sources.py` compares upstream with a fingerprint. For content-hash sources the
builders that read a downloaded file (`build_isbn.py`, `build_banks.py`, `build_emergency.py`, `build_calling_codes.py`,
`build_elements.py`, `build_vhf.py`, `build_kvr_en.py`) call `provenance.record(ID, file)`, which stores
the SHA-256 of the file they built from in `data/sources_state.json` — commit it with the rebuilt asset. For a hand-made asset
run `python3 -I data/check_sources.py --record ID=FILE` with the file you transcribed from. Previews never record. A baseline
note in `data/sources.tsv` says where a fingerprint comes from: recorded by a build, verified (a fresh build equals the shipped
asset), or taken on a later day. Offline tests: `python3 -I data/test_check_sources.py`.

**Refreshing Poland's areas alone**: `~/lab/plz-streets/.venv/bin/python -I refresh_poland.py [--apply]` (needs pyshp and pyproj). It
downloads GUGiK's PRG zip, builds the Polish powiats with `plate_areas.py`'s simplification (`areas_geom.py` holds the shared
functions; a test keeps the copies identical), compares them with the shipped `PL:` entries in `areas.bin`, and with `--apply`
replaces only the changed ones and their km² in `areas.tsv`. Run it when the `pl-outline` check reports CHANGED. The first run
(2026-11-19) found 324 of 380 outlines byte-identical to the shipped build and 56 corrected by GUGiK (at most 0.2 % in area).

**hazard.tsv and un.tsv**: `python3 -I data/preview_rebuild.py hazard` (and `--apply`) builds the hazard identification numbers from the ADR's part 5, which
is in Band II of ASTRA's Swiss German translation (UNECE itself refuses automated access); the row `adr-hazard` hashes that PDF and
`adr-edition` reminds of the next edition. ADR 2025 dropped number 78. `un.tsv` takes its hazard numbers from German Wikipedia's UN list and
keeps only those in `hazard.tsv`; `build_un.py`'s `ADR_FIXES` holds the values the ADR's Table A (column 20) has where Wikipedia is stale
(UN 2977 and 2978: 768). `python3 -I data/preview_rebuild.py un --apply --force-asset` rebuilds it when `hazard.tsv` has changed on purpose.
