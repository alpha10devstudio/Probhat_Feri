package com.alpha10.probhatferi.typing

import android.text.InputType
import java.util.Locale

enum class SmartSpaceMode {
    NORMAL_TEXT,
    CODE_CONTEXT,
    URL_AND_TECHNICAL
}

enum class CodeConfidence {
    NONE,
    LOW,
    MEDIUM,
    HIGH
}

data class CodeContextAssessment(
    val mode: SmartSpaceMode = SmartSpaceMode.NORMAL_TEXT,
    val confidence: CodeConfidence = CodeConfidence.NONE,
    val isInCommentOrDoc: Boolean = false,
    val hasLocalCodeToken: Boolean = false,
    val isVerifiedCodeEditorPackage: Boolean = false
) {
    val shouldSuppressAllAutoSpace: Boolean
        get() = (mode == SmartSpaceMode.CODE_CONTEXT && !isInCommentOrDoc) || hasLocalCodeToken
}

/**
 * Lightweight, confidence-based Code Context & Code Editor Detection engine.
 *
 * Combines multiple signals within the bounded surrounding text window provided by
 * Android InputConnection:
 * - Verified Android code-editor package names (never guessed; no desktop IDEs)
 * - EditorInfo / InputType / field hint signals
 * - Multi-signal programming syntax scoring (JS, PHP, HTML, CSS, Python, Java/Kotlin)
 * - Comment / Documentation isolation so prose inside code comments retains Smart Space
 * - Real-time context switching between Code and Normal Text
 */
object CodeContextDetector {

    private data class AssessmentCacheKey(
        val before: String,
        val after: String,
        val nextText: String,
        val inputType: Int,
        val isEmailOrUrl: Boolean,
        val isPassword: Boolean,
        val isNumberOrPhone: Boolean,
        val isTechnicalOrCodeField: Boolean,
        val packageName: String?
    )

    private const val MAX_ASSESSMENT_CACHE = 8

