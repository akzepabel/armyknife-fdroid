package de.akzepabel.armyknife.tools.converter

import de.akzepabel.armyknife.home.HomeSearch
import de.akzepabel.armyknife.tools.converter.NumberSystem.BABYLONIAN
import de.akzepabel.armyknife.tools.converter.NumberSystem.BIN
import de.akzepabel.armyknife.tools.converter.NumberSystem.CHINESE
import de.akzepabel.armyknife.tools.converter.NumberSystem.DEC
import de.akzepabel.armyknife.tools.converter.NumberSystem.DUO
import de.akzepabel.armyknife.tools.converter.NumberSystem.EGYPTIAN
import de.akzepabel.armyknife.tools.converter.NumberSystem.HEX
import de.akzepabel.armyknife.tools.converter.NumberSystem.MAYA
import de.akzepabel.armyknife.tools.converter.NumberSystem.OCT
import de.akzepabel.armyknife.tools.converter.NumberSystem.RODS
import de.akzepabel.armyknife.tools.converter.NumberSystem.ROMAN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberSystemsTest {
    private val B = NumberSystems.BAR

    private fun type(s: NumberSystem, keys: String) = keys.fold(NumberSystems.empty(s)) { t, k -> NumberSystems.press(t, s, k) }

    @Test fun wholeNumbersInOtherBases() {
        assertEquals("1010 1101", NumberSystems.shown(173, BIN))
        assertEquals("255", NumberSystems.shown(173, OCT))
        assertEquals("125", NumberSystems.shown(173, DUO))
        assertEquals("AD", NumberSystems.shown(173, HEX))
        // ten and eleven in duodecimal; groups of four for hex
        assertEquals("AB", NumberSystems.shown(131, DUO))
        assertEquals("1 0000", NumberSystems.shown(65536, HEX))
        assertEquals("−1010", NumberSystems.shown(-10, BIN))
        assertEquals("1 994", NumberSystems.shown(1994, DEC))
    }

    @Test fun typingInAnyBase() {
        assertEquals("7CA", type(HEX, "7CA"))
        assertEquals(1994L, NumberSystems.value("7CA", HEX))
        // a digit the base doesn't have does nothing
        assertEquals("101", type(BIN, "1021"))
        assertFalse(NumberSystems.canType("1", BIN, '2'))
        assertFalse(NumberSystems.canType("1", DUO, 'C'))
        assertTrue(NumberSystems.canType("1", DUO, 'B'))
        assertEquals("−FF", type(HEX, "FF±"))
        assertEquals("0", type(HEX, "F<"))
        // no more than a whole number holds
        assertEquals("7FFFFFFFFFFFFFFF", type(HEX, "7FFFFFFFFFFFFFFFF"))
    }

    @Test fun romanNumerals() {
        assertEquals("MCMXCIV", NumberSystems.roman(1994))
        assertEquals("MMXXVI", NumberSystems.roman(2026))
        assertEquals("XLIX", NumberSystems.roman(49))
        assertEquals("MMMCMXCIX", NumberSystems.roman(3999))
        assertNull(NumberSystems.roman(0))
        // the thousands with a bar from 4000 on
        assertEquals("I${B}V$B", NumberSystems.roman(4000))
        assertEquals("X${B}I${B}I${B}CCCXLV", NumberSystems.roman(12_345))
        assertEquals("M$B", NumberSystems.roman(1_000_000))
        assertEquals("M${B}M${B}M${B}C${B}M${B}X${B}C${B}I${B}X${B}CMXCIX", NumberSystems.roman(3_999_999))
        assertNull(NumberSystems.roman(4_000_000))
    }

    @Test fun typingRomanNumeralsInTheStandardForm() {
        assertEquals("MCMXCIV", type(ROMAN, "mcmxciv"))
        assertEquals(1994L, NumberSystems.value("MCMXCIV", ROMAN))
        // letters that can't come next do nothing: no IIII, no IC
        assertEquals("III", type(ROMAN, "iiii"))
        assertEquals("I", type(ROMAN, "ic"))
        assertFalse(NumberSystems.canType("MCMXC", ROMAN, 'm'))
        assertTrue(NumberSystems.canType("MCMXC", ROMAN, 'i'))
        // the barred thousands: upper-case codes
        assertEquals("I${B}V$B", type(ROMAN, "IV"))
        assertEquals(4000L, NumberSystems.value(type(ROMAN, "IV"), ROMAN))
        assertEquals(12_345L, NumberSystems.value(type(ROMAN, "XIIcccxlv"), ROMAN))
        assertEquals(3_999_999L, NumberSystems.value(type(ROMAN, "MMMCMXCIXcmxcix"), ROMAN))
        // a barred I alone is 1000, which is M: only the start of I̅V̅ or I̅X̅
        assertNull(NumberSystems.value(type(ROMAN, "I"), ROMAN))
        assertFalse(NumberSystems.canType("I$B", ROMAN, 'i'))
        // nothing barred after a plain letter, and plain M after barred thousands is no standard numeral
        assertFalse(NumberSystems.canType("M", ROMAN, 'V'))
        assertFalse(NumberSystems.canType("V$B", ROMAN, 'm'))
        // delete takes a barred letter with its bar
        assertEquals("X$B", type(ROMAN, "XV<"))
        assertEquals("", type(ROMAN, "mcm∅"))
    }

    @Test fun howTheNumberIsMadeUp() {
        assertEquals("7·16² + 12·16 + 10", NumberSystems.spelled(1994, HEX))
        assertEquals("2⁷ + 2⁶ + 2⁵ + 2⁴ + 2³ + 2² + 2 + 1", NumberSystems.spelled(255, BIN))
        assertEquals("M + CM + XC + IV = 1\u202F000 + 900 + 90 + 4", NumberSystems.spelled(1994, ROMAN))
        assertEquals("I${B}V$B + D = 4\u202F000 + 500", NumberSystems.spelled(4500, ROMAN))
        assertEquals("7CA = 7·16² + 12·16 + 10", basesRelation(1994, DEC, HEX))
        assertNull(basesRelation(0, DEC, ROMAN))
    }

    private fun cp(vararg c: Int) = c.joinToString("") { Character.toString(it) }

    @Test fun oldSystemsWriteAndReadEveryNumber() {
        val samples = (0L..2000L) + listOf(3600L, 7200L, 10_010L, 100_000L, 100_010L, 1_000_001L, 9_999_999L, 100_000_001L, 120_000_000L, 100_001_000L, 999_999_999_999L)
        for (s in listOf(CHINESE, RODS, EGYPTIAN, BABYLONIAN, MAYA)) for (n in samples) {
            val text = NumberSystems.typed(n, s)
            if (text.isEmpty()) continue
            assertEquals("$s $n ($text)", n, NumberSystems.value(text, s))
        }
    }

    @Test fun countingRods() {
        // unit-digit and tens-digit forms alternate from the right
        assertEquals(cp(0x1D369, 0x1D368, 0x1D371, 0x1D363), NumberSystems.typed(1994, RODS))
        assertEquals("${cp(0x1D360)}〇${cp(0x1D364)}", NumberSystems.typed(105, RODS))
        // typing redraws: the 1 takes its tens form once a second digit follows
        assertEquals(cp(0x1D369, 0x1D364), type(RODS, "15"))
        assertEquals(cp(0x1D360), type(RODS, "15<"))
        assertEquals("〇", type(RODS, "05"))
        assertEquals("10³ + 9·10² + 9·10 + 4", NumberSystems.spelled(1994, RODS))
    }

    @Test fun chineseNumerals() {
        assertEquals("一千九百九十四", NumberSystems.typed(1994, CHINESE))
        assertEquals("十", NumberSystems.typed(10, CHINESE))
        assertEquals("十五", NumberSystems.typed(15, CHINESE))
        assertEquals("一百零五", NumberSystems.typed(105, CHINESE))
        assertEquals("一百一十", NumberSystems.typed(110, CHINESE))
        assertEquals("一万零一十", NumberSystems.typed(10_010, CHINESE))
        assertEquals("十万零一十", NumberSystems.typed(100_010, CHINESE))
        assertEquals("一亿零一", NumberSystems.typed(100_000_001, CHINESE))
        assertEquals("一亿零一千", NumberSystems.typed(100_001_000, CHINESE))
        assertEquals("零", NumberSystems.typed(0, CHINESE))
        assertEquals("壹仟玖佰玖拾肆", NumberSystems.spelled(1994, CHINESE))
        // typed in the standard form only
        assertEquals("一千九百九十四", type(CHINESE, "1q9b9s4"))
        assertEquals(1994L, NumberSystems.value(type(CHINESE, "1q9b9s4"), CHINESE))
        assertEquals("一千一", type(CHINESE, "1q1q"))
        assertEquals("一千零五", type(CHINESE, "1q05"))
        assertEquals(20_000_000L, NumberSystems.value(type(CHINESE, "2q w"), CHINESE))
        assertTrue(NumberSystems.canType("一千九百九十四", CHINESE, 'w'))
        assertFalse(NumberSystems.canType("一千九百九十四", CHINESE, '5'))
        assertEquals(100_000_005L, NumberSystems.value(type(CHINESE, "1y05"), CHINESE))
        assertNull(NumberSystems.value("一百五", CHINESE))
    }

    @Test fun egyptianNumerals() {
        val (one, ten, hundred, thousand) = AncientNumerals.EgyptianSigns
        assertEquals(thousand + hundred.repeat(9) + ten.repeat(9) + one.repeat(4), NumberSystems.typed(1994, EGYPTIAN))
        assertEquals("", NumberSystems.typed(0, EGYPTIAN))
        assertEquals("", NumberSystems.typed(10_000_000, EGYPTIAN))
        // largest first, at most nine of a sign
        assertEquals(thousand + ten, type(EGYPTIAN, "424"))
        assertEquals(one.repeat(9), type(EGYPTIAN, "1111111111"))
        assertEquals("$thousand + $hundred×9 + $ten×9 + $one×4 = 1000 + 900 + 90 + 4", NumberSystems.spelled(1994, EGYPTIAN))
    }

    @Test fun babylonianNumerals() {
        val thirtyThree = cp(0x1230D, 0x12417)
        val fourteen = cp(0x1230B, 0x12418)
        assertEquals("$thirtyThree $fourteen", NumberSystems.typed(1994, BABYLONIAN))
        assertEquals("33 ; 14 = 33·60 + 14", NumberSystems.spelled(1994, BABYLONIAN))
        // an empty inner place has its sign; there is no zero
        assertEquals("${cp(0x12415)} ${AncientNumerals.Placeholder} ${AncientNumerals.Placeholder}", NumberSystems.typed(3600, BABYLONIAN))
        assertEquals("", NumberSystems.typed(0, BABYLONIAN))
        // tens, then ones, then the next place
        assertEquals("$thirtyThree $fourteen", type(BABYLONIAN, "c3 a4"))
        assertEquals(1994L, NumberSystems.value(type(BABYLONIAN, "c3 a4"), BABYLONIAN))
        assertFalse(NumberSystems.canType(thirtyThree, BABYLONIAN, 'a'))
        assertFalse(NumberSystems.canType(thirtyThree, BABYLONIAN, '5'))
        assertFalse(NumberSystems.canType("", BABYLONIAN, '0'))
        assertEquals(60L, NumberSystems.value(type(BABYLONIAN, "1 0"), BABYLONIAN))
        // a place begun and still empty doesn't count yet
        assertEquals(33L, NumberSystems.value(type(BABYLONIAN, "c3 "), BABYLONIAN))
        assertEquals(thirtyThree, type(BABYLONIAN, "c3 <"))
    }

    @Test fun mayaNumerals() {
        assertEquals(cp(0x1D2E4, 0x1D2F3, 0x1D2EE), NumberSystems.typed(1994, MAYA))
        assertEquals(cp(0x1D2E0), NumberSystems.typed(0, MAYA))
        assertEquals("4 ; 19 ; 14 = 4·20² + 19·20 + 14", NumberSystems.spelled(1994, MAYA))
        assertEquals(1994L, NumberSystems.value(type(MAYA, "4JE"), MAYA))
        assertEquals(cp(0x1D2E0), type(MAYA, "05"))
    }

    @Test fun oldSystemsHaveNoNegativeNumbers() {
        assertNull(basesRelation(-5, DEC, MAYA))
        assertEquals("—", NumberSystems.shown(-5, RODS))
        assertEquals("", type(CHINESE, "±"))
    }

    @Test fun swappingCarriesTheNumber() {
        val s = ConverterState(Units.Bases, Units.Bases.unit("dec")!!, Units.Bases.unit("hex")!!, "255")
        assertEquals("FF", s.swapped().input)
        assertEquals(255L, s.swapped().wholeValue)
        assertEquals("CCLV", s.withFrom(Units.Bases.unit("roman")!!).input)
        assertEquals("11111111", s.withFrom(Units.Bases.unit("bin")!!).input)
    }

    @Test fun homeSearchReadsNumberSystems() {
        HomeSearch.numberSystem("255 in hex")!!.let {
            assertEquals(255L, it.value); assertEquals(DEC, it.from); assertEquals(HEX, it.targets.first())
        }
        assertEquals(255L, HomeSearch.numberSystem("0xFF")!!.value)
        assertEquals(DEC, HomeSearch.numberSystem("0xFF")!!.targets.first())
        assertEquals(10L, HomeSearch.numberSystem("0b1010")!!.value)
        assertEquals(255L, HomeSearch.numberSystem("ff hex")!!.value)
        assertEquals(ROMAN, HomeSearch.numberSystem("1994 in römisch")!!.targets.first())
        assertEquals(1994L, HomeSearch.numberSystem("MCMXCIV")!!.value)
        // no system named, a word, or a Roman numeral that isn't one
        assertNull(HomeSearch.numberSystem("255"))
        assertNull(HomeSearch.numberSystem("5 ft in cm"))
        assertNull(HomeSearch.numberSystem("mix"))
        assertNull(HomeSearch.numberSystem("IIII"))
        assertNull(HomeSearch.numberSystem("XL"))
        assertEquals(MAYA, HomeSearch.numberSystem("1994 in maya")!!.targets.first())
        assertEquals(EGYPTIAN, HomeSearch.numberSystem("1994 in ägyptisch")!!.targets.first())
    }
}
