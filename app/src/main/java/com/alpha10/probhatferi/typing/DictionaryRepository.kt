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
 * Thread-safe, lazy-loading offline sharded dictionary & SymSpell auto-correct engine for PROBHAT FERI.
 *
 * Fully aligned with the sharded directory layout:
 * - Bangla Dictionary: `probhatferi_dict/bangla/out/` (`index.json` + `<HEX>.json`)
 * - Bangla Autocorrect: `probhatferi_dict/bangla/out/autocorrect/` (`index.json` + `<HEX>.json`)
 * - English Dictionary: `probhatferi_dict/english/out/` (`index.json` + `<HEX>.json`)
 * - English Autocorrect: `probhatferi_dict/english/out/autocorrect/` (`index.json` + `<HEX>.json` + `_other.json`)
 *
 * All four stores use on-demand background loading, duplicate request prevention, and bounded
 * LRU caches so mobile RAM stays low while typing remains lag-free.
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

    data class CacheStats(
        val banglaDictCached: Int,
        val englishDictCached: Int,
        val banglaAutocorrectCached: Int,
        val englishAutocorrectCached: Int
    )

    private inner class ShardedStore<T : Any>(
        private val dirPath: String,
        private val maxCacheSize: Int,
        private val parser: (InputStream) -> T?
    ) {
        private val indexLoaded = AtomicBoolean(false)
        private val indexInFlight = AtomicBoolean(false)
        private val indexLock = Any()
        @Volatile
        private var availableIds: Set<String> = emptySet()

        private val lruCache: MutableMap<String, T> = Collections.synchronizedMap(
            object : LinkedHashMap<String, T>(maxCacheSize + 4, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>?): Boolean {
                    return size > maxCacheSize
                }
            }
        )
        private val inFlight = ConcurrentHashMap.newKeySet<String>()
        private val missingIds = ConcurrentHashMap.newKeySet<String>()

        fun ensureIndexAsync() {
            if (indexLoaded.get()) return
            if (indexInFlight.compareAndSet(false, true)) {
                dispatchAsync {
                    try {
                        loadIndexBlocking()
                    } finally {
                        indexInFlight.set(false)
                    }
                }
            }
        }

        fun loadIndexBlocking(): Set<String> {
            if (indexLoaded.get()) return availableIds
            synchronized(indexLock) {
                if (!indexLoaded.get()) {
                    val parsed = runCatching {
                        openStream("$dirPath/index.json")?.use { stream ->
                            StreamingDictionaryParser.parseIndexFiles(stream)
                        }
                    }.getOrNull()
                    if (parsed != null) {
                        availableIds = parsed.mapTo(HashSet(parsed.size * 2)) { normalizeShardId(it) }
                    }
                    indexLoaded.set(true)
                }
                return availableIds
            }
        }

        fun hasOtherShard(): Boolean = availableIds.contains(OTHER_SHARD_ID)

        fun isKnownAvailableOrUnchecked(shardId: String): Boolean {
            if (!indexLoaded.get()) return true
            val known = availableIds
            return known.isEmpty() || known.contains(shardId)
        }

        fun getCached(shardId: String): T? = lruCache[shardId]

        fun cachedSize(): Int = lruCache.size

        fun getOrTriggerAsync(shardId: String): T? {
            lruCache[shardId]?.let { return it }
            if (missingIds.contains(shardId)) return null

            if (!indexLoaded.get()) {
                ensureIndexAsync()
            } else if (availableIds.isNotEmpty() && !availableIds.contains(shardId)) {
                missingIds.add(shardId)
                return null
            }

            if (inFlight.add(shardId)) {
                dispatchAsync {
                    try {
                        val loaded = loadBlocking(shardId)
                        if (loaded) {
                            onAsyncUpdate?.invoke()
                        }
                    } finally {
                        inFlight.remove(shardId)
                    }
                }
            }
            return lruCache[shardId]
        }

        fun loadBlocking(rawShardId: String): Boolean {
            val shardId = normalizeShardId(rawShardId)
            if (lruCache[shardId] != null) return true
            if (missingIds.contains(shardId)) return false

            if (!indexLoaded.get()) {
                loadIndexBlocking()
            }
            if (availableIds.isNotEmpty() && !availableIds.contains(shardId)) {
                missingIds.add(shardId)
                return false
            }

            val parsed = runCatching {
                openStream("$dirPath/$shardId.json")?.use { stream ->
                    parser(stream)
                }
            }.getOrNull()

            return if (parsed != null) {
                lruCache[shardId] = parsed
                true
            } else {
                missingIds.add(shardId)
                false
            }
        }
    }

    private val banglaDictStore = ShardedStore(
        dirPath = BANGLA_OUT_DIR,
        maxCacheSize = MAX_CACHED_DICT_SHARDS
    ) { stream ->
        val parsed = StreamingDictionaryParser.parseDictionaryStream(
            inputStream = stream,
            loadExactAndPrefix = true,
            loadAutocorrect = false
        )
        if (parsed.exact.isNotEmpty() || parsed.prefix.isNotEmpty()) {
            DictionaryShard(parsed.exact, parsed.prefix)
        } else {
            null
        }
    }

    private val englishDictStore = ShardedStore(
        dirPath = ENGLISH_OUT_DIR,
        maxCacheSize = MAX_CACHED_DICT_SHARDS
    ) { stream ->
        val parsed = StreamingDictionaryParser.parseDictionaryStream(
            inputStream = stream,
            loadExactAndPrefix = true,
            loadAutocorrect = false
        )
        if (parsed.exact.isNotEmpty() || parsed.prefix.isNotEmpty()) {
            DictionaryShard(parsed.exact, parsed.prefix)
        } else {
            null
        }
    }

    private val banglaAutocorrectStore = ShardedStore(
        dirPath = BANGLA_AUTOCORRECT_DIR,
        maxCacheSize = MAX_CACHED_AUTOCORRECT_SHARDS
    ) { stream ->
        val parsed = StreamingDictionaryParser.parseDictionaryStream(
            inputStream = stream,
            loadExactAndPrefix = false,
            loadAutocorrect = true
        )
        parsed.autocorrect.takeIf { it.isNotEmpty() }
    }

    private val englishAutocorrectStore = ShardedStore(
        dirPath = ENGLISH_AUTOCORRECT_DIR,
        maxCacheSize = MAX_CACHED_AUTOCORRECT_SHARDS
    ) { stream ->
        val parsed = StreamingDictionaryParser.parseDictionaryStream(
            inputStream = stream,
            loadExactAndPrefix = false,
            loadAutocorrect = true
        )
        parsed.autocorrect.takeIf { it.isNotEmpty() }
    }

    /**
     * Preloads only lightweight `index.json` manifests (never loads all shard files into RAM).
     */
    fun preloadBaseAsync(autoCorrectEnabled: Boolean) {
        banglaDictStore.ensureIndexAsync()
        englishDictStore.ensureIndexAsync()
        if (autoCorrectEnabled) {
            banglaAutocorrectStore.ensureIndexAsync()
            englishAutocorrectStore.ensureIndexAsync()
        }
    }

    fun warmUpShardAsync(
        wordOrPrefix: String,
        language: KeyboardLanguage,
        warmAutocorrect: Boolean
    ) {
        if (asyncExecutor == null || wordOrPrefix.isEmpty()) return
        val normalized = when (language) {
            KeyboardLanguage.BENGALI -> normalizeBanglaForDict(wordOrPrefix)
            KeyboardLanguage.ENGLISH -> wordOrPrefix.lowercase(Locale.US)
        }
        val dictStore = if (language == KeyboardLanguage.BENGALI) banglaDictStore else englishDictStore
        resolveShardId(normalized, language, dictStore.hasOtherShard())?.let {
            dictStore.getOrTriggerAsync(it)
        }
        if (warmAutocorrect) {
            val acStore = if (language == KeyboardLanguage.BENGALI) banglaAutocorrectStore else englishAutocorrectStore
            resolveShardId(normalized, language, allowOtherFallback = true)?.let {
                acStore.getOrTriggerAsync(it)
            }
        }
    }

    fun cacheStats(): CacheStats = CacheStats(
        banglaDictCached = banglaDictStore.cachedSize(),
        englishDictCached = englishDictStore.cachedSize(),
        banglaAutocorrectCached = banglaAutocorrectStore.cachedSize(),
        englishAutocorrectCached = englishAutocorrectStore.cachedSize()
    )

    // Synchronous test & controlled-init helpers
    fun loadBanglaIndexBlocking(): Set<String> = banglaDictStore.loadIndexBlocking()
    fun loadBanglaAutocorrectIndexBlocking(): Set<String> = banglaAutocorrectStore.loadIndexBlocking()
    fun loadEnglishIndexBlocking(): Set<String> = englishDictStore.loadIndexBlocking()
    fun loadEnglishAutocorrectIndexBlocking(): Set<String> = englishAutocorrectStore.loadIndexBlocking()

    fun loadBanglaShardBlocking(shardId: String): Boolean = banglaDictStore.loadBlocking(shardId)
    fun loadBanglaAutocorrectShardBlocking(shardId: String): Boolean = banglaAutocorrectStore.loadBlocking(shardId)
    fun loadEnglishShardBlocking(shardId: String): Boolean = englishDictStore.loadBlocking(shardId)
    fun loadEnglishAutocorrectShardBlocking(shardId: String): Boolean = englishAutocorrectStore.loadBlocking(shardId)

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
                val normalized = normalizeBanglaForDict(word)
                val shardId = resolveBanglaShardId(normalized, banglaDictStore.hasOtherShard()) ?: return false
                val shard = banglaDictStore.getOrTriggerAsync(shardId) ?: return false
                shard.exact.containsKey(normalized)
            }
            KeyboardLanguage.ENGLISH -> {
                val lower = word.lowercase(Locale.US)
                val shardId = resolveEnglishShardId(lower, allowOtherFallback = englishDictStore.hasOtherShard())
                    ?: return false
                val shard = englishDictStore.getOrTriggerAsync(shardId) ?: return false
                shard.exact.containsKey(lower) || shard.exact.containsKey(word)
            }
        }
    }

    fun wordFrequency(word: String, language: KeyboardLanguage): Int {
        if (word.isEmpty()) return 0
        return when (language) {
            KeyboardLanguage.BENGALI -> {
                val normalized = normalizeBanglaForDict(word)
                val shardId = resolveBanglaShardId(normalized, banglaDictStore.hasOtherShard()) ?: return 0
                banglaDictStore.getCached(shardId)?.exact?.get(normalized) ?: 0
            }
            KeyboardLanguage.ENGLISH -> {
                val lower = word.lowercase(Locale.US)
                val shardId = resolveEnglishShardId(lower, allowOtherFallback = englishDictStore.hasOtherShard())
                    ?: return 0
                val shard = englishDictStore.getCached(shardId) ?: return 0
                shard.exact[lower] ?: shard.exact[word] ?: 0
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
        allowSlowFallback: Boolean = true,
        isUserKnownWord: (String) -> Boolean = { false }
    ): List<String> {
        if (limit <= 0 || !isEligibleForAutoCorrect(word, language)) return emptyList()

        val normalized = when (language) {
            KeyboardLanguage.ENGLISH -> word.lowercase(Locale.US)
            KeyboardLanguage.BENGALI -> normalizeBanglaForDict(word)
        }

        if (isUserKnownWord(word) || isUserKnownWord(normalized)) return emptyList()

        // Ensure index metadata is loaded (or loading in background)
        val dictStore = if (language == KeyboardLanguage.BENGALI) banglaDictStore else englishDictStore
        val acStore = if (language == KeyboardLanguage.BENGALI) banglaAutocorrectStore else englishAutocorrectStore

        val primaryDictId = resolveShardId(normalized, language, dictStore.hasOtherShard())
        val primaryDictShard = primaryDictId?.let { dictStore.getOrTriggerAsync(it) }
        val knownWordFreq = primaryDictShard?.exact?.get(normalized) ?: 0

        if (language == KeyboardLanguage.ENGLISH) {
            if (knownWordFreq > 0) return emptyList()
        } else {
            // Verified Bangla words (>= 100,015) are never overridden by auto-correct.
            // Rare corpus noise (< 100,000) or ultra-rare uncleaned Wikipedia typos (100,000..100,014)
            // may only be overridden by a strongly higher-frequency distance-1 real word.
            if (knownWordFreq >= BANGLA_ULTRA_RARE_NOISE_MAX_FREQ) return emptyList()
        }
        val requireHighConfidenceBanglaOverride =
            language == KeyboardLanguage.BENGALI && knownWordFreq in 1 until BANGLA_VERIFIED_WORD_MIN_FREQ
        val requireDominantBanglaOverride =
            language == KeyboardLanguage.BENGALI && knownWordFreq in BANGLA_VERIFIED_WORD_MIN_FREQ until BANGLA_ULTRA_RARE_NOISE_MAX_FREQ

        val primaryAcId = resolveShardId(normalized, language, allowOtherFallback = true)
        val primaryAcMap = primaryAcId?.let { acStore.getOrTriggerAsync(it) }

        val secondaryTail = if (normalized.length >= 2) normalized.substring(1) else ""
        val secondaryAcId = if (secondaryTail.isNotEmpty()) {
            resolveShardId(secondaryTail, language, allowOtherFallback = true)
        } else {
            null
        }
        val secondaryAcMap = if (secondaryAcId != null && secondaryAcId != primaryAcId) {
            acStore.getOrTriggerAsync(secondaryAcId)
        } else {
            primaryAcMap
        }

        val otherAcMap = if (language == KeyboardLanguage.ENGLISH &&
            secondaryTail.startsWith('\'') &&
            acStore.isKnownAvailableOrUnchecked(OTHER_SHARD_ID)
        ) {
            acStore.getOrTriggerAsync(OTHER_SHARD_ID)
        } else {
            null
        }

        if (primaryAcMap.isNullOrEmpty() && secondaryAcMap.isNullOrEmpty() && otherAcMap.isNullOrEmpty()) {
            return emptyList()
        }

        val exactLookup: (String) -> Int = { cand ->
            val candId = resolveShardId(cand, language, dictStore.hasOtherShard())
            if (candId == primaryDictId) {
                primaryDictShard?.exact?.get(cand) ?: 0
            } else if (candId != null) {
                dictStore.getOrTriggerAsync(candId)?.exact?.get(cand) ?: 0
            } else {
                0
            }
        }

        val cachedExactLookup: (String) -> Int = { cand ->
            val candId = resolveShardId(cand, language, dictStore.hasOtherShard())
            if (candId == primaryDictId) {
                primaryDictShard?.exact?.get(cand) ?: 0
            } else if (candId != null) {
                dictStore.getCached(candId)?.exact?.get(cand) ?: 0
            } else {
                0
            }
        }

        val maxDist = if (normalized.length <= 4) 1 else 2
        val ranked = LinkedHashMap<String, ScoredCandidate>(16)

        fun considerCandidate(candidateRaw: String, corpusListRankBonus: Int) {
            val candidate = when (language) {
                KeyboardLanguage.ENGLISH -> candidateRaw.lowercase(Locale.US)
                KeyboardLanguage.BENGALI -> normalizeBanglaForDict(candidateRaw)
            }
            if (candidate == normalized || candidate.length < 2) return
            if (language == KeyboardLanguage.BENGALI &&
                ((normalized.contains("\u09B0\u200D\u09CD\u09AF") &&
                    candidate.replace("\u09B0\u09CD\u09AF", "\u09B0\u200D\u09CD\u09AF") == normalized) ||
                    (normalized.contains("\u09B0\u09CD\u200D\u09AF") &&
                        candidate.replace("\u09B0\u09CD\u09AF", "\u09B0\u09CD\u200D\u09AF") == normalized))
            ) {
                return
            }
            val dist = damerauLevenshtein(normalized, candidate)
            if (dist <= 0 || dist > maxDist) return
            if (kotlin.math.abs(candidate.length - normalized.length) > maxDist) return

            val freq = exactLookup(candidate)
            if (requireHighConfidenceBanglaOverride) {
                if (dist != 1 || freq < BANGLA_VERIFIED_WORD_MIN_FREQ || freq <= knownWordFreq) return
            } else if (requireDominantBanglaOverride) {
                if (dist != 1 || freq < BANGLA_DOMINANT_OVERRIDE_MIN_FREQ) return
            }
            if (dist == 2 && language == KeyboardLanguage.BENGALI && freq < BANGLA_VERIFIED_WORD_MIN_FREQ) {
                return
            }
            if (dist == 2 && language == KeyboardLanguage.ENGLISH && freq in 1..499) {
                return
            }

            val distanceScore = (3 - dist).toLong() * 1_000_000_000L
            val freqScore = freq.toLong().coerceAtLeast(1L)
            val bonusScore = corpusListRankBonus.toLong() * 500L
            val score = distanceScore + freqScore + bonusScore

            val existing = ranked[candidate]
            if (existing == null || score > existing.score) {
                ranked[candidate] = ScoredCandidate(candidate, dist, score)
            }
        }

        // 1. Direct lookup: catches missing characters & corpus typo aliases
        val directMatches = primaryAcMap?.get(normalized)
        directMatches?.forEachIndexed { idx, cand ->
            considerCandidate(cand, corpusListRankBonus = (12 - idx).coerceAtLeast(1))
        }

        // 2. 1-character deletions of typed word
        for (i in normalized.indices) {
            val del = normalized.removeRange(i, i + 1)
            if (del.isEmpty()) continue

            // Direct exact hit (catches extra inserted character) — avoid LRU thrashing & avoid
            // cross-shard first-char deletions overriding an explicit direct autocorrect mapping.
            val delId = resolveShardId(del, language, dictStore.hasOtherShard())
            val allowDeletionExact = i > 0 || delId == primaryDictId || directMatches.isNullOrEmpty()
            if (allowDeletionExact && cachedExactLookup(del) > 0) {
                considerCandidate(del, corpusListRankBonus = 15)
            }

            val mapForDel = if (i == 0) {
                if (del.startsWith('\'') && otherAcMap != null) otherAcMap else secondaryAcMap
            } else {
                primaryAcMap
            }
            mapForDel?.get(del)?.forEachIndexed { idx, cand ->
                considerCandidate(cand, corpusListRankBonus = (10 - idx).coerceAtLeast(1))
            }
        }

        // 3. Same-shard distance-1 fallback when autocorrect index missed a valid target
        //    (e.g. SymSpell prefixLength truncation on longer words or candidate list caps)
        if (allowSlowFallback && primaryDictShard != null) {
            val minFreqFilter = when {
                language != KeyboardLanguage.BENGALI -> 1
                requireDominantBanglaOverride -> BANGLA_DOMINANT_OVERRIDE_MIN_FREQ
                else -> BANGLA_VERIFIED_WORD_MIN_FREQ
            }
            val needsSameShardFallback = if (language == KeyboardLanguage.BENGALI) {
                ranked.values.none { it.distance == 1 && exactLookup(it.word) >= minFreqFilter }
            } else {
                ranked.values.none { it.distance == 1 }
            }
            if (needsSameShardFallback) {
                for ((cand, candFreq) in primaryDictShard.exact) {
                    if (candFreq < minFreqFilter) continue
                    if (cand == normalized || cand.length < 2) continue
                    if (kotlin.math.abs(cand.length - normalized.length) > 1) continue
                    if (isEditDistanceOne(normalized, cand)) {
                        considerCandidate(cand, corpusListRankBonus = 1)
                    }
                }
            }
        }

        if (ranked.isEmpty()) return emptyList()

        return ranked.values
            .sortedByDescending { it.score }
            .take(limit)
            .map { applyOriginalCaseStyle(it.word, word, language) }
    }

    private fun suggestBanglaPrefix(prefix: String, limit: Int): List<String> {
        val normalized = normalizeBanglaForDict(prefix)
        val shardId = resolveBanglaShardId(normalized, banglaDictStore.hasOtherShard()) ?: return emptyList()
        val shard = banglaDictStore.getOrTriggerAsync(shardId) ?: return emptyList()
        return queryShardPrefix(
            shard = shard,
            normalizedPrefix = normalized,
            exactMatchExcluded = true,
            limit = limit
        )
    }

    private fun suggestEnglishPrefix(prefix: String, limit: Int): List<String> {
        val lower = prefix.lowercase(Locale.US)
        val shardId = resolveEnglishShardId(lower, allowOtherFallback = englishDictStore.hasOtherShard())
            ?: return emptyList()
        val shard = englishDictStore.getOrTriggerAsync(shardId) ?: return emptyList()
        val rawMatches = queryShardPrefix(
            shard = shard,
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
        const val BANGLA_AUTOCORRECT_DIR = "$BANGLA_OUT_DIR/autocorrect"
        const val BANGLA_AUTOCORRECT_INDEX_ASSET_PATH = "$BANGLA_AUTOCORRECT_DIR/index.json"

        const val ENGLISH_OUT_DIR = "probhatferi_dict/english/out"
        const val ENGLISH_INDEX_ASSET_PATH = "$ENGLISH_OUT_DIR/index.json"
        const val ENGLISH_AUTOCORRECT_DIR = "$ENGLISH_OUT_DIR/autocorrect"
        const val ENGLISH_AUTOCORRECT_INDEX_ASSET_PATH = "$ENGLISH_AUTOCORRECT_DIR/index.json"

        const val OTHER_SHARD_ID = "_other"

        private const val MAX_CACHED_DICT_SHARDS = 10
        private const val MAX_CACHED_AUTOCORRECT_SHARDS = 10
        private const val BANGLA_VERIFIED_WORD_MIN_FREQ = 100_000
        private const val BANGLA_ULTRA_RARE_NOISE_MAX_FREQ = 100_015
        private const val BANGLA_DOMINANT_OVERRIDE_MIN_FREQ = 120_000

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

        /**
         * Normalizes precomposed Bangla nukta letters (ড়, ঢ়, য়) into the decomposed form
         * (ড+়, ঢ+়, য+়) used across Probhat Feri's keyboard layout and sharded assets.
         */
        fun normalizeBanglaForDict(text: String): String {
            var needsNorm = false
            for (ch in text) {
                if (ch == '\u09DC' || ch == '\u09DD' || ch == '\u09DF') {
                    needsNorm = true
                    break
                }
            }
            if (!needsNorm) return text
            val sb = StringBuilder(text.length + 2)
            for (ch in text) {
                when (ch) {
                    '\u09DC' -> sb.append('\u09A1').append('\u09BC')
                    '\u09DD' -> sb.append('\u09A2').append('\u09BC')
                    '\u09DF' -> sb.append('\u09AF').append('\u09BC')
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun normalizeShardId(rawId: String): String {
            val fileOnly = rawId.trim().substringAfterLast('/')
            val trimmed = if (fileOnly.endsWith(".json", ignoreCase = true)) {
                fileOnly.dropLast(5)
            } else {
                fileOnly
            }
            return if (trimmed.equals(OTHER_SHARD_ID, ignoreCase = true)) {
                OTHER_SHARD_ID
            } else {
                trimmed.uppercase(Locale.US)
            }
        }

        fun toBanglaShardHex(word: String): String? {
            val normalized = normalizeBanglaForDict(word)
            val first = normalized.firstOrNull() ?: return null
            if (first.code !in 0x0980..0x09FF) return null
            return String.format(Locale.US, "%04X", first.code)
        }

        fun resolveBanglaShardId(word: String, allowOtherFallback: Boolean = false): String? {
            toBanglaShardHex(word)?.let { return it }
            return if (allowOtherFallback && word.isNotEmpty()) OTHER_SHARD_ID else null
        }

        fun resolveEnglishShardId(word: String, allowOtherFallback: Boolean = false): String? {
            val first = word.firstOrNull() ?: return null
            val lower = first.lowercaseChar()
            if (lower in 'a'..'z') {
                return String.format(Locale.US, "%04X", lower.code)
            }
            return if (allowOtherFallback) OTHER_SHARD_ID else null
        }

        fun resolveShardId(
            word: String,
            language: KeyboardLanguage,
            allowOtherFallback: Boolean = false
        ): String? {
            return when (language) {
                KeyboardLanguage.BENGALI -> resolveBanglaShardId(word, allowOtherFallback)
                KeyboardLanguage.ENGLISH -> resolveEnglishShardId(word, allowOtherFallback)
            }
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
                val normalized = normalizeBanglaForDict(word)
                if (normalized.firstOrNull() == '\u200D' || normalized.lastOrNull() == '\u200D') {
                    return false
                }
                var bengaliCount = 0
                var prevWasZwj = false
                for (ch in normalized) {
                    if (ch == '\u200D') {
                        if (prevWasZwj) return false
                        prevWasZwj = true
                    } else if (ch.code in 0x0980..0x09FF) {
                        bengaliCount++
                        prevWasZwj = false
                    } else {
                        return false
                    }
                }
                if (bengaliCount < 3) return false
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
         * Zero-allocation check for Optimal String Alignment edit distance == 1
         * (1 insertion, 1 deletion, 1 substitution, or 1 adjacent transposition).
         */
        fun isEditDistanceOne(a: String, b: String): Boolean {
            val n = a.length
            val m = b.length
            if (kotlin.math.abs(n - m) > 1) return false
            if (n == m) {
                var firstDiff = -1
                var secondDiff = -1
                for (i in 0 until n) {
                    if (a[i] != b[i]) {
                        if (firstDiff == -1) {
                            firstDiff = i
                        } else if (secondDiff == -1) {
                            secondDiff = i
                        } else {
                            return false
                        }
                    }
                }
                if (firstDiff == -1) return false
                if (secondDiff == -1) return true
                return secondDiff == firstDiff + 1 &&
                    a[firstDiff] == b[secondDiff] &&
                    a[secondDiff] == b[firstDiff]
            }
            val shorter = if (n < m) a else b
            val longer = if (n < m) b else a
            var i = 0
            var j = 0
            var skipped = false
            while (i < shorter.length && j < longer.length) {
                if (shorter[i] == longer[j]) {
                    i++
                    j++
                } else if (skipped) {
                    return false
                } else {
                    skipped = true
                    j++
                }
            }
            return true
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
