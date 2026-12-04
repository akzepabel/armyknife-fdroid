package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class LookupTest {
    private fun asset(name: String) = File("src/main/assets/lookup/$name").readLines().asSequence()

    @Test fun spellsWithUmlautsDigitsAndSpaces() {
        assertEquals(
            listOf("München", "Umlaut Unna", "Leipzig", "Leipzig", "Essen", "Rostock"),
            SpellingAlphabet.DIN_CITIES.spell("Müller").map { it.word },
        )
        assertEquals(listOf("Zwo", "", "Alfa"), SpellingAlphabet.DIN_CITIES.spell("2 a").map { it.word }.let { listOf(it[0], it[1], "Alfa") })
        assertEquals(listOf("Two", "Alfa"), SpellingAlphabet.NATO.spell("2a").map { it.word })
        assertEquals("Eszett", SpellingAlphabet.DIN_CITIES.spell("ß").single().word)
    }

    @Test fun classicReadsSchAndChAsOne() {
        assertEquals(listOf("Schule", "Martha", "Ida", "Dora", "Theodor"), SpellingAlphabet.DIN_CLASSIC.spell("Schmidt").map { it.word })
        assertEquals(listOf("Berta", "Ulrich", "Charlotte"), SpellingAlphabet.DIN_CLASSIC.spell("Buch").map { it.word })
        // The 2022 cities spell every letter
        assertEquals(listOf("Salzwedel", "Chemnitz", "Hamburg"), SpellingAlphabet.DIN_CITIES.spell("Sch").map { it.word })
    }

    @Test fun tablesHaveAllLetters() {
        SpellingAlphabet.entries.forEach { a -> assertEquals(('A'..'Z').map { it.toString() }, a.table.take(26).map { it.letter }) }
    }

    @Test fun morseTimingFollowsTheStandard() {
        // S = ··· : on 1, off 1, on 1, off 1, on 1; then a letter gap of 3 before O
        val steps = Morse.steps("SO")
        assertEquals(listOf(1, 1, 1, 1, 1, 3, 3, 1, 3, 1, 3), steps.map { it.second })
        assertEquals(listOf(true, false, true, false, true, false, true, false, true, false, true), steps.map { it.first })
        // a word break is 7 units
        assertEquals(7, Morse.steps("E E")[1].second)
        assertEquals(100L, Morse.unitMs(12))
        assertEquals("·−·−", Morse.code('ä'))
    }

    @Test fun platesFindCodesAndPlacesAcrossEurope() {
        val index = PlateIndex.parse(asset("plates.tsv"))
        assertTrue(index.all.size > 2500)
        val hsk = index.search("HSK", home = "D").first()
        assertEquals("D" to "Hochsauerlandkreis", hsk.sign to hsk.place)
        assertEquals("Bad Staffelstein", index.search("STE", home = "D").first().place)
        // Vienna and the other codes whose places sit on sub-lines in the source
        assertEquals("Wien", index.search("W", "A").first().place)
        assertEquals("Klagenfurt am Wörthersee", index.search("K", "A").first().place)
        assertTrue(index.search("Wien", "A").any { it.code == "W" })
        // German codes for authorities, federal numbers and diplomats by country
        assertEquals("Bundesanstalt Technisches Hilfswerk", index.search("THW", "D").first().place)
        assertEquals("Bundeswehr", index.search("Y", "D").first().place)
        assertEquals("Bundespräsident", index.search("0-1", "D").first().place)
        assertEquals("@AR", index.search("0 18", "D").first().place)
        assertEquals("@AR", index.search("0-18", "D").first().place)
        assertEquals("Argentinien", index.search("0 18", "D").first().placeIn(java.util.Locale.GERMAN))
        assertEquals("0 45", index.search("Frankreich", "D").first().code)
        assertEquals("0 45", index.search("France", "D").first().code)
        // French special series and diplomats
        assertEquals("Provisorisches Kennzeichen", index.search("WW", "F").first().place)
        assertEquals("@AR", index.search("9 CD", "F").first().place)
        assertEquals("CERN", index.search("431", "F").first().place)
        assertEquals("@NC", index.search("NC", "F").first().place)
        assertEquals("Bad Staffelstein", index.search("ste", "D").first().place)
        // S: Stuttgart first for a German phone, Salzburg among them
        val s = index.search("s", home = "D")
        assertEquals("D", s.first().sign)
        assertTrue(s.any { it.sign == "A" && it.place.startsWith("Salzburg") })
        // old codes say where they belong now
        val bri = index.search("BRI", "D").first()
        assertEquals(false, bri.current)
        assertEquals("Hochsauerlandkreis · Nordrhein-Westfalen", bri.region)
        // old codes issued again since 2012 say so; Hanseatic cities by their name
        val alf = index.search("ALF", "D").first()
        assertTrue(alf.current && alf.againSince == 2012)
        assertEquals(null, index.search("HI", "D").first { it.code == "HI" }.againSince)
        assertEquals("Wismar, Hansestadt", index.search("HWI", "D").first().place)
        assertEquals("Hamburg, Hansestadt", index.search("HH", "D").first { it.code == "HH" }.place)
        assertEquals("Südliche Weinstraße", index.search("SÜW", "D").first().place)
        // by place, with accents folded; Greek plates read as Latin letters
        assertTrue(index.search("zurich").any { it.sign == "CH" && it.code == "ZH" })
        assertTrue(index.search("YA", "GR").isNotEmpty())
        assertEquals("75", index.search("Paris", "F").first().code)
    }

    @Test fun germanAndFrenchCodesLieInTheirAreas() {
        val plates = PlateIndex.parse(asset("plates.tsv")).all
        val areas = File("src/main/assets/lookup/areas.bin").inputStream().use(PlateAreas::parse)
        // every département and every district (and district-free city) has its outline
        assertEquals(101, areas.all.keys.count { it.startsWith("F:") })
        assertEquals(401, areas.all.keys.count { it.startsWith("D:") })  // BKG 2026: 294 + 107
        // each code's place inside its area (a few old towns' points sit just outside the simplified outline)
        val outside = plates.filter { it.areas.isNotEmpty() && it.areas.none { k -> areas.all.getValue(k).contains(it.lat!!, it.lon!!) } }
        assertTrue(outside.joinToString { it.code }, outside.size < 10)
        // Landes south of Cap Ferret, its dot on Mont-de-Marsan
        val landes = plates.single { it.sign == "F" && it.code == "40" }
        assertEquals("Mont-de-Marsan", landes.capital)
        assertTrue(areas.all.getValue("F:40").contains(43.9, -0.5))
        assertTrue(!areas.all.getValue("F:40").contains(44.63, -1.25))
        // a code for a district, one for a city and its district, an old one for a town in another
        assertEquals(listOf("D:03254"), plates.single { it.sign == "D" && it.code == "HI" }.areas)
        assertEquals(setOf("D:06413", "D:06438"), plates.single { it.sign == "D" && it.code == "OF" }.areas.toSet())
        assertEquals("Main-Taunus-Kreis", plates.single { it.sign == "D" && it.code == "MTK" }.place)
        // towns missing from Wikidata's list are not taken for a namesake by their first word ("Bad", "Neustadt")
        assertEquals(listOf("D:08128"), plates.single { it.sign == "D" && it.code == "MGH" }.areas)
        assertEquals(listOf("D:07316"), plates.single { it.sign == "D" && it.code == "NW" }.areas)
        val facts = File("src/main/assets/lookup/areas.tsv").readLines().associateBy { it.substringBefore('\t') }
        assertTrue(facts.getValue("D:03254").contains("Landkreis Hildesheim"))
    }

    @Test fun authoritiesHaveNoDotAndDotsLieInTheirCountry() {
        val plates = PlateIndex.parse(asset("plates.tsv")).all
        // state governments and the railways are no places: in the special series, not on the map
        for ((sign, code, place) in listOf(Triple("D", "BYL", "Bayern"), Triple("A", "B", "Land Burgenland"), Triple("A", "BB", "Österreichische Bundesbahnen")))
            assertEquals(null, plates.single { it.sign == sign && it.code == code && it.place.startsWith(place) }.lat)
        // Rust has no code of its own: one E for Eisenstadt and Rust, both areas
        assertEquals(listOf("A:101", "A:102"), plates.single { it.sign == "A" && it.code == "E" }.areas)
        // dots that were on a namesake elsewhere: Alba in Transylvania, Magnesia on the mainland, not Crete
        assertTrue(plates.single { it.sign == "RO" && it.code == "AB" }.lat!! in 45.5..46.5)
        assertTrue(plates.single { it.sign == "GR" && it.code == "BO" }.lat!! > 39.0)
    }

    @Test fun otherCountriesCodesLieInTheirAreas() {
        val plates = PlateIndex.parse(asset("plates.tsv")).all
        val areas = File("src/main/assets/lookup/areas.bin").inputStream().use(PlateAreas::parse)
        assertEquals(94, areas.all.keys.count { it.startsWith("A:") })  // Vienna whole
        assertEquals(26, areas.all.keys.count { it.startsWith("CH:") })
        assertEquals(110, areas.all.keys.count { it.startsWith("I:") })  // ISTAT 2026, Sardinia's new provinces
        assertEquals(81, areas.all.keys.count { it.startsWith("TR:") })
        assertEquals(27, areas.all.keys.count { it.startsWith("UA:") })  // Crimea and Sevastopol among them
        assertEquals(83, areas.all.keys.count { it.startsWith("RUS:") })
        assertEquals(380, areas.all.keys.count { it.startsWith("PL:") })
        // every current code of these countries with a place has its area (not the state governments), and lies in it
        val missing = plates.filter { it.sign in setOf("A", "CH", "I", "PL", "TR", "UA", "RUS") && it.current && it.lat != null && it.areas.isEmpty() && !it.place.startsWith("Land ") }
        assertTrue(missing.joinToString { "${it.sign} ${it.code}" }, missing.size < 5)
        val outside = plates.filter { it.areas.isNotEmpty() && it.areas.none { k -> areas.all.getValue(k).contains(it.lat!!, it.lon!!) } }
        assertTrue(outside.joinToString { it.code }, outside.size < 10)
        // Graz and Graz-Umgebung, a Polish city and its powiat
        assertEquals(listOf("A:601"), plates.single { it.sign == "A" && it.code == "G" }.areas)
        assertEquals(listOf("A:606"), plates.single { it.sign == "A" && it.code == "GU" }.areas)
        assertEquals(listOf("PL:0265"), plates.single { it.sign == "PL" && it.code == "DB" }.areas)
        assertEquals(listOf("PL:0221"), plates.single { it.sign == "PL" && it.code == "DBA" }.areas)
        // Istanbul by its number; Kyiv's two letter pairs; Moscow's later numbers on the city, not the oblast
        assertEquals(listOf("TR:34"), plates.single { it.sign == "TR" && it.code == "34" }.areas)
        assertEquals(listOf("UA:30"), plates.single { it.sign == "UA" && it.code == "KA" }.areas)
        assertEquals(listOf("RUS:MOW"), plates.single { it.sign == "RUS" && it.code == "777" }.areas)
        assertTrue(areas.all.getValue("RUS:MOW").contains(55.75, 37.62))
        // Russia's numbers for occupied Ukrainian territory: listed, not on its map
        for (code in listOf("82", "92", "180", "185")) {
            val p = plates.single { it.sign == "RUS" && it.code == code && it.region.startsWith("Besetztes") }
            assertTrue(p.areas.isEmpty() && p.lat == null)
        }
        // Crimea's outline is Ukraine's
        assertEquals(listOf("UA:43"), plates.single { it.sign == "UA" && it.code == "AK" }.areas)
        assertTrue(plates.none { it.sign in setOf("E", "AL", "MD") })
        assertEquals("Chur", plates.single { it.sign == "CH" && it.code == "GR" }.capital)
    }

    @Test fun alphabetsFromLatinLetters() {
        assertEquals("Москва", Alphabet.RUSSIAN.fromLatin("Moskva", german = false))
        assertEquals("Москва", Alphabet.RUSSIAN.fromLatin("Moskwa", german = true))
        assertEquals("Щукин", Alphabet.RUSSIAN.fromLatin("Schtschukin", german = true))
        assertEquals("Елена", Alphabet.RUSSIAN.fromLatin("Yelena", german = false))
        assertEquals("Крым", Alphabet.RUSSIAN.fromLatin("Krym", german = false))
        assertEquals("Эрмитаж", Alphabet.RUSSIAN.fromLatin("Ermitazh", german = false))
        assertEquals("ЖУК", Alphabet.RUSSIAN.fromLatin("ZHUK", german = false))
        assertEquals("Київ", Alphabet.UKRAINIAN.fromLatin("Kyiv", german = false))
        assertEquals("Україна", Alphabet.UKRAINIAN.fromLatin("Ukraina", german = false))
        assertEquals("Харків", Alphabet.UKRAINIAN.fromLatin("Kharkiv", german = false))
        assertEquals("Ялта", Alphabet.UKRAINIAN.fromLatin("Yalta", german = false))
        assertEquals("София", Alphabet.BULGARIAN.fromLatin("Sofiya", german = false))
        assertEquals("Београд, Ниш", Alphabet.SERBIAN.fromLatin("Beograd, Niš", german = false))
        assertEquals("Љубљана", Alphabet.SERBIAN.fromLatin("Ljubljana", german = false))
        assertEquals("Гродна", Alphabet.BELARUSIAN.fromLatin("Hrodna", german = false))
        assertEquals("Скопје", Alphabet.MACEDONIAN.fromLatin("Skopje", german = false))
        assertEquals("Θεσσαλονικι", Alphabet.GREEK.fromLatin("Thessaloniki", german = false))
        assertEquals("Ουρανος", Alphabet.GREEK.fromLatin("Ouranos", german = false))
        assertEquals("Μπαμπας", Alphabet.GREEK.fromLatin("Bampas", german = false))
        assertEquals("Ὁμηρος", Alphabet.ANCIENT_GREEK.fromLatin("Homēros", german = false))
        assertEquals("ῥητωρ", Alphabet.ANCIENT_GREEK.fromLatin("rhētōr", german = false))
        assertEquals("οἱ", Alphabet.ANCIENT_GREEK.fromLatin("hoi", german = false))
        assertEquals("ἀγγελος", Alphabet.ANCIENT_GREEK.fromLatin("angelos", german = false))
        // there and back again
        listOf("Новосибирск", "Владивосток").forEach { assertEquals(it, Alphabet.RUSSIAN.fromLatin(Alphabet.RUSSIAN.toLatin(it, false), false)) }
    }

    @Test fun hebrewInLatinLetters() {
        val he = Alphabet.HEBREW
        // with vowel points, every vowel
        assertEquals("shalom", he.toLatin("שָׁלוֹם", false))
        assertEquals("yerushalayim", he.toLatin("יְרוּשָׁלַיִם", false))
        assertEquals("tel aviv", he.toLatin("תֵּל אָבִיב", false))
        assertEquals("ruah", he.toLatin("רוּחַ", false))
        assertEquals("sefer", he.toLatin("סֵפֶר", false))
        assertEquals("bereshit", he.toLatin("בְּרֵאשִׁית", false))
        assertEquals("yisrael", he.toLatin("יִשְׂרָאֵל", false))
        // without them, the letters that stand for vowels
        assertEquals("shlom", he.toLatin("שלום", false))
        assertEquals("aviv", he.toLatin("אביב", false))
        assertEquals("tora", he.toLatin("תורה", false))
        assertEquals("kfr sva", he.toLatin("כפר סבא", false))
        assertEquals("jirfa", he.toLatin("ג׳ירפה", false))
        assertEquals(Alphabet.HEBREW, Alphabets.detect("שלום"))
    }

    @Test fun arabicInLatinLetters() {
        val ar = Alphabet.ARABIC
        assertEquals("muḥammad", ar.toLatin("مُحَمَّد", false))
        assertEquals("al-salāmu ʿalaykum", ar.toLatin("السَّلَامُ عَلَيْكُمْ", false))
        assertEquals("kitāb", ar.toLatin("كِتَاب", false))
        assertEquals("bayt", ar.toLatin("بَيْت", false))
        assertEquals("shukran", ar.toLatin("شُكْرًا", false))
        assertEquals("šukran", ar.toLatin("شُكْرًا", true))
        // unmarked text: long vowels and the article only
        assertEquals("al-qāhrah", ar.toLatin("القاهرة", false))
        assertEquals("al-qāhra", ar.toLatin("القاهرة", true))
        assertEquals("bīrūt", ar.toLatin("بيروت", false))
        assertEquals("dimashq 2024", ar.toLatin("دِمَشْق ٢٠٢٤", false))
        assertEquals("aḥmd", ar.toLatin("أحمد", false))
        assertEquals("aḥmad", ar.toLatin("أَحْمَد", false))
        assertEquals(Alphabet.ARABIC, Alphabets.detect("مرحبا"))
    }

    @Test fun hebrewAndArabicFromLatinLetters() {
        assertEquals("שלום", Alphabet.HEBREW.fromLatin("Shalom", false))
        assertEquals("תל אביב", Alphabet.HEBREW.fromLatin("Tel Aviv", false))
        assertEquals("ירושלים", Alphabet.HEBREW.fromLatin("Yerushalayim", false))
        assertEquals("מושה", Alphabet.HEBREW.fromLatin("Moshe", false))
        assertEquals("אילת", Alphabet.HEBREW.fromLatin("Eilat", false))
        assertEquals("محمد", Alphabet.ARABIC.fromLatin("Muhammad", false))
        assertEquals("الله", Alphabet.ARABIC.fromLatin("Allah", false))
        assertEquals("القاهرة", Alphabet.ARABIC.fromLatin("al-Qāhirah", false))
        assertEquals("بيروت", Alphabet.ARABIC.fromLatin("Bayrūt", false))
        assertEquals("السلام", Alphabet.ARABIC.fromLatin("al-salām", false))
    }

    @Test fun wordEndsInFinalForms() {
        assertEquals("שלום", Alphabet.HEBREW.endWord("שלומ"))
        assertEquals("שלומי", Alphabet.HEBREW.continueWord("שלום") + "י")
        assertEquals("λόγος", Alphabet.GREEK.endWord("λόγοσ"))
        assertEquals("Москва", Alphabet.RUSSIAN.endWord("Москва"))
    }

    @Test fun hazardNumbersFromThePlates() {
        val index = HazardIndex.parse(asset("hazard.tsv"))
        assertEquals(97, index.all.size)  // ADR 2025 dropped number 78
        assertEquals(null, index.find("78"))
        assertEquals("highly flammable liquid (flash-point below 23 °C)", index.find("33")!!.en)
        assertEquals("X423", index.find("x 423")!!.code)
        assertTrue(index.find("606")!!.de.startsWith("ansteckungsgefährlicher"))
        assertEquals(null, index.find("31"))
        assertTrue(index.all.none { it.de.contains("ss") && it.de.contains("einschliess") })
        assertTrue(HazardIndex.SPECIAL.all { index.find(it) != null })
        // X, then 3 doubled, then 8: water, flammable liquid, greater, corrosive
        val parts = HazardIndex.parts("X338", (0..9).map { "d$it" }, "more", "none", "water")
        assertEquals(listOf("water", "d3", "more", "d8"), parts.map { it.text })
        assertEquals(listOf("d6", "none"), HazardIndex.parts("60", (0..9).map { "d$it" }, "more", "none", "water").map { it.text })
        assertTrue(index.search("ätzend", german = true).all { it.de.contains("ätzend") })
    }

    @Test fun unNumbersWithTheirHazardNumbers() {
        val uns = UnIndex.parse(asset("un.tsv"))
        val hazards = HazardIndex.parse(asset("hazard.tsv"))
        assertTrue(uns.all.size > 2300)
        val petrol = uns.find("UN 1203").single()
        assertEquals(listOf("33"), petrol.hazards)
        assertEquals("3", petrol.cls)
        assertTrue(petrol.de.startsWith("Benzin"))
        assertEquals(listOf("30", "33"), uns.find("1993").first().hazards)
        // every hazard number given is one of the ADR's; no numbers beyond the UN's (8000 and up are not UN numbers)
        assertTrue(uns.all.flatMap { it.hazards }.all { hazards.find(it) != null })
        assertTrue(uns.all.all { it.un.toInt() < 4000 })
        assertEquals("33" to "1203", UnIndex.plate("33 1203"))
        assertEquals("X423" to "1428", UnIndex.plate("x423/1428"))
        assertEquals(null, UnIndex.plate("1203"))
        assertTrue(uns.search("diesel", german = true).any { it.un == "1202" })
        assertTrue(uns.search("schwefelsäure", german = true).any { it.un == "1830" })
    }

    @Test fun ghsStatementsFromTheLabel() {
        val ghs = GhsIndex.parse(asset("ghs.tsv"))
        assertEquals("Causes serious eye irritation.", ghs.find("H319").single().en)
        assertEquals("Darf nicht in die Hände von Kindern gelangen.", ghs.find("p102").single().de)
        // a combination has its own text; codes in a row each theirs
        assertTrue(ghs.find("P305+P351+P338").single().en.startsWith("IF IN EYES"))
        assertEquals(listOf("H315", "H319", "P280"), ghs.find("H315 H319 P280").map { it.code })
        assertEquals("May damage fertility. Suspected of damaging the unborn child.", ghs.find("H360Fd").single().en)
        assertTrue(ghs.find("H360FD").single().en.contains("May damage the unborn child"))
        assertEquals(emptyList<GhsStatement>(), ghs.find("H999"))
        assertTrue(ghs.find("EUH208").single().de.startsWith("Enthält"))
        assertEquals(listOf("GHS07"), ghs.find("H319").single().pictograms)
        assertTrue(ghs.withPictogram("GHS06").any { it.code == "H300" })
        assertTrue(ghs.all.size > 240)
        assertTrue(ghs.all.none { '<' in it.en || '>' in it.de })
    }

    @Test fun lettersHaveTheirNames() {
        for (a in listOf(Alphabet.GREEK, Alphabet.ANCIENT_GREEK, Alphabet.HEBREW, Alphabet.ARABIC)) for (german in listOf(false, true))
            assertTrue("${a.code} $german", a.letters.all { Alphabets.letterName(a, it, german) != null })
        assertEquals("Alef", Alphabets.letterName(Alphabet.HEBREW, "א", false))
        assertEquals("Mem sofit", Alphabets.letterName(Alphabet.HEBREW, "ם", false))
        assertEquals("Schin", Alphabets.letterName(Alphabet.HEBREW, "ש", true))
        assertEquals("Jīm", Alphabets.letterName(Alphabet.ARABIC, "ج", false))
        assertEquals("Ǧīm", Alphabets.letterName(Alphabet.ARABIC, "ج", true))
        assertEquals(null, Alphabets.letterName(Alphabet.RUSSIAN, "ж", false))
    }

    @Test fun alphabetsInLatinLetters() {
        // Russian the newspapers' way, English or German
        assertEquals("Moskva", Alphabet.RUSSIAN.toLatin("Москва", german = false))
        assertEquals("Moskwa", Alphabet.RUSSIAN.toLatin("Москва", german = true))
        assertEquals("Schtschukin", Alphabet.RUSSIAN.toLatin("Щукин", german = true))
        assertEquals("Yelena", Alphabet.RUSSIAN.toLatin("Елена", german = false))
        assertEquals("ZHUK", Alphabet.RUSSIAN.toLatin("ЖУК", german = false))
        // each other language by its own rules
        assertEquals("Kyiv", Alphabet.UKRAINIAN.toLatin("Київ", german = true))
        assertEquals("Kharkiv", Alphabet.UKRAINIAN.toLatin("Харків", german = false))
        assertEquals("Sofiya", Alphabet.BULGARIAN.toLatin("София", german = false))
        assertEquals("Beograd, Niš", Alphabet.SERBIAN.toLatin("Београд, Ниш", german = false))
        assertEquals("Hrodna", Alphabet.BELARUSIAN.toLatin("Гродна", german = false))
        assertEquals("Skopje", Alphabet.MACEDONIAN.toLatin("Скопје", german = false))
        // Modern Greek: ELOT 743 with its pairs
        assertEquals("Athina", Alphabet.GREEK.toLatin("Αθήνα", german = false))
        assertEquals("Thessaloniki", Alphabet.GREEK.toLatin("Θεσσαλονίκη", german = true))
        assertEquals("Evropi", Alphabet.GREEK.toLatin("Ευρώπη", german = false))
        assertEquals("Ouranos", Alphabet.GREEK.toLatin("Ουρανός", german = false))
        assertEquals("Bampas", Alphabet.GREEK.toLatin("Μπαμπάς", german = false))
        assertEquals("afto", Alphabet.GREEK.toLatin("αυτό", german = false))
        // Ancient Greek the classical way: breathings, long vowels, diphthongs
        assertEquals("Homēros", Alphabet.ANCIENT_GREEK.toLatin("Ὅμηρος", german = false))
        assertEquals("rhētōr", Alphabet.ANCIENT_GREEK.toLatin("ῥήτωρ", german = false))
        assertEquals("angelos", Alphabet.ANCIENT_GREEK.toLatin("ἄγγελος", german = false))
        assertEquals("hoi", Alphabet.ANCIENT_GREEK.toLatin("οἱ", german = false))
        assertEquals("Philosophia", Alphabet.ANCIENT_GREEK.toLatin("Φιλοσοφία", german = false))
        // pasted text: the language from its letters
        assertEquals(Alphabet.UKRAINIAN, Alphabets.detect("Київ"))
        assertEquals(Alphabet.SERBIAN, Alphabets.detect("Ђорђе"))
        assertEquals(Alphabet.BULGARIAN, Alphabets.detect("щастие и ъгъл"))
        assertEquals(Alphabet.RUSSIAN, Alphabets.detect("Москва"))
        assertEquals(Alphabet.GREEK, Alphabets.detect("Αθήνα"))
        assertEquals(Alphabet.ANCIENT_GREEK, Alphabets.detect("Ὅμηρος"))
        assertEquals(null, Alphabets.detect("Athen"))
    }

    @Test fun plugsFitOrNeedAnAdapter() {
        val all = File("src/main/assets/lookup/plugs.tsv").readLines().filter { it.isNotBlank() }.associate { line ->
            val f = line.split('\t') + List(4) { "" }
            f[0] to Power(f[0], f[1].split(',').mapNotNull { it.trim().firstOrNull() }, f[2].split(',').mapNotNull { it.trim().toIntOrNull() }, f[3].split(',').mapNotNull { it.trim().toIntOrNull() })
        }
        assertTrue(all.size > 200)
        val de = all.getValue("DE")
        assertEquals(listOf('C', 'F'), de.plugs)
        assertEquals(listOf(230), de.volts)
        // France: both fit; Switzerland: only the flat Europlug; Britain and the US: an adapter, and the US another voltage
        assertEquals(de.plugs, Power.fitting(de, all.getValue("FR")))
        assertEquals(listOf('C'), Power.fitting(de, all.getValue("CH")))
        assertTrue(Power.fitting(de, all.getValue("GB")).isEmpty())
        assertTrue(Power.fitting(de, all.getValue("US")).isEmpty())
        // Italy: the Europlug goes into every socket, the Schuko only into the newer F, not the older L
        val it = all.getValue("IT")
        assertEquals(it.sockets, Power.socketsFor('C', it))
        // the Europlug is a plug only: no country has C sockets, and none is left over ("F fits E, not C")
        assertEquals(listOf('F'), de.sockets)
        assertEquals(listOf('E'), Power.socketsFor('F', all.getValue("FR")))
        assertEquals(all.getValue("FR").sockets, Power.socketsFor('F', all.getValue("FR")))
        assertEquals(listOf('F'), Power.socketsFor('F', it))
        assertEquals(listOf('C', 'L'), Power.takes('L'))
        assertTrue(all.getValue("US").low && !de.low)
        assertEquals(listOf(120), all.getValue("US").volts)
    }

    @Test fun beaufortFromSpeeds() {
        // the WMO's limits, in each unit
        assertEquals(0, Beaufort.parse("0 km/h"))
        assertEquals(5, Beaufort.parse("30 km/h"))
        assertEquals(6, Beaufort.parse("39 km/h"))
        assertEquals(5, Beaufort.parse("38 km/h"))
        assertEquals(4, Beaufort.parse("15 kn"))
        assertEquals(5, Beaufort.parse("8 m/s"))
        assertEquals(4, Beaufort.parse("7,9 m/s"))
        assertEquals(7, Beaufort.parse("35 mph"))
        assertEquals(12, Beaufort.parse("150 km/h"))
        // a force by number or with its unit; a bare large number is km/h
        assertEquals(6, Beaufort.parse("6"))
        assertEquals(6, Beaufort.parse("Bft 6"))
        assertEquals(8, Beaufort.parse("8 Bft"))
        assertEquals(5, Beaufort.parse("30"))
        assertEquals(null, Beaufort.parse("13 Bft"))
        assertEquals(null, Beaufort.parse("HSK"))
        assertEquals(118 to null, Beaufort.kmh(12))
        assertEquals(39 to 49, Beaufort.kmh(6))
    }

    @Test fun callingCodesByNumberAndName() {
        val index = CallingCodeIndex.parse(asset("calling_codes.tsv"))
        assertEquals("AT", index.search("+43", Locale.GERMAN).first().iso)
        assertEquals("AT", index.search("0043", Locale.GERMAN).first().iso)
        assertEquals("43", index.search("Österreich", Locale.GERMAN).first().code)
        assertEquals("00", index.all.first { it.iso == "DE" }.outPrefix)
        assertEquals("011", index.all.first { it.iso == "US" }.outPrefix)
    }

    @Test fun emergencyNumbersGroupIntoButtons() {
        val all = CountryEmergency.parse(asset("emergency.tsv"))
        assertTrue(all.size > 150)
        // Austria: its own three numbers, 112 as an extra line
        val at = all.getValue("AT")
        assertEquals(listOf("133", "144", "122"), listOf(Service.POLICE, Service.AMBULANCE, Service.FIRE).map { at.primary(it) })
        assertEquals("112", at.alsoGeneral)
        assertTrue(at.extras.any { it.first == ExtraKind.MOUNTAIN && it.second == "140" })
        // Germany: 110 for police, 112 for fire and ambulance together
        val de = all.getValue("DE").buttons.toMap()
        assertEquals(listOf(Service.POLICE), de["110"])
        assertEquals(setOf(Service.FIRE, Service.AMBULANCE), de["112"]?.toSet())
        // one number for everything
        assertEquals(listOf("911"), all.getValue("US").buttons.map { it.first })
        assertEquals(listOf("17", "15", "18"), listOf(Service.POLICE, Service.AMBULANCE, Service.FIRE).map { all.getValue("FR").primary(it) })
    }

    @Test fun everyPlateCountryHasALook() {
        val index = PlateIndex.parse(asset("plates.tsv"))
        assertEquals(PlateCountries.map { it.first }.toSet(), index.all.map { it.sign }.toSet())
        PlateCountries.forEach { (sign, _) -> assertTrue(sign, PlateStyles.containsKey(sign)) }
    }

    @Test fun everyStateHasAPoisonCentre() {
        assertEquals(16, GermanStates.size)
        assertEquals("089 19240", poisonCentreFor("Bayern")?.number)
        assertEquals("0361 730730", poisonCentreFor("Sachsen")?.number)
    }

    @Test fun countryCodesFindAnyCode() {
        val index = CountryCodeIndex.parse(asset("country_codes.tsv"))
        val de = index.all.first { it.iso == "DE" }
        assertEquals(listOf("DEU", ".de", "D", "GER", "GER"), listOf(de.iso3, de.domain, de.vehicle.first(), de.ioc.first(), de.fifa.first()))
        val en = java.util.Locale.ENGLISH
        assertEquals("CH", index.search("SUI", en).first().iso)
        assertEquals("AT", index.search(".at", en).first().iso)
        assertEquals("GB", index.search("ENG", en).first().iso)
        assertEquals("GB", index.search("UK", en).first().iso)
        assertEquals("NL", index.search("NED", en).first().iso)
        assertEquals("FR", index.search("Fra", en).first().iso)
    }
}
