package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** Braille, airports, batteries and elements. */
class MoreLookupTest {
    private fun asset(name: String) = File("src/main/assets/lookup/$name").readLines().asSequence()

    @Test fun brailleLettersAndCells() {
        assertEquals('⠙', Braille.cell("145"))
        assertEquals("145", Braille.dots('⠙'))
        assertEquals("⠓⠑⠇⠇⠕ ⠺⠕⠗⠇⠙", Braille.fromLatin("hello world", german = false))
        assertEquals("hello world", Braille.toLatin("⠓⠑⠇⠇⠕ ⠺⠕⠗⠇⠙", german = false))
    }

    @Test fun germanBrailleHasItsOwnCells() {
        // g r ü ß, then the sound groups: sch, st, ei, au
        assertEquals("⠛⠗⠳⠮", Braille.fromLatin("Grüß", german = true))
        assertEquals("⠱⠥⠇⠑", Braille.fromLatin("Schule", german = true))
        assertEquals("⠾⠩⠝", Braille.fromLatin("Stein", german = true))
        assertEquals("⠓⠡⠎", Braille.fromLatin("Haus", german = true))
        assertEquals("haus", Braille.toLatin("⠓⠡⠎", german = true))
        assertEquals("schule", Braille.toLatin(Braille.fromLatin("Schule", german = true), german = true))
    }

    @Test fun brailleNumbers() {
        // the number sign, then a–j as digits
        assertEquals("⠼⠃⠚⠃⠋", Braille.fromLatin("2026", german = true))
        assertEquals("2026", Braille.toLatin("⠼⠃⠚⠃⠋", german = true))
        // a letter a–j straight after a number takes a sign between: German the apostrophe, English the letter sign
        assertEquals("⠼⠙⠠⠁", Braille.fromLatin("4a", german = true))
        assertEquals("⠼⠙⠰⠁", Braille.fromLatin("4a", german = false))
        assertEquals("4a", Braille.toLatin("⠼⠙⠰⠁", german = false))
        assertEquals("3,5", Braille.toLatin(Braille.fromLatin("3,5", german = true), german = true))
    }

    @Test fun englishBrailleMarksCapitals() {
        assertEquals("⠠⠃⠕⠃", Braille.fromLatin("Bob", german = false))
        assertEquals("⠠⠠⠝⠁⠎⠁", Braille.fromLatin("NASA", german = false))
        assertEquals("Bob NASA", Braille.toLatin("⠠⠃⠕⠃ ⠠⠠⠝⠁⠎⠁", german = false))
        assertEquals("hi.", Braille.toLatin(Braille.fromLatin("hi.", german = false), german = false))
    }

    @Test fun brailleIsDetectedAndConverted() {
        assertEquals(Alphabet.BRAILLE_DE, Alphabets.detect("⠓⠡⠎", german = true))
        assertEquals(Alphabet.BRAILLE_EN, Alphabets.detect("⠓⠊", german = false))
        assertEquals("haus", Alphabet.BRAILLE_DE.toLatin("⠓⠡⠎", true))
        assertEquals("⠓⠡⠎", Alphabet.BRAILLE_DE.fromLatin("Haus", true))
        assertEquals(26 + 12, Alphabet.BRAILLE_DE.letters.size)
        assertEquals(26, Alphabet.BRAILLE_EN.letters.size)
    }

    @Test fun airportsByCodeTownAndName() {
        val index = AirportIndex.parse(asset("airports.tsv"))
        assertTrue(index.all.size > 3000)
        assertEquals("EDDF", index.find("fra")!!.icao)
        assertEquals("FRA", index.find("EDDF")!!.iata)
        val london = index.search("London", Locale.ENGLISH).map { it.iata }
        assertTrue(london.containsAll(listOf("LHR", "LGW", "LCY", "STN")))
        // other names: Munich is München in German
        assertEquals("MUC", index.search("München", Locale.GERMAN).first().iata)
        assertEquals("LHR", index.search("Heathrow", Locale.ENGLISH).first().iata)
        assertEquals(index.all.size, index.all.map { it.key }.distinct().size)
    }

