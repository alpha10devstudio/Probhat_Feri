package com.alpha10.probhatferi.typing

import android.text.InputType
import java.util.Locale

data class DotEditorContext(
    val inputType: Int = 0,
    val isEmailOrUrl: Boolean = false,
    val isPassword: Boolean = false,
    val isNumberOrPhone: Boolean = false,
    val isTechnicalOrCodeField: Boolean = false
) {
    fun shouldSuppressDotSmartSpace(): Boolean {
        if (isEmailOrUrl || isPassword || isNumberOrPhone || isTechnicalOrCodeField) {
            return true
        }
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (klass == InputType.TYPE_CLASS_NUMBER || klass == InputType.TYPE_CLASS_PHONE) {
            return true
        }
        if (klass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_URI ||
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        }
        return false
    }
}

/**
 * Lightweight, real-time, whole-token Context-Aware Dot Detection System for Smart Space.
 *
 * A dot ('.') is never treated as a sentence terminator solely because it is a dot.
 * Instead, detection inspects the surrounding token before and after the cursor, incremental
 * typing state, cursor position, and editor input context using the priority order:
 * 1. Explicit editor context & InputType (URI, Email, Password, Number, Code/Technical)
 * 2. URL, Domain & Email patterns
 * 3. File Name & Extension patterns (known + multi-dot + stem heuristics)
 * 4. IP Address & Numeric / Decimal / Version patterns
 * 5. Programming & Technical expressions
 * 6. Normal sentence punctuation (capitalized English start / non-ASCII script / opening pair)
 * 7. Conservative fallback for ambiguous lowercase tokens (e.g. hello.world, file.unknown)
 */
object SmartSpaceDotDetector {

    private val TOKEN_BOUNDARY_CHARS: Set<Char> = setOf(
        '(', ')', '[', ']', '{', '}', '<', '>',
        '"', '\'', '`', ',', ';', '!', '?', '।', '॥',
        '«', '»', '“', '”', '‘', '’', '\u00A0'
    )

    private val OPENING_BRACKET_CHARS: Set<Char> = setOf('(', '[', '{')

    private val KNOWN_TLDS: Set<String> = hashSetOf(
        // Generic & tech TLDs
        "com", "org", "net", "edu", "gov", "mil", "int",
        "io", "ai", "dev", "app", "co", "me", "tv", "cc",
        "info", "biz", "name", "pro", "xyz", "tech", "site",
        "online", "store", "cloud", "blog", "live", "studio",
        "design", "agency", "digital", "media", "news", "wiki",
        "page", "link", "club", "shop", "top", "vip", "win",
        "work", "life", "world", "space", "zone", "codes", "run",
        "sh", "gg", "fm", "am", "ly", "im", "vc", "bz", "ws",
        // Country-code & regional TLDs
        "bd", "uk", "us", "ca", "au", "nz", "de", "fr", "es",
        "it", "nl", "be", "ch", "at", "se", "no", "dk", "fi",
        "pl", "ru", "ua", "tr", "in", "pk", "lk", "np", "bt",
        "jp", "kr", "cn", "tw", "hk", "sg", "my", "id", "th",
        "vn", "ph", "ae", "sa", "qa", "kw", "br", "mx", "ar",
        "cl", "za", "ng", "ke", "eg", "il", "ie", "pt", "gr",
        "cz", "ro", "hu", "sk", "bg", "hr", "si", "lt", "lv",
        "ee", "is", "to", "so", "do", "is", "ac", "edu"
    )

