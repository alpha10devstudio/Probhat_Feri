package com.alpha10.probhatferi.layout

/**
 * Lightweight, pure-Kotlin JSON parser with zero Android framework dependencies.
 * Used by [SymbolLayout] and [EmojiCatalog] so background asset parsing and JVM unit tests
 * run identically without relying on mocked `org.json` stubs.
 */
internal object JsonMiniParser {

    fun parseObject(jsonText: String): Map<String, Any?>? {
        val reader = Reader(jsonText)
        reader.skipWhitespace()
        if (!reader.hasNext() || reader.peek() != '{') return null
        return reader.readObject(depth = 0)
    }

    private class Reader(private val src: String) {
        private var pos = 0
        private val len = src.length

        fun hasNext(): Boolean = pos < len

        fun peek(): Char = src[pos]

        fun skipWhitespace() {
            while (pos < len) {
                when (src[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }

        fun readValue(depth: Int): Any? {
            if (depth > 64) return null
            skipWhitespace()
            if (!hasNext()) return null
            return when (src[pos]) {
                '{' -> readObject(depth + 1)
                '[' -> readArray(depth + 1)
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected char '${src[pos]}' at $pos")
            }
        }

        fun readObject(depth: Int): Map<String, Any?> {
            if (depth > 64) throw IllegalStateException("JSON nesting too deep")
            pos++ // skip '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (hasNext() && src[pos] == '}') {
                pos++
                return map
            }
            while (hasNext()) {
                skipWhitespace()
                if (!hasNext() || src[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at $pos")
                }
                val key = readString()
                skipWhitespace()
                if (!hasNext() || src[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at $pos")
                }
                pos++ // skip ':'
                val value = readValue(depth)
                map[key] = value
                skipWhitespace()
                if (!hasNext()) break
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated object")
        }

        private fun readArray(depth: Int): List<Any?> {
            if (depth > 64) throw IllegalStateException("JSON nesting too deep")
            pos++ // skip '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (hasNext() && src[pos] == ']') {
                pos++
                return list
            }
            while (hasNext()) {
                list.add(readValue(depth))
                skipWhitespace()
                if (!hasNext()) break
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated array")
        }

        private fun readString(): String {
            pos++ // skip opening '"'
            var chunkStart = pos
            var sb: StringBuilder? = null
            while (pos < len) {
                val c = src[pos]
                if (c == '"') {
                    val result = if (sb == null) {
                        src.substring(chunkStart, pos)
                    } else {
                        sb.append(src, chunkStart, pos)
                        sb.toString()
                    }
                    pos++
                    return result
                }
                if (c == '\\') {
                    if (sb == null) {
                        sb = StringBuilder(32)
                    }
                    sb.append(src, chunkStart, pos)
                    pos++
                    if (!hasNext()) throw IllegalArgumentException("Unterminated escape")
                    val esc = src[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > len) throw IllegalArgumentException("Invalid \\u escape")
                            val code = src.substring(pos, pos + 4).toInt(16)
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                    chunkStart = pos
                    continue
                }
                pos++
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun readNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            var isFloat = false
            while (pos < len) {
                val c = src[pos]
                when {
                    c in '0'..'9' -> pos++
                    c == '.' || c == 'e' || c == 'E' -> {
                        isFloat = true
                        pos++
                        if ((c == 'e' || c == 'E') && pos < len && (src[pos] == '+' || src[pos] == '-')) {
                            pos++
                        }
                    }
                    else -> break
                }
            }
            val raw = src.substring(start, pos)
            return if (isFloat) raw.toDouble() else (raw.toLongOrNull() ?: raw.toDouble())
        }

        private fun <T> readLiteral(literal: String, value: T): T {
            if (!src.startsWith(literal, pos)) {
                throw IllegalArgumentException("Expected '$literal' at $pos")
            }
            pos += literal.length
            return value
        }
    }
}
