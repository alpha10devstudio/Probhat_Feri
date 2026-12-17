package com.alpha10.probhatferi.typing

import android.text.InputType
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.alpha10.probhatferi.data.BracketPairMode
import com.alpha10.probhatferi.data.EditingAction
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import java.text.BreakIterator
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
        val noPersonalizedLearning: Boolean = false,
        val isOtpPinOrCard: Boolean = false,
        val isMultiLine: Boolean = false,
        val imeAction: Int = EditorInfo.IME_ACTION_NONE,
        val customActionId: Int = 0,
        val hasEnterAction: Boolean = false,
        val smartEnter: SmartEnterResolution = SmartEnterResolution(),
        val inputType: Int = 0,
        val isTechnicalOrCodeField: Boolean = false
    ) {
        val isSensitive: Boolean
            get() = isPassword || isNumberOrPhone || isEmailOrUrl || noPersonalizedLearning || isOtpPinOrCard

        val allowPersonalizedLearning: Boolean
            get() = !isSensitive

        val allowAutoCorrect: Boolean
            get() = !isSensitive

        fun resolveSmartEnter(smartEnterEnabled: Boolean): SmartEnterResolution {
            return if (smartEnterEnabled) smartEnter else SmartEnterResolution()
        }

        fun toDotEditorContext(): DotEditorContext {
            return DotEditorContext(
                inputType = inputType,
                isEmailOrUrl = isEmailOrUrl,
                isPassword = isPassword,
                isNumberOrPhone = isNumberOrPhone,
                isTechnicalOrCodeField = isTechnicalOrCodeField
            )
        }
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
    private var suppressedBackspacePrefix: String? = null
    private var selectionAnchor: Int = -1
    private var selectionFocus: Int = -1
    private var preferredVerticalColumn: Int = -1

    fun resetSessionState() {
        suppressedBackspacePrefix = null
        clearSelectionAnchor()
    }

    private fun isSmartSpaceSuppressedAfterBackspace(before: CharSequence?): Boolean {
        val prefix = suppressedBackspacePrefix ?: return false
        return !before.isNullOrEmpty() && before.endsWith(prefix)
    }

    fun clearSelectionAnchor() {
        selectionAnchor = -1
        selectionFocus = -1
        preferredVerticalColumn = -1
    }

    fun notifyExternalSelectionChanged(selStart: Int, selEnd: Int) {
        if (selectionAnchor < 0) return
        val expectedMin = minOf(selectionAnchor, selectionFocus)
        val expectedMax = maxOf(selectionAnchor, selectionFocus)
        val actualMin = minOf(selStart, selEnd)
        val actualMax = maxOf(selStart, selEnd)
        if (actualMin != expectedMin || actualMax != expectedMax) {
            // Editor cursor/selection changed externally (e.g. user tapped directly in text).
            clearSelectionAnchor()
        }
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

        val isMultiLine = klass == InputType.TYPE_CLASS_TEXT &&
            (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val smartEnter = SmartEnterResolver.resolve(
            SmartEnterResolver.fromEditorInfo(info),
            smartEnterEnabled = true
        )

        // EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING (0x01000000, API 26+)
        val noPersonalizedLearning = (info.imeOptions and IME_FLAG_NO_PERSONALIZED_LEARNING_COMPAT) != 0 ||
            info.privateImeOptions?.contains("noPersonalizedLearning", ignoreCase = true) == true

        val hintBlob = buildString {
            info.hintText?.let { append(it).append(' ') }
            info.label?.let { append(it).append(' ') }
            info.fieldName?.let { append(it).append(' ') }
            info.privateImeOptions?.let { append(it) }
        }.lowercase(Locale.US)

        val isOtpPinOrCard = containsSensitiveFieldHint(hintBlob)
        val isTechnicalOrCode = containsTechnicalFieldHint(hintBlob, info.packageName)

        return EditorProfile(
            isPassword = isPassword,
            isNumberOrPhone = isNumberOrPhone,
            isEmailOrUrl = isEmailOrUrl,
            noPersonalizedLearning = noPersonalizedLearning,
            isOtpPinOrCard = isOtpPinOrCard,
            isMultiLine = isMultiLine,
            imeAction = action,
            customActionId = info.actionId,
            hasEnterAction = smartEnter.executesEditorAction,
            smartEnter = smartEnter,
            inputType = inputType,
            isTechnicalOrCodeField = isTechnicalOrCode
        )
    }

    fun inspectSnapshot(snapshot: EditorInputSnapshot?): EditorProfile {
        if (snapshot == null) return EditorProfile()
        val inputType = snapshot.inputType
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
        val isMultiLine = klass == InputType.TYPE_CLASS_TEXT &&
            (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val action = snapshot.imeOptions and EditorInfo.IME_MASK_ACTION
        val smartEnter = SmartEnterResolver.resolve(snapshot, smartEnterEnabled = true)
        return EditorProfile(
            isPassword = isPassword,
            isNumberOrPhone = isNumberOrPhone,
            isEmailOrUrl = isEmailOrUrl,
            isMultiLine = isMultiLine,
            imeAction = action,
            customActionId = snapshot.actionId,
            hasEnterAction = smartEnter.executesEditorAction,
            smartEnter = smartEnter,
            inputType = inputType,
            isTechnicalOrCodeField = false
        )
    }

    fun commitText(ic: InputConnection?, text: String): Boolean {
        if (ic == null || text.isEmpty()) return false
        suppressedBackspacePrefix = null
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
        if (!allowSmart) {
            return commitText(ic, text)
        }
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                suppressedBackspacePrefix = null
                val normalized = if (settings.smartSpaceClearEnabled) {
                    cleanInterWordSpaces(text)
                } else {
                    text
                }
                return@runCatching ic.commitText(normalized, 1)
            }

            val before = ic.getTextBeforeCursor(128, 0)

            // 1. Smart Punctuation: strip trailing space before punctuation
            if (allowSmart && settings.smartPunctuationEnabled && text in PUNCTUATION_ATTACH_SET) {
                suppressedBackspacePrefix = null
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
                suppressedBackspacePrefix = null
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
            val afterForDot = if (allowSmart &&
                settings.smartSpaceEnabled &&
                !before.isNullOrEmpty() &&
                before[before.length - 1] == '.'
            ) {
                ic.getTextAfterCursor(32, 0)
            } else {
                null
            }
            val suppressedAfterBackspace = isSmartSpaceSuppressedAfterBackspace(before)
            val prependSmartSpace = allowSmart &&
                settings.smartSpaceEnabled &&
                !suppressedAfterBackspace &&
                extraSpacesToDelete == 0 &&
                shouldInsertSmartSpaceBefore(
                    before = before,
                    nextText = cleanedText,
                    after = afterForDot,
                    editorContext = profile.toDotEditorContext()
                )

            suppressedBackspacePrefix = null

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
                suppressedBackspacePrefix = null
                return@runCatching ic.commitText(text, 1)
            }

            val before = ic.getTextBeforeCursor(128, 0)
            val extraSpacesToDelete = if (allowSmart && settings.smartSpaceClearEnabled) {
                computeSmartSpaceClearBeforeCursor(before, text)
            } else {
                0
            }
            val afterForDot = if (allowSmart &&
                settings.smartSpaceEnabled &&
                !before.isNullOrEmpty() &&
                before[before.length - 1] == '.'
            ) {
                ic.getTextAfterCursor(32, 0)
            } else {
                null
            }
            val suppressedAfterBackspace = isSmartSpaceSuppressedAfterBackspace(before)
            val prependSmartSpace = allowSmart &&
                settings.smartSpaceEnabled &&
                !suppressedAfterBackspace &&
                extraSpacesToDelete == 0 &&
                shouldInsertSmartSpaceBefore(
                    before = before,
                    nextText = text,
                    after = afterForDot,
                    editorContext = profile.toDotEditorContext()
                )

            suppressedBackspacePrefix = null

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
            val after = ic.getTextAfterCursor(32, 0)?.toString().orEmpty()
            val before = ic.getTextBeforeCursor(128, 0)?.toString().orEmpty()

            if (settings.typeOverEnabled && selected.isEmpty() && symbol in closeSet && after.startsWith(symbol)) {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null) {
                    val nextPos = extracted.selectionStart + 1
                    if (ic.setSelection(nextPos, nextPos)) {
                        suppressedBackspacePrefix = null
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
                    !isSmartSpaceSuppressedAfterBackspace(before) &&
                    shouldInsertSmartSpaceBefore(
                        before = before,
                        nextText = symbol,
                        after = after,
                        editorContext = profile.toDotEditorContext()
                    )
                suppressedBackspacePrefix = null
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
        suppressedBackspacePrefix = null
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
            val before = ic.getTextBeforeCursor(64, 0)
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

    fun replaceWordBeforeCursor(
        ic: InputConnection?,
        expectedTail: String,
        replacement: String
    ): Boolean {
        if (ic == null || expectedTail.isEmpty()) return false
        return runCatching {
            val before = ic.getTextBeforeCursor(expectedTail.length + 4, 0)?.toString().orEmpty()
            if (!before.endsWith(expectedTail)) return@runCatching false
            ic.beginBatchEdit()
            val deleted = ic.deleteSurroundingText(expectedTail.length, 0)
            val ok = if (deleted) {
                ic.commitText(replacement, 1)
            } else {
                false
            }
            ic.endBatchEdit()
            ok
        }.getOrElse {
            runCatching { ic.endBatchEdit() }
            false
        }
    }

    fun replaceExpressionBeforeCursor(
        ic: InputConnection?,
        expectedExpression: String,
        replacement: String
    ): Boolean {
        if (ic == null || expectedExpression.isEmpty() || replacement.isEmpty()) return false
        return runCatching {
            val before = ic.getTextBeforeCursor(expectedExpression.length + 8, 0)?.toString().orEmpty()
            if (!before.endsWith(expectedExpression)) return@runCatching false
            ic.beginBatchEdit()
            val deleted = ic.deleteSurroundingText(expectedExpression.length, 0)
            val ok = if (deleted) {
                ic.commitText(replacement, 1)
            } else {
                false
            }
            ic.endBatchEdit()
            ok
        }.getOrElse {
            runCatching { ic.endBatchEdit() }
            false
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
                suppressedBackspacePrefix = null
                ic.commitText("", 1)
                return@runCatching true
            }

            if (settings.bracketPairMode == BracketPairMode.AUTO_PAIR && settings.backspacePairDelete) {
                val beforeChar = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
                val afterChar = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
                if (beforeChar.isNotEmpty() && openPairs[beforeChar] == afterChar) {
                    if (ic.deleteSurroundingText(1, 1)) {
                        suppressedBackspacePrefix = null
                        return@runCatching true
                    }
                }
            }

            val before = ic.getTextBeforeCursor(32, 0)
            suppressedBackspacePrefix = if (!before.isNullOrEmpty() &&
                before.length >= 2 &&
                before[before.length - 1] == ' ' &&
                before[before.length - 2] in SMART_SPACE_TRIGGER_CHARS
            ) {
                before.subSequence(0, before.length - 1).toString()
            } else {
                null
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

    /**
     * Deletes strictly one character (or active selection) for Numeric Layout without
     * auto-pair double-deletion or Bengali conjunct heuristics.
     */
    fun backspaceSingleChar(ic: InputConnection?): Boolean {
        if (ic == null) return false
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                suppressSmartSpaceAfterBackspace = false
                ic.commitText("", 1)
                return@runCatching true
            }
            val before = ic.getTextBeforeCursor(4, 0)
            if (!before.isNullOrEmpty()) {
                val cp = Character.codePointBefore(before, before.length)
                val count = Character.charCount(cp)
                ic.deleteSurroundingText(count, 0)
            } else {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                true
            }
        }.getOrDefault(false)
    }

    fun sendEnterOrAction(
        ic: InputConnection?,
        profile: EditorProfile,
        smartEnterEnabled: Boolean = true
    ): Boolean {
        if (ic == null) return false
        suppressSmartSpaceAfterBackspace = false
        val resolution = profile.resolveSmartEnter(smartEnterEnabled)
        return runCatching {
            val actionId = resolution.editorActionId
            if (actionId != null) {
                ic.performEditorAction(actionId)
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
                EditingAction.SELECT -> {
                    if (selectMode) {
                        beginOrSyncSelectionAnchor(ic)
                    } else {
                        clearSelectionAnchor()
                    }
                    true
                }
                EditingAction.SELECT_ALL -> {
                    clearSelectionAnchor()
                    ic.performContextMenuAction(android.R.id.selectAll)
                }
                EditingAction.CUT -> {
                    clearSelectionAnchor()
                    ic.performContextMenuAction(android.R.id.cut)
                }
                EditingAction.COPY -> {
                    ic.performContextMenuAction(android.R.id.copy)
                }
                EditingAction.PASTE -> {
                    clearSelectionAnchor()
                    val ok = ic.performContextMenuAction(android.R.id.paste)
                    if (!ok && !pasteFallbackText.isNullOrEmpty()) {
                        commitPastedText(ic, pasteFallbackText, settings, profile)
                    } else {
                        ok
                    }
                }
                EditingAction.UNDO -> {
                    clearSelectionAnchor()
                    sendMetaKey(ic, KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON)
                }
                EditingAction.REDO -> {
                    clearSelectionAnchor()
                    sendMetaKey(
                        ic,
                        KeyEvent.KEYCODE_Z,
                        KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON
                    )
                }
                EditingAction.LEFT -> moveOrSelect(ic, action, KeyEvent.KEYCODE_DPAD_LEFT, selectMode)
                EditingAction.RIGHT -> moveOrSelect(ic, action, KeyEvent.KEYCODE_DPAD_RIGHT, selectMode)
                EditingAction.UP -> moveOrSelect(ic, action, KeyEvent.KEYCODE_DPAD_UP, selectMode)
                EditingAction.DOWN -> moveOrSelect(ic, action, KeyEvent.KEYCODE_DPAD_DOWN, selectMode)
                EditingAction.HOME -> moveOrSelect(ic, action, KeyEvent.KEYCODE_MOVE_HOME, selectMode)
                EditingAction.END -> moveOrSelect(ic, action, KeyEvent.KEYCODE_MOVE_END, selectMode)
            }
        }.getOrDefault(false)
    }

    private fun beginOrSyncSelectionAnchor(ic: InputConnection) {
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return
        if (extracted.selectionStart < 0 || extracted.selectionEnd < 0) return
        selectionAnchor = extracted.selectionStart
        selectionFocus = extracted.selectionEnd
        preferredVerticalColumn = -1
    }

    private fun moveOrSelect(
        ic: InputConnection,
        action: EditingAction,
        keyCode: Int,
        selectMode: Boolean
    ): Boolean {
        if (!selectMode) {
            clearSelectionAnchor()
            return moveWithoutSelection(ic, action, keyCode)
        }

        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        val fullText = extracted?.text?.toString()
        if (extracted != null && fullText != null && extracted.selectionStart >= 0 && extracted.selectionEnd >= 0) {
            val offset = extracted.startOffset.coerceAtLeast(0)
            val docEndBound = offset + fullText.length
            val rawStart = extracted.selectionStart.coerceIn(offset, docEndBound)
            val rawEnd = extracted.selectionEnd.coerceIn(offset, docEndBound)

            if (selectionAnchor < 0 || selectionFocus < 0) {
                if (rawStart == rawEnd) {
                    selectionAnchor = rawStart
                    selectionFocus = rawEnd
                } else {
                    // Existing selection without prior anchor: choose logical anchor opposite initial direction
                    when (action) {
                        EditingAction.LEFT, EditingAction.UP, EditingAction.HOME -> {
                            selectionAnchor = maxOf(rawStart, rawEnd)
                            selectionFocus = minOf(rawStart, rawEnd)
                        }
                        else -> {
                            selectionAnchor = minOf(rawStart, rawEnd)
                            selectionFocus = maxOf(rawStart, rawEnd)
                        }
                    }
                }
            } else {
                selectionAnchor = selectionAnchor.coerceIn(offset, docEndBound)
                selectionFocus = selectionFocus.coerceIn(offset, docEndBound)
            }

            val localFocus = (selectionFocus - offset).coerceIn(0, fullText.length)
            val nextLocalFocus = computeMovedIndex(fullText, localFocus, action)
            val nextDocFocus = (offset + nextLocalFocus).coerceIn(offset, docEndBound)
            selectionFocus = nextDocFocus
            if (ic.setSelection(selectionAnchor, nextDocFocus)) {
                return true
            }
        }

        // Fallback for restricted editors (e.g. WebView / custom views without ExtractedText)
        return sendShiftedNavigationKey(ic, keyCode)
    }

    private fun moveWithoutSelection(
        ic: InputConnection,
        action: EditingAction,
        keyCode: Int
    ): Boolean {
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        val fullText = extracted?.text?.toString()
        if (extracted != null && fullText != null && extracted.selectionStart >= 0 && extracted.selectionEnd >= 0) {
            val offset = extracted.startOffset.coerceAtLeast(0)
            val docEndBound = offset + fullText.length
            val rawStart = extracted.selectionStart.coerceIn(offset, docEndBound)
            val rawEnd = extracted.selectionEnd.coerceIn(offset, docEndBound)
            val collapsedStart = if (rawStart != rawEnd) {
                when (action) {
                    EditingAction.LEFT, EditingAction.UP, EditingAction.HOME -> minOf(rawStart, rawEnd)
                    else -> maxOf(rawStart, rawEnd)
                }
            } else {
                val localCursor = (rawEnd - offset).coerceIn(0, fullText.length)
                offset + computeMovedIndex(fullText, localCursor, action)
            }
            if (ic.setSelection(collapsedStart, collapsedStart)) {
                return true
            }
        }
        return sendTapKey(ic, keyCode)
    }

    private fun computeMovedIndex(text: String, index: Int, action: EditingAction): Int {
        val len = text.length
        val pos = index.coerceIn(0, len)
        return when (action) {
            EditingAction.LEFT -> {
                preferredVerticalColumn = -1
                if (pos <= 0) 0 else prevGraphemeIndex(text, pos)
            }
            EditingAction.RIGHT -> {
                preferredVerticalColumn = -1
                if (pos >= len) len else nextGraphemeIndex(text, pos)
            }
            EditingAction.HOME -> {
                preferredVerticalColumn = -1
                findLineStart(text, pos)
            }
            EditingAction.END -> {
                preferredVerticalColumn = -1
                findLineEnd(text, pos)
            }
            EditingAction.UP -> {
                val curLineStart = findLineStart(text, pos)
                val targetCol = if (preferredVerticalColumn >= 0) {
                    preferredVerticalColumn
                } else {
                    (pos - curLineStart).also { preferredVerticalColumn = it }
                }
                if (curLineStart <= 0) {
                    0
                } else {
                    val prevLineEnd = curLineStart - 1
                    val prevLineStart = findLineStart(text, prevLineEnd)
                    val desired = (prevLineStart + targetCol).coerceAtMost(prevLineEnd)
                    snapToCodePointBoundary(text, desired)
                }
            }
            EditingAction.DOWN -> {
                val curLineStart = findLineStart(text, pos)
                val curLineEnd = findLineEnd(text, pos)
                val targetCol = if (preferredVerticalColumn >= 0) {
                    preferredVerticalColumn
                } else {
                    (pos - curLineStart).also { preferredVerticalColumn = it }
                }
                if (curLineEnd >= len) {
                    len
                } else {
                    val nextLineStart = curLineEnd + 1
                    val nextLineEnd = findLineEnd(text, nextLineStart)
                    val desired = (nextLineStart + targetCol).coerceAtMost(nextLineEnd)
                    snapToCodePointBoundary(text, desired)
                }
            }
            else -> pos
        }
    }

    private fun findLineStart(text: String, pos: Int): Int {
        if (pos <= 0) return 0
        val idx = text.lastIndexOf('\n', pos - 1)
        return if (idx < 0) 0 else idx + 1
    }

    private fun findLineEnd(text: String, pos: Int): Int {
        if (pos >= text.length) return text.length
        val idx = text.indexOf('\n', pos)
        return if (idx < 0) text.length else idx
    }

    private fun snapToCodePointBoundary(text: String, index: Int): Int {
        val clamped = index.coerceIn(0, text.length)
        if (clamped > 0 && clamped < text.length &&
            Character.isLowSurrogate(text[clamped]) &&
            Character.isHighSurrogate(text[clamped - 1])
        ) {
            return clamped - 1
        }
        return clamped
    }

    private fun prevGraphemeIndex(text: String, pos: Int): Int {
        return runCatching {
            val windowStart = (pos - 32).coerceAtLeast(0)
            val slice = text.substring(windowStart, pos)
            val iterator = BreakIterator.getCharacterInstance()
            iterator.setText(slice)
            val end = iterator.last()
            val prev = iterator.previous()
            if (prev != BreakIterator.DONE && end > prev) {
                windowStart + prev
            } else {
                val cp = Character.codePointBefore(text, pos)
                (pos - Character.charCount(cp)).coerceAtLeast(0)
            }
        }.getOrElse {
            val cp = Character.codePointBefore(text, pos)
            (pos - Character.charCount(cp)).coerceAtLeast(0)
        }
    }

    private fun nextGraphemeIndex(text: String, pos: Int): Int {
        return runCatching {
            val windowEnd = (pos + 32).coerceAtMost(text.length)
            val slice = text.substring(pos, windowEnd)
            val iterator = BreakIterator.getCharacterInstance()
            iterator.setText(slice)
            iterator.first()
            val next = iterator.next()
            if (next != BreakIterator.DONE && next > 0) {
                pos + next
            } else {
                val cp = Character.codePointAt(text, pos)
                (pos + Character.charCount(cp)).coerceAtMost(text.length)
            }
        }.getOrElse {
            val cp = Character.codePointAt(text, pos)
            (pos + Character.charCount(cp)).coerceAtMost(text.length)
        }
    }

    private fun sendTapKey(ic: InputConnection, keyCode: Int): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        val down = ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_DOWN,
                keyCode,
                0,
                0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
            )
        )
        val up = ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_UP,
                keyCode,
                0,
                0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
            )
        )
        return down && up
    }

    private fun sendShiftedNavigationKey(ic: InputConnection, keyCode: Int): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        val shiftMeta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        val flags = KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
        ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_SHIFT_LEFT,
                0,
                shiftMeta,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                flags
            )
        )
        val down = ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_DOWN,
                keyCode,
                0,
                shiftMeta,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                flags
            )
        )
        val up = ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_UP,
                keyCode,
                0,
                shiftMeta,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                flags
            )
        )
        ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_SHIFT_LEFT,
                0,
                0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                flags
            )
        )
        return down && up
    }

    private fun sendMetaKey(ic: InputConnection, keyCode: Int, metaState: Int): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        val flags = KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
        val down = ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_DOWN,
                keyCode,
                0,
                metaState,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                flags
            )
        )
        val up = ic.sendKeyEvent(
            KeyEvent(
                now,
                now,
                KeyEvent.ACTION_UP,
                keyCode,
                0,
                metaState,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                flags
            )
        )
        return down && up
    }

    sealed interface SpaceKeyAction {
        data object COMMIT_SPACE : SpaceKeyAction
        data object SKIP_DUPLICATE : SpaceKeyAction
        data class COLLAPSE_TO_ONE(val deleteCount: Int) : SpaceKeyAction
    }

    companion object {
        private const val IME_FLAG_NO_PERSONALIZED_LEARNING_COMPAT = 0x01000000

        private val SENSITIVE_FIELD_KEYWORDS = listOf(
            "password", "passcode", "passphrase", "pin code", "pin number", "enter pin",
            "otp", "one-time", "one time password", "verification code", "security code",
            "cvv", "cvc", "card number", "credit card", "debit card", "incognito",
            "পাসওয়ার্ড", "পাসওয়ার্ড", "পিন", "ওটিপি", "কার্ড নম্বর"
        )

        private val SENSITIVE_WORD_REGEX = Regex("\\b(pin|otp|cvv|cvc|ssn|nid)\\b")

        private val TECHNICAL_FIELD_PHRASES = listOf(
            "file name", "file path", "ip address", "server address", "source code",
            "command line", "package name"
        )

        private val TECHNICAL_FIELD_WORD_REGEX = Regex(
            "\\b(url|uri|website|domain|hostname|host|filename|filepath|terminal|shell|command|regex|json|xml|html|css|sql|ipv4|endpoint|package)\\b"
        )

        private val TECHNICAL_EDITOR_PACKAGES = setOf(
            "com.termux",
            "com.termux.nightly",
            "jackpal.androidterm",
            "com.foxdebug.acode",
            "com.foxdebug.acodefree",
            "io.spck",
            "com.spck"
        )

        fun containsSensitiveFieldHint(lowercaseHintBlob: String): Boolean {
            if (lowercaseHintBlob.isBlank()) return false
            if (SENSITIVE_FIELD_KEYWORDS.any { lowercaseHintBlob.contains(it) }) return true
            return SENSITIVE_WORD_REGEX.containsMatchIn(lowercaseHintBlob)
        }

        fun containsTechnicalFieldHint(
            lowercaseHintBlob: String,
            packageName: String? = null
        ): Boolean {
            if (!packageName.isNullOrBlank() && packageName.lowercase(Locale.US) in TECHNICAL_EDITOR_PACKAGES) {
                return true
            }
            if (lowercaseHintBlob.isBlank()) return false
            if (TECHNICAL_FIELD_PHRASES.any { lowercaseHintBlob.contains(it) }) return true
            return TECHNICAL_FIELD_WORD_REGEX.containsMatchIn(lowercaseHintBlob)
        }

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
         * Delegates dot ('.') handling to the Context-Aware Dot Detection System while
         * keeping all non-dot punctuation rules (।, ॥, ,, ?, !, ;, :, …) unchanged.
         */
        @JvmOverloads
        fun shouldInsertSmartSpaceBefore(
            before: CharSequence?,
            nextText: String,
            after: CharSequence? = null,
            editorContext: DotEditorContext? = null
        ): Boolean {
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

            if (lastBefore == '.') {
                return SmartSpaceDotDetector.shouldInsertSpaceAfterDot(
                    before = before,
                    nextText = nextText,
                    after = after,
                    editorContext = editorContext
                )
            }

            val prevBeforePunct = if (before.length >= 2) before[before.length - 2] else null
            if ((lastBefore == ':' || lastBefore == ',') &&
                prevBeforePunct != null &&
                isAnyDigit(prevBeforePunct) &&
                isAnyDigit(firstNext)
            ) {
                return false
            }

            if (lastBefore == ':') {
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
