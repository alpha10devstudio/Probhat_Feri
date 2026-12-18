package com.alpha10.probhatferi.typing

import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout

/**
 * PROBHAT FERI Unicode composition engine for Bengali typing.
 * Handles:
 *  - Composite kars: ে + া -> ো (U+09CB), ে + ৗ -> ৌ (U+09CC)
 *  - Independent vowels via link key (্ + kar -> আ..ঔ) and অ + া -> আ
 *  - Pre-base kar (ি, ে, ৈ) reordering before consonants and conjuncts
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
    private const val CONSONANT_YA = "\u09AF" // য
    private const val CONSONANT_RA = "\u09B0" // র
    private const val HASANTA = "\u09CD"    // ্
    private const val ZWJ = "\u200D"        // Zero Width Joiner
    private const val NUKTA = '\u09BC'

    private val PRE_KARS = setOf(CAR_I, CAR_E, CAR_OI)

    private val KAR_TO_VOWEL = mapOf(
        CAR_A to VOWEL_AA,
        CAR_I to "\u0987",    // ই
        CAR_II to "\u0988",   // ঈ
        CAR_U to "\u0989",    // উ
        CAR_UU to "\u098A",   // ঊ
        CAR_R to "\u098B",    // ঋ
        CAR_E to "\u098F",    // এ
        CAR_OI to "\u0990",   // ঐ
        CAR_O to VOWEL_O,     // ও
        VOWEL_O to VOWEL_O,
        CAR_OU to "\u0994",   // ঔ
        AU_MARK to "\u0994"
    )

    fun composeIndependentVowel(kar: String): String? = KAR_TO_VOWEL[kar]

    fun composeBengaliInput(beforeText: CharSequence?, newInput: String): ComposeResult {
        if (beforeText.isNullOrEmpty() || newInput.isEmpty()) {
            return ComposeResult(deleteBefore = 0, commitText = newInput)
        }

        val before = beforeText.toString()
        val lastChar = before.last().toString()
        val independentVowel = KAR_TO_VOWEL[newInput]

        // 0. Restores a reordered pre-kar (ি, ে, ৈ) after link key (্) when composing an
        //    independent vowel (e.g. ক + ি + ্ + ো -> "ক্ি" + "ো" -> "কিও").
        if (before.length >= 2 && independentVowel != null) {
            val idxLast = before.length - 1
            val preKar = before[idxLast].toString()
            val prevHasanta = before[idxLast - 1].toString() == HASANTA
            if (preKar in PRE_KARS && prevHasanta) {
                if (before.endsWith(CONSONANT_RA + ZWJ + HASANTA + preKar)) {
                    return ComposeResult(
                        deleteBefore = 3,
                        commitText = preKar + independentVowel
                    )
                }
                return ComposeResult(
                    deleteBefore = 2,
                    commitText = preKar + independentVowel
                )
            }
        }

        // 1. Double-hasanta র + ্ + ্ + য -> র + ZWJ + ্ + য ("র‍্য", র-য ফলা),
        //    while single র + ্ + য remains standard Reph "র্য" (র + ্ + য, e.g. মর্যাদা).
        if (before.endsWith(CONSONANT_RA + ZWJ + HASANTA)) {
            return when {
                newInput == CONSONANT_YA -> ComposeResult(deleteBefore = 0, commitText = CONSONANT_YA)
                newInput == HASANTA -> ComposeResult(deleteBefore = 0, commitText = "")
                independentVowel != null -> ComposeResult(deleteBefore = 2, commitText = independentVowel)
                else -> ComposeResult(deleteBefore = 2, commitText = HASANTA + newInput)
            }
        }
        if (newInput == HASANTA && before.endsWith(CONSONANT_RA + HASANTA)) {
            return ComposeResult(
                deleteBefore = 1,
                commitText = ZWJ + HASANTA
            )
        }

        // 2. Link key (্) + kar -> independent vowel (আ..ঔ)
        if (lastChar == HASANTA && independentVowel != null) {
            return ComposeResult(
                deleteBefore = 1,
                commitText = independentVowel
            )
        }

        // 3. অ + া -> আ
        if (lastChar == VOWEL_A && newInput == CAR_A) {
            return ComposeResult(deleteBefore = 1, commitText = VOWEL_AA)
        }

        // 4. Composite kars: ে + া -> ো (U+09CB), ে + ৗ -> ৌ (U+09CC)
        if (lastChar == CAR_E && newInput == CAR_A) {
            return ComposeResult(deleteBefore = 1, commitText = CAR_O)
        }
        if (lastChar == CAR_E && newInput == AU_MARK) {
            return ComposeResult(deleteBefore = 1, commitText = CAR_OU)
        }

        // 5. Pre-kar (ি, ে, ৈ) reordering before consonant or conjunct
        if (lastChar in PRE_KARS) {
            val idxBeforeKar = before.length - 1
            val preKarPrecededByHasanta = idxBeforeKar >= 1 && before[idxBeforeKar - 1].toString() == HASANTA
            val preKarPrecededByConsonant = endsWithConsonant(before, idxBeforeKar)

            if (newInput == HASANTA) {
                if (before.endsWith(CONSONANT_RA + HASANTA + lastChar) &&
                    !before.endsWith(CONSONANT_RA + ZWJ + HASANTA + lastChar)
                ) {
                    return ComposeResult(
                        deleteBefore = 2,
                        commitText = ZWJ + HASANTA + lastChar
                    )
                }
                if (before.endsWith(CONSONANT_RA + ZWJ + HASANTA + lastChar)) {
                    return ComposeResult(deleteBefore = 0, commitText = "")
                }
                if (preKarPrecededByConsonant) {
                    return ComposeResult(
                        deleteBefore = 1,
                        commitText = HASANTA + lastChar
                    )
                }
            }

            if (startsWithConsonant(newInput) && (!preKarPrecededByConsonant || preKarPrecededByHasanta)) {
                if (before.endsWith(CONSONANT_RA + ZWJ + HASANTA + lastChar) && newInput != CONSONANT_YA) {
                    return ComposeResult(
                        deleteBefore = 3,
                        commitText = HASANTA + newInput + lastChar
                    )
                }
                return ComposeResult(
                    deleteBefore = 1,
                    commitText = newInput + lastChar
                )
            }
        }

        return ComposeResult(deleteBefore = 0, commitText = newInput)
    }

    fun backspaceDeleteLength(textBeforeCursor: CharSequence?, language: KeyboardLanguage): Int {
        if (textBeforeCursor.isNullOrEmpty()) return 0

        val len = textBeforeCursor.length
        val lastCodePoint = Character.codePointBefore(textBeforeCursor, len)
        val lastCharCount = Character.charCount(lastCodePoint)

        if (language == KeyboardLanguage.BENGALI && len > lastCharCount) {
            val prevIndex = len - lastCharCount
            val prevCodePoint = Character.codePointBefore(textBeforeCursor, prevIndex)
            val hasantaCodePoint = ProbhatBanglaLayout.HASANTA.codePointAt(0)
            val zwjCodePoint = ZWJ.codePointAt(0)

            // "র + ZWJ + ্ + য" -> remove "ZWJ + ্ + য" (3 chars) leaving "র"
            if (prevCodePoint == hasantaCodePoint && lastCodePoint != hasantaCodePoint) {
                val beforeHasantaIndex = prevIndex - Character.charCount(prevCodePoint)
                if (beforeHasantaIndex > 0) {
                    val beforeHasantaCodePoint = Character.codePointBefore(textBeforeCursor, beforeHasantaIndex)
                    if (beforeHasantaCodePoint == zwjCodePoint) {
                        return lastCharCount + Character.charCount(prevCodePoint) + Character.charCount(beforeHasantaCodePoint)
                    }
                }
                return lastCharCount + Character.charCount(prevCodePoint)
            }

            // Cursor right after "র + ZWJ + ্" -> remove "ZWJ + ্" (2 chars) leaving "র"
            if (lastCodePoint == hasantaCodePoint && prevCodePoint == zwjCodePoint) {
                return lastCharCount + Character.charCount(prevCodePoint)
            }

            // Legacy order "র + ্ + ZWJ + য" -> remove "্ + ZWJ + য" (3 chars)
            if (prevCodePoint == zwjCodePoint &&
                lastCodePoint != hasantaCodePoint &&
                lastCodePoint != zwjCodePoint
            ) {
                val beforeZwjIndex = prevIndex - Character.charCount(prevCodePoint)
                if (beforeZwjIndex > 0) {
                    val beforeZwjCodePoint = Character.codePointBefore(textBeforeCursor, beforeZwjIndex)
                    if (beforeZwjCodePoint == hasantaCodePoint) {
                        return lastCharCount + Character.charCount(prevCodePoint) + Character.charCount(beforeZwjCodePoint)
                    }
                }
            }

            // Never leave an orphan invisible ZWJ stuck behind a Bengali character
            if (lastCodePoint == zwjCodePoint && prevCodePoint in 0x0980..0x09FF) {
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
