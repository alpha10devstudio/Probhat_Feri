package com.alpha10.probhatferi

import com.alpha10.probhatferi.data.DisplayPanelMode
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.typing.CalculatorEvaluation
import com.alpha10.probhatferi.typing.SmartCalculatorEngine
import com.alpha10.probhatferi.typing.SmartCalculatorSession
import com.alpha10.probhatferi.typing.VoiceSessionGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberCalculatorAndVoiceTest {

    @Test
    fun precedenceAndBengaliDigitsEvaluateCorrectly() {
        val eval = SmartCalculatorEngine.evaluate("২৫ + ১৫ × ২", KeyboardLanguage.BENGALI)
        assertTrue(eval is CalculatorEvaluation.Valid)
        assertEquals("৫৫", (eval as CalculatorEvaluation.Valid).formattedResult)

        val enEval = SmartCalculatorEngine.evaluate("25 + 15 * 2", KeyboardLanguage.ENGLISH)
        assertTrue(enEval is CalculatorEvaluation.Valid)
        assertEquals("55", (enEval as CalculatorEvaluation.Valid).formattedResult)
    }

    @Test
    fun nestedBracketsMixedTypesWorkAccurately() {
        val eval = SmartCalculatorEngine.evaluate(
            "{[10 + 5] × (2 + 4)} ÷ 3",
            KeyboardLanguage.ENGLISH
        )
        assertTrue(eval is CalculatorEvaluation.Valid)
        assertEquals("30", (eval as CalculatorEvaluation.Valid).formattedResult)

        val implicitMul = SmartCalculatorEngine.evaluate("2(3 + 4)", KeyboardLanguage.ENGLISH)
        assertTrue(implicitMul is CalculatorEvaluation.Valid)
        assertEquals("14", (implicitMul as CalculatorEvaluation.Valid).formattedResult)
    }

    @Test
    fun decimalAndPercentagePrecisionAvoidsFloatNoise() {
        val decimalEval = SmartCalculatorEngine.evaluate("0.1 + 0.2", KeyboardLanguage.ENGLISH)
        assertTrue(decimalEval is CalculatorEvaluation.Valid)
        assertEquals("0.3", (decimalEval as CalculatorEvaluation.Valid).formattedResult)

        val percentEval = SmartCalculatorEngine.evaluate("২০০ × ১৫%", KeyboardLanguage.BENGALI)
        assertTrue(percentEval is CalculatorEvaluation.Valid)
        assertEquals("৩০", (percentEval as CalculatorEvaluation.Valid).formattedResult)

        val standalonePercent = SmartCalculatorEngine.evaluate("50%", KeyboardLanguage.ENGLISH)
        assertTrue(standalonePercent is CalculatorEvaluation.Valid)
        assertEquals("0.5", (standalonePercent as CalculatorEvaluation.Valid).formattedResult)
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
    fun sessionCapsAtSixtyCharsSupportsCursorEditingAndLanguageLocalization() {
        val session = SmartCalculatorSession(KeyboardLanguage.BENGALI)
        for (i in 0 until SmartCalculatorEngine.MAX_EXPRESSION_LENGTH) {
            assertTrue(session.insertAtCursor("1"))
        }
        assertEquals(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, session.expression.length)
        assertFalse(session.insertAtCursor("2"))

        session.clear()
        session.insertAtCursor("12")
        session.insertAtCursor("45")
        session.setCursor(2) // between ২ and ৪ in "১২৪৫"
        session.insertAtCursor("+")
        assertEquals("১২+৪৫", session.expression)
        assertEquals(3, session.cursorIndex)

        session.setLanguage(KeyboardLanguage.ENGLISH)
        assertEquals("12+45", session.expression)
        assertEquals("57", (session.evaluate() as CalculatorEvaluation.Valid).formattedResult)

        session.backspaceAtCursor() // removes '+'
        assertEquals("1245", session.expression)
        assertEquals(2, session.cursorIndex)

        session.acceptResult("57", markCommitted = true)
        assertEquals("57", session.expression)
        // Typing a digit starts fresh after result insert/accept; typing operator continues.
        session.insertAtCursor("+")
        session.insertAtCursor("3")
        assertEquals("57+3", session.expression)
        session.acceptResult("60", markCommitted = true)
        session.insertAtCursor("9")
        assertEquals("9", session.expression)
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