    @Test fun airportsHaveEveryCodeAPlaceAndAZone() {
        val index = AirportIndex.parse(asset("airports.tsv"))
        // the FAA's code where it isn't the IATA one; ICAO-only airports by their ICAO code
        assertEquals("UTK", index.find("03N")!!.iata)
        assertTrue(index.all.any { it.iata.isEmpty() && index.find(it.icao) === it })
        val fra = index.find("FRA")!!
        assertEquals("Europe/Berlin", fra.zone)
        assertEquals(364, fra.elevationFt)
        assertEquals("America/New_York", index.find("JFK")!!.zone)
        assertEquals("America/Denver", index.find("ELP")!!.zone)
        assertEquals("Pacific/Honolulu", index.find("HNL")!!.zone)
        // great circle, as the usual calculators give it
        assertEquals(6200.0, fra.kmTo(index.find("JFK")!!), 20.0)
        assertEquals(0.0, fra.kmTo(fra), 1e-9)
        index.all.forEach { a -> assertTrue(a.key, a.zone.isNotEmpty() && java.time.ZoneId.of(a.zone) != null) }
    }

    @Test fun runwaysAndFrequencies() {
        val ports = AirportIndex.parse(asset("airports.tsv"))
        val d = AirportDetails.parse(asset("airport_details.tsv"))
        val fra = ports.find("FRA")!!
        val runways = d.runways(fra)
        assertEquals(listOf("07C/25C", "07R/25L", "18/36", "07L/25R"), runways.map { it.ends })
        assertEquals(13123, runways.first().lengthFt)
        assertTrue(runways.all { it.lit })
        // ATIS first, then delivery, ground, tower
        val types = d.frequencies(fra).map { it.type }
        assertEquals("ATIS", types.first())
        assertTrue(types.indexOf("GND") < types.indexOf("TWR"))
    }

    @Test fun airlinesByCodeAndName() {
        val index = AirlineIndex.parse(asset("airlines.tsv"))
        assertTrue(index.all.size > 1000)
        // shared codes: the best known first
        assertEquals("Lufthansa", index.find("LH").first().name)
        assertEquals("Lufthansa", index.find("dlh").first().name)
        assertEquals(listOf("EUROWINGS"), index.find("EW").first().callsigns)
        assertEquals("SPEEDBIRD", index.find("BA").first().callsigns.first())
        assertTrue(index.search("ryan").any { it.icao == listOf("RYR") })
        assertTrue(index.find("X").isEmpty())
    }

    @Test fun aircraftTypesByDesignatorAndModel() {
        val index = AircraftIndex.parse(asset("aircraft.tsv"))
        assertEquals("Airbus A320neo", index.find("A20N").single().model)
        assertEquals("A20N", index.find("32N").single().icao)
        assertEquals("Boeing 737 MAX 8", index.find("B38M").single().model)
        assertTrue(index.search("neo").map { it.icao }.containsAll(listOf("A19N", "A20N", "A21N")))
    }

    @Test fun aviationLists() {
        val ports = AirportIndex.parse(asset("airports.tsv"))
        val lines = AirlineIndex.parse(asset("airlines.tsv"))
        val crafts = AircraftIndex.parse(asset("aircraft.tsv"))
        val marks = MarkIndex.parse(asset("marks.tsv"))
        fun list(kind: AvList, q: String) = aviationList(kind, q, ports, lines, crafts, marks, Locale.ENGLISH, "DE")
        // one kind only
        assertTrue(list(AvList.AIRLINES, "LH").all { it is AvHit.Line })
        assertEquals("Lufthansa", (list(AvList.AIRLINES, "LH").first() as AvHit.Line).a.name)
        assertTrue(list(AvList.AIRPORTS, "FRA").first().let { it is AvHit.Port && it.a.iata == "FRA" })
        assertTrue(list(AvList.AIRCRAFT, "A20N").all { it is AvHit.Craft })
        // the marks list takes a country from two letters: "Sw" finds Switzerland and Sweden
        val sw = list(AvList.MARKS, "Sw").map { (it as AvHit.Mark).m.iso }
        assertTrue("CH" in sw && "SE" in sw)
        // with nothing typed: the whole list
        assertEquals(marks.all.size, list(AvList.MARKS, "").size)
        assertEquals(crafts.all.size, list(AvList.AIRCRAFT, "").size)
        assertTrue(list(AvList.AIRPORTS, "").all { (it as AvHit.Port).a.iso == "DE" })
    }

