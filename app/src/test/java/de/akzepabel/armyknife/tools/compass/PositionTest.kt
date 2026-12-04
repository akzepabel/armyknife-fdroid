package de.akzepabel.armyknife.tools.compass

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PositionTest {
    @Test fun copiedTextAlwaysUsesDecimalPoints() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("52.52003, 13.40495", coordinatesText(52.520031, 13.404949))
        assertEquals("-33.86882, 151.20930", coordinatesText(-33.86882, 151.2093))
    }

    @Test fun sharedTextHasAMapLink() =
        assertEquals("52.52003, 13.40495\nhttps://maps.google.com/?q=52.52003,13.40495", positionShareText(52.52003, 13.40495))

    @Test fun shownLineHasHemisphereAndLocalDecimals() {
        assertEquals("52,52003° N", coordinateLine(52.52003, "N", "S", Locale.GERMANY))
        assertEquals("33.86882° S", coordinateLine(-33.86882, "N", "S", Locale.US))
        assertEquals("0.12760° W", coordinateLine(-0.1276, "E", "W", Locale.UK))
    }
}
