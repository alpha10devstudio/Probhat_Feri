package com.alpha10.probhatferi.data

data class KeyboardSettings(
    // Typing & Gestures
    val directShiftLongPressEnabled: Boolean = true,
    val longPressDelayMs: Int = DEFAULT_LONG_PRESS_DELAY_MS,
    val developerCombosEnabled: Boolean = true,
    val spaceSwipeLanguageSwitch: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val keypressSoundEnabled: Boolean = false,
    val autoShiftReset: Boolean = true,
    val capsLockEnabled: Boolean = true,

    // Appearance
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.DARK,
    val keyboardHeightDp: Int = 248,
    val keyHeightDp: Int = 46,
    val keySpacingDp: Int = 5,
    val keyPaddingDp: Int = 2,
    val cornerRadiusDp: Int = 8,
    val fontSizeSp: Int = 20,
    val symbolSizeSp: Int = 18,
    val toolbarHeightDp: Int = 40,
    val contextRowHeightDp: Int = 36,

    // Language
    val defaultLanguage: KeyboardLanguage = KeyboardLanguage.BENGALI,
    val languageKeyEnabled: Boolean = true,
    val numberRowEnabled: Boolean = true,
    val showKeyIds: Boolean = false,

    // Symbols, Emoji & Pairing
    val bracketPairMode: BracketPairMode = BracketPairMode.LONG_PRESS_ONLY,
    val typeOverEnabled: Boolean = true,
    val backspacePairDelete: Boolean = true,
    val rememberLastSymbolCategory: Boolean = true,
    val lastSymbolCategory: SymbolCategory = SymbolCategory.RECENT,
    val recentSymbolsLimit: Int = 24,
    val recentSymbols: List<ExtraSymbolItem> = emptyList(),
    val recentEmojis: List<String> = emptyList(),

    // Clipboard
    val clipboardHistoryLimit: Int = 20,
    val clipboardAutoDeleteHours: Int = 0
) {
    companion object {
        const val DEFAULT_LONG_PRESS_DELAY_MS = 380
        const val MIN_LONG_PRESS_DELAY_MS = 150
        const val MAX_LONG_PRESS_DELAY_MS = 1000
        const val MIN_LONG_PRESS_SEC = 0.15f
        const val MAX_LONG_PRESS_SEC = 1.00f
        const val DEFAULT_LONG_PRESS_SEC = 0.38f
    }
}
