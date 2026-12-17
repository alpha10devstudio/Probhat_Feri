package com.alpha10.probhatferi.typing

import android.text.InputType
import java.util.Locale

enum class SmartSpaceDecision {
    ALLOW_SPACE,
    BLOCK_SPACE,
    PENDING
}

data class DotEditorContext(
    val inputType: Int = 0,
    val isEmailOrUrl: Boolean = false,
    val isPassword: Boolean = false,
    val isNumberOrPhone: Boolean = false,
    val isTechnicalOrCodeField: Boolean = false,
    val packageName: String? = null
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
 * Centralized Smart Space configuration lists kept separate from detection logic
 * for maintainability and fast O(1) HashSet lookups.
 */
object SmartSpaceConfig {

    const val USER_EXCEPTION_BACKSPACE_THRESHOLD = 2
    private const val MAX_USER_EXCEPTIONS = 64

    val DOMAIN_TLDS: Set<String> = hashSetOf(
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
        "ee", "is", "to", "so", "do", "ac"
    )

    val FILE_EXTENSIONS: Set<String> = hashSetOf(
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

    val BENGALI_TITLE_ABBREVIATIONS: Set<String> = hashSetOf(
        "ড", "ডা", "মো", "মুহ", "প্রফ", "অধ্যা", "ইঞ্জি", "মাও", "হাজি"
    )

    val ENGLISH_TITLE_ABBREVIATIONS: Set<String> = hashSetOf(
        "dr", "mr", "mrs", "ms", "prof", "sr", "jr", "st", "rev", "gen", "col", "lt", "capt"
    )

    val MULTI_DOT_ABBREVIATIONS: Set<String> = hashSetOf(
        "e.g", "i.e", "a.m", "p.m", "u.s", "u.k", "u.s.a", "ph.d", "etc", "vs"
    )

    val CORE_CODE_RECEIVERS: Set<String> = hashSetOf(
        "console", "document", "window", "math", "system", "process", "runtime",
        "object", "array", "json", "promise", "navigator", "location", "localstorage",
        "sessionstorage", "editorinfo", "buildconfig", "intent", "bundle", "settings"
    )

    val PROGRAMMING_RECEIVERS: Set<String> = hashSetOf(
        "this", "self", "super", "window", "document", "console", "math",
        "object", "array", "string", "number", "boolean", "json", "promise",
        "system", "process", "runtime", "intent", "bundle", "context",
        "editorinfo", "settings", "buildconfig", "view", "canvas", "paint",
        "path", "file", "files", "env", "req", "res", "err", "ctx",
        "app", "db", "ui", "io", "os", "sys", "fs", "re", "np", "pd",
        "plt", "tf", "torch", "navigator", "location", "history", "localstorage",
        "sessionstorage", "logger", "log", "reflect", "collections", "arrays"
    )

    val CAPITALIZED_CLASS_RECEIVERS: Set<String> = hashSetOf(
        "Window", "Document", "Console", "Math", "Object", "Array",
        "String", "Number", "Boolean", "JSON", "Promise", "System",
        "Process", "Runtime", "Intent", "Bundle", "Context", "EditorInfo",
        "Settings", "BuildConfig", "View", "Canvas", "Paint", "Path",
        "File", "Files", "Reflect", "Collections", "Arrays", "Environment"
    )

    val HARD_PROGRAMMING_KEYWORDS: Set<String> = hashSetOf(
        "const", "let", "var", "function", "def", "async", "await",
        "typeof", "instanceof", "namespace", "implements", "extends",
        "struct", "enum", "elif", "endif", "endforeach", "println", "printf"
    )

    val SOFT_PROGRAMMING_KEYWORDS: Set<String> = hashSetOf(
        "return", "class", "import", "export", "public", "private",
        "protected", "static", "void", "final", "override", "interface",
        "echo", "print", "if", "else", "for", "while", "switch", "case",
        "break", "continue", "try", "catch", "throw", "new", "this",
        "self", "super", "true", "false", "null", "none"
    )

    /**
     * Verified Android package names of known code/text editors and terminals.
     */
    val VERIFIED_ANDROID_EDITOR_PACKAGES: Set<String> = hashSetOf(
        "com.foxdebug.acode",       // Acode
        "com.foxdebug.acodefree",   // Acode Free
        "io.spck",                  // Spck Editor
        "com.rhmsoft.edit",         // QuickEdit Text Editor
        "com.rhmsoft.edit.pro",     // QuickEdit Pro
        "com.rhmsoft.code",         // Code Editor (Rhythm Software)
        "com.termux",               // Termux
        "com.blacksquircle.ui"      // Squircle CE
    )

    val TECHNICAL_FIELD_PHRASES: List<String> = listOf(
        "file name", "file path", "ip address", "server address", "source code",
        "command line", "package name"
    )

    val TECHNICAL_FIELD_WORD_REGEX: Regex = Regex(
        "\\b(url|uri|website|domain|hostname|host|filename|filepath|terminal|shell|command|regex|json|xml|html|css|sql|ipv4|endpoint|package)\\b"
    )

    private val deletionCounts = LinkedHashMap<String, Int>(32, 0.75f, true)
    private val learnedExceptions = LinkedHashSet<String>()

    @Synchronized
    fun recordAutoSpaceDeletion(patternKey: String): Boolean {
        val normalized = patternKey.trim().lowercase(Locale.US)
        if (normalized.isEmpty()) return false
        val nextCount = (deletionCounts[normalized] ?: 0) + 1
        deletionCounts[normalized] = nextCount
        if (deletionCounts.size > MAX_USER_EXCEPTIONS) {
            val eldest = deletionCounts.keys.firstOrNull()
            if (eldest != null) deletionCounts.remove(eldest)
        }
        if (nextCount >= USER_EXCEPTION_BACKSPACE_THRESHOLD) {
            if (learnedExceptions.size >= MAX_USER_EXCEPTIONS) {
                val eldest = learnedExceptions.firstOrNull()
                if (eldest != null) learnedExceptions.remove(eldest)
            }
            learnedExceptions.add(normalized)
            return true
        }
        return false
    }

    @Synchronized
    fun isUserException(patternKey: String): Boolean {
        if (learnedExceptions.isEmpty() || patternKey.isEmpty()) return false
        return patternKey.trim().lowercase(Locale.US) in learnedExceptions
    }

    @Synchronized
    fun clearUserExceptions() {
        deletionCounts.clear()
        learnedExceptions.clear()
    }

    @Synchronized
    fun getLearnedUserExceptions(): Set<String> = learnedExceptions.toSet()

    fun buildPatternKey(before: CharSequence?, triggerChar: Char): String {
        if (before.isNullOrEmpty()) return ""
        var i = before.length - 2
        while (i >= 0 && !before[i].isWhitespace()) i--
        val token = before.subSequence(i + 1, before.length - 1).toString()
        if (token.isEmpty()) return ""
        return "$token$triggerChar"
    }
}

/**
 * Lightweight, real-time, whole-token Context-Aware Dot Detection System for Smart Space.
 */
object SmartSpaceDotDetector {

    private val TOKEN_BOUNDARY_CHARS: Set<Char> = setOf(
        '(', ')', '[', ']', '{', '}', '<', '>',
        '"', '\'', '`', ',', ';', '!', '?', '।', '॥',
        '«', '»', '“', '”', '‘', '’', '\u00A0'
    )

    private val OPENING_BRACKET_CHARS: Set<Char> = setOf('(', '[', '{')

    fun shouldInsertSpaceAfterDot(
        before: CharSequence,
        nextText: String,
        after: CharSequence? = null,
        editorContext: DotEditorContext? = null
    ): Boolean {
        return evaluateDotDecision(before, nextText, after, editorContext) == SmartSpaceDecision.ALLOW_SPACE
    }

    fun evaluateDotDecision(
        before: CharSequence,
        nextText: String,
        after: CharSequence? = null,
        editorContext: DotEditorContext? = null
    ): SmartSpaceDecision {
        if (before.isEmpty() || before[before.length - 1] != '.' || nextText.isEmpty()) {
            return SmartSpaceDecision.BLOCK_SPACE
        }
        val firstNext = nextText[0]
        if (firstNext == ' ' ||
            firstNext == '\u00A0' ||
            firstNext == '\n' ||
            firstNext == '\r' ||
            firstNext == '\t' ||
            firstNext == '.'
        ) {
            return SmartSpaceDecision.BLOCK_SPACE
        }

        // Duplicate space guard when spacing already exists right after the cursor.
        if (!after.isNullOrEmpty()) {
            val firstAfter = after[0]
            if (firstAfter == ' ' || firstAfter == '\u00A0' || firstAfter == '\t') {
                return SmartSpaceDecision.BLOCK_SPACE
            }
        }

        // Priority 1: Explicit editor context & InputType
        if (editorContext?.shouldSuppressDotSmartSpace() == true) {
            return SmartSpaceDecision.BLOCK_SPACE
        }

        // Handle '.' immediately following ']' (array[0].name) or ')' (getUser().name vs See note (1). Then)
        if (before.length >= 2) {
            val charBeforeDot = before[before.length - 2]
            if (charBeforeDot == ']') {
                return SmartSpaceDecision.BLOCK_SPACE
            }
            if (charBeforeDot == ')') {
                return evaluateDotAfterClosingParen(before, firstNext, after)
            }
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
            return SmartSpaceDecision.BLOCK_SPACE
        }
        val prefixBeforeToken = before.subSequence(0, tokenStart).toString()

        // Extract whole token after the dot (combining incoming text + existing text after cursor)
        val nextPart = extractLeadingToken(nextText)
        val afterPart = if (!after.isNullOrEmpty()) extractLeadingToken(after) else ""
        val combinedRight = nextPart + afterPart

        if (combinedRight.isEmpty()) {
            if (firstNext in OPENING_BRACKET_CHARS &&
                !leftRaw.endsWith('.') &&
                !isTechnicalOrComplexLeft(leftRaw) &&
                !hasCodePrefixOperator(prefixBeforeToken) &&
                leftRaw.lowercase(Locale.US) !in SmartSpaceConfig.PROGRAMMING_RECEIVERS &&
                (leftRaw[0] in 'A'..'Z' || prefixBeforeToken.trimEnd().isNotEmpty())
            ) {
                return SmartSpaceDecision.ALLOW_SPACE
            }
            return SmartSpaceDecision.BLOCK_SPACE
        }

        // Priority 2 (structural URL / Path / Email checks must apply even if left ends with '.', e.g. gemini.google.com/....)
        if (leftRaw.contains("://") ||
            leftRaw.contains('@') ||
            leftRaw.contains('/') ||
            leftRaw.contains('\\') ||
            combinedRight.contains("://") ||
            combinedRight.contains('@') ||
            combinedRight.contains('/') ||
            combinedRight.contains('\\')
        ) {
            return SmartSpaceDecision.BLOCK_SPACE
        }

        val rightFirstSegment = extractFirstRightSegment(combinedRight)
        val dotsInLeft = leftRaw.count { it == '.' }
        val rightDotCount = combinedRight.count { it == '.' }
        val isEllipsisLeft = leftRaw.endsWith('.')

        if (!isEllipsisLeft) {
            if (leftRaw.equals("www", ignoreCase = true)) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            if (dotsInLeft >= 1 || rightDotCount >= 1) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            val rightLower = rightFirstSegment.lowercase(Locale.US)
            val matchesExtensionOrTldCase =
                isAllLowerAscii(rightFirstSegment) ||
                    (isAllUpperAscii(leftRaw) && isAllUpperAscii(rightFirstSegment))

            if (matchesExtensionOrTldCase &&
                isDomainHostLabel(leftRaw) &&
                rightLower in SmartSpaceConfig.DOMAIN_TLDS
            ) {
                if (rightFirstSegment.length <= 2 &&
                    firstNext in 'a'..'z' &&
                    afterPart.isEmpty() &&
                    leftRaw.all { it in 'a'..'z' || it in 'A'..'Z' } &&
                    !isAllUpperAscii(leftRaw) &&
                    leftRaw.lowercase(Locale.US) !in SmartSpaceConfig.PROGRAMMING_RECEIVERS
                ) {
                    return SmartSpaceDecision.PENDING
                }
                return SmartSpaceDecision.BLOCK_SPACE
            }

            // Priority 3: File Name & Extension (including Bangla/Unicode stems like রিপোর্ট.pdf)
            if (matchesExtensionOrTldCase && rightLower in SmartSpaceConfig.FILE_EXTENSIONS) {
                if (rightFirstSegment.length == 1 &&
                    firstNext in 'a'..'z' &&
                    afterPart.isEmpty() &&
                    leftRaw.all { it in 'a'..'z' || it in 'A'..'Z' } &&
                    !isAllUpperAscii(leftRaw) &&
                    leftRaw.lowercase(Locale.US) !in SmartSpaceConfig.PROGRAMMING_RECEIVERS
                ) {
                    return SmartSpaceDecision.PENDING
                }
                return SmartSpaceDecision.BLOCK_SPACE
            }
            if (hasFilenameStemMarkers(leftRaw) && isAllLowerAsciiAlphaNum(rightFirstSegment)) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            // Priority 4: IP Address & Numeric / Decimal / Version / Date
            if (isAnyDigit(leftRaw[leftRaw.length - 1]) && isAnyDigit(firstNext)) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            // Priority 5: Programming & Technical Expressions
            if (leftRaw.contains('_') ||
                hasDollarIdentifier(leftRaw) ||
                leftRaw.contains('=') ||
                combinedRight.contains('_') ||
                hasDollarIdentifier(combinedRight) ||
                combinedRight.contains('=')
            ) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            if (hasCodePrefixOperator(prefixBeforeToken)) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            if (hasInternalUppercase(rightFirstSegment)) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            if (isAllUpperAscii(leftRaw) && isAllUpperAscii(rightFirstSegment) && rightFirstSegment.length >= 2) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            val leftLower = leftRaw.lowercase(Locale.US)
            if (leftLower in SmartSpaceConfig.PROGRAMMING_RECEIVERS &&
                (firstNext in 'a'..'z' ||
                    isAllUpperAscii(rightFirstSegment) ||
                    leftRaw in SmartSpaceConfig.CAPITALIZED_CLASS_RECEIVERS)
            ) {
                return SmartSpaceDecision.BLOCK_SPACE
            }

            if (leftRaw.length == 1 &&
                leftRaw[0] in 'A'..'Z' &&
                combinedRight.length == 1 &&
                combinedRight[0] in 'A'..'Z'
            ) {
                return SmartSpaceDecision.BLOCK_SPACE
            }
        }

        // Priority 6: Normal Sentence Punctuation & Title Abbreviations
        if (isNonAsciiLetter(firstNext)) {
            if (!isEllipsisLeft &&
                containsBengali(leftRaw) &&
                leftRaw !in SmartSpaceConfig.BENGALI_TITLE_ABBREVIATIONS &&
                (dotsInLeft >= 1 || isSingleBengaliInitialSyllable(leftRaw))
            ) {
                // Protects Bengali initials such as এ.বি.সি. while allowing ড., ডা., মো., প্রফ.
                return SmartSpaceDecision.BLOCK_SPACE
            }
            return SmartSpaceDecision.ALLOW_SPACE
        }

        if (firstNext in 'A'..'Z') {
            if (!isEllipsisLeft && afterPart.isNotEmpty()) {
                // Cursor is inside an existing contiguous token right after the dot
                return SmartSpaceDecision.BLOCK_SPACE
            }
            return SmartSpaceDecision.ALLOW_SPACE
        }

        // Priority 7: Pending / Conservative fallback for incomplete or ambiguous lowercase tokens
        if (!isEllipsisLeft &&
            firstNext in 'a'..'z' &&
            combinedRight.length <= 2 &&
            leftRaw.all { it in 'a'..'z' || it in 'A'..'Z' }
        ) {
            return SmartSpaceDecision.PENDING
        }

        return SmartSpaceDecision.BLOCK_SPACE
    }

    private fun evaluateDotAfterClosingParen(
        before: CharSequence,
        firstNext: Char,
        after: CharSequence?
    ): SmartSpaceDecision {
        // Lowercase or digit after ').' indicates member/method chaining (e.g. getUser().name)
        if (firstNext in 'a'..'z' || isAnyDigit(firstNext)) {
            return SmartSpaceDecision.BLOCK_SPACE
        }
        // Check matching '(' to distinguish function call chaining "getUser().Name" from prose "See note (1). Then"
        var depth = 0
        var openParenIdx = -1
        for (i in before.length - 2 downTo 0) {
            val ch = before[i]
            if (ch == ')') depth++
            else if (ch == '(') {
                depth--
                if (depth == 0) {
                    openParenIdx = i
                    break
                }
            }
        }
        if (openParenIdx > 0) {
            val charBeforeOpen = before[openParenIdx - 1]
            if (charBeforeOpen in 'a'..'z' ||
                charBeforeOpen in 'A'..'Z' ||
                charBeforeOpen in '0'..'9' ||
                charBeforeOpen == '_' ||
                charBeforeOpen == '$'
            ) {
                return SmartSpaceDecision.BLOCK_SPACE
            }
        }
        if (!after.isNullOrEmpty() && extractLeadingToken(after).isNotEmpty()) {
            return SmartSpaceDecision.BLOCK_SPACE
        }
        return if (firstNext in 'A'..'Z' || isNonAsciiLetter(firstNext)) {
            SmartSpaceDecision.ALLOW_SPACE
        } else {
            SmartSpaceDecision.BLOCK_SPACE
        }
    }

    private fun containsBengali(s: String): Boolean {
        for (ch in s) {
            if (ch in '\u0980'..'\u09FF') return true
        }
        return false
    }

    private fun isSingleBengaliInitialSyllable(s: String): Boolean {
        if (s.isEmpty() || s.length > 2) return false
        var baseCount = 0
        for (ch in s) {
            if (isAnyDigit(ch)) return false
            val isVowelSignOrMark = ch in '\u09BE'..'\u09CD' || ch == '\u09D7' || ch in '\u0981'..'\u0983'
            if (!isVowelSignOrMark) {
                if (!Character.isLetter(ch)) return false
                baseCount++
            }
        }
        return baseCount == 1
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
            if (ch == '.' || ch == '/' || ch == '\\' || ch == ':' || ch == '?' || ch == '#' || ch == '@') {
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
            leftRaw.contains('\\') ||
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

    private fun hasDollarIdentifier(s: String): Boolean {
        for (i in s.indices) {
            if (s[i] != '$') continue
            val prevIsIdent = i > 0 && (s[i - 1] in 'a'..'z' || s[i - 1] in 'A'..'Z' || s[i - 1] == '_')
            val nextIsIdent = i + 1 < s.length && (s[i + 1] in 'a'..'z' || s[i + 1] in 'A'..'Z' || s[i + 1] == '_' || s[i + 1] == '$')
            if (prevIsIdent || nextIsIdent) return true
        }
        return false
    }

    private fun isAnyDigit(ch: Char): Boolean {
        return ch in '0'..'9' || ch in '\u09E6'..'\u09EF'
    }

    private fun isNonAsciiLetter(ch: Char): Boolean {
        return ch.code > 127 && !isAnyDigit(ch) && Character.isLetter(ch)
    }
}
