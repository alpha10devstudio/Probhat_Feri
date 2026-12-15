package com.alpha10.probhatferi.data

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

enum class DisplayPanelMode {
    NORMAL,
    NUMBER,
    SYMBOL,
    CLIPBOARD,
    EMOJI,
    EDITING
}

enum class SymbolCategory(val title: String, val jsonKey: String) {
    RECENT("Recent", "Recent"),
    GENERAL("General", "General"),
    BANGLA("Bangla", "Bangla"),
    LEKHA("Writing", "Writing"),
    MATH("Math", "Math"),
    GREEK("Greek", "Greek"),
    ARROWS("Arrows", "Arrows"),
    CURRENCY("Currency", "Currency"),
    SUPERSCRIPT_SUBSCRIPT("Superscript & Subscript", "Superscript & Subscript"),
    SHAPES("Shapes", "Shapes"),
    TECHNICAL("Technical", "Technical")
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
    val category: SymbolCategory,
    val title: String,
    val items: List<ExtraSymbolItem>
)

data class ClipboardEntry(
    val id: String,
    val text: String,
    val timestampMs: Long,
    val isPinned: Boolean = false
)

enum class EditingAction(val label: String) {
    SELECT("Select"),
    SELECT_ALL("Select All"),
    CUT("Cut"),
    COPY("Copy"),
    PASTE("Paste"),
    UNDO("Undo"),
    REDO("Redo"),
    LEFT("◀ Left"),
    RIGHT("Right ▶"),
    UP("▲ Up"),
    DOWN("▼ Down"),
    HOME("Line Start"),
    END("Line End")
}

enum class VoiceLanguageMode {
    FOLLOW_KEYBOARD,
    BENGALI,
    ENGLISH
}

enum class LanguageOrder(val sequence: List<KeyboardLanguage>) {
    BENGALI_FIRST(listOf(KeyboardLanguage.BENGALI, KeyboardLanguage.ENGLISH)),
    ENGLISH_FIRST(listOf(KeyboardLanguage.ENGLISH, KeyboardLanguage.BENGALI))
}

enum class KeyFontWeightOption(val weight: Int, val label: String) {
    REGULAR(400, "Regular"),
    MEDIUM(500, "Medium"),
    SEMI_BOLD(600, "SemiBold"),
    BOLD(700, "Bold")
}

enum class SmartEnterAction(val contentDescription: String) {
    DEFAULT_ENTER("Enter / New Line"),
    SEARCH("Search"),
    GO("Go"),
    SEND("Send"),
    DONE("Done"),
    NEXT("Next"),
    PREVIOUS("Previous"),
    CUSTOM_COMPLETE("Complete")
}