    @Test fun oneSearchForAirportsAirlinesAndAircraft() {
        val ports = AirportIndex.parse(asset("airports.tsv"))
        val lines = AirlineIndex.parse(asset("airlines.tsv"))
        val crafts = AircraftIndex.parse(asset("aircraft.tsv"))
        val marks = MarkIndex.parse(asset("marks.tsv"))
        fun first(q: String) = aviationSearch(q, ports, lines, crafts, marks, Locale.ENGLISH).first()
        assertEquals("FRA", (first("FRA") as AvHit.Port).a.iata)
        assertEquals("EDDF", (first("eddf") as AvHit.Port).a.icao)
        assertEquals("Lufthansa", (first("LH") as AvHit.Line).a.name)
        assertEquals("Airbus A320neo", (first("A20N") as AvHit.Craft).t.model)
        // a three-letter code is an airport first, the airline with that ICAO code comes after
        val dlh = aviationSearch("DLH", ports, lines, crafts, marks, Locale.ENGLISH)
        assertTrue(dlh.any { it is AvHit.Line && it.a.name == "Lufthansa" })
        assertEquals(dlh.size, dlh.map { it.id }.distinct().size)
        assertTrue(dlh.none { it is AvHit.Mark })
        // a registration is its nationality mark first
        assertEquals("DE", (first("D-EABC") as AvHit.Mark).m.iso)
        assertEquals("US", (first("N12345") as AvHit.Mark).m.iso)
        assertTrue(aviationSearch("FRA", ports, lines, crafts, marks, Locale.ENGLISH).none { it is AvHit.Mark })
    }

    @Test fun inlandWaterwaySigns() {
        val signs = BinschSigns.parse(asset("binsch_signs.tsv"))
        assertTrue(signs.all.size > 90)
        assertTrue(signs.all.all { it.pictures.isNotEmpty() && it.meaning.isNotBlank() })
        assertEquals("A.1", signs.search("a1").first().code)
        // the board, the lights (three ways) and the flags (two), each variant its own picture
        assertEquals(6, signs.search("A.1").first().pictures.size)
        assertEquals(listOf(1, 3, 2), signs.search("A.1").first().pictureGroups().map { it.size })
        assertEquals(listOf("B.2a", "B.2b"), signs.search("B.2").map { it.label })
        assertTrue(signs.search("Anker").any { it.code == "A.6" })
        // E.9 takes the pictures corrected in 2012, and E.5.9 (only those again) is left out
        assertTrue(signs.all.none { it.code == "E.5.9" })
        assertEquals(3, signs.all.count { it.code == "E.9" })
        assertTrue(BinschSigns.looksLikeCode("E.5.3"))
        // English: the same signs, codes and pictures in our translation; three pictures with English words
        val en = BinschSigns.parse(asset("binsch_signs_en.tsv"))
        assertEquals(signs.all.map { it.id }, en.all.map { it.id })
        assertEquals(signs.all.map { s -> s.pictures.map { it.asset } }, en.all.map { s -> s.pictures.map { it.asset.removePrefix("en_") } })
        assertEquals(listOf("en_a_11", "en_b_10", "en_e_1"), en.all.flatMap { it.pictures }.map { it.asset }.filter { it.startsWith("en_") })
        assertTrue((signs.all + en.all).flatMap { it.pictures }.all { File("src/main/assets/lookup/binsch/${it.asset}.webp").isFile })
        assertEquals("No overtaking, general", en.search("A.2").first().meaning)
        assertEquals("§ 6.11 no. 1", en.search("A.2").first().references)
        assertEquals(listOf("Board", "red lights", "red flags"), en.search("A.1").first().pictures.map { it.caption }.filter { it.isNotEmpty() })
        assertTrue(en.search("anchoring").any { it.code == "A.6" })
        assertTrue(!BinschSigns.looksLikeCode("A1"))
    }

