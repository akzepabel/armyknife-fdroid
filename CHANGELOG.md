# Changelog

What changed in each minor version of Army Knife. Builds within a version are numbered by date
(`1.5-20261031.2`) and aren't listed one by one.

## 2.2 (2026-11-14)

- **Timer: Pomodoro.** + now offers Timer, Egg timer and Pomodoro. A Pomodoro runs work and break rounds
  (25 / 5 min, a 15 min long break after 4 rounds, all changeable) as a card in the list, coral while you
  work and green on a break; a short chime marks each change and the next phase starts by itself.
- **Flashlight: Sign.** Type a text and show it huge across the screen, e.g. a name at the airport: landscape,
  full brightness, four colours, still or as scrolling text; tap it to turn it round or change the colour.
- **Compass** holds a steadier bearing while you turn or tilt the phone and warns when the magnetic field is disturbed.
- **Notfall** is now a tool of its own: the emergency-call page with your location, the emergency numbers at
  home and abroad, and what to say when you call 112 or the poison centre.
- **Schifffahrt**, a new section under Unterwegs:
  - Signal flags, semaphore and the code book moved here from Flags.
  - **Ship IDs:** an MMSI shows its country and what kind of station it is; IMO and ENI numbers are checked;
    call signs show their country.
  - **Inland waterways:** all waterway signs, the lights and shapes vessels show by night and by day, and the
    sound signals, which you can play.
  - **At sea:** signs and buoys (lateral, cardinal and other marks with their colours, topmarks and lights),
    the lights and shapes of vessels with pictures for each rule, the sound signals (to play) and the VHF
    channels with what each may be used for.
  - Pictures and wording come from the official regulations (BinSchStrO, SeeSchStrO, KVR, Bundesnetzagentur,
    ELWIS); in English, the inland waterways in our translation of the German regulation and the collision rules
    as the U.S. Coast Guard prints them.
- **Luftfahrt:**
  - A picker for its lists: all, airports, airlines, aircraft types, nationality marks; each can be searched
    or browsed whole.
  - Aircraft nationality marks: type a registration (D-EABC, HB-JNA, N12345) or a country to see whose it is.
- **Fingeralphabet** (DGS and ASL) is now a section of its own under Sprache, and its signs show again: since
  1.11 the pictures were missing from the released app.

## 2.1 (2026-11-07)

- **QR Codes** (was Codes), with a new picture:
  - The camera stays on screen after a scan; the result opens as a sheet over it. Tap the picture or swipe the
    sheet down to scan again.
  - What the code holds comes first: a link's domain above the full address, a Wi-Fi network's name, security
    and password (hidden until you tap the eye), a contact's fields; the raw text is always shown. One small
    button for the action, Copy and Share as icons.
  - Book barcodes show the ISBN tool's result right there.
  - EAN and UPC show grouped digits and whether the check digit is right.
  - GS1 codes on food and medicine packs show their fields: GTIN, batch, serial number, best-before and use-by
    dates, weight, count, price. GS1 DataBar (fruit and vegetables) is read too.
  - German medicine packs: the PZN barcode and the securPharm code (PZN, batch, use-by date, serial number).
  - Torch as a small button on the camera, pinch to zoom, double-tap for 2×, tap to focus. The Colours camera
    has the same controls.

## 2.0 (2026-11-07)

Army Knife 2.0 rounds off the 1.11 work from the same day (Codes, look up from other apps, typo-tolerant
search, feedback by mail) with:

- **Back up your data:** Settings → Allgemein → Daten sichern exports spots, counters, Decide lists, timers,
  world clock cities, the Codes history, the home layout and your settings as one file, and imports it on
  another phone (add to what's there, or replace it). Typed input, search text and caches stay on the phone.
- **Signalbuch** has the rest of Pub. 102: distress signals, the table of lifesaving signals (as the book's
  pages, zoomable), radiotelephone procedures, the spelling table and the US/Russia appendix, whose groups also
  decode. The complement tables no longer crash at the medical tables (M-1 to M-3) and the UV table; they are
  compact now, the medical ones have their own part, and Table M-1 shows the book's two figures of the body.
- **Ort merken:** the arrow to a stored place holds steady: it no longer jumps with GPS scatter, coarse
  Wi-Fi or cell fixes or a trembling hand, and turns smoothly.

## 1.11 (2026-11-07)

- **Alphabets** redesigned as three tabs, each going one way:
  - Lesen: the letters are a keyboard at the bottom, with each key's Latin letters; hold a key for its name. What
    you type or paste reads in Latin letters underneath.
  - Schreiben: type Latin on the phone's keyboard and see it in the other script.
  - Tabelle: the whole alphabet with Latin letters and names.
  - Pasted text goes to the tab it belongs to; the language list is grouped, with a sample letter on each row.
  - Russian: choose the transliteration (Duden, BGN/PCGN, ISO 9 or the passport system, ICAO). Duden now writes
    Chruschtschow, not Chruschtschjow.
  - Tabelle shows each letter's sounds in IPA (from each alphabet's Wikipedia article), the name under the Latin.
