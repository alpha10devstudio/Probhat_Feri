package com.alpha10.probhatferi.layout.shadhin

import com.alpha10.probhatferi.layout.JsonMiniParser
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.LayoutDefinition
import com.alpha10.probhatferi.layout.beta.LayoutMapping
import com.alpha10.probhatferi.layout.beta.OriginalLayout

/**
 * Immutable model representing a single user-created স্বাধীন বাংলা custom layout.
 * Completely independent from Original (প্রভাতফেরী) and Beta (নবপল্লব) layouts.
 */
data class CustomBanglaLayout(
    val id: String,
    val name: String,
    val normal: Map<String, String>,
    val shift: Map<String, String>,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    /**
     * Returns a copy with ONLY the specified key's Normal mapping updated.
     * Shift mapping is strictly untouched.
     */
    fun withNormalKey(keyId: String, value: String): CustomBanglaLayout {
        val normalizedId = keyId.lowercase()
        if (normalizedId !in REQUIRED_KEY_IDS) return this
        val updatedNormal = LinkedHashMap(normal)
        updatedNormal[normalizedId] = value
        return copy(normal = updatedNormal, updatedAtMs = System.currentTimeMillis())
    }

    /**
     * Returns a copy with ONLY the specified key's Shift mapping updated.
     * Normal mapping is strictly untouched.
     */
    fun withShiftKey(keyId: String, value: String): CustomBanglaLayout {
        val normalizedId = keyId.lowercase()
        if (normalizedId !in REQUIRED_KEY_IDS) return this
        val updatedShift = LinkedHashMap(shift)
        updatedShift[normalizedId] = value
        return copy(shift = updatedShift, updatedAtMs = System.currentTimeMillis())
    }

    /**
     * Swaps two keys strictly within the active layer (NORMAL or SHIFT).
     * The opposite layer is never modified.
     */
    fun swapKeys(fromKeyId: String, toKeyId: String, isShift: Boolean): CustomBanglaLayout {
        val from = fromKeyId.lowercase()
        val to = toKeyId.lowercase()
        if (from == to || from !in REQUIRED_KEY_IDS || to !in REQUIRED_KEY_IDS) return this
        return if (isShift) {
            val map = LinkedHashMap(shift)
            val a = map[from].orEmpty()
            val b = map[to].orEmpty()
            map[from] = b
            map[to] = a
            copy(shift = map, updatedAtMs = System.currentTimeMillis())
        } else {
            val map = LinkedHashMap(normal)
            val a = map[from].orEmpty()
            val b = map[to].orEmpty()
            map[from] = b
            map[to] = a
            copy(normal = map, updatedAtMs = System.currentTimeMillis())
        }
    }

    fun valueForKey(keyId: String, isShift: Boolean): String {
        val id = keyId.lowercase()
        return if (isShift) shift[id].orEmpty() else normal[id].orEmpty()
    }

    fun isValid(): Boolean {
        if (id.isBlank() || name.isBlank()) return false
        return REQUIRED_KEY_IDS.all { keyId ->
            !normal[keyId].isNullOrEmpty() && !shift[keyId].isNullOrEmpty()
        }
    }

    fun toLayoutDefinition(): LayoutDefinition {
        val keys = LinkedHashMap<String, LayoutMapping>(REQUIRED_KEY_IDS.size)
        for (keyId in REQUIRED_KEY_IDS) {
            val code = "Key${keyId.uppercase()}"
            keys[code] = LayoutMapping(
                code = code,
                id = keyId,
                base = normal[keyId].orEmpty(),
                shift = shift[keyId].orEmpty(),
                longPress = emptyList(),
                note = null
            )
        }
        return LayoutDefinition(
            id = BanglaLayoutId.CUSTOM,
            displayName = name,
            rows = ProbhatBanglaLayout.ALL_ROWS,
            keys = keys,
            bengaliDigits = ProbhatBanglaLayout.BENGALI_DIGITS,
            isFallback = false
        )
    }

    companion object {
        val REQUIRED_KEY_IDS: List<String> = ('a'..'z').map { it.toString() }
    }
}

