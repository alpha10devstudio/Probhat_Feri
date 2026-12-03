package com.alpha10.probhatferi.typing

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.alpha10.probhatferi.data.BracketPairMode
import com.alpha10.probhatferi.data.EditingAction
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import java.util.Locale

/**
 * Safe wrapper around Android InputConnection and EditorInfo.
 * Guards against null connections, sensitive fields, bracket pairing,
 * hardware volume cursor navigation, English selection case conversion,
 * and editing commands.
 */
class InputConnectionHelper {

    data class EditorProfile(
        val isPassword: Boolean = false,
        val isNumberOrPhone: Boolean = false,
        val isEmailOrUrl: Boolean = false,
        val imeAction: Int = EditorInfo.IME_ACTION_NONE,
        val hasEnterAction: Boolean = false
    ) {
        val isSensitive: Boolean get() = isPassword || isNumberOrPhone || isEmailOrUrl
    }

    private val openPairs = mapOf(
        "(" to ")",
        "[" to "]",
        "{" to "}",
        "\"" to "\"",
        "'" to "'",
        "`" to "`"
    )
    private val closeSet = setOf(")", "]", "}", "\"", "'", "`")

    private var lastCaseCycleKey: String? = null
    private var lastCaseMode: Int = -1

    fun inspectEditor(info: EditorInfo?): EditorProfile {
        if (info == null) return EditorProfile()
        val inputType = info.inputType
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        val isPassword = when (klass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }

        val isNumberOrPhone = klass == InputType.TYPE_CLASS_NUMBER ||
            klass == InputType.TYPE_CLASS_PHONE

        val isEmailOrUrl = klass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_URI
            )

        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val hasEnterAction = !noEnterAction &&
            action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED

