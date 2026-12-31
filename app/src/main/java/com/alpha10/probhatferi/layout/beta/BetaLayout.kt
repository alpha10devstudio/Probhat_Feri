package com.alpha10.probhatferi.layout.beta

import android.content.Context
import android.util.Log
import com.alpha10.probhatferi.layout.JsonMiniParser
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout

/**
 * Safe loader, validator, and in-memory cache for the experimental
 * ProbhatFeri draft 6 Beta layout JSON.
 *
 * Preserves precomposed nukta code points verbatim:
 *  - normal.t = য় (U+09DF)
 *  - shift.e  = ড় (U+09DC)
 *  - shift.t  = ঢ় (U+09DD)
 *
 * If the asset is missing, unreadable, malformed, or incomplete, callers
 * cleanly receive a fallback [LayoutDefinition] pointing to [OriginalLayout].
 */
object BetaLayout {

    private const val TAG = "BetaLayout"
    const val ASSET_PATH = "layouts/probhatferi_beta_draft6.json"
    const val DEFAULT_DISPLAY_NAME = "ProbhatFeri draft 6"

    private val REQUIRED_KEY_IDS: List<String> = ('a'..'z').map { it.toString() }

    @Volatile
    private var cachedDefinition: LayoutDefinition? = null

    fun getOrLoad(context: Context?): LayoutDefinition {
        cachedDefinition?.let { return it }
        if (context == null) {
            return buildFallback()
        }
        synchronized(this) {
            cachedDefinition?.let { return it }
            val loaded = loadFromAssets(context)
            cachedDefinition = loaded
            return loaded
        }
    }

    fun getCachedOrNull(): LayoutDefinition? = cachedDefinition

    fun loadFromAssets(context: Context): LayoutDefinition {
        val rawJson = runCatching {
            context.applicationContext.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to read Beta layout asset '$ASSET_PATH'; falling back to Original", err)
        }.getOrNull() ?: return buildFallback()

        return parseAndValidate(rawJson) ?: run {
            Log.w(TAG, "Beta layout JSON validation failed; falling back to Original")
            buildFallback()
        }
    }

    /**
     * Pure-Kotlin JSON parser and validator usable from both Android runtime and JVM unit tests.
     * Returns null on any syntax or structural error so callers can safely fall back.
     */
    fun parseAndValidate(jsonText: String): LayoutDefinition? {
        if (jsonText.isBlank()) return null
        val root = runCatching { JsonMiniParser.parseObject(jsonText) }.getOrNull() ?: return null
        val name = (root["name"] as? String)?.trim().takeUnless { it.isNullOrEmpty() }
            ?: DEFAULT_DISPLAY_NAME
        val normalMap = root["normal"] as? Map<*, *> ?: return null
        val shiftMap = root["shift"] as? Map<*, *> ?: return null

        val resolvedKeys = LinkedHashMap<String, LayoutMapping>(REQUIRED_KEY_IDS.size)
        for (id in REQUIRED_KEY_IDS) {
            val baseVal = normalMap[id] as? String
            val shiftVal = shiftMap[id] as? String
            if (baseVal.isNullOrEmpty() || shiftVal.isNullOrEmpty()) {
                return null
            }
            val code = "Key${id.uppercase()}"
            resolvedKeys[code] = LayoutMapping(
                code = code,
                id = id,
                base = baseVal,
                shift = shiftVal,
                longPress = emptyList(),
                note = null
            )
        }

        // Ensure every row key in ProbhatBanglaLayout.ALL_ROWS exists in the validated map.
        val allRowCodes = ProbhatBanglaLayout.ALL_ROWS.flatten()
        if (!allRowCodes.all { resolvedKeys.containsKey(it) }) {
            return null
        }

        // Diagnostic check: ensure Beta layout retains precomposed nukta code points when present.
        val tBase = resolvedKeys["KeyT"]?.base
        val eShift = resolvedKeys["KeyE"]?.shift
        val tShift = resolvedKeys["KeyT"]?.shift
        if (tBase != "\u09DF" || eShift != "\u09DC" || tShift != "\u09DD") {
            runCatching {
                Log.w(
                    TAG,
                    "Unexpected nukta code points in Beta layout JSON (t=$tBase, shift.e=$eShift, shift.t=$tShift)"
                )
            }
        }

        return LayoutDefinition(
            id = BanglaLayoutId.BETA_DRAFT_6,
            displayName = name,
            rows = ProbhatBanglaLayout.ALL_ROWS,
            keys = resolvedKeys,
            bengaliDigits = ProbhatBanglaLayout.BENGALI_DIGITS,
            isFallback = false
        )
    }

    internal fun buildFallback(): LayoutDefinition {
        return OriginalLayout.definition.copy(isFallback = true)
    }

    internal fun setCachedForTest(definition: LayoutDefinition?) {
        cachedDefinition = definition
    }

    internal fun resetCacheForTest() {
        cachedDefinition = null
    }
}
