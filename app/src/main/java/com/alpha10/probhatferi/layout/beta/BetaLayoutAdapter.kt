package com.alpha10.probhatferi.layout.beta

import android.view.KeyEvent
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout

/**
 * Pure adapter helpers for converting between Android physical key codes,
 * display labels, preview rows, and Beta precomposed nukta suggestion text.
 */
object BetaLayoutAdapter {

    private const val NUKTA = '\u09BC'
    private const val CONSONANT_DDA = '\u09A1'      // ড
    private const val CONSONANT_DDHA = '\u09A2'     // ঢ
    private const val CONSONANT_YA = '\u09AF'       // য
    private const val PRECOMPOSED_RRA = '\u09DC'    // ড়
    private const val PRECOMPOSED_RHA = '\u09DD'    // ঢ়
    private const val PRECOMPOSED_YYA = '\u09DF'    // য়

    fun codeNameForPhysicalKeyCode(keyCode: Int): String? {
        return when (keyCode) {
            KeyEvent.KEYCODE_Q -> "KeyQ"
            KeyEvent.KEYCODE_W -> "KeyW"
            KeyEvent.KEYCODE_E -> "KeyE"
            KeyEvent.KEYCODE_R -> "KeyR"
            KeyEvent.KEYCODE_T -> "KeyT"
            KeyEvent.KEYCODE_Y -> "KeyY"
            KeyEvent.KEYCODE_U -> "KeyU"
            KeyEvent.KEYCODE_I -> "KeyI"
            KeyEvent.KEYCODE_O -> "KeyO"
            KeyEvent.KEYCODE_P -> "KeyP"
            KeyEvent.KEYCODE_A -> "KeyA"
            KeyEvent.KEYCODE_S -> "KeyS"
            KeyEvent.KEYCODE_D -> "KeyD"
            KeyEvent.KEYCODE_F -> "KeyF"
            KeyEvent.KEYCODE_G -> "KeyG"
            KeyEvent.KEYCODE_H -> "KeyH"
            KeyEvent.KEYCODE_J -> "KeyJ"
            KeyEvent.KEYCODE_K -> "KeyK"
            KeyEvent.KEYCODE_L -> "KeyL"
            KeyEvent.KEYCODE_Z -> "KeyZ"
            KeyEvent.KEYCODE_X -> "KeyX"
            KeyEvent.KEYCODE_C -> "KeyC"
            KeyEvent.KEYCODE_V -> "KeyV"
            KeyEvent.KEYCODE_B -> "KeyB"
            KeyEvent.KEYCODE_N -> "KeyN"
            KeyEvent.KEYCODE_M -> "KeyM"
            else -> null
        }
    }

    fun digitForPhysicalKeyCode(definition: LayoutDefinition, keyCode: Int): String? {
        if (keyCode !in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) return null
        val idx = if (keyCode == KeyEvent.KEYCODE_0) 9 else keyCode - KeyEvent.KEYCODE_1
        return definition.bengaliDigits.getOrNull(idx)
    }

    fun displayLabel(char: String): String {
        return ProbhatBanglaLayout.displayLabel(char)
    }

    /**
     * Converts decomposed nukta sequences returned by the offline dictionary
     * (ড+়, ঢ+়, য+়) back to Beta's precomposed Unicode code points
     * (ড় U+09DC, ঢ় U+09DD, য় U+09DF) strictly for suggestion display & commit
     * when Beta Layout is active.
     */
    fun toPrecomposedNukta(text: String): String {
        if (text.length < 2 || !text.contains(NUKTA)) return text
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (i + 1 < text.length && text[i + 1] == NUKTA) {
                val precomposed = when (ch) {
                    CONSONANT_DDA -> PRECOMPOSED_RRA
                    CONSONANT_DDHA -> PRECOMPOSED_RHA
                    CONSONANT_YA -> PRECOMPOSED_YYA
                    else -> null
                }
                if (precomposed != null) {
                    sb.append(precomposed)
                    i += 2
                    continue
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    /**
     * Builds display rows (label to shift-hint pairs) for the Home Screen mini keyboard preview.
     */
    fun buildPreviewRows(definition: LayoutDefinition): List<List<Pair<String, String>>> {
        return definition.rows.take(2).map { rowCodes ->
            rowCodes.mapNotNull { code ->
                val mapping = definition.keys[code] ?: return@mapNotNull null
                displayLabel(mapping.base) to displayLabel(mapping.shift)
            }
        }
    }
}
