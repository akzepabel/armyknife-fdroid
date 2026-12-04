package de.akzepabel.armyknife.tools.ruler

import org.junit.Assert.assertEquals
import org.junit.Test

class RulerCalibrationTest {
    @Test fun inchAndMillimetreAgree() {
        val r = RulerScale(dpi = 420f)
        assertEquals(420f, r.px(25.4f), 1e-3f)
        assertEquals(25.4f, r.mm(r.pxPerInch), 1e-3f)
    }

    @Test fun calibrationScalesEverything() {
        val r = RulerScale(dpi = 400f, scale = 1.05f)
        assertEquals(CARD_WIDTH_MM / 25.4f * 400f * 1.05f, r.px(CARD_WIDTH_MM), 1e-2f)
        assertEquals(10f, r.mm(r.px(10f)), 1e-4f)
    }

    @Test fun scaleIsClampedAndStepped() {
        assertEquals(1.035f, normalizeScale(1.0337f), 1e-6f)
        assertEquals(MAX_SCALE, normalizeScale(2f), 0f)
        assertEquals(MIN_SCALE, normalizeScale(0.1f), 0f)
    }
}
