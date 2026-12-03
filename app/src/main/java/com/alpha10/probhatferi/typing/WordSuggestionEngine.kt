package com.alpha10.probhatferi.typing

import com.alpha10.probhatferi.data.KeyboardLanguage

/**
 * Lightweight, 100% offline prefix suggestion provider for the Context Row (up to 3 suggestions).
 */
object WordSuggestionEngine {

    private val BENGALI_WORDS: List<String> = listOf(
        "আমি", "আমরা", "আমার", "আমাদের", "আপনি", "আপনার", "আপনারা",
        "তুমি", "তোমার", "তোমরা", "তিনি", "তাঁর", "তারা", "তাদের",
        "এটা", "এটি", "এই", "একটি", "একটু", "এখন", "এখানে", "এবং", "অথবা",
        "বাংলা", "বাংলাদেশ", "প্রভাত", "ফেরী", "ভালো", "ভালোবাসা", "ধন্যবাদ", "স্বাগতম",
        "কেমন", "কোথায়", "কখন", "কেন", "কীভাবে", "কিন্তু", "কারণ", "কাজ", "কথা",
        "করতে", "করছি", "করব", "করেছে", "হবে", "হয়েছে", "হয়", "হলো",
        "আছে", "আছি", "আছেন", "নাই", "নেই", "নয়", "যাবে", "যাচ্ছি", "যদি",
        "সময়", "সবাই", "সবকিছু", "সুন্দর", "সকাল", "সন্ধ্যা", "রাত", "দিন",
        "মনে", "মানুষ", "মতো", "মধ্যে", "জন্য", "জানি", "জানা", "জীবন",
        "থেকে", "থাকবে", "দেখা", "দেখতে", "দিয়ে", "দিতে", "নতুন", "নাম",
        "পারে", "পারি", "পাবেন", "পাওয়া", "প্রয়োজন", "প্রতিদিন", "পৃথিবী",
        "বই", "বলে", "বলেন", "বলা", "বড়", "বাড়ি", "বন্ধু", "বিষয়",
        "মন", "মা", "বাবা", "ভাই", "বোন", "দেশ", "ভাষা", "শব্দ", "লেখা",
        "ঠিক", "ঠিকানা", "তৈরি", "তথ্য", "খবর", "খুব", "খাবার", "চাই", "চলো",
        "শুভ", "সাহায্য", "সমস্যা", "সমাধান", "সহজ", "হ্যাঁ", "না"
    )

    private val ENGLISH_WORDS: List<String> = listOf(
        "the", "that", "this", "there", "their", "they", "them", "then", "than",
        "and", "are", "about", "after", "again", "all", "also", "always", "another",
        "because", "before", "being", "between", "both", "but", "best", "better",
        "can", "could", "come", "create", "check", "change", "clear", "copy",
        "do", "does", "done", "down", "day", "data", "design", "default",
        "every", "email", "english", "example", "each", "easy",
        "for", "from", "first", "find", "follow", "friend", "good", "great",
        "have", "has", "had", "hello", "help", "here", "home", "how",
        "is", "it", "in", "into", "if", "important", "just", "know", "keyboard",
        "like", "look", "learn", "language", "make", "more", "most", "much", "message",
        "new", "now", "need", "next", "never", "name", "not", "note",
        "of", "on", "or", "one", "only", "other", "our", "out", "over",
        "people", "please", "phone", "place", "plan", "project", "probhat",
        "really", "right", "read", "ready", "return",
        "see", "send", "set", "settings", "should", "show", "some", "start", "sure",
        "take", "tell", "thank", "thanks", "time", "today", "together", "tomorrow", "type",
        "update", "use", "using", "very", "want", "was", "way", "we", "well", "welcome",
        "what", "when", "where", "which", "who", "why", "will", "with", "work", "world", "write",
        "yes", "you", "your"
    )

    fun extractActivePrefix(textBeforeCursor: CharSequence?, language: KeyboardLanguage): String {
        if (textBeforeCursor.isNullOrEmpty()) return ""
        val str = textBeforeCursor.toString()
        val sb = StringBuilder()
        var idx = str.length - 1
        while (idx >= 0) {
            val ch = str[idx]
            val valid = when (language) {
                KeyboardLanguage.BENGALI -> ch.code in 0x0980..0x09FF
                KeyboardLanguage.ENGLISH -> ch in 'a'..'z' || ch in 'A'..'Z' || ch == '\''
            }
            if (!valid) break
            sb.append(ch)
            idx--
        }
        return sb.reverse().toString()
    }

    fun suggest(
        textBeforeCursor: CharSequence?,
        language: KeyboardLanguage,
        limit: Int = 3
    ): List<String> {
        val prefix = extractActivePrefix(textBeforeCursor, language)
        val dictionary = if (language == KeyboardLanguage.BENGALI) BENGALI_WORDS else ENGLISH_WORDS

        if (prefix.isEmpty()) {
            return if (language == KeyboardLanguage.BENGALI) {
                listOf("আমি", "কেমন", "ধন্যবাদ").take(limit)
            } else {
                listOf("I", "Hello", "Thanks").take(limit)
            }
        }

        val matches = if (language == KeyboardLanguage.BENGALI) {
            dictionary.filter { it.startsWith(prefix) && it != prefix }
        } else {
            val lower = prefix.lowercase()
            val startsUppercase = prefix.firstOrNull()?.isUpperCase() == true
            dictionary
                .filter { it.startsWith(lower) && it != lower }
                .map { word ->
                    if (startsUppercase) word.replaceFirstChar { it.uppercase() } else word
                }
        }

        return matches.distinct().take(limit)
    }
}
