package com.alpha10.probhatferi.typing

import com.alpha10.probhatferi.data.KeyboardLanguage
import java.util.Locale

/**
 * Unified offline Word Suggestion, Next-Word Prediction, Personalized Ranking, and
 * Auto-Correct provider for PROBHAT FERI's Context Row.
 *
 * Works both with full sharded offline assets ([DictionaryRepository] + [PersonalizedMemoryStore])
 * on Android and with its lightweight pure-Kotlin fallback lists in JVM unit tests.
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
        return readWordBackward(str, str.length - 1, language)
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

        var sawSpace = false
        while (idx >= 0 && (str[idx] == ' ' || str[idx] == '\u00A0')) {
            sawSpace = true
            idx--
        }
        if (!sawSpace || idx < 0) return ""

        if (!isWordChar(str[idx], language)) return ""

        return readWordBackward(str, idx, language)
    }

    private fun readWordBackward(
        str: String,
        inclusiveEndIdx: Int,
        language: KeyboardLanguage
    ): String {
        if (inclusiveEndIdx < 0 || str.isEmpty()) return ""
        val sb = StringBuilder()
        var idx = inclusiveEndIdx.coerceAtMost(str.length - 1)
        while (idx >= 0) {
            val ch = str[idx]
            val accept = if (isWordChar(ch, language)) {
                true
            } else if (language == KeyboardLanguage.BENGALI && ch == '\u200D') {
                // Allow ZWJ (U+200D) only when preceded by a Bengali letter/mark (e.g. র + ্ + ZWJ + য),
                // preventing emoji ZWJ sequences from leaking into Bengali prefixes.
                idx > 0 && isBengaliLetterOrMark(str[idx - 1])
            } else {
                false
            }
            if (!accept) break
            sb.append(ch)
            idx--
        }
        return sb.reverse().toString()
    }

    private fun detectTrailingBoundaryPunctuation(textBeforeCursor: CharSequence?): Char? {
        if (textBeforeCursor.isNullOrEmpty()) return null
        val str = textBeforeCursor.toString()
        var idx = str.length - 1
        while (idx >= 0 && (str[idx] == ' ' || str[idx] == '\u00A0')) {
            idx--
        }
        return if (idx >= 0) str[idx] else null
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

        val seenKeys = HashSet<String>(limit * 3)
        val results = ArrayList<String>(limit)

        fun tryAdd(candidate: String): Boolean {
            if (results.size >= limit || candidate.isBlank()) return false
            val key = PersonalizedMemoryStore.canonicalKey(candidate, language)
            if (!seenKeys.add(key)) return false
            results.add(candidate)
            return true
        }

        if (prefix.isEmpty()) {
            val prevWord = extractPreviousWordBeforeActivePrefix(textBeforeCursor, language, "")

            if (prevWord.isNotEmpty()) {
                val normalizedPrev = if (language == KeyboardLanguage.BENGALI) {
                    DictionaryRepository.normalizeBanglaForDict(prevWord)
                } else {
                    prevWord
                }
                val nextCandidates = if (store != null) {
                    store.suggestNextWords(
                        prevWord = normalizedPrev,
                        language = language,
                        limit = limit,
                        includePersonalized = usePersonalized
                    )
                } else {
                    suggestBuiltInNextWordPriors(normalizedPrev, language, limit)
                }
                for (cand in nextCandidates) {
                    if (results.size >= limit) break
                    tryAdd(cand)
                }
            } else {
                // Punctuation-aware starters (after '?' or ',')
                val trailingPunct = detectTrailingBoundaryPunctuation(textBeforeCursor)
                val punctStarters = when (trailingPunct) {
                    '?' -> if (language == KeyboardLanguage.BENGALI) {
                        listOf("হ্যাঁ", "না", "আমি")
                    } else {
                        listOf("Yes", "No", "I")
                    }
                    ',' -> if (language == KeyboardLanguage.BENGALI) {
                        listOf("এবং", "কিন্তু", "তবে")
                    } else {
                        listOf("and", "but", "so")
                    }
                    else -> emptyList()
                }
                for (starter in punctStarters) {
                    if (results.size >= limit) break
                    tryAdd(starter)
                }
            }

            if (results.size < limit && usePersonalized && store != null) {
                val topUser = store.topWords(language, limit + 2)
                val prevKey = PersonalizedMemoryStore.canonicalKey(prevWord, language)
                for (w in topUser) {
                    if (results.size >= limit) break
                    if (PersonalizedMemoryStore.canonicalKey(w, language) != prevKey) {
                        tryAdd(w)
                    }
                }
            }

            val defaults = if (language == KeyboardLanguage.BENGALI) {
                listOf("আমি", "কেমন", "ধন্যবাদ")
            } else {
                listOf("I", "Hello", "Thanks")
            }
            val prevKey = PersonalizedMemoryStore.canonicalKey(prevWord, language)
            for (d in defaults) {
                if (results.size >= limit) break
                if (PersonalizedMemoryStore.canonicalKey(d, language) != prevKey) {
                    tryAdd(d)
                }
            }
            return results
        }

        val normalizedPrefix = if (language == KeyboardLanguage.BENGALI) {
            DictionaryRepository.normalizeBanglaForDict(prefix)
        } else {
            prefix
        }
        val prefixCanonicalKey = PersonalizedMemoryStore.canonicalKey(normalizedPrefix, language)

        // 1. Personalized prefix matches take highest priority when enabled & allowed
        if (usePersonalized && store != null) {
            for (w in store.suggestPrefix(normalizedPrefix, language, limit)) {
                if (results.size >= limit) break
                if (PersonalizedMemoryStore.canonicalKey(w, language) != prefixCanonicalKey) {
                    tryAdd(w)
                }
            }
        }

        // 2. Full offline sharded dictionary prefix matches (+ warmup active autocorrect shard)
        if (dict != null) {
            dict.warmUpShardAsync(
                wordOrPrefix = normalizedPrefix,
                language = language,
                warmAutocorrect = autoCorrectEnabled && allowAutoCorrect
            )
            if (results.size < limit) {
                for (w in dict.suggestPrefix(normalizedPrefix, language, limit - results.size + 3)) {
                    if (results.size >= limit) break
                    if (PersonalizedMemoryStore.canonicalKey(w, language) != prefixCanonicalKey) {
                        tryAdd(w)
                    }
                }
            }
        }

        // 3. Built-in fast fallback list (covers async shard warmup window & unit tests)
        if (results.size < limit) {
            for (w in suggestFromBuiltInList(normalizedPrefix, language)) {
                if (results.size >= limit) break
                if (PersonalizedMemoryStore.canonicalKey(w, language) != prefixCanonicalKey) {
                    tryAdd(w)
                }
            }
        }

        // 4. Auto-correct candidate hints inside suggestion bar when prefix has no full match set
        if (results.size < limit && autoCorrectEnabled && allowAutoCorrect && dict != null && normalizedPrefix.length >= 2) {
            val corrections = dict.findAutoCorrectionCandidates(
                word = normalizedPrefix,
                language = language,
                limit = limit - results.size,
                allowSlowFallback = false,
                isUserKnownWord = { cand ->
                    usePersonalized && (store?.isKnownUserWord(cand, language) == true)
                }
            )
            for (corr in corrections) {
                if (results.size >= limit) break
                tryAdd(corr)
            }
        }

        return results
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
            val normPrefix = DictionaryRepository.normalizeBanglaForDict(prefix)
            dictionary.filter { it.startsWith(normPrefix) && it != normPrefix }
        } else {
            val lower = prefix.lowercase(Locale.US)
            dictionary
                .filter { it.startsWith(lower) && it != lower }
                .map { DictionaryRepository.applyPrefixCaseStyle(it, prefix) }
        }
    }

    private fun isBengaliLetterOrMark(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0980..0x09FF &&
            code !in 0x09E6..0x09EF &&
            ch != '।' &&
            ch != '॥'
    }

    private fun isWordChar(ch: Char, language: KeyboardLanguage): Boolean {
        return when (language) {
            KeyboardLanguage.BENGALI -> isBengaliLetterOrMark(ch)
            KeyboardLanguage.ENGLISH -> ch in 'a'..'z' || ch in 'A'..'Z' || ch == '\''
        }
    }
}
