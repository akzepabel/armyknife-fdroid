package de.akzepabel.armyknife.tools.lookup

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.akzepabel.armyknife.tools.lookup.school.SchoolEngines
import de.akzepabel.armyknife.tools.lookup.school.SchoolIndex
import de.akzepabel.armyknife.tools.lookup.school.SchoolMath
import de.akzepabel.armyknife.ui.theme.ArmyKnifeTheme
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.Locale

/** Build-only screenshot audit: every school page in both UI languages at 360 dp, 480 dpi, font scale 1.15. */
class SchoolCardsTest {
    @get:Rule val rule = createComposeRule()
    @Test fun drawEveryTopicAndEngineCase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val topics = SchoolIndex.get(context).topics
        val out = File(context.getExternalFilesDir(null), "school").apply { deleteRecursively(); mkdirs() }
        SchoolMath.overflows.clear()
        var selected by mutableStateOf(topics.first())
        var german by mutableStateOf(true)
        var calc by mutableStateOf(false)
        var inputs by mutableStateOf(mapOf("a" to "1", "b" to "−1", "c" to "−2"))
        val scroll = ScrollState(0)
        rule.setContent {
            val config = Configuration(LocalConfiguration.current).apply { setLocale(if (german) Locale.GERMANY else Locale.US) }
            CompositionLocalProvider(LocalDensity provides Density(3f, 1.15f), LocalConfiguration provides config) {
                ArmyKnifeTheme(darkTheme = false) {
                    Box(Modifier.requiredWidth(360.dp)) {
                        if (calc) SchoolEngines.forTopic(selected)?.let { SchoolCalcPage(selected, it, german, {}, inputs, scroll) }
                        else SchoolTopicPage(selected, german, {}, {}, scroll)
                    }
                }
            }
        }
        fun save(prefix: String) {
            rule.runOnIdle { scroll.dispatchRawDelta(-scroll.value.toFloat()) }
            rule.waitForIdle()
            var page = 0
            do {
                val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
                File(out, "${prefix}_$page.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (scroll.value >= scroll.maxValue) break
                rule.runOnIdle { scroll.dispatchRawDelta(scroll.viewportSize - 120f) }
                rule.waitForIdle()
                page++
            } while (page < 20)
        }
        for (language in listOf(true, false)) for (topic in topics) {
            rule.runOnIdle { german = language; selected = topic; calc = false }
            save("${topic.id}_${if (language) "de" else "en"}")
        }
        val abcFields = listOf("a", "b", "c")
        val cases = mapOf(
            "abc" to listOf(
                listOf("1", "−1", "−2"), listOf("3", "−2", "−1"), listOf("1", "−4", "4"),
                listOf("1", "2", "5"), listOf("2", "3", "−1"), listOf("0.5", "1.5", "−2"),
            ),
            "biquad" to listOf(
                listOf("1", "−5", "4"), listOf("1", "−4", "0"), listOf("1", "1", "−6"),
                listOf("1", "3", "2"), listOf("2", "0", "−8"), listOf("0", "1", "1"),
            ),
            "vertex" to listOf(
                listOf("2", "−8", "5"), listOf("1", "2", "0"), listOf("−1", "0", "4"),
                listOf("0.5", "−1", "1"), listOf("3", "2", "1"), listOf("0", "1", "1"),
            ),
        ).mapValues { (_, examples) -> examples.map { abcFields.zip(it).toMap() } } + mapOf(
            "derive" to listOf("x^3 - 3x^2 + 2", "4x⁴", "7", "½x²+x", "−x³+2x−5", "x^5").map { mapOf("f" to it) },
            "curve" to listOf("x³−3x", "x⁴−2x²", "x³", "x²−2x+1", "x³−x−1", "2x+1", "5", "x^5").map { mapOf("f" to it) },
            "dot" to listOf(
                listOf("3", "−2", "", "−1", "−5", ""), listOf("1", "0", "0", "0", "1", "0"),
                listOf("1", "2", "2", "2", "1", "−2"), listOf("1", "1", "", "2", "2", ""),
                listOf("0,5", "1,5", "", "1", "2", ""), listOf("0", "0", "", "1", "2", ""),
                listOf("1", "2", "3", "4", "5", ""),
            ).map { listOf("a1", "a2", "a3", "b1", "b2", "b3").zip(it).toMap() },
            "balance" to listOf("H2 + O2 -> H2O", "Fe+O2→Fe2O3", "C3H8+O2→CO2+H2O",
                "KMnO4+HCl→KCl+MnCl2+H2O+Cl2", "Ca(OH)2+HCl→CaCl2+H2O", "CuSO4·5H2O→CuSO4+H2O",
                "H2+O2→H2O2+H2O", "Na+Cl2→NaCl2", "Xy+O2->XyO", "H+ + OH- -> H2O")
                .map { mapOf("reaction" to it) },
            "molar" to listOf("H2SO4" to "", "Ca(OH)2" to "", "CuSO4·5H2O" to "", "C6H12O6" to "",
                "NaCl" to "58.44", "Xy" to "").map { mapOf("formula" to it.first, "m" to it.second) },
        )
        for (language in listOf(true, false)) for ((id, examples) in cases) {
            val topic = topics.first { SchoolEngines.forTopic(it)?.id == id }
            for ((i, values) in examples.withIndex()) {
                rule.runOnIdle { german = language; selected = topic; inputs = values; calc = true }
                save("${id}_${i}_${if (language) "de" else "en"}")
            }
        }
        File(out, "overflow.tsv").writeText(SchoolMath.overflows.distinct().joinToString("\n"))
    }
}
