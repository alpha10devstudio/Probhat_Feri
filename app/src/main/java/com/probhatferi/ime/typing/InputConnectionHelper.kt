package com.probhatferi.ime.typing

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.probhatferi.ime.data.KeyboardLanguage

/**
 * Safe wrapper around Android InputConnection and EditorInfo.
 * Guards against null connections, sensitive fields, and invalid cursor states.
 */
class InputConnectionHelper {

    data class EditorProfile(
        val isPassword: Boolean = false,
        val isNumberOrPhone: Boolean = false,
        val isEmailOrUrl: Boolean = false,
        val imeAction: Int = EditorInfo.IME_ACTION_NONE,
        val hasEnterAction: Boolean = false
    )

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

    fun commitBengaliText(ic: InputConnection?, text: String): Boolean {
        if (ic == null || text.isEmpty()) return false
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

    fun backspace(ic: InputConnection?, language: KeyboardLanguage): Boolean {
        if (ic == null) return false
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
                return@runCatching true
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
}
