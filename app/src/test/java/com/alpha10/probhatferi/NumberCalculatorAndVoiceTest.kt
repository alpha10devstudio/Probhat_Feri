package com.alpha10.probhatferi

import android.view.inputmethod.InputConnection
import com.alpha10.probhatferi.data.DisplayPanelMode
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.typing.CalculatorEvaluation
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.SmartCalculatorEngine
import com.alpha10.probhatferi.typing.VoiceSessionGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class NumberCalculatorAndVoiceTest {

    private class FakeBufferInputConnection(initial: String = "", cursor: Int = initial.length) {
        private val buffer = StringBuilder(initial)
        var selStart: Int = cursor.coerceIn(0, buffer.length)
        var selEnd: Int = cursor.coerceIn(0, buffer.length)

        val text: String
            get() = buffer.toString()

        fun setSelectionRange(start: Int, end: Int) {
            selStart = start.coerceIn(0, buffer.length)
            selEnd = end.coerceIn(0, buffer.length)
        }

        val proxy: InputConnection = Proxy.newProxyInstance(
            InputConnection::class.java.classLoader,
            arrayOf(InputConnection::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getTextBeforeCursor" -> {
                    val count = (args[0] as Int).coerceAtLeast(0)
                    val startPos = minOf(selStart, selEnd)
                    val from = (startPos - count).coerceAtLeast(0)
                    buffer.substring(from, startPos)
                }
                "getTextAfterCursor" -> {
                    val count = (args[0] as Int).coerceAtLeast(0)
                    val endPos = maxOf(selStart, selEnd)
                    val to = (endPos + count).coerceAtMost(buffer.length)
                    buffer.substring(endPos, to)
                }
                "getSelectedText" -> {
                    val min = minOf(selStart, selEnd)
                    val max = maxOf(selStart, selEnd)
                    if (min == max) null else buffer.substring(min, max)
                }
                "commitText" -> {
                    val replacement = (args[0] as CharSequence).toString()
                    val newCursorPos = args[1] as Int
                    val min = minOf(selStart, selEnd)
                    val max = maxOf(selStart, selEnd)
                    buffer.replace(min, max, replacement)
                    val nextCursor = if (newCursorPos > 0) {
                        (min + replacement.length + newCursorPos - 1).coerceIn(0, buffer.length)
                    } else {
                        (min + newCursorPos).coerceIn(0, buffer.length)
                    }
                    selStart = nextCursor
                    selEnd = nextCursor
                    true
                }
                "deleteSurroundingText" -> {
                    val beforeLen = (args[0] as Int).coerceAtLeast(0)
                    val afterLen = (args[1] as Int).coerceAtLeast(0)
                    val min = minOf(selStart, selEnd)
                    val max = maxOf(selStart, selEnd)
                    val delStart = (min - beforeLen).coerceAtLeast(0)
                    val delEnd = (max + afterLen).coerceAtMost(buffer.length)
                    buffer.delete(delEnd - (delEnd - max), delEnd)
                    buffer.delete(delStart, min)
                    selStart = delStart
                    selEnd = delStart
                    true
                }
                "beginBatchEdit", "endBatchEdit", "finishComposingText" -> true
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    else -> null
                }
            }
        } as InputConnection
    }

    @Test
    fun precedenceAndBengaliDigitsEvaluateCorrectly() {
        val eval = SmartCalculatorEngine.evaluate("২৫ + ১৫ × ২", KeyboardLanguage.BENGALI)
        assertTrue(eval is CalculatorEvaluation.Valid)
        assertEquals("৫৫", (eval as CalculatorEvaluation.Valid).formattedResult)

        val enEval = SmartCalculatorEngine.evaluate("25 + 15 * 2", KeyboardLanguage.ENGLISH)
        assertTrue(enEval is CalculatorEvaluation.Valid)
        assertEquals("55", (enEval as CalculatorEvaluation.Valid).formattedResult)

        val subMul = SmartCalculatorEngine.evaluate("10 − 3 × 2", KeyboardLanguage.ENGLISH)
        assertTrue(subMul is CalculatorEvaluation.Valid)
        assertEquals("4", (subMul as CalculatorEvaluation.Valid).formattedResult)
    }

    @Test
    fun nestedBracketsMixedTypesWorkAccurately() {
        val eval = SmartCalculatorEngine.evaluate(
            "{[10 + 5] × (2 + 4)} ÷ 3",
            KeyboardLanguage.ENGLISH
        )
        assertTrue(eval is CalculatorEvaluation.Valid)
        assertEquals("30", (eval as CalculatorEvaluation.Valid).formattedResult)

        val bnEval = SmartCalculatorEngine.evaluate(
            "{[৫ + ৩] × (২ + ১)}",
            KeyboardLanguage.BENGALI
        )
        assertTrue(bnEval is CalculatorEvaluation.Valid)
        assertEquals("২৪", (bnEval as CalculatorEvaluation.Valid).formattedResult)

        val implicitMul = SmartCalculatorEngine.evaluate("2(3 + 4)", KeyboardLanguage.ENGLISH)
        assertTrue(implicitMul is CalculatorEvaluation.Valid)
        assertEquals("14", (implicitMul as CalculatorEvaluation.Valid).formattedResult)
    }

    @Test
    fun decimalAndPercentagePrecisionAvoidsFloatNoise() {
        val decimalEval = SmartCalculatorEngine.evaluate("0.1 + 0.2", KeyboardLanguage.ENGLISH)
        assertTrue(decimalEval is CalculatorEvaluation.Valid)
        assertEquals("0.3", (decimalEval as CalculatorEvaluation.Valid).formattedResult)

        val standalonePercent = SmartCalculatorEngine.evaluate("50%", KeyboardLanguage.ENGLISH)
        assertTrue(standalonePercent is CalculatorEvaluation.Valid)
        assertEquals("0.5", (standalonePercent as CalculatorEvaluation.Valid).formattedResult)

        val standaloneBnPercent = SmartCalculatorEngine.evaluate("৫০%", KeyboardLanguage.BENGALI)
        assertTrue(standaloneBnPercent is CalculatorEvaluation.Valid)
        assertEquals("০.৫", (standaloneBnPercent as CalculatorEvaluation.Valid).formattedResult)

        val mulPercentEval = SmartCalculatorEngine.evaluate("২০০ × ১০%", KeyboardLanguage.BENGALI)
        assertTrue(mulPercentEval is CalculatorEvaluation.Valid)
        assertEquals("২০", (mulPercentEval as CalculatorEvaluation.Valid).formattedResult)

        val addPercentEval = SmartCalculatorEngine.evaluate("500 + 10%", KeyboardLanguage.ENGLISH)
        assertTrue(addPercentEval is CalculatorEvaluation.Valid)
        assertEquals("500.1", (addPercentEval as CalculatorEvaluation.Valid).formattedResult)
    }

    @Test
    fun plainNumbersPhonesAndOtpsDoNotTriggerResults() {
        listOf(
            "01712345678",
            "০১৭১২৩৪৫৬৭৮",
            "+8801712345678",
            "459201",
            "123.45",
            "-42",
            "(123)"
        ).forEach { plain ->
            assertEquals(
                "Expected PlainNumber for $plain",
                CalculatorEvaluation.PlainNumber,
                SmartCalculatorEngine.evaluate(plain, KeyboardLanguage.ENGLISH)
            )
        }
    }

    @Test
    fun invalidIncompleteAndDivisionByZeroCasesHandledSafely() {
        assertEquals(
            CalculatorEvaluation.Empty,
            SmartCalculatorEngine.evaluate("   ", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.Incomplete,
            SmartCalculatorEngine.evaluate("25 + ", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.Incomplete,
            SmartCalculatorEngine.evaluate("(2 + 3", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.Incomplete,
            SmartCalculatorEngine.evaluate("12.", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.DivisionByZero,
            SmartCalculatorEngine.evaluate("5 ÷ 0", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.Invalid,
            SmartCalculatorEngine.evaluate("2 ++ 3", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.Invalid,
            SmartCalculatorEngine.evaluate("(2 + 3]", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.Invalid,
            SmartCalculatorEngine.evaluate("2 + 3)", KeyboardLanguage.ENGLISH)
        )
        assertEquals(
            CalculatorEvaluation.Invalid,
            SmartCalculatorEngine.evaluate("()", KeyboardLanguage.ENGLISH)
        )
    }

    @Test
    fun extractNumericExpressionBeforeCursorIsolatesTrailingExpression() {
        assertEquals(
            "01712345678",
            SmartCalculatorEngine.extractNumericExpressionBeforeCursor("Phone: 01712345678")
        )
        assertEquals(
            "25+15",
            SmartCalculatorEngine.extractNumericExpressionBeforeCursor("Total: 25+15")
        )
        assertEquals(
            "{[৫+৩]×(২+১)}",
            SmartCalculatorEngine.extractNumericExpressionBeforeCursor("মোট {[৫+৩]×(২+১)}")
        )
        assertEquals(
            "",
            SmartCalculatorEngine.extractNumericExpressionBeforeCursor("Price=")
        )
        assertEquals(
            "",
            SmartCalculatorEngine.extractNumericExpressionBeforeCursor("Hello ")
        )
    }

    @Test
    fun inputHelperNumericOperationsCommitBackspaceSingleCharAndReplaceResultCleanly() {
        val helper = InputConnectionHelper()

        // Typing into editor inserts directly without duplicate chars
        val ic = FakeBufferInputConnection("Bill: ")
        listOf("2", "5", "+", "1", "5").forEach { token ->
            assertTrue(helper.commitText(ic.proxy, token))
        }
        assertEquals("Bill: 25+15", ic.text)
        assertEquals(
            "25+15",
            SmartCalculatorEngine.extractNumericExpressionBeforeCursor(
                ic.proxy.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)
            )
        )

        // Replace trailing expression with evaluated result cleanly
        assertTrue(helper.replaceExpressionBeforeCursor(ic.proxy, "25+15", "40"))
        assertEquals("Bill: 40", ic.text)

        // Mismatched expected expression safely aborts without corrupting buffer
        assertFalse(helper.replaceExpressionBeforeCursor(ic.proxy, "99+1", "100"))
        assertEquals("Bill: 40", ic.text)

        // Numeric single-char backspace deletes strictly one codepoint (no bracket-pair double-delete)
        val bracketIc = FakeBufferInputConnection("()", cursor = 1)
        assertTrue(helper.backspaceSingleChar(bracketIc.proxy))
        assertEquals(")", bracketIc.text)
        assertEquals(0, bracketIc.selStart)

        // Numeric single-char backspace deletes active selection cleanly
        val selectedIc = FakeBufferInputConnection("12345", cursor = 5)
        selectedIc.setSelectionRange(1, 4) // "234"
        assertTrue(helper.backspaceSingleChar(selectedIc.proxy))
        assertEquals("15", selectedIc.text)
        assertEquals(1, selectedIc.selStart)
    }

    @Test
    fun numberPanelModeExistsInDisplayPanelEnum() {
        assertTrue(DisplayPanelMode.values().contains(DisplayPanelMode.NUMBER))
    }

    @Test
    fun voiceSessionGuardStopsCleanlyAndRejectsStaleCallbacks() {
        val guard = VoiceSessionGuard()
        assertFalse(guard.shouldAcceptCallback())
        assertNull(guard.beginUtterance())

        guard.startSession()
        val utt1 = guard.beginUtterance()!!
        assertTrue(guard.shouldAcceptCallback(utt1))
        val restartGen = guard.sessionGeneration
        assertTrue(guard.shouldRestart(restartGen))

        // Language switch / manual typing / opening Number Layout stops voice immediately.
        guard.stopSession()
        assertFalse(guard.isSessionActive)
        assertFalse(guard.shouldAcceptCallback(utt1))
        assertFalse(guard.shouldAcceptCallback())
        assertFalse(guard.shouldRestart(restartGen))

        // Starting a new voice session must still reject utterance tokens from an older session.
        guard.startSession()
        val utt2 = guard.beginUtterance()!!
        assertFalse(guard.shouldAcceptCallback(utt1))
        assertTrue(guard.shouldAcceptCallback(utt2))
    }
}
