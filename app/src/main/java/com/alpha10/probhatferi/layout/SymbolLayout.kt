package com.alpha10.probhatferi.layout

import com.alpha10.probhatferi.data.ExtraSymbolGroup
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.LongPressOption
import com.alpha10.probhatferi.data.SymbolCategory

/**
 * Approved PROBHAT FERI Symbol Layout (10 / 9 / 7), Developer Combo Popups,
 * and 8 Symbol Categories: Recent, General, বাংলা, লেখা, Math, Greek, Arrows, Currency.
 */
object SymbolLayout {

    val CATEGORY_ORDER: List<SymbolCategory> = listOf(
        SymbolCategory.RECENT,
        SymbolCategory.GENERAL,
        SymbolCategory.BANGLA,
        SymbolCategory.LEKHA,
        SymbolCategory.MATH,
        SymbolCategory.GREEK,
        SymbolCategory.ARROWS,
        SymbolCategory.CURRENCY
    )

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
            category = SymbolCategory.BANGLA,
            title = SymbolCategory.BANGLA.title,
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
                ExtraSymbolItem("ঽ", "ঽ"),
                ExtraSymbolItem("—", "—"),
                ExtraSymbolItem("–", "–"),
                ExtraSymbolItem("ঀ", "ঀ"),
                ExtraSymbolItem("ঌ", "ঌ"),
                ExtraSymbolItem("ৠ", "ৠ"),
                ExtraSymbolItem("ৡ", "ৡ"),
                ExtraSymbolItem("◌", "\u25CC")
            )
        ),
        ExtraSymbolGroup(
            category = SymbolCategory.LEKHA,
            title = SymbolCategory.LEKHA.title,
            items = listOf(
                "©", "®", "™", "¶", "†", "‡", "‹", "›", "¦", "´",
                "„", "‚", "′", "″", "◦", "▪", "★", "☆"
            ).map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            category = SymbolCategory.MATH,
            title = SymbolCategory.MATH.title,
            items = listOf(
                "−", "¬", "≈", "∞", "π", "Ω", "µ", "∑", "∫", "∂", "∆",
                "∈", "∩", "∪", "∧", "∨", "∴", "²", "³", "½", "¼", "¾",
                "⁰", "¹", "⁴", "⁵", "⁶", "⁷", "⁸", "⁹", "₀", "₁", "₂", "₃",
                "∀", "∃", "∉", "⊂", "⊃", "∅", "∝", "∠", "⊥", "∥", "∵", "⅓", "⅔", "≡"
            ).map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            category = SymbolCategory.GREEK,
            title = SymbolCategory.GREEK.title,
            items = listOf(
                "α", "β", "γ", "δ", "ε", "ζ", "η", "θ", "ι", "κ", "λ", "ν",
                "ξ", "ρ", "σ", "τ", "υ", "φ", "χ", "ψ", "ω", "Γ", "Θ", "Λ",
                "Σ", "Φ", "Ψ", "ϑ"
            ).map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            category = SymbolCategory.ARROWS,
            title = SymbolCategory.ARROWS.title,
            items = listOf(
                "←", "→", "↑", "↓", "↔", "⇒", "✓", "✗",
                "↖", "↗", "↘", "↙", "⇐", "⇔", "↺", "↻", "➔", "➤"
            ).map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            category = SymbolCategory.CURRENCY,
            title = SymbolCategory.CURRENCY.title,
            items = listOf(
                "₩", "₽", "₺", "₿", "₫", "฿", "₦", "₱", "₴", "₪", "₮", "₸", "₵", "¤"
            ).map { ExtraSymbolItem(it, it) }
        )
    )

    fun itemsForCategory(
        category: SymbolCategory,
        recentSymbols: List<ExtraSymbolItem>
    ): List<ExtraSymbolItem> {
        return when (category) {
            SymbolCategory.RECENT -> recentSymbols
            SymbolCategory.GENERAL -> emptyList()
            else -> EXTRA_SYMBOL_GROUPS.firstOrNull { it.category == category }?.items.orEmpty()
        }
    }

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
