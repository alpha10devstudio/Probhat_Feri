package com.alpha10.probhatferi.layout.beta

import android.content.Context
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.layout.shadhin.CustomBanglaLayout
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaRepository

/**
 * Represents a selectable active keyboard state inside the spacebar swipe cycle:
 * Original Bengali (প্রভাতফেরী), Beta Bengali (নবপল্লব), any saved স্বাধীন বাংলা
 * custom layouts, and English.
 */
data class ActiveKeyboardMode(
    val language: KeyboardLanguage,
    val banglaLayoutId: BanglaLayoutId,
    val customLayoutId: String? = null
)

/**
 * Single central router selecting between [OriginalLayout] (default),
 * experimental [BetaLayout], and user-defined [CustomBanglaLayout]s (স্বাধীন বাংলা).
 * Never throws and cleanly falls back to [OriginalLayout] if an asset or custom layout is missing.
 */
object LayoutManager {

    fun ensureLoaded(context: Context) {
        runCatching { BetaLayout.getOrLoad(context) }
        runCatching { ShadhinBanglaRepository.ensureLoaded(context) }
    }

    fun getLayout(
        layoutId: BanglaLayoutId,
        context: Context? = null,
        customLayoutId: String? = null
    ): LayoutDefinition {
        return when (layoutId) {
            BanglaLayoutId.ORIGINAL -> OriginalLayout.definition
            BanglaLayoutId.BETA_DRAFT_6 -> runCatching {
                BetaLayout.getOrLoad(context)
            }.getOrElse {
                BetaLayout.buildFallback()
            }
            BanglaLayoutId.CUSTOM -> {
                if (context != null) {
                    runCatching { ShadhinBanglaRepository.ensureLoaded(context) }
                }
                val custom = ShadhinBanglaRepository.getById(customLayoutId)
                if (custom != null && custom.isValid()) {
                    custom.toLayoutDefinition()
                } else {
                    OriginalLayout.definition.copy(isFallback = true)
                }
            }
        }
    }

    fun getMapping(
        layoutId: BanglaLayoutId,
        code: String,
        context: Context? = null,
        customLayoutId: String? = null
    ): LayoutMapping? {
        return getLayout(layoutId, context, customLayoutId).keys[code]
    }

    fun resolveKeyByCode(
        layoutId: BanglaLayoutId,
        code: String,
        shifted: Boolean,
        context: Context? = null,
        customLayoutId: String? = null
    ): String? {
        val mapping = getMapping(layoutId, code, context, customLayoutId) ?: return null
        return if (shifted) mapping.shift else mapping.base
    }

    fun resolvePhysicalKey(
        layoutId: BanglaLayoutId,
        keyCode: Int,
        shifted: Boolean,
        context: Context? = null,
        customLayoutId: String? = null
    ): String? {
        val layout = getLayout(layoutId, context, customLayoutId)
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
     * Does not affect Original Layout, স্বাধীন বাংলা, or Auto-Correct.
     */
    fun normalizeSuggestionOutput(layoutId: BanglaLayoutId, word: String): String {
        return if (layoutId == BanglaLayoutId.BETA_DRAFT_6) {
            BetaLayoutAdapter.toPrecomposedNukta(word)
        } else {
            word
        }
    }

    /**
     * Cycles across প্রভাতফেরী, নবপল্লব, any saved স্বাধীন বাংলা custom layouts, and English
     * on spacebar horizontal swipe. Visiting English preserves both [currentBanglaLayout]
     * and [currentCustomLayoutId] until the user lands on a Bengali layout.
     */
    fun nextKeyboardMode(
        currentLanguage: KeyboardLanguage,
        currentBanglaLayout: BanglaLayoutId,
        direction: Int,
        englishFirst: Boolean = false,
        currentCustomLayoutId: String? = null,
        customLayouts: List<CustomBanglaLayout> = emptyList()
    ): ActiveKeyboardMode {
        val englishEntry = ActiveKeyboardMode(
            language = KeyboardLanguage.ENGLISH,
            banglaLayoutId = currentBanglaLayout,
            customLayoutId = currentCustomLayoutId
        )
        val banglaEntries = buildList {
            add(ActiveKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.ORIGINAL, null))
            add(ActiveKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.BETA_DRAFT_6, null))
            customLayouts.forEach { custom ->
                add(ActiveKeyboardMode(KeyboardLanguage.BENGALI, BanglaLayoutId.CUSTOM, custom.id))
            }
        }
        val cycle = if (englishFirst) {
            listOf(englishEntry) + banglaEntries
        } else {
            banglaEntries + listOf(englishEntry)
        }
        val currentIndex = if (currentLanguage == KeyboardLanguage.ENGLISH) {
            cycle.indexOfFirst { it.language == KeyboardLanguage.ENGLISH }
        } else if (currentBanglaLayout == BanglaLayoutId.CUSTOM) {
            cycle.indexOfFirst {
                it.language == KeyboardLanguage.BENGALI &&
                    it.banglaLayoutId == BanglaLayoutId.CUSTOM &&
                    it.customLayoutId == currentCustomLayoutId
            }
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
