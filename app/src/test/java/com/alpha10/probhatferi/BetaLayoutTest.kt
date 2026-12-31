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
    fun betaAssetLoadsAll26NormalAnd26ShiftKeysWithShiftZDanda() {
        val def = BetaLayout.parseAndValidate(readBetaAssetJson())
        assertNotNull(def)
        requireNotNull(def)
        assertFalse(def.isFallback)
        assertEquals(BanglaLayoutId.BETA_DRAFT_6, def.id)
        assertEquals("ProbhatFeri draft 6", def.displayName)
        assertEquals(26, def.keys.size)

        val expectedPairs = mapOf(
            "KeyQ" to ("ট" to "ঠ"),
            "KeyW" to ("প" to "ফ"),
            "KeyE" to ("ল" to "\u09DC"),
            "KeyR" to ("দ" to "ধ"),
            "KeyT" to ("\u09DF" to "\u09DD"),
            "KeyY" to ("ড" to "ঢ"),
            "KeyU" to ("হ" to "ৎ"),
            "KeyI" to ("ে" to "ৈ"),
            "KeyO" to ("ু" to "ৌ"),
            "KeyP" to ("ো" to "ঃ"),
            "KeyA" to ("ব" to "ভ"),
            "KeyS" to ("ন" to "ষ"),
            "KeyD" to ("র" to "ণ"),
            "KeyF" to ("ক" to "খ"),
            "KeyG" to ("ত" to "থ"),
            "KeyH" to ("ম" to "ৃ"),
            "KeyJ" to ("্" to "ং"),
            "KeyK" to ("া" to "অ"),
            "KeyL" to ("ি" to "ূ"),
            "KeyZ" to ("শ" to "\u0964"),
            "KeyX" to ("গ" to "ঘ"),
            "KeyC" to ("য" to "ঞ"),
            "KeyV" to ("স" to "ঙ"),
            "KeyB" to ("চ" to "ছ"),
            "KeyN" to ("ী" to "ঁ"),
            "KeyM" to ("জ" to "ঝ")
        )

        expectedPairs.forEach { (code, pair) ->
            val mapping = def.keys[code]
            assertNotNull("Missing mapping for $code", mapping)
            assertEquals("Normal mismatch for $code", pair.first, mapping?.base)
            assertEquals("Shift mismatch for $code", pair.second, mapping?.shift)
            assertTrue("No long-press collision expected on $code", mapping!!.longPress.isEmpty())
        }
    }

    @Test
    fun precomposedNuktaCodePointsArePreservedVerbatim() {
        val def = BetaLayout.parseAndValidate(readBetaAssetJson())!!

        val tNormal = def.keys.getValue("KeyT").base
        assertEquals(1, tNormal.length)
        assertEquals(0x09DF, tNormal[0].code)

        val eShift = def.keys.getValue("KeyE").shift
        assertEquals(1, eShift.length)
        assertEquals(0x09DC, eShift[0].code)

        val tShift = def.keys.getValue("KeyT").shift
        assertEquals(1, tShift.length)
        assertEquals(0x09DD, tShift[0].code)

        val zShift = def.keys.getValue("KeyZ").shift
        assertEquals(1, zShift.length)
        assertEquals(0x0964, zShift[0].code)
    }

    @Test
    fun unicodeComposerSupportsPrecomposedNuktaPreKarAndBackspace() {
        // Pre-kar (ি) reorders cleanly after precomposed ড় (U+09DC), ঢ় (U+09DD), য় (U+09DF)
        val ri = UnicodeComposer.composeBengaliInput("\u09BF", "\u09DC")
        assertEquals(1, ri.deleteBefore)
        assertEquals("\u09DC\u09BF", ri.commitText)

        val rhi = UnicodeComposer.composeBengaliInput("\u09C7", "\u09DD")
        assertEquals(1, rhi.deleteBefore)
        assertEquals("\u09DD\u09C7", rhi.commitText)

        val yi = UnicodeComposer.composeBengaliInput("\u09BF", "\u09DF")
        assertEquals(1, yi.deleteBefore)
        assertEquals("\u09DF\u09BF", yi.commitText)

        // Single precomposed nukta deletes in 1 step
        assertEquals(1, UnicodeComposer.backspaceDeleteLength("\u09DC", KeyboardLanguage.BENGALI))
        assertEquals(1, UnicodeComposer.backspaceDeleteLength("\u09DD", KeyboardLanguage.BENGALI))
        assertEquals(1, UnicodeComposer.backspaceDeleteLength("\u09DF", KeyboardLanguage.BENGALI))

        // Direct typing of precomposed য় + া does not decompose
        val ya = UnicodeComposer.composeBengaliInput("\u09DF", "\u09BE")
        assertEquals(0, ya.deleteBefore)
        assertEquals("\u09BE", ya.commitText)
    }

    @Test
    fun betaOnlySuggestionNormalizationConvertsDecomposedNuktasToPrecomposed() {
        // Decomposed sequences from dictionary -> Precomposed under BETA_DRAFT_6
        assertEquals("\u09DC", BetaLayoutAdapter.toPrecomposedNukta("\u09A1\u09BC"))
        assertEquals("\u09DD", BetaLayoutAdapter.toPrecomposedNukta("\u09A2\u09BC"))
        assertEquals("\u09DF", BetaLayoutAdapter.toPrecomposedNukta("\u09AF\u09BC"))
        assertEquals("বা\u09DCি", BetaLayoutAdapter.toPrecomposedNukta("বা\u09A1\u09BCি"))
        assertEquals("আ\u09DFনা", BetaLayoutAdapter.toPrecomposedNukta("আ\u09AF\u09BCনা"))

        // LayoutManager applies normalization ONLY for BETA_DRAFT_6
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

        // When no cached Beta definition exists and no Android Context is given, falls back cleanly
        val fallback = LayoutManager.getLayout(BanglaLayoutId.BETA_DRAFT_6, context = null)
        assertTrue(fallback.isFallback)
        assertEquals(OriginalLayout.definition.keys, fallback.keys)
        assertTrue(LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyG", true) == "।")
    }

    @Test
    fun layoutManagerResolvesBetaKeysWithoutAffectingOriginalLayout() {
        val betaDef = BetaLayout.parseAndValidate(readBetaAssetJson())!!
        BetaLayout.setCachedForTest(betaDef)

        // Beta mappings
        assertEquals("ক", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyF", false))
        assertEquals("খ", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyF", true))
        assertEquals("শ", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyZ", false))
        assertEquals("\u0964", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyZ", true))
        assertEquals("\u09DF", LayoutManager.resolveKeyByCode(BanglaLayoutId.BETA_DRAFT_6, "KeyT", false))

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

        // Preview rows reflect Draft 6
        val previewRows = BetaLayoutAdapter.buildPreviewRows(betaDef)
        assertEquals(2, previewRows.size)
        assertEquals(10, previewRows[0].size)
        assertEquals(9, previewRows[1].size)
        assertEquals("ট" to "ঠ", previewRows[0][0])
        assertEquals("\u09DF" to "\u09DD", previewRows[0][4])
        assertEquals("ব" to "ভ", previewRows[1][0])
    }
}
