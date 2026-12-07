package com.alpha10.probhatferi.typing

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Memory-efficient, pure-Kotlin streaming JSON parser for Probhat Feri sharded dictionary
 * and autocorrect assets (`index.json`, `<HEX>.json`, `_other.json`).
 *
 * Parses directly from an [InputStream] without allocating large intermediate JSON trees or
 * depending on Android framework stubs (so it works identically in JVM unit tests and Android).
 */
internal object StreamingDictionaryParser {

    data class ParsedDictionaryData(
        val exact: Map<String, Int>,
        val prefix: Map<String, List<String>>,
        val autocorrect: Map<String, List<String>>
    )

    fun parseBanglaIndexFiles(inputStream: InputStream): Set<String> = parseIndexFiles(inputStream)

    /**
     * Parses `index.json` from any dictionary or autocorrect shard directory.
     * Supports both `{"meta": {"files": [...]}}` and root-level `{"files": [...]}`.
     */
    fun parseIndexFiles(inputStream: InputStream): Set<String> {
        val reader = Cursor(BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8), 8192))
        val result = LinkedHashSet<String>(96)
        reader.skipBomAndWhitespace()
        if (reader.peek() != '{'.code) return emptySet()
        reader.readChar() // '{'
        while (true) {
            reader.skipWhitespace()
            val c = reader.peek()
            if (c == -1 || c == '}'.code) break
            if (c == ','.code) {
                reader.readChar()
                continue
            }
            val key = reader.readString()
            reader.expectColon()
            when (key) {
                "meta" -> {
                    reader.skipWhitespace()
                    if (reader.peek() == '{'.code) {
                        reader.readChar()
                        while (true) {
                            reader.skipWhitespace()
                            val mc = reader.peek()
                            if (mc == -1 || mc == '}'.code) {
                                if (mc == '}'.code) reader.readChar()
                                break
                            }
                            if (mc == ','.code) {
                                reader.readChar()
                                continue
                            }
                            val metaKey = reader.readString()
                            reader.expectColon()
                            if (metaKey == "files") {
                                result.addAll(reader.readStringList())
                            } else {
                                reader.skipValue()
                            }
                        }
                    } else {
                        reader.skipValue()
                    }
                }
                "files" -> result.addAll(reader.readStringList())
                else -> reader.skipValue()
            }
        }
        return result
    }

    fun parseDictionaryStream(
        inputStream: InputStream,
        loadExactAndPrefix: Boolean = true,
        loadAutocorrect: Boolean = true
    ): ParsedDictionaryData {
        val reader = Cursor(BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8), 24576))
        var exact: Map<String, Int> = emptyMap()
        var prefix: Map<String, List<String>> = emptyMap()
        var autocorrect: Map<String, List<String>> = emptyMap()

        reader.skipBomAndWhitespace()
        if (reader.peek() != '{'.code) {
            return ParsedDictionaryData(exact, prefix, autocorrect)
        }
        reader.readChar() // '{'

        while (true) {
            reader.skipWhitespace()
            val c = reader.peek()
            if (c == -1 || c == '}'.code) break
            if (c == ','.code) {
                reader.readChar()
                continue
            }
            val section = reader.readString()
            reader.expectColon()
            when (section) {
                "exact" -> {
                    exact = if (loadExactAndPrefix) {
                        reader.readExactMap()
                    } else {
                        reader.skipValue()
                        emptyMap()
                    }
                }
                "prefix" -> {
                    prefix = if (loadExactAndPrefix) {
                        reader.readStringListMap()
                    } else {
                        reader.skipValue()
                        emptyMap()
                    }
                }
                "autocorrect" -> {
                    autocorrect = if (loadAutocorrect) {
                        reader.readStringListMap()
                    } else {
                        reader.skipValue()
                        emptyMap()
                    }
                }
                else -> reader.skipValue()
            }
        }
        return ParsedDictionaryData(exact, prefix, autocorrect)
    }

    private class Cursor(private val reader: BufferedReader) {
        private var pushed: Int = -2
        private val sb = StringBuilder(64)

        fun peek(): Int {
            if (pushed == -2) {
                pushed = reader.read()
            }
            return pushed
        }

        fun readChar(): Int {
            val v = peek()
            pushed = -2
            return v
        }

        fun skipBomAndWhitespace() {
            if (peek() == 0xFEFF) {
                readChar()
            }
            skipWhitespace()
        }

        fun skipWhitespace() {
            while (true) {
                when (peek()) {
                    ' '.code, '\t'.code, '\r'.code, '\n'.code -> readChar()
                    else -> return
                }
            }
        }

        fun expectColon() {
            skipWhitespace()
            if (peek() != ':'.code) {
                throw IllegalArgumentException("Expected ':' in dictionary JSON")
            }
            readChar()
        }

        fun readString(): String {
            skipWhitespace()
            if (readChar() != '"'.code) {
                throw IllegalArgumentException("Expected '\"' starting JSON string")
            }
            sb.setLength(0)
            while (true) {
                val ch = readChar()
                if (ch < 0) throw IllegalArgumentException("Unterminated JSON string")
                if (ch == '"'.code) return sb.toString()
                if (ch == '\\'.code) {
                    val esc = readChar()
                    if (esc < 0) throw IllegalArgumentException("Unterminated JSON escape")
                    when (esc) {
                        '"'.code -> sb.append('"')
                        '\\'.code -> sb.append('\\')
                        '/'.code -> sb.append('/')
                        'b'.code -> sb.append('\b')
                        'f'.code -> sb.append('\u000C')
                        'n'.code -> sb.append('\n')
                        'r'.code -> sb.append('\r')
                        't'.code -> sb.append('\t')
                        'u'.code -> {
                            var code = 0
                            for (i in 0 until 4) {
                                val hex = readChar()
                                val digit = when (hex) {
                                    in '0'.code..'9'.code -> hex - '0'.code
                                    in 'a'.code..'f'.code -> 10 + (hex - 'a'.code)
                                    in 'A'.code..'F'.code -> 10 + (hex - 'A'.code)
                                    else -> throw IllegalArgumentException("Invalid \\u escape")
                                }
                                code = (code shl 4) or digit
                            }
                            sb.append(code.toChar())
                        }
                        else -> sb.append(esc.toChar())
                    }
                } else {
                    sb.append(ch.toChar())
                }
            }
        }

        fun readInt(): Int {
            skipWhitespace()
            sb.setLength(0)
            var ch = peek()
            if (ch == '-'.code) {
                sb.append('-')
                readChar()
                ch = peek()
            }
            while (ch in '0'.code..'9'.code) {
                sb.append(ch.toChar())
                readChar()
                ch = peek()
            }
            if (ch == '.'.code || ch == 'e'.code || ch == 'E'.code) {
                sb.append(ch.toChar())
                readChar()
                while (true) {
                    val next = peek()
                    if (next in '0'.code..'9'.code || next == '+'.code || next == '-'.code || next == 'e'.code || next == 'E'.code || next == '.'.code) {
                        sb.append(next.toChar())
                        readChar()
                    } else {
                        break
                    }
                }
                return sb.toString().toDoubleOrNull()?.toInt() ?: 0
            }
            return sb.toString().toLongOrNull()?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt() ?: 0
        }

        fun readStringList(): List<String> {
            skipWhitespace()
            if (peek() != '['.code) {
                skipValue()
                return emptyList()
            }
            readChar() // '['
            val list = ArrayList<String>(4)
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c < 0) break
                if (c == ']'.code) {
                    readChar()
                    break
                }
                if (c == ','.code) {
                    readChar()
                    continue
                }
                if (c == '"'.code) {
                    list.add(readString())
                } else {
                    skipValue()
                }
            }
            return list
        }

        fun readExactMap(): Map<String, Int> {
            skipWhitespace()
            if (peek() != '{'.code) {
                skipValue()
                return emptyMap()
            }
            readChar() // '{'
            val map = LinkedHashMap<String, Int>(512)
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c < 0) break
                if (c == '}'.code) {
                    readChar()
                    break
                }
                if (c == ','.code) {
                    readChar()
                    continue
                }
                val key = readString()
                expectColon()
                val freq = readInt()
                map[key] = freq
            }
            return map
        }

        fun readStringListMap(): Map<String, List<String>> {
            skipWhitespace()
            if (peek() != '{'.code) {
                skipValue()
                return emptyMap()
            }
            readChar() // '{'
            val map = LinkedHashMap<String, List<String>>(512)
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c < 0) break
                if (c == '}'.code) {
                    readChar()
                    break
                }
                if (c == ','.code) {
                    readChar()
                    continue
                }
                val key = readString()
                expectColon()
                map[key] = readStringList()
            }
            return map
        }

        fun skipValue() {
            skipWhitespace()
            when (peek()) {
                '"'.code -> skipString()
                '{'.code -> skipBalanced('{'.code, '}'.code)
                '['.code -> skipBalanced('['.code, ']'.code)
                else -> {
                    while (true) {
                        val ch = peek()
                        if (ch < 0 || ch == ','.code || ch == '}'.code || ch == ']'.code ||
                            ch == ' '.code || ch == '\t'.code || ch == '\r'.code || ch == '\n'.code
                        ) {
                            break
                        }
                        readChar()
                    }
                }
            }
        }

        private fun skipString() {
            readChar() // opening '"'
            while (true) {
                val ch = readChar()
                if (ch < 0 || ch == '"'.code) return
                if (ch == '\\'.code) {
                    readChar()
                }
            }
        }

        private fun skipBalanced(openCode: Int, closeCode: Int) {
            var depth = 0
            while (true) {
                val ch = readChar()
                if (ch < 0) return
                when (ch) {
                    '"'.code -> {
                        while (true) {
                            val sc = readChar()
                            if (sc < 0 || sc == '"'.code) break
                            if (sc == '\\'.code) readChar()
                        }
                    }
                    openCode -> depth++
                    closeCode -> {
                        depth--
                        if (depth <= 0) return
                    }
                }
            }
        }
    }
}
