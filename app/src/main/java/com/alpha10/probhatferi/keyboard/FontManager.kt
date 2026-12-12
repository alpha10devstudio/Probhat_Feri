package com.alpha10.probhatferi.keyboard

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.res.ResourcesCompat

enum class KeyFontRole {
    BENGALI,
    ENGLISH,
    ASCII_SYMBOL,
    UNICODE_SYMBOL,
    EMOJI
}

data class FontStatusReport(
    val englishLoaded: Boolean,
    val bengaliLoaded: Boolean,
    val symbols2Loaded: Boolean,
    val englishSampleSupported: Boolean,
    val bengaliSampleSupported: Boolean,
    val symbols2SampleSupported: Boolean
)

/**
 * Centralized font loader, glyph-coverage checker, and Typeface weight/fallback manager.
 * Expected lowercase resource names under res/font/:
 *  - inter_english.ttf
 *  - notosans_bengali.ttf
 *  - notosans_symbols2.ttf
 * Also checks assets/fonts/ as a secondary lookup location before falling back to system Typefaces.
 */
class FontManager(context: Context) {

    private val appContext = context.applicationContext

    private val englishBase: Typeface? = loadFont(
        resNames = listOf("inter_english"),
        assetNames = listOf("fonts/Inter_english.ttf", "fonts/inter_english.ttf")
    )
    private val bengaliBase: Typeface? = loadFont(
        resNames = listOf("notosans_bengali"),
        assetNames = listOf("fonts/notosans_bengali.ttf")
    )
    private val symbols2Base: Typeface? = loadFont(
        resNames = listOf("notosans_symbols2"),
        assetNames = listOf("fonts/notosans_symbols2.ttf")
    )

    private val paint = Paint()
    private val weightedCache = HashMap<Pair<Typeface, Int>, Typeface>()
    private val resolvedCache = HashMap<Triple<String, KeyFontRole, Int>, Typeface>()

    @Synchronized
    fun resolveTypeface(text: String, role: KeyFontRole, weight: Int): Typeface {
        val key = Triple(text, role, weight)
        resolvedCache[key]?.let { return it }
        val preferred = when (role) {
            KeyFontRole.BENGALI -> pickSupportingFont(
                text = text,
                candidates = listOfNotNull(bengaliBase, symbols2Base, englishBase)
            )
            KeyFontRole.ENGLISH -> pickSupportingFont(
                text = text,
                candidates = listOfNotNull(englishBase, symbols2Base)
            )
            KeyFontRole.ASCII_SYMBOL -> pickSupportingFont(
                text = text,
                candidates = listOfNotNull(englishBase, symbols2Base, bengaliBase)
            )
            KeyFontRole.UNICODE_SYMBOL -> pickSupportingFont(
                text = text,
                candidates = listOfNotNull(symbols2Base, bengaliBase, englishBase)
            )
            KeyFontRole.EMOJI -> Typeface.DEFAULT
        }
        val result = applyWeight(preferred ?: Typeface.DEFAULT, weight)
        if (resolvedCache.size > 1024) {
            resolvedCache.clear()
        }
        resolvedCache[key] = result
        return result
    }

    @Synchronized
    fun buildDiagnosticReport(): FontStatusReport {
        val enCheck = englishBase?.let { hasAllCodePoints(it, "A") } ?: false
        val bnCheck = bengaliBase?.let { hasAllCodePoints(it, "ক") } ?: false
        val symCheck = symbols2Base?.let { hasAllCodePoints(it, "₿") } ?: false
        return FontStatusReport(
            englishLoaded = englishBase != null,
            bengaliLoaded = bengaliBase != null,
            symbols2Loaded = symbols2Base != null,
            englishSampleSupported = enCheck,
            bengaliSampleSupported = bnCheck,
            symbols2SampleSupported = symCheck
        )
    }

    private fun pickSupportingFont(text: String, candidates: List<Typeface>): Typeface? {
        if (candidates.isEmpty()) return null
        if (text.isBlank()) return candidates.first()
        for (candidate in candidates) {
            if (hasAllCodePoints(candidate, text)) {
                return candidate
            }
        }
        return Typeface.DEFAULT
    }

    private fun hasAllCodePoints(typeface: Typeface, text: String): Boolean {
        // Dotted circle + Bengali combining mark is shaped at render time; check the mark itself.
        val cleaned = text.replace("\u25CC", "")
        if (cleaned.isEmpty()) return true
        paint.typeface = typeface
        var i = 0
        while (i < cleaned.length) {
            val cp = cleaned.codePointAt(i)
            val count = Character.charCount(cp)
            val type = Character.getType(cp)
            if (!Character.isWhitespace(cp) && type != Character.FORMAT.toInt()) {
                val single = String(Character.toChars(cp))
                if (!paint.hasGlyph(single)) {
                    return false
                }
            }
            i += count
        }
        return true
    }

    private fun applyWeight(base: Typeface, weight: Int): Typeface {
        val clamped = weight.coerceIn(300, 700)
        return weightedCache.getOrPut(base to clamped) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Typeface.create(base, clamped, false)
            } else {
                val style = if (clamped >= 600) Typeface.BOLD else Typeface.NORMAL
                Typeface.create(base, style)
            }
        }
    }

    private fun loadFont(resNames: List<String>, assetNames: List<String>): Typeface? {
        for (name in resNames) {
            val resId = appContext.resources.getIdentifier(name, "font", appContext.packageName)
            if (resId != 0) {
                val loaded = runCatching { ResourcesCompat.getFont(appContext, resId) }.getOrNull()
                if (loaded != null) return loaded
            }
        }
        for (assetPath in assetNames) {
            val loaded = runCatching { Typeface.createFromAsset(appContext.assets, assetPath) }.getOrNull()
            if (loaded != null) return loaded
        }
        return null
    }
}
