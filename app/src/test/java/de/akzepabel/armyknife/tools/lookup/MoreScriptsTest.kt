package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoreScriptsTest {
    @Test fun generatedTablesCoverRequestedAlphabets() {
        assertEquals(46, MoreScripts.hiraganaBase.size)
        assertEquals(46, MoreScripts.katakanaBase.size)
        assertEquals(33, ScriptRomanizationData.georgian.size)
        assertEquals(38, ScriptRomanizationData.armenian.size)
        assertEquals(21, ScriptRomanizationData.koreanVowels.size)
        assertEquals(51, MoreScripts.koreanKeys.size)
        assertEquals("shi", Alphabet.HIRAGANA.latinOf("し", false))
        assertEquals("kya", ScriptRomanizationData.kana["きゃ"])
        assertEquals("ja", ScriptRomanizationData.katakana["ジャ"])
        assertEquals("ch'", ScriptRomanizationData.georgian["ჭ"])
        assertEquals("č̣", Alphabet.ARMENIAN.latinOf("ճ", false))
        assertEquals("wo", ScriptRomanizationData.koreanVowels["ㅝ"])
    }

    @Test fun hepburnArticleExamples() {
        assertEquals("kekka", Alphabet.HIRAGANA.toLatin("けっか", false))
        assertEquals("matcha", Alphabet.HIRAGANA.toLatin("まっちゃ", false))
        assertEquals("kotchi", Alphabet.HIRAGANA.toLatin("こっち", false))
        assertEquals("shin'yo", Alphabet.HIRAGANA.toLatin("しんよ", false))
        assertEquals("sērā", Alphabet.KATAKANA.toLatin("セーラー", false))
        assertEquals("takushī", Alphabet.KATAKANA.toLatin("タクシー", false))
        assertEquals("souru", Alphabet.KATAKANA.toLatin("ソウル", false))
        assertEquals("東京 tōkyō", Alphabet.HIRAGANA.toLatin("東京 とうきょう", false))
        assertEquals("セーラー", Alphabet.KATAKANA.fromLatin("sērā", false))
        assertEquals("とうきょう", Alphabet.HIRAGANA.fromLatin("tōkyō", false))
    }

    @Test fun hangulArticleExamplesAndComposition() {
        assertEquals("annyeonghaseyo", Alphabet.HANGUL.toLatin("안녕하세요", false))
        assertEquals("hongbitna", Alphabet.HANGUL.toLatin("홍빛나", false))
        assertEquals("byeok", Alphabet.HANGUL.toLatin("벽", false))
        assertEquals("bak", Alphabet.HANGUL.toLatin("밖", false))
        var typed = ""
        for (j in listOf("ㅎ", "ㅏ", "ㄴ", "ㄱ", "ㅡ", "ㄹ")) typed = MoreScripts.appendJamo(typed, j)
        assertEquals("한글", typed)
        assertEquals("한글", Alphabet.HANGUL.fromLatin("hangeul", false))
        assertEquals("안녕하세요", Alphabet.HANGUL.fromLatin("annyeonghaseyo", false))
        assertEquals(" 아", MoreScripts.appendJamo(" ", "ㅏ"))
        assertEquals("값", listOf("ㄱ", "ㅏ", "ㅄ").fold("") { s, j -> MoreScripts.appendJamo(s, j) })
    }

    @Test fun georgianAndArmenianTablesAndDetection() {
        assertEquals("sakartvelo", Alphabet.GEORGIAN.toLatin("საქართველო", false))
        assertEquals("tʼ", Alphabet.ARMENIAN.toLatin("թ", false))
        assertEquals("Tʼ", Alphabet.ARMENIAN.toLatin("Թ", false))
        assertEquals("Թ", Alphabet.ARMENIAN.fromLatin("Tʼ", false))
        assertEquals(Alphabet.HIRAGANA, Alphabets.detect("かな"))
        assertEquals(Alphabet.KATAKANA, Alphabets.detect("カナ"))
        assertEquals(Alphabet.HANGUL, Alphabets.detect("한글"))
        assertEquals(Alphabet.GEORGIAN, Alphabets.detect("ქართული"))
        assertEquals(Alphabet.ARMENIAN, Alphabets.detect("հայերեն"))
        assertNull(Alphabets.detect("Latin"))
    }
}
