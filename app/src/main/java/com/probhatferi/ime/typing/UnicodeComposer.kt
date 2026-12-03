package com.probhatferi.ime.typing

import com.probhatferi.ime.data.KeyboardLanguage
import com.probhatferi.ime.layout.Bijoy52Mapping

/**
 * Handles Unicode composition helpers and Ridmik-style hasanta-aware backspace sizing.
 * Full vowel/kar/phola reordering state machine will be expanded in Phase 2.
 */
object UnicodeComposer {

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
}
