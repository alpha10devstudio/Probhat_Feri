package com.alpha10.probhatferi.typing

import com.alpha10.probhatferi.data.KeyboardLanguage
import java.util.Locale

/**
 * Unified offline Word Suggestion, Next-Word Prediction, Personalized Ranking, and
 * Auto-Correct provider for PROBHAT FERI's Context Row.
 *
 * Works both with full offline assets ([DictionaryRepository] + [PersonalizedMemoryStore]) on
 * Android and with its lightweight pure-Kotlin fallback lists in JVM unit tests.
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

    @Volatile
    private var dictionaryRepository: DictionaryRepository? = null

    @Volatile
    private var personalizedStore: PersonalizedMemoryStore? = null

    fun attachRepositories(
        dictionary: DictionaryRepository?,
        personalized: PersonalizedMemoryStore?
    ) {
        dictionaryRepository = dictionary
        personalizedStore = personalized
    }

    fun extractActivePrefix(textBeforeCursor: CharSequence?, language: KeyboardLanguage): String {
        if (textBeforeCursor.isNullOrEmpty()) return ""
        val str = textBeforeCursor.toString()
        val sb = StringBuilder()
        var idx = str.length - 1
        while (idx >= 0) {
            val ch = str[idx]
            if (!isWordChar(ch, language)) break
            sb.append(ch)
            idx--
        }
        return sb.reverse().toString()
    }

    /**
     * Extracts the completed word immediately preceding the current prefix (or preceding
     * trailing spaces when [activePrefix] is empty). Returns empty if preceded by sentence
     * punctuation or start-of-input so next-word prediction only triggers on real word context.
     */
    fun extractPreviousWordBeforeActivePrefix(
        textBeforeCursor: CharSequence?,
        language: KeyboardLanguage,
        activePrefix: String = extractActivePrefix(textBeforeCursor, language)
    ): String {
        if (textBeforeCursor.isNullOrEmpty()) return ""
        val str = textBeforeCursor.toString()
        var idx = str.length - activePrefix.length - 1
        if (idx < 0) return ""

        // Must have at least one whitespace separator before activePrefix (or at cursor end)
        var sawSpace = false
        while (idx >= 0 && (str[idx] == ' ' || str[idx] == '\u00A0')) {
            sawSpace = true
            idx--
        }
        if (!sawSpace || idx < 0) return ""

        // Sentence boundary punctuation resets next-word context cleanly
        if (!isWordChar(str[idx], language)) return ""

        val sb = StringBuilder()
        while (idx >= 0 && isWordChar(str[idx], language)) {
            sb.append(str[idx])
            idx--
        }
        return sb.reverse().toString()
    }

    fun suggest(
        textBeforeCursor: CharSequence?,
        language: KeyboardLanguage,
        limit: Int = 3
    ): List<String> {
        return suggestContextual(
            textBeforeCursor = textBeforeCursor,
            language = language,
            limit = limit,
            personalizedEnabled = true,
            autoCorrectEnabled = true,
            allowPersonalized = true,
            allowAutoCorrect = true
        )
    }

    fun suggestContextual(
        textBeforeCursor: CharSequence?,
        language: KeyboardLanguage,
        limit: Int = 3,
        personalizedEnabled: Boolean = true,
        autoCorrectEnabled: Boolean = true,
        allowPersonalized: Boolean = true,
        allowAutoCorrect: Boolean = true
    ): List<String> {
        if (limit <= 0) return emptyList()
        val prefix = extractActivePrefix(textBeforeCursor, language)
        val usePersonalized = personalizedEnabled && allowPersonalized
        val store = personalizedStore
        val dict = dictionaryRepository

        if (prefix.isEmpty()) {
            val result = LinkedHashSet<String>(limit * 2)
            val prevWord = extractPreviousWordBeforeActivePrefix(textBeforeCursor, language, "")

            if (prevWord.isNotEmpty()) {
                val nextCandidates = if (store != null) {
                    store.suggestNextWords(
                        prevWord = prevWord,
                        language = language,
                        limit = limit,
                        includePersonalized = usePersonalized
                    )
                } else {
                    suggestBuiltInNextWordPriors(prevWord, language, limit)
                }
                for (cand in nextCandidates) {
                    if (result.size >= limit) break
                    result.add(cand)
                }
            }

            if (result.size < limit && usePersonalized && store != null) {
                val topUser = store.topWords(language, limit)
                for (w in topUser) {
                    if (result.size >= limit) break
                    if (!w.equals(prevWord, ignoreCase = language == KeyboardLanguage.ENGLISH)) {
                        result.add(w)
                    }
                }
            }

            val defaults = if (language == KeyboardLanguage.BENGALI) {
                listOf("আমি", "কেমন", "ধন্যবাদ")
            } else {
                listOf("I", "Hello", "Thanks")
            }
            for (d in defaults) {
                if (result.size >= limit) break
                if (!d.equals(prevWord, ignoreCase = language == KeyboardLanguage.ENGLISH)) {
                    result.add(d)
                }
            }
            return result.take(limit)
        }

        val combined = LinkedHashSet<String>(limit * 2)

        // 1. Personalized prefix matches take highest priority when enabled & allowed
        if (usePersonalized && store != null) {
            for (w in store.suggestPrefix(prefix, language, limit)) {
                if (combined.size >= limit) break
                combined.add(w)
            }
        }

        // 2. Full offline sharded / JSON dictionary prefix matches
        if (combined.size < limit && dict != null) {
            for (w in dict.suggestPrefix(prefix, language, limit - combined.size + 2)) {
                if (combined.size >= limit) break
                if (w != prefix) combined.add(w)
            }
        }

        // 3. Built-in fast fallback list (also covers async shard warmup window & unit tests)
        if (combined.size < limit) {
            val fallbackMatches = suggestFromBuiltInList(prefix, language)
            for (w in fallbackMatches) {
                if (combined.size >= limit) break
                combined.add(w)
            }
        }

        // 4. Auto-correct candidate hints inside suggestion bar when prefix has no full match set
        if (combined.size < limit && autoCorrectEnabled && allowAutoCorrect && dict != null) {
            val corrections = dict.findAutoCorrectionCandidates(
                word = prefix,
                language = language,
                limit = limit - combined.size,
                isUserKnownWord = { cand ->
                    usePersonalized && (store?.isKnownUserWord(cand, language) == true)
                }
            )
            for (corr in corrections) {
                if (combined.size >= limit) break
                combined.add(corr)
            }
        }

        return combined.take(limit)
    }

    fun findAutoCorrectionForBoundary(
        word: String,
        language: KeyboardLanguage,
        personalizedEnabled: Boolean,
        allowPersonalized: Boolean,
        autoCorrectEnabled: Boolean,
        allowAutoCorrect: Boolean
    ): String? {
        if (!autoCorrectEnabled || !allowAutoCorrect) return null
        val dict = dictionaryRepository ?: return null
        val store = personalizedStore
        val usePersonalized = personalizedEnabled && allowPersonalized
        return dict.findAutoCorrection(
            word = word,
            language = language,
            isUserKnownWord = { cand ->
                usePersonalized && (store?.isKnownUserWord(cand, language) == true)
            }
        )
    }

    private fun suggestBuiltInNextWordPriors(
        prevWord: String,
        language: KeyboardLanguage,
        limit: Int
    ): List<String> {
        val key = PersonalizedMemoryStore.canonicalKey(prevWord, language)
        val priors = if (language == KeyboardLanguage.BENGALI) {
            PersonalizedMemoryStore.NEXT_WORD_PRIORS_BN[key]
        } else {
            PersonalizedMemoryStore.NEXT_WORD_PRIORS_EN[key]
        }
        return priors?.take(limit).orEmpty()
    }

    private fun suggestFromBuiltInList(prefix: String, language: KeyboardLanguage): List<String> {
        val dictionary = if (language == KeyboardLanguage.BENGALI) BENGALI_WORDS else ENGLISH_WORDS
        return if (language == KeyboardLanguage.BENGALI) {
            dictionary.filter { it.startsWith(prefix) && it != prefix }
        } else {
            val lower = prefix.lowercase(Locale.US)
            dictionary
                .filter { it.startsWith(lower) && it != lower }
                .map { DictionaryRepository.applyPrefixCaseStyle(it, prefix) }
        }
    }

    private fun isWordChar(ch: Char, language: KeyboardLanguage): Boolean {
        return when (language) {
            KeyboardLanguage.BENGALI -> {
                val code = ch.code
                code in 0x0980..0x09FF &&
                    code !in 0x09E6..0x09EF &&
                    ch != '।' &&
                    ch != '॥'
            }
            KeyboardLanguage.ENGLISH -> ch in 'a'..'z' || ch in 'A'..'Z' || ch == '\''
        }
    }
}
