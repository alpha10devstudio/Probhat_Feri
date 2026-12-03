package com.probhatferi.ime.data

data class KeyboardSettings(
    // Typing Settings
    val longPressEnabled: Boolean = true,
    val longPressDelayMs: Int = DEFAULT_LONG_PRESS_DELAY_MS,
    val developerCombosEnabled: Boolean = true,
    val bracketPairMode: BracketPairMode = BracketPairMode.LONG_PRESS_ONLY,
    val typeOverEnabled: Boolean = true,
    val backspacePairDelete: Boolean = true,
    val spaceSwipeLanguageSwitch: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val keypressSoundEnabled: Boolean = false,

    // Appearance Settings
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.DARK,
    val keyHeightDp: Int = 46,
    val keySpacingDp: Int = 5,
    val cornerRadiusDp: Int = 8,
    val fontSizeSp: Int = 20,
    val keyHintSizeSp: Int = 10,
    val toolbarVisible: Boolean = true,

    // Behavior Settings
    val numberRowEnabled: Boolean = true,
    val languageKeyEnabled: Boolean = true,
    val showKeyIds: Boolean = false,
    val autoShiftReset: Boolean = true,
    val capsLockEnabled: Boolean = true,

    // Advanced Settings
    val clipboardHistoryLimit: Int = 20,
    val recentSymbolsLimit: Int = 24,
    val defaultLanguage: KeyboardLanguage = KeyboardLanguage.BENGALI
) {
    companion object {
        const val DEFAULT_LONG_PRESS_DELAY_MS = 380
        const val MIN_LONG_PRESS_DELAY_MS = 200
        const val MAX_LONG_PRESS_DELAY_MS = 600
    }
}
