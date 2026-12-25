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
    val isPinned: Boolean = false,
    val preview: String = "",
    val charCount: Int = text.length,
    val lineCount: Int = 0,
    val byteSize: Long = 0L,
    val contentHash: String = "",
    val isExternalPayload: Boolean = false
) {
    /**
     * Strictly bounded 2-line preview text for the Control-Plane RecyclerView adapter.
     * Never exposes an unbounded multi-thousand-line payload to TextView layout.
     */
    val displayPreview: String
        get() = if (preview.isNotEmpty()) preview else buildFallbackPreview(text)

    val effectiveCharCount: Int
        get() = if (charCount > 0) charCount else text.length

    val effectiveLineCount: Int
        get() = if (lineCount > 0) lineCount else if (text.isEmpty()) 0 else 1

    /**
     * Compact metadata badge shown beneath large or multi-line clips.
     * Returns null for short single-line clips to keep normal clipboard rows clean.
     */
    val metadataBadge: String?
        get() {
            if (!isExternalPayload && effectiveLineCount <= 1 && effectiveCharCount < 160) {
                return null
            }
            val linesPart = if (effectiveLineCount > 1) "${effectiveLineCount} লাইন" else null
            val sizePart = formatByteSize(
                if (byteSize > 0L) byteSize else effectiveCharCount.toLong()
            )
            return if (linesPart != null) "$linesPart · $sizePart" else sizePart
        }

    /**
     * Allocation-safe snippet for delete confirmation dialogs.
     */
    val deleteSnippet: String
        get() = displayPreview
            .trim()
            .replace('\n', ' ')
            .replace('\r', ' ')
            .let { if (it.length > 48) it.take(48) + "…" else it }

    companion object {
        private const val FALLBACK_PREVIEW_MAX_CHARS = 160

        private fun buildFallbackPreview(source: String): String {
            if (source.isEmpty()) return ""
            val sb = StringBuilder(minOf(source.length, FALLBACK_PREVIEW_MAX_CHARS + 1))
            var lines = 1
            var i = 0
            while (i < source.length && sb.length < FALLBACK_PREVIEW_MAX_CHARS) {
                val c = source[i]
                if (c == '\r') {
                    i++
                    continue
                }
                if (c == '\n') {
                    lines++
                    if (lines > 2) break
                }
                sb.append(c)
                i++
            }
            if (i < source.length) sb.append('…')
            return sb.toString()
        }

        fun formatByteSize(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}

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

