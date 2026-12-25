package com.alpha10.probhatferi.layout

import android.content.Context
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import androidx.core.graphics.PaintCompat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Thread-safe, lazy, cached Emoji repository backed by assets/emoji_data.json.
 * Reads and glyph-filters categories off the main thread on first access and caches
 * filtered results in memory so revisiting tabs is instant.
 */
object EmojiCatalog {

    data class CategoryMeta(
        val id: String,
        val title: String
    )

    data class EmojiEntry(
        val base: String,
        val name: String = "",
        val unicodeVersion: Double = 0.0,
        val variants: List<String> = emptyList(),
        val displayOverride: String? = null
    )

    val CATEGORIES: List<CategoryMeta> = listOf(
        CategoryMeta(id = "recent", title = "Recent"),
        CategoryMeta(id = "Smileys & Emotion", title = "Smileys & Emotion"),
        CategoryMeta(id = "People & Body", title = "People & Body"),
        CategoryMeta(id = "Animals & Nature", title = "Animals & Nature"),
        CategoryMeta(id = "Food & Drink", title = "Food & Drink"),
        CategoryMeta(id = "Travel & Places", title = "Travel & Places"),
        CategoryMeta(id = "Activities", title = "Activities"),
        CategoryMeta(id = "Objects", title = "Objects"),
        CategoryMeta(id = "Symbols", title = "Symbols"),
        CategoryMeta(id = "Flags", title = "Flags")
    )

    private const val ASSET_FILE = "emoji_data.json"

    private val bgExecutor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val glyphPaint = ThreadLocal.withInitial { Paint() }

    private val rawGroupsLock = Any()
    @Volatile
    private var rawGroupsByName: Map<String, List<Any?>>? = null

    private val filteredCache = ConcurrentHashMap<String, List<EmojiEntry>>()
    private val variantLookup = ConcurrentHashMap<String, EmojiEntry>()
    private val glyphSupportCache = ConcurrentHashMap<String, Boolean>(512)
    private val categoryCounts = ConcurrentHashMap<String, Int>(CATEGORIES.size)

    fun isCategoryCached(categoryId: String): Boolean {
        return categoryId == "recent" || filteredCache.containsKey(categoryId)
    }

    fun categoryItemCount(categoryId: String): Int {
        return filteredCache[categoryId]?.size ?: categoryCounts[categoryId] ?: 0
    }

    fun getCachedCategory(categoryId: String): List<EmojiEntry>? {
        return filteredCache[categoryId]
    }

    fun findEntryForEmoji(emoji: String): EmojiEntry? {
        return variantLookup[emoji]
    }

    fun buildRecentEntries(recentEmojis: List<String>): List<EmojiEntry> {
        return recentEmojis.map { emoji ->
            val known = variantLookup[emoji]
            if (known != null) {
                EmojiEntry(
                    base = known.base,
                    name = known.name,
                    unicodeVersion = known.unicodeVersion,
                    variants = known.variants,
                    displayOverride = emoji
                )
            } else {
                EmojiEntry(base = emoji)
            }
        }
    }

    fun loadCategoryAsync(
        context: Context,
        categoryId: String,
        onLoaded: (List<EmojiEntry>) -> Unit
    ) {
        filteredCache[categoryId]?.let { cached ->
            onLoaded(cached)
            return
        }

        val appContext = context.applicationContext
        bgExecutor.execute {
            val loaded = filteredCache[categoryId] ?: run {
                val groups = ensureRawGroupsLoaded(appContext)
                val rawArray = groups[categoryId]
                val paint = glyphPaint.get() ?: Paint()
                val parsed = if (rawArray != null) {
                    parseGroupArray(rawArray) { candidate ->
                        glyphSupportCache.getOrPut(candidate) {
                            PaintCompat.hasGlyph(paint, candidate)
                        }
                    }
                } else {
                    emptyList()
                }
                parsed.forEach { entry ->
                    variantLookup[entry.base] = entry
                    entry.variants.forEach { v -> variantLookup[v] = entry }
                }
                filteredCache[categoryId] = parsed
                categoryCounts[categoryId] = parsed.size
                parsed
            }
            mainHandler.post { onLoaded(loaded) }
        }
    }

