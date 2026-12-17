package com.alpha10.probhatferi.typing

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.layout.JsonMiniParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

data class NextWordEntry(
    val word: String,
    val count: Int
)

data class PersonalizedWordEntry(
    val word: String,
    val language: KeyboardLanguage,
    val frequency: Int,
    val lastUsedMs: Long,
    val nextWords: List<NextWordEntry> = emptyList()
)

/**
 * Pure-Kotlin in-memory & JSON-serializable store for user-learned unigrams and next-word bigrams.
 * Has zero Android framework dependencies so every learning, editing, deletion, reset, and
 * privacy rule can be verified directly in JVM unit tests.
 */
class PersonalizedMemoryStore(initialJson: String? = null) {

    private data class MutableWordStats(
        var word: String,
        var frequency: Int,
        var lastUsedMs: Long
    )

    private val unigramsByLang: Map<KeyboardLanguage, LinkedHashMap<String, MutableWordStats>> = mapOf(
        KeyboardLanguage.BENGALI to LinkedHashMap(),
        KeyboardLanguage.ENGLISH to LinkedHashMap()
    )

    // prevWordKey -> (nextWordKey -> Pair(displayNextWord, count))
    private val bigramsByLang: Map<KeyboardLanguage, LinkedHashMap<String, LinkedHashMap<String, Pair<String, Int>>>> =
        mapOf(
            KeyboardLanguage.BENGALI to LinkedHashMap(),
            KeyboardLanguage.ENGLISH to LinkedHashMap()
        )

    private val lock = Any()

    init {
        if (!initialJson.isNullOrBlank()) {
            loadFromJson(initialJson)
        }
    }

    fun recordCommittedWord(
        rawWord: String,
        rawPrevWord: String?,
        language: KeyboardLanguage,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val normalizedWord = normalizeForLearning(rawWord, language) ?: return false
        val key = canonicalKey(normalizedWord, language)
        synchronized(lock) {
            val unigrams = unigramsByLang.getValue(language)
            val existing = unigrams[key]
            if (existing != null) {
                existing.frequency = (existing.frequency + 1).coerceAtMost(MAX_FREQUENCY)
                existing.lastUsedMs = nowMs
                // Keep intentional casing if user repeatedly uses mixed/proper case
                if (language == KeyboardLanguage.ENGLISH && existing.word != normalizedWord && hasInternalOrProperCase(normalizedWord)) {
                    existing.word = normalizedWord
                }
            } else {
                unigrams[key] = MutableWordStats(
                    word = normalizedWord,
                    frequency = 1,
                    lastUsedMs = nowMs
                )
                pruneUnigramsIfNeeded(unigrams)
            }

            val prevNormalized = rawPrevWord?.let { normalizeForBigramContext(it, language) }
            if (prevNormalized != null) {
                val prevKey = canonicalKey(prevNormalized, language)
                if (prevKey != key) {
                    val bigrams = bigramsByLang.getValue(language)
                    val nextMap = bigrams.getOrPut(prevKey) { LinkedHashMap() }
                    val prevCount = nextMap[key]?.second ?: 0
                    val displayNext = unigrams[key]?.word ?: normalizedWord
                    nextMap[key] = displayNext to (prevCount + 1).coerceAtMost(MAX_FREQUENCY)
                    pruneBigramsIfNeeded(bigrams, nextMap)
                }
            }
        }
        return true
    }

