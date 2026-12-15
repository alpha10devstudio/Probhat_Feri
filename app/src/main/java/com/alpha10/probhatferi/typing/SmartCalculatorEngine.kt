package com.alpha10.probhatferi.typing

import com.alpha10.probhatferi.data.KeyboardLanguage
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

sealed interface CalculatorEvaluation {
    data object Empty : CalculatorEvaluation
    data object PlainNumber : CalculatorEvaluation
    data object Incomplete : CalculatorEvaluation
    data object DivisionByZero : CalculatorEvaluation
    data object Invalid : CalculatorEvaluation
    data class Valid(
        val value: BigDecimal,
        val formattedResult: String
    ) : CalculatorEvaluation
}

/**
 * Safe recursive-descent mathematical expression evaluator and InputConnection suffix extractor
 * for PROBHAT FERI's Numeric Layout Smart Calculator. Never uses eval() or dynamic execution.
 *
 * Percentage (%) uses a deterministic postfix convention: `x%` evaluates as `x ÷ 100`
 * (e.g. `50% = 0.5`, `200 × 10% = 20`, `500 + 10% = 500.1`).
 */
object SmartCalculatorEngine {

    const val MAX_EXPRESSION_LENGTH = 120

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

    fun isExpressionCharacter(ch: Char): Boolean {
        return ch in '0'..'9' ||
            ch in '\u09E6'..'\u09EF' ||
            ch == '.' ||
            ch == '+' ||
            ch == '-' ||
            ch == '\u2212' ||
            ch == '*' ||
            ch == '\u00D7' ||
            ch == '/' ||
            ch == '\u00F7' ||
            ch == '%' ||
            ch == '(' ||
            ch == ')' ||
            ch == '[' ||
            ch == ']' ||
            ch == '{' ||
            ch == '}'
    }

    fun extractNumericExpressionBeforeCursor(
        textBeforeCursor: CharSequence?,
        maxLength: Int = MAX_EXPRESSION_LENGTH
    ): String {
        if (textBeforeCursor.isNullOrEmpty()) return ""
        var start = textBeforeCursor.length
        var count = 0
        while (start > 0 && count < maxLength) {
            val ch = textBeforeCursor[start - 1]
            if (!isExpressionCharacter(ch)) break
            start--
            count++
        }
        return if (start == textBeforeCursor.length) {
            ""
        } else {
            textBeforeCursor.subSequence(start, textBeforeCursor.length).toString()
        }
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

        if (!containsCalculationOperation(tokens)) {
            return CalculatorEvaluation.PlainNumber
        }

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

    /**
     * Plain numbers (such as phone numbers `+8801712345678`, OTP `482910`, or decimals `12.50`)
     * should not trigger unnecessary calculation results.
     */
    private fun containsCalculationOperation(tokens: List<Token>): Boolean {
        for (idx in tokens.indices) {
            val tok = tokens[idx]
            val prev = tokens.getOrNull(idx - 1)
            when (tok) {
                is Token.Percent -> return true
                is Token.Operator -> {
                    val isUnaryLeading = prev == null || prev is Token.OpenBracket
                    if (!isUnaryLeading) return true
                }
                is Token.OpenBracket -> {
                    if (prev is Token.Number || prev is Token.CloseBracket || prev is Token.Percent) {
                        return true // implicit multiplication
                    }
                }
                else -> Unit
            }
        }
        return false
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
        val bracketStack = ArrayList<Pair<Char, Int>>()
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
                    if (top.second == idx - 1) return CalculatorEvaluation.Invalid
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