/**
 * Automatic naming generator following the exact স্বাধীন বাংলা sequence:
 * 1. স্বাধীন বাংলা
 * 2. স্বাধীন বাংলা ওয়ান
 * 3. স্বাধীন বাংলা টু
 * 4. স্বাধীন বাংলা থ্রি
 * 5. স্বাধীন বাংলা ফোর
 * 6. স্বাধীন বাংলা ফাইভ
 * ...continuing seamlessly afterwards.
 */
object ShadhinBanglaNaming {
    const val BASE_NAME = "স্বাধীন বাংলা"

    private val SUFFIX_WORDS = listOf(
        "ওয়ান",
        "টু",
        "থ্রি",
        "ফোর",
        "ফাইভ",
        "সিক্স",
        "সেভেন",
        "এইট",
        "নাইন",
        "টেন"
    )

    private val BENGALI_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun nameForIndex(index: Int): String {
        if (index <= 0) return BASE_NAME
        val suffix = SUFFIX_WORDS.getOrNull(index - 1) ?: toBengaliNumber(index)
        return "$BASE_NAME $suffix"
    }

    fun nextAutoName(existingNames: Collection<String>): String {
        val normalized = existingNames.map { it.trim() }.toSet()
        var idx = 0
        while (idx < 10_000) {
            val candidate = nameForIndex(idx)
            if (candidate !in normalized) return candidate
            idx++
        }
        return "$BASE_NAME ${toBengaliNumber(existingNames.size + 1)}"
    }

    private fun toBengaliNumber(value: Int): String {
        return value.toString().map { ch ->
            if (ch in '0'..'9') BENGALI_DIGITS[ch - '0'] else ch
        }.joinToString("")
    }
}

/**
 * Creates independent starter copies for new স্বাধীন বাংলা layouts without
 * sharing mutable references with Original or Beta layouts.
 */
object ShadhinBanglaDefaults {
    fun createStarterLayout(
        id: String,
        name: String,
        nowMs: Long = System.currentTimeMillis()
    ): CustomBanglaLayout {
        val normal = LinkedHashMap<String, String>(26)
        val shift = LinkedHashMap<String, String>(26)
        val source = OriginalLayout.definition.keys
        for (keyId in CustomBanglaLayout.REQUIRED_KEY_IDS) {
            val code = "Key${keyId.uppercase()}"
            val mapping = source[code]
            normal[keyId] = mapping?.base ?: ""
            shift[keyId] = mapping?.shift ?: ""
        }
        return CustomBanglaLayout(
            id = id,
            name = name,
            normal = normal,
            shift = shift,
            updatedAtMs = nowMs
        )
    }

    fun generateId(nowMs: Long = System.currentTimeMillis()): String {
        val rand = (Math.random() * 100000).toInt()
        return "shadhin_${nowMs}_$rand"
    }
}

/**
 * Categorized Bengali Unicode character palette for the Editor's Character Selection Interface.
 * Uses precomposed nuktas (ড় U+09DC, ঢ় U+09DD, য় U+09DF) and raw combining marks.
 */
object ShadhinBanglaCharacters {
    data class Category(
        val title: String,
        val characters: List<String>
    )

