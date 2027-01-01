package com.alpha10.probhatferi

import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.BetaLayout
import com.alpha10.probhatferi.layout.beta.LayoutManager
import com.alpha10.probhatferi.layout.beta.OriginalLayout
import com.alpha10.probhatferi.layout.shadhin.CustomBanglaLayout
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaCharacters
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaCodec
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaDefaults
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaNaming
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadhinBanglaTest {

    @After
    fun tearDown() {
        ShadhinBanglaRepository.resetForTest()
        LayoutManager.resetForTest()
    }

    @Test
    fun exactAutoNamingSequenceAndGapReuse() {
        val expected = listOf(
            "স্বাধীন বাংলা",
            "স্বাধীন বাংলা ওয়ান",
            "স্বাধীন বাংলা টু",
            "স্বাধীন বাংলা থ্রি",
            "স্বাধীন বাংলা ফোর",
            "স্বাধীন বাংলা ফাইভ",
            "স্বাধীন বাংলা সিক্স",
            "স্বাধীন বাংলা সেভেন",
            "স্বাধীন বাংলা এইট",
            "স্বাধীন বাংলা নাইন",
            "স্বাধীন বাংলা টেন",
            "স্বাধীন বাংলা ১১"
        )
        val created = mutableListOf<String>()
        for (i in expected.indices) {
            val next = ShadhinBanglaNaming.nextAutoName(created)
            assertEquals("Mismatch at index $i", expected[i], next)
            created.add(next)
        }

        // Removing an earlier item reuses its freed slot cleanly without touching other names.
        created.remove("স্বাধীন বাংলা টু")
        assertEquals("স্বাধীন বাংলা টু", ShadhinBanglaNaming.nextAutoName(created))
    }

    @Test
    fun normalAndShiftLayersAreStrictlyIndependent() {
        val base = ShadhinBanglaDefaults.createStarterLayout(id = "c1", name = "স্বাধীন বাংলা", nowMs = 100L)
        val origA = base.valueForKey("a", isShift = false)
        val origShiftA = base.valueForKey("a", isShift = true)

        val normalEdited = base.withNormalKey("a", "ক্ষ")
        assertEquals("ক্ষ", normalEdited.valueForKey("a", isShift = false))
        assertEquals(origShiftA, normalEdited.valueForKey("a", isShift = true))
        // Original object remains immutable
        assertEquals(origA, base.valueForKey("a", isShift = false))

        val shiftEdited = normalEdited.withShiftKey("a", "জ্ঞ")
        assertEquals("ক্ষ", shiftEdited.valueForKey("a", isShift = false))
        assertEquals("জ্ঞ", shiftEdited.valueForKey("a", isShift = true))
    }

    @Test
    fun swapKeysAffectsOnlyActiveLayer() {
        val base = ShadhinBanglaDefaults.createStarterLayout(id = "c1", name = "স্বাধীন বাংলা", nowMs = 100L)
        val kN = base.valueForKey("k", isShift = false)
        val lN = base.valueForKey("l", isShift = false)
        val kS = base.valueForKey("k", isShift = true)
        val lS = base.valueForKey("l", isShift = true)

        val swappedNormal = base.swapKeys("k", "l", isShift = false)
        assertEquals(lN, swappedNormal.valueForKey("k", isShift = false))
        assertEquals(kN, swappedNormal.valueForKey("l", isShift = false))
        assertEquals(kS, swappedNormal.valueForKey("k", isShift = true))
        assertEquals(lS, swappedNormal.valueForKey("l", isShift = true))

        val swappedShift = swappedNormal.swapKeys("k", "l", isShift = true)
        assertEquals(lN, swappedShift.valueForKey("k", isShift = false))
        assertEquals(kN, swappedShift.valueForKey("l", isShift = false))
        assertEquals(lS, swappedShift.valueForKey("k", isShift = true))
        assertEquals(kS, swappedShift.valueForKey("l", isShift = true))
    }

    @Test
    fun multipleCustomLayoutsStayIsolatedFromEachOtherAndOriginals() {
        val originalF = OriginalLayout.definition.keys.getValue("KeyF").base
        val layoutA = ShadhinBanglaDefaults.createStarterLayout("a", "স্বাধীন বাংলা", 1L)
            .withNormalKey("f", "খ")
        val layoutB = ShadhinBanglaDefaults.createStarterLayout("b", "স্বাধীন বাংলা ওয়ান", 2L)
            .withNormalKey("f", "ঘ")
            .withShiftKey("f", "ঙ")

        ShadhinBanglaRepository.setLayoutsForTest(listOf(layoutA, layoutB))

        assertEquals("খ", LayoutManager.resolveKeyByCode(BanglaLayoutId.CUSTOM, "KeyF", false, customLayoutId = "a"))
        assertEquals("ঘ", LayoutManager.resolveKeyByCode(BanglaLayoutId.CUSTOM, "KeyF", false, customLayoutId = "b"))
        assertEquals("ঙ", LayoutManager.resolveKeyByCode(BanglaLayoutId.CUSTOM, "KeyF", true, customLayoutId = "b"))
        assertEquals(originalF, LayoutManager.resolveKeyByCode(BanglaLayoutId.ORIGINAL, "KeyF", false))
        assertNotEquals(
            LayoutManager.resolveKeyByCode(BanglaLayoutId.CUSTOM, "KeyF", false, customLayoutId = "a"),
            LayoutManager.resolveKeyByCode(BanglaLayoutId.CUSTOM, "KeyF", false, customLayoutId = "b")
        )
    }

    @Test
    fun codecRoundTripPreservesZwjNuktasAndCombiningMarks() {
        val layout = ShadhinBanglaDefaults.createStarterLayout("rt1", "স্বাধীন বাংলা", 999L)
            .withNormalKey("q", "র\u200D্য")
            .withShiftKey("q", "\u09DC")
            .withNormalKey("w", "\u09DD")
            .withShiftKey("w", "\u09DF")
            .withNormalKey("e", "\u09BE")
            .withShiftKey("e", "\u09CD")
            .withNormalKey("r", "\u0982")
            .withShiftKey("r", "\u0964")

        val json = ShadhinBanglaCodec.encodeList(listOf(layout))
        val decoded = ShadhinBanglaCodec.decodeList(json)
        assertEquals(1, decoded.size)
        val item = decoded.first()
        assertTrue(item.isValid())
        assertEquals("rt1", item.id)
        assertEquals("স্বাধীন বাংলা", item.name)
        assertEquals("র\u200D্য", item.valueForKey("q", isShift = false))
        assertEquals("\u09DC", item.valueForKey("q", isShift = true))
        assertEquals("\u09DD", item.valueForKey("w", isShift = false))
        assertEquals("\u09DF", item.valueForKey("w", isShift = true))
        assertEquals("\u09BE", item.valueForKey("e", isShift = false))
        assertEquals("\u09CD", item.valueForKey("e", isShift = true))
        assertEquals("\u0982", item.valueForKey("r", isShift = false))
        assertEquals("\u0964", item.valueForKey("r", isShift = true))
    }

    @Test
    fun characterPaletteContainsNoDottedCirclePlaceholders() {
        for (cat in ShadhinBanglaCharacters.CATEGORIES) {
            for (ch in cat.characters) {
                assertFalse(
                    "Dotted circle leaked into category ${cat.title}: $ch",
                    ch.contains('\u25CC')
                )
            }
        }
    }

    @Test
    fun missingCustomLayoutFallsBackSafelyToOriginal() {
        val resolved = LayoutManager.getLayout(
            BanglaLayoutId.CUSTOM,
            context = null,
            customLayoutId = "non_existent_id"
        )
        assertTrue(resolved.isFallback)
        assertEquals(OriginalLayout.definition.keys, resolved.keys)
    }

    @Test
    fun spacebarCycleIncludesCustomLayoutsAndPreservesSelectionAcrossEnglish() {
        val c1 = ShadhinBanglaDefaults.createStarterLayout("c1", "স্বাধীন বাংলা", 1L)
        val c2 = ShadhinBanglaDefaults.createStarterLayout("c2", "স্বাধীন বাংলা ওয়ান", 2L)
        val customs = listOf(c1, c2)

        // Forward ring: Original -> নবপল্লব -> c1 -> c2 -> English -> Original
        val s1 = LayoutManager.nextKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.ORIGINAL, 1, customLayouts = customs)
        assertEquals(BanglaLayoutId.BETA_DRAFT_6, s1.banglaLayoutId)

        val s2 = LayoutManager.nextKeyboardMode(s1.language, s1.banglaLayoutId, 1, currentCustomLayoutId = s1.customLayoutId, customLayouts = customs)
        assertEquals(BanglaLayoutId.CUSTOM, s2.banglaLayoutId)
        assertEquals("c1", s2.customLayoutId)

        val s3 = LayoutManager.nextKeyboardMode(s2.language, s2.banglaLayoutId, 1, currentCustomLayoutId = s2.customLayoutId, customLayouts = customs)
        assertEquals(BanglaLayoutId.CUSTOM, s3.banglaLayoutId)
        assertEquals("c2", s3.customLayoutId)

        val s4 = LayoutManager.nextKeyboardMode(s3.language, s3.banglaLayoutId, 1, currentCustomLayoutId = s3.customLayoutId, customLayouts = customs)
        assertEquals(KeyboardLanguage.ENGLISH, s4.language)
        assertEquals(BanglaLayoutId.CUSTOM, s4.banglaLayoutId)
        assertEquals("c2", s4.customLayoutId)

        val s5 = LayoutManager.nextKeyboardMode(s4.language, s4.banglaLayoutId, 1, currentCustomLayoutId = s4.customLayoutId, customLayouts = customs)
        assertEquals(KeyboardLanguage.BENGALI, s5.language)
        assertEquals(BanglaLayoutId.ORIGINAL, s5.banglaLayoutId)

        // Reverse from Original goes to English while preserving active customLayoutId
        val r1 = LayoutManager.nextKeyboardMode(
            KeyboardLanguage.BENGALI,
            BanglaLayoutId.ORIGINAL,
            -1,
            currentCustomLayoutId = "c1",
            customLayouts = customs
        )
        assertEquals(KeyboardLanguage.ENGLISH, r1.language)
        assertEquals("c1", r1.customLayoutId)

        // Original and Beta constants remain completely untouched
        assertEquals(26, CustomBanglaLayout.REQUIRED_KEY_IDS.size)
        assertEquals("Original Layout", OriginalLayout.definition.displayName)
        assertEquals("নবপল্লব", BetaLayout.DEFAULT_DISPLAY_NAME)
    }
}