    /**
     * Silently warms adjacent emoji categories off the main thread so tab swipes hit RAM cache.
     * Does not trim or skip any emoji entries.
     */
    fun prewarmAdjacentCategories(context: Context, currentCategoryId: String) {
        val currentIdx = CATEGORIES.indexOfFirst { it.id == currentCategoryId }
        if (currentIdx < 0) return
        val appContext = context.applicationContext
        val neighbors = listOfNotNull(
            CATEGORIES.getOrNull(currentIdx + 1)?.id,
            CATEGORIES.getOrNull(currentIdx - 1)?.id
        ).filter { it != "recent" && !filteredCache.containsKey(it) }
        if (neighbors.isEmpty()) return

        bgExecutor.execute {
            val groups = ensureRawGroupsLoaded(appContext)
            val paint = glyphPaint.get() ?: Paint()
            for (catId in neighbors) {
                if (filteredCache.containsKey(catId)) continue
                val rawArray = groups[catId] ?: continue
                val parsed = parseGroupArray(rawArray) { candidate ->
                    glyphSupportCache.getOrPut(candidate) {
                        PaintCompat.hasGlyph(paint, candidate)
                    }
                }
                parsed.forEach { entry ->
                    variantLookup[entry.base] = entry
                    entry.variants.forEach { v -> variantLookup[v] = entry }
                }
                filteredCache[catId] = parsed
                categoryCounts[catId] = parsed.size
            }
        }
    }

    private fun ensureRawGroupsLoaded(context: Context): Map<String, List<Any?>> {
        rawGroupsByName?.let { return it }
        synchronized(rawGroupsLock) {
            rawGroupsByName?.let { return it }
            val loadedMap = runCatching {
                val jsonText = context.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use {
                    it.readText()
                }
                indexRawGroups(jsonText)
            }.getOrDefault(emptyMap())
            loadedMap.forEach { (name, list) ->
                categoryCounts.putIfAbsent(name, list.size)
            }
            rawGroupsByName = loadedMap
            return loadedMap
        }
    }

    fun parseGroupFromJson(
        jsonText: String,
        groupName: String,
        isSupported: (String) -> Boolean = { true }
    ): List<EmojiEntry> {
        val groups = indexRawGroups(jsonText)
        val arr = groups[groupName] ?: return emptyList()
        return parseGroupArray(arr, isSupported)
    }

    private fun indexRawGroups(jsonText: String): Map<String, List<Any?>> {
        val root = runCatching { JsonMiniParser.parseObject(jsonText) }.getOrNull() ?: return emptyMap()
        val groups = root["groups"] as? List<*> ?: return emptyMap()
        val map = HashMap<String, List<Any?>>(groups.size)
        for (item in groups) {
            val groupObj = item as? Map<*, *> ?: continue
            val name = groupObj["name"] as? String ?: continue
            val emojis = groupObj["emojis"] as? List<*> ?: continue
            if (name.isNotEmpty()) {
                @Suppress("UNCHECKED_CAST")
                map[name] = emojis as List<Any?>
            }
        }
        return map
    }

    private fun parseGroupArray(
        emojisList: List<Any?>,
        isSupported: (String) -> Boolean
    ): List<EmojiEntry> {
        val result = ArrayList<EmojiEntry>(emojisList.size)
        for (item in emojisList) {
            val tuple = item as? List<*> ?: continue
            if (tuple.isEmpty()) continue
            val base = tuple[0] as? String ?: continue
            if (base.isEmpty() || !isSupported(base)) continue

            val name = (tuple.getOrNull(1) as? String).orEmpty()
            val version = (tuple.getOrNull(2) as? Number)?.toDouble() ?: 0.0
            val varList = tuple.getOrNull(3) as? List<*>
            val variants = if (!varList.isNullOrEmpty()) {
                buildList(varList.size) {
                    for (v in varList) {
                        val variant = v as? String ?: continue
                        if (variant.isNotEmpty() && isSupported(variant)) {
                            add(variant)
                        }
                    }
                }
            } else {
                emptyList()
            }

            result.add(
                EmojiEntry(
                    base = base,
                    name = name,
                    unicodeVersion = version,
                    variants = variants
                )
            )
        }
        return result
    }
}
