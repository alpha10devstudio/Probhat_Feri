package com.alpha10.probhatferi.data

import com.alpha10.probhatferi.layout.beta.BanglaLayoutId

data class KeyboardSettings(
    // Typing & Gestures
    val directShiftLongPressEnabled: Boolean = true,
    val longPressDelayMs: Int = DEFAULT_LONG_PRESS_DELAY_MS,
    val developerCombosEnabled: Boolean = true,
    val spaceSwipeLanguageSwitch: Boolean = true,
    val hapticFeedbackEnabled: Boolean = false,
    val keypressSoundEnabled: Boolean = false,
    val autoShiftReset: Boolean = true,
    val capsLockEnabled: Boolean = true,
    val volumeCursorControlEnabled: Boolean = true,
    val englishSelectionCaseConversionEnabled: Boolean = true,
    val previewBubbleEnabled: Boolean = true,
    val previewBubbleDurationMs: Int = DEFAULT_PREVIEW_DURATION_MS,
    val smartPunctuationEnabled: Boolean = true,
    val smartSpaceEnabled: Boolean = true,
    val smartSpaceClearEnabled: Boolean = true,
    val smartEnterEnabled: Boolean = true,
    val smartEnterLongPressSendEnabled: Boolean = true,
    val smartEnterLongPressSendDurationMs: Int = DEFAULT_SMART_ENTER_LONG_PRESS_SEND_MS,
    val personalizedSuggestionsEnabled: Boolean = true,
    val autoCorrectEnabled: Boolean = true,

    // Voice Typing (Continuous Listening is always active while Mic session is ON)
    val voiceTypingEnabled: Boolean = true,
    val voiceLanguageMode: VoiceLanguageMode = VoiceLanguageMode.FOLLOW_KEYBOARD,
    val bengaliVoiceLocale: String = DEFAULT_BENGALI_VOICE_LOCALE,
    val englishVoiceLocale: String = DEFAULT_ENGLISH_VOICE_LOCALE,
    val voiceAutoRetryEnabled: Boolean = true,
    val voiceRetryDelayMs: Int = DEFAULT_VOICE_RETRY_DELAY_MS,
    val voicePartialResultsEnabled: Boolean = true,
    val voiceInputFeedbackEnabled: Boolean = true,

    // Appearance & Typography
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.DARK,
    val keyboardHeightDp: Int = 248,
    val keyHeightDp: Int = 46,
    val keySpacingDp: Int = 5,
    val keyPaddingDp: Int = 2,
    val cornerRadiusDp: Int = 8,
    val bengaliFontSizeSp: Int = DEFAULT_BENGALI_FONT_SIZE_SP,
    val englishFontSizeSp: Int = DEFAULT_ENGLISH_FONT_SIZE_SP,
    val symbolSizeSp: Int = DEFAULT_SYMBOL_FONT_SIZE_SP,
    val keyFontWeight: KeyFontWeightOption = KeyFontWeightOption.REGULAR,
    val bengaliFontWeight: KeyFontWeightOption = KeyFontWeightOption.REGULAR,
    val englishFontWeight: KeyFontWeightOption = KeyFontWeightOption.REGULAR,
    val showKeyBorder: Boolean = false,
    val showKeyShadow: Boolean = false,
    val showSecondaryLabels: Boolean = true,
    val previewBubbleTextSizeSp: Int = DEFAULT_PREVIEW_TEXT_SIZE_SP,
    val previewBubbleVerticalOffsetDp: Int = DEFAULT_PREVIEW_OFFSET_DP,
    val toolbarHeightDp: Int = 40,
    val contextRowHeightDp: Int = 36,
    val landscapeHeightPercent: Int = DEFAULT_LANDSCAPE_HEIGHT_PERCENT,

    // Themes
    val activeThemeId: String = ThemePresetCatalog.DEFAULT_PRESET_ID,
    val savedCustomThemes: List<CustomThemeConfig> = emptyList(),
    val builderTheme: CustomThemeConfig = CustomThemeConfig(
        id = "builder_draft",
        name = "My Custom Theme"
    ),

    // Language
    val defaultLanguage: KeyboardLanguage = KeyboardLanguage.BENGALI,
    val banglaLayoutId: BanglaLayoutId = BanglaLayoutId.ORIGINAL,
    val activeCustomLayoutId: String? = null,
    val availableLanguageOrder: LanguageOrder = LanguageOrder.BENGALI_FIRST,
    val languageKeyEnabled: Boolean = true,
    val numberRowEnabled: Boolean = true,
    val showKeyIds: Boolean = false,

    // Symbols, Emoji & Pairing
    val bracketPairMode: BracketPairMode = BracketPairMode.LONG_PRESS_ONLY,
    val typeOverEnabled: Boolean = true,
    val backspacePairDelete: Boolean = true,
    val recentSymbolsLimit: Int = DEFAULT_RECENT_SYMBOLS_LIMIT,
    val recentSymbols: List<ExtraSymbolItem> = emptyList(),
    val recentEmojis: List<String> = emptyList(),
    val preferredEmojiVariants: Map<String, String> = emptyMap(),

    // Clipboard
    val clipboardEnabled: Boolean = true,
    val clipboardInPasswordFieldsEnabled: Boolean = false,
    val clipboardHistoryLimit: Int = 20,
    val clipboardAutoDeleteHours: Int = DEFAULT_CLIPBOARD_AUTO_DELETE_HOURS,

    // Advanced
    val developerDiagnosticMode: Boolean = false
) {
    companion object {
        const val DEFAULT_CLIPBOARD_AUTO_DELETE_HOURS = 1
        const val DEFAULT_RECENT_SYMBOLS_LIMIT = 30
        const val MAX_RECENT_EMOJIS = 36
        const val DEFAULT_LONG_PRESS_DELAY_MS = 380
        const val MIN_LONG_PRESS_DELAY_MS = 150
        const val MAX_LONG_PRESS_DELAY_MS = 1000
        const val MIN_LONG_PRESS_SEC = 0.15f
        const val MAX_LONG_PRESS_SEC = 1.00f
        const val DEFAULT_LONG_PRESS_SEC = 0.38f

        const val DEFAULT_PREVIEW_DURATION_MS = 300
        const val MIN_PREVIEW_DURATION_MS = 50
        const val MAX_PREVIEW_DURATION_MS = 800
        const val DEFAULT_SMART_ENTER_LONG_PRESS_SEND_MS = 700
        const val MIN_SMART_ENTER_LONG_PRESS_SEND_MS = 300
        const val MAX_SMART_ENTER_LONG_PRESS_SEND_MS = 1500
        const val DEFAULT_PREVIEW_TEXT_SIZE_SP = 28
        const val MIN_PREVIEW_TEXT_SIZE_SP = 18
        const val MAX_PREVIEW_TEXT_SIZE_SP = 42
        const val DEFAULT_PREVIEW_OFFSET_DP = 8
        const val MIN_PREVIEW_OFFSET_DP = 0
        const val MAX_PREVIEW_OFFSET_DP = 32

        const val DEFAULT_BENGALI_FONT_SIZE_SP = 20
        const val MIN_BENGALI_FONT_SIZE_SP = 14
        const val MAX_BENGALI_FONT_SIZE_SP = 30
        const val DEFAULT_ENGLISH_FONT_SIZE_SP = 20
        const val MIN_ENGLISH_FONT_SIZE_SP = 14
        const val MAX_ENGLISH_FONT_SIZE_SP = 28
        const val DEFAULT_SYMBOL_FONT_SIZE_SP = 18
        const val MIN_SYMBOL_FONT_SIZE_SP = 13
        const val MAX_SYMBOL_FONT_SIZE_SP = 26

        const val DEFAULT_BENGALI_VOICE_LOCALE = "bn-BD"
        const val DEFAULT_ENGLISH_VOICE_LOCALE = "en-US"
        const val DEFAULT_VOICE_RETRY_DELAY_MS = 1000
        const val MIN_VOICE_RETRY_DELAY_MS = 200
        const val MAX_VOICE_RETRY_DELAY_MS = 5000

        const val DEFAULT_LANDSCAPE_HEIGHT_PERCENT = 50
        const val MIN_LANDSCAPE_HEIGHT_PERCENT = 35
        const val MAX_LANDSCAPE_HEIGHT_PERCENT = 75
    }
}
