package de.akzepabel.armyknife.tools.sun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class SunPlacesTest {
    private val index by lazy { TownIndex.parse(File("src/main/assets/sun/places.tsv").readLines().asSequence()) }

    @Test fun readsAllTowns() {
        assertTrue(index.towns.size > 30_000)
        val munich = index.search("München").first()
        assertEquals("Munich", munich.en)
        assertEquals("München", munich.name(Locale.GERMAN))
        assertEquals("Bayern · Deutschland", munich.sub(Locale.GERMAN))
    }

    @Test fun findsByAnyName() {
        assertEquals("FR", index.search("Paris").first().country)
        assertEquals("Moscow", index.search("Moskau").first().en)
        assertEquals("Milan", index.search("Milano").first().en)
        // a word of the name: Frankfurt am Main before smaller Frankfurts
        assertEquals("Frankfurt am Main", index.search("Frankfurt").first().en)
        assertTrue(index.search("Springfield").size > 3)
    }

    @Test fun zoneFromTheNearestTown() {
        assertEquals("Europe/Zurich", index.zoneAt(46.95, 7.45))
        assertEquals("Europe/Berlin", index.zoneAt(51.5, 7.47))
        // the middle of the Atlantic: by longitude
        assertEquals("Etc/GMT+2", index.zoneAt(30.0, -35.0))
    }

    @Test fun nearestTown() {
        val (town, km) = index.nearest(51.51, 7.47)
        assertEquals("Dortmund", town.en)
        assertTrue(km < 5)
    }

    @Test fun idsRoundTrip() {
        val id = SunPlaces.pointId(51.514, 7.466, "Europe/Berlin")
        assertEquals("pt:51.51,7.47,Europe/Berlin", id)
        assertTrue(SunPlaces.isValid(id))
        assertTrue(SunPlaces.isValid("berlin"))
        assertTrue(SunPlaces.isValid(SunStore.HERE))
        assertTrue(SunPlaces.isValid("gn:2867714"))
        assertEquals(false, SunPlaces.isValid("pt:1,2,Not/AZone"))
        assertEquals("51.51° N, 7.47° E", SunPlaces.coordinates(51.51, 7.47))
    }
}
