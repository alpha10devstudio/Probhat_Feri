package com.alpha10.probhatferi

import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.typing.UnicodeComposer
import com.alpha10.probhatferi.typing.WordSuggestionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbhatBanglaLayoutTest {

    @Test
    fun all26AlphaKeysAreMapped() {
        val total = ProbhatBanglaLayout.ALL_ROWS.flatten()
        assertEquals(26, total.size)
        total.forEach { code ->
            assertEquals(true, ProbhatBanglaLayout.KEYS.containsKey(code))
        }
    }

    @Test
    fun bengaliDigitsHave10Items() {
        assertEquals(10, ProbhatBanglaLayout.BENGALI_DIGITS.size)
        assertEquals("০", ProbhatBanglaLayout.BENGALI_DIGITS.first())
        assertEquals("৯", ProbhatBanglaLayout.BENGALI_DIGITS.last())
    }

    @Test
    fun specialModificationsArePreserved() {
        assertEquals("ঁ", ProbhatBanglaLayout.KEYS.getValue("KeyZ").base)
        assertEquals("ঃ", ProbhatBanglaLayout.KEYS.getValue("KeyZ").shift)
        assertEquals("ৎ", ProbhatBanglaLayout.KEYS.getValue("KeyA").shift)
        assertEquals("।", ProbhatBanglaLayout.KEYS.getValue("KeyG").shift)
        assertEquals("ত", ProbhatBanglaLayout.KEYS.getValue("KeyK").base)
        assertEquals("থ", ProbhatBanglaLayout.KEYS.getValue("KeyK").shift)
    }

    @Test
    fun unverifiedKeysRemainExplicitlyFlagged() {
        val unverifiedCodes = ProbhatBanglaLayout.KEYS.values
            .filter { !it.verified }
            .map { it.code }
            .toSet()
        assertEquals(setOf("KeyQ", "KeyW", "KeyP", "KeyF", "KeyX"), unverifiedCodes)
        assertFalse(ProbhatBanglaLayout.UNVERIFIED_ITEMS.isEmpty())
    }

    @Test
    fun hasantaAwareBackspaceDeletesConjunctLink() {
        val len = UnicodeComposer.backspaceDeleteLength("ক্র", KeyboardLanguage.BENGALI)
        assertEquals(2, len)
        val enLen = UnicodeComposer.backspaceDeleteLength("abc", KeyboardLanguage.ENGLISH)
        assertEquals(1, enLen)
    }

    @Test
    fun composesCompositeOKarAndOuKar() {
        val oKar = UnicodeComposer.composeBengaliInput("কে", "\u09BE")
        assertEquals(1, oKar.deleteBefore)
        assertEquals("\u09CB", oKar.commitText)

        val ouKar = UnicodeComposer.composeBengaliInput("কে", "\u09D7")
        assertEquals(1, ouKar.deleteBefore)
        assertEquals("\u09CC", ouKar.commitText)
    }

    @Test
    fun composesIndependentVowelsViaLinkKeyAndAa() {
        assertEquals("আ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09BE").commitText)
        assertEquals("ই", UnicodeComposer.composeBengaliInput("\u09CD", "\u09BF").commitText)
        assertEquals("ঈ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09C0").commitText)
        assertEquals("উ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09C1").commitText)
        assertEquals("ঊ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09C2").commitText)
        assertEquals("ঋ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09C3").commitText)
        assertEquals("এ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09C7").commitText)
        assertEquals("ঐ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09C8").commitText)
        assertEquals("ঔ", UnicodeComposer.composeBengaliInput("\u09CD", "\u09D7").commitText)
        assertEquals("আ", UnicodeComposer.composeBengaliInput("অ", "া").commitText)
    }

    @Test
    fun reordersPreKarBeforeConsonantAndConjunct() {
        val ki = UnicodeComposer.composeBengaliInput("ি", "ক")
        assertEquals(1, ki.deleteBefore)
        assertEquals("কি", ki.commitText)

        val stepHasanta = UnicodeComposer.composeBengaliInput("কি", "্")
        assertEquals(1, stepHasanta.deleteBefore)
        assertEquals("্ি", stepHasanta.commitText)

        val kshi = UnicodeComposer.composeBengaliInput("ক্ি", "ষ")
        assertEquals(1, kshi.deleteBefore)
        assertEquals("ষি", kshi.commitText)

        val kto = UnicodeComposer.composeBengaliInput("ক্তে", "া")
        assertEquals(1, kto.deleteBefore)
        assertEquals("ো", kto.commitText)
    }

    @Test
    fun wordSuggestionEngineReturnsAtMostThreeMatches() {
        val bn = WordSuggestionEngine.suggest("বাং", KeyboardLanguage.BENGALI, limit = 3)
        assertTrue(bn.isNotEmpty() && bn.size <= 3)
        assertTrue(bn.contains("বাংলা"))

        val en = WordSuggestionEngine.suggest("keyb", KeyboardLanguage.ENGLISH, limit = 3)
        assertTrue(en.isNotEmpty() && en.size <= 3)
        assertTrue(en.contains("keyboard"))
    }
}
