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

    @Test
    fun streamingParserReadsRealBanglaIndexAndShardAndEnglishDict() {
        val indexStream = openWorkspaceAsset(DictionaryRepository.BANGLA_INDEX_ASSET_PATH)
        assertNotNull("index.json should exist in assets", indexStream)
        val files = indexStream!!.use { StreamingDictionaryParser.parseBanglaIndexFiles(it) }
        assertTrue(files.contains("0995"))
        assertTrue(files.contains("0985"))

        val repo = DictionaryRepository(
            openStream = ::openWorkspaceAsset,
            asyncExecutor = null
        )
        assertTrue(repo.loadBanglaShardBlocking("0995"))
        assertTrue(repo.loadEnglishBlocking(includeAutocorrect = true))

        val bnMatches = repo.suggestPrefix("কর", KeyboardLanguage.BENGALI, limit = 5)
        assertTrue(bnMatches.contains("করে"))
        assertTrue(repo.isKnownWord("করে", KeyboardLanguage.BENGALI))

        val enMatches = repo.suggestPrefix("keyb", KeyboardLanguage.ENGLISH, limit = 5)
        assertTrue(enMatches.contains("keyboard"))
        assertTrue(repo.isKnownWord("keyboard", KeyboardLanguage.ENGLISH))
    }

    @Test
    fun symSpellAutoCorrectFixesTyposAndProtectsValidWordsAcronymsAndUrls() {
        val repo = DictionaryRepository(
            openStream = ::openWorkspaceAsset,
            asyncExecutor = null
        )
        assertTrue(repo.loadEnglishBlocking(includeAutocorrect = true))

        // Missing letter, transposition, extra letter, substitution
        assertEquals("keyboard", repo.findAutoCorrection("keybord", KeyboardLanguage.ENGLISH))
        assertEquals("keyboard", repo.findAutoCorrection("keyborad", KeyboardLanguage.ENGLISH))
        assertEquals("keyboard", repo.findAutoCorrection("keyboaard", KeyboardLanguage.ENGLISH))
        assertEquals("the", repo.findAutoCorrection("teh", KeyboardLanguage.ENGLISH))
        assertEquals("The", repo.findAutoCorrection("Teh", KeyboardLanguage.ENGLISH))
        assertEquals("world", repo.findAutoCorrection("wrold", KeyboardLanguage.ENGLISH))

        // Valid words, short acronyms, digits, and emails must never be auto-corrected
        assertNull(repo.findAutoCorrection("keyboard", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("the", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("BTRC", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("1234", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("user@test.com", KeyboardLanguage.ENGLISH))
        assertNull(repo.findAutoCorrection("x1y", KeyboardLanguage.ENGLISH))
    }

    @Test
    fun banglaAutocorrectWorksWhenProvidedAndFailsGracefullyWhenMissing() {
        val syntheticAutocorrect = """
            {
              "meta": {"lang": "bn"},
              "autocorrect": {
                "বাংলােদ": ["বাংলাদেশ"],
                "ামর": ["আমার"]
              }
            }
        """.trimIndent()

        val repoWithAc = DictionaryRepository(
            openStream = { path ->
                if (path == DictionaryRepository.BANGLA_AUTOCORRECT_ASSET_PATH) {
                    ByteArrayInputStream(syntheticAutocorrect.toByteArray(StandardCharsets.UTF_8))
                } else {
                    openWorkspaceAsset(path)
                }
            },
            asyncExecutor = null
        )
        repoWithAc.loadBanglaShardBlocking("09AC")
        repoWithAc.loadBanglaShardBlocking("0986")
        assertTrue(repoWithAc.loadBanglaAutocorrectBlocking())
        assertEquals("বাংলাদেশ", repoWithAc.findAutoCorrection("বাংলােদশ", KeyboardLanguage.BENGALI))

        // Missing autocorrect.json must never throw or crash
        val repoMissingAc = DictionaryRepository(
            openStream = { path ->
                if (path == DictionaryRepository.BANGLA_AUTOCORRECT_ASSET_PATH) null
                else openWorkspaceAsset(path)
            },
            asyncExecutor = null
        )
        assertFalse(repoMissingAc.loadBanglaAutocorrectBlocking())
        assertNull(repoMissingAc.findAutoCorrection("বাংলােদশ", KeyboardLanguage.BENGALI))
    }

    @Test
    fun personalizedStoreLearnsEditsDeletesResetsAndSerializesCleanly() {
        val store = PersonalizedMemoryStore()
        assertTrue(store.recordCommittedWord("প্রভাতফেরী", "আমার", KeyboardLanguage.BENGALI, 100L))
        assertTrue(store.recordCommittedWord("প্রভাতফেরী", "আমার", KeyboardLanguage.BENGALI, 200L))
        assertTrue(store.recordCommittedWord("alphadev", "hello", KeyboardLanguage.ENGLISH, 300L))

        val bnPrefix = store.suggestPrefix("প্রভা", KeyboardLanguage.BENGALI, 3)
        assertEquals(listOf("প্রভাতফেরী"), bnPrefix)

        val nextAfterAmar = store.suggestNextWords("আমার", KeyboardLanguage.BENGALI, 3, includePersonalized = true)
        assertEquals("প্রভাতফেরী", nextAfterAmar.first())

        // Round-trip JSON persistence
        val restored = PersonalizedMemoryStore(store.toJsonString())
        assertEquals(listOf("প্রভাতফেরী"), restored.suggestPrefix("প্রভা", KeyboardLanguage.BENGALI, 3))
        assertEquals("প্রভাতফেরী", restored.suggestNextWords("আমার", KeyboardLanguage.BENGALI, 3, true).first())

        // Edit word & next-word links
        assertTrue(
            restored.editWord(
                language = KeyboardLanguage.BENGALI,
                oldWord = "প্রভাতফেরী",
                newWordRaw = "প্রভাতবেলা",
                newNextWordsRaw = listOf("সকাল", "আলো")
            )
        )
        assertTrue(restored.isKnownUserWord("প্রভাতবেলা", KeyboardLanguage.BENGALI))
        assertFalse(restored.isKnownUserWord("প্রভাতফেরী", KeyboardLanguage.BENGALI))
        assertEquals(
            listOf("সকাল", "আলো"),
            restored.suggestNextWords("প্রভাতবেলা", KeyboardLanguage.BENGALI, 3, true)
        )

        // Delete removes word and cleans bigram links
        assertTrue(restored.deleteWord(KeyboardLanguage.BENGALI, "প্রভাতবেলা"))
        assertFalse(restored.isKnownUserWord("প্রভাতবেলা", KeyboardLanguage.BENGALI))
        assertFalse(
            restored.suggestNextWords("আমার", KeyboardLanguage.BENGALI, 3, true)
                .contains("প্রভাতবেলা")
        )

        // 1-Click Reset clears all entries
        restored.resetAll()
        assertTrue(restored.getEntriesSnapshot().isEmpty())
    }

    @Test
    fun togglesDisablePersonalizedOutputAndAutoCorrectRespectiveFeatures() {
        val repo = DictionaryRepository(openStream = ::openWorkspaceAsset, asyncExecutor = null)
        repo.loadEnglishBlocking(includeAutocorrect = true)
        val store = PersonalizedMemoryStore()
        store.recordCommittedWord("customword", "hi", KeyboardLanguage.ENGLISH)
        WordSuggestionEngine.attachRepositories(repo, store)

        // Personalized ON -> shows learned word and learned next-word
        val withPersonal = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "customw",
            language = KeyboardLanguage.ENGLISH,
            limit = 3,
            personalizedEnabled = true,
            autoCorrectEnabled = true,
            allowPersonalized = true,
            allowAutoCorrect = true
        )
        assertTrue(withPersonal.contains("customword"))

        val nextWithPersonal = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "hi ",
            language = KeyboardLanguage.ENGLISH,
            limit = 3,
            personalizedEnabled = true,
            autoCorrectEnabled = true,
            allowPersonalized = true,
            allowAutoCorrect = true
        )
        assertTrue(nextWithPersonal.contains("customword"))

        // Personalized OFF -> hides learned words & next-word history
        val withoutPersonal = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "customw",
            language = KeyboardLanguage.ENGLISH,
            limit = 3,
            personalizedEnabled = false,
            autoCorrectEnabled = true,
            allowPersonalized = true,
            allowAutoCorrect = true
        )
        assertFalse(withoutPersonal.contains("customword"))

        val nextWithoutPersonal = WordSuggestionEngine.suggestContextual(
            textBeforeCursor = "hi ",
            language = KeyboardLanguage.ENGLISH,
            limit = 3,
            personalizedEnabled = false,
            autoCorrectEnabled = true,
            allowPersonalized = true,
            allowAutoCorrect = true
        )
        assertFalse(nextWithoutPersonal.contains("customword"))

        // Auto-correct ON vs OFF
        assertEquals(
            "keyboard",
            WordSuggestionEngine.findAutoCorrectionForBoundary(
                word = "keybord",
                language = KeyboardLanguage.ENGLISH,
                personalizedEnabled = true,
                allowPersonalized = true,
                autoCorrectEnabled = true,
                allowAutoCorrect = true
            )
        )
        assertNull(
            WordSuggestionEngine.findAutoCorrectionForBoundary(
                word = "keybord",
                language = KeyboardLanguage.ENGLISH,
                personalizedEnabled = true,
                allowPersonalized = true,
                autoCorrectEnabled = false,
                allowAutoCorrect = true
            )
        )
    }

    @Test
    fun privacyGuardsBlockOtpsPinsPasswordsCardNumbersAndIncognitoFields() {
        val store = PersonalizedMemoryStore()

        // Numeric OTP, PIN, Bengali digits, card number, email, URL must NEVER be learned
        assertFalse(store.recordCommittedWord("482910", null, KeyboardLanguage.ENGLISH))
        assertFalse(store.recordCommittedWord("১২৩৪৫৬", null, KeyboardLanguage.BENGALI))
        assertFalse(store.recordCommittedWord("otp4829", null, KeyboardLanguage.ENGLISH))
        assertFalse(store.recordCommittedWord("4111222233334444", null, KeyboardLanguage.ENGLISH))
        assertFalse(store.recordCommittedWord("test@example.com", null, KeyboardLanguage.ENGLISH))
        assertFalse(store.recordCommittedWord("https://bank.com", null, KeyboardLanguage.ENGLISH))
        assertTrue(store.getEntriesSnapshot().isEmpty())

        // Sensitive EditorInfo hint keywords
        assertTrue(InputConnectionHelper.containsSensitiveFieldHint("enter otp"))
        assertTrue(InputConnectionHelper.containsSensitiveFieldHint("pin code"))
        assertTrue(InputConnectionHelper.containsSensitiveFieldHint("card number (cvv)"))
        assertTrue(InputConnectionHelper.containsSensitiveFieldHint("পাসওয়ার্ড দিন"))
        assertTrue(InputConnectionHelper.containsSensitiveFieldHint("ওটিপি কোড"))
        assertFalse(InputConnectionHelper.containsSensitiveFieldHint("write a message"))

        // EditorProfile gates
        val normal = InputConnectionHelper.EditorProfile()
        assertTrue(normal.allowPersonalizedLearning)
        assertTrue(normal.allowAutoCorrect)

        val otpProfile = InputConnectionHelper.EditorProfile(isOtpPinOrCard = true)
        assertFalse(otpProfile.allowPersonalizedLearning)
        assertFalse(otpProfile.allowAutoCorrect)

        val incognitoProfile = InputConnectionHelper.EditorProfile(noPersonalizedLearning = true)
        assertFalse(incognitoProfile.allowPersonalizedLearning)
        assertFalse(incognitoProfile.allowAutoCorrect)

        val defaults = KeyboardSettings()
        assertTrue(defaults.personalizedSuggestionsEnabled)
        assertTrue(defaults.autoCorrectEnabled)
    }
}