    private val KNOWN_EXTENSIONS: Set<String> = hashSetOf(
        // Web & frontend
        "html", "htm", "xhtml", "css", "scss", "sass", "less", "styl",
        "js", "jsx", "mjs", "cjs", "ts", "tsx", "vue", "svelte", "astro",
        "wasm", "map", "webmanifest",
        // Data, config & docs
        "json", "json5", "jsonl", "ndjson", "yaml", "yml", "xml", "xsd",
        "xsl", "toml", "ini", "cfg", "conf", "env", "properties", "prefs",
        "csv", "tsv", "sql", "sqlite", "db", "mdb", "lock", "log",
        "md", "markdown", "mdx", "txt", "rtf", "pdf", "doc", "docx",
        "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "tex", "bib",
        "epub", "rst", "adoc",
        // Source & build
        "kt", "kts", "java", "class", "jar", "aar", "aidl",
        "py", "pyw", "pyc", "pyd", "ipynb",
        "c", "h", "cpp", "hpp", "cc", "hh", "cxx", "hxx",
        "cs", "fs", "vb", "go", "mod", "sum", "rs", "rb", "erb",
        "php", "phtml", "swift", "m", "mm", "dart", "scala", "groovy",
        "gradle", "clj", "cljs", "ex", "exs", "erl", "hs", "ml", "mli",
        "lua", "pl", "pm", "r", "rmd", "jl", "nim", "zig", "v", "sv",
        "sh", "bash", "zsh", "fish", "ps1", "bat", "cmd", "awk",
        "proto", "graphql", "gql", "prisma", "dockerfile", "makefile",
        // Media & fonts
        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp",
        "tiff", "tif", "heic", "avif", "psd", "ai", "fig", "sketch",
        "mp3", "wav", "ogg", "flac", "aac", "m4a", "opus",
        "mp4", "mkv", "mov", "avi", "webm", "flv", "wmv", "m4v",
        "ttf", "otf", "woff", "woff2", "eot",
        // Archives & packages
        "zip", "tar", "gz", "bz2", "xz", "7z", "rar", "tgz", "tbz2",
        "zst", "lz4", "apk", "aab", "ipa", "exe", "msi", "dmg", "pkg",
        "deb", "rpm", "appimage", "iso", "img", "bin", "so", "dll", "dylib",
        "bak", "tmp", "swp", "patch", "diff", "pem", "crt", "key", "pub"
    )

    private val PROGRAMMING_RECEIVERS: Set<String> = hashSetOf(
        "this", "self", "super", "window", "document", "console", "math",
        "object", "array", "string", "number", "boolean", "json", "promise",
        "system", "process", "runtime", "intent", "bundle", "context",
        "editorinfo", "settings", "buildconfig", "view", "canvas", "paint",
        "path", "file", "files", "env", "req", "res", "err", "ctx",
        "app", "db", "ui", "io", "os", "sys", "fs", "re", "np", "pd",
        "plt", "tf", "torch", "navigator", "location", "history", "localstorage",
        "sessionstorage", "logger", "log", "reflect", "collections", "arrays"
    )

    private val CAPITALIZED_CLASS_RECEIVERS: Set<String> = hashSetOf(
        "Window", "Document", "Console", "Math", "Object", "Array",
        "String", "Number", "Boolean", "JSON", "Promise", "System",
        "Process", "Runtime", "Intent", "Bundle", "Context", "EditorInfo",
        "Settings", "BuildConfig", "View", "Canvas", "Paint", "Path",
        "File", "Files", "Reflect", "Collections", "Arrays", "Environment"
    )

