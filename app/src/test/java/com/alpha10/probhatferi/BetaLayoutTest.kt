package com.alpha10.probhatferi

import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.BetaLayout
import com.alpha10.probhatferi.layout.beta.BetaLayoutAdapter
import com.alpha10.probhatferi.layout.beta.LayoutManager
import com.alpha10.probhatferi.layout.beta.OriginalLayout
import com.alpha10.probhatferi.typing.UnicodeComposer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BetaLayoutTest {

    @After
    fun tearDown() {
        LayoutManager.resetForTest()
    }

    private fun readBetaAssetJson(): String {
        val candidates = listOf(
            File("app/src/main/assets/${BetaLayout.ASSET_PATH}"),
            File("src/main/assets/${BetaLayout.ASSET_PATH}")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Beta asset not found in candidates: $candidates")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun defaultLayoutSettingIsOriginal() {
        val defaults = KeyboardSettings()
        assertEquals(BanglaLayoutId.ORIGINAL, defaults.banglaLayoutId)
    }

    @Test
    fun nobopollobAssetLoadsAll26NormalAnd26ShiftKeysExactly() {
        val def = BetaLayout.parseAndValidate(readBetaAssetJson())
        assertNotNull(def)
        requireNotNull(def)
        assertFalse(def.isFallback)
        assertEquals(BanglaLayoutId.BETA_DRAFT_6, def.id)
        assertEquals("নবপল্লব", def.displayName)
        assertEquals(26, def.keys.size)

        val expectedPairs = mapOf(
            "KeyQ" to ("ড" to "ঢ"),
            "KeyW" to ("চ" to "ছ"),
            "KeyE" to ("ত" to "থ"),
            "KeyR" to ("স" to "হ"),
            "KeyT" to ("দ" to "ধ"),
            "KeyY" to ("গ" to "ঘ"),
            "KeyU" to ("ব" to "ভ"),
            "KeyI" to ("\u09DF" to "য"),
            "KeyO" to ("ট" to "ঠ"),
            "KeyP" to ("ঙ" to "ঞ"),
            "KeyA" to ("শ" to "ষ"),
            "KeyS" to ("ক" to "খ"),
            "KeyD" to ("ন" to "ণ"),
            "KeyF" to ("র" to "ল"),
            "KeyG" to ("ম" to "\u0964"),
            "KeyH" to ("\u09CD" to "\u09C3"),
            "KeyJ" to ("\u09BE" to "অ"),
            "KeyK" to ("\u09BF" to "\u09C0"),
            "KeyL" to ("\u09C7" to "\u09C8"),
            "KeyZ" to ("\u0981" to "\u0983"),
            "KeyX" to ("\u09DC" to "\u09DD"),
            "KeyC" to ("প" to "ফ"),
            "KeyV" to ("জ" to "ঝ"),
            "KeyB" to ("\u0982" to "\u09CE"),
            "KeyN" to ("\u09CB" to "\u09CC"),
            "KeyM" to ("\u09C1" to "\u09C2")
        )

        val allChars = mutableSetOf<String>()
        expectedPairs.forEach { (code, pair) ->
            val mapping = def.keys[code]
            assertNotNull("Missing mapping for $code", mapping)
            assertEquals("Normal mismatch for $code", pair.first, mapping?.base)
            assertEquals("Shift mismatch for $code", pair.second, mapping?.shift)
            assertFalse("Dotted circle must not leak into normal output for $code", mapping!!.base.contains('\u25CC'))
            assertFalse("Dotted circle must not leak into shift output for $code", mapping.shift.contains('\u25CC'))
            assertTrue("Duplicate normal char on $code: ${mapping.base}", allChars.add(mapping.base))
            assertTrue("Duplicate shift char on $code: ${mapping.shift}", allChars.add(mapping.shift))
            assertTrue("No long-press collision expected on $code", mapping.longPress.isEmpty())
        }
        assertEquals(52, allChars.size)
    }

    @Test
    fun precomposedNuktaAndDandaCodePointsArePreservedVerbatim() {
        val def = BetaLayout.parseAndValidate(readBetaAssetJson())!!

        val iNormal = def.keys.getValue("KeyI").base
        assertEquals(1, iNormal.length)
        assertEquals(0x09DF, iNormal[0].code)

        val xNormal = def.keys.getValue("KeyX").base
        assertEquals(1, xNormal.length)
        assertEquals(0x09DC, xNormal[0].code)

        val xShift = def.keys.getValue("KeyX").shift
        assertEquals(1, xShift.length)
        assertEquals(0x09DD, xShift[0].code)

        val gShift = def.keys.getValue("KeyG").shift
        assertEquals(1, gShift.length)
        assertEquals(0x0964, gShift[0].code)
    }

    @Test
    fun unicodeComposerSupportsPrecomposedNuktaPreKarAndBackspace() {
        val ri = UnicodeComposer.composeBengaliInput("\u09BF", "\u09DC")
        assertEquals(1, ri.deleteBefore)
        assertEquals("\u09DC\u09BF", ri.commitText)

        val rhi = UnicodeComposer.composeBengaliInput("\u09C7", "\u09DD")
        assertEquals(1, rhi.deleteBefore)
        assertEquals("\u09DD\u09C7", rhi.commitText)

        val yi = UnicodeComposer.composeBengaliInput("\u09BF", "\u09DF")
        assertEquals(1, yi.deleteBefore)
        assertEquals("\u09DF\u09BF", yi.commitText)

        assertEquals(1, UnicodeComposer.backspaceDeleteLength("\u09DC", KeyboardLanguage.BENGALI))
        assertEquals(1, UnicodeComposer.backspaceDeleteLength("\u09DD", KeyboardLanguage.BENGALI))
        assertEquals(1, UnicodeComposer.backspaceDeleteLength("\u09DF", KeyboardLanguage.BENGALI))

        val ya = UnicodeComposer.composeBengaliInput("\u09DF", "\u09BE")
        assertEquals(0, ya.deleteBefore)
        assertEquals("\u09BE", ya.commitText)
    }

    @Test
    fun betaOnlySuggestionNormalizationConvertsDecomposedNuktasToPrecomposed() {
        assertEquals("\u09DC", BetaLayoutAdapter.toPrecomposedNukta("\u09A1\u09BC"))
        assertEquals("\u09DD", BetaLayoutAdapter.toPrecomposedNukta("\u09A2\u09BC"))
        assertEquals("\u09DF", BetaLayoutAdapter.toPrecomposedNukta("\u09AF\u09BC"))
        assertEquals("বা\u09DCি", BetaLayoutAdapter.toPrecomposedNukta("বা\u09A1\u09BCি"))
        assertEquals("আ\u09DFনা", BetaLayoutAdapter.toPrecomposedNukta("আ\u09AF\u09BCনা"))

        assertEquals(
            "বা\u09DCি",
            LayoutManager.normalizeSuggestionOutput(BanglaLayoutId.BETA_DRAFT_6, "বা\u09A1\u09BCি")
        )
        assertEquals(
            "বা\u09A1\u09BCি",
            LayoutManager.normalizeSuggestionOutput(BanglaLayoutId.ORIGINAL, "বা\u09A1\u09BCি")
        )
    }

    @Test
    fun malformedOrIncompleteJsonFallsBackSafelyToOriginalLayout() {
        assertNull(BetaLayout.parseAndValidate(""))
        assertNull(BetaLayout.parseAndValidate("{broken json"))
        assertNull(BetaLayout.parseAndValidate("""{"name":"Missing Shift","normal":{"a":"ব"}}"""))

        val fallback = LayoutManager.getLayout(BanglaLayoutId.BETA_DRAFT_6, context = null)
        assertTrue(fallback.isFallback)
        assertEquals(OriginalLayout.definition.keys, fallback.keys)
        assertEquals("।", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyG", true))
    }

    @Test
    fun layoutManagerResolvesNobopollobWithoutAffectingOriginalLayout() {
        val betaDef = BetaLayout.parseAndValidate(readBetaAssetJson())!!
        BetaLayout.setCachedForTest(betaDef)

        // নবপল্লব mappings
        assertEquals("ড", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyQ", false))
        assertEquals("ঢ", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyQ", true))
        assertEquals("\u09DF", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyI", false))
        assertEquals("য", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyI", true))
        assertEquals("ম", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyG", false))
        assertEquals("\u0964", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyG", true))
        assertEquals("\u09DC", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyX", false))
        assertEquals("\u09DD", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyX", true))

        // Original remains 100% untouched
        assertEquals(
            ProbhatBanglaLayout.KEYS.getValue("KeyF").base,
            LayoutManager.resolveKeyByCode(BanglaLayoutId.ORIGINAL, "KeyF", false)
        )
        assertEquals(
            ProbhatBanglaLayout.KEYS.getValue("KeyZ").shift,
            LayoutManager.resolveKeyByCode(BanglaLayoutId.ORIGINAL, "KeyZ", true)
        )
        assertEquals(
            ProbhatBanglaLayout.KEYS.getValue("KeyG").shift,
            LayoutManager.resolveKeyByCode(BanglaLayoutId.ORIGINAL, "KeyG", true)
        )

        // Preview rows reflect নবপল্লব
        val previewRows = BetaLayoutAdapter.buildPreviewRows(betaDef)
        assertEquals(2, previewRows.size)
        assertEquals(10, previewRows[0].size)
        assertEquals(9, previewRows[1].size)
        assertEquals("ড" to "ঢ", previewRows[0][0])
        assertEquals("\u09DF" to "য", previewRows[0][7])
        assertEquals("শ" to "ষ", previewRows[1][0])
        assertEquals("ম" to "\u0964", previewRows[1][4])
        assertEquals("\u25CC\u09CD" to "\u25CC\u09C3", previewRows[1][5])
    }

    @Test
    fun spacebarThreeLayoutCycleCoversOriginalNobopollobAndEnglish() {
        // Default BENGALI_FIRST order: Original -> নবপল্লব -> English -> Original
        val s1 = LayoutManager.nextKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.ORIGINAL, direction = 1)
        assertEquals(KeyboardLanguage.BENGALI, s1.language)
        assertEquals(BanglaLayoutId.BETA_DRAFT_6, s1.banglaLayoutId)

        val s2 = LayoutManager.nextKeyboardMode(s1.language, s1.banglaLayoutId, direction = 1)
        assertEquals(KeyboardLanguage.ENGLISH, s2.language)
        assertEquals(BanglaLayoutId.BETA_DRAFT_6, s2.banglaLayoutId)

        val s3 = LayoutManager.nextKeyboardMode(s2.language, s2.banglaLayoutId, direction = 1)
        assertEquals(KeyboardLanguage.BENGALI, s3.language)
        assertEquals(BanglaLayoutId.ORIGINAL, s3.banglaLayoutId)

        // Reverse swipe (left) from Original -> English -> নবপল্লব -> Original
        val r1 = LayoutManager.nextKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.ORIGINAL, direction = -1)
        assertEquals(KeyboardLanguage.ENGLISH, r1.language)
        assertEquals(BanglaLayoutId.ORIGINAL, r1.banglaLayoutId)

        val r2 = LayoutManager.nextKeyboardMode(r1.language, r1.banglaLayoutId, direction = -1)
        assertEquals(KeyboardLanguage.BENGALI, r2.language)
        assertEquals(BanglaLayoutId.BETA_DRAFT_6, r2.banglaLayoutId)

        val r3 = LayoutManager.nextKeyboardMode(r2.language, r2.banglaLayoutId, direction = -1)
        assertEquals(KeyboardLanguage.BENGALI, r3.language)
        assertEquals(BanglaLayoutId.ORIGINAL, r3.banglaLayoutId)

        // ENGLISH_FIRST order: English -> Original -> নবপল্লব -> English
        val e1 = LayoutManager.nextKeyboardMode(
            KeyboardLanguage.ENGLISH,
            BanglaLayoutId.ORIGINAL,
            direction = 1,
            englishFirst = true
        )
        assertEquals(KeyboardLanguage.BENGALI, e1.language)
        assertEquals(BanglaLayoutId.ORIGINAL, e1.banglaLayoutId)

        val e2 = LayoutManager.nextKeyboardMode(e1.language, e1.banglaLayoutId, direction = 1, englishFirst = true)
        assertEquals(KeyboardLanguage.BENGALI, e2.language)
        assertEquals(BanglaLayoutId.BETA_DRAFT_6, e2.banglaLayoutId)

        val e3 = LayoutManager.nextKeyboardMode(e2.language, e2.banglaLayoutId, direction = 1, englishFirst = true)
        assertEquals(KeyboardLanguage.ENGLISH, e3.language)
    }
}