- **Flags:** the finger alphabets (DGS, ASL) moved here from Alphabets; the top switch is now a list. Text |
  Tabelle lists every flag with its meaning, every semaphore sign and every hand sign.
- **Signalbuch:** Entschlüsseln | Tabelle; the Tabelle holds the whole code book (2,093 groups) by part, with a
  letter to jump to; tap a group to decode it.
- **Codes,** a new tool: scan QR codes and barcodes with the camera or from a photo, keep a history, and create
  your own QR codes.
- **Look up from other apps:** share text to Army Knife, or select text and pick "In Army Knife nachschlagen".
- **Search** forgives small typos and plurals. Home can list tools in the order you last used them
  (Settings → Startseite → Reihenfolge).
- **Feedback:** About has Feedback by mail, Send crash log (kept on the phone, never sent by itself) and What's
  new. Look up cards and the Formelsammlung have "Report an error".
- **Contrast:** tool colours and Formelsammlung errors are darker where white text was hard to read.

## 1.10 (2026-11-07)

- **Formelsammlung** is now a school helper with the tabs Mathe · Physik · Chemie · Elemente and one search over all
  of them (elements too). The IQB collection, its solve sheet, the Tables tab and the Wikipedia guide are gone; the
  periodic table stays as it was.
  - 158 topics, from Bayern Gymnasium maths, physics and some chemistry, each with its formula box and, for
    geometry, a sketch.
  - Text quoted word for word from school-level Wikibooks books and ZUM Unterrichten (pinned versions, with
    credits; "gekürzt" where passages are left out), or translated from OpenStax and marked as such, with the
    English original to unfold. Topics without a text show a legend with units.
  - Everything in English too: OpenStax text, English formula boxes and legends.
  - Selbst rechnen with the full Rechenweg for eight kinds of task: quadratic equations (abc-Formel), biquadratic
    equations, vertex form, derivative of a polynomial, Kurvendiskussion, dot product and angle, balancing
    reaction equations, molar mass and amount of substance.

## 1.9 (2026-11-03)

- **Language:**
  - Alphabets: fingerspelling in German (DGS) and American (ASL) sign language: typed text shows as hand pictures.
  - Alphabets: Japanese Hiragana and Katakana, Korean Hangul, Georgian and Armenian, with keys and Latin reading
    (Hepburn, Revised Romanization, the Georgian national system, ISO 9985).
  - Flags, a new section: the international signal flags with their single-flag meanings, and semaphore, each
    turning typed text into a row of signals.
- **Converter:** more to compare with: A4 sheet, tennis and handball courts, Vatican City, Lake Constance, Berlin,
  Luxembourg, Wales and Germany; giraffe, blue whale, Cologne Cathedral, Eiffel Tower, equator and Earth–Moon;
  bathtub and Olympic pool; VW Beetle, elephant, blue whale and Eiffel Tower by weight. 1 Saarland is 0.99 Luxembourg.
- **Dates:** school holidays, a new Ferien tab: two states compared over a school year (a bar per state and day, the days
  both are off), each holiday side by side, and the next ones on Today; KMK calendars 2025/26 to 2028/29 (build 1.9-20261103.4).
- **Dates:** a school year now runs from its first school day to the next one, so it ends with its own summer holidays;
  holidays are named after the first state ("Ostern", "Frühjahr", "Himmelfahrt", "Pfingsten"), the other state only
  where it differs (build 1.9-20261103.5).
