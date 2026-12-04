package com.alpha10.probhatferi.layout

import com.alpha10.probhatferi.data.BanglaKeyMapping

/**
 * PROBHAT FERI independent Bengali keyboard layout and key mapping definitions.
 * Keys marked verified = false are flagged for ongoing review.
 */
object ProbhatBanglaLayout {

    const val DOTTED_CIRCLE = "\u25CC"
    const val HASANTA = "\u09CD"
    const val DANDA = "।"

    val BENGALI_DIGITS: List<String> = listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")

    val ROW_1_CODES: List<String> = listOf(
        "KeyQ", "KeyW", "KeyE", "KeyR", "KeyT", "KeyY", "KeyU", "KeyI", "KeyO", "KeyP"
    )
    val ROW_2_CODES: List<String> = listOf(
        "KeyA", "KeyS", "KeyD", "KeyF", "KeyG", "KeyH", "KeyJ", "KeyK", "KeyL"
    )
    val ROW_3_CODES: List<String> = listOf(
        "KeyZ", "KeyX", "KeyC", "KeyV", "KeyB", "KeyN", "KeyM"
    )

    val ALL_ROWS: List<List<String>> = listOf(ROW_1_CODES, ROW_2_CODES, ROW_3_CODES)

    val SPECIAL_MODS: Map<String, BanglaKeyMapping> = mapOf(
        "KeyZ" to BanglaKeyMapping(
            code = "KeyZ",
            id = "z",
            base = "ঁ",
            shift = "ঃ",
            verified = true,
            note = "ঁ (Base) / ঃ (Shift+Z)"
        ),
        "KeyA" to BanglaKeyMapping(
            code = "KeyA",
            id = "a",
            base = "ৃ",
            shift = "ৎ",
            verified = true,
            note = "ৃ (Base) / ৎ standalone U+09CE (Shift+A)"
        ),
        "KeyG" to BanglaKeyMapping(
            code = "KeyG",
            id = "g",
            base = "্",
            shift = "।",
            verified = true,
            note = "্ (Base) / Danda । (Shift+G)"
        ),
        "KeyK" to BanglaKeyMapping(
            code = "KeyK",
            id = "k",
            base = "ত",
            shift = "থ",
            verified = true,
            note = "ত / Shift+থ"
        )
    )

    val KEYS: Map<String, BanglaKeyMapping> = mapOf(
        "KeyQ" to BanglaKeyMapping("KeyQ", "q", "ঙ", "ং", verified = false),
        "KeyW" to BanglaKeyMapping("KeyW", "w", "য", "য়", verified = false),
        "KeyE" to BanglaKeyMapping("KeyE", "e", "ড", "ঢ"),
        "KeyR" to BanglaKeyMapping("KeyR", "r", "প", "ফ"),
        "KeyT" to BanglaKeyMapping("KeyT", "t", "ট", "ঠ"),
        "KeyY" to BanglaKeyMapping("KeyY", "y", "চ", "ছ"),
        "KeyU" to BanglaKeyMapping("KeyU", "u", "জ", "ঝ", longPress = listOf("জ্ঞ")),
        "KeyI" to BanglaKeyMapping("KeyI", "i", "হ", "ঞ"),
        "KeyO" to BanglaKeyMapping("KeyO", "o", "গ", "ঘ"),
        "KeyP" to BanglaKeyMapping("KeyP", "p", "ড়", "ঢ়", verified = false),

        "KeyA" to SPECIAL_MODS.getValue("KeyA"),
        "KeyS" to BanglaKeyMapping("KeyS", "s", "ু", "ূ"),
        "KeyD" to BanglaKeyMapping("KeyD", "d", "ি", "ী"),
        "KeyF" to BanglaKeyMapping(
            code = "KeyF",
            id = "f",
            base = "া",
            shift = "অ",
            verified = false,
            longPress = listOf("আ", "ই", "ঈ", "উ", "ঊ", "ঋ", "এ", "ঐ", "ও", "ঔ")
        ),
        "KeyG" to SPECIAL_MODS.getValue("KeyG"),
        "KeyH" to BanglaKeyMapping("KeyH", "h", "ব", "ভ"),
        "KeyJ" to BanglaKeyMapping("KeyJ", "j", "ক", "খ", longPress = listOf("ক্ষ")),
        "KeyK" to SPECIAL_MODS.getValue("KeyK"),
        "KeyL" to BanglaKeyMapping("KeyL", "l", "দ", "ধ"),

        "KeyZ" to SPECIAL_MODS.getValue("KeyZ"),
        "KeyX" to BanglaKeyMapping("KeyX", "x", "\u09CB", "\u09CC", verified = true, note = "ো (Base) / ৌ (Shift+X)"),
        "KeyC" to BanglaKeyMapping("KeyC", "c", "ে", "ৈ"),
        "KeyV" to BanglaKeyMapping("KeyV", "v", "র", "ল"),
        "KeyB" to BanglaKeyMapping("KeyB", "b", "ন", "ণ"),
        "KeyN" to BanglaKeyMapping("KeyN", "n", "স", "ষ"),
        "KeyM" to BanglaKeyMapping("KeyM", "m", "ম", "শ")
    )

    val UNVERIFIED_ITEMS: List<String> = listOf(
        "KeyQ shift: ং (needs review)",
        "KeyW shift: য় (needs review)",
        "KeyP base/shift: ড় / ঢ় (needs review)",
        "KeyF shift: অ (needs review)",
        "Bangla Number-row Shift layer: unmapped",
        "Physical keyboard Bangla punctuation keys ([ ] \\ ' ; , . /): unmapped"
    )

    fun isCombiningMark(char: String): Boolean {
        if (char.isEmpty()) return false
        val code = char.codePointAt(0)
        return code in 0x0981..0x0983 ||
            code == 0x09BC ||
            code in 0x09BE..0x09CD ||
            code == 0x09D7
    }

    fun displayLabel(char: String): String {
        return if (isCombiningMark(char)) DOTTED_CIRCLE + char else char
    }

    fun pairedOppositeDigit(digit: String): String? {
        val bnIndex = BENGALI_DIGITS.indexOf(digit)
        if (bnIndex >= 0) return EnglishLayout.DIGITS_NORMAL[bnIndex]
        val enIndex = EnglishLayout.DIGITS_NORMAL.indexOf(digit)
        if (enIndex >= 0) return BENGALI_DIGITS[enIndex]
        return null
    }
}