    fun shouldInsertSpaceAfterDot(
        before: CharSequence,
        nextText: String,
        after: CharSequence? = null,
        editorContext: DotEditorContext? = null
    ): Boolean {
        if (before.isEmpty() || before[before.length - 1] != '.' || nextText.isEmpty()) {
            return false
        }
        val firstNext = nextText[0]
        if (firstNext == ' ' ||
            firstNext == '\u00A0' ||
            firstNext == '\n' ||
            firstNext == '\r' ||
            firstNext == '\t' ||
            firstNext == '.'
        ) {
            return false
        }

        // Duplicate space guard when spacing already exists right after the cursor.
        if (!after.isNullOrEmpty()) {
            val firstAfter = after[0]
            if (firstAfter == ' ' || firstAfter == '\u00A0' || firstAfter == '\t') {
                return false
            }
        }

        // Priority 1: Explicit editor context & InputType
        if (editorContext?.shouldSuppressDotSmartSpace() == true) {
            return false
        }

        // Extract whole token before the dot
        var tokenStart = before.length - 2
        while (tokenStart >= 0 && !isTokenBoundaryChar(before[tokenStart])) {
            tokenStart--
        }
        tokenStart += 1

        val leftRaw = before.subSequence(tokenStart, before.length - 1).toString()
        if (leftRaw.isEmpty()) {
            // Hidden dotfiles (.gitignore, .env) or standalone leading dot
            return false
        }
        val prefixBeforeToken = before.subSequence(0, tokenStart).toString()

        // Extract whole token after the dot (combining incoming text + existing text after cursor)
        val nextPart = extractLeadingToken(nextText)
        val afterPart = if (!after.isNullOrEmpty()) extractLeadingToken(after) else ""
        val combinedRight = nextPart + afterPart

        if (combinedRight.isEmpty()) {
            // Non-token punctuation or opening bracket such as '(' right after a dot
            if (firstNext in OPENING_BRACKET_CHARS &&
                !leftRaw.endsWith('.') &&
                !isTechnicalOrComplexLeft(leftRaw) &&
                !hasCodePrefixOperator(prefixBeforeToken) &&
                leftRaw.lowercase(Locale.US) !in PROGRAMMING_RECEIVERS &&
                (leftRaw[0] in 'A'..'Z' || prefixBeforeToken.trimEnd().isNotEmpty())
            ) {
                return true
            }
            return false
        }

        val rightFirstSegment = extractFirstRightSegment(combinedRight)
        val dotsInLeft = leftRaw.count { it == '.' }
        val rightDotCount = combinedRight.count { it == '.' }
        val isEllipsisLeft = leftRaw.endsWith('.')

        if (!isEllipsisLeft) {
            // Priority 2: URL, Domain, Email & Multi-dot tokens
            if (leftRaw.contains("://") ||
                leftRaw.contains('@') ||
                leftRaw.contains('/') ||
                combinedRight.contains("://") ||
                combinedRight.contains('@') ||
                combinedRight.contains('/')
            ) {
                return false
            }

            if (leftRaw.equals("www", ignoreCase = true)) {
                return false
            }

            if (dotsInLeft >= 1 || rightDotCount >= 1) {
                return false
            }

            val rightLower = rightFirstSegment.lowercase(Locale.US)
            val matchesExtensionOrTldCase =
                isAllLowerAscii(rightFirstSegment) ||
                    (isAllUpperAscii(leftRaw) && isAllUpperAscii(rightFirstSegment))

            if (matchesExtensionOrTldCase && isDomainHostLabel(leftRaw) && rightLower in KNOWN_TLDS) {
                return false
            }

            // Priority 3: File Name & Extension
            if (matchesExtensionOrTldCase && rightLower in KNOWN_EXTENSIONS) {
                return false
            }
            if (hasFilenameStemMarkers(leftRaw) && isAllLowerAsciiAlphaNum(rightFirstSegment)) {
                return false
            }

            // Priority 4: IP Address & Numeric / Decimal / Version
            if (isAnyDigit(leftRaw[leftRaw.length - 1]) && isAnyDigit(firstNext)) {
                return false
            }

            // Priority 5: Programming & Technical Expressions
            if (leftRaw.contains('_') ||
                leftRaw.contains('$') ||
                leftRaw.contains('=') ||
                combinedRight.contains('_') ||
                combinedRight.contains('$') ||
                combinedRight.contains('=')
            ) {
                return false
            }

            if (hasCodePrefixOperator(prefixBeforeToken)) {
                return false
            }

            if (hasInternalUppercase(rightFirstSegment)) {
                return false
            }

            if (isAllUpperAscii(leftRaw) && isAllUpperAscii(rightFirstSegment) && rightFirstSegment.length >= 2) {
                return false
            }

            val leftLower = leftRaw.lowercase(Locale.US)
            if (leftLower in PROGRAMMING_RECEIVERS &&
                (firstNext in 'a'..'z' ||
                    isAllUpperAscii(rightFirstSegment) ||
                    leftRaw in CAPITALIZED_CLASS_RECEIVERS)
            ) {
                return false
            }

            if (leftRaw.length == 1 &&
                leftRaw[0] in 'A'..'Z' &&
                combinedRight.length == 1 &&
                combinedRight[0] in 'A'..'Z'
            ) {
                return false
            }
        }

        // Priority 6: Normal Sentence Punctuation
        if (isNonAsciiLetter(firstNext)) {
            return true
        }

        if (firstNext in 'A'..'Z') {
            if (!isEllipsisLeft && afterPart.isNotEmpty()) {
                // Cursor is inside an existing contiguous token right after the dot
                return false
            }
            return true
        }

        // Priority 7: Conservative fallback for ambiguous lowercase/digit tokens
        // Prevents premature space insertion during incremental typing (e.g. index. + h)
        // and protects ambiguous lowercase pairs (hello.world, my.name, file.unknown, example.test).
        return false
    }