    @Test fun inlandVesselMarksAndSounds() {
        val marks = BinschMarks.parse(asset("binsch_marks.tsv"))
        assertEquals(8, marks.legend.size)
        assertTrue(marks.notes.first().startsWith("Die nachstehenden Bilder dienen nur zur Erläuterung"))
        assertTrue(marks.all.size > 70)
        // night pictures left of the number, day pictures right of it; 27b has a day picture only
        val b4 = marks.search("4").first { it.number == "4" }
        assertEquals(1, b4.night.size); assertEquals(1, b4.day.size)
        assertTrue(marks.search("27b").single().night.isEmpty())
        // a Bild under two paragraphs keeps both
        assertTrue(marks.search("57").single().caption.contains("§ 3.28a"))
        assertTrue(marks.search("Fähre").isNotEmpty())
        assertTrue(marks.search("3.14").all { it.caption.contains("3.14") })

        val sounds = BinschSounds.parse(asset("binsch_sounds.tsv"))
        assertTrue(sounds.note.contains("kurzer Ton: ein Ton von etwa einer Sekunde Dauer"))
        fun by(meaning: String) = sounds.all.first { it.meaning == meaning }
        assertEquals("LLSS", by("Ich will auf Ihrer Backbordseite überholen").tones)
        assertEquals("V", by("Gefahr eines Zusammenstoßes").tones)
        // 1 s short, 4 s long, 1 s between
        assertEquals(listOf(true to 4000L, false to 1000L, true to 1000L, false to 1000L), by("Ich wende über Steuerbord").steps())
        assertTrue(sounds.all.none { it.tones == "B" && it.playable })
        assertEquals(3, sounds.all.count { it.section == 'G' })

        // English: Anlage 3 and 6 in our translation, the same figures; the key's symbols with English words
        val enMarks = BinschMarks.parse(asset("binsch_marks_en.tsv"))
        assertTrue(enMarks.notes.first().startsWith("The figures below are for explanation only"))
        assertEquals(marks.all.map { listOf(it.number) + it.night + it.day }, enMarks.all.map { listOf(it.number) + it.night + it.day })
        assertEquals(marks.legend.map { "en_$it" }, enMarks.legend)
        assertTrue((marks.legend + enMarks.legend + marks.all.flatMap { it.night + it.day }).all { File("src/main/assets/lookup/binsch_marks/$it.webp").isFile })
        assertTrue(enMarks.search("Figure 22").single().caption.startsWith("§ 3.13 Small craft no. 4: Under sail"))
        assertTrue(enMarks.search("3.14").all { it.caption.contains("3.14") })
        val enSounds = BinschSounds.parse(asset("binsch_sounds_en.tsv"))
        assertTrue(enSounds.note.contains("short blast: a blast of about one second"))
        assertEquals(sounds.all.map { it.tones }, enSounds.all.map { it.tones })
        fun en(meaning: String) = enSounds.all.first { it.meaning == meaning }
        assertEquals("LLSS", en("I want to overtake on your port side").tones)
        assertEquals("by the overtaking vessel", en("I want to overtake on your port side").who)
        assertEquals(3, enSounds.all.count { it.section == 'G' })
    }

    @Test fun seaSigns() {
        val signs = SeeSigns.parse(asset("see_signs.tsv"))
        assertEquals(listOf('A', 'B', 'C'), signs.groups.keys.toList())
        assertTrue(signs.all.size > 40)
        val danger = signs.search("b15").single()
        assertEquals("Gefahrenstellen", danger.title)
        // each cardinal mark: its name, its picture, then its fields one per line
        val lines = danger.blocks.filterIsInstance<SeeBlock.Lines>()
        assertTrue(lines.any { it.lines == listOf("Nord-Kardinal-Zeichen") })
        assertTrue(lines.any { "Toppzeichen: zwei schwarze Kegel übereinander, Spitzen oben" in it.lines })
        assertTrue(signs.search("Kardinal").any { it.code == "B.15" })
        assertTrue(signs.all.all { it.firstPicture != null })
    }

