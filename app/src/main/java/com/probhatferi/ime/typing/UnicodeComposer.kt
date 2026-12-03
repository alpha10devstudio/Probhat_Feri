package com.probhatferi.ime.typing

import com.probhatferi.ime.data.KeyboardLanguage
import com.probhatferi.ime.layout.Bijoy52Mapping

/**
 * Ridmik-style Unicode composition engine for Bijoy 52 Bengali typing.
 * Handles:
 *  - Composite kars: ে + া -> ো (U+09CB), ে + ৗ -> ৌ (U+09CC)
 *  - Independent vowels via link key (্ + kar -> আ..ঔ) and অ + া -> আ
 *  - Pre-base kar (ি, ে, ৈ) reordering before consonants and conjuncts (e.g. ি+ক->কি, ে+ক+া->কো)
 *  - Surrogate-safe and hasanta-aware Backspace deletion
 */
object UnicodeComposer {

    data class ComposeResult(
        val deleteBefore: Int,
        val commitText: String
    )

    private const val CAR_A = "\u09BE"      // া
    private const val CAR_I = "\u09BF"      // ি
    private const val CAR_II = "\u09C0"     // ী
    private const val CAR_U = "\u09C1"      // ু
    private const val CAR_UU = "\u09C2"     // ূ
    private const val CAR_R = "\u09C3"      // ৃ
    private const val CAR_E = "\u09C7"      // ে
    private const val CAR_OI = "\u09C8"     // ৈ
    private const val CAR_O = "\u09CB"      // ো
    private const val CAR_OU = "\u09CC"     // ৌ
    private const val AU_MARK = "\u09D7"    // ৗ
    private const val VOWEL_A = "\u0985"    // অ
    private const val VOWEL_AA = "\u0986"   // আ
    private const val VOWEL_O = "\u0993"    // ও
    private const val HASANTA = "\u09CD"    // ্
    private const val NUKTA = '\u09BC'

    private val PRE_KARS = setOf(CAR_I, CAR_E, CAR_OI)

    private val KAR_TO_VOWEL = mapOf(
        CAR_A to VOWEL_AA,
        CAR_I to "\u0987",
        CAR_II to "\u0988",
        CAR_U to "\u0989",
        CAR_UU to "\u098A",
        CAR_R to "\u098B",
        CAR_E to "\u098F",
        CAR_OI to "\u0990",
        CAR_O to VOWEL_O,
        VOWEL_O to VOWEL_O,
        CAR_OU to "\u0994",
        AU_MARK to "\u0994"
    )

    fun composeBengaliInput(beforeText: CharSequence?, newInput: String): ComposeResult {
        if (beforeText.isNullOrEmpty() || newInput.isEmpty()) {
            return ComposeResult(deleteBefore = 0, commitText = newInput)
        }

        val before = beforeText.toString()
        val lastChar = before.last().toString()

        // 1. Link key (্) + kar -> independent vowel (স্বরবর্ণ)
        if (lastChar == HASANTA && KAR_TO_VOWEL.containsKey(newInput)) {
            return ComposeResult(
                deleteBefore = 1,
                commitText = KAR_TO_VOWEL.getValue(newInput)
            )
        }

        // 2. অ + া -> আ
        if (lastChar == VOWEL_A && newInput == CAR_A) {
            return ComposeResult(deleteBefore = 1, commitText = VOWEL_AA)
        }

        // 3. Composite kars: ে + া -> ো (U+09CB), ে + ৗ -> ৌ (U+09CC)
        if (lastChar == CAR_E && newInput == CAR_A) {
            return ComposeResult(deleteBefore = 1, commitText = CAR_O)
        }
        if (lastChar == CAR_E && newInput == AU_MARK) {
            return ComposeResult(deleteBefore = 1, commitText = CAR_OU)
        }

        // 4. Pre-kar (ি, ে, ৈ) reordering before consonant or conjunct
        if (lastChar in PRE_KARS) {
            val idxBeforeKar = before.length - 1
            val preKarPrecededByHasanta = idxBeforeKar >= 1 && before[idxBeforeKar - 1].toString() == HASANTA
            val preKarPrecededByConsonant = endsWithConsonant(before, idxBeforeKar)

            if (newInput == HASANTA && preKarPrecededByConsonant) {
                return ComposeResult(
                    deleteBefore = 1,
                    commitText = HASANTA + lastChar
                )
            }

            if (startsWithConsonant(newInput) && (!preKarPrecededByConsonant || preKarPrecededByHasanta)) {
                return ComposeResult(
                    deleteBefore = 1,
                    commitText = newInput + lastChar
                )
            }
        }

        return ComposeResult(deleteBefore = 0, commitText = newInput)
    }

    /**
     * Returns how many UTF-16 Char units should be deleted by a single Backspace tap.
     * - Respects UTF-16 surrogate pairs (e.g., emoji).
     * - In Bengali mode, removes a consonant together with its preceding Hasanta (U+09CD)
     *   so "ক্র" -> Backspace -> "ক".
     */
    fun backspaceDeleteLength(textBeforeCursor: CharSequence?, language: KeyboardLanguage): Int {
        if (textBeforeCursor.isNullOrEmpty()) return 0

        val len = textBeforeCursor.length
        val lastCodePoint = Character.codePointBefore(textBeforeCursor, len)
        val lastCharCount = Character.charCount(lastCodePoint)

        if (language == KeyboardLanguage.BENGALI && len > lastCharCount) {
            val prevIndex = len - lastCharCount
            val prevCodePoint = Character.codePointBefore(textBeforeCursor, prevIndex)
            val hasantaCodePoint = Bijoy52Mapping.HASANTA.codePointAt(0)
            if (prevCodePoint == hasantaCodePoint && lastCodePoint != hasantaCodePoint) {
                return lastCharCount + Character.charCount(prevCodePoint)
            }
        }
        return lastCharCount
    }

    private fun isConsonantChar(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x0995..0x09B9) || code in 0x09DC..0x09DF
    }

    private fun startsWithConsonant(text: String): Boolean {
        return text.isNotEmpty() && isConsonantChar(text[0])
    }

    private fun endsWithConsonant(text: String, exclusiveEnd: Int): Boolean {
        if (exclusiveEnd <= 0) return false
        val ch = text[exclusiveEnd - 1]
        if (isConsonantChar(ch)) return true
        if (ch == NUKTA && exclusiveEnd >= 2) {
            return isConsonantChar(text[exclusiveEnd - 2])
        }
        return false
    }
}