    fun suggestPrefix(
        prefix: String,
        language: KeyboardLanguage,
        limit: Int
    ): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val prefixKey = canonicalKey(prefix, language)
        synchronized(lock) {
            val unigrams = unigramsByLang.getValue(language)
            if (unigrams.isEmpty()) return emptyList()
            val matches = unigrams.entries
                .asSequence()
                .filter { (k, stats) ->
                    k.startsWith(prefixKey) && k != prefixKey && stats.word != prefix
                }
                .sortedWith(
                    compareByDescending<Map.Entry<String, MutableWordStats>> { it.value.frequency }
                        .thenByDescending { it.value.lastUsedMs }
                )
                .take(limit)
                .map { entry ->
                    if (language == KeyboardLanguage.ENGLISH) {
                        DictionaryRepository.applyPrefixCaseStyle(entry.value.word, prefix)
                    } else {
                        entry.value.word
                    }
                }
                .toList()
            return matches
        }
    }

    fun topWords(language: KeyboardLanguage, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        synchronized(lock) {
            return unigramsByLang.getValue(language).values
                .sortedWith(
                    compareByDescending<MutableWordStats> { it.frequency }
                        .thenByDescending { it.lastUsedMs }
                )
                .take(limit)
                .map { it.word }
        }
    }

    fun isKnownUserWord(word: String, language: KeyboardLanguage): Boolean {
        if (word.isBlank()) return false
        val key = canonicalKey(word.trim(), language)
        synchronized(lock) {
            return unigramsByLang.getValue(language).containsKey(key)
        }
    }

    fun suggestNextWords(
        prevWord: String,
        language: KeyboardLanguage,
        limit: Int,
        includePersonalized: Boolean
    ): List<String> {
        if (limit <= 0 || prevWord.isBlank()) return emptyList()
        val prevKey = canonicalKey(prevWord.trim(), language)
        val result = LinkedHashSet<String>(limit * 2)

        if (includePersonalized) {
            synchronized(lock) {
                val learned = bigramsByLang.getValue(language)[prevKey]
                if (!learned.isNullOrEmpty()) {
                    learned.values
                        .sortedByDescending { it.second }
                        .forEach { (nextWord, _) ->
                            if (result.size < limit) {
                                result.add(formatNextWord(nextWord, language))
                            }
                        }
                }
            }
        }

        if (result.size < limit) {
            val priors = if (language == KeyboardLanguage.BENGALI) {
                NEXT_WORD_PRIORS_BN[prevKey]
            } else {
                NEXT_WORD_PRIORS_EN[prevKey]
            }
            priors?.forEach { cand ->
                if (result.size < limit) {
                    result.add(formatNextWord(cand, language))
                }
            }
        }

        return result.toList()
    }

    fun getEntriesSnapshot(languageFilter: KeyboardLanguage? = null): List<PersonalizedWordEntry> {
        synchronized(lock) {
            val langs = if (languageFilter != null) {
                listOf(languageFilter)
            } else {
                listOf(KeyboardLanguage.BENGALI, KeyboardLanguage.ENGLISH)
            }
            val list = ArrayList<PersonalizedWordEntry>()
            for (lang in langs) {
                val unigrams = unigramsByLang.getValue(lang)
                val bigrams = bigramsByLang.getValue(lang)
                for ((key, stats) in unigrams) {
                    val nextList = bigrams[key]?.values
                        ?.sortedByDescending { it.second }
                        ?.map { NextWordEntry(it.first, it.second) }
                        ?: emptyList()
                    list.add(
                        PersonalizedWordEntry(
                            word = stats.word,
                            language = lang,
                            frequency = stats.frequency,
                            lastUsedMs = stats.lastUsedMs,
                            nextWords = nextList
                        )
                    )
                }
            }
            return list.sortedWith(
                compareByDescending<PersonalizedWordEntry> { it.frequency }
                    .thenByDescending { it.lastUsedMs }
            )
        }
    }

    fun editWord(
        language: KeyboardLanguage,
        oldWord: String,
        newWordRaw: String,
        newNextWordsRaw: List<String>? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val trimmedNew = newWordRaw.trim()
        val validatedNew = normalizeForManualEdit(trimmedNew, language) ?: return false
        val oldKey = canonicalKey(oldWord.trim(), language)
        val newKey = canonicalKey(validatedNew, language)

        synchronized(lock) {
            val unigrams = unigramsByLang.getValue(language)
            val bigrams = bigramsByLang.getValue(language)
            val oldStats = unigrams.remove(oldKey) ?: return false

            val existingTarget = unigrams[newKey]
            val mergedFreq = ((existingTarget?.frequency ?: 0) + oldStats.frequency)
                .coerceIn(1, MAX_FREQUENCY)
            unigrams[newKey] = MutableWordStats(
                word = validatedNew,
                frequency = mergedFreq,
                lastUsedMs = nowMs
            )

            // Re-map bigram head if key changed
            val oldNextMap = bigrams.remove(oldKey)
            if (newNextWordsRaw != null) {
                val cleanedNext = LinkedHashMap<String, Pair<String, Int>>()
                for (rawNext in newNextWordsRaw) {
                    val nextValid = normalizeForManualEdit(rawNext.trim(), language) ?: continue
                    val nextKey = canonicalKey(nextValid, language)
                    if (nextKey == newKey) continue
                    val prevCount = oldNextMap?.get(nextKey)?.second ?: 1
                    cleanedNext[nextKey] = nextValid to prevCount.coerceAtLeast(1)
                }
                if (cleanedNext.isNotEmpty()) {
                    bigrams[newKey] = cleanedNext
                }
            } else if (oldNextMap != null) {
                val targetMap = bigrams.getOrPut(newKey) { LinkedHashMap() }
                for ((nk, pair) in oldNextMap) {
                    if (nk == newKey) continue
                    val prevCount = targetMap[nk]?.second ?: 0
                    targetMap[nk] = pair.first to (prevCount + pair.second).coerceAtMost(MAX_FREQUENCY)
                }
                if (targetMap.isEmpty()) bigrams.remove(newKey)
            }

            // Update any incoming bigram links pointing to oldKey -> newKey
            for ((head, nextMap) in bigrams) {
                val removed = nextMap.remove(oldKey)
                if (removed != null && head != newKey) {
                    val prevCount = nextMap[newKey]?.second ?: 0
                    nextMap[newKey] = validatedNew to (prevCount + removed.second).coerceAtMost(MAX_FREQUENCY)
                }
            }
        }
        return true
    }

    fun deleteWord(language: KeyboardLanguage, word: String): Boolean {
        val key = canonicalKey(word.trim(), language)
        synchronized(lock) {
            val unigrams = unigramsByLang.getValue(language)
            val bigrams = bigramsByLang.getValue(language)
            val removed = unigrams.remove(key) != null
            val removedHead = bigrams.remove(key) != null
            val iter = bigrams.entries.iterator()
            var removedTarget = false
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.value.remove(key) != null) {
                    removedTarget = true
                }
                if (entry.value.isEmpty()) {
                    iter.remove()
                }
            }
            return removed || removedHead || removedTarget
        }
    }

    fun deleteNextWordLink(
        language: KeyboardLanguage,
        prevWord: String,
        nextWord: String
    ): Boolean {
        val prevKey = canonicalKey(prevWord.trim(), language)
        val nextKey = canonicalKey(nextWord.trim(), language)
        synchronized(lock) {
            val bigrams = bigramsByLang.getValue(language)
            val nextMap = bigrams[prevKey] ?: return false
            val removed = nextMap.remove(nextKey) != null
            if (nextMap.isEmpty()) {
                bigrams.remove(prevKey)
            }
            return removed
        }
    }

    fun resetAll() {
        synchronized(lock) {
            unigramsByLang.values.forEach { it.clear() }
            bigramsByLang.values.forEach { it.clear() }
        }
    }

    fun toJsonString(): String {
        synchronized(lock) {
            val sb = StringBuilder(2048)
            sb.append("{\"v\":1")
            for ((lang, jsonKey) in listOf(KeyboardLanguage.BENGALI to "bn", KeyboardLanguage.ENGLISH to "en")) {
                sb.append(",\"").append(jsonKey).append("\":{\"u\":[")
                val uList = unigramsByLang.getValue(lang).values.toList()
                uList.forEachIndexed { idx, u ->
                    if (idx > 0) sb.append(',')
                    sb.append("{\"w\":\"").append(escapeJson(u.word)).append("\"")
                    sb.append(",\"f\":").append(u.frequency)
                    sb.append(",\"t\":").append(u.lastUsedMs).append('}')
                }
                sb.append("],\"b\":{")
                val bEntries = bigramsByLang.getValue(lang).entries.toList()
                bEntries.forEachIndexed { bIdx, (head, nextMap) ->
                    if (bIdx > 0) sb.append(',')
                    sb.append('"').append(escapeJson(head)).append("\":[")
                    val nList = nextMap.values.toList()
                    nList.forEachIndexed { nIdx, (nw, cnt) ->
                        if (nIdx > 0) sb.append(',')
                        sb.append("{\"w\":\"").append(escapeJson(nw)).append("\",\"c\":").append(cnt).append('}')
                    }
                    sb.append(']')
                }
                sb.append("}}")
            }
            sb.append('}')
            return sb.toString()
        }
    }

    fun loadFromJson(rawJson: String) {
        val root = runCatching { JsonMiniParser.parseObject(rawJson) }.getOrNull() ?: return
        synchronized(lock) {
            resetAll()
            for ((lang, jsonKey) in listOf(KeyboardLanguage.BENGALI to "bn", KeyboardLanguage.ENGLISH to "en")) {
                val langObj = root[jsonKey] as? Map<*, *> ?: continue
                val unigrams = unigramsByLang.getValue(lang)
                val uArr = langObj["u"] as? List<*>
                uArr?.forEach { item ->
                    val obj = item as? Map<*, *> ?: return@forEach
                    val w = (obj["w"] as? String)?.takeIf { it.isNotBlank() } ?: return@forEach
                    val freq = (obj["f"] as? Number)?.toInt()?.coerceIn(1, MAX_FREQUENCY) ?: 1
                    val ts = (obj["t"] as? Number)?.toLong() ?: 0L
                    val key = canonicalKey(w, lang)
                    unigrams[key] = MutableWordStats(w, freq, ts)
                }

                val bigrams = bigramsByLang.getValue(lang)
                val bObj = langObj["b"] as? Map<*, *>
                bObj?.forEach { (headAny, listAny) ->
                    val head = (headAny as? String)?.takeIf { it.isNotBlank() } ?: return@forEach
                    val arr = listAny as? List<*> ?: return@forEach
                    val map = LinkedHashMap<String, Pair<String, Int>>()
                    arr.forEach { entryAny ->
                        val entry = entryAny as? Map<*, *> ?: return@forEach
                        val nw = (entry["w"] as? String)?.takeIf { it.isNotBlank() } ?: return@forEach
                        val cnt = (entry["c"] as? Number)?.toInt()?.coerceIn(1, MAX_FREQUENCY) ?: 1
                        map[canonicalKey(nw, lang)] = nw to cnt
                    }
                    if (map.isNotEmpty()) {
                        bigrams[canonicalKey(head, lang)] = map
                    }
                }
            }
        }
    }

    private fun pruneUnigramsIfNeeded(unigrams: LinkedHashMap<String, MutableWordStats>) {
        if (unigrams.size <= MAX_UNIGRAMS_PER_LANG) return
        val toRemove = unigrams.entries
            .sortedWith(
                compareBy<Map.Entry<String, MutableWordStats>> { it.value.frequency }
                    .thenBy { it.value.lastUsedMs }
            )
            .take(unigrams.size - MAX_UNIGRAMS_PER_LANG)
            .map { it.key }
        toRemove.forEach { unigrams.remove(it) }
    }

    private fun pruneBigramsIfNeeded(
        bigrams: LinkedHashMap<String, LinkedHashMap<String, Pair<String, Int>>>,
        currentNextMap: LinkedHashMap<String, Pair<String, Int>>
    ) {
        if (currentNextMap.size > MAX_NEXT_WORDS_PER_HEAD) {
            val dropKeys = currentNextMap.entries
                .sortedBy { it.value.second }
                .take(currentNextMap.size - MAX_NEXT_WORDS_PER_HEAD)
                .map { it.key }
            dropKeys.forEach { currentNextMap.remove(it) }
        }
        if (bigrams.size > MAX_BIGRAM_HEADS_PER_LANG) {
            val dropHeads = bigrams.entries
                .sortedBy { entry -> entry.value.values.maxOfOrNull { it.second } ?: 0 }
                .take(bigrams.size - MAX_BIGRAM_HEADS_PER_LANG)
                .map { it.key }
            dropHeads.forEach { bigrams.remove(it) }
        }
    }

    companion object {
        private const val MAX_UNIGRAMS_PER_LANG = 800
        private const val MAX_BIGRAM_HEADS_PER_LANG = 600
        private const val MAX_NEXT_WORDS_PER_HEAD = 8
        private const val MAX_FREQUENCY = 100_000

        fun canonicalKey(word: String, language: KeyboardLanguage): String {
            return if (language == KeyboardLanguage.ENGLISH) {
                word.lowercase(Locale.US)
            } else {
                DictionaryRepository.normalizeBanglaForDict(word)
            }
        }

        private fun hasInternalOrProperCase(word: String): Boolean {
            for (i in 1 until word.length) {
                if (word[i] in 'A'..'Z') return true
            }
            return false
        }

        private fun formatNextWord(word: String, language: KeyboardLanguage): String {
            if (language == KeyboardLanguage.ENGLISH && word == "i") {
                return "I"
            }
            return word
        }

        /**
         * Strict sanitizer that prevents OTPs, PINs, card numbers, emails, URLs,
         * passwords, and gibberish symbols from ever entering personalized history.
         */
        fun isSafeLearnableWord(raw: String, language: KeyboardLanguage): Boolean {
            val word = raw.trim()
            if (word.length < 2 || word.length > 40) return false
            return isSafeWordShape(word, language, minLength = 2)
        }

        fun normalizeForLearning(raw: String, language: KeyboardLanguage): String? {
            val word = raw.trim()
            if (!isSafeLearnableWord(word, language)) return null
            if (language == KeyboardLanguage.ENGLISH) {
                // Keep intentional camelCase/mixed-case (e.g. iPhone) or single-uppercase words lowercase
                return if (hasInternalOrProperCase(word)) word else word.lowercase(Locale.US)
            }
            return DictionaryRepository.normalizeBanglaForDict(word)
        }

        fun normalizeForBigramContext(raw: String, language: KeyboardLanguage): String? {
            val word = raw.trim()
            if (!isSafeWordShape(word, language, minLength = 1)) return null
            return if (language == KeyboardLanguage.ENGLISH) {
                word.lowercase(Locale.US)
            } else {
                DictionaryRepository.normalizeBanglaForDict(word)
            }
        }

        private fun normalizeForManualEdit(raw: String, language: KeyboardLanguage): String? {
            val word = raw.trim()
            if (!isSafeWordShape(word, language, minLength = 1)) return null
            return word
        }

        private fun isSafeWordShape(word: String, language: KeyboardLanguage, minLength: Int): Boolean {
            if (word.length < minLength || word.length > 40) return false
            for (ch in word) {
                if (ch in '0'..'9' || ch in '\u09E6'..'\u09EF') return false
                if (ch == '@' || ch == '/' || ch == '\\' || ch == ':' || ch == '.' ||
                    ch == '_' || ch == '#' || ch == '=' || ch == '?' || ch == '&' || ch == '%'
                ) {
                    return false
                }
            }
            return if (language == KeyboardLanguage.BENGALI) {
                if (word.startsWith('\u200D') || word.endsWith('\u200D')) return false
                var bengaliCount = 0
                var prevWasZwj = false
                for (ch in word) {
                    if (ch == '\u200D') {
                        if (prevWasZwj) return false
                        prevWasZwj = true
                    } else {
                        val code = ch.code
                        val isBn = code in 0x0980..0x09FF &&
                            code !in 0x09E6..0x09EF &&
                            ch != '।' && ch != '॥'
                        if (!isBn) return false
                        bengaliCount++
                        prevWasZwj = false
                    }
                }
                bengaliCount >= minLength
            } else {
                if (word.startsWith('\'') || word.endsWith('\'')) return false
                var letterCount = 0
                for (ch in word) {
                    if (ch in 'a'..'z' || ch in 'A'..'Z') {
                        letterCount++
                    } else if (ch != '\'') {
                        return false
                    }
                }
                letterCount >= minLength
            }
        }

        private fun escapeJson(value: String): String {
            val sb = StringBuilder(value.length + 4)
            for (ch in value) {
                when (ch) {
                    '\\' -> sb.append("\\\\")
                    '"' -> sb.append("\\\"")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        val NEXT_WORD_PRIORS_BN: Map<String, List<String>> = mapOf(
            "আমি" to listOf("ভালো", "জানি", "এখন", "করছি", "তোমাকে"),
            "আমরা" to listOf("সবাই", "এখন", "ভালো", "একসাথে", "কাজ"),
            "আমার" to listOf("মনে", "নাম", "কথা", "কাছে", "বাড়ি"),
            "আমাদের" to listOf("দেশ", "কাজ", "সাথে", "সবার", "সময়"),
            "আপনি" to listOf("কেমন", "কোথায়", "কখন", "ভালো", "কি"),
            "আপনার" to listOf("নাম", "সাথে", "কথা", "কাজ", "সময়"),
            "আপনারা" to listOf("সবাই", "কেমন", "এখন", "কখন"),
            "তুমি" to listOf("কেমন", "কোথায়", "কি", "আমার", "এখন"),
            "তোমার" to listOf("নাম", "কথা", "সাথে", "খবর", "বাড়ি"),
            "তোমরা" to listOf("সবাই", "কেমন", "কোথায়", "কখন"),
            "তিনি" to listOf("বলেন", "একজন", "বলেছেন", "এখন"),
            "তারা" to listOf("সবাই", "এখন", "বলেছেন", "কাজ"),
            "তাদের" to listOf("সাথে", "কথা", "নাম", "কাছে"),
            "কেমন" to listOf("আছো", "আছেন", "লাগছে", "হলো"),
            "কোথায়" to listOf("যাচ্ছো", "আছো", "আছেন", "যাচ্ছেন"),
            "কখন" to listOf("আসবে", "যাবে", "হবে", "শুরু"),
            "কেন" to listOf("এমন", "হলো", "জানি", "বললে"),
            "কীভাবে" to listOf("করতে", "হবে", "যাবো", "লিখতে"),
            "ভালো" to listOf("আছি", "আছেন", "লাগছে", "হবে", "কথা"),
            "খারাপ" to listOf("লাগছে", "অবস্থা", "না", "খবর"),
            "ধন্যবাদ" to listOf("ভাই", "আপনাকে", "জানাই", "বন্ধু"),
            "অনেক" to listOf("ধন্যবাদ", "ভালো", "সুন্দর", "সময়", "কাজ"),
            "খুব" to listOf("ভালো", "সুন্দর", "দ্রুত", "সহজ", "কম"),
            "শুভ" to listOf("সকাল", "রাত্রি", "সন্ধ্যা", "জন্মদিন"),
            "বাংলা" to listOf("ভাষা", "কিবোর্ড", "লেখা", "দেশ"),
            "বাংলাদেশ" to listOf("আমাদের", "একটি", "ক্রিকেট", "সরকার"),
            "কি" to listOf("খবর", "করছো", "হয়েছে", "অবস্থা"),
            "কী" to listOf("খবর", "করছো", "হয়েছে", "অবস্থা"),
            "এখন" to listOf("কোথায়", "কাজ", "থেকে", "সময়"),
            "এখানে" to listOf("আসো", "আছে", "থেকে", "সবাই"),
            "ওখানে" to listOf("কেউ", "আছে", "যাও", "থেকে"),
            "আজ" to listOf("অনেক", "সকাল", "রাতে", "একটি"),
            "আজকে" to listOf("সকালে", "রাতে", "অনেক", "কাজ"),
            "কাল" to listOf("সকালে", "আসবো", "দেখা", "কথা"),
            "আগামীকাল" to listOf("সকালে", "দেখা", "আসবো", "কাজ"),
            "গতকাল" to listOf("রাতে", "সকালে", "দেখা", "কথা"),
            "কোনো" to listOf("সমস্যা", "কথা", "বিষয়", "উপায়"),
            "একটা" to listOf("কথা", "কাজ", "ভালো", "নতুন"),
            "একটি" to listOf("নতুন", "সুন্দর", "ভালো", "কথা"),
            "একটু" to listOf("অপেক্ষা", "পরে", "সময়", "সাহায্য"),
            "দয়া" to listOf("করে", "দেখবেন", "জানাবেন"),
            "অনুগ্রহ" to listOf("করে", "পূর্বক", "দেখবেন"),
            "কাজ" to listOf("করছি", "শেষ", "হয়েছে", "করতে"),
            "কথা" to listOf("বলছি", "বলেছেন", "হবে", "আছে"),
            "সমস্যা" to listOf("নেই", "হয়েছে", "সমাধান", "আছে"),
            "সময়" to listOf("হলে", "মতো", "আছে", "নাই"),
            "মনে" to listOf("হয়", "আছে", "পড়ে", "করি"),
            "হ্যাঁ" to listOf("আমি", "ঠিক", "অবশ্যই", "ভালো"),
            "না" to listOf("ভাই", "আমি", "এখন", "থাক"),
            "সব" to listOf("ঠিক", "ভালো", "সময়", "কিছু"),
            "সবাই" to listOf("ভালো", "কেমন", "মিলে", "এখন"),
            "দেখা" to listOf("হবে", "যাবে", "করবো", "যাক"),
            "প্লিজ" to listOf("একটু", "বলো", "দেখো", "সাহায্য"),
            "আসসালামু" to listOf("আলাইকুম"),
            "ওয়ালাইকুম" to listOf("আসসালাম"),
            "স্বাগতম" to listOf("জানাই", "বন্ধু", "সবাইকে"),
            "বই" to listOf("পড়ছি", "কিনতে", "নিয়ে", "আছে"),
            "টাকা" to listOf("লাগবে", "দিয়ে", "পাঠিয়ে", "আছে"),
            "বাড়ি" to listOf("যাচ্ছি", "থেকে", "আসবো", "কাছে"),
            "অফিস" to listOf("থেকে", "যাচ্ছি", "কাজ", "ছুটি"),
            "স্কুল" to listOf("থেকে", "যাচ্ছি", "বন্ধ", "খোলা"),
            "করে" to listOf("দাও", "দিন", "নিতে", "দেখো"),
            "জন্য" to listOf("অনেক", "ধন্যবাদ", "অপেক্ষা", "প্রস্তুত"),
            "থেকে" to listOf("এসেছি", "বের", "শুরু", "অনেক"),
            "সাথে" to listOf("কথা", "আছে", "দেখা", "থাকো"),
            "নিয়ে" to listOf("আসো", "চিন্তা", "কথা", "যাও"),
            "দিয়ে" to listOf("দাও", "দিন", "কাজ", "শুরু"),
            "পাঠিয়ে" to listOf("দাও", "দিন", "দিয়েছি"),
            "জানাবেন" to listOf("দয়া", "অনুগ্রহ", "প্লিজ"),
            "ঠিক" to listOf("আছে", "বলেছো", "সময়ে", "হবে"),
            "সকাল" to listOf("থেকে", "বেলা", "হয়েছে"),
            "রাত" to listOf("হয়ে", "বেশি", "পর্যন্ত"),
            "প্রভাত" to listOf("ফেরী", "সকাল", "আলো")
        )

        val NEXT_WORD_PRIORS_EN: Map<String, List<String>> = mapOf(
            "i" to listOf("am", "have", "think", "will", "want"),
            "you" to listOf("are", "can", "have", "know", "want"),
            "we" to listOf("are", "can", "have", "will", "need"),
            "they" to listOf("are", "were", "have", "will"),
            "he" to listOf("is", "was", "will", "has"),
            "she" to listOf("is", "was", "will", "has"),
            "it" to listOf("is", "was", "will", "works"),
            "this" to listOf("is", "will", "was", "one"),
            "that" to listOf("is", "was", "would", "looks"),
            "there" to listOf("is", "are", "was", "will"),
            "here" to listOf("is", "are", "you", "to"),
            "my" to listOf("name", "friend", "phone", "work", "home"),
            "your" to listOf("name", "message", "time", "help", "work"),
            "our" to listOf("team", "work", "project", "country", "app"),
            "how" to listOf("are", "is", "to", "do", "about"),
            "what" to listOf("is", "are", "do", "about", "a"),
            "where" to listOf("are", "is", "do", "did"),
            "when" to listOf("will", "are", "did", "is"),
            "why" to listOf("did", "is", "are", "not"),
            "who" to listOf("is", "are", "will", "did"),
            "good" to listOf("morning", "night", "evening", "luck", "idea"),
            "happy" to listOf("birthday", "to", "new", "day"),
            "thank" to listOf("you", "god", "everyone"),
            "thanks" to listOf("for", "a", "so", "again"),
            "please" to listOf("let", "send", "check", "help", "wait"),
            "sorry" to listOf("for", "to", "i", "about"),
            "see" to listOf("you", "the", "what", "if"),
            "talk" to listOf("to", "later", "soon", "about"),
            "call" to listOf("me", "you", "later", "back"),
            "send" to listOf("me", "it", "the", "a"),
            "check" to listOf("the", "this", "it", "your"),
            "have" to listOf("a", "to", "you", "been"),
            "has" to listOf("been", "a", "to", "the"),
            "had" to listOf("a", "to", "been", "the"),
            "can" to listOf("you", "i", "we", "be"),
            "could" to listOf("you", "i", "we", "be"),
            "would" to listOf("you", "be", "like", "love"),
            "should" to listOf("be", "i", "we", "have"),
            "will" to listOf("be", "do", "send", "check"),
            "want" to listOf("to", "a", "you", "the"),
            "need" to listOf("to", "a", "help", "some"),
            "like" to listOf("to", "this", "it", "that"),
            "going" to listOf("to", "home", "out", "now"),
            "looking" to listOf("for", "at", "good", "forward"),
            "waiting" to listOf("for", "to", "here"),
            "working" to listOf("on", "with", "now", "well"),
            "on" to listOf("the", "my", "your", "time"),
            "in" to listOf("the", "a", "my", "this"),
            "at" to listOf("the", "home", "work", "least"),
            "of" to listOf("the", "this", "my", "course"),
            "with" to listOf("you", "me", "the", "my"),
            "from" to listOf("the", "my", "here", "home"),
            "about" to listOf("the", "it", "this", "you"),
            "for" to listOf("the", "you", "your", "this"),
            "to" to listOf("be", "the", "do", "see", "get"),
            "is" to listOf("the", "a", "it", "not", "this"),
            "are" to listOf("you", "we", "they", "the"),
            "was" to listOf("a", "the", "not", "very"),
            "were" to listOf("you", "they", "not", "the"),
            "do" to listOf("you", "not", "this", "it"),
            "did" to listOf("you", "not", "it", "this"),
            "does" to listOf("it", "not", "this", "anyone"),
            "don't" to listOf("know", "worry", "think", "want"),
            "didn't" to listOf("know", "see", "get", "have"),
            "can't" to listOf("wait", "find", "do", "believe"),
            "let" to listOf("me", "us", "know"),
            "let's" to listOf("go", "see", "do", "check"),
            "i'm" to listOf("good", "fine", "sorry", "ready", "here"),
            "it's" to listOf("okay", "good", "not", "a", "fine"),
            "that's" to listOf("great", "good", "true", "fine"),
            "all" to listOf("the", "good", "right", "set"),
            "very" to listOf("good", "nice", "well", "much"),
            "so" to listOf("much", "good", "many", "sorry"),
            "no" to listOf("problem", "worries", "way", "thanks"),
            "yes" to listOf("i", "sure", "of", "please"),
            "hello" to listOf("everyone", "there", "friend", "how"),
            "hi" to listOf("there", "everyone", "friend", "how"),
            "welcome" to listOf("to", "back", "home")
        )
    }
}

private val Context.personalizedDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "probhat_feri_personalized"
)

class PersonalizedSuggestionRepository private constructor(private val context: Context) {

    private object Keys {
        val STORE_JSON = stringPreferencesKey("personalized_store_json")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val store: PersonalizedMemoryStore = PersonalizedMemoryStore()

    @Volatile
    private var hydratedFromDisk = false

    val entriesFlow: Flow<List<PersonalizedWordEntry>> = context.personalizedDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            val raw = prefs[Keys.STORE_JSON]
            if (!hydratedFromDisk && !raw.isNullOrBlank()) {
                store.loadFromJson(raw)
                hydratedFromDisk = true
            } else if (!hydratedFromDisk) {
                hydratedFromDisk = true
            }
            store.getEntriesSnapshot()
        }

    init {
        scope.launch {
            ensureLoaded()
        }
    }

    suspend fun ensureLoaded() {
        if (hydratedFromDisk) return
        val prefs = runCatching { context.personalizedDataStore.data.first() }.getOrNull()
        val raw = prefs?.get(Keys.STORE_JSON)
        if (!hydratedFromDisk && !raw.isNullOrBlank()) {
            store.loadFromJson(raw)
        }
        hydratedFromDisk = true
    }

    fun recordCommittedWordAsync(
        word: String,
        prevWord: String?,
        language: KeyboardLanguage
    ) {
        if (!PersonalizedMemoryStore.isSafeLearnableWord(word, language)) return
        val changed = store.recordCommittedWord(word, prevWord, language)
        if (changed) {
            persistAsync()
        }
    }

    suspend fun editWord(
        language: KeyboardLanguage,
        oldWord: String,
        newWord: String,
        nextWords: List<String>? = null
    ): Boolean {
        ensureLoaded()
        val ok = store.editWord(language, oldWord, newWord, nextWords)
        if (ok) {
            persistNow()
        }
        return ok
    }

    suspend fun deleteWord(language: KeyboardLanguage, word: String): Boolean {
        ensureLoaded()
        val ok = store.deleteWord(language, word)
        if (ok) {
            persistNow()
        }
        return ok
    }

    suspend fun deleteNextWordLink(
        language: KeyboardLanguage,
        prevWord: String,
        nextWord: String
    ): Boolean {
        ensureLoaded()
        val ok = store.deleteNextWordLink(language, prevWord, nextWord)
        if (ok) {
            persistNow()
        }
        return ok
    }

    suspend fun resetAll() {
        store.resetAll()
        hydratedFromDisk = true
        persistNow()
    }

    private fun persistAsync() {
        val snapshot = store.toJsonString()
        scope.launch {
            runCatching {
                context.personalizedDataStore.edit { prefs ->
                    prefs[Keys.STORE_JSON] = snapshot
                }
            }
        }
    }

    private suspend fun persistNow() {
        val snapshot = store.toJsonString()
        runCatching {
            context.personalizedDataStore.edit { prefs ->
                prefs[Keys.STORE_JSON] = snapshot
            }
        }
    }

    companion object {
        @Volatile
        private var instance: PersonalizedSuggestionRepository? = null

        fun getInstance(context: Context): PersonalizedSuggestionRepository {
            return instance ?: synchronized(this) {
                instance ?: PersonalizedSuggestionRepository(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
