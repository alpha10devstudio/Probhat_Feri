package com.alpha10.probhatferi

import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.typing.DictionaryRepository
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.PersonalizedMemoryStore
import com.alpha10.probhatferi.typing.StreamingDictionaryParser
import com.alpha10.probhatferi.typing.WordSuggestionEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets

class DictionaryAndSuggestionTest {

    @After
    fun tearDown() {
        WordSuggestionEngine.attachRepositories(null, null)
    }

    private fun openWorkspaceAsset(assetPath: String): java.io.InputStream? {
        val candidates = listOf(
            File("src/main/assets/$assetPath"),
            File("app/src/main/assets/$assetPath")
        )
        val file = candidates.firstOrNull { it.exists() && it.isFile } ?: return null
        return file.inputStream()
    }

    // 1. Bangla Dictionary Lookup (sharded index + hex shard + precomposed nukta normalization)
    @Test
    fun scenario01_banglaShardedDictionaryLookupAndNormalization() {
        val indexStream = openWorkspaceAsset(DictionaryRepository.BANGLA_INDEX_ASSET_PATH)
        assertNotNull("Bangla index.json should exist in assets", indexStream)
        val indexFiles = indexStream!!.use { StreamingDictionaryParser.parseIndexFiles(it) }
        assertTrue(indexFiles.contains("0995"))
        assertTrue(indexFiles.contains("0985"))
        assertTrue(indexFiles.contains("09AC"))

        val repo = DictionaryRepository(
            openStream = ::openWorkspaceAsset,
            asyncExecutor = null
        )
        assertTrue(repo.loadBanglaShardBlocking("0995"))
        assertTrue(repo.loadBanglaShardBlocking("09AC"))

        assertTrue(repo.isKnownWord("করে", KeyboardLanguage.BENGALI))
        assertTrue(repo.isKnownWord("বাংলাদেশ", KeyboardLanguage.BENGALI))
        // Precomposed nukta characters (ড়/ঢ়/য়) normalize cleanly to decomposed shard entries
        assertEquals("ব\u09A1\u09BC", DictionaryRepository.normalizeBanglaForDict("বড়"))
        assertEquals("ব\u09A1\u09BC", DictionaryRepository.normalizeBanglaForDict("ব\u09DC"))
        assertTrue(repo.isKnownWord("ব\u09DC", KeyboardLanguage.BENGALI))
        assertTrue(repo.isKnownWord("বা\u09DCি", KeyboardLanguage.BENGALI))
    }

    // 2. English Dictionary Lookup (sharded index + hex shards)
    @Test
    fun scenario02_englishShardedDictionaryLookup() {
        val indexStream = openWorkspaceAsset(DictionaryRepository.ENGLISH_INDEX_ASSET_PATH)
        assertNotNull("English index.json should exist in assets", indexStream)
        val indexFiles = indexStream!!.use { StreamingDictionaryParser.parseIndexFiles(it) }
        assertEquals(26, indexFiles.size)
        assertTrue(indexFiles.contains("0061"))
        assertTrue(indexFiles.contains("006B"))
        assertTrue(indexFiles.contains("0074"))
        assertTrue(indexFiles.contains("007A"))

        val repo = DictionaryRepository(
            openStream = ::openWorkspaceAsset,
            asyncExecutor = null
        )
        assertTrue(repo.loadEnglishShardBlocking("006B"))
        assertTrue(repo.loadEnglishShardBlocking("0074"))

        assertTrue(repo.isKnownWord("keyboard", KeyboardLanguage.ENGLISH))
        assertTrue(repo.isKnownWord("Keyboard", KeyboardLanguage.ENGLISH))
        assertTrue(repo.isKnownWord("the", KeyboardLanguage.ENGLISH))
        assertFalse(repo.isKnownWord("zxqvnotaword", KeyboardLanguage.ENGLISH))
    }