    val CATEGORIES: List<Category> = listOf(
        Category(
            title = "স্বরবর্ণ",
            characters = listOf("অ", "আ", "ই", "ঈ", "উ", "ঊ", "ঋ", "এ", "ঐ", "ও", "ঔ")
        ),
        Category(
            title = "কারচিহ্ন",
            characters = listOf(
                "\u09BE", "\u09BF", "\u09C0", "\u09C1", "\u09C2", "\u09C3",
                "\u09C7", "\u09C8", "\u09CB", "\u09CC", "\u09CD"
            )
        ),
        Category(
            title = "ব্যঞ্জনবর্ণ",
            characters = listOf(
                "ক", "খ", "গ", "ঘ", "ঙ",
                "চ", "ছ", "জ", "ঝ", "ঞ",
                "ট", "ঠ", "ড", "ঢ", "ণ",
                "ত", "থ", "দ", "ধ", "ন",
                "প", "ফ", "ব", "ভ", "ম",
                "য", "র", "ল", "শ", "ষ", "স", "হ",
                "\u09DC", "\u09DD", "\u09DF", "ৎ"
            )
        ),
        Category(
            title = "যুক্তবর্ণ",
            characters = listOf("ক্ষ", "জ্ঞ", "শ্র", "ত্র", "স্ত", "ক্ত", "ন্ত", "ন্দ", "ম্প", "র\u200D্য")
        ),
        Category(
            title = "চিহ্ন ও অযোগবাহ",
            characters = listOf(
                "\u0982", "\u0983", "\u0981", "\u0964",
                ",", ".", "?", "!", "-", ":", ";", "'", "\"", "(", ")", "৳"
            )
        )
    )
}

/**
 * Pure-Kotlin JSON codec using [JsonMiniParser] so persistence and JVM unit tests
 * behave identically without relying on Android `org.json` stubs.
 */
object ShadhinBanglaCodec {

    fun encodeList(layouts: List<CustomBanglaLayout>): String {
        val sb = StringBuilder(layouts.size * 512)
        sb.append('[')
        layouts.forEachIndexed { idx, layout ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":").append(quote(layout.id)).append(',')
            sb.append("\"name\":").append(quote(layout.name)).append(',')
            sb.append("\"updatedAtMs\":").append(layout.updatedAtMs).append(',')
            sb.append("\"normal\":").append(encodeMap(layout.normal)).append(',')
            sb.append("\"shift\":").append(encodeMap(layout.shift))
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodeList(rawJson: String?): List<CustomBanglaLayout> {
        if (rawJson.isNullOrBlank()) return emptyList()
        val wrapped = "{\"items\":$rawJson}"
        val root = runCatching { JsonMiniParser.parseObject(wrapped) }.getOrNull() ?: return emptyList()
        val items = root["items"] as? List<*> ?: return emptyList()
        val result = ArrayList<CustomBanglaLayout>(items.size)
        for (item in items) {
            val obj = item as? Map<*, *> ?: continue
            val id = (obj["id"] as? String)?.trim().orEmpty()
            val name = (obj["name"] as? String)?.trim().orEmpty()
            val updatedAt = (obj["updatedAtMs"] as? Number)?.toLong() ?: 0L
            val normalRaw = obj["normal"] as? Map<*, *> ?: continue
            val shiftRaw = obj["shift"] as? Map<*, *> ?: continue
            val normal = LinkedHashMap<String, String>(26)
            val shift = LinkedHashMap<String, String>(26)
            var valid = id.isNotEmpty() && name.isNotEmpty()
            for (keyId in CustomBanglaLayout.REQUIRED_KEY_IDS) {
                val nVal = normalRaw[keyId] as? String
                val sVal = shiftRaw[keyId] as? String
                if (nVal.isNullOrEmpty() || sVal.isNullOrEmpty()) {
                    valid = false
                    break
                }
                normal[keyId] = nVal
                shift[keyId] = sVal
            }
            if (valid) {
                result.add(
                    CustomBanglaLayout(
                        id = id,
                        name = name,
                        normal = normal,
                        shift = shift,
                        updatedAtMs = updatedAt
                    )
                )
            }
        }
        return result
    }

    private fun encodeMap(map: Map<String, String>): String {
        val sb = StringBuilder(256)
        sb.append('{')
        var first = true
        for (keyId in CustomBanglaLayout.REQUIRED_KEY_IDS) {
            val value = map[keyId].orEmpty()
            if (!first) sb.append(',')
            first = false
            sb.append(quote(keyId)).append(':').append(quote(value))
        }
        sb.append('}')
        return sb.toString()
    }

    private fun quote(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20 || ch == '\u200D' || ch == '\u200C') {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }
}
