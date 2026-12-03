package com.alpha10.probhatferi.layout

object EnglishLayout {

    val DIGITS_NORMAL: List<String> = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    val DIGITS_SHIFT: List<String> = listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")")

    val LONG_PRESS_VARIANTS: Map<String, List<String>> = mapOf(
        "a" to listOf("à", "á", "â", "ä"),
        "e" to listOf("è", "é", "ê"),
        "i" to listOf("ì", "í"),
        "o" to listOf("ò", "ó", "ô"),
        "u" to listOf("ù", "ú", "û"),
        "c" to listOf("ç"),
        "n" to listOf("ñ")
    )

    fun baseLetterForCode(code: String): String {
        return code.removePrefix("Key").lowercase()
    }
}