- **Dates:** a new first tab, Today: day of the year, quarter, month and ISO week, each with how far through it is; the
  next public holiday (nationwide, or the chosen state's) and the next solstice or equinox; today's date in the Jewish,
  Islamic (Umm al-Qura) and Julian calendars, and on opening the list in the Persian, Chinese, Ethiopian, Coptic,
  Indian, Buddhist and Japanese ones (ICU) (build 1.9-20261103.3).
- **Countries:** every country shows its flag, in the list and on its page, at the flag's own ratio, from the Wikimedia
  Commons file Wikidata names (build 1.9-20261103.2).

## 1.8 (2026-11-01)

- **Care symbols:** 77 symbols instead of 25: the full set after ISO 3758:2023, North American labels and a few older marks.
  Ironing limits are now 210, 160 and 120 °C.
- **ISBN:**
  - The start of a number already shows its country or language and publisher, and about 33,000 publisher prefixes have names,
    some 25,000 of them German-language.
  - A publisher's or country's name finds its prefix.
  - A book's link opens the national library of its country or language, or WorldCat where there's none to link to.
- **E numbers:** 381 additives. Numbers, names and authorisation follow the EU regulation as of 18 August 2026; classes, ADI and
  notes are German Wikipedia's.
- **Colours:** all 949 names of the xkcd survey.
- **Search:** Look up's and home's search no longer hold up the screen while typing.
- **Colours:** white balance for photos and the camera: tap something white or grey and the picture is corrected, and
  colours are read from the corrected picture. Camera and Photo get a bigger picture, with the values one scroll below it.
- **Sun:** the Night tab shows shooting stars: the showers active that night, the next big peak, and a list of the year's
  peaks with the radiant's height and the moon on that night. Showers from the International Meteor Organization's calendar.

## 1.7 (2026-10-31)

- **Household** gains three sections, and home search answers their numbers:
  - Banks: one field reads an IBAN (check digits and fields for 89 countries) or a BIC, or searches the banks of Germany,
    Austria and Switzerland by name, town or code. Nothing typed is saved.
  - ISBN: check digit, group, publisher's part, ISBN-10 and -13, and a link to the German National Library's search.
  - E numbers: 374 additives with classes, ADI and German Wikipedia's note, by number, name or class.

## 1.6 (2026-10-31)

- **Look up** splits into four tools on the home screen, each with its own picture:
  - Travel: emergency numbers, number plates, countries, aviation, Beaufort.
  - Language: spelling, alphabets, IPA, Morse, ciphers, Unicode.
  - Household: care symbols, clothing sizes, paper sizes, batteries, hazard signs.
  - Formulas: opens directly.
  - They take Look up's place on the home screen, or stay hidden if it was hidden. A shortcut pinned earlier still opens
    all sections, and search still finds everything.
- **Countries:** the two long sentences on how to dial are gone; the card keeps the calling code.

## 1.5 (2026-10-31)

- **Sun:** the page splits into Day and Night tabs and opens on Night while the sun is down.
  - Night: the night on one chart with the dark hours without moon, the five planets with their rise, set, height,
    brightness and constellation, sky events (close meetings, oppositions, Mercury and Venus at their farthest from
    the sun, Earth's nearest and farthest, transits) and lunar eclipses.
  - Day: dawn to dusk on the day card, solar eclipses, a sun path dial that shows when the sun is on any side (by touch
    or compass), and why solar noon isn't 12:00, with the distance to the sun.
  - The year: the analemma, the clock's extremes, and Earth's closest and farthest dates.
  - The season card compares its day length with today's.
- **Colours:** a new tool to pick, type, search and sample colours, with RAL, CSS and xkcd names.

## 1.4 (2026-10-30)

- **IPA keyboard:** a Look up section with QWERTY or QWERTZ keys, chart letters on long press, a cursor for editing the
  transcription, a chart and a recording of each letter.
- **Formulas:** the Formelsammlung becomes an explained guide by subject and topic, with examples, limits, symbols and
  everything a topic needs to work out. German only, from pinned sources.

## 1.3 (2026-10-29)

- **Eclipses:** in date order, a card per year, with each eclipse's course as seen from your place.
- **Formelsammlung:** quantities and units, one card per quantity.
- **Countries:** a light almanac with map, capital and its time, inhabitants and area with comparisons, currency,
  languages, driving side and time zones.
- **Number systems:** counting rods, Chinese, Egyptian, Babylonian and Maya numerals, each with its own keypad.
- **Converter:** a football pitch and Saarland as area yardsticks.
- **Ciphers:** runes, Ogham and Egyptian hieroglyphs.
- **Unicode:** the picked character in a panel above its block's grid.
- Tall entries in Countries, Aviation and Unicode get their own page.

## 1.2 (2026-10-28)

- **Home search:** a field above the tiles that answers as you type: sums, conversions, a place's time, tools and
  Look up entries.
- **Look up:** Braille, Aviation (airports, airlines, aircraft types), Batteries and Elements; Ciphers to decode, encode or guess; pictures for each section;
  lists whose result card folds as they scroll and never jump when you tap.
- **Formelsammlung:** the Elements section grows into a formula collection with tables, and works a formula out for any
  of its quantities.
- **Converter:** number systems, typed in any base, Roman numerals included.
- **Morse:** a Receive tab: type, tap on one key, or listen with the microphone.
- **Eclipses:** a list for your location on the Sun page.
- **Level:** two-step calibration. **Currencies:** in the home search, and large amounts display better.
- **Tool pictures** on the home tiles, and the design rules in DESIGN.md applied across the screens.
- Fixes to formula solving, calculation and app lifecycle.

## 1.1 (2026-10-22)

- **Mirror and Magnifier:** share the frozen picture.
- **Share** sits right beside the dropdown on picker screens.
- **Kitchen:** Ingredients is cups to grams only.

## 1.0 (2026-10-21)

The first version: a modern rebuild of the classic Android utility app, in English and German.

- **Tools:** flashlight, timer with egg timer, stopwatch, calculator with Everyday, School and Finance pages, converter
  with sizes and opt-in currencies, compass with position, level, ruler, magnifier, mirror, counter, decide, world clock,
  dates, money, spots, sun with moon and seasons, sound meter and kitchen.
- **Look up:** spelling alphabets, care symbols, emergency numbers, number plates, Morse, countries, Beaufort, alphabets,
  paper and clothing sizes.
- **Home:** tool tiles to arrange, home-screen widgets and shortcuts; dark mode and a language switch.
- Copy and share at every result.
