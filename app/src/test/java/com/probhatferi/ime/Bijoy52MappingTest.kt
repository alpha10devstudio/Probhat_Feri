package com.probhatferi.ime

import com.probhatferi.ime.data.KeyboardLanguage
import com.probhatferi.ime.layout.Bijoy52Mapping
import com.probhatferi.ime.typing.UnicodeComposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class Bijoy52MappingTest {

    @Test
    fun all26AlphaKeysAreMapped() {
        val total = Bijoy52Mapping.ALL_ROWS.flatten()
        assertEquals(26, total.size)
        total.forEach { code ->
            assertEquals(true, Bijoy52Mapping.KEYS.containsKey(code))
        }
    }

    @Test
    fun bengaliDigitsHave10Items() {
        assertEquals(10, Bijoy52Mapping.BENGALI_DIGITS.size)
        assertEquals("০", Bijoy52Mapping.BENGALI_DIGITS.first())
        assertEquals("৯", Bijoy52Mapping.BENGALI_DIGITS.last())
    }

    @Test
    fun specialModificationsArePreserved() {
        assertEquals("ঁ", Bijoy52Mapping.KEYS.getValue("KeyZ").base)
        assertEquals("ঃ", Bijoy52Mapping.KEYS.getValue("KeyZ").shift)
        assertEquals("ৎ", Bijoy52Mapping.KEYS.getValue("KeyA").shift)
        assertEquals("।", Bijoy52Mapping.KEYS.getValue("KeyG").shift)
        assertEquals("ত", Bijoy52Mapping.KEYS.getValue("KeyK").base)
        assertEquals("থ", Bijoy52Mapping.KEYS.getValue("KeyK").shift)
    }

    @Test
    fun unverifiedKeysRemainExplicitlyFlagged() {
        val unverifiedCodes = Bijoy52Mapping.KEYS.values.filter { !it.verified }.map { it.code }.toSet()
        assertEquals(setOf("KeyQ", "KeyW", "KeyP", "KeyF", "KeyX"), unverifiedCodes)
        assertFalse(Bijoy52Mapping.UNVERIFIED_ITEMS.isEmpty())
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
        assertEquals("\u09CB", oKar.commitText) // ো

        val ouKar = UnicodeComposer.composeBengaliInput("কে", "\u09D7")
        assertEquals(1, ouKar.deleteBefore)
        assertEquals("\u09CC", ouKar.commitText) // ৌ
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
}