        return EditorProfile(
            isPassword = isPassword,
            isNumberOrPhone = isNumberOrPhone,
            isEmailOrUrl = isEmailOrUrl,
            imeAction = action,
            hasEnterAction = hasEnterAction
        )
    }

    fun commitText(ic: InputConnection?, text: String): Boolean {
        if (ic == null || text.isEmpty()) return false
        return runCatching {
            ic.commitText(text, 1)
        }.getOrDefault(false)
    }

    fun commitSmartPunctuation(
        ic: InputConnection?,
        text: String,
        settings: KeyboardSettings,
        profile: EditorProfile
    ): Boolean {
        if (ic == null || text.isEmpty()) return false
        if (!settings.smartPunctuationEnabled || profile.isSensitive || text !in PUNCTUATION_ATTACH_SET) {
            return commitText(ic, text)
        }
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                return@runCatching ic.commitText(text, 1)
            }
            val before = ic.getTextBeforeCursor(64, 0)
            val stripCount = computeTrailingSpaceStripCount(before, text)
            if (stripCount > 0) {
                ic.beginBatchEdit()
                val deleted = ic.deleteSurroundingText(stripCount, 0)
                val committed = if (deleted) {
                    ic.commitText(text, 1)
                } else {
                    ic.commitText(text, 1)
                }
                ic.endBatchEdit()
                committed
            } else {
                ic.commitText(text, 1)
            }
        }.getOrElse {
            runCatching { ic.endBatchEdit() }
            commitText(ic, text)
        }
    }

    fun commitBengaliText(
        ic: InputConnection?,
        text: String,
        settings: KeyboardSettings = KeyboardSettings(),
        profile: EditorProfile = EditorProfile()
    ): Boolean {
        if (ic == null || text.isEmpty()) return false
        if (settings.smartPunctuationEnabled && !profile.isSensitive && text in PUNCTUATION_ATTACH_SET) {
            return commitSmartPunctuation(ic, text, settings, profile)
        }
        return runCatching {
            val before = ic.getTextBeforeCursor(8, 0)
            val composed = UnicodeComposer.composeBengaliInput(before, text)
            if (composed.deleteBefore > 0) {
                ic.beginBatchEdit()
                val deleted = ic.deleteSurroundingText(composed.deleteBefore, 0)
                val committed = if (deleted) {
                    ic.commitText(composed.commitText, 1)
                } else {
                    ic.commitText(text, 1)
                }
                ic.endBatchEdit()
                committed
            } else {
                ic.commitText(composed.commitText, 1)
            }
        }.getOrElse {
            runCatching { ic.endBatchEdit() }
            commitText(ic, text)
        }
    }

    fun commitSymbolWithPairing(
        ic: InputConnection?,
        symbol: String,
        settings: KeyboardSettings,
        profile: EditorProfile
    ): Boolean {
        if (ic == null || symbol.isEmpty()) return false
        if (settings.bracketPairMode != BracketPairMode.AUTO_PAIR || profile.isSensitive) {
            return commitSmartPunctuation(ic, symbol, settings, profile)
        }

        return runCatching {
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            val after = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
            val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()

            if (settings.typeOverEnabled && selected.isEmpty() && symbol in closeSet && after == symbol) {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null) {
                    val nextPos = extracted.selectionStart + 1
                    if (ic.setSelection(nextPos, nextPos)) {
                        return@runCatching true
                    }
                }
            }

            val close = openPairs[symbol]
            if (close != null) {
                val nextIsWord = after.isNotEmpty() && Character.isLetterOrDigit(after[0])
                val prevIsWord = before.isNotEmpty() && Character.isLetterOrDigit(before[0])
                val isQuoteOrTick = symbol == "\"" || symbol == "'" || symbol == "`"
                if (selected.isEmpty() && (nextIsWord || (isQuoteOrTick && prevIsWord))) {
                    return@runCatching commitText(ic, symbol)
                }
                return@runCatching commitPair(ic, symbol, close, profile.isSensitive)
            }

            commitSmartPunctuation(ic, symbol, settings, profile)
        }.getOrElse {
            commitSmartPunctuation(ic, symbol, settings, profile)
        }
    }

    fun commitPair(
        ic: InputConnection?,
        open: String,
        close: String,
        isSensitiveField: Boolean
    ): Boolean {
        if (ic == null) return false
        if (isSensitiveField) {
            return commitText(ic, open)
        }
        return runCatching {
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            val combined = open + selected + close
            ic.beginBatchEdit()
            val committed = ic.commitText(combined, 1)
            if (committed && selected.isEmpty()) {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null && extracted.selectionStart >= close.length) {
                    val targetPos = extracted.selectionStart - close.length
                    ic.setSelection(targetPos, targetPos)
                }
            }
            ic.endBatchEdit()
            committed
        }.getOrElse {
            runCatching { ic.endBatchEdit() }
            commitText(ic, open)
        }
    }

    fun applySuggestion(
        ic: InputConnection?,
        language: KeyboardLanguage,
        word: String
    ): Boolean {
        if (ic == null || word.isEmpty()) return false
        return runCatching {
            val before = ic.getTextBeforeCursor(32, 0)
            val prefix = WordSuggestionEngine.extractActivePrefix(before, language)
            ic.beginBatchEdit()
            if (prefix.isNotEmpty()) {
                ic.deleteSurroundingText(prefix.length, 0)
            }
            val committed = ic.commitText("$word ", 1)
            ic.endBatchEdit()
            committed
        }.getOrElse {
            runCatching { ic.endBatchEdit() }
            commitText(ic, "$word ")
        }
    }

    /**
     * Moves the cursor left (delta < 0) or right (delta > 0) by 1 Unicode character position.
     * Safely collapses any active selection and clamps strictly within [0, text.length].
     */
    fun moveCursorByCharacter(ic: InputConnection?, delta: Int): Boolean {
        if (ic == null || delta == 0) return false
        return runCatching {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted?.text != null) {
                val text = extracted.text
                val len = text.length
                val selStart = extracted.selectionStart.coerceIn(0, len)
                val selEnd = extracted.selectionEnd.coerceIn(0, len)
                val target = if (selStart != selEnd) {
                    if (delta > 0) maxOf(selStart, selEnd) else minOf(selStart, selEnd)
                } else if (delta > 0) {
                    if (selEnd < len) {
                        val cp = Character.codePointAt(text, selEnd)
                        (selEnd + Character.charCount(cp)).coerceAtMost(len)
                    } else {
                        len
                    }
                } else {
                    if (selStart > 0) {
                        val cp = Character.codePointBefore(text, selStart)
                        (selStart - Character.charCount(cp)).coerceAtLeast(0)
                    } else {
                        0
                    }
                }
                ic.setSelection(target, target)
                true
            } else {
                // Restricted-editor fallback (WebViews/custom inputs without ExtractedText)
                if (delta > 0) {
                    val after = ic.getTextAfterCursor(2, 0)
                    if (!after.isNullOrEmpty()) sendTapKey(ic, KeyEvent.KEYCODE_DPAD_RIGHT)
                } else {
                    val before = ic.getTextBeforeCursor(2, 0)
                    if (!before.isNullOrEmpty()) sendTapKey(ic, KeyEvent.KEYCODE_DPAD_LEFT)
                }
                true
            }
        }.getOrDefault(false)
    }

    /**
     * Cycles English selected text through UPPERCASE -> lowercase -> Title Case on Shift tap.
     * Returns true if selection case was converted, or false to fall back to normal Shift behavior.
     */
    fun cycleEnglishSelectionCase(ic: InputConnection?, profile: EditorProfile): Boolean {
        if (ic == null || profile.isSensitive) return false
        return runCatching {
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            if (!isEligibleEnglishSelection(selected)) {
                return@runCatching false
            }

            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            val start = extracted?.let { minOf(it.selectionStart, it.selectionEnd).coerceAtLeast(0) } ?: -1
            val end = extracted?.let { maxOf(it.selectionStart, it.selectionEnd).coerceAtLeast(0) } ?: -1
            val key = if (start >= 0 && end >= start) {
                "$start:$end:${selected.lowercase(Locale.US)}"
            } else {
                selected.lowercase(Locale.US)
            }

            var nextMode = if (key == lastCaseCycleKey) {
                (lastCaseMode + 1) % 3
            } else {
                0
            }
            var converted = convertCaseByMode(selected, nextMode)
            if (converted == selected) {
                nextMode = (nextMode + 1) % 3
                converted = convertCaseByMode(selected, nextMode)
            }

            ic.beginBatchEdit()
            val committed = ic.commitText(converted, 1)
            if (committed && start >= 0) {
                ic.setSelection(start, start + converted.length)
            }
            ic.endBatchEdit()

            lastCaseCycleKey = if (start >= 0) {
                "$start:${start + converted.length}:${converted.lowercase(Locale.US)}"
            } else {
                converted.lowercase(Locale.US)
            }
            lastCaseMode = nextMode
            committed
        }.getOrElse {
            runCatching { ic.endBatchEdit() }
            false
        }
    }

    fun backspace(
        ic: InputConnection?,
        language: KeyboardLanguage,
        settings: KeyboardSettings = KeyboardSettings()
    ): Boolean {
        if (ic == null) return false
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
                return@runCatching true
            }

            if (settings.bracketPairMode == BracketPairMode.AUTO_PAIR && settings.backspacePairDelete) {
                val beforeChar = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
                val afterChar = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
                if (beforeChar.isNotEmpty() && openPairs[beforeChar] == afterChar) {
                    if (ic.deleteSurroundingText(1, 1)) {
                        return@runCatching true
                    }
                }
            }

            val before = ic.getTextBeforeCursor(8, 0)
            val deleteCount = UnicodeComposer.backspaceDeleteLength(before, language)
            if (deleteCount > 0) {
                ic.deleteSurroundingText(deleteCount, 0)
            } else {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                true
            }
        }.getOrDefault(false)
    }

    fun sendEnterOrAction(ic: InputConnection?, profile: EditorProfile): Boolean {
        if (ic == null) return false
        return runCatching {
            if (profile.hasEnterAction) {
                ic.performEditorAction(profile.imeAction)
            } else {
                ic.commitText("\n", 1)
            }
        }.getOrDefault(false)
    }

    fun performEditingAction(
        ic: InputConnection?,
        action: EditingAction,
        pasteFallbackText: String? = null
    ): Boolean {
        if (ic == null) return false
        return runCatching {
            when (action) {
                EditingAction.SELECT_ALL -> ic.performContextMenuAction(android.R.id.selectAll)
                EditingAction.CUT -> ic.performContextMenuAction(android.R.id.cut)
                EditingAction.COPY -> ic.performContextMenuAction(android.R.id.copy)
                EditingAction.PASTE -> {
                    val ok = ic.performContextMenuAction(android.R.id.paste)
                    if (!ok && !pasteFallbackText.isNullOrEmpty()) {
                        ic.commitText(pasteFallbackText, 1)
                    } else {
                        ok
                    }
                }
                EditingAction.UNDO -> sendMetaKey(ic, KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON)
                EditingAction.REDO -> sendMetaKey(
                    ic,
                    KeyEvent.KEYCODE_Z,
                    KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON
                )
                EditingAction.LEFT -> sendTapKey(ic, KeyEvent.KEYCODE_DPAD_LEFT)
                EditingAction.RIGHT -> sendTapKey(ic, KeyEvent.KEYCODE_DPAD_RIGHT)
                EditingAction.UP -> sendTapKey(ic, KeyEvent.KEYCODE_DPAD_UP)
                EditingAction.DOWN -> sendTapKey(ic, KeyEvent.KEYCODE_DPAD_DOWN)
                EditingAction.HOME -> sendTapKey(ic, KeyEvent.KEYCODE_MOVE_HOME)
                EditingAction.END -> sendTapKey(ic, KeyEvent.KEYCODE_MOVE_END)
            }
        }.getOrDefault(false)
    }

    private fun sendTapKey(ic: InputConnection, keyCode: Int): Boolean {
        val down = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        val up = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return down && up
    }

    private fun sendMetaKey(ic: InputConnection, keyCode: Int, metaState: Int): Boolean {
        val now = System.currentTimeMillis()
        val down = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
        val up = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, metaState))
        return down && up
    }

    companion object {
        val PUNCTUATION_ATTACH_SET: Set<String> = setOf(
            "।" , "॥", ".", ",", "?", "!", ";", ":", "…"
        )

        fun computeTrailingSpaceStripCount(before: CharSequence?, textToCommit: String): Int {
            if (before.isNullOrEmpty() || textToCommit !in PUNCTUATION_ATTACH_SET) return 0
            var count = 0
            var idx = before.length - 1
            while (idx >= 0 && (before[idx] == ' ' || before[idx] == '\u00A0')) {
                count++
                idx--
            }
            if (count == 0 || idx < 0) return 0
            val prevChar = before[idx]
            return if (prevChar == '\n' || prevChar == '\r') 0 else count
        }

        fun isEligibleEnglishSelection(text: String): Boolean {
            if (text.isEmpty()) return false
            var hasAsciiLetter = false
            for (ch in text) {
                if (ch in '\u0980'..'\u09FF') {
                    return false
                }
                if (ch in 'a'..'z' || ch in 'A'..'Z') {
                    hasAsciiLetter = true
                }
            }
            return hasAsciiLetter
        }

        fun convertCaseByMode(text: String, mode: Int): String {
            return when (mode % 3) {
                0 -> text.uppercase(Locale.US)
                1 -> text.lowercase(Locale.US)
                else -> toTitleCase(text)
            }
        }

        fun toTitleCase(text: String): String {
            val sb = StringBuilder(text.length)
            var capitalizeNext = true
            for (ch in text) {
                if (ch in 'a'..'z' || ch in 'A'..'Z') {
                    sb.append(
                        if (capitalizeNext) ch.uppercaseChar() else ch.lowercaseChar()
                    )
                    capitalizeNext = false
                } else {
                    sb.append(ch)
                    if (ch.isWhitespace() || ch == '-' || ch == '_' || ch == '/') {
                        capitalizeNext = true
                    }
                }
            }
            return sb.toString()
        }
    }
}
