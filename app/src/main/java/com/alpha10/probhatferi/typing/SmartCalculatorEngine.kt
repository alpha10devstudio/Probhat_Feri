package com.alpha10.probhatferi.typing

import com.alpha10.probhatferi.data.KeyboardLanguage
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

sealed interface CalculatorEvaluation {
    data object Empty : CalculatorEvaluation
    data object Incomplete : CalculatorEvaluation
    data object DivisionByZero : CalculatorEvaluation
    data object Invalid : CalculatorEvaluation
    data class Valid(
        val value: BigDecimal,
        val formattedResult: String
    ) : CalculatorEvaluation
}

/**
 * Safe recursive-descent mathematical expression evaluator and expression buffer
 * for PROBHAT FERI's inline Smart Calculator. Never executes dynamic code or eval().
 */
object SmartCalculatorEngine {

    const val MAX_EXPRESSION_LENGTH = 60

    private val CALC_MC = MathContext(16, RoundingMode.HALF_UP)
    private val HUNDRED = BigDecimal("100")

    private class CalcDivisionByZeroException : RuntimeException()
    private class CalcIncompleteException : RuntimeException()
    private class CalcInvalidException : RuntimeException()

    private sealed interface Token {
        data class Number(val value: BigDecimal) : Token
        data class Operator(val symbol: Char) : Token
        data object Percent : Token
        data class OpenBracket(val symbol: Char) : Token
        data class CloseBracket(val symbol: Char) : Token
    }

