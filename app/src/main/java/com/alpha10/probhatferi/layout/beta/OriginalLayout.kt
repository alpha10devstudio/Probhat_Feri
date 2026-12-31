package com.alpha10.probhatferi.layout.beta

import com.alpha10.probhatferi.layout.ProbhatBanglaLayout

/**
 * Read-only adapter wrapping the untouched [ProbhatBanglaLayout].
 */
object OriginalLayout {

    val definition: LayoutDefinition by lazy {
        val mapped = ProbhatBanglaLayout.KEYS.mapValues { (code, key) ->
            LayoutMapping(
                code = code,
                id = key.id,
                base = key.base,
                shift = key.shift,
                longPress = key.longPress,
                note = key.note
            )
        }
        LayoutDefinition(
            id = BanglaLayoutId.ORIGINAL,
            displayName = "Original Layout",
            rows = ProbhatBanglaLayout.ALL_ROWS,
            keys = mapped,
            bengaliDigits = ProbhatBanglaLayout.BENGALI_DIGITS,
            isFallback = false
        )
    }
}
