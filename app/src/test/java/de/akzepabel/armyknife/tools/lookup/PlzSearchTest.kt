package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlzSearchTest {
    private val places = File("src/main/assets/plz/places.bin").inputStream().use(PlzPlaces::parse)
    private val streets = File("src/main/assets/plz/streets.bin").inputStream().use { PlzStreets.parse(it, places) }

    @Test
    fun foldMatchesTheBuildScript() {
        assertEquals("strdes17juni", plzFold("Str. des 17. Juni"))
        assertEquals("lindenstr", plzFold("Lindenstraße"))
        assertEquals("lindenstr", plzFold("Lindenstrasse"))
        assertEquals("munchen", plzFold("München"))
    }

    @Test
    fun namesAreSortedByTheirKey() {
        var last = ""
        for (i in 0 until streets.size step 97) {
            val k = plzFold(streets.name(i))
            assertTrue("${streets.name(i)} after $last", k >= last)
            last = k
        }
    }

    @Test
    fun aPlzFindsItsPlaceAndVorwahl() {
        val r = searchPlz("85435", places, null, null)
        val p = (r.card as PlzHit.Code).plz
        assertEquals("85435", places.plz(p))
        assertEquals("Erding", places.gemName[places.plzGem[p][0]])
        assertEquals("08122", places.vorwahl(places.plzOnb[p][0]))
    }

    @Test
    fun aPlzWithALeadingZero() {
        val r = searchPlz("01067", places, null, null)
        assertEquals("01067", places.plz((r.card as PlzHit.Code).plz))
    }

    @Test
    fun aVorwahlAndAWholeNumber() {
        assertEquals("Erding", places.onbName[(searchPlz("08122", places, null, null).card as PlzHit.Vorwahl).onb])
        assertEquals("München", places.onbName[(searchPlz("089 1234567", places, null, null).card as PlzHit.Vorwahl).onb])
        assertTrue(searchPlz("081", places, null, null).rows.size > 10)
    }

    @Test
    fun aStreetNearestFirst() {
        val erding = 48.306 to 11.906
        val r = searchPlz("Lindenweg", places, streets, erding)
        assertEquals("Lindenweg", r.streetName)
        assertTrue(r.rows.size > 1000 || r.rows.size == 500)
        val first = (r.rows.first() as PlzHit.Street).street
        assertEquals("Berglern", places.gemName[first.gem])
        assertEquals("85459", places.plz(first.plz[0]))
    }

    @Test
    fun aStreetInAPlace() {
        val r = searchPlz("Lindenweg Berglern", places, streets, null)
        val s = (r.card as PlzHit.Street).street
        assertEquals("Berglern", places.gemName[s.gem])
        val byPlz = searchPlz("Kaufingerstr 80331", places, streets, null)
        assertTrue(byPlz.rows.isNotEmpty())
        assertTrue(byPlz.rows.all { (it as PlzHit.Street).street.plz.any { p -> places.plz(p) == "80331" } })
    }

    @Test
    fun aPlaceByName() {
        val r = searchPlz("Erding", places, streets, null)
        assertTrue(r.rows.first() is PlzHit.Place)
        assertEquals("Erding", places.gemName[(r.rows.first() as PlzHit.Place).gem])
    }
    @Test
    fun streetsByPlaceMatchesTheStreetsThemselves() {
        // the index reads only the Gemeinde numbers; it must list what streets(i) builds, in the same order
        val byPlace = PlzStreetsByPlace.build(places.gemName.size, streets)
        val ng = places.gemName.size
        val start = IntArray(ng + 1)
        for (i in 0 until streets.size) for (s in streets.streets(i)) start[s.gem + 1]++
        for (g in 0 until ng) start[g + 1] += start[g]
        val fill = start.copyOf()
        val names = IntArray(start[ng])
        for (i in 0 until streets.size) for (s in streets.streets(i)) names[fill[s.gem]++] = i
        assertTrue(start.contentEquals(byPlace.start))
        assertTrue(names.contentEquals(byPlace.names))
    }

    @Test
    fun aPlzListsItsStreets() {
        val p = places.plzIndex("85435")
        val r = searchPlz("85435", places, streets, null)
        assertTrue(r.rows.size > 50)
        assertTrue(r.rows.all { it is PlzHit.Street && p in it.street.plz })
    }
}
