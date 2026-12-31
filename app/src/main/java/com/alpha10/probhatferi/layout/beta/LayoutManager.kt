package com.alpha10.probhatferi.layout.beta

import android.content.Context
import com.alpha10.probhatferi.data.KeyboardLanguage

/**
 * Represents a selectable active keyboard state inside the 3-layout spacebar cycle:
 * Original Bengali (প্রভাতফেরী), Beta Bengali (নবপল্লব), and English.
 */
data class ActiveKeyboardMode(
    val language: KeyboardLanguage,
    val banglaLayoutId: BanglaLayoutId
)

/**
 * Single central router selecting between [OriginalLayout] (default) and
 * experimental [BetaLayout]. Never throws and cleanly falls back to
 * [OriginalLayout] if Beta assets are missing or invalid.
 */
object LayoutManager {

    fun ensureLoaded(context: Context) {
        runCatching { BetaLayout.getOrLoad(context) }
    }

    fun getLayout(layoutId: BanglaLayoutId, context: Context? = null): LayoutDefinition {
        return when (layoutId) {
            BanglaLayoutId.ORIGINAL -> OriginalLayout.definition
            BanglaLayoutId.BETA_DRAFT_6 -> runCatching {
                BetaLayout.getOrLoad(context)
            }.getOrElse {
                BetaLayout.buildFallback()
            }
        }
    }

    fun getMapping(
        layoutId: BanglaLayoutId,
        code: String,
        context: Context? = null
    ): LayoutMapping? {
        return getLayout(layoutId, context).keys[code]
    }

    fun resolveKeyByCode(
        layoutId: BanglaLayoutId,
        code: String,
        shifted: Boolean,
        context: Context? = null
    ): String? {
        val mapping = getMapping(layoutId, code, context) ?: return null
        return if (shifted) mapping.shift else mapping.base
    }

    fun resolvePhysicalKey(
        layoutId: BanglaLayoutId,
        keyCode: Int,
        shifted: Boolean,
        context: Context? = null
    ): String? {
        val layout = getLayout(layoutId, context)
        if (!shifted) {
            BetaLayoutAdapter.digitForPhysicalKeyCode(layout, keyCode)?.let { return it }
        }
        val codeName = BetaLayoutAdapter.codeNameForPhysicalKeyCode(keyCode) ?: return null
        val mapping = layout.keys[codeName] ?: return null
        return if (shifted) mapping.shift else mapping.base
    }

    /**
     * Normalizes dictionary suggestion strings strictly when Beta Layout is active
     * so tapped suggestions match Beta's precomposed nukta code points (U+09DC/09DD/09DF).
     * Does not affect Original Layout or Auto-Correct.
     */
    fun normalizeSuggestionOutput(layoutId: BanglaLayoutId, word: String): String {
        return if (layoutId == BanglaLayoutId.BETA_DRAFT_6) {
            BetaLayoutAdapter.toPrecomposedNukta(word)
        } else {
            word
        }
    }

    /**
     * Cycles across all three layouts (প্রভাতফেরী, নবপল্লব, English) on spacebar horizontal swipe.
     * Visiting English preserves [currentBanglaLayout] until the user lands on a Bengali layout.
     */
    fun nextKeyboardMode(
        currentLanguage: KeyboardLanguage,
        currentBanglaLayout: BanglaLayoutId,
        direction: Int,
        englishFirst: Boolean = false
    ): ActiveKeyboardMode {
        val cycle = if (englishFirst) {
            listOf(
                ActiveKeyboardMode(KeyboardLanguage.ENGLISH, currentBanglaLayout),
                ActiveKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.ORIGINAL),
                ActiveKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.BETA_DRAFT_6)
            )
        } else {
            listOf(
                ActiveKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.ORIGINAL),
                ActiveKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.BETA_DRAFT_6),
                ActiveKeyboardMode(KeyboardLanguage.ENGLISH, currentBanglaLayout)
            )
        }
        val currentIndex = if (currentLanguage == KeyboardLanguage.ENGLISH) {
            cycle.indexOfFirst { it.language == KeyboardLanguage.ENGLISH }
        } else {
            cycle.indexOfFirst {
                it.language == KeyboardLanguage.BENGALI && it.banglaLayoutId == currentBanglaLayout
            }
        }.coerceAtLeast(0)
        val step = if (direction >= 0) 1 else -1
        val nextIndex = (currentIndex + step + cycle.size) % cycle.size
        return cycle[nextIndex]
    }

    fun displayLabel(char: String): String = BetaLayoutAdapter.displayLabel(char)

    fun isBetaFallbackActive(): Boolean {
        return BetaLayout.getCachedOrNull()?.isFallback == true
    }

    internal fun resetForTest() {
        BetaLayout.resetCacheForTest()
    }
}