    @Test fun lightsAndSignalsAtSea() {
        val kvr = Kvr.parse(asset("kvr.tsv"))
        assertEquals((20..37).toList(), kvr.rules.map { it.number })
        val r27 = kvr.search("27").first()
        assertEquals("Manövrierunfähige oder manövrierbehinderte Fahrzeuge", r27.title)
        assertTrue(r27.lines.first().startsWith("a) Ein manövrierunfähiges Fahrzeug muß führen"))
        // an item's "i)" stays with its words
        assertTrue(r27.lines.any { it.startsWith("i) zwei rote Rundumlichter senkrecht übereinander") })
        assertTrue(r27.pictures.any { it.answer == "Ein manövrierunfähiges Fahrzeug in Fahrt." && it.source == "SBF See 97" })
        assertTrue(kvr.search("Segel").any { it.number == 25 })
        // English: the COLREGs as the U.S. Coast Guard prints them, with a drawing for every vessel kind
        val en = Kvr.parse(asset("kvr_en.tsv"), "kvr_en")
        assertEquals((20..37).toList(), en.rules.map { it.number })
        assertEquals("Sailing Vessels Underway and Vessels Under Oars", en.search("25").first().title)
        assertTrue(en.search("29").first().pictures.single().answer == "Vessel engaged on pilotage duty—underway.")
        assertTrue(en.rules.flatMap { it.pictures }.none { "Same for Inland" in it.answer || "International only" in it.answer })
        assertTrue(en.search("27").first().lines.first().startsWith("(a) A vessel not under command shall exhibit:"))
        // German: the Coast Guard's drawings too, captions translated and marked
        assertTrue(kvr.search("25").first().pictures.any { it.asset == "kvr_en/kvr_en_25_1" && it.answer == "Segelfahrzeug in Fahrt. (übersetzt)" })
        assertEquals("lookup/kvr_en/kvr_en_25_1.webp", kvr.picturePath("kvr_en/kvr_en_25_1"))
        // tones read from Rules 34 and 35, in both languages
        fun tonesOf(k: Kvr, rule: Int) = k.rules.first { it.number == rule }.lines.map { Kvr.tones(it) }.filter { it.isNotEmpty() }
        assertEquals(listOf("S", "SS", "SSS", "LLS", "LLSS", "LSLS", "SSSSS", "L"), tonesOf(kvr, 34))
        assertEquals(listOf("S", "SS", "SSS", "LLS", "LLSS", "LSLS", "SSSSS", "L"), tonesOf(en, 34))
        assertEquals(listOf("L", "LL", "LSS", "LSSS", "SSSS"), tonesOf(kvr, 35))
        assertEquals(listOf("L", "LL", "LSS", "LSSS", "SSSS"), tonesOf(en, 35))
    }

    @Test fun vhfChannels() {
        val vhf = VhfChannels.parse(asset("vhf.tsv"))
        assertEquals(59, vhf.all.size)
        val c16 = vhf.search("16").single()
        assertEquals("156,800", c16.transmit)
        assertTrue(c16.simplex)
        // the condition that runs over two lines in the PDF, joined
        assertTrue(c16.sea.endsWith("Frequenznutzung nur für Notverkehr, Dringlichkeits- und Sicherheitsanrufe, sowie als Anrufkanal"))
        assertEquals("Frequenznutzung nicht zulässig", vhf.search("70").single().inland)
        assertEquals("06", vhf.search("6").single().channel)
        assertEquals(listOf("20"), vhf.search("161,600").map { it.channel })
        assertEquals(listOf("20", "80", "21", "81"), vhf.search("161.6").map { it.channel })
        assertTrue(!vhf.search("Kanal 20").single().simplex)
    }

    @Test fun shipIdentities() {
        val ids = ShipIds.parse(asset("ship_ids.tsv"))
        fun one(q: String) = ids.read(q, Locale.ENGLISH).single()
        // MMSI: a ship's starts with its MID; other kinds by their first digits (ITU-R M.585)
        val ship = one("211234560") as ShipId.Mmsi
        assertEquals(MmsiKind.SHIP, ship.kind)
        assertEquals("DE", ship.countries.single().iso)
        assertEquals(MmsiKind.COAST, (one("002111240") as ShipId.Mmsi).kind)
        assertEquals("211", (one("002111240") as ShipId.Mmsi).mid)
        assertEquals(MmsiKind.SART, (one("970123456") as ShipId.Mmsi).kind)
        assertEquals("US", (one("366123456") as ShipId.Mmsi).countries.single().iso)
        // IMO: Wikipedia's example, and one digit off
        assertTrue((one("IMO 9074729") as ShipId.Imo).valid)
        assertEquals(9, (one("9074728") as ShipId.Imo).check)
        // ENI: Germany's 040–059, a Rhine number, one made from an IMO number
        val eni = one("04012345") as ShipId.Eni
        assertEquals("DE", eni.countries.single().iso)
        assertEquals(EniKind.RHINE, eni.kind)
        assertTrue((one("99074729") as ShipId.Eni).imo!!.valid)
        // call signs: the longest series first
        assertEquals("DE", (one("DBAX") as ShipId.Call).series.country.iso)
        assertEquals("TW", (one("BN1234") as ShipId.Call).series.country.iso)
        assertEquals("CN", (one("BSAA") as ShipId.Call).series.country.iso)
        // ST is Sudan's in ITU's table, though the article leaves it out
        assertEquals("SD", (one("STAB") as ShipId.Call).series.country.iso)
        // a country: its MIDs, series and ENI range
        val de = ids.read("Germany", Locale.ENGLISH).filterIsInstance<ShipId.Country>().first()
        assertTrue(de.mids.containsAll(listOf("211", "218")))
        assertEquals(listOf("040–059"), de.enis)
        assertTrue(ShipIds.looksLikeId("imo 9074729"))
        assertTrue(!ShipIds.looksLikeId("9074729"))
    }

