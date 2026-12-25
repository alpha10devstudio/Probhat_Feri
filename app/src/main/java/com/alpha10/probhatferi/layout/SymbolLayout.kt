package com.alpha10.probhatferi.layout

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.alpha10.probhatferi.data.ExtraSymbolGroup
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.LongPressOption
import com.alpha10.probhatferi.data.SymbolCategory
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
            LongPressOption.Text("—"),
            LongPressOption.Text("–"),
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
            LongPressOption.Text(":-"),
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

    private val bgExecutor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val jsonLock = Any()
    @Volatile
    private var rootCategoriesMap: Map<String, List<String>>? = null
    private val categoryCache = ConcurrentHashMap<SymbolCategory, List<ExtraSymbolItem>>()
    private val categoryCounts = ConcurrentHashMap<String, Int>(CATEGORY_ORDER.size)

    fun isCategoryCached(category: SymbolCategory): Boolean {
        return category == SymbolCategory.RECENT || categoryCache.containsKey(category)
    }

    fun categoryItemCount(category: SymbolCategory): Int {
        return categoryCache[category]?.size ?: categoryCounts[category.jsonKey] ?: 0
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

    /**
     * Silently warms adjacent symbol categories off the main thread so tab swipes are instant.
     * Preserves 100% of symbol categories and entries.
     */
    fun prewarmAdjacentCategories(context: Context, currentCategory: SymbolCategory) {
        val currentIdx = CATEGORY_ORDER.indexOf(currentCategory)
        if (currentIdx < 0) return
        val appContext = context.applicationContext
        val neighbors = listOfNotNull(
            CATEGORY_ORDER.getOrNull(currentIdx + 1),
            CATEGORY_ORDER.getOrNull(currentIdx - 1)
        ).filter { it != SymbolCategory.RECENT && !categoryCache.containsKey(it) }
        if (neighbors.isEmpty()) return

        bgExecutor.execute {
            val root = ensureRootJsonLoaded(appContext)
            for (cat in neighbors) {
                if (categoryCache.containsKey(cat)) continue
                val items = extractCategory(root, cat.jsonKey)
                categoryCache[cat] = items
                categoryCounts[cat.jsonKey] = items.size
            }
        }
    }

    private fun ensureRootJsonLoaded(context: Context): Map<String, List<String>>? {
        rootCategoriesMap?.let { return it }
        synchronized(jsonLock) {
            rootCategoriesMap?.let { return it }
            val map = runCatching {
                val text = context.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use {
                    it.readText()
                }
                parseAllCategoriesFromJson(text)
            }.getOrNull()
            map?.forEach { (key, list) ->
                categoryCounts.putIfAbsent(key, list.size)
            }
            rootCategoriesMap = map
            return map
        }
    }

    fun parseCategoryFromJson(jsonText: String, jsonKey: String): List<ExtraSymbolItem> {
        val parsed = parseAllCategoriesFromJson(jsonText) ?: return emptyList()
        return extractCategory(parsed, jsonKey)
    }

    private fun parseAllCategoriesFromJson(jsonText: String): Map<String, List<String>>? {
        val obj = runCatching { JsonMiniParser.parseObject(jsonText) }.getOrNull() ?: return null
        val result = HashMap<String, List<String>>(obj.size)
        for ((key, value) in obj) {
            val rawList = value as? List<*> ?: continue
            val symbols = ArrayList<String>(rawList.size)
            for (elem in rawList) {
                val sym = elem as? String
                if (!sym.isNullOrEmpty()) {
                    symbols.add(sym)
                }
            }
            result[key] = symbols
        }
        return result
    }

    private fun extractCategory(
        root: Map<String, List<String>>?,
        jsonKey: String
    ): List<ExtraSymbolItem> {
        val symbols = root?.get(jsonKey) ?: return emptyList()
        return symbols.map { ExtraSymbolItem(label = it, output = it) }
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
