package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CiphersTest {
    private fun enc(c: Cipher, s: String, shift: Int = 3, keyword: String = "", rails: Int = 3) = Ciphers.encode(c, s, shift, keyword, rails)
    private fun dec(c: Cipher, s: String, shift: Int = 3, keyword: String = "", rails: Int = 3) = Ciphers.decode(c, s, shift, keyword, rails)

    @Test fun shifts() {
        assertEquals("Khoor Zruog!", enc(Cipher.CAESAR, "Hello World!"))
        assertEquals("Hello World!", dec(Cipher.CAESAR, "Khoor Zruog!"))
        assertEquals("Uryyb, Jbeyq", enc(Cipher.ROT13, "Hello, World"))
        assertEquals("Hello, World", dec(Cipher.ROT13, "Uryyb, Jbeyq"))
        assertEquals("abc", dec(Cipher.CAESAR, "bcd", shift = 1))
        assertEquals("Grüße", enc(Cipher.ROT13, enc(Cipher.ROT13, "Grüße")))
        assertEquals("Svool", enc(Cipher.ATBASH, "Hello"))
        assertEquals("w6==@ (@C=5P", enc(Cipher.ROT47, "Hello World!"))
        assertEquals("Hello World!", dec(Cipher.ROT47, "w6==@ (@C=5P"))
    }

    @Test fun vigenere() {
        // the textbook example
        assertEquals("LXFOPVEFRNHR", enc(Cipher.VIGENERE, "ATTACKATDAWN", keyword = "LEMON"))
        assertEquals("Attack at dawn", dec(Cipher.VIGENERE, "Lxfopv ef rnhr", keyword = "lemon"))
        assertEquals("text", enc(Cipher.VIGENERE, "text", keyword = "123"))
    }

    @Test fun lettersAsNumbers() {
        assertEquals("8-5-12-12-15 23-15-18-12-4", enc(Cipher.A1Z26, "Hello World"))
        assertEquals("HELLO WORLD", dec(Cipher.A1Z26, "8-5-12-12-15 23-15-18-12-4"))
        assertEquals("HELLO", dec(Cipher.A1Z26, "8.5.12.12.15"))
        assertEquals("44 33 555 555 666 0 9 666 777 555 3", enc(Cipher.KEYPAD, "hello world"))
        assertEquals("HELLO WORLD", dec(Cipher.KEYPAD, "44 33 555 555 666 0 9 666 777 555 3"))
        assertEquals("23 15 31 31 34", enc(Cipher.POLYBIUS, "HELLO"))
        assertEquals("HELLO", dec(Cipher.POLYBIUS, "23 15 31 31 34"))
        assertEquals("IAM", dec(Cipher.POLYBIUS, enc(Cipher.POLYBIUS, "Jam")))
        assertEquals("CAT", dec(Cipher.TAP, enc(Cipher.TAP, "Kat")))
        assertEquals("WATER", dec(Cipher.TAP, "..... ..  . .  .... ....  . .....  .... .."))
        assertEquals("AABBB AABAA ABABB ABABB ABBBA", enc(Cipher.BACON, "Hello"))
        assertEquals("HELLO", dec(Cipher.BACON, "aabbbaabaaababbababbabbba"))
    }

    @Test fun oldScripts() {
        assertEquals("ᚦᛟᚱ ᛊᛁᛜᛊ", enc(Cipher.RUNES, "Thor sings"))
        assertEquals("THOR SINGS", dec(Cipher.RUNES, "ᚦᛟᚱ᛫ᛊᛁᛜᛊ"))
        assertEquals("ᚲᚨᛏᛉᛖ ᚲᚢᚨᛁ ᚨᛖ", enc(Cipher.RUNES, "Katze quai ä!"))
        assertEquals("ᚲᛊᚨᚹᛖᚱ", enc(Cipher.RUNES, "Xaver"))
        assertEquals("KONUNKZ", dec(Cipher.RUNES, "ᚴᚬᚾᚢᚾᚴᛦ"))
        assertEquals("SH", dec(Cipher.RUNES, "ᛋᚼ"))
        assertEquals("᚛ᚋᚐᚊ\u1680ᚉᚑᚏᚔ᚜", enc(Cipher.OGHAM, "Maq Cori"))
        assertEquals("MAQ CORI", dec(Cipher.OGHAM, "᚛ᚋᚐᚊ\u1680ᚉᚑᚏᚔ᚜"))
        assertEquals("᚛ᚉᚔᚍ᚜", enc(Cipher.OGHAM, "king"))
        assertEquals("", enc(Cipher.OGHAM, "123"))
        assertEquals("𓎡𓃭𓇋𓍯𓊪𓄿𓏏𓂋𓄿", enc(Cipher.HIEROGLYPHS, "Kleopatra"))
        assertEquals("KLIOPATRA", dec(Cipher.HIEROGLYPHS, "𓎡𓃭𓇋𓍯𓊪𓄿𓏏𓂋𓄿"))
        assertEquals("𓈙𓅱𓃭𓇋", enc(Cipher.HIEROGLYPHS, "Schule"))
        assertEquals("𓂋𓄿𓅓𓋴𓇋𓋴", enc(Cipher.HIEROGLYPHS, "Ramsès"))
        for (c in listOf(Cipher.RUNES, Cipher.OGHAM, Cipher.HIEROGLYPHS)) {
            assertEquals("hello, world 1", dec(c, "hello, world 1"))
            assertTrue(Ciphers.guess(enc(c, "the quick brown fox"), LetterFrequencies.parse(sequenceOf())).any { it.cipher == c })
        }
    }

    @Test fun transpositionsAndBytes() {
        assertEquals("WECRLTEERDSOEEFEAOCAIVDEN", enc(Cipher.RAIL_FENCE, "WEAREDISCOVEREDFLEEATONCE", rails = 3))
        assertEquals("WEAREDISCOVEREDFLEEATONCE", dec(Cipher.RAIL_FENCE, "WECRLTEERDSOEEFEAOCAIVDEN", rails = 3))
        for (r in 2..6) assertEquals("Meet me at noon", dec(Cipher.RAIL_FENCE, enc(Cipher.RAIL_FENCE, "Meet me at noon", rails = r), rails = r))
        assertEquals("olleH", enc(Cipher.REVERSE, "Hello"))
        assertEquals("SGVsbG8gV2VsdA==", enc(Cipher.BASE64, "Hello Welt"))
        assertEquals("Grüße", dec(Cipher.BASE64, enc(Cipher.BASE64, "Grüße")))
        assertNull(dec(Cipher.BASE64, "not base64!"))
        assertEquals("01001000 01101001", enc(Cipher.BINARY, "Hi"))
        assertEquals("Hi", dec(Cipher.BINARY, "0100100001101001"))
        assertEquals("48 69", enc(Cipher.HEX, "Hi"))
        assertEquals("Hi", dec(Cipher.HEX, "0x48 0x69"))
        assertEquals("72 105", enc(Cipher.DECIMAL, "Hi"))
        assertEquals("Hi", dec(Cipher.DECIMAL, "72,105"))
        assertNull(dec(Cipher.DECIMAL, "72 300"))
        assertNull(dec(Cipher.HEX, "00 01"))
    }

    private val freq = LetterFrequencies.parse(File("src/main/assets/lookup/letterfreq.tsv").readLines().asSequence())

    @Test fun guessesTheReading() {
        val rot = Ciphers.guess("Uryyb Jbeyq, gur gernfher yvrf haqre gur byq bnx", freq).first()
        assertEquals(Cipher.ROT13, rot.cipher)
        assertEquals("Hello World, the treasure lies under the old oak", rot.text)
        val caesar = Ciphers.guess(enc(Cipher.CAESAR, "Der Schatz liegt unter der alten Eiche", shift = 7), freq).first()
        assertEquals(Cipher.CAESAR to 7, caesar.cipher to caesar.key)
        assertTrue(caesar.german)
        assertEquals(Cipher.A1Z26, Ciphers.guess("20-8-5 11-5-25 9-19 21-14-4-5-18 20-8-5 13-1-20", freq).first().cipher)
        assertEquals(Cipher.BASE64, Ciphers.guess(enc(Cipher.BASE64, "Treffpunkt am Bahnhof"), freq).first().cipher)
        assertEquals(Cipher.ATBASH, Ciphers.guess(enc(Cipher.ATBASH, "meet at the bridge at midnight"), freq).first().cipher)
        assertTrue(Ciphers.guess("", freq).isEmpty())
    }
}

class CipherSearchTest {
    @Test fun homeSearchReadsCipherCommands() {
        val h = de.akzepabel.armyknife.home.HomeSearch
        assertEquals(de.akzepabel.armyknife.home.CipherCommand(Cipher.ROT13, 3, "uryyb"), h.cipher("rot13 uryyb"))
        assertEquals(de.akzepabel.armyknife.home.CipherCommand(Cipher.ROT13, 3, "Uryyb Jbeyq"), h.cipher("ROT 13 Uryyb Jbeyq"))
        assertEquals(de.akzepabel.armyknife.home.CipherCommand(Cipher.CAESAR, 5, "mjqqt"), h.cipher("Caesar 5 mjqqt"))
        assertEquals(de.akzepabel.armyknife.home.CipherCommand(Cipher.CAESAR, 3, "khoor"), h.cipher("cäsar khoor"))
        assertEquals(Cipher.ATBASH, h.cipher("atbash svool")!!.cipher)
        assertNull(h.cipher("caesar 30 abc"))
        assertNull(h.cipher("rot13"))
        assertNull(h.cipher("caesar salad"[0].toString()))
    }
}
