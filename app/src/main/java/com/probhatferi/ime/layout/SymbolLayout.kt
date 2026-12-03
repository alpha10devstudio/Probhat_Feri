package com.probhatferi.ime.layout

import com.probhatferi.ime.data.ExtraSymbolGroup
import com.probhatferi.ime.data.ExtraSymbolItem
import com.probhatferi.ime.data.LongPressOption

/**
 * Approved Symbol Keyboard Layout (Section 9, 11, 12, 14 of Master Specification).
 * Normal & Shift layers strictly preserve the 10 / 9 / 7 key grid and alignment.
 */
object SymbolLayout {

    val NORMAL_ROWS: List<List<String>> = listOf(
        listOf("@", "#", "৳", "$", "%", "&", "*", "-", "+", "="),
        listOf("!", "?", ":", ";", "\"", "'", "(", ")", "/"),
        listOf("\\", "<", ">", "[", "]", "{", "}")
    )

    val SHIFT_ROWS: List<List<String>> = listOf(
        listOf("~", "№", "₹", "€", "‰", "§", "×", "_", "±", "≠"),
        listOf("¡", "¿", "…", "•", "“", "‘", "«", "»", "÷"),
        listOf("|", "≤", "≥", "`", "^", "√", "°")
    )

    val NORMAL_LONG_PRESS: Map<String, List<LongPressOption>> = mapOf(
        "@" to listOf(LongPressOption.Text("~")),
        "#" to listOf(LongPressOption.Text("№"), LongPressOption.Text("#!", isDevCombo = true)),
        "৳" to listOf(LongPressOption.Text("₹")),
        "$" to listOf(
            LongPressOption.Text("€"),
            LongPressOption.Text("£"),
            LongPressOption.Text("¥"),
            LongPressOption.Text("¢"),
            LongPressOption.Pair("\${", "}", isDevCombo = true)
        ),
        "%" to listOf(LongPressOption.Text("‰"), LongPressOption.Text("%=", isDevCombo = true)),
        "&" to listOf(
            LongPressOption.Text("§"),
            LongPressOption.Text("&&", isDevCombo = true),
            LongPressOption.Text("&=", isDevCombo = true)
        ),
        "*" to listOf(
            LongPressOption.Text("×"),
            LongPressOption.Text("**", isDevCombo = true),
            LongPressOption.Text("*=", isDevCombo = true),
            LongPressOption.Text("*/", isDevCombo = true)
        ),
        "-" to listOf(
            LongPressOption.Text("_"),
            LongPressOption.Text("−"),
            LongPressOption.Text("->", isDevCombo = true),
            LongPressOption.Text("--", isDevCombo = true),
            LongPressOption.Text("-=", isDevCombo = true)
        ),
        "+" to listOf(
            LongPressOption.Text("±"),
            LongPressOption.Text("++", isDevCombo = true),
            LongPressOption.Text("+=", isDevCombo = true)
        ),
        "=" to listOf(
            LongPressOption.Text("≠"),
            LongPressOption.Text("==", isDevCombo = true),
            LongPressOption.Text("===", isDevCombo = true),
            LongPressOption.Text("=>", isDevCombo = true)
        ),
        "!" to listOf(
            LongPressOption.Text("¡"),
            LongPressOption.Text("!=", isDevCombo = true),
            LongPressOption.Text("!==", isDevCombo = true)
        ),
        "?" to listOf(
            LongPressOption.Text("¿"),
            LongPressOption.Text("??", isDevCombo = true),
            LongPressOption.Text("?.", isDevCombo = true),
            LongPressOption.Text("?:", isDevCombo = true)
        ),
        ":" to listOf(
            LongPressOption.Text("…"),
            LongPressOption.Text("::", isDevCombo = true),
            LongPressOption.Text(":=", isDevCombo = true)
        ),
        ";" to listOf(LongPressOption.Text("•")),
        "\"" to listOf(
            LongPressOption.Text("“"),
            LongPressOption.Text("”"),
            LongPressOption.Pair("\"", "\""),
            LongPressOption.Pair("\"\"\"", "\"\"\"", isDevCombo = true)
        ),
        "'" to listOf(
            LongPressOption.Text("‘"),
            LongPressOption.Text("’"),
            LongPressOption.Pair("'", "'"),
            LongPressOption.Pair("'''", "'''", isDevCombo = true)
        ),
        "(" to listOf(
            LongPressOption.Text("«"),
            LongPressOption.Pair("(", ")")
        ),
        ")" to listOf(LongPressOption.Text("»")),
        "/" to listOf(
            LongPressOption.Text("÷"),
            LongPressOption.Text("//", isDevCombo = true),
            LongPressOption.Text("/*", isDevCombo = true),
            LongPressOption.Text("/>", isDevCombo = true)
        ),
        "\\" to listOf(LongPressOption.Text("`")),
        "<" to listOf(
            LongPressOption.Text("≤"),
            LongPressOption.Text("<=", isDevCombo = true),
            LongPressOption.Text("<<", isDevCombo = true),
            LongPressOption.Pair("<", ">", isDevCombo = true),
            LongPressOption.Text("</", isDevCombo = true)
        ),
        ">" to listOf(
            LongPressOption.Text("≥"),
            LongPressOption.Text(">=", isDevCombo = true),
            LongPressOption.Text(">>", isDevCombo = true)
        ),
        "[" to listOf(
            LongPressOption.Text("`"),
            LongPressOption.Pair("[", "]")
        ),
        "]" to listOf(LongPressOption.Text("^")),
        "{" to listOf(
            LongPressOption.Text("√"),
            LongPressOption.Pair("{", "}")
        ),
        "}" to listOf(LongPressOption.Text("°"))
    )

