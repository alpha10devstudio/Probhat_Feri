package com.alpha10.probhatferi.typing

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.alpha10.probhatferi.data.SmartEnterAction

data class EditorInputSnapshot(
    val inputType: Int = 0,
    val imeOptions: Int = EditorInfo.IME_ACTION_NONE,
    val actionId: Int = 0,
    val actionLabel: CharSequence? = null
)

data class SmartEnterResolution(
    val action: SmartEnterAction = SmartEnterAction.DEFAULT_ENTER,
    val editorActionId: Int? = null,
    val isNavigationAction: Boolean = false
) {
    val executesEditorAction: Boolean
        get() = editorActionId != null
}

/**
 * Pure-Kotlin Universal Smart Enter resolution engine.
 *
 * Strictly enforces conflict resolution priorities:
 * 1. Settings gate: when Smart Enter Behavior is OFF, always resolves to DEFAULT_ENTER.
 * 2. App's explicit IME_FLAG_NO_ENTER_ACTION always preserves DEFAULT_ENTER (New Line).
 * 3. Custom actionId (non-zero, non-standard) maps to CUSTOM_COMPLETE.
 * 4. App's explicit standard IME action (Search, Go, Send, Next, Previous, Done).
 * 5. Multiline and inputType-only fields without an explicit action safely fall back to DEFAULT_ENTER
 *    (never guessing Done on password fields or Search on filter/search fields).
 */
object SmartEnterResolver {

    private val EXECUTABLE_STANDARD_ACTIONS = setOf(
        EditorInfo.IME_ACTION_GO,
        EditorInfo.IME_ACTION_SEARCH,
        EditorInfo.IME_ACTION_SEND,
        EditorInfo.IME_ACTION_NEXT,
        EditorInfo.IME_ACTION_DONE,
        EditorInfo.IME_ACTION_PREVIOUS
    )

    private val STANDARD_IME_ACTIONS = setOf(
        EditorInfo.IME_ACTION_UNSPECIFIED,
        EditorInfo.IME_ACTION_NONE,
        EditorInfo.IME_ACTION_GO,
        EditorInfo.IME_ACTION_SEARCH,
        EditorInfo.IME_ACTION_SEND,
        EditorInfo.IME_ACTION_NEXT,
        EditorInfo.IME_ACTION_DONE,
        EditorInfo.IME_ACTION_PREVIOUS
    )

    fun fromEditorInfo(info: EditorInfo?): EditorInputSnapshot? {
        if (info == null) return null
        return EditorInputSnapshot(
            inputType = info.inputType,
            imeOptions = info.imeOptions,
            actionId = info.actionId,
            actionLabel = info.actionLabel
        )
    }

    fun resolve(info: EditorInfo?, smartEnterEnabled: Boolean): SmartEnterResolution {
        return resolve(fromEditorInfo(info), smartEnterEnabled)
    }

    fun resolve(snapshot: EditorInputSnapshot?, smartEnterEnabled: Boolean): SmartEnterResolution {
        if (!smartEnterEnabled || snapshot == null) {
            return SmartEnterResolution()
        }

        val imeOptions = snapshot.imeOptions
        val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (noEnterAction) {
            return SmartEnterResolution()
        }

        val imeAction = imeOptions and EditorInfo.IME_MASK_ACTION
        val customActionId = snapshot.actionId

        // 1. Genuine custom actionId (e.g., setImeActionLabel(label, customId))
        if (customActionId != 0) {
            if (customActionId !in STANDARD_IME_ACTIONS) {
                return SmartEnterResolution(
                    action = SmartEnterAction.CUSTOM_COMPLETE,
                    editorActionId = customActionId,
                    isNavigationAction = false
                )
            }
            if (customActionId in EXECUTABLE_STANDARD_ACTIONS) {
                return mapStandardAction(customActionId)
            }
        }

        // 2. Explicit standard IME action
        if (imeAction in EXECUTABLE_STANDARD_ACTIONS) {
            return mapStandardAction(imeAction)
        }

        // 3. Non-standard IME action bits (> IME_ACTION_PREVIOUS)
        if (imeAction !in STANDARD_IME_ACTIONS) {
            return SmartEnterResolution(
                action = SmartEnterAction.CUSTOM_COMPLETE,
                editorActionId = imeAction,
                isNavigationAction = false
            )
        }

        // 4. Multiline / Password / Unspecified / Ambiguous fields without an explicit action
        // safely fall back to DEFAULT_ENTER (New Line) without speculative submission.
        return SmartEnterResolution()
    }

