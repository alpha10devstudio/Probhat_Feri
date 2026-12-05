package com.alpha10.probhatferi.layout

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.alpha10.probhatferi.data.ExtraSymbolGroup
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.LongPressOption
import com.alpha10.probhatferi.data.SymbolCategory
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Approved PROBHAT FERI Symbol Layout (10 / 9 / 7), Developer Combo Popups,
 * and lazy background-loaded JSON Symbol Categories from assets/symbols_keyboard.json:
 * Recent, General, Bangla, Writing, Math, Greek, Arrows, Currency,
 * Superscript & Subscript, Shapes, Technical.
 */
object SymbolLayout {

    private const val ASSET_FILE = "symbols_keyboard.json"

    val CATEGORY_ORDER: List<SymbolCategory> = listOf(
        SymbolCategory.RECENT,
        SymbolCategory.GENERAL,
        SymbolCategory.BANGLA,
        SymbolCategory.LEKHA,
        SymbolCategory.MATH,
        SymbolCategory.GREEK,
        SymbolCategory.ARROWS,
        SymbolCategory.CURRENCY,
        SymbolCategory.SUPERSCRIPT_SUBSCRIPT,
        SymbolCategory.SHAPES,
        SymbolCategory.TECHNICAL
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

    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonLock = Any()
    @Volatile
    private var rootJsonObject: JSONObject? = null
    private val categoryCache = ConcurrentHashMap<SymbolCategory, List<ExtraSymbolItem>>()

    fun isCategoryCached(category: SymbolCategory): Boolean {
        return category == SymbolCategory.RECENT || categoryCache.containsKey(category)
    }

    fun getCachedCategory(category: SymbolCategory): List<ExtraSymbolItem>? {
        return categoryCache[category]
    }

    fun loadCategoryAsync(
        context: Context,
        category: SymbolCategory,
        onLoaded: (List<ExtraSymbolItem>) -> Unit
    ) {
        if (category == SymbolCategory.RECENT) {
            onLoaded(emptyList())
            return
        }
        categoryCache[category]?.let { cached ->
            onLoaded(cached)
            return
        }

        val appContext = context.applicationContext
        bgExecutor.execute {
            val loaded = categoryCache[category] ?: run {
                val root = ensureRootJsonLoaded(appContext)
                val items = extractCategory(root, category.jsonKey)
                categoryCache[category] = items
                items
            }
            mainHandler.post { onLoaded(loaded) }
        }
    }

    private fun ensureRootJsonLoaded(context: Context): JSONObject? {
        rootJsonObject?.let { return it }
        synchronized(jsonLock) {
            rootJsonObject?.let { return it }
            val obj = runCatching {
                val text = context.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use {
                    it.readText()
                }
                JSONObject(text)
            }.getOrNull()
            rootJsonObject = obj
            return obj
        }
    }

    fun parseCategoryFromJson(jsonText: String, jsonKey: String): List<ExtraSymbolItem> {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return emptyList()
        return extractCategory(root, jsonKey)
    }

    private fun extractCategory(root: JSONObject?, jsonKey: String): List<ExtraSymbolItem> {
        if (root == null) return emptyList()
        val arr = root.optJSONArray(jsonKey) ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val symbol = arr.optString(i)
                if (symbol.isNotEmpty()) {
                    add(ExtraSymbolItem(label = symbol, output = symbol))
                }
            }
        }
    }

    val EXTRA_SYMBOL_GROUPS: List<ExtraSymbolGroup> = listOf(
        ExtraSymbolGroup(
            category = SymbolCategory.BANGLA,
            title = SymbolCategory.BANGLA.title,
            items = listOf("।", "॥", "ঽ", "৺", "৻", "৴", "৵", "৶", "৷", "৹", "৸", "ৼ", "৽", "৾")
                .map { ExtraSymbolItem(it, it) }
        ),
        ExtraSymbolGroup(
            category = SymbolCategory.LEKHA,
            title = SymbolCategory.LEKHA.title,
            items = listOf("〝", "〞", "〟", "〰", "〜", "〃", "々", "⁀", "⁔", "‿", "⁃")
                .map { ExtraSymbolItem(it, it) }
        )
    )

    fun itemsForCategory(
        category: SymbolCategory,
        recentSymbols: List<ExtraSymbolItem>
    ): List<ExtraSymbolItem> {
        return when (category) {
            SymbolCategory.RECENT -> recentSymbols
            else -> categoryCache[category]
                ?: EXTRA_SYMBOL_GROUPS.firstOrNull { it.category == category }?.items.orEmpty()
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
