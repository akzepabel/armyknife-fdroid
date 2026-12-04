package de.akzepabel.armyknife.tools.lookup

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Banks, ISBN and E numbers, against the shipped lists. */
class BanksIsbnTest {
    private fun asset(name: String) = File("src/main/assets/lookup/$name").readLines().asSequence()
    private val banks = BankIndex.parse(asset("banks.tsv"))
    private val formats = IbanFormats.parse(asset("iban_formats.tsv"))
    private val isbn = IsbnIndex.parse(asset("isbn_ranges.tsv"), asset("isbn_publishers.txt"))
    private val additives = ENumberIndex.parse(asset("enumbers.tsv"))

    private fun iban(text: String) = (readBankQuery(text, banks, formats) as BankQuery.IbanQuery).reading

    @Test fun germanIbanFindsItsBank() {
        val r = iban("DE89 3704 0044 0532 0130 00")
        assertTrue(r.ok)
        assertEquals("Commerzbank", r.bank?.name)
        assertEquals("COBADEFFXXX", r.bank?.bic)
        assertEquals(listOf("37040044", "0532013000"), r.parts.map { it.second })
        assertEquals("DE89 3704 0044 0532 0130 00", r.grouped)
    }

    @Test fun austrianAndSwissBanksThroughTheirPaddedNumbers() {
        assertEquals("GIBAATWWXXX", iban("AT40 2011 1000 0001 2345").bank?.bic)
        assertEquals("UBSWCHZH80A", iban("CH95 0023 0000 0012 3456 7").bank?.bic)
    }

    @Test fun aTypoFailsTheCheckAndSaysWhatItShouldBe() {
        val r = iban("DE89 3704 0044 0532 0130 10")
        assertFalse(r.ok)
        assertEquals("13", r.computed)
    }

    @Test fun registrySamplesPassInEveryCountryTheyWereTried() {
        for (s in listOf("GB29 NWBK 6016 1331 9268 19", "FR14 2004 1010 0505 0001 3M02 606", "NL91 ABNA 0417 1643 00", "IE29 AIBK 9311 5212 3456 78", "BR97 0036 0305 0000 1000 9795 493P 1")) {
            val r = iban(s)
            assertTrue(s, r.complete)
            assertTrue(s, r.ok)
            assertNull(s, r.bank)
        }
    }

    @Test fun anIbanStillBeingTypedCountsItsLetters() {
        val r = iban("DE89 37")
        assertFalse(r.complete)
        assertFalse(r.ok)
        assertEquals(22, r.format.length)
    }

    @Test fun everyCountryFieldsAddUp() {
        for (line in asset("iban_formats.tsv")) {
            val c = line.split('\t')
            val f = formats[c[0]]!!
            assertEquals(c[0], f.length, 4 + f.fields.sumOf { it.length })
        }
    }

    @Test fun bicFindsItsBankEvenWithoutTheBranch() {
        val long = readBankQuery("UBSWCHZH80A", banks, formats) as BankQuery.BicQuery
        assertEquals("UBS Switzerland AG", long.reading.banks.first().name)
        assertEquals("80A", long.reading.branch)
        val short = readBankQuery("cobadeff", banks, formats) as BankQuery.BicQuery
        assertTrue(short.reading.banks.any { it.code == "37040044" })
        assertNull(short.reading.branch)
    }

    @Test fun aForeignBicIsReadButHasNoBank() {
        val r = (readBankQuery("NWBKGB2L", banks, formats) as BankQuery.BicQuery).reading
        assertTrue(r.banks.isEmpty())
        assertEquals("GB", r.country)
        assertEquals("2L", r.place)
    }

    @Test fun aWordShapedLikeABicSearchesTheNames() {
        val found = readBankQuery("BERLINER", banks, formats)
        assertTrue(found is BankQuery.Found)
        assertTrue((found as BankQuery.Found).banks.any { it.name == "Berliner Volksbank" })
    }

    @Test fun banksByNamePlaceAndCode() {
        assertTrue(banks.search("Sparkasse KölnBonn").any { it.code == "37050198" })
        assertTrue(banks.search("köln").any { it.place == "Köln" })
        assertEquals("Commerzbank", banks.search("37040044").first().name)
        assertEquals("Zürcher Kantonalbank", banks.find("CH", "00700")?.name)
        assertEquals("LI", banks.find("CH", "30172")?.country)
    }

    private fun book(text: String) = (Isbns.read(text, isbn) as IsbnQuery.Read).reading

    @Test fun isbn13TakenApart() {
        val r = book("978-3-16-148410-0")
        assertTrue(r.ok)
        assertEquals("978-3-16-148410-0", r.hyphenated)
        assertEquals("3-16-148410-X", r.isbn10)
        assertEquals("German language", r.group?.agency)
        assertEquals("16", r.publisher)
    }

    @Test fun isbn10GivesTheSameBook() {
        val r = book("3-16-148410-X")
        assertTrue(r.ok)
        assertTrue(r.fromTen)
        assertEquals("9783161484100", r.isbn13)
        assertTrue(r.libraryUrl.endsWith("query=9783161484100"))
    }