    @Test fun nationalityMarksByRegistration() {
        val marks = MarkIndex.parse(asset("marks.tsv"))
        assertTrue(marks.all.size > 200)
        // two marks in one row of the list, and a mark only ICAO's list has (no range lines)
        assertEquals("IE", marks.find("EJ-ABCD").first().iso)
        assertEquals("VN", marks.find("XV-123").first().iso)
        assertTrue(marks.find("XV-123").first().linesFor("XV-123").isEmpty())
        val d = marks.find("d-eabc").first()
        assertEquals("D", d.prefix)
        assertTrue(d.linesFor("D-EABC").first().contains("single-engine aircraft up to 2 t"))
        // the narrowest range first: Airbus's test registrations inside the heavy aircraft's
        assertTrue(d.linesFor("D-AUBC").first().contains("Airbus"))
        assertTrue(d.linesFor("D-1234").first().contains("gliders"))
        assertEquals("CH", marks.find("HB-JNA").first().iso)
        assertEquals("AT", marks.find("OE-LBA").first().iso)
        assertEquals("GB", marks.find("G-EUPA").first().iso)
        // a prefix with its own hyphen beats the shorter one
        assertEquals("HK", marks.find("B-HKA").first().iso)
        assertTrue(marks.find("B-1234").map { it.iso }.containsAll(listOf("CN")))
        assertEquals("US", marks.find("N12345").single().iso)
        assertTrue(marks.find("FRA").isEmpty())
        assertTrue(marks.find("DLH").isEmpty())
        assertEquals("CH", marks.search("Schweiz", Locale.GERMAN).first().iso)
        assertTrue(marks.search("Fra", Locale.ENGLISH).isEmpty())
    }

    @Test fun elementsAreInTheirPlaces() {
        val index = ElementIndex.parse(asset("elements.tsv"))
        assertEquals(118, index.all.size)
        val fe = index.byNumber(26)!!
        assertEquals("Eisen", fe.nameDe)
        assertEquals(8 to 4, fe.group!! to fe.period)
        assertEquals("[Ar] 3d⁶ 4s²", fe.electronsShown)
        assertEquals(ElementKind.TRANSITION, fe.kind)
        assertEquals(ElementState.LIQUID, index.byNumber(80)!!.state)
        // corners and the f-block
        assertEquals(1 to 1, index.byNumber(1)!!.cell)
        assertEquals(18 to 1, index.byNumber(2)!!.cell)
        assertEquals(13 to 2, index.byNumber(5)!!.cell)
        assertEquals(4 to 6, index.byNumber(72)!!.cell)
        assertEquals(18 to 7, index.byNumber(118)!!.cell)
        assertEquals(3 to 9, index.byNumber(57)!!.cell)
        assertEquals(17 to 10, index.byNumber(103)!!.cell)
        // every cell once
        assertEquals(118, index.all.map { it.cell }.distinct().size)
        assertEquals(26, index.search("fe").first().z)
        assertEquals(26, index.search("Iron").first().z)
        assertEquals(79, index.search("Gold").first().z)
        assertEquals(26, index.search("26").single().z)
        assertTrue(index.byNumber(118)!!.stateExpected)
    }

    @Test fun batteriesByAnyName() {
        assertEquals("AA", batterySearch("Mignon").single().second.name)
        assertEquals("SR44", batterySearch("LR44").single().second.name)
        assertEquals("SR44", batterySearch("357").single().second.name)
        assertEquals("9 V", batterySearch("E-Block").single().second.name)
        assertEquals("9 V", batterySearch("9V").single().second.name)
        // a bare number only when whole
        assertTrue(batterySearch("3").isEmpty())
        assertEquals(CoinCode('C', 20, 32), coinCode("cr2032"))
        assertEquals(CoinCode('C', 9, 27), coinCode("CR927"))
        assertNull(coinCode("LR44"))
        // every name belongs to one size
        val names = BatteryGroups.flatMap { g -> g.sizes.flatMap { it.names } }
        assertEquals(names.size, names.distinct().size)
    }
}
