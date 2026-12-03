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
}
