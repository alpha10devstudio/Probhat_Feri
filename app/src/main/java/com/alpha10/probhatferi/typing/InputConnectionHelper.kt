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
 * Smart Punctuation, Smart Space, Smart Space Clear, hardware volume cursor
 * navigation, English selection case conversion, and editing commands.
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
    private var suppressSmartSpaceAfterBackspace = false

    fun resetSessionState() {
        suppressSmartSpaceAfterBackspace = false
    }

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
        suppressSmartSpaceAfterBackspace = false
        return runCatching {
            ic.commitText(text, 1)
        }.getOrDefault(false)
    }

    fun commitPastedText(
        ic: InputConnection?,
        text: String,
        settings: KeyboardSettings,
        profile: EditorProfile
    ): Boolean {
        if (ic == null || text.isEmpty()) return false
        val prepared = if (settings.smartSpaceClearEnabled && !profile.isSensitive) {
            cleanInterWordSpaces(text)
        } else {
            text
        }
        return commitSmartText(ic, prepared, settings, profile)
    }

    fun commitSmartPunctuation(
        ic: InputConnection?,
        text: String,
        settings: KeyboardSettings,
        profile: EditorProfile
    ): Boolean {
        return commitSmartText(ic, text, settings, profile)
    }

    private fun commitSmartText(
        ic: InputConnection?,
        text: String,
        settings: KeyboardSettings,
        profile: EditorProfile
    ): Boolean {
        if (ic == null || text.isEmpty()) return false
        val allowSmart = !profile.isSensitive
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                suppressSmartSpaceAfterBackspace = false
                val normalized = if (allowSmart && settings.smartSpaceClearEnabled) {
                    cleanInterWordSpaces(text)
                } else {
                    text
                }
                return@runCatching ic.commitText(normalized, 1)
            }

            val before = ic.getTextBeforeCursor(64, 0)

            // 1. Smart Punctuation: strip trailing space before punctuation
            if (allowSmart && settings.smartPunctuationEnabled && text in PUNCTUATION_ATTACH_SET) {
                suppressSmartSpaceAfterBackspace = false
                val stripCount = computeTrailingSpaceStripCount(before, text)
                return@runCatching if (stripCount > 0) {
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(stripCount, 0)
                    val ok = ic.commitText(text, 1)
                    ic.endBatchEdit()
                    ok
                } else {
                    ic.commitText(text, 1)
                }
            }

            // 2. Handle Space key with Smart Space Clear
            if (text == " ") {
                suppressSmartSpaceAfterBackspace = false
                if (allowSmart && settings.smartSpaceClearEnabled) {
                    val action = evaluateInterWordSpaceOnSpaceKey(before)
                    when (action) {
                        SpaceKeyAction.COMMIT_SPACE -> return@runCatching ic.commitText(" ", 1)
                        SpaceKeyAction.SKIP_DUPLICATE -> return@runCatching true
                        is SpaceKeyAction.COLLAPSE_TO_ONE -> {
                            ic.beginBatchEdit()
                            ic.deleteSurroundingText(action.deleteCount, 0)
                            ic.endBatchEdit()
                            return@runCatching true
                        }
                    }
                }
                return@runCatching ic.commitText(" ", 1)
            }

            val cleanedText = if (allowSmart && settings.smartSpaceClearEnabled) {
                cleanInterWordSpaces(text)
            } else {
                text
            }

            // 3. Smart Space Clear before non-whitespace word input
            val extraSpacesToDelete = if (allowSmart && settings.smartSpaceClearEnabled) {
                computeSmartSpaceClearBeforeCursor(before, cleanedText)
            } else {
                0
            }

            // 4. Smart Space: lazily insert a single space after punctuation right as next word starts
            val prependSmartSpace = allowSmart &&
                settings.smartSpaceEnabled &&
                !suppressSmartSpaceAfterBackspace &&
                extraSpacesToDelete == 0 &&
                shouldInsertSmartSpaceBefore(before, cleanedText)

            suppressSmartSpaceAfterBackspace = false

            if (extraSpacesToDelete > 0) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(extraSpacesToDelete, 0)
                val ok = ic.commitText(cleanedText, 1)
                ic.endBatchEdit()
                ok
            } else if (prependSmartSpace) {
                ic.commitText(" $cleanedText", 1)
            } else {
                ic.commitText(cleanedText, 1)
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
        val allowSmart = !profile.isSensitive

        if (allowSmart && settings.smartPunctuationEnabled && text in PUNCTUATION_ATTACH_SET) {
            return commitSmartText(ic, text, settings, profile)
        }
        if (text == " ") {
            return commitSmartText(ic, text, settings, profile)
        }

        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                suppressSmartSpaceAfterBackspace = false
                return@runCatching ic.commitText(text, 1)
            }

            val before = ic.getTextBeforeCursor(64, 0)
            val extraSpacesToDelete = if (allowSmart && settings.smartSpaceClearEnabled) {
                computeSmartSpaceClearBeforeCursor(before, text)
            } else {
                0
            }
            val prependSmartSpace = allowSmart &&
                settings.smartSpaceEnabled &&
                !suppressSmartSpaceAfterBackspace &&
                extraSpacesToDelete == 0 &&
                shouldInsertSmartSpaceBefore(before, text)

            suppressSmartSpaceAfterBackspace = false

            val effectiveBefore = when {
                prependSmartSpace -> " "
                extraSpacesToDelete > 0 -> " "
                else -> before?.takeLast(8)
            }
            val composed = UnicodeComposer.composeBengaliInput(effectiveBefore, text)

            if (extraSpacesToDelete > 0 || composed.deleteBefore > 0) {
                ic.beginBatchEdit()
                val totalDelete = extraSpacesToDelete + composed.deleteBefore
                val deleted = ic.deleteSurroundingText(totalDelete, 0)
                val committed = if (deleted) {
                    ic.commitText(composed.commitText, 1)
                } else {
                    ic.commitText(text, 1)
                }
                ic.endBatchEdit()
                committed
            } else if (prependSmartSpace) {
                ic.commitText(" ${composed.commitText}", 1)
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
            return commitSmartText(ic, symbol, settings, profile)
        }

        return runCatching {
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            val after = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
            val before = ic.getTextBeforeCursor(16, 0)?.toString().orEmpty()

            if (settings.typeOverEnabled && selected.isEmpty() && symbol in closeSet && after == symbol) {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null) {
                    val nextPos = extracted.selectionStart + 1
                    if (ic.setSelection(nextPos, nextPos)) {
                        suppressSmartSpaceAfterBackspace = false
                        return@runCatching true
                    }
                }
            }

            val close = openPairs[symbol]
            if (close != null) {
                val nextIsWord = after.isNotEmpty() && Character.isLetterOrDigit(after[0])
                val prevIsWord = before.isNotEmpty() && Character.isLetterOrDigit(before.last())
                val isQuoteOrTick = symbol == "\"" || symbol == "'" || symbol == "`"
                if (selected.isEmpty() && (nextIsWord || (isQuoteOrTick && prevIsWord))) {
                    return@runCatching commitSmartText(ic, symbol, settings, profile)
                }
                val needsSpace = settings.smartSpaceEnabled &&
                    !suppressSmartSpaceAfterBackspace &&
                    shouldInsertSmartSpaceBefore(before, symbol)
                suppressSmartSpaceAfterBackspace = false
                return@runCatching commitPair(
                    ic = ic,
                    open = if (needsSpace) " $symbol" else symbol,
                    close = close,
                    isSensitiveField = profile.isSensitive
                )
            }

            commitSmartText(ic, symbol, settings, profile)
        }.getOrElse {
            commitSmartText(ic, symbol, settings, profile)
        }
    }

    fun commitPair(
        ic: InputConnection?,
        open: String,
        close: String,
        isSensitiveField: Boolean
    ): Boolean {
        if (ic == null) return false
        suppressSmartSpaceAfterBackspace = false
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
        suppressSmartSpaceAfterBackspace = false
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
        suppressSmartSpaceAfterBackspace = false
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
                suppressSmartSpaceAfterBackspace = false
                ic.commitText("", 1)
                return@runCatching true
            }

            if (settings.bracketPairMode == BracketPairMode.AUTO_PAIR && settings.backspacePairDelete) {
                val beforeChar = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
                val afterChar = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
                if (beforeChar.isNotEmpty() && openPairs[beforeChar] == afterChar) {
                    if (ic.deleteSurroundingText(1, 1)) {
                        suppressSmartSpaceAfterBackspace = false
                        return@runCatching true
                    }
                }
            }

            val before = ic.getTextBeforeCursor(8, 0)
            suppressSmartSpaceAfterBackspace = if (!before.isNullOrEmpty() && before.length >= 2) {
                before.last() == ' ' && before[before.length - 2] in SMART_SPACE_TRIGGER_CHARS
            } else {
                false
            }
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
        suppressSmartSpaceAfterBackspace = false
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
        pasteFallbackText: String? = null,
        settings: KeyboardSettings = KeyboardSettings(),
        profile: EditorProfile = EditorProfile(),
        selectMode: Boolean = false
    ): Boolean {
        if (ic == null) return false
        suppressSmartSpaceAfterBackspace = false
        return runCatching {
            when (action) {
                EditingAction.SELECT -> true
                EditingAction.SELECT_ALL -> ic.performContextMenuAction(android.R.id.selectAll)
                EditingAction.CUT -> ic.performContextMenuAction(android.R.id.cut)
                EditingAction.COPY -> ic.performContextMenuAction(android.R.id.copy)
                EditingAction.PASTE -> {
                    val ok = ic.performContextMenuAction(android.R.id.paste)
                    if (!ok && !pasteFallbackText.isNullOrEmpty()) {
                        commitPastedText(ic, pasteFallbackText, settings, profile)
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
                EditingAction.LEFT -> moveOrSelect(ic, KeyEvent.KEYCODE_DPAD_LEFT, selectMode)
                EditingAction.RIGHT -> moveOrSelect(ic, KeyEvent.KEYCODE_DPAD_RIGHT, selectMode)
                EditingAction.UP -> moveOrSelect(ic, KeyEvent.KEYCODE_DPAD_UP, selectMode)
                EditingAction.DOWN -> moveOrSelect(ic, KeyEvent.KEYCODE_DPAD_DOWN, selectMode)
                EditingAction.HOME -> moveOrSelect(ic, KeyEvent.KEYCODE_MOVE_HOME, selectMode)
                EditingAction.END -> moveOrSelect(ic, KeyEvent.KEYCODE_MOVE_END, selectMode)
            }
        }.getOrDefault(false)
    }

    private fun moveOrSelect(ic: InputConnection, keyCode: Int, selectMode: Boolean): Boolean {
        return if (selectMode) {
            sendMetaKey(ic, keyCode, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
        } else {
            sendTapKey(ic, keyCode)
        }
    }

    private fun sendTapKey(ic: InputConnection, keyCode: Int): Boolean {
        val down = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        val up = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return down && up
    }

    private fun sendMetaKey(ic: InputConnection, keyCode: Int, metaState: Int): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        val down = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
        val up = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, metaState))
        return down && up
    }

    sealed interface SpaceKeyAction {
        data object COMMIT_SPACE : SpaceKeyAction
        data object SKIP_DUPLICATE : SpaceKeyAction
        data class COLLAPSE_TO_ONE(val deleteCount: Int) : SpaceKeyAction
    }

    companion object {
        val PUNCTUATION_ATTACH_SET: Set<String> = setOf(
            "।" , "॥", ".", ",", "?", "!", ";", ":", "…"
        )

        val SMART_SPACE_TRIGGER_CHARS: Set<Char> = setOf(
            '।' , '॥', '.', ',', '?', '!', ';', ':', '…'
        )

        private val CLOSING_OR_JOINER_CHARS: Set<Char> = setOf(
            '।' , '॥', '.', ',', '?', '!', ';', ':', '…',
            ')', ']', '}', '”', '’', '"', '\'', '»'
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

        /**
         * Determines whether a single space should be automatically inserted right after
         * punctuation when the user types the first character of the next word.
         * Never inserts immediately on punctuation itself and preserves decimals (3.14),
         * time (10:30), grouped numbers (1,000), and URL prefixes (www. / http://).
         */
        fun shouldInsertSmartSpaceBefore(before: CharSequence?, nextText: String): Boolean {
            if (before.isNullOrEmpty() || nextText.isEmpty()) return false
            val firstNext = nextText[0]
            if (firstNext == ' ' || firstNext == '\u00A0' || firstNext == '\n' || firstNext == '\r' || firstNext == '\t') {
                return false
            }
            if (nextText in PUNCTUATION_ATTACH_SET || firstNext in CLOSING_OR_JOINER_CHARS) {
                return false
            }
            val lastBefore = before[before.length - 1]
            if (lastBefore !in SMART_SPACE_TRIGGER_CHARS) {
                return false
            }

            val prevBeforePunct = if (before.length >= 2) before[before.length - 2] else null
            if ((lastBefore == '.' || lastBefore == ':' || lastBefore == ',') &&
                prevBeforePunct != null &&
                isAnyDigit(prevBeforePunct) &&
                isAnyDigit(firstNext)
            ) {
                return false
            }

            if (lastBefore == '.' || lastBefore == ':') {
                val tokenStart = run {
                    var i = before.length - 2
                    while (i >= 0 && !before[i].isWhitespace()) i--
                    i + 1
                }
                val tokenBefore = before.subSequence(tokenStart, before.length - 1).toString()
                if (tokenBefore.equals("www", ignoreCase = true) || tokenBefore.contains("://")) {
                    return false
                }
            }
            return true
        }

        /**
         * Handles tapping Space when inter-word spacing already exists on the same line,
         * while allowing multi-space indentation at line starts / after newlines / after tabs.
         */
        fun evaluateInterWordSpaceOnSpaceKey(before: CharSequence?): SpaceKeyAction {
            if (before.isNullOrEmpty()) return SpaceKeyAction.COMMIT_SPACE
            var idx = before.length - 1
            var spaceCount = 0
            while (idx >= 0 && before[idx] == ' ') {
                spaceCount++
                idx--
            }
            if (spaceCount == 0) return SpaceKeyAction.COMMIT_SPACE
            if (idx < 0 || before[idx] == '\n' || before[idx] == '\r' || before[idx] == '\t') {
                // Indentation / formatting at start of line or after tab — preserve cleanly.
                return SpaceKeyAction.COMMIT_SPACE
            }
            return if (spaceCount == 1) {
                SpaceKeyAction.SKIP_DUPLICATE
            } else {
                SpaceKeyAction.COLLAPSE_TO_ONE(spaceCount - 1)
            }
        }

        /**
         * Returns the number of extra spaces before cursor to delete when typing a word
         * after 2+ inter-word spaces on the same line, leaving exactly one space.
         */
        fun computeSmartSpaceClearBeforeCursor(before: CharSequence?, nextText: String): Int {
            if (before.isNullOrEmpty() || nextText.isEmpty()) return 0
            val firstNext = nextText[0]
            if (firstNext == ' ' || firstNext == '\n' || firstNext == '\r' || firstNext == '\t') {
                return 0
            }
            var idx = before.length - 1
            var spaceCount = 0
            while (idx >= 0 && before[idx] == ' ') {
                spaceCount++
                idx--
            }
            if (spaceCount < 2) return 0
            if (idx < 0 || before[idx] == '\n' || before[idx] == '\r' || before[idx] == '\t') {
                return 0
            }
            return spaceCount - 1
        }

        /**
         * Collapses multiple consecutive spaces between words on the same line into a single space,
         * while preserving leading line indentation, tabs, trailing line breaks, and paragraph spacing.
         */
        fun cleanInterWordSpaces(text: String): String {
            if (text.length < 3 || !text.contains("  ")) return text
            val sb = StringBuilder(text.length)
            var i = 0
            val n = text.length
            while (i < n) {
                val ch = text[i]
                if (ch != ' ') {
                    sb.append(ch)
                    i++
                    continue
                }
                val start = i
                while (i < n && text[i] == ' ') i++
                val runLen = i - start
                if (runLen == 1) {
                    sb.append(' ')
                } else {
                    val prev = if (start > 0) text[start - 1] else null
                    val next = if (i < n) text[i] else null
                    val hasSameLineWordBefore = prev != null && prev != ' ' && prev != '\n' && prev != '\r' && prev != '\t'
                    val hasSameLineWordAfter = next != null && next != ' ' && next != '\n' && next != '\r' && next != '\t'
                    if (hasSameLineWordBefore && hasSameLineWordAfter) {
                        sb.append(' ')
                    } else {
                        for (k in 0 until runLen) sb.append(' ')
                    }
                }
            }
            return sb.toString()
        }

        private fun isAnyDigit(ch: Char): Boolean {
            return ch in '0'..'9' || ch in '\u09E6'..'\u09EF'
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
