package com.alpha10.probhatferi.typing

import android.content.Context
import com.alpha10.probhatferi.data.KeyboardLanguage
import java.io.InputStream
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thread-safe, zero-lag offline dictionary & SymSpell auto-correct engine for PROBHAT FERI.
 *
 * - Bangla: Lazy per-first-character Unicode shard loading from
 *   `probhatferi_dict/bangla/out/<HEX>.json` backed by a bounded LRU cache (8 shards max),
 *   plus lazy loading of `probhatferi_dict/bangla/out/autocorrect.json` when auto-correct is ON.
 * - English: Streams `probhatferi_dict/english/out/en_dict.json` once on a background thread
 *   and skips the autocorrect section unless auto-correct is enabled.
 */
class DictionaryRepository(
    private val openStream: (assetPath: String) -> InputStream?,
    private val asyncExecutor: ExecutorService? = defaultExecutor(),
    private val onAsyncUpdate: (() -> Unit)? = null
) {

    data class DictionaryShard(
        val exact: Map<String, Int>,
        val prefix: Map<String, List<String>>
    )

    private val banglaIndexLoaded = AtomicBoolean(false)
    @Volatile
    private var banglaAvailableHexFiles: Set<String> = emptySet()

    private val banglaShardLru: MutableMap<String, DictionaryShard> = Collections.synchronizedMap(
        object : LinkedHashMap<String, DictionaryShard>(12, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DictionaryShard>?): Boolean {
                return size > MAX_CACHED_BANGLA_SHARDS
            }
        }
    )
    private val banglaShardInFlight = ConcurrentHashMap.newKeySet<String>()
    private val banglaMissingShards = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var banglaAutocorrectLoaded = false
    private val banglaAutocorrectInFlight = AtomicBoolean(false)
    @Volatile
    private var banglaAutocorrect: Map<String, List<String>> = emptyMap()

    @Volatile
    private var englishShard: DictionaryShard? = null
    @Volatile
    private var englishAutocorrectLoaded = false
    @Volatile
    private var englishAutocorrect: Map<String, List<String>> = emptyMap()
    private val englishLoadInFlight = AtomicBoolean(false)
    private val englishAutocorrectInFlight = AtomicBoolean(false)

    fun preloadBaseAsync(autoCorrectEnabled: Boolean) {
        ensureBanglaIndexAsync()
        ensureEnglishLoadedAsync(needAutocorrect = autoCorrectEnabled)
        if (autoCorrectEnabled) {
            ensureBanglaAutocorrectAsync()
        }
    }

    /**
     * Synchronous load helper intended for unit tests or controlled initialization.
     */
    fun loadEnglishBlocking(includeAutocorrect: Boolean = true): Boolean {
        return loadEnglishInternal(includeAutocorrect)
    }

    fun loadBanglaShardBlocking(hexId: String): Boolean {
        return loadBanglaShardInternal(hexId.uppercase(Locale.US))
    }

    fun loadBanglaAutocorrectBlocking(): Boolean {
        return loadBanglaAutocorrectInternal()
    }

    fun suggestPrefix(prefix: String, language: KeyboardLanguage, limit: Int): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        return when (language) {
            KeyboardLanguage.BENGALI -> suggestBanglaPrefix(prefix, limit)
            KeyboardLanguage.ENGLISH -> suggestEnglishPrefix(prefix, limit)
        }
    }

    fun isKnownWord(word: String, language: KeyboardLanguage): Boolean {
        if (word.isEmpty()) return false
        return when (language) {
            KeyboardLanguage.BENGALI -> {
                val shard = getOrTriggerBanglaShard(word) ?: return false
                shard.exact.containsKey(word)
            }
            KeyboardLanguage.ENGLISH -> {
                val en = getOrTriggerEnglish(needAutocorrect = false) ?: return false
                val lower = word.lowercase(Locale.US)
                en.exact.containsKey(word) || en.exact.containsKey(lower)
            }
        }
    }

    fun wordFrequency(word: String, language: KeyboardLanguage): Int {
        if (word.isEmpty()) return 0
        return when (language) {
            KeyboardLanguage.BENGALI -> {
                val hex = toBanglaShardHex(word) ?: return 0
                val shard = banglaShardLru[hex] ?: return 0
                shard.exact[word] ?: 0
            }
            KeyboardLanguage.ENGLISH -> {
                val en = englishShard ?: return 0
                val lower = word.lowercase(Locale.US)
                en.exact[word] ?: en.exact[lower] ?: 0
            }
        }
    }

    fun findAutoCorrection(
        word: String,
        language: KeyboardLanguage,
        isUserKnownWord: (String) -> Boolean = { false }
    ): String? {
        return findAutoCorrectionCandidates(
            word = word,
            language = language,
            limit = 1,
            isUserKnownWord = isUserKnownWord
        ).firstOrNull()
    }

    fun findAutoCorrectionCandidates(
        word: String,
        language: KeyboardLanguage,
        limit: Int = 3,
        isUserKnownWord: (String) -> Boolean = { false }
    ): List<String> {
        if (limit <= 0 || !isEligibleForAutoCorrect(word, language)) return emptyList()

        val normalized = if (language == KeyboardLanguage.ENGLISH) {
            word.lowercase(Locale.US)
        } else {
            word
        }

        if (isUserKnownWord(word) || isUserKnownWord(normalized)) return emptyList()
        if (isKnownWord(word, language)) return emptyList()

        val autocorrectMap: Map<String, List<String>>
        val exactLookup: (String) -> Int
        when (language) {
            KeyboardLanguage.ENGLISH -> {
                val en = getOrTriggerEnglish(needAutocorrect = true) ?: return emptyList()
                if (!englishAutocorrectLoaded) {
                    ensureEnglishAutocorrectAsync()
                    return emptyList()
                }
                autocorrectMap = englishAutocorrect
                exactLookup = { cand -> en.exact[cand] ?: 0 }
            }
            KeyboardLanguage.BENGALI -> {
                if (!banglaAutocorrectLoaded) {
                    ensureBanglaAutocorrectAsync()
                    return emptyList()
                }
                autocorrectMap = banglaAutocorrect
                val shard = getOrTriggerBanglaShard(normalized)
                exactLookup = { cand ->
                    val firstHex = toBanglaShardHex(cand)
                    if (firstHex != null) {
                        banglaShardLru[firstHex]?.exact?.get(cand) ?: 0
                    } else {
                        shard?.exact?.get(cand) ?: 0
                    }
                }
            }
        }

        if (autocorrectMap.isEmpty()) return emptyList()

        val maxDist = if (normalized.length <= 4) 1 else 2
        val ranked = LinkedHashMap<String, ScoredCandidate>(16)

        fun considerCandidate(candidateRaw: String, corpusListRankBonus: Int) {
            val candidate = if (language == KeyboardLanguage.ENGLISH) {
                candidateRaw.lowercase(Locale.US)
            } else {
                candidateRaw
            }
            if (candidate == normalized || candidate.length < 2) return
            val dist = damerauLevenshtein(normalized, candidate)
            if (dist <= 0 || dist > maxDist) return
            if (kotlin.math.abs(candidate.length - normalized.length) > maxDist) return

            val freq = exactLookup(candidate)
            if (dist == 2 && language == KeyboardLanguage.ENGLISH && freq in 1..499) {
                return
            }

            // Prefer smaller edit distance overwhelmingly; break ties using frequency and index rank.
            val distanceScore = (3 - dist).toLong() * 1_000_000_000L
            val freqScore = freq.toLong().coerceAtLeast(1L)
            val bonusScore = corpusListRankBonus.toLong() * 500L
            val score = distanceScore + freqScore + bonusScore

            val existing = ranked[candidate]
            if (existing == null || score > existing.score) {
                ranked[candidate] = ScoredCandidate(candidate, dist, score)
            }
        }

        // 1. Direct lookup: catches 1 missing character in typed word
        autocorrectMap[normalized]?.forEachIndexed { idx, cand ->
            considerCandidate(cand, corpusListRankBonus = (12 - idx).coerceAtLeast(1))
        }

        // 2. 1-character deletions of typed word
        for (i in normalized.indices) {
            val del = normalized.removeRange(i, i + 1)
            if (del.isEmpty()) continue

            // Direct exact hit (catches 1 extra inserted character in typed word)
            if (exactLookup(del) > 0) {
                considerCandidate(del, corpusListRankBonus = 15)
            }

            autocorrectMap[del]?.forEachIndexed { idx, cand ->
                considerCandidate(cand, corpusListRankBonus = (10 - idx).coerceAtLeast(1))
            }
        }

        if (ranked.isEmpty()) return emptyList()

        return ranked.values
            .sortedByDescending { it.score }
            .take(limit)
            .map { applyOriginalCaseStyle(it.word, word, language) }
    }

    private fun suggestBanglaPrefix(prefix: String, limit: Int): List<String> {
        val shard = getOrTriggerBanglaShard(prefix) ?: return emptyList()
        return queryShardPrefix(
            shard = shard,
            normalizedPrefix = prefix,
            exactMatchExcluded = true,
            limit = limit
        )
    }

    private fun suggestEnglishPrefix(prefix: String, limit: Int): List<String> {
        val en = getOrTriggerEnglish(needAutocorrect = false) ?: return emptyList()
        val lower = prefix.lowercase(Locale.US)
        val rawMatches = queryShardPrefix(
            shard = en,
            normalizedPrefix = lower,
            exactMatchExcluded = true,
            limit = limit
        )
        return rawMatches.map { applyPrefixCaseStyle(it, prefix) }
    }

    private fun queryShardPrefix(
        shard: DictionaryShard,
        normalizedPrefix: String,
        exactMatchExcluded: Boolean,
        limit: Int
    ): List<String> {
        val seen = LinkedHashSet<String>(limit * 2)

        fun consider(word: String) {
            if (seen.size >= limit) return
            if (exactMatchExcluded && word == normalizedPrefix) return
            if (word.startsWith(normalizedPrefix)) {
                seen.add(word)
            }
        }

        if (normalizedPrefix.length == 1) {
            shard.prefix[normalizedPrefix]?.forEach(::consider)
        } else {
            val key2 = normalizedPrefix.substring(0, 2)
            val bucket2 = shard.prefix[key2]
            if (bucket2 != null) {
                for (w in bucket2) {
                    consider(w)
                    if (seen.size >= limit) break
                }
            }
            if (seen.size < limit) {
                val key1 = normalizedPrefix.substring(0, 1)
                val bucket1 = shard.prefix[key1]
                if (bucket1 != null) {
                    for (w in bucket1) {
                        consider(w)
                        if (seen.size >= limit) break
                    }
                }
            }
        }

        if (seen.size < limit) {
            // Fallback scan over exact words in this shard (fast single-pass top-K)
            val extra = ArrayList<Pair<String, Int>>(limit * 2)
            for ((word, freq) in shard.exact) {
                if (exactMatchExcluded && word == normalizedPrefix) continue
                if (word.startsWith(normalizedPrefix) && !seen.contains(word)) {
                    extra.add(word to freq)
                }
            }
            if (extra.isNotEmpty()) {
                extra.sortByDescending { it.second }
                for ((word, _) in extra) {
                    seen.add(word)
                    if (seen.size >= limit) break
                }
            }
        }

        return seen.toList()
    }

    private fun getOrTriggerBanglaShard(word: String): DictionaryShard? {
        val hex = toBanglaShardHex(word) ?: return null
        banglaShardLru[hex]?.let { return it }
        if (banglaMissingShards.contains(hex)) return null

        val knownSet = banglaAvailableHexFiles
        if (banglaIndexLoaded.get() && knownSet.isNotEmpty() && !knownSet.contains(hex)) {
            banglaMissingShards.add(hex)
            return null
        }

        if (banglaShardInFlight.add(hex)) {
            dispatchAsync {
                try {
                    val ok = loadBanglaShardInternal(hex)
                    if (ok) onAsyncUpdate?.invoke()
                } finally {
                    banglaShardInFlight.remove(hex)
                }
            }
        }
        return banglaShardLru[hex]
    }

    private fun getOrTriggerEnglish(needAutocorrect: Boolean): DictionaryShard? {
        val cached = englishShard
        if (cached != null) return cached
        ensureEnglishLoadedAsync(needAutocorrect)
        return englishShard
    }

    private fun ensureBanglaIndexAsync() {
        if (banglaIndexLoaded.get()) return
        dispatchAsync {
            if (banglaIndexLoaded.compareAndSet(false, true)) {
                runCatching {
                    openStream(BANGLA_INDEX_ASSET_PATH)?.use { stream ->
                        banglaAvailableHexFiles = StreamingDictionaryParser.parseBanglaIndexFiles(stream)
                    }
                }
            }
        }
    }

    private fun ensureEnglishLoadedAsync(needAutocorrect: Boolean) {
        if (englishShard != null) {
            if (needAutocorrect && !englishAutocorrectLoaded) {
                ensureEnglishAutocorrectAsync()
            }
            return
        }
        if (englishLoadInFlight.compareAndSet(false, true)) {
            dispatchAsync {
                try {
                    if (loadEnglishInternal(includeAutocorrect = needAutocorrect)) {
                        onAsyncUpdate?.invoke()
                    }
                } finally {
                    englishLoadInFlight.set(false)
                }
            }
        }
    }

    private fun ensureEnglishAutocorrectAsync() {
        if (englishAutocorrectLoaded) return
        if (englishAutocorrectInFlight.compareAndSet(false, true)) {
            dispatchAsync {
                try {
                    val loaded = runCatching {
                        openStream(ENGLISH_DICT_ASSET_PATH)?.use { stream ->
                            val parsed = StreamingDictionaryParser.parseDictionaryStream(
                                inputStream = stream,
                                loadExactAndPrefix = englishShard == null,
                                loadAutocorrect = true
                            )
                            if (englishShard == null && parsed.exact.isNotEmpty()) {
                                englishShard = DictionaryShard(parsed.exact, parsed.prefix)
                            }
                            englishAutocorrect = parsed.autocorrect
                            englishAutocorrectLoaded = true
                            true
                        } ?: false
                    }.getOrDefault(false)
                    if (loaded) onAsyncUpdate?.invoke()
                } finally {
                    englishAutocorrectInFlight.set(false)
                }
            }
        }
    }

    private fun ensureBanglaAutocorrectAsync() {
        if (banglaAutocorrectLoaded) return
        if (banglaAutocorrectInFlight.compareAndSet(false, true)) {
            dispatchAsync {
                try {
                    if (loadBanglaAutocorrectInternal()) {
                        onAsyncUpdate?.invoke()
                    }
                } finally {
                    banglaAutocorrectInFlight.set(false)
                }
            }
        }
    }

    private fun loadEnglishInternal(includeAutocorrect: Boolean): Boolean {
        return runCatching {
            openStream(ENGLISH_DICT_ASSET_PATH)?.use { stream ->
                val parsed = StreamingDictionaryParser.parseDictionaryStream(
                    inputStream = stream,
                    loadExactAndPrefix = true,
                    loadAutocorrect = includeAutocorrect
                )
                englishShard = DictionaryShard(parsed.exact, parsed.prefix)
                if (includeAutocorrect) {
                    englishAutocorrect = parsed.autocorrect
                    englishAutocorrectLoaded = true
                }
                true
            } ?: false
        }.getOrDefault(false)
    }

    private fun loadBanglaShardInternal(hex: String): Boolean {
        val loaded = runCatching {
            openStream("$BANGLA_OUT_DIR/$hex.json")?.use { stream ->
                val parsed = StreamingDictionaryParser.parseDictionaryStream(
                    inputStream = stream,
                    loadExactAndPrefix = true,
                    loadAutocorrect = false
                )
                if (parsed.exact.isNotEmpty() || parsed.prefix.isNotEmpty()) {
                    banglaShardLru[hex] = DictionaryShard(parsed.exact, parsed.prefix)
                    true
                } else {
                    false
                }
            } ?: false
        }.getOrDefault(false)

        if (!loaded) {
            banglaMissingShards.add(hex)
        }
        return loaded
    }

    private fun loadBanglaAutocorrectInternal(): Boolean {
        val result = runCatching {
            openStream(BANGLA_AUTOCORRECT_ASSET_PATH)?.use { stream ->
                val parsed = StreamingDictionaryParser.parseDictionaryStream(
                    inputStream = stream,
                    loadExactAndPrefix = false,
                    loadAutocorrect = true
                )
                banglaAutocorrect = parsed.autocorrect
                true
            } ?: false
        }.getOrDefault(false)
        // Mark loaded even if asset file wasn't bundled/found, so we don't spin trying on every keystroke.
        banglaAutocorrectLoaded = true
        return result && banglaAutocorrect.isNotEmpty()
    }

    private fun dispatchAsync(task: () -> Unit) {
        val exec = asyncExecutor
        if (exec != null) {
            exec.execute(task)
        } else {
            task()
        }
    }

    private data class ScoredCandidate(
        val word: String,
        val distance: Int,
        val score: Long
    )

    companion object {
        const val BANGLA_OUT_DIR = "probhatferi_dict/bangla/out"
        const val BANGLA_INDEX_ASSET_PATH = "$BANGLA_OUT_DIR/index.json"
        const val BANGLA_AUTOCORRECT_ASSET_PATH = "$BANGLA_OUT_DIR/autocorrect.json"
        const val ENGLISH_DICT_ASSET_PATH = "probhatferi_dict/english/out/en_dict.json"
        private const val MAX_CACHED_BANGLA_SHARDS = 8

        private fun defaultExecutor(): ExecutorService {
            return Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "ProbhatDictLoader").apply {
                    isDaemon = true
                    priority = Thread.NORM_PRIORITY - 1
                }
            }
        }

        fun fromAndroidContext(
            context: Context,
            onAsyncUpdate: (() -> Unit)? = null
        ): DictionaryRepository {
            val appAssets = context.applicationContext.assets
            return DictionaryRepository(
                openStream = { path -> runCatching { appAssets.open(path) }.getOrNull() },
                onAsyncUpdate = onAsyncUpdate
            )
        }

        fun toBanglaShardHex(word: String): String? {
            val first = word.firstOrNull() ?: return null
            if (first.code !in 0x0980..0x09FF) return null
            return String.format(Locale.US, "%04X", first.code)
        }

        fun isEligibleForAutoCorrect(word: String, language: KeyboardLanguage): Boolean {
            if (word.length < 3 || word.length > 36) return false
            for (ch in word) {
                if (ch in '0'..'9' || ch in '\u09E6'..'\u09EF') return false
                if (ch == '@' || ch == '/' || ch == '\\' || ch == ':' || ch == '.' || ch == '_' || ch == '#') {
                    return false
                }
            }
            if (language == KeyboardLanguage.ENGLISH) {
                var letters = 0
                var allUpper = true
                for (ch in word) {
                    if (ch in 'a'..'z') {
                        allUpper = false
                        letters++
                    } else if (ch in 'A'..'Z') {
                        letters++
                    } else if (ch != '\'') {
                        return false
                    }
                }
                if (letters < 2) return false
                // Do not touch short ALL-CAPS acronyms like "USA", "API", "BTRC", "HTML"
                if (allUpper && word.length <= 5) return false
            } else {
                for (ch in word) {
                    if (ch.code !in 0x0980..0x09FF) return false
                }
            }
            return true
        }

        fun applyPrefixCaseStyle(candidate: String, typedPrefix: String): String {
            if (typedPrefix.isEmpty()) return candidate
            val lettersOnly = typedPrefix.filter { it in 'a'..'z' || it in 'A'..'Z' }
            if (lettersOnly.length >= 2 && lettersOnly.all { it.isUpperCase() }) {
                return candidate.uppercase(Locale.US)
            }
            return if (typedPrefix.firstOrNull()?.isUpperCase() == true) {
                candidate.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            } else {
                candidate
            }
        }

        fun applyOriginalCaseStyle(
            candidate: String,
            originalWord: String,
            language: KeyboardLanguage
        ): String {
            if (language != KeyboardLanguage.ENGLISH) return candidate
            val lettersOnly = originalWord.filter { it in 'a'..'z' || it in 'A'..'Z' }
            if (lettersOnly.length >= 2 && lettersOnly.all { it.isUpperCase() }) {
                return candidate.uppercase(Locale.US)
            }
            return if (originalWord.firstOrNull()?.isUpperCase() == true) {
                candidate.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            } else {
                candidate
            }
        }

        /**
         * Optimal String Alignment / Damerau-Levenshtein distance supporting transpositions.
         */
        fun damerauLevenshtein(a: String, b: String): Int {
            val n = a.length
            val m = b.length
            if (n == 0) return m
            if (m == 0) return n
            if (a == b) return 0

            val dp = Array(n + 1) { IntArray(m + 1) }
            for (i in 0..n) dp[i][0] = i
            for (j in 0..m) dp[0][j] = j

            for (i in 1..n) {
                for (j in 1..m) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    var best = minOf(
                        dp[i - 1][j] + 1,
                        dp[i][j - 1] + 1,
                        dp[i - 1][j - 1] + cost
                    )
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                        best = minOf(best, dp[i - 2][j - 2] + cost)
                    }
                    dp[i][j] = best
                }
            }
            return dp[n][m]
        }
    }
}