    @Test fun aBookIsLookedUpWhereItsGroupIs() {
        assertEquals("Deutsche Nationalbibliothek", book("978-3-16-148410-0").library.name)
        assertEquals("Bibliothèque nationale de France", book("9782070413119").library.name)
        assertEquals("Bibliothèque nationale de France", book("9791090636071").library.name)
        assertEquals("Library of Congress", book("9781402894626").library.name)
        val elsewhere = book("978" + "4003101018".take(9).let { it + Isbns.thirteenCheck("978$it") })
        assertEquals("WorldCat", elsewhere.library.name)
        assertEquals("https://search.worldcat.org/search?q=bn:" + elsewhere.isbn13, elsewhere.libraryUrl)
    }

    @Test fun aWrongCheckDigitIsCaught() {
        val r = book("978-3-16-148410-1")
        assertFalse(r.ok)
        assertEquals('0', r.computedCheck)
    }

    @Test fun otherGroupsSplitToo() {
        assertEquals("978-1-4028-9462-6", book("9781402894626").hyphenated)
        assertEquals("979-10-90636-07-1", book("9791090636071").hyphenated)
        assertNull(book("9791090636071").isbn10)
    }

    @Test fun notABook() {
        assertEquals(IsbnQuery.NotBook, Isbns.read("4006381333931", isbn))
        assertEquals(IsbnQuery.NotBook, Isbns.read("40063813339", isbn))
        assertEquals(IsbnQuery.Typing("97"), Isbns.read("97", isbn))
    }

    private fun start(text: String) = (Isbns.read(text, isbn) as IsbnQuery.Partial).partial

    @Test fun aStartNamesItsGroupThenItsPublisher() {
        assertNull(start("978").group)
        assertEquals("German language", start("978-3").group?.agency)
        val open = start("978-3-1")
        assertNull(open.publisher)
        assertEquals("1", open.rest)
        assertTrue(open.publisherOpen)
        val whole = start("978-3-16")
        assertEquals("16", whole.publisher)
        assertEquals("Mohr Siebeck Verlag", whole.publisherName?.nameDe)
        assertEquals("978-3-16", whole.hyphenated)
        assertEquals("148", start("978316148").rest)
        assertEquals("978-3-16-148", start("978316148").hyphenated)
    }

    @Test fun aStartWithoutItsLeadReadsAsAnIsbn10() {
        val p = start("3-16")
        assertEquals("", p.lead)
        assertEquals("German language", p.group?.agency)
        assertEquals("16", p.publisher)
        assertEquals("3-16", p.hyphenated)
    }

    @Test fun aLongerGroupWaitsForItsWholePrefix() {
        assertNull(start("97860").group)
        assertEquals("Türkiye", start("978605").group?.agency)
    }

    @Test fun tenDigitsOnTheWayToAnIsbn13AreNoIsbn10() {
        assertEquals("German language", start("9783161484").group?.agency)
        val nigerian = Isbns.read("978" + "000000" + Isbns.tenCheck("978000000"), isbn)
        assertTrue(nigerian is IsbnQuery.Read)
    }

    @Test fun aWholeIsbnNamesItsPublisher() {
        assertEquals("Mohr Siebeck Verlag", book("978-3-16-148410-0").publisherName?.nameDe)
        assertNull(book("9791090636071").publisherName)
    }

    @Test fun smallerGermanPublishersFromTheNationalLibrary() {
        assertEquals("Verlag Ph. C.W. Schmidt", start("3-87707").publisherName?.nameDe)
        assertEquals("Verlag Ph. C.W. Schmidt", start("978-3-87707").publisherName?.nameDe)
        assertEquals("C.H. Beck", start("978-3-406").publisherName?.nameEn)
    }

    @Test fun publisherPrefixesAllFitTheRanges() {
        assertEquals(32877, isbn.publisherPrefixes.size)
        for (prefix in isbn.publisherPrefixes) {
            assertEquals(prefix, prefix, isbn.partial(prefix).let { (it.group?.prefix ?: "") + it.publisher })
        }
    }

    private fun named(text: String, locale: Locale = Locale.GERMAN) = (Isbns.read(text, isbn, locale) as IsbnQuery.Named).hits

    @Test fun aPublishersNameFindsItsPrefix() {
        val hit = named("Ph. C.W. Schmidt").single()
        assertEquals("978387707", hit.prefix)
        assertEquals("978-3-87707", hit.hyphenated)
        assertEquals("87707", hit.publisher)
        assertEquals("German language", hit.group?.agency)
    }

    @Test fun nameSearchIgnoresCaseAccentsAndDots() {
        assertTrue(named("ch beck").any { it.hyphenated == "978-3-406" })
        assertTrue(named("MOHR SIEBECK").any { it.hyphenated == "978-3-16" })
        assertTrue(named("editions du cerf").all { it.publisherName != null })
    }