    private fun mapStandardAction(imeAction: Int): SmartEnterResolution {
        return when (imeAction) {
            EditorInfo.IME_ACTION_SEARCH -> SmartEnterResolution(
                action = SmartEnterAction.SEARCH,
                editorActionId = EditorInfo.IME_ACTION_SEARCH,
                isNavigationAction = false
            )
            EditorInfo.IME_ACTION_GO -> SmartEnterResolution(
                action = SmartEnterAction.GO,
                editorActionId = EditorInfo.IME_ACTION_GO,
                isNavigationAction = false
            )
            EditorInfo.IME_ACTION_SEND -> SmartEnterResolution(
                action = SmartEnterAction.SEND,
                editorActionId = EditorInfo.IME_ACTION_SEND,
                isNavigationAction = false
            )
            EditorInfo.IME_ACTION_NEXT -> SmartEnterResolution(
                action = SmartEnterAction.NEXT,
                editorActionId = EditorInfo.IME_ACTION_NEXT,
                isNavigationAction = true
            )
            EditorInfo.IME_ACTION_PREVIOUS -> SmartEnterResolution(
                action = SmartEnterAction.PREVIOUS,
                editorActionId = EditorInfo.IME_ACTION_PREVIOUS,
                isNavigationAction = true
            )
            EditorInfo.IME_ACTION_DONE -> SmartEnterResolution(
                action = SmartEnterAction.DONE,
                editorActionId = EditorInfo.IME_ACTION_DONE,
                isNavigationAction = false
            )
            else -> SmartEnterResolution()
        }
    }

    /**
     * Resolves an optional Long-Press-to-Send editor action ID strictly when BOTH conditions hold
     * on the same input field:
     * 1. The field is multiline ([InputType.TYPE_TEXT_FLAG_MULTI_LINE]), so single-tap Enter
     *    inserts a New Line / Line Break.
     * 2. The same input field explicitly declares Message Send capability ([EditorInfo.IME_ACTION_SEND]),
     *    whether or not [EditorInfo.IME_FLAG_NO_ENTER_ACTION] is set, excluding non-messaging fields
     *    (password, OTP, number/phone, email/URL, search/filter, technical/code editors, notes/plain text).
     */
    fun resolveLongPressSendActionId(
        info: EditorInfo?,
        smartEnterEnabled: Boolean,
        longPressSendEnabled: Boolean = true,
        isDisallowedField: Boolean = false
    ): Int? {
        return resolveLongPressSendActionId(
            snapshot = fromEditorInfo(info),
            smartEnterEnabled = smartEnterEnabled,
            longPressSendEnabled = longPressSendEnabled,
            isDisallowedField = isDisallowedField
        )
    }

    fun resolveLongPressSendActionId(
        snapshot: EditorInputSnapshot?,
        smartEnterEnabled: Boolean,
        longPressSendEnabled: Boolean = true,
        isDisallowedField: Boolean = false
    ): Int? {
        if (!smartEnterEnabled || !longPressSendEnabled || isDisallowedField || snapshot == null) {
            return null
        }

        // Never activate on password, number/phone, email/URL, browser URI, or filter/search fields.
        val klass = snapshot.inputType and InputType.TYPE_MASK_CLASS
        val variation = snapshot.inputType and InputType.TYPE_MASK_VARIATION
        if (klass == InputType.TYPE_CLASS_NUMBER || klass == InputType.TYPE_CLASS_PHONE) {
            return null
        }
        if (klass == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_URI ||
                    variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_FILTER
                )
        ) {
            return null
        }

        // Condition 1: Field must support multiline input (Enter = New Line).
        val isMultiLine = (snapshot.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (!isMultiLine) {
            return null
        }

        // Condition 2: The same field must explicitly declare Message Send (IME_ACTION_SEND),
        // regardless of whether IME_FLAG_NO_ENTER_ACTION is present.
        val imeAction = snapshot.imeOptions and EditorInfo.IME_MASK_ACTION
        val hasSendAction = imeAction == EditorInfo.IME_ACTION_SEND ||
            snapshot.actionId == EditorInfo.IME_ACTION_SEND
        if (!hasSendAction) {
            return null
        }

        return EditorInfo.IME_ACTION_SEND
    }
}