    // 3. Bangla Autocorrect (sharded bangla/out/autocorrect + corpus noise override + valid word guard)
    @Test
    fun scenario03_banglaShardedAutocorrectAndValidWordProtection() {
        val acIndexStream = openWorkspaceAsset(DictionaryRepository.BANGLA_AUTOCORRECT_INDEX_ASSET_PATH)
        assertNotNull("Bangla autocorrect index.json should exist in assets", acIndexStream)
        val acIndex = acIndexStream!!.use { StreamingDictionaryParser.parseIndexFiles(it) }
        assertTrue(acIndex.contains("09A7"))
        assertTrue(acIndex.contains("09AC"))

        val repo = DictionaryRepository(
            openStream = ::openWorkspaceAsset,
            asyncExecutor = null
        )
        assertTrue(repo.loadBanglaShardBlocking("09A7"))
        assertTrue(repo.loadBanglaShardBlocking("09AC"))
        assertTrue(repo.loadBanglaShardBlocking("0995"))
        assertTrue(repo.loadBanglaShardBlocking("09AD"))
        assertTrue(repo.loadBanglaAutocorrectShardBlocking("09A7"))
        assertTrue(repo.loadBanglaAutocorrectShardBlocking("09AC"))
        assertTrue(repo.loadBanglaAutocorrectShardBlocking("0995"))
        assertTrue(repo.loadBanglaAutocorrectShardBlocking("09AD"))

        // Clear Bangla typos (including corpus-noise typo 'বালাদেশ' < 100k freq) resolve accurately
        assertEquals("ধন্যবাদ", repo.findAutoCorrection("ধন্যবদ", KeyboardLanguage.BENGALI))
        assertEquals("বাংলাদেশ", repo.findAutoCorrection("বংলাদেশ", KeyboardLanguage.BENGALI))
        assertEquals("বাংলাদেশ", repo.findAutoCorrection("বালাদেশ", KeyboardLanguage.BENGALI))

        // Verified Bangla words (>= 100k freq) must NEVER be overridden
        assertNull(repo.findAutoCorrection("বাংলাদেশ", KeyboardLanguage.BENGALI))
        assertNull(repo.findAutoCorrection("ধন্যবাদ", KeyboardLanguage.BENGALI))
        assertNull(repo.findAutoCorrection("বই", KeyboardLanguage.BENGALI))
        assertNull(repo.findAutoCorrection("করেছ", KeyboardLanguage.BENGALI))
        assertNull(repo.findAutoCorrection("ভালবাসা", KeyboardLanguage.BENGALI))
    }

