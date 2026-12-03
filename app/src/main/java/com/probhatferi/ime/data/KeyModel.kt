package com.probhatferi.ime.data

enum class KeyboardLanguage {
    BENGALI,
    ENGLISH
}

enum class ShiftState {
    OFF,
    ON,
    CAPS_LOCK
}

enum class BracketPairMode {
    OFF,
    LONG_PRESS_ONLY,
    AUTO_PAIR
}

enum class KeyboardThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class ToolbarTab {
    EDIT,
    EMOJI,
    SYMBOLS,
    CLIPBOARD,
    SETTINGS,
    LANGUAGE,
    THEME,
    MORE
}

sealed interface LongPressOption {
    val label: String

    data class Text(
        val text: String,
        override val label: String = text,
        val isDevCombo: Boolean = false
    ) : LongPressOption

    data class Pair(
        val open: String,
        val close: String,
        val isDevCombo: Boolean = false
    ) : LongPressOption {
        override val label: String = open + close
    }
}

data class BanglaKeyMapping(
    val code: String,
    val id: String,
    val base: String,
    val shift: String,
    val verified: Boolean = true,
    val longPress: List<String> = emptyList(),
    val note: String? = null
)

data class ExtraSymbolItem(
    val label: String,
    val output: String
)

data class ExtraSymbolGroup(
    val id: String,
    val title: String,
    val items: List<ExtraSymbolItem>
)