    fun localizeDigits(input: String, language: KeyboardLanguage): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when {
                    language == KeyboardLanguage.BENGALI && ch in '0'..'9' ->
                        ('\u09E6'.code + (ch - '0')).toChar()
                    language == KeyboardLanguage.ENGLISH && ch in '\u09E6'..'\u09EF' ->
                        ('0'.code + (ch - '\u09E6')).toChar()
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun normalizeForParsing(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when (ch) {
                    in '\u09E6'..'\u09EF' -> ('0'.code + (ch - '\u09E6')).toChar()
                    '\u2212' -> '-'
                    '\u00D7' -> '*'
                    '\u00F7' -> '/'
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun formatResult(value: BigDecimal, language: KeyboardLanguage): String {
        val cleaned = if (value.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.ZERO
        } else {
            val rounded = value.setScale(10, RoundingMode.HALF_UP).stripTrailingZeros()
            if (rounded.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else rounded
        }
        val plain = if (cleaned.scale() <= 0 && cleaned.abs() <= BigDecimal("9999999999999999")) {
            cleaned.toBigInteger().toString()
        } else {
            cleaned.toPlainString()
        }
        return localizeDigits(plain, language)
    }

    fun evaluate(rawExpression: String, language: KeyboardLanguage): CalculatorEvaluation {
        val normalized = normalizeForParsing(rawExpression).trim()
        if (normalized.isEmpty()) return CalculatorEvaluation.Empty

        val tokens = try {
            tokenize(normalized)
        } catch (_: CalcIncompleteException) {
            return CalculatorEvaluation.Incomplete
        } catch (_: CalcInvalidException) {
            return CalculatorEvaluation.Invalid
        }

        if (tokens.isEmpty()) return CalculatorEvaluation.Empty

        val preValidation = validateStructure(tokens)
        if (preValidation != null) return preValidation

        return try {
            val parser = Parser(tokens)
            val result = parser.parseExpression()
            if (parser.hasRemaining()) {
                CalculatorEvaluation.Invalid
            } else {
                CalculatorEvaluation.Valid(
                    value = result,
                    formattedResult = formatResult(result, language)
                )
            }
        } catch (_: CalcDivisionByZeroException) {
            CalculatorEvaluation.DivisionByZero
        } catch (_: CalcIncompleteException) {
            CalculatorEvaluation.Incomplete
        } catch (_: CalcInvalidException) {
            CalculatorEvaluation.Invalid
        }
    }

    private fun tokenize(expr: String): List<Token> {
        val tokens = ArrayList<Token>(expr.length)
        var i = 0
        while (i < expr.length) {
            val ch = expr[i]
            when {
                ch.isWhitespace() -> i++
                ch in '0'..'9' || ch == '.' -> {
                    val start = i
                    var dotCount = 0
                    var digitCount = 0
                    while (i < expr.length && (expr[i] in '0'..'9' || expr[i] == '.')) {
                        if (expr[i] == '.') {
                            dotCount++
                            if (dotCount > 1) throw CalcInvalidException()
                        } else {
                            digitCount++
                        }
                        i++
                    }
                    val rawNum = expr.substring(start, i)
                    if (digitCount == 0) {
                        if (i == expr.length) throw CalcIncompleteException()
                        throw CalcInvalidException()
                    }
                    if (rawNum.endsWith(".")) {
                        if (i == expr.length) throw CalcIncompleteException()
                        throw CalcInvalidException()
                    }
                    val parsed = rawNum.toBigDecimalOrNull() ?: throw CalcInvalidException()
                    tokens.add(Token.Number(parsed))
                }
                ch == '+' || ch == '-' || ch == '*' || ch == '/' -> {
                    tokens.add(Token.Operator(ch))
                    i++
                }
                ch == '%' -> {
                    tokens.add(Token.Percent)
                    i++
                }
                ch == '(' || ch == '[' || ch == '{' -> {
                    tokens.add(Token.OpenBracket(ch))
                    i++
                }
                ch == ')' || ch == ']' || ch == '}' -> {
                    tokens.add(Token.CloseBracket(ch))
                    i++
                }
                else -> throw CalcInvalidException()
            }
        }
        return tokens
    }

    private fun validateStructure(tokens: List<Token>): CalculatorEvaluation? {
        val bracketStack = ArrayList<Pair<Char, Int>>() // bracket char to token index
        var prev: Token? = null

        for (idx in tokens.indices) {
            val tok = tokens[idx]
            when (tok) {
                is Token.OpenBracket -> {
                    bracketStack.add(tok.symbol to idx)
                }
                is Token.CloseBracket -> {
                    val top = bracketStack.removeLastOrNull() ?: return CalculatorEvaluation.Invalid
                    if (!bracketsMatch(top.first, tok.symbol)) return CalculatorEvaluation.Invalid
                    if (top.second == idx - 1) return CalculatorEvaluation.Invalid // Empty () [] {}
                    if (prev is Token.Operator || prev is Token.OpenBracket) return CalculatorEvaluation.Invalid
                }
                is Token.Operator -> {
                    val isUnaryAllowed = (tok.symbol == '+' || tok.symbol == '-') &&
                        (prev == null || prev is Token.OpenBracket)
                    if (!isUnaryAllowed) {
                        if (prev == null || prev is Token.OpenBracket || prev is Token.Operator) {
                            return CalculatorEvaluation.Invalid
                        }
                    }
                }
                is Token.Percent -> {
                    if (prev == null || prev is Token.Operator || prev is Token.OpenBracket) {
                        return CalculatorEvaluation.Invalid
                    }
                }
                is Token.Number -> {
                    if (prev is Token.CloseBracket || prev is Token.Percent) {
                        return CalculatorEvaluation.Invalid
                    }
                }
            }
            prev = tok
        }

        val last = tokens.last()
        if (last is Token.Operator) return CalculatorEvaluation.Incomplete
        if (bracketStack.isNotEmpty()) return CalculatorEvaluation.Incomplete
        return null
    }

    private fun bracketsMatch(open: Char, close: Char): Boolean {
        return (open == '(' && close == ')') ||
            (open == '[' && close == ']') ||
            (open == '{' && close == '}')
    }

    private class Parser(private val tokens: List<Token>) {
        private var pos = 0

        fun hasRemaining(): Boolean = pos < tokens.size

        private fun peek(): Token? = tokens.getOrNull(pos)

        private fun consume(): Token = tokens[pos++]

        fun parseExpression(): BigDecimal {
            var value = parseTerm()
            while (true) {
                val tok = peek()
                if (tok is Token.Operator && (tok.symbol == '+' || tok.symbol == '-')) {
                    consume()
                    val right = parseTerm()
                    value = if (tok.symbol == '+') {
                        value.add(right, CALC_MC)
                    } else {
                        value.subtract(right, CALC_MC)
                    }
                } else {
                    break
                }
            }
            return value
        }

        private fun parseTerm(): BigDecimal {
            var value = parseFactor()
            while (true) {
                val tok = peek()
                when {
                    tok is Token.Operator && (tok.symbol == '*' || tok.symbol == '/') -> {
                        consume()
                        val right = parseFactor()
                        value = if (tok.symbol == '*') {
                            value.multiply(right, CALC_MC)
                        } else {
                            if (right.compareTo(BigDecimal.ZERO) == 0) {
                                throw CalcDivisionByZeroException()
                            }
                            value.divide(right, 12, RoundingMode.HALF_UP)
                        }
                    }
                    tok is Token.OpenBracket -> {
                        // Implicit multiplication: 2(3+4), (1+2)(3+4), 50%(20)
                        val right = parseFactor()
                        value = value.multiply(right, CALC_MC)
                    }
                    else -> break
                }
            }
            return value
        }

        private fun parseFactor(): BigDecimal {
            val tok = peek() ?: throw CalcIncompleteException()
            if (tok is Token.Operator && (tok.symbol == '+' || tok.symbol == '-')) {
                consume()
                val inner = parseFactor()
                return if (tok.symbol == '-') inner.negate(CALC_MC) else inner
            }

            var value = parsePrimary()
            while (peek() is Token.Percent) {
                consume()
                value = value.divide(HUNDRED, 12, RoundingMode.HALF_UP)
            }
            return value
        }

        private fun parsePrimary(): BigDecimal {
            val tok = peek() ?: throw CalcIncompleteException()
            return when (tok) {
                is Token.Number -> {
                    consume()
                    tok.value
                }
                is Token.OpenBracket -> {
                    consume()
                    val inner = parseExpression()
                    val close = peek()
                    if (close == null) throw CalcIncompleteException()
                    if (close !is Token.CloseBracket || !bracketsMatch(tok.symbol, close.symbol)) {
                        throw CalcInvalidException()
                    }
                    consume()
                    inner
                }
                else -> throw CalcInvalidException()
            }
        }
    }
}

/**
 * Editable expression state for the inline Smart Calculator Context Row.
 * Tracks expression text (capped at 60 characters), cursor index, language localization,
 * and post-insert/result-accept transitions without touching Text Editor state.
 */
class SmartCalculatorSession(
    initialLanguage: KeyboardLanguage = KeyboardLanguage.BENGALI
) {
    var language: KeyboardLanguage = initialLanguage
        private set

    var expression: String = ""
        private set

    var cursorIndex: Int = 0
        private set

    var justCommittedResult: Boolean = false
        private set

    fun canInsert(token: String): Boolean {
        val baseLen = if (justCommittedResult && isStartingFreshWith(token)) 0 else expression.length
        return baseLen + token.length <= SmartCalculatorEngine.MAX_EXPRESSION_LENGTH
    }

    private fun isStartingFreshWith(token: String): Boolean {
        if (token.isEmpty()) return false
        val first = token[0]
        return first in '0'..'9' ||
            first in '\u09E6'..'\u09EF' ||
            first == '.' ||
            first == '(' ||
            first == '[' ||
            first == '{'
    }

    fun insertAtCursor(rawToken: String): Boolean {
        if (rawToken.isEmpty()) return false
        val localized = SmartCalculatorEngine.localizeDigits(rawToken, language)
        if (justCommittedResult) {
            if (isStartingFreshWith(localized)) {
                expression = ""
                cursorIndex = 0
            }
            justCommittedResult = false
        }
        if (expression.length + localized.length > SmartCalculatorEngine.MAX_EXPRESSION_LENGTH) {
            return false
        }
        val safeCursor = cursorIndex.coerceIn(0, expression.length)
        expression = expression.substring(0, safeCursor) + localized + expression.substring(safeCursor)
        cursorIndex = safeCursor + localized.length
        return true
    }

    fun backspaceAtCursor(): Boolean {
        justCommittedResult = false
        if (expression.isEmpty()) return false
        val safeCursor = cursorIndex.coerceIn(0, expression.length)
        if (safeCursor == 0) return false
        expression = expression.substring(0, safeCursor - 1) + expression.substring(safeCursor)
        cursorIndex = safeCursor - 1
        return true
    }

    fun setCursor(index: Int) {
        justCommittedResult = false
        cursorIndex = index.coerceIn(0, expression.length)
    }

    fun moveCursor(delta: Int) {
        justCommittedResult = false
        cursorIndex = (cursorIndex + delta).coerceIn(0, expression.length)
    }

    fun setLanguage(newLanguage: KeyboardLanguage) {
        if (language == newLanguage) return
        language = newLanguage
        if (expression.isNotEmpty()) {
            expression = SmartCalculatorEngine.localizeDigits(expression, newLanguage)
            cursorIndex = cursorIndex.coerceIn(0, expression.length)
        }
    }

    fun evaluate(): CalculatorEvaluation {
        return SmartCalculatorEngine.evaluate(expression, language)
    }

    /**
     * Applies evaluation result inside Calculator Display (on '=' key press or result insertion).
     * Never modifies any Text Editor directly.
     */
    fun acceptResult(formattedResult: String, markCommitted: Boolean = true) {
        val localized = SmartCalculatorEngine.localizeDigits(formattedResult, language)
            .take(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH)
        expression = localized
        cursorIndex = localized.length
        justCommittedResult = markCommitted
    }

    fun clear() {
        expression = ""
        cursorIndex = 0
        justCommittedResult = false
    }
}