    // 4. English Autocorrect (sharded english/out/autocorrect + _other.json + case + protection)
    @Test
    fun scenario04_englishShardedAutocorrectAndOtherShardAndProtection() {
        val acIndexStream = openWorkspaceAsset(DictionaryRepository.ENGLISH_AUTOCORRECT_INDEX_ASSET_PATH)
        assertNotNull("English autocorrect index.json should exist in assets", acIndexStream)
        val acIndex = acIndexStream!!.use { StreamingDictionaryParser.parseIndexFiles(it) }
        assertTrue(acIndex.contains(DictionaryRepository.OTHER_SHARD_ID))
        assertTrue(acIndex.contains("006B"))
        assertTrue(acIndex.contains("0074"))

        val repo = DictionaryRepository(
            openStream = ::openWorkspaceAsset,
            asyncExecutor = null
        )
        assertTrue(repo.loadEnglishShardBlocking("006B"))
        assertTrue(repo.loadEnglishShardBlocking("0074"))
        assertTrue(repo.loadEnglishShardBlocking("0077"))
        assertTrue(repo.loadEnglishShardBlocking("0079"))
        assertTrue(repo.loadEnglishAutocorrectShardBlocking("006B"))
        assertTrue(repo.loadEnglishAutocorrectShardBlocking("0074"))
        assertTrue(repo.loadEnglishAutocorrectShardBlocking("0077"))
        assertTrue(repo.loadEnglishAutocorrectShardBlocking("0079"))
        assertTrue(repo.loadEnglishAutocorrectShardBlocking(DictionaryRepository.OTHER_SHARD_ID))

        // Missing letter, transposition, extra letter, case preservation, contraction, _other shard
        assertEquals("keyboard", repo.findAutoCorrection("keybord", KeyboardLanguage.ENGLISH))
        assertEquals("keyboard", repo.findAutoCorrection("keyborad", KeyboardLanguage.ENGLISH))
        assertEquals("keyboard", repo.findAutoCorrection("keyboaard", KeyboardLanguage.ENGLISH))
        assertEquals("the", repo.findAutoCorrection("teh", KeyboardLanguage.ENGLISH))
        assertEquals("The", repo.findAutoCorrection("Teh", KeyboardLanguage.ENGLISH))
        assertEquals("world", repo.findAutoCorrection("wrold", KeyboardLanguage.ENGLISH))
        assertEquals("y'all", repo.findAutoCorrection("yall", KeyboardLanguage.ENGLISH))
        assertEquals("y'all", repo.findAutoCorrection("'all", KeyboardLanguage.ENGLISH))

        // Valid words, acronyms, digits, and emails must never be auto-corrected
        assertNull(repo.findAutoCorrection("keyboard", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("the", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("ill", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("wont", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("BTRC", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("1234", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("user@test.com", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("x1y", KeyboardLanguage.ENGLISH))
    }

    // 5. Bangla Word Suggestion (ranking + prefix + deduplication)
    @Test
    fun scenario05_banglaWordSuggestionsAreRankedAndDeduplicated() {
        val repo = DictionaryRepository(openStream = ::openWorkspaceAsset, asyncExecutor = null)
        repo.loadBanglaShardBlocking("0995")
        val store = PersonalizedMemoryStore()
        store.recordCommittedWord("করুণা", null, KeyboardLanguage.BENGALI)
        WordSuggestionEngine.attachRepositories(repo, store)

        val matches = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "কর",
            language = KeyboardLanguage.BENGALI,
            limit = 5,
            personalizedEnabled = true,
            autoCorrectEnabled = true,
            allowPersonalized = true,
            allowAutoCorrect = true
        )
        assertTrue(matches.isNotEmpty())
        assertEquals("করুণা", matches.first())
        assertTrue(matches.contains("করে"))
        assertEquals(matches.size, matches.distinct().size)
    }

    // 6. English Word Suggestion (prefix + case style + deduplication)
    @Test
    fun scenario06_englishWordSuggestionsPreserveCaseAndDeduplicate() {
        val repo = DictionaryRepository(openStream = ::openWorkspaceAsset, asyncExecutor = null)
        repo.loadEnglishShardBlocking("006B")
        val store = PersonalizedMemoryStore()
        store.recordCommittedWord("keyboardist", null, KeyboardLanguage.ENGLISH)
        WordSuggestionEngine.attachRepositories(repo, store)

        val lower = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "keyb",
            language = KeyboardLanguage.ENGLISH,
            limit = 5
        )
        assertTrue(lower.contains("keyboard"))
        assertEquals(lower.size, lower.distinctBy { it.lowercase() }.size)

        val title = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "Keyb",
            language = KeyboardLanguage.ENGLISH,
            limit = 5
        )
        assertTrue(title.contains("Keyboard"))
        assertEquals(title.size, title.distinctBy { it.lowercase() }.size)
    }

    // 7. Bangla Next-Word Prediction (learned bigrams + built-in priors + punctuation starters)
    @Test
    fun scenario07_banglaNextWordPredictionAndPunctuationStarters() {
        val store = PersonalizedMemoryStore()
        store.recordCommittedWord("প্রভাতফেরী", "আমার", KeyboardLanguage.BENGALI)
        WordSuggestionEngine.attachRepositories(null, store)

        val afterAmar = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "আমার ",
            language = KeyboardLanguage.BENGALI,
            limit = 3
        )
        assertEquals("প্রভাতফেরী", afterAmar.first())

        val afterDhonnobad = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "ধন্যবাদ ",
            language = KeyboardLanguage.BENGALI,
            limit = 3
        )
        assertTrue(afterDhonnobad.isNotEmpty())
        assertFalse(afterDhonnobad.contains("ধন্যবাদ"))

        val afterQuestion = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "কেমন আছো? ",
            language = KeyboardLanguage.BENGALI,
            limit = 3
        )
        assertEquals(listOf("হ্যাঁ", "না", "আমি"), afterQuestion)
    }

    // 8. English Next-Word Prediction (learned bigrams + built-in priors + punctuation starters)
    @Test
    fun scenario08_englishNextWordPredictionAndPunctuationStarters() {
        val store = PersonalizedMemoryStore()
        store.recordCommittedWord("keyboard", "great", KeyboardLanguage.ENGLISH)
        WordSuggestionEngine.attachRepositories(null, store)

        val afterGreat = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "great ",
            language = KeyboardLanguage.ENGLISH,
            limit = 3
        )
        assertEquals("keyboard", afterGreat.first())

        val afterThank = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "thank ",
            language = KeyboardLanguage.ENGLISH,
            limit = 3
        )
        assertTrue(afterThank.contains("you"))

