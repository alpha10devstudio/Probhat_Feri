package com.alpha10.probhatferi.layout

import android.content.Context
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import androidx.core.graphics.PaintCompat
import org.json.JSONArray
import org.json.JSONObject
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

    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val glyphPaint = ThreadLocal.withInitial { Paint() }

    private val rawGroupsLock = Any()
    @Volatile
    private var rawGroupsByName: Map<String, JSONArray>? = null

    private val filteredCache = ConcurrentHashMap<String, List<EmojiEntry>>()
    private val variantLookup = ConcurrentHashMap<String, EmojiEntry>()

    fun isCategoryCached(categoryId: String): Boolean {
        return categoryId == "recent" || filteredCache.containsKey(categoryId)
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
                        PaintCompat.hasGlyph(paint, candidate)
                    }
                } else {
                    emptyList()
                }
                parsed.forEach { entry ->
                    variantLookup[entry.base] = entry
                    entry.variants.forEach { v -> variantLookup[v] = entry }
                }
                filteredCache[categoryId] = parsed
                parsed
            }
            mainHandler.post { onLoaded(loaded) }
        }
    }

    private fun ensureRawGroupsLoaded(context: Context): Map<String, JSONArray> {
        rawGroupsByName?.let { return it }
        synchronized(rawGroupsLock) {
            rawGroupsByName?.let { return it }
            val loadedMap = runCatching {
                val jsonText = context.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use {
                    it.readText()
                }
                indexRawGroups(jsonText)
            }.getOrDefault(emptyMap())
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

    private fun indexRawGroups(jsonText: String): Map<String, JSONArray> {
        val root = JSONObject(jsonText)
        val groups = root.optJSONArray("groups") ?: return emptyMap()
        val map = HashMap<String, JSONArray>(groups.length())
        for (i in 0 until groups.length()) {
            val groupObj = groups.optJSONObject(i) ?: continue
            val name = groupObj.optString("name")
            val emojis = groupObj.optJSONArray("emojis")
            if (name.isNotEmpty() && emojis != null) {
                map[name] = emojis
            }
        }
        return map
    }

    private fun parseGroupArray(
        emojisArray: JSONArray,
        isSupported: (String) -> Boolean
    ): List<EmojiEntry> {
        val result = ArrayList<EmojiEntry>(emojisArray.length())
        for (i in 0 until emojisArray.length()) {
            val tuple = emojisArray.optJSONArray(i) ?: continue
            if (tuple.length() == 0) continue
            val base = tuple.optString(0)
            if (base.isEmpty() || !isSupported(base)) continue

            val name = if (tuple.length() > 1) tuple.optString(1) else ""
            val version = if (tuple.length() > 2) tuple.optDouble(2, 0.0) else 0.0
            val variants = if (tuple.length() > 3) {
                val varArray = tuple.optJSONArray(3)
                if (varArray != null && varArray.length() > 0) {
                    buildList(varArray.length()) {
                        for (vIdx in 0 until varArray.length()) {
                            val variant = varArray.optString(vIdx)
                            if (variant.isNotEmpty() && isSupported(variant)) {
                                add(variant)
                            }
                        }
                    }
                } else {
                    emptyList()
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
