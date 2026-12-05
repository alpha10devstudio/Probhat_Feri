package com.alpha10.probhatferi

import com.alpha10.probhatferi.clipboard.ClipboardRepository
import com.alpha10.probhatferi.data.ClipboardEntry
import com.alpha10.probhatferi.data.CustomThemeConfig
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.ThemePresetCatalog
import com.alpha10.probhatferi.layout.EnglishLayout
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.UnicodeComposer
import com.alpha10.probhatferi.typing.WordSuggestionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals("১", ProbhatBanglaLayout.BENGALI_DIGITS.first())
        assertEquals("০", ProbhatBanglaLayout.BENGALI_DIGITS.last())
        assertEquals(listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০"), ProbhatBanglaLayout.BENGALI_DIGITS)
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), EnglishLayout.DIGITS_NORMAL)
    }

    @Test
    fun pairedOppositeDigitHoldMappingCoversAllDigits() {
        val pairs = listOf(
            "১" to "1", "২" to "2", "৩" to "3", "৪" to "4", "৫" to "5",
            "৬" to "6", "৭" to "7", "৮" to "8", "৯" to "9", "০" to "0"
        )
        pairs.forEach { (bn, en) ->
            assertEquals(en, ProbhatBanglaLayout.pairedOppositeDigit(bn))
            assertEquals(bn, ProbhatBanglaLayout.pairedOppositeDigit(en))
        }
        assertNull(ProbhatBanglaLayout.pairedOppositeDigit("ক"))
        assertNull(ProbhatBanglaLayout.pairedOppositeDigit("A"))
    }

    @Test
    fun allTenKarsAndSpecialModificationsAreMappedDirectly() {
        assertEquals("ঁ", ProbhatBanglaLayout.KEYS.getValue("KeyZ").base)
        assertEquals("ঃ", ProbhatBanglaLayout.KEYS.getValue("KeyZ").shift)
        assertEquals("ৃ", ProbhatBanglaLayout.KEYS.getValue("KeyA").base)
        assertEquals("ৎ", ProbhatBanglaLayout.KEYS.getValue("KeyA").shift)
        assertEquals("ু", ProbhatBanglaLayout.KEYS.getValue("KeyS").base)
        assertEquals("ূ", ProbhatBanglaLayout.KEYS.getValue("KeyS").shift)
        assertEquals("ি", ProbhatBanglaLayout.KEYS.getValue("KeyD").base)
        assertEquals("ী", ProbhatBanglaLayout.KEYS.getValue("KeyD").shift)
        assertEquals("া", ProbhatBanglaLayout.KEYS.getValue("KeyF").base)
        assertEquals("অ", ProbhatBanglaLayout.KEYS.getValue("KeyF").shift)
        assertEquals("্", ProbhatBanglaLayout.KEYS.getValue("KeyG").base)
        assertEquals("।", ProbhatBanglaLayout.KEYS.getValue("KeyG").shift)
        assertEquals("ত", ProbhatBanglaLayout.KEYS.getValue("KeyK").base)
        assertEquals("থ", ProbhatBanglaLayout.KEYS.getValue("KeyK").shift)
        assertEquals("\u09CB", ProbhatBanglaLayout.KEYS.getValue("KeyX").base)
        assertEquals("\u09CC", ProbhatBanglaLayout.KEYS.getValue("KeyX").shift)
        assertEquals("ে", ProbhatBanglaLayout.KEYS.getValue("KeyC").base)
        assertEquals("ৈ", ProbhatBanglaLayout.KEYS.getValue("KeyC").shift)
    }

    @Test
    fun unverifiedKeysRemainExplicitlyFlagged() {
        val unverifiedCodes = ProbhatBanglaLayout.KEYS.values
            .filter { !it.verified }
            .map { it.code }
            .toSet()
        assertEquals(setOf("KeyQ", "KeyW", "KeyP", "KeyF"), unverifiedCodes)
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
    fun composesAllTenIndependentVowelsViaHasantaPlusKar() {
        val pairs = listOf(
            "\u09BE" to "আ",
            "\u09BF" to "ই",
            "\u09C0" to "ঈ",
            "\u09C1" to "উ",
            "\u09C2" to "ঊ",
            "\u09C3" to "ঋ",
            "\u09C7" to "এ",
            "\u09C8" to "ঐ",
            "\u09CB" to "ও",
            "\u09CC" to "ঔ"
        )
        pairs.forEach { (kar, expectedVowel) ->
            val res = UnicodeComposer.composeBengaliInput("\u09CD", kar)
            assertEquals(1, res.deleteBefore)
            assertEquals(expectedVowel, res.commitText)
        }
    }

    @Test
    fun consonantPlusDirectOKarAndOuKarStayIntact() {
        assertEquals("\u09CB", UnicodeComposer.composeBengaliInput("ক", "\u09CB").commitText)
        assertEquals("\u09CC", UnicodeComposer.composeBengaliInput("ক", "\u09CC").commitText)
        assertEquals("আ", UnicodeComposer.composeBengaliInput("অ", "া").commitText)
    }

    @Test
    fun composesLegacyCompositeOKarAndOuKar() {
        val oKar = UnicodeComposer.composeBengaliInput("কে", "\u09BE")
        assertEquals(1, oKar.deleteBefore)
        assertEquals("\u09CB", oKar.commitText)

        val ouKar = UnicodeComposer.composeBengaliInput("কে", "\u09D7")
        assertEquals(1, ouKar.deleteBefore)
        assertEquals("\u09CC", ouKar.commitText)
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
    fun preKarFollowedByHasantaAndKarResolvesToIndependentVowelAfterPreKar() {
        // Simulates typing ক + ি + ্ + ো -> buffer after step 3 is "ক্ি"
        val stepKio = UnicodeComposer.composeBengaliInput("ক্ি", "\u09CB")
        assertEquals(2, stepKio.deleteBefore)
        assertEquals("\u09BFও", stepKio.commitText)

        // Conjunct base: ক্ষ + ি + ্ + ো -> buffer before ো is "ক্ষ্ি" -> "ক্ষিও"
        val stepKshio = UnicodeComposer.composeBengaliInput("ক্ষ্ি", "\u09CB")
        assertEquals(2, stepKshio.deleteBefore)
        assertEquals("\u09BFও", stepKshio.commitText)

        // All 10 kars resolve cleanly after ি/ে/ৈ + ্
        val karToVowel = listOf(
            "\u09BE" to "আ",
            "\u09BF" to "ই",
            "\u09C0" to "ঈ",
            "\u09C1" to "উ",
            "\u09C2" to "ঊ",
            "\u09C3" to "ঋ",
            "\u09C7" to "এ",
            "\u09C8" to "ঐ",
            "\u09CB" to "ও",
            "\u09CC" to "ঔ"
        )
        karToVowel.forEach { (kar, expectedVowel) ->
            val res = UnicodeComposer.composeBengaliInput("ক্ি", kar)
            assertEquals(2, res.deleteBefore)
            assertEquals("\u09BF$expectedVowel", res.commitText)
        }

        // Other pre-kars (ে and ৈ) also preserve the pre-kar and emit the independent vowel
        val beA = UnicodeComposer.composeBengaliInput("ব্ে", "া")
        assertEquals(2, beA.deleteBefore)
        assertEquals("\u09C7আ", beA.commitText)

        val kaiO = UnicodeComposer.composeBengaliInput("ক্ৈ", "\u09CB")
        assertEquals(2, kaiO.deleteBefore)
        assertEquals("\u09C8ও", kaiO.commitText)
    }

    @Test
    fun themePresetCatalogResolvesPresetsAndCustomThemes() {
        assertNull(ThemePresetCatalog.resolveActiveTheme(ThemePresetCatalog.DEFAULT_PRESET_ID, emptyList()))
        assertEquals("Default", ThemePresetCatalog.resolveDisplayName(ThemePresetCatalog.DEFAULT_PRESET_ID, emptyList()))

        val darkBlue = ThemePresetCatalog.resolveActiveTheme("preset_dark_blue", emptyList())
        assertNotNull(darkBlue)
        assertEquals("Dark Blue", darkBlue?.name)

        val custom = CustomThemeConfig(id = "custom_1", name = "Monsoon Night")
        val resolvedCustom = ThemePresetCatalog.resolveActiveTheme("custom_1", listOf(custom))
        assertEquals(custom, resolvedCustom)
        assertEquals("Monsoon Night", ThemePresetCatalog.resolveDisplayName("custom_1", listOf(custom)))
        assertEquals("Default", ThemePresetCatalog.resolveDisplayName("missing_id", listOf(custom)))

        val default3d = ThemePresetCatalog.THREE_D_KEYS_THEME
        assertEquals("3D Keys", default3d.name)
        assertTrue(default3d.isPreset)
        assertTrue(default3d.is3dKeys)
        assertTrue(ThemePresetCatalog.FEATURED_PRESETS.any { it.id == ThemePresetCatalog.DEFAULT_3D_THEME_ID })
        assertTrue(ThemePresetCatalog.ALL_PRESETS.any { it.id == ThemePresetCatalog.DEFAULT_3D_THEME_ID })
        assertEquals(default3d, ThemePresetCatalog.resolveActiveTheme(ThemePresetCatalog.DEFAULT_3D_THEME_ID, emptyList()))
        assertEquals(default3d, ThemePresetCatalog.resolveActiveTheme(ThemePresetCatalog.LEGACY_3D_THEME_ID, emptyList()))
    }

    @Test
    fun customThemeUniqueNamingAndCopySuffixWorkCorrectly() {
        val existing = listOf(
            CustomThemeConfig(id = "c1", name = "Padma"),
            CustomThemeConfig(id = "c2", name = "Padma Copy")
        )
        assertTrue(ThemePresetCatalog.isDuplicateCustomName("padma", existing))
        assertFalse(ThemePresetCatalog.isDuplicateCustomName("padma", existing, excludeThemeId = "c1"))
        assertEquals("Padma Copy 2", ThemePresetCatalog.generateUniqueCopyName("Padma", existing))
        assertEquals("Custom Theme 1", ThemePresetCatalog.generateDefaultUniqueName(existing))
    }

    @Test
    fun defaultSoundAndVibrationSettingsAreOff() {
        val defaults = KeyboardSettings()
        assertFalse(defaults.keypressSoundEnabled)
        assertFalse(defaults.hapticFeedbackEnabled)
        assertFalse(defaults.clipboardInPasswordFieldsEnabled)
        assertTrue(defaults.smartSpaceEnabled)
        assertTrue(defaults.smartSpaceClearEnabled)
        assertEquals(1, defaults.clipboardAutoDeleteHours)
        assertEquals(30, defaults.recentSymbolsLimit)
    }

    @Test
    fun englishSelectionCaseConversionCyclesCorrectlyAndSkipsBengali() {
        assertTrue(InputConnectionHelper.isEligibleEnglishSelection("hello world"))
        assertFalse(InputConnectionHelper.isEligibleEnglishSelection("বাংলা text"))
        assertFalse(InputConnectionHelper.isEligibleEnglishSelection("১২৩৪"))

        assertEquals("HELLO WORLD", InputConnectionHelper.convertCaseByMode("hello world", 0))
        assertEquals("hello world", InputConnectionHelper.convertCaseByMode("HELLO WORLD", 1))
        assertEquals("Hello World", InputConnectionHelper.convertCaseByMode("hello world", 2))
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

    @Test
    fun smartPunctuationStripsTrailingSpacesSafely() {
        assertEquals(1, InputConnectionHelper.computeTrailingSpaceStripCount("আমি ", "।"))
        assertEquals(2, InputConnectionHelper.computeTrailingSpaceStripCount("বাংলা  ", ","))
        assertEquals(1, InputConnectionHelper.computeTrailingSpaceStripCount("hello ", "."))
        assertEquals(1, InputConnectionHelper.computeTrailingSpaceStripCount("hello ", "?"))
        assertEquals(0, InputConnectionHelper.computeTrailingSpaceStripCount("hello", "."))
        assertEquals(0, InputConnectionHelper.computeTrailingSpaceStripCount("   ", "."))
        assertEquals(0, InputConnectionHelper.computeTrailingSpaceStripCount("line1\n  ", "!"))
        assertEquals(0, InputConnectionHelper.computeTrailingSpaceStripCount("আমি ", "ক"))
    }

    @Test
    fun smartSpaceInsertsOnlyWhenNextWordStartsAndSkipsExceptions() {
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("আমি।", "তুমি"))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("Hello,", "world"))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("Why?", "Because"))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("Hello.", "."))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("Hello.", " "))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("3.", "14"))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("10:", "30"))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("1,", "000"))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("www.", "google"))
    }

    @Test
    fun smartSpaceClearCollapsesInterWordSpacesAndPreservesLineFormatting() {
        assertEquals("আমি ভালো আছি", InputConnectionHelper.cleanInterWordSpaces("আমি   ভালো   আছি"))
        assertEquals("Hello world", InputConnectionHelper.cleanInterWordSpaces("Hello    world"))
        assertEquals("    indented line\n\n  next line", InputConnectionHelper.cleanInterWordSpaces("    indented   line\n\n  next    line"))
        assertEquals(InputConnectionHelper.SpaceKeyAction.SKIP_DUPLICATE, InputConnectionHelper.evaluateInterWordSpaceOnSpaceKey("word "))
        assertEquals(InputConnectionHelper.SpaceKeyAction.COLLAPSE_TO_ONE(2), InputConnectionHelper.evaluateInterWordSpaceOnSpaceKey("word   "))
        assertEquals(InputConnectionHelper.SpaceKeyAction.COMMIT_SPACE, InputConnectionHelper.evaluateInterWordSpaceOnSpaceKey("line1\n  "))
        assertEquals(2, InputConnectionHelper.computeSmartSpaceClearBeforeCursor("আমি   ", "তুমি"))
        assertEquals(0, InputConnectionHelper.computeSmartSpaceClearBeforeCursor("  ", "আমি"))
    }

    @Test
    fun clipboardAutoClearDeletesExpiredRecentItemsAndProtectsPinnedItems() {
        val now = 1_000_000_000L
        val entries = listOf(
            ClipboardEntry(id = "pinned_old", text = "Keep forever", timestampMs = now - (30 * 24 * 3600_000L), isPinned = true),
            ClipboardEntry(id = "recent_expired", text = "Expired", timestampMs = now - (2 * 3600_000L), isPinned = false),
            ClipboardEntry(id = "recent_fresh", text = "Fresh", timestampMs = now - (30 * 60_000L), isPinned = false)
        )
        val after1h = ClipboardRepository.pruneExpiredEntries(entries, autoDeleteHours = 1, nowMs = now)
        assertEquals(listOf("pinned_old", "recent_fresh"), after1h.map { it.id })

        val after3h = ClipboardRepository.pruneExpiredEntries(entries, autoDeleteHours = 3, nowMs = now)
        assertEquals(listOf("pinned_old", "recent_expired", "recent_fresh"), after3h.map { it.id })

        val after12h = ClipboardRepository.pruneExpiredEntries(entries, autoDeleteHours = 12, nowMs = now)
        assertEquals(3, after12h.size)
    }
}