        val afterComma = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "hello, ",
            language = KeyboardLanguage.ENGLISH,
            limit = 3
        )
        assertEquals(listOf("and", "but", "so"), afterComma)
    }

    // 9. Language Switching Test (Bangla <-> English)
    @Test
    fun scenario09_languageSwitchingProducesCleanContextSensitiveSuggestions() {
        val repo = DictionaryRepository(openStream = ::openWorkspaceAsset, asyncExecutor = null)
        repo.loadBanglaShardBlocking("0986")
        repo.loadEnglishShardBlocking("0068")
        WordSuggestionEngine.attachRepositories(repo, null)

        val bn = WordSuggestionEngine.suggestContextual("আম", KeyboardLanguage.BENGALI, limit = 3)
        assertTrue(bn.isNotEmpty())
        assertTrue(bn.all { word -> word.any { it.code in 0x0980..0x09FF } })

        val en = WordSuggestionEngine.suggestContextual("hel", KeyboardLanguage.ENGLISH, limit = 3)
        assertTrue(en.isNotEmpty())
        assertTrue(en.contains("hello"))
        assertTrue(en.all { word -> word.any { it in 'a'..'z' || it in 'A'..'Z' } })
    }

    // 10. Missing / Invalid / Malformed JSON Shard Handling
    @Test
    fun scenario10_missingOrMalformedShardsFailGracefullyWithoutCrashing() {
        val brokenRepo = DictionaryRepository(
            openStream = { path ->
                if (path == DictionaryRepository.BANGLA_INDEX_ASSET_PATH ||
                    path == "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/09AC.json"
                ) {
                    ByteArrayInputStream("{ invalid json !!!".toByteArray(StandardCharsets.UTF_8))
                } else {
                    null
                }
            },
            asyncExecutor = null
        )

        assertTrue(brokenRepo.loadBanglaIndexBlocking().isEmpty())
        assertFalse(brokenRepo.loadBanglaShardBlocking("09AC"))
        assertFalse(brokenRepo.loadBanglaAutocorrectShardBlocking("09AC"))
        assertFalse(brokenRepo.loadEnglishShardBlocking("006B"))
        assertNull(brokenRepo.findAutoCorrection("বাংলাদেশ", KeyboardLanguage.BENGALI))
        assertTrue(brokenRepo.suggestPrefix("বা", KeyboardLanguage.BENGALI, 3).isEmpty())
    }

    // 11. Empty Input & Rapid Prefix Typing
    @Test
    fun scenario11_emptyInputAndRapidPrefixTypingRemainStableAndDeduplicated() {
        val repo = DictionaryRepository(openStream = ::openWorkspaceAsset, asyncExecutor = null)
        repo.loadEnglishShardBlocking("006B")
        WordSuggestionEngine.attachRepositories(repo, null)

        val emptyBn = WordSuggestionEngine.suggestContextual("", KeyboardLanguage.BENGALI, limit = 3)
        assertEquals(listOf("আমি", "কেমন", "ধন্যবাদ"), emptyBn)

        val emptyEn = WordSuggestionEngine.suggestContextual(null, KeyboardLanguage.ENGLISH, limit = 3)
        assertEquals(listOf("I", "Hello", "Thanks"), emptyEn)

        for (prefix in listOf("k", "ke", "key", "keyb", "keybo", "keyboa", "keyboar")) {
            val out = WordSuggestionEngine.suggestContextual(prefix, KeyboardLanguage.ENGLISH, limit = 3)
            assertTrue("Expected suggestions for $prefix", out.isNotEmpty())
            assertTrue(out.size <= 3)
            assertEquals(out.size, out.distinctBy { it.lowercase() }.size)
        }
    }

    // 12. Cache Eviction, Personalized Store & Privacy Guards
    @Test
    fun scenario12_lruCacheBoundsPersonalizedStoreAndPrivacyGuards() {
        val syntheticRepo = DictionaryRepository(
            openStream = { path ->
                if (path.endsWith("/index.json")) {
                    val files = (0x0985..0x0998).joinToString(",") { "\"${String.format("%04X", it)}\"" }
                    ByteArrayInputStream("""{"meta":{"files":[$files]}}""".toByteArray(StandardCharsets.UTF_8))
                } else {
                    val cp = path.substringAfterLast('/').removeSuffix(".json").toIntOrNull(16)
                    if (cp != null) {
                        val ch = cp.toChar()
                        val json = """{"exact":{"${ch}ক":100500},"prefix":{"$ch":["${ch}ক"]}}"""
                        ByteArrayInputStream(json.toByteArray(StandardCharsets.UTF_8))
                    } else null
                }
            },
            asyncExecutor = null
        )

        for (cp in 0x0985..0x0998) {
            assertTrue(syntheticRepo.loadBanglaShardBlocking(String.format("%04X", cp)))
        }
        // Cache must stay strictly bounded at <= 10 shards despite loading 20 distinct shards
        assertTrue(syntheticRepo.cacheStats().banglaDictCached <= 10)

        // Personalized store CRUD + round-trip
        val store = PersonalizedMemoryStore()
        assertTrue(store.recordCommittedWord("প্রভাতফেরী", "আমার", KeyboardLanguage.BENGALI, 100L))
        assertTrue(store.recordCommittedWord("প্রভাতফেরী", "আমার", KeyboardLanguage.BENGALI, 200L))
        val restored = PersonalizedMemoryStore(store.toJsonString())
        assertEquals(listOf("প্রভাতফেরী"), restored.suggestPrefix("প্রভা", KeyboardLanguage.BENGALI, 3))
        assertTrue(restored.editWord(KeyboardLanguage.BENGALI, "প্রভাতফেরী", "প্রভাতবেলা", listOf("সকাল", "আলো")))
        assertTrue(restored.isKnownUserWord("প্রভাতবেলা", KeyboardLanguage.BENGALI))
        assertTrue(restored.deleteWord(KeyboardLanguage.BENGALI, "প্রভাতবেলা"))
        restored.resetAll()
        assertTrue(restored.getEntriesSnapshot().isEmpty())

        // Privacy guards block OTP/PIN/card/email/URL and toggle enforcement
        assertFalse(store.recordCommittedWord("482910", null, KeyboardLanguage.ENGLISH))
        assertFalse(store.recordCommittedWord("১২৩৪৫৬", null, KeyboardLanguage.BENGALI))
        assertFalse(store.recordCommittedWord("test@example.com", null, KeyboardLanguage.ENGLISH))
        assertTrue(InputConnectionHelper.containsSensitiveFieldHint("enter otp"))
        assertTrue(InputConnectionHelper.containsSensitiveFieldHint("ওটিপি কোড"))
        assertFalse(InputConnectionHelper.containsSensitiveFieldHint("write a message"))

        val otpProfile = InputConnectionHelper.EditorProfile(isOtpPinOrCard = true)
        assertFalse(otpProfile.allowPersonalizedLearning)
        assertFalse(otpProfile.allowAutoCorrect)

        val defaults = KeyboardSettings()
        assertTrue(defaults.personalizedSuggestionsEnabled)
        assertTrue(defaults.autoCorrectEnabled)
    }

    // 13. Bangla Corpus-Noise Override (100k..104k verified target) & Same-Shard Fallback
    @Test
    fun scenario13_banglaCorpusNoiseOverrideAndSameShardFallbackWorkReliably() {
        val syntheticRepo = DictionaryRepository(
            openStream = { path ->
                when (path) {
                    DictionaryRepository.BANGLA_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["09AC","0995"]}}""".toByteArray(StandardCharsets.UTF_8))
                    DictionaryRepository.BANGLA_AUTOCORRECT_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["09AC","0995"]}}""".toByteArray(StandardCharsets.UTF_8))
                    "${DictionaryRepository.BANGLA_OUT_DIR}/09AC.json" ->
                        ByteArrayInputStream(
                            """{
                                "exact":{"বাংলাদেশ":102500,"বংলাদেশ":42,"বালাদেশ":18,"বই":110000},
                                "prefix":{"বা":["বাংলাদেশ"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/09AC.json" ->
                        // Deliberately omits 'বংলাদেশ' -> 'বাংলাদেশ' and only maps 'বলাদেশ' -> 'বালাদেশ'
                        ByteArrayInputStream(
                            """{
                                "autocorrect":{"বলাদেশ":["বালাদেশ"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_OUT_DIR}/0995.json" ->
                        ByteArrayInputStream(
                            """{
                                "exact":{"করেছ":100100,"করেছে":150000,"কলম":101000,"কলম্ব":15},
                                "prefix":{"ক":["করেছ","করেছে","কলম"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/0995.json" ->
                        ByteArrayInputStream(
                            """{
                                "autocorrect":{"করেছ":["করেছে"],"কলম":["কলম্ব"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    else -> null
                }
            },
            asyncExecutor = null
        )

        assertTrue(syntheticRepo.loadBanglaShardBlocking("09AC"))
        assertTrue(syntheticRepo.loadBanglaAutocorrectShardBlocking("09AC"))
        assertTrue(syntheticRepo.loadBanglaShardBlocking("0995"))
        assertTrue(syntheticRepo.loadBanglaAutocorrectShardBlocking("0995"))

        // Verified target >= 100k (even < 105k) overrides corpus-noise typo via same-shard distance-1 fallback
        assertEquals("বাংলাদেশ", syntheticRepo.findAutoCorrection("বংলাদেশ", KeyboardLanguage.BENGALI))
        assertEquals("বাংলাদেশ", syntheticRepo.findAutoCorrection("বালাদেশ", KeyboardLanguage.BENGALI))

        // Verified Bangla words (>= 100k) remain strictly protected
        assertNull(syntheticRepo.findAutoCorrection("বাংলাদেশ", KeyboardLanguage.BENGALI))
        assertNull(syntheticRepo.findAutoCorrection("করেছ", KeyboardLanguage.BENGALI))

        // Unverified corpus-noise word (< 100k) cannot override at distance 2 or overwrite verified word
        assertNull(syntheticRepo.findAutoCorrection("কলম", KeyboardLanguage.BENGALI))
    }

    // 14. Cross-Shard Autocorrect Lookup & Zero-Allocation Edit-Distance-1 Verification
    @Test
    fun scenario14_crossShardLookupAndEditDistanceOneMatcher() {
        assertTrue(DictionaryRepository.isEditDistanceOne("বংলাদেশ", "বাংলাদেশ"))
        assertTrue(DictionaryRepository.isEditDistanceOne("ধন্যবদ", "ধন্যবাদ"))
        assertTrue(DictionaryRepository.isEditDistanceOne("teh", "the"))
        assertTrue(DictionaryRepository.isEditDistanceOne("keybord", "keyboard"))
        assertTrue(DictionaryRepository.isEditDistanceOne("keyboaard", "keyboard"))
        assertFalse(DictionaryRepository.isEditDistanceOne("abc", "abc"))
        assertFalse(DictionaryRepository.isEditDistanceOne("ab", "abcd"))

        val crossShardRepo = DictionaryRepository(
            openStream = { path ->
                when (path) {
                    DictionaryRepository.BANGLA_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["0982","09AC"]}}""".toByteArray(StandardCharsets.UTF_8))
                    DictionaryRepository.BANGLA_AUTOCORRECT_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["0982","09AC"]}}""".toByteArray(StandardCharsets.UTF_8))
                    "${DictionaryRepository.BANGLA_OUT_DIR}/0982.json" ->
                        ByteArrayInputStream("""{"exact":{"ংংলা":5},"prefix":{}}""".toByteArray(StandardCharsets.UTF_8))
                    "${DictionaryRepository.BANGLA_OUT_DIR}/09AC.json" ->
                        ByteArrayInputStream("""{"exact":{"বাংলাদেশ":120000},"prefix":{"বা":["বাংলাদেশ"]}}""".toByteArray(StandardCharsets.UTF_8))
                    "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/0982.json" ->
                        ByteArrayInputStream("""{"autocorrect":{"ংলাদেশ":["বাংলাদেশ"]}}""".toByteArray(StandardCharsets.UTF_8))
                    "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/09AC.json" ->
                        ByteArrayInputStream("""{"autocorrect":{"বংলাদেশ":["বাংলাদেশ"]}}""".toByteArray(StandardCharsets.UTF_8))
                    else -> null
                }
            },
            asyncExecutor = null
        )

        // Missing leading consonant triggers cross-shard autocorrect lookup without preloading 09AC
        assertEquals("বাংলাদেশ", crossShardRepo.findAutoCorrection("ংলাদেশ", KeyboardLanguage.BENGALI))
        assertEquals(120000, crossShardRepo.wordFrequency("বাংলাদেশ", KeyboardLanguage.BENGALI))
    }

    // 15. Ultra-Rare Wikipedia Corpus Noise (100,000..100,014) Override vs Verified Word (>= 100,015) Protection
    @Test
    fun scenario15_banglaUltraRareCorpusNoiseOverrideRespectsVerifiedBoundary() {
        val repo = DictionaryRepository(
            openStream = { path ->
                when (path) {
                    DictionaryRepository.BANGLA_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["09AC","0995"]}}""".toByteArray(StandardCharsets.UTF_8))
                    DictionaryRepository.BANGLA_AUTOCORRECT_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["09AC","0995"]}}""".toByteArray(StandardCharsets.UTF_8))
                    "${DictionaryRepository.BANGLA_OUT_DIR}/09AC.json" ->
                        ByteArrayInputStream(
                            """{
                                "exact":{"বংলাদেশ":100005,"বাংলাদেশ":243634,"বংলদেশ":100004,"বংলাদশ":100003},
                                "prefix":{"বা":["বাংলাদেশ"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/09AC.json" ->
                        ByteArrayInputStream(
                            """{
                                "autocorrect":{"বংলাদেশ":["বাংলাদেশ"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_OUT_DIR}/0995.json" ->
                        ByteArrayInputStream(
                            """{
                                "exact":{"করেছ":100020,"করেছে":168448,"করুন":100008,"করুণ":110000},
                                "prefix":{"ক":["করেছ","করেছে"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/0995.json" ->
                        ByteArrayInputStream(
                            """{
                                "autocorrect":{"করেছ":["করেছে"],"করুন":["করুণ"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    else -> null
                }
            },
            asyncExecutor = null
        )

        assertTrue(repo.loadBanglaShardBlocking("09AC"))
        assertTrue(repo.loadBanglaAutocorrectShardBlocking("09AC"))
        assertTrue(repo.loadBanglaShardBlocking("0995"))
        assertTrue(repo.loadBanglaAutocorrectShardBlocking("0995"))

        // Ultra-rare corpus typo (100,005 < 100,015) with dominant distance-1 target (>= 120,000) resolves cleanly
        assertEquals("বাংলাদেশ", repo.findAutoCorrection("বংলাদেশ", KeyboardLanguage.BENGALI))
        // Non-dominant (< 120,000) target cannot override even an ultra-rare word
        assertNull(repo.findAutoCorrection("করুন", KeyboardLanguage.BENGALI))
        // Verified words (>= 100,015) remain strictly protected even when target is >= 120,000
        assertNull(repo.findAutoCorrection("করেছ", KeyboardLanguage.BENGALI))
    }

    // 16. Bengali র + ZWJ + ্ + য (double-hasanta র‍্য) Word Prefix Detection, Suggestions, Personalized Learning & Autocorrect Guard
    @Test
    fun scenario16_raHasantaYaZwjWorksAcrossSuggestionsPersonalizedLearningAndAutoCorrect() {
        val raYa = "\u09B0\u200D\u09CD\u09AF"
        val raYam = "\u09B0\u200D\u09CD\u09AF\u09BE\u09AE" // র‍্যাম
        val raYak = "\u09B0\u200D\u09CD\u09AF\u09BE\u0995" // র‍্যাক
        val raYali = "\u09B0\u200D\u09CD\u09AF\u09BE\u09B2\u09BF" // র‍্যালি
        val raYab = "\u09B0\u200D\u09CD\u09AF\u09BE\u09AC" // র‍্যাব
        val raYabNoZwj = "\u09B0\u09CD\u09AF\u09BE\u09AC"

        // 1. Prefix extraction preserves full word across ZWJ (never breaks at \u200D to "যাম")
        assertEquals(raYa, WordSuggestionEngine.extractActivePrefix(raYa, KeyboardLanguage.BENGALI))
        assertEquals(raYam, WordSuggestionEngine.extractActivePrefix(raYam, KeyboardLanguage.BENGALI))
        assertEquals(raYam, WordSuggestionEngine.extractActivePrefix("আমার $raYam", KeyboardLanguage.BENGALI))
        assertEquals(
            "আমার",
            WordSuggestionEngine.extractPreviousWordBeforeActivePrefix("আমার $raYam", KeyboardLanguage.BENGALI)
        )
        assertEquals(
            raYam,
            WordSuggestionEngine.extractPreviousWordBeforeActivePrefix("$raYam ", KeyboardLanguage.BENGALI)
        )

        // 2. Emoji ZWJ sequences do NOT leak \u200D into Bengali prefixes
        assertEquals("", WordSuggestionEngine.extractActivePrefix("👨\u200D👩", KeyboardLanguage.BENGALI))
        assertEquals("ক", WordSuggestionEngine.extractActivePrefix("👨\u200Dক", KeyboardLanguage.BENGALI))

        // 3. Dictionary suggestions NEVER match "যামিনী"/"যামী" when cursor has "র‍্যাম"
        val raYabSur = "${raYab}\u099F\u09BE"
        val raYabSurNoZwj = "${raYabNoZwj}\u099F\u09BE"
        val syntheticRepo = DictionaryRepository(
            openStream = { path ->
                when (path) {
                    DictionaryRepository.BANGLA_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["09AF","09B0"]}}""".toByteArray(StandardCharsets.UTF_8))
                    DictionaryRepository.BANGLA_AUTOCORRECT_INDEX_ASSET_PATH ->
                        ByteArrayInputStream("""{"meta":{"files":["09B0"]}}""".toByteArray(StandardCharsets.UTF_8))
                    "${DictionaryRepository.BANGLA_OUT_DIR}/09AF.json" ->
                        ByteArrayInputStream(
                            """{
                                "exact":{"যামিনী":150000,"যামী":140000,"যামাখশারী":130000},
                                "prefix":{"যাম":["যামিনী","যামী","যামাখশারী"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_OUT_DIR}/09B0.json" ->
                        ByteArrayInputStream(
                            """{
                                "exact":{"$raYabNoZwj":180000,"$raYabSurNoZwj":180000,"$raYam":125000,"$raYak":120000,"$raYali":130000},
                                "prefix":{"${raYa}":["$raYali","$raYam","$raYak"],"$raYam":["$raYam"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    "${DictionaryRepository.BANGLA_AUTOCORRECT_DIR}/09B0.json" ->
                        ByteArrayInputStream(
                            """{
                                "autocorrect":{"$raYab":["$raYabNoZwj"],"$raYabSur":["$raYabSurNoZwj"]}
                            }""".toByteArray(StandardCharsets.UTF_8)
                        )
                    else -> null
                }
            },
            asyncExecutor = null
        )
        assertTrue(syntheticRepo.loadBanglaShardBlocking("09AF"))
        assertTrue(syntheticRepo.loadBanglaShardBlocking("09B0"))
        assertTrue(syntheticRepo.loadBanglaAutocorrectShardBlocking("09B0"))

        val store = PersonalizedMemoryStore()
        WordSuggestionEngine.attachRepositories(syntheticRepo, store)

        val suggestionsForRaYaa = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "${raYa}\u09BE",
            language = KeyboardLanguage.BENGALI,
            limit = 3
        )
        assertFalse(suggestionsForRaYaa.contains("যামিনী"))
        assertFalse(suggestionsForRaYaa.contains("যামী"))
        assertTrue(suggestionsForRaYaa.contains(raYam))
        assertTrue(suggestionsForRaYaa.contains(raYali))

        val suggestionsForRaYam = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = raYam,
            language = KeyboardLanguage.BENGALI,
            limit = 3
        )
        assertFalse(suggestionsForRaYam.contains("যামিনী"))
        assertFalse(suggestionsForRaYam.contains("যামী"))
        assertFalse(suggestionsForRaYam.contains("যামাখশারী"))

        // 4. Autocorrect permits valid র‍্য words and NEVER strips ZWJ into corpus-unjoined variants
        assertTrue(DictionaryRepository.isEligibleForAutoCorrect(raYam, KeyboardLanguage.BENGALI))
        assertTrue(DictionaryRepository.isEligibleForAutoCorrect(raYab, KeyboardLanguage.BENGALI))
        assertFalse(DictionaryRepository.isEligibleForAutoCorrect("\u200Dকখ", KeyboardLanguage.BENGALI))
        assertFalse(DictionaryRepository.isEligibleForAutoCorrect("ক\u200D\u200Dখ", KeyboardLanguage.BENGALI))
        assertFalse(
            syntheticRepo.findAutoCorrectionCandidates(raYab, KeyboardLanguage.BENGALI, limit = 5)
                .contains(raYabNoZwj)
        )
        assertNull(syntheticRepo.findAutoCorrection(raYabSur, KeyboardLanguage.BENGALI))

        // 5. Suggestion tap replacement removes the full active prefix cleanly (no orphan "র\u200D\u09CD")
        val partialPrefix = WordSuggestionEngine.extractActivePrefix("${raYa}\u09BE", KeyboardLanguage.BENGALI)
        assertEquals("${raYa}\u09BE", partialPrefix)
        val buffer = StringBuilder("আমার $partialPrefix")
        buffer.replace(buffer.length - partialPrefix.length, buffer.length, raYali)
        assertEquals("আমার $raYali", buffer.toString())

        // 6. Personalized store learns, serializes, predicts prefix, and predicts next word after র‍্যাম
        assertTrue(store.recordCommittedWord(raYam, "আমার", KeyboardLanguage.BENGALI, 1000L))
        assertTrue(store.recordCommittedWord(raYali, raYam, KeyboardLanguage.BENGALI, 2000L))
        val restored = PersonalizedMemoryStore(store.toJsonString())
        assertTrue(restored.isKnownUserWord(raYam, KeyboardLanguage.BENGALI))
        assertEquals(listOf(raYali, raYam), restored.suggestPrefix(raYam.take(5), KeyboardLanguage.BENGALI, 3))
        assertEquals(listOf(raYali), restored.suggestNextWords(raYam, KeyboardLanguage.BENGALI, 3, includePersonalized = true))
    }
}