    val SHIFT_LONG_PRESS: Map<String, List<LongPressOption>> = mapOf(
        "|" to listOf(
            LongPressOption.Text("\\"),
            LongPressOption.Text("||", isDevCombo = true),
            LongPressOption.Text("|=", isDevCombo = true)
        ),
        "`" to listOf(
            LongPressOption.Text("["),
            LongPressOption.Pair("`", "`"),
            LongPressOption.Pair("```", "```", isDevCombo = true)
        ),
        "_" to listOf(
            LongPressOption.Text("-"),
            LongPressOption.Text("__", isDevCombo = true)
        )
    )

    val EXTRA_SYMBOL_GROUPS: List<ExtraSymbolGroup> = listOf(
        ExtraSymbolGroup(
            id = "bangla",
            title = "বাংলা",
            items = listOf(
                ExtraSymbolItem("ZWNJ", "\u200C"),
                ExtraSymbolItem("ZWJ", "\u200D"),
                ExtraSymbolItem("NBSP", "\u00A0"),
                ExtraSymbolItem("॥", "॥"),
                ExtraSymbolItem("৴", "৴"),
                ExtraSymbolItem("৵", "৵"),
                ExtraSymbolItem("৶", "৶"),
                ExtraSymbolItem("৷", "৷"),
                ExtraSymbolItem("৸", "৸"),
                ExtraSymbolItem("৹", "৹"),
                ExtraSymbolItem("৲", "৲"),
                ExtraSymbolItem("৺", "৺"),
                ExtraSymbolItem("৻", "৻"),
                ExtraSymbolItem("ঽ", "ঽ")
            )
        ),
        ExtraSymbolGroup(
            id = "legal",
            title = "লেখা",
            items = listOf("©", "®", "™", "¶", "†", "‡", "‹", "›", "¦", "´")
                .map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            id = "math",
            title = "গণিত",
            items = listOf(
                "−", "¬", "≈", "∞", "π", "Ω", "µ", "∑", "∫", "∂", "∆",
                "∈", "∩", "∪", "∧", "∨", "∴", "²", "³", "½", "¼", "¾"
            ).map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            id = "arrows",
            title = "তীর",
            items = listOf("←", "→", "↑", "↓", "↔", "⇒", "✓", "✗")
                .map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            id = "currency",
            title = "মুদ্রা",
            items = listOf("₩", "₽", "₺", "₿", "₫")
                .map { ExtraSymbolItem(it, it) }
        )
    )

    fun longPressOptionsFor(
        symbol: String,
        oppositeLayerSymbol: String,
        includeDevCombos: Boolean,
        includePairs: Boolean,
        isShiftLayer: Boolean
    ): List<LongPressOption> {
        val raw = if (isShiftLayer) {
            SHIFT_LONG_PRESS[symbol] ?: listOf(LongPressOption.Text(oppositeLayerSymbol))
        } else {
            NORMAL_LONG_PRESS[symbol] ?: listOf(LongPressOption.Text(oppositeLayerSymbol))
        }
        return raw.filter { option ->
            val devOk = includeDevCombos || when (option) {
                is LongPressOption.Text -> !option.isDevCombo
                is LongPressOption.Pair -> !option.isDevCombo
            }
            val pairOk = includePairs || option !is LongPressOption.Pair
            devOk && pairOk
        }
    }
}