    private val assessmentCache = object : LinkedHashMap<AssessmentCacheKey, CodeContextAssessment>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<AssessmentCacheKey, CodeContextAssessment>?): Boolean {
            return size > MAX_ASSESSMENT_CACHE
        }
    }

    private val DIRECTIVE_HASH_PREFIXES: List<String> = listOf(
        "#include", "#define", "#ifdef", "#ifndef", "#endif", "#else", "#elif", "#pragma", "#region", "#endregion"
    )

    fun isVerifiedCodeEditorPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return packageName.lowercase(Locale.US) in SmartSpaceConfig.VERIFIED_ANDROID_EDITOR_PACKAGES
    }

    fun assess(
        before: CharSequence?,
        after: CharSequence? = null,
        nextText: String = "",
        editorContext: DotEditorContext? = null
    ): CodeContextAssessment {
        val beforeStr = before?.toString().orEmpty()
        val afterStr = after?.toString().orEmpty()
        val cacheKey = AssessmentCacheKey(
            before = beforeStr,
            after = afterStr,
            nextText = nextText,
            inputType = editorContext?.inputType ?: 0,
            isEmailOrUrl = editorContext?.isEmailOrUrl ?: false,
            isPassword = editorContext?.isPassword ?: false,
            isNumberOrPhone = editorContext?.isNumberOrPhone ?: false,
            isTechnicalOrCodeField = editorContext?.isTechnicalOrCodeField ?: false,
            packageName = editorContext?.packageName
        )
        synchronized(assessmentCache) {
            assessmentCache[cacheKey]?.let { return it }
        }
        val computed = assessUncached(beforeStr, afterStr, nextText, editorContext)
        synchronized(assessmentCache) {
            assessmentCache[cacheKey] = computed
        }
        return computed
    }

    private fun assessUncached(
        beforeStr: String,
        afterStr: String,
        nextText: String,
        editorContext: DotEditorContext?
    ): CodeContextAssessment {
        val verifiedPkg = isVerifiedCodeEditorPackage(editorContext?.packageName)

        // Explicit Email/URL/Number/Password editor classes take top priority as technical/sensitive.
        if (editorContext != null && isExplicitNonProseInputType(editorContext)) {
            return CodeContextAssessment(
                mode = SmartSpaceMode.URL_AND_TECHNICAL,
                confidence = CodeConfidence.HIGH,
                isInCommentOrDoc = false,
                hasLocalCodeToken = false,
                isVerifiedCodeEditorPackage = verifiedPkg
            )
        }

        val paragraphBefore = extractCurrentParagraph(beforeStr)
        val currentLineBefore = extractCurrentLine(paragraphBefore)
        val currentLineAfter = extractCurrentLineAfter(afterStr)
        val currentLineCombined = currentLineBefore + nextText + currentLineAfter

        val commentInfo = detectCommentOrDoc(paragraphBefore, currentLineBefore)
        if (commentInfo.isInComment) {
            val commentLine = commentInfo.lineBodyAfterMarker + nextText + currentLineAfter
            val commentCodeScore = scoreSyntaxSignals(commentLine)
            val hasLocalCode = commentCodeScore >= 2 || hasLocalCodeToken(commentInfo.lineBodyAfterMarker, nextText)
            return CodeContextAssessment(
                mode = if (hasLocalCode) SmartSpaceMode.CODE_CONTEXT else SmartSpaceMode.NORMAL_TEXT,
                confidence = if (hasLocalCode) CodeConfidence.MEDIUM else CodeConfidence.LOW,
                isInCommentOrDoc = true,
                hasLocalCodeToken = hasLocalCode,
                isVerifiedCodeEditorPackage = verifiedPkg
            )
        }

        val lineScore = scoreSyntaxSignals(currentLineCombined)
        val paragraphCombined = paragraphBefore + nextText + currentLineAfter
        val paragraphScore = if (paragraphBefore.length == currentLineBefore.length) {
            lineScore
        } else {
            scoreSyntaxSignals(paragraphCombined)
        }
        val localCode = hasLocalCodeToken(currentLineBefore, nextText)

        // Verified code editor package or explicit code-field hint -> High Confidence Code Mode
        if (verifiedPkg || editorContext?.isTechnicalOrCodeField == true) {
            return CodeContextAssessment(
                mode = SmartSpaceMode.CODE_CONTEXT,
                confidence = CodeConfidence.HIGH,
                isInCommentOrDoc = false,
                hasLocalCodeToken = localCode || lineScore >= 1,
                isVerifiedCodeEditorPackage = verifiedPkg
            )
        }

        // High-confidence multi-signal syntax detection on current line or paragraph
        if (lineScore >= 3 || (lineScore >= 1 && paragraphScore >= 4)) {
            return CodeContextAssessment(
                mode = SmartSpaceMode.CODE_CONTEXT,
                confidence = CodeConfidence.HIGH,
                isInCommentOrDoc = false,
                hasLocalCodeToken = localCode || lineScore >= 2,
                isVerifiedCodeEditorPackage = false
            )
        }

        // Unclosed code block or HTML tag in current paragraph when current line looks code-shaped
        if (paragraphScore >= 3 && hasUnclosedCodeStructure(paragraphBefore) && isCodeContinuationLine(currentLineBefore)) {
            return CodeContextAssessment(
                mode = SmartSpaceMode.CODE_CONTEXT,
                confidence = CodeConfidence.HIGH,
                isInCommentOrDoc = false,
                hasLocalCodeToken = true,
                isVerifiedCodeEditorPackage = false
            )
        }

        // Medium confidence: local code token/expression without forcing whole-editor Code Mode
        if (lineScore >= 2 || localCode) {
            return CodeContextAssessment(
                mode = SmartSpaceMode.CODE_CONTEXT,
                confidence = CodeConfidence.MEDIUM,
                isInCommentOrDoc = false,
                hasLocalCodeToken = true,
                isVerifiedCodeEditorPackage = false
            )
        }

        return CodeContextAssessment(
            mode = SmartSpaceMode.NORMAL_TEXT,
            confidence = if (lineScore == 1) CodeConfidence.LOW else CodeConfidence.NONE,
            isInCommentOrDoc = false,
            hasLocalCodeToken = false,
            isVerifiedCodeEditorPackage = false
        )
    }

    fun isExplicitNonProseInputType(ctx: DotEditorContext): Boolean {
        if (ctx.isEmailOrUrl || ctx.isPassword || ctx.isNumberOrPhone) return true
        val klass = ctx.inputType and InputType.TYPE_MASK_CLASS
        val variation = ctx.inputType and InputType.TYPE_MASK_VARIATION
        if (klass == InputType.TYPE_CLASS_NUMBER || klass == InputType.TYPE_CLASS_PHONE) return true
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

    fun hasCodeOperatorOrPunctuationConflict(before: CharSequence?, nextText: String): Boolean {
        if (before.isNullOrEmpty()) return false
        val len = before.length
        val last = before[len - 1]
        if (last == '!') {
            // Walk past combined prose punctuation ("Really?!", "Stop!!") to distinguish from unary ! ("!valid", "if (!x)")
            var idx = len - 2
            while (idx >= 0 && (before[idx] == '!' || before[idx] == '?')) {
                idx--
            }
            if (idx < 0 || !isWordEndChar(before[idx])) {
                return true
            }
        }
        if (before.endsWith("?.") || before.endsWith("::")) {
            return true
        }
        if (before.endsWith("??") && (len == 2 || !isWordEndChar(before[len - 3]))) {
            return true
        }
        if (nextText.isEmpty()) return false
        val firstNext = nextText[0]
        if (firstNext == '=' || firstNext == '+' || firstNext == '*' ||
            firstNext == '%' || firstNext == '&' || firstNext == '|' ||
            firstNext == '^' || firstNext == '~' || firstNext == '<' || firstNext == '>'
        ) {
            return true
        }
        return false
    }

    fun shouldSkipTrailingSpaceStripForCode(
        before: CharSequence?,
        punctuationToCommit: String,
        editorContext: DotEditorContext?
    ): Boolean {
        if (before.isNullOrEmpty()) return false
        val assessment = assess(before, after = null, nextText = punctuationToCommit, editorContext = editorContext)
        if (assessment.mode == SmartSpaceMode.CODE_CONTEXT && !assessment.isInCommentOrDoc) {
            return true
        }
        // Protect spaced operators even in mixed/local snippets: "if (a != b)", "a ? b : c", "a ?? b", "for ( ; ; )"
        val trimmed = before.toString().trimEnd()
        if (trimmed.isEmpty()) return false
        if (punctuationToCommit == "!" || punctuationToCommit == "?" || punctuationToCommit == ":") {
            if (assessment.hasLocalCodeToken || scoreSyntaxSignals(trimmed) >= 1) {
                return true
            }
        }
        if (punctuationToCommit == ";" && trimmed.endsWith("(")) {
            return true
        }
        return false
    }

    private data class CommentDetection(
        val isInComment: Boolean,
        val lineBodyAfterMarker: String = ""
    )

    private fun detectCommentOrDoc(paragraphBefore: String, currentLineBefore: String): CommentDetection {
        val trimmed = currentLineBefore.trimStart()

        // 1. Line comment // (JavaScript, TypeScript, Java, Kotlin, C/C++, PHP, Go, Rust)
        if (trimmed.startsWith("//")) {
            return CommentDetection(true, trimmed.substring(2))
        }
        val inlineSlashSlash = findUnquotedCommentSlashSlash(currentLineBefore)
        if (inlineSlashSlash >= 0) {
            return CommentDetection(true, currentLineBefore.substring(inlineSlashSlash + 2))
        }

        // 2. Hash comment # (Python, Shell, YAML, PHP) excluding preprocessor directives and CSS #id {
        if (trimmed.startsWith("#")) {
            val lower = trimmed.lowercase(Locale.US)
            val isDirective = DIRECTIVE_HASH_PREFIXES.any { lower.startsWith(it) }
            val looksLikeCssId = trimmed.contains('{') || (trimmed.length >= 2 && trimmed[1] != ' ' && trimmed.contains('.'))
            if (!isDirective && !looksLikeCssId) {
                return CommentDetection(true, trimmed.substring(1))
            }
        }

        // 3. SQL / Lua line comment --
        if (trimmed == "--" || trimmed.startsWith("-- ")) {
            return CommentDetection(true, trimmed.substring(2))
        }

        // 4. Block comment /* ... */ or JSDoc/KDoc * line
        val lastBlockOpen = paragraphBefore.lastIndexOf("/*")
        val lastBlockClose = paragraphBefore.lastIndexOf("*/")
        if (lastBlockOpen >= 0 && lastBlockOpen > lastBlockClose) {
            val body = if (currentLineBefore.contains("/*")) {
                currentLineBefore.substringAfterLast("/*")
            } else {
                trimmed.removePrefix("*")
            }
            return CommentDetection(true, body)
        }
        if (trimmed == "*" || trimmed.startsWith("* ")) {
            return CommentDetection(true, trimmed.removePrefix("*"))
        }

        // 5. HTML / XML comment <!-- ... -->
        val lastHtmlOpen = paragraphBefore.lastIndexOf("<!--")
        val lastHtmlClose = paragraphBefore.lastIndexOf("-->")
        if (lastHtmlOpen >= 0 && lastHtmlOpen > lastHtmlClose) {
            val body = if (currentLineBefore.contains("<!--")) {
                currentLineBefore.substringAfterLast("<!--")
            } else {
                currentLineBefore
            }
            return CommentDetection(true, body)
        }

        return CommentDetection(false)
    }

    private fun findUnquotedCommentSlashSlash(line: String): Int {
        var inSingle = false
        var inDouble = false
        var escaped = false
        var i = 0
        while (i < line.length - 1) {
            val ch = line[i]
            if (escaped) {
                escaped = false
                i++
                continue
            }
            if (ch == '\\' && (inSingle || inDouble)) {
                escaped = true
                i++
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
            } else if (ch == '"' && !inSingle) {
                inDouble = !inDouble
            } else if (!inSingle && !inDouble && ch == '/' && line[i + 1] == '/') {
                if (i == 0 || line[i - 1] != ':') {
                    return i
                }
            }
            i++
        }
        return -1
    }

    private fun hasLocalCodeToken(currentLineBefore: String, nextText: String): Boolean {
        if (currentLineBefore.isEmpty()) return false
        var i = currentLineBefore.length - 1
        while (i >= 0 && !currentLineBefore[i].isWhitespace() &&
            currentLineBefore[i] != '(' && currentLineBefore[i] != '{' && currentLineBefore[i] != '[' &&
            currentLineBefore[i] != ',' && currentLineBefore[i] != ';' &&
            currentLineBefore[i] != '।' && currentLineBefore[i] != '॥'
        ) {
            i--
        }
        val token = currentLineBefore.substring(i + 1) + nextText
        if (token.isEmpty()) return false

        // PHP variable ($user, $this->) or scope/optional chaining operators
        if (token.length >= 2 && token[0] == '$' && (token[1] in 'a'..'z' || token[1] in 'A'..'Z' || token[1] == '_')) {
            return true
        }
        val qqIdx = token.indexOf("??")
        val hasCodeNullish = qqIdx >= 0 && (qqIdx == 0 || !isWordEndChar(token[qqIdx - 1]))
        if (token.contains("->") || token.contains("=>") || token.contains("::") ||
            token.contains("?.") || hasCodeNullish || token.contains("===") ||
            token.contains("!==") || token.contains("==") || token.contains("!=")
        ) {
            return true
        }

        // CSS pseudo-class / selector token (.btn:hover)
        if (token.length >= 3 && token[0] == '.' && token.contains(':')) {
            return true
        }

        // Known programming receiver dot expression (console.log, document.title, window.location)
        val dotIdx = token.indexOf('.')
        if (dotIdx > 0) {
            val headLower = token.substring(0, dotIdx).lowercase(Locale.US)
            if (headLower in SmartSpaceConfig.CORE_CODE_RECEIVERS) {
                return true
            }
            // Package / multi-dot identifier (com.example.app)
            if (token.count { it == '.' } >= 2 && !token.contains("..")) {
                return true
            }
        }

        // Function call / method call shape inside current expression (e.g. "print(" or "foo(")
        if (currentLineBefore.contains('(')) {
            val parenIdx = currentLineBefore.lastIndexOf('(')
            if (parenIdx > 0 && isIdentifierChar(currentLineBefore[parenIdx - 1])) {
                return true
            }
        }

        return false
    }

    internal fun scoreSyntaxSignals(text: String): Int {
        if (text.isEmpty()) return 0
        var score = 0
        var syntaxPunctSeen = false

        var hasCompositeOp = false
        var hasPhpVar = false
        var hasHtmlTag = false
        var hasCssBlock = false
        var hasCodeAssignment = false
        var hasCurly = false
        var hasSemicolon = false
        var hasFnCall = false
        var hasSnakeCase = false
        var hardKeywordCount = 0
        var softKeywordCount = 0

        val n = text.length
        var i = 0
        var inSingle = false
        var inDouble = false
        var escaped = false

        // CSS rule heuristic on trimmed line: ".class { ... }" or "#id { ... }"
        val trimmed = text.trimStart()
        if ((trimmed.startsWith('.') || trimmed.startsWith('#')) &&
            trimmed.length >= 3 &&
            (trimmed[1] in 'a'..'z' || trimmed[1] in 'A'..'Z' || trimmed[1] == '_' || trimmed[1] == '-') &&
            trimmed.contains('{')
        ) {
            hasCssBlock = true
            syntaxPunctSeen = true
        }

        while (i < n) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                i++
                continue
            }
            if ((inSingle || inDouble) && ch == '\\') {
                escaped = true
                i++
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                i++
                continue
            }
            if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                i++
                continue
            }
            if (inSingle || inDouble) {
                i++
                continue
            }

            // Two-char composite operators outside quotes
            if (i + 1 < n) {
                val next = text[i + 1]
                val isDoubleQuestionOp = ch == '?' && next == '?' &&
                    (i == 0 || !isWordEndChar(text[i - 1]) || (i + 2 < n && text[i + 2] == '='))
                val isComposite = (ch == '=' && (next == '>' || next == '=')) ||
                    (ch == '-' && (next == '>' || next == '=' || next == '-')) ||
                    (ch == '+' && (next == '=' || next == '+')) ||
                    (ch == '*' && next == '=') ||
                    (ch == '/' && next == '=') ||
                    (ch == '!' && next == '=') ||
                    (ch == '<' && next == '=') ||
                    (ch == '>' && next == '=') ||
                    (ch == ':' && next == ':') ||
                    (ch == '?' && next == '.') ||
                    isDoubleQuestionOp ||
                    (ch == '&' && next == '&') ||
                    (ch == '|' && next == '|')
                if (isComposite) {
                    hasCompositeOp = true
                    syntaxPunctSeen = true
                }
            }

            when (ch) {
                '{' , '}' -> {
                    hasCurly = true
                    syntaxPunctSeen = true
                }
                ';' -> {
                    if (i > 0 && !text[i - 1].isWhitespace()) {
                        hasSemicolon = true
                    }
                    syntaxPunctSeen = true
                }
                '$' -> {
                    if (i + 1 < n && (text[i + 1] in 'a'..'z' || text[i + 1] in 'A'..'Z' || text[i + 1] == '_')) {
                        hasPhpVar = true
                        syntaxPunctSeen = true
                    }
                }
                '<' -> {
                    if (i + 1 < n) {
                        val afterLt = text[i + 1]
                        if (afterLt in 'a'..'z' || afterLt in 'A'..'Z' ||
                            (afterLt == '/' && i + 2 < n && (text[i + 2] in 'a'..'z' || text[i + 2] in 'A'..'Z'))
                        ) {
                            if (text.indexOf('>', i + 1) > i || text.indexOf('=', i + 1) > i) {
                                hasHtmlTag = true
                                syntaxPunctSeen = true
                            }
                        }
                    }
                }
                '=' -> {
                    // Check identifier before '=' (excluding URL scheme/query tokens containing ://)
                    var j = i - 1
                    while (j >= 0 && text[j] == ' ') j--
                    if (j >= 0 && (isIdentifierChar(text[j]) || text[j] == ']' || text[j] == ')')) {
                        // Ensure this isn't a URL query parameter like https://example.com?a=1
                        var tokenStart = j
                        while (tokenStart > 0 && !text[tokenStart - 1].isWhitespace()) tokenStart--
                        val precedingToken = text.substring(tokenStart, j + 1)
                        if (!precedingToken.contains("://")) {
                            hasCodeAssignment = true
                            syntaxPunctSeen = true
                        }
                    }
                }
                '(' -> {
                    if (i > 0 && isIdentifierChar(text[i - 1])) {
                        hasFnCall = true
                        syntaxPunctSeen = true
                    } else if (i > 0 && text[i - 1] == ' ') {
                        syntaxPunctSeen = true
                    }
                }
                ':', '[', ']' -> syntaxPunctSeen = true
            }

            // Scan ASCII identifier / keyword tokens
            if (ch in 'a'..'z' || ch in 'A'..'Z' || ch == '_') {
                val start = i
                var hasInternalUnderscore = false
                i++
                while (i < n && isIdentifierChar(text[i])) {
                    if (text[i] == '_' && i > start && i + 1 < n && isIdentifierChar(text[i + 1])) {
                        hasInternalUnderscore = true
                    }
                    i++
                }
                if (hasInternalUnderscore) {
                    hasSnakeCase = true
                }
                val wordLower = text.substring(start, i).lowercase(Locale.US)
                when {
                    wordLower in SmartSpaceConfig.HARD_PROGRAMMING_KEYWORDS -> hardKeywordCount++
                    wordLower in SmartSpaceConfig.SOFT_PROGRAMMING_KEYWORDS -> softKeywordCount++
                }
                continue
            }

            i++
        }

        if (hasPhpVar) score += 3
        if (hasHtmlTag) score += 3
        if (hasCssBlock) score += 3
        if (hasCompositeOp) score += 3
        if (hasCodeAssignment) score += 2
        if (hasCurly) score += 2
        if (hasSemicolon) score += 1
        if (hasFnCall) score += 2
        if (hasSnakeCase) score += 1

        if (hardKeywordCount > 0) {
            score += if (syntaxPunctSeen) hardKeywordCount * 2 else 1
        }
        if (softKeywordCount > 0 && syntaxPunctSeen) {
            score += softKeywordCount * 2
        }

        return score
    }

    private fun hasUnclosedCodeStructure(paragraphBefore: String): Boolean {
        var braceBalance = 0
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (ch in paragraphBefore) {
            if (escaped) {
                escaped = false
                continue
            }
            if ((inSingle || inDouble) && ch == '\\') {
                escaped = true
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
            } else if (ch == '"' && !inSingle) {
                inDouble = !inDouble
            } else if (!inSingle && !inDouble) {
                if (ch == '{') braceBalance++
                else if (ch == '}') braceBalance--
            }
        }
        return braceBalance > 0
    }

    private fun isCodeContinuationLine(currentLineBefore: String): Boolean {
        if (currentLineBefore.isEmpty()) return false
        return currentLineBefore.startsWith("  ") ||
            currentLineBefore.startsWith("\t") ||
            scoreSyntaxSignals(currentLineBefore) >= 1
    }

    private fun extractCurrentParagraph(before: String): String {
        val lastBlankLf = before.lastIndexOf("\n\n")
        val lastBlankCrLf = before.lastIndexOf("\r\n\r\n")
        val splitIdx = when {
            lastBlankCrLf > lastBlankLf -> lastBlankCrLf + 4
            lastBlankLf >= 0 -> lastBlankLf + 2
            else -> 0
        }
        return if (splitIdx == 0) before else before.substring(splitIdx)
    }

    private fun extractCurrentLine(text: String): String {
        val idx = text.lastIndexOf('\n')
        return if (idx < 0) text else text.substring(idx + 1)
    }

    private fun extractCurrentLineAfter(after: String): String {
        val idx = after.indexOf('\n')
        return if (idx < 0) after else after.substring(0, idx)
    }

    private fun isIdentifierChar(ch: Char): Boolean {
        return (ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9') || ch == '_' || ch == '$'
    }

    private fun isWordEndChar(ch: Char): Boolean {
        if (Character.isLetterOrDigit(ch)) return true
        val charType = Character.getType(ch)
        if (charType == Character.NON_SPACING_MARK.toInt() ||
            charType == Character.COMBINING_SPACING_MARK.toInt() ||
            charType == Character.ENCLOSING_MARK.toInt()
        ) {
            return true
        }
        return ch == ')' || ch == ']' || ch == '}' || ch == '"' || ch == '\'' || ch == '`'
    }
}
