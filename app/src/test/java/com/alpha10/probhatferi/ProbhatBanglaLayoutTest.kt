package com.alpha10.probhatferi

import android.view.inputmethod.InputConnection
import com.alpha10.probhatferi.clipboard.ClipboardRepository
import com.alpha10.probhatferi.data.ClipboardEntry
import com.alpha10.probhatferi.data.CustomThemeConfig
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.ThemePresetCatalog
import com.alpha10.probhatferi.keyboard.KeyboardDimensionCalculator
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
import java.lang.reflect.Proxy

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

    private class FakeBengaliInputConnection(initialText: String = "", initialCursor: Int = initialText.length) {
        val buffer = StringBuilder(initialText)
        var cursor: Int = initialCursor.coerceIn(0, buffer.length)

        val proxy: InputConnection = Proxy.newProxyInstance(
            InputConnection::class.java.classLoader,
            arrayOf(InputConnection::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getTextBeforeCursor" -> {
                    val max = (args[0] as Int).coerceAtLeast(0)
                    buffer.substring((cursor - max).coerceAtLeast(0), cursor)
                }
                "getTextAfterCursor" -> {
                    val max = (args[0] as Int).coerceAtLeast(0)
                    buffer.substring(cursor, (cursor + max).coerceAtMost(buffer.length))
                }
                "getSelectedText" -> null
                "commitText" -> {
                    val incoming = (args[0] as CharSequence).toString()
                    buffer.replace(cursor, cursor, incoming)
                    cursor += incoming.length
                    true
                }
                "deleteSurroundingText" -> {
                    val beforeLen = (args[0] as Int).coerceAtLeast(0)
                    val afterLen = (args[1] as Int).coerceAtLeast(0)
                    val start = (cursor - beforeLen).coerceAtLeast(0)
                    val end = (cursor + afterLen).coerceAtMost(buffer.length)
                    buffer.delete(start, end)
                    cursor = start
                    true
                }
                "beginBatchEdit", "endBatchEdit", "finishComposingText" -> true
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    else -> null
                }
            }
        } as InputConnection
    }

    private fun typeBanglaViaHelper(
        keystrokes: List<String>,
        initialText: String = "",
        initialCursor: Int = initialText.length
    ): String {
        val helper = InputConnectionHelper()
        val ic = FakeBengaliInputConnection(initialText, initialCursor)
        val settings = KeyboardSettings()
        val profile = InputConnectionHelper.EditorProfile()
        for (key in keystrokes) {
            helper.commitBengaliText(ic.proxy, key, settings, profile)
        }
        return ic.buffer.toString()
    }

    private fun codePointsOf(text: String): List<Int> {
        val list = mutableListOf<Int>()
        var i = 0
        while (i < text.length) {
            val cp = Character.codePointAt(text, i)
            list.add(cp)
            i += Character.charCount(cp)
        }
        return list
    }

    @Test
    fun singleHasantaRaYaFormsRephAndDoubleHasantaFormsRaYaPhalaWithZwj() {
        // 1. Single hasanta "র + ্ + য" -> standard Reph "\u09B0\u09CD\u09AF" ("র্য", no ZWJ)
        val reph = typeBanglaViaHelper(listOf("র", "্", "য"))
        assertEquals("\u09B0\u09CD\u09AF", reph)
        assertEquals(listOf(0x09B0, 0x09CD, 0x09AF), codePointsOf(reph))
        assertEquals("মর্যাদা", typeBanglaViaHelper(listOf("ম", "র", "্", "য", "া", "দ", "া")))
        assertEquals("কার্য", typeBanglaViaHelper(listOf("ক", "া", "র", "্", "য")))
        assertEquals(
            listOf(0x09B0, 0x09CD, 0x09AF, 0x09BF),
            codePointsOf(typeBanglaViaHelper(listOf("ি", "র", "্", "য")))
        )

        // 2. Double hasanta "র + ্ + ্ + য" -> U+09B0 U+200D U+09CD U+09AF ("র‍্য", র-য ফলা)
        val raYa = typeBanglaViaHelper(listOf("র", "্", "্", "য"))
        assertEquals("\u09B0\u200D\u09CD\u09AF", raYa)
        assertEquals(listOf(0x09B0, 0x200D, 0x09CD, 0x09AF), codePointsOf(raYa))

        // 3. Subsequent characters never re-trigger ZWJ or bind into a conjunct
        val raYaYa = typeBanglaViaHelper(listOf("র", "্", "্", "য", "য"))
        assertEquals("\u09B0\u200D\u09CD\u09AF\u09AF", raYaYa)
        assertEquals(listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09AF), codePointsOf(raYaYa))

        // 4. "র + ্ + ্ + য + া" and words (র‍্যাম, র‍্যাক, র‍্যালি, র‍্যাব)
        val raYaa = typeBanglaViaHelper(listOf("র", "্", "্", "য", "া"))
        assertEquals("\u09B0\u200D\u09CD\u09AF\u09BE", raYaa)
        assertEquals(listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09BE), codePointsOf(raYaa))

        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09BE, 0x09AE),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "য", "া", "ম")))
        )
        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09BE, 0x0995),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "য", "া", "ক")))
        )
        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09BE, 0x09B2, 0x09BF),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "য", "া", "ল", "ি")))
        )
        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09BE, 0x09AC),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "য", "া", "ব")))
        )

        // 5. Visual pre-kar ordering: "ি + র + ্ + ্ + য" -> "র + ZWJ + ্ + য + ি"
        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09BF),
            codePointsOf(typeBanglaViaHelper(listOf("ি", "র", "্", "্", "য")))
        )

        // 6. Followed by another consonant: "র + ্ + ্ + য + ক"
        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x0995),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "য", "ক")))
        )

        // 7. Middle of an arbitrary Bengali sentence + mid-text cursor insertion
        val sentenceTyped = typeBanglaViaHelper(
            keystrokes = listOf("র", "্", "্", "য", "া", "ল", "ি"),
            initialText = "আজ  হবে",
            initialCursor = 3
        )
        assertEquals("আজ \u09B0\u200D\u09CD\u09AF\u09BE\u09B2\u09BF হবে", sentenceTyped)
        assertEquals(1, sentenceTyped.count { it == '\u200D' })

        // 8. Before and after other conjuncts
        val beforeConjunct = typeBanglaViaHelper(listOf("র", "্", "্", "য", "ক", "্", "ত"))
        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF, 0x0995, 0x09CD, 0x09A4),
            codePointsOf(beforeConjunct)
        )
        val afterConjunct = typeBanglaViaHelper(listOf("ক", "্", "ত", "র", "্", "্", "য"))
        assertEquals(
            listOf(0x0995, 0x09CD, 0x09A4, 0x09B0, 0x200D, 0x09CD, 0x09AF),
            codePointsOf(afterConjunct)
        )
        val conjunctPlusRaYa = typeBanglaViaHelper(listOf("স", "্", "ক", "্", "র", "্", "্", "য", "া", "চ"))
        assertEquals(
            listOf(0x09B8, 0x09CD, 0x0995, 0x09CD, 0x09B0, 0x200D, 0x09CD, 0x09AF, 0x09BE, 0x099A),
            codePointsOf(conjunctPlusRaYa)
        )
    }

    @Test
    fun otherYaPhalaConjunctsNeverInsertZwjAndUnusedDoubleHasantaCleansUp() {
        // Existing ya-phala conjuncts (ক্য, ব্য, স্য) remain standard C + ্ + য without ZWJ
        assertEquals(listOf(0x0995, 0x09CD, 0x09AF), codePointsOf(typeBanglaViaHelper(listOf("ক", "্", "য"))))
        assertEquals(listOf(0x09AC, 0x09CD, 0x09AF), codePointsOf(typeBanglaViaHelper(listOf("ব", "্", "য"))))
        assertEquals(listOf(0x09B8, 0x09CD, 0x09AF), codePointsOf(typeBanglaViaHelper(listOf("স", "্", "য"))))

        // Existing ra-conjuncts (ক্র, প্র, র্ক) remain untouched
        assertEquals(listOf(0x0995, 0x09CD, 0x09B0), codePointsOf(typeBanglaViaHelper(listOf("ক", "্", "র"))))
        assertEquals(listOf(0x09B0, 0x09CD, 0x0995), codePointsOf(typeBanglaViaHelper(listOf("র", "্", "ক"))))

        // Repeated hasanta ("র + ্ + ্ + ্ + য") never duplicates ZWJ or hasanta
        assertEquals(
            listOf(0x09B0, 0x200D, 0x09CD, 0x09AF),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "্", "য")))
        )

        // Unused double-hasanta strips stray ZWJ when followed by another consonant or vowel kar
        assertEquals(
            listOf(0x09B0, 0x09CD, 0x0995),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "ক")))
        )
        assertEquals(
            listOf(0x09B0, 0x0986),
            codePointsOf(typeBanglaViaHelper(listOf("র", "্", "্", "া")))
        )
        assertEquals(
            listOf(0x09B0, 0x09CD, 0x0995, 0x09BF),
            codePointsOf(typeBanglaViaHelper(listOf("ি", "র", "্", "্", "ক")))
        )
        assertEquals(
            listOf(0x09B0, 0x09BF, 0x0986),
            codePointsOf(typeBanglaViaHelper(listOf("ি", "র", "্", "্", "া")))
        )

        // If buffer already contains র + ZWJ + ্ before য, no duplicate ZWJ is inserted
        val noDup = UnicodeComposer.composeBengaliInput("\u09B0\u200D\u09CD", "\u09AF")
        assertEquals(0, noDup.deleteBefore)
        assertEquals("\u09AF", noDup.commitText)
    }

    @Test
    fun backspaceCleanlyRemovesRaYaSequenceWithoutLeavingOrphanZwj() {
        // Backspace on single-hasanta Reph ("র + ্ + য") removes "্ + য" (2 chars) leaving "র"
        assertEquals(2, UnicodeComposer.backspaceDeleteLength("\u09B0\u09CD\u09AF", KeyboardLanguage.BENGALI))
        // Backspace on double-hasanta "র‍্য" (র + ZWJ + ্ + য) removes "ZWJ + ্ + য" (3 chars) leaving "র"
        assertEquals(3, UnicodeComposer.backspaceDeleteLength("\u09B0\u200D\u09CD\u09AF", KeyboardLanguage.BENGALI))
        // Backspace on "র‍্যা" removes "া" (1 char) first
        assertEquals(1, UnicodeComposer.backspaceDeleteLength("\u09B0\u200D\u09CD\u09AF\u09BE", KeyboardLanguage.BENGALI))
        // Backspace if cursor sits right after double-hasanta ("র + ZWJ + ্") removes "ZWJ + ্" (2 chars)
        assertEquals(2, UnicodeComposer.backspaceDeleteLength("\u09B0\u200D\u09CD", KeyboardLanguage.BENGALI))
        // Orphan ZWJ or legacy order is also cleaned up without leaving ZWJ stuck behind
        assertEquals(2, UnicodeComposer.backspaceDeleteLength("\u09B0\u200D", KeyboardLanguage.BENGALI))
        assertEquals(3, UnicodeComposer.backspaceDeleteLength("\u09B0\u09CD\u200D\u09AF", KeyboardLanguage.BENGALI))

        // Full interactive edit-correct flow via InputConnectionHelper
        val helper = InputConnectionHelper()
        val ic = FakeBengaliInputConnection()
        val settings = KeyboardSettings()
        val profile = InputConnectionHelper.EditorProfile()

        listOf("র", "্", "্", "য", "া").forEach { helper.commitBengaliText(ic.proxy, it, settings, profile) }
        assertEquals("\u09B0\u200D\u09CD\u09AF\u09BE", ic.buffer.toString())

        helper.backspace(ic.proxy, KeyboardLanguage.BENGALI, settings)
        assertEquals("\u09B0\u200D\u09CD\u09AF", ic.buffer.toString())

        helper.backspace(ic.proxy, KeyboardLanguage.BENGALI, settings)
        assertEquals("\u09B0", ic.buffer.toString())
        assertFalse(ic.buffer.toString().contains('\u200D'))

        // Re-composing after backspace produces clean sequence without duplicate ZWJ
        listOf("্", "্", "য", "া", "ম").forEach { helper.commitBengaliText(ic.proxy, it, settings, profile) }
        assertEquals("\u09B0\u200D\u09CD\u09AF\u09BE\u09AE", ic.buffer.toString())
        assertEquals(1, ic.buffer.toString().count { it == '\u200D' })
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

    @Test
    fun landscapeHeightDefaultAndBoundsStayWithinContract() {
        val defaults = KeyboardSettings()
        assertEquals(50, KeyboardSettings.DEFAULT_LANDSCAPE_HEIGHT_PERCENT)
        assertEquals(35, KeyboardSettings.MIN_LANDSCAPE_HEIGHT_PERCENT)
        assertEquals(75, KeyboardSettings.MAX_LANDSCAPE_HEIGHT_PERCENT)
        assertEquals(50, defaults.landscapeHeightPercent)
    }

    @Test
    fun portraitDimensionsRemainIdenticalRegardlessOfLandscapeHeightSetting() {
        val density = 3.0f
        val dpToPx = { value: Int -> (value * density).toInt() }
        val baseSettings = KeyboardSettings()
        val baselinePortrait = KeyboardDimensionCalculator.resolve(
            isLandscape = false,
            availableScreenHeightPx = (800 * density).toInt(),
            settings = baseSettings,
            density = density,
            dpToPx = dpToPx
        )

        listOf(35, 50, 62, 75).forEach { pct ->
            val portrait = KeyboardDimensionCalculator.resolve(
                isLandscape = false,
                availableScreenHeightPx = (800 * density).toInt(),
                settings = baseSettings.copy(landscapeHeightPercent = pct),
                density = density,
                dpToPx = dpToPx
            )
            assertEquals(baselinePortrait, portrait)
        }

        // Verify portrait preserves exact configured values
        assertFalse(baselinePortrait.isLandscape)
        assertEquals(dpToPx(baseSettings.contextRowHeightDp), baselinePortrait.contextRowHeightPx)
        assertEquals(dpToPx(baseSettings.toolbarHeightDp), baselinePortrait.toolbarHeightPx)
        assertEquals(dpToPx(baseSettings.keySpacingDp), baselinePortrait.keySpacingPx)
        assertEquals(dpToPx(baseSettings.keyPaddingDp), baselinePortrait.keyPaddingPx)
        assertEquals(baseSettings.cornerRadiusDp, baselinePortrait.cornerRadiusDp)
        assertEquals(dpToPx(38), baselinePortrait.bottomUtilityBarHeightPx)
        assertEquals(22f, baselinePortrait.emojiCellTextSizeSp, 0.001f)
        assertEquals(18f, baselinePortrait.scaleKeyFont(18f), 0.001f)
    }

    @Test
    fun landscapeDimensionsScaleProportionallyToConfiguredPercentageWithZeroOverflow() {
        val density = 2.75f
        val dpToPx = { value: Int -> (value * density).toInt() }
        val screenHeightsDp = listOf(320, 360, 411, 720)
        val percentages = listOf(35, 50, 60, 75)

        for (screenHeightDp in screenHeightsDp) {
            val screenHeightPx = (screenHeightDp * density).toInt()
            for (numberRow in listOf(false, true)) {
                var previousTotal = 0
                for (pct in percentages) {
                    val settings = KeyboardSettings(
                        numberRowEnabled = numberRow,
                        landscapeHeightPercent = pct
                    )
                    val dim = KeyboardDimensionCalculator.resolve(
                        isLandscape = true,
                        availableScreenHeightPx = screenHeightPx,
                        settings = settings,
                        density = density,
                        dpToPx = dpToPx
                    )
                    assertTrue(dim.isLandscape)
                    assertEquals(dim.targetTotalHeightPx, dim.totalHeightPx)
                    assertTrue(
                        "Total height ${dim.totalHeightPx} should increase or match monotonic percentage $pct",
                        dim.totalHeightPx >= previousTotal
                    )
                    previousTotal = dim.totalHeightPx

                    // Exact vertical budget balance -> zero clipping
                    val chromeSum = dim.outerPadTopPx +
                        dim.outerPadBottomPx +
                        dim.contextRowHeightPx +
                        dim.toolbarTopMarginPx +
                        dim.toolbarHeightPx +
                        dim.toolbarBottomMarginPx +
                        dim.displayAreaHeightPx
                    assertEquals(dim.totalHeightPx, chromeSum)

                    // Key rows + gaps strictly fit inside displayAreaHeightPx
                    val rowCount = if (numberRow) 5 else 4
                    val rowsTotal = rowCount * dim.effectiveRowHeightPx + (rowCount - 1) * dim.keySpacingPx
                    assertTrue(
                        "Rows ($rowsTotal) must fit inside displayAreaHeightPx (${dim.displayAreaHeightPx})",
                        rowsTotal <= dim.displayAreaHeightPx
                    )

                    // Emoji and Category Symbol grid cells + bottom bar fit cleanly without overflowing displayAreaHeightPx
                    val emojiMinHeight = dim.emojiTabHeightPx + dim.bottomUtilityBarHeightPx +
                        dim.panelPadSmallPx * 4 + dim.emojiCellHeightPx * 2
                    assertTrue(
                        "Emoji panel layout ($emojiMinHeight) should fit inside displayAreaHeightPx (${dim.displayAreaHeightPx})",
                        emojiMinHeight <= dim.displayAreaHeightPx + dim.panelPadSmallPx
                    )

                    val catMinHeight = dim.categorySymbolBottomKeyHeightPx + dim.keySpacingPx +
                        dim.categorySymbolCellHeightPx * 2
                    assertTrue(
                        "Category symbol layout ($catMinHeight) should fit inside displayAreaHeightPx (${dim.displayAreaHeightPx})",
                        catMinHeight <= dim.displayAreaHeightPx + dim.keySpacingPx
                    )

                    // Fonts scale safely without exceeding row cap or dropping below readable bounds
                    val scaledKeySp = dim.scaleKeyFont(settings.bengaliFontSizeSp.toFloat())
                    assertTrue(scaledKeySp in 8.5f..dim.maxSafeGlyphSp.coerceAtLeast(8.5f))
                    assertTrue(dim.toolbarTextSizeSp in 9f..13f)
                    assertTrue(dim.emojiCellTextSizeSp in 12f..22f)
                }
            }
        }
    }
}