    private fun isTokenBoundaryChar(ch: Char): Boolean {
        return ch.isWhitespace() || ch in TOKEN_BOUNDARY_CHARS
    }

    private fun extractLeadingToken(text: CharSequence): String {
        var i = 0
        while (i < text.length && !isTokenBoundaryChar(text[i])) {
            i++
        }
        return if (i == 0) "" else text.subSequence(0, i).toString()
    }

    private fun extractFirstRightSegment(right: String): String {
        var i = 0
        while (i < right.length) {
            val ch = right[i]
            if (ch == '.' || ch == '/' || ch == ':' || ch == '?' || ch == '#' || ch == '@') {
                break
            }
            i++
        }
        return if (i == 0) "" else right.substring(0, i)
    }

    private fun isTechnicalOrComplexLeft(leftRaw: String): Boolean {
        return leftRaw.contains('.') ||
            leftRaw.contains("://") ||
            leftRaw.contains('/') ||
            leftRaw.contains('@') ||
            leftRaw.contains('_') ||
            leftRaw.contains('$') ||
            leftRaw.contains('=') ||
            leftRaw.equals("www", ignoreCase = true) ||
            leftRaw.any { isAnyDigit(it) }
    }

    private fun hasCodePrefixOperator(prefixBeforeToken: String): Boolean {
        val trimmed = prefixBeforeToken.trimEnd()
        if (trimmed.isEmpty()) return false
        val last = trimmed[trimmed.length - 1]
        if (last == '=' || last == '$') return true
        return trimmed.endsWith("->") || trimmed.endsWith("=>") || trimmed.endsWith("::")
    }

    private fun isDomainHostLabel(segment: String): Boolean {
        if (segment.isEmpty() || segment.startsWith('-') || segment.endsWith('-')) return false
        for (ch in segment) {
            val ok = (ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9') || ch == '-'
            if (!ok) return false
        }
        return true
    }

    private fun hasFilenameStemMarkers(segment: String): Boolean {
        if (segment.isEmpty()) return false
        for (ch in segment) {
            if (ch == '_' || ch == '-' || isAnyDigit(ch)) {
                return true
            }
        }
        return isAllUpperAscii(segment) && segment.length >= 2
    }

    private fun isAllLowerAscii(s: String): Boolean {
        if (s.isEmpty()) return false
        for (ch in s) {
            if (ch !in 'a'..'z') return false
        }
        return true
    }

    private fun isAllLowerAsciiAlphaNum(s: String): Boolean {
        if (s.isEmpty()) return false
        for (ch in s) {
            if (ch !in 'a'..'z' && ch !in '0'..'9') return false
        }
        return true
    }

    private fun isAllUpperAscii(s: String): Boolean {
        if (s.isEmpty()) return false
        var hasLetter = false
        for (ch in s) {
            if (ch in 'A'..'Z') {
                hasLetter = true
            } else if (ch !in '0'..'9') {
                return false
            }
        }
        return hasLetter
    }

    private fun hasInternalUppercase(s: String): Boolean {
        if (s.length < 2) return false
        var hasLower = false
        var hasUpperAfterFirst = false
        for (i in s.indices) {
            val ch = s[i]
            if (ch in 'a'..'z') {
                hasLower = true
            } else if (i > 0 && ch in 'A'..'Z') {
                hasUpperAfterFirst = true
            }
        }
        return hasLower && hasUpperAfterFirst
    }

    private fun isAnyDigit(ch: Char): Boolean {
        return ch in '0'..'9' || ch in '\u09E6'..'\u09EF'
    }

    private fun isNonAsciiLetter(ch: Char): Boolean {
        return ch.code > 127 && !isAnyDigit(ch) && Character.isLetter(ch)
    }
}