    @Test fun aGroupsNameFindsItsPrefixInTheAppsLanguage() {
        assertEquals("978-3", named("Deutsch").first().hyphenated)
        assertEquals("978-3", named("German", Locale.ENGLISH).first().hyphenated)
        assertEquals("Türkiye", named("Türkiye").first().group?.agency)
    }

    @Test fun namesStartingWithTheSearchComeFirstInTheAppsLanguage() {
        val first = named("verlag", Locale.ENGLISH).first { it.publisherName != null }.publisherName!!
        assertTrue(first.name(false), first.name(false).lowercase().filter { it.isLetter() }.startsWith("verlag"))
    }

    @Test fun aLongListSaysHowManyThereAre() {
        val r = isbn.search("verlag", Locale.GERMAN, 200)
        assertEquals(200, r.hits.size)
        assertTrue(r.total > 200)
        assertTrue(isbn.search("verlag", Locale.GERMAN).hits.first().publisherName!!.nameDe.lowercase().filter { it.isLetter() }.startsWith("verlag"))
    }

    @Test fun anIsbn10sXIsNoName() {
        assertTrue(Isbns.read("3-16-148410-x", isbn) is IsbnQuery.Read)
        assertTrue(Isbns.read("x", isbn) is IsbnQuery.Typing)
        assertTrue(named("zzzzqqqq").isEmpty())
    }

    @Test fun aHitsPrefixReadsBackAsItsPublisher() {
        val hit = named("Schmidt").first { it.publisher != null }
        assertEquals(hit.publisherName, start(hit.hyphenated).publisherName)
    }

    @Test fun groupNamesInTheAppsLanguage() {
        assertEquals("Deutsch", Isbns.groupName("German language", Locale.GERMAN))
        assertEquals("Frankreich", Isbns.groupName("France", Locale.GERMAN))
        assertEquals("France", Isbns.groupName("France", Locale.ENGLISH))
        assertEquals("former U.S.S.R", Isbns.groupName("former U.S.S.R", Locale.GERMAN))
    }

    @Test fun additivesAsTheArticleHasThem() {
        val e = additives.find("E330")
        assertNotNull(e)
        assertEquals("Citronensäure", e!!.nameDe)
        assertEquals("Citric acid", e.nameEn)
        assertEquals("nicht festgelegt", e.adi)
        assertFalse(e.struck)
        assertTrue(AdditiveClass.ACID in e.classes)
        assertEquals("40", additives.find("e 951")?.adi)
        assertTrue(additives.find("E 171")!!.note.contains("verboten"))
        assertTrue(additives.find("E 103")!!.struck)
    }

    @Test fun theUnionListDecidesWhatMayBeUsed() {
        for (code in listOf("E 160b(i)", "E 160b(ii)", "E 246", "E 267", "E 322a", "E 345(i)", "E 960b", "E 960d", "E 1210")) {
            val e = additives.find(code)
            assertNotNull(code, e)
            assertFalse(code, e!!.struck)
        }
        assertEquals("Oat lecithin", additives.find("e322a")?.nameEn)
        assertEquals("Haferlecithin", additives.find("E 322 a")?.nameDe)
        assertTrue(additives.find("E 203")!!.struck)
        assertFalse(additives.find("E 160b")!!.struck)
        assertFalse(additives.find("E 470")!!.struck)
    }

    @Test fun footnotesInTheRegulationsWords() {
        val titanium = additives.find("E 171")!!
        assertTrue(titanium.struck)
        assertTrue(titanium.footnote(true).startsWith("Titandioxid ist in den Lebensmittelkategorien"))
        assertTrue(titanium.footnote(false).startsWith("Titanium dioxide is not authorised"))
        assertEquals("authorised until 31 May 2013.", additives.find("E 558")!!.footnote(false))
    }

    @Test fun theArticlesNamesStillFindAnAdditive() {
        val names: (AdditiveClass) -> String = { it.name }
        assertTrue(additives.search("FD&C Yellow 5", names).any { it.code == "E 102" })
    }

    @Test fun aRowspanNoteReachesEveryRow() {
        assertTrue(additives.find("E 301")!!.note.startsWith("Vitamin C."))
    }

    @Test fun noMarkupLeftInTheLists() {
        for (e in additives.all) for (s in listOf(e.nameDe, e.nameEn, e.adi, e.note, e.footnoteDe, e.footnoteEn, e.otherNames)) {
            assertFalse(e.code + ": " + s, Regex("\\[\\[|\\]\\]|\\{\\{|\\}\\}|<[a-zA-Z/]|&nbsp;|''").containsMatchIn(s))
        }
        assertTrue(additives.all.all { it.code.startsWith("E ") && it.nameDe.isNotEmpty() })
    }

    @Test fun additivesByNumberNameAndClass() {
        val names: (AdditiveClass) -> String = { if (it == AdditiveClass.SWEETENER) "Süßungsmittel" else it.name }
        assertTrue(additives.search("330", names).any { it.code == "E 330" })
        assertTrue(additives.search("Aspartam", names).any { it.code == "E 951" })
        assertTrue(additives.search("Süßungs", names).any { it.code == "E 951" })
        assertNull(additives.find("Aspartam"))
    }
}
