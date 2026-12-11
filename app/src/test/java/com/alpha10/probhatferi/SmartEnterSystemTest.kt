package com.alpha10.probhatferi

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.SmartEnterAction
import com.alpha10.probhatferi.typing.EditorInputSnapshot
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.SmartEnterResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class SmartEnterSystemTest {

    private class RecordingInputConnection(
        private val editorActionResult: Boolean = true,
        private val commitTextResult: Boolean = true
    ) {
        val performedActions = mutableListOf<Int>()
        val committedTexts = mutableListOf<String>()

        val proxy: InputConnection = Proxy.newProxyInstance(
            InputConnection::class.java.classLoader,
            arrayOf(InputConnection::class.java)
        ) { _, method, args ->
            when (method.name) {
                "performEditorAction" -> {
                    performedActions.add(args[0] as Int)
                    editorActionResult
                }
                "commitText" -> {
                    committedTexts.add((args[0] as CharSequence).toString())
                    commitTextResult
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
    fun defaultSettingAndStandardImeActionMappings() {
        assertTrue(KeyboardSettings().smartEnterEnabled)

        assertEquals(
            SmartEnterAction.DEFAULT_ENTER,
            SmartEnterResolver.resolve(null as EditorInputSnapshot?, smartEnterEnabled = true).action
        )
        assertEquals(
            SmartEnterAction.DEFAULT_ENTER,
            SmartEnterResolver.resolve(
                EditorInputSnapshot(
                    inputType = InputType.TYPE_CLASS_TEXT,
                    imeOptions = EditorInfo.IME_ACTION_NONE
                ),
                smartEnterEnabled = true
            ).action
        )
        assertEquals(
            SmartEnterAction.DEFAULT_ENTER,
            SmartEnterResolver.resolve(
                EditorInputSnapshot(
                    inputType = InputType.TYPE_CLASS_TEXT,
                    imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED
                ),
                smartEnterEnabled = true
            ).action
        )

        val expectedStandard = listOf(
            EditorInfo.IME_ACTION_SEARCH to SmartEnterAction.SEARCH,
            EditorInfo.IME_ACTION_GO to SmartEnterAction.GO,
            EditorInfo.IME_ACTION_SEND to SmartEnterAction.SEND,
            EditorInfo.IME_ACTION_DONE to SmartEnterAction.DONE,
            EditorInfo.IME_ACTION_NEXT to SmartEnterAction.NEXT,
            EditorInfo.IME_ACTION_PREVIOUS to SmartEnterAction.PREVIOUS
        )

        expectedStandard.forEach { (imeAction, expectedSmartAction) ->
            val resolved = SmartEnterResolver.resolve(
                EditorInputSnapshot(
                    inputType = InputType.TYPE_CLASS_TEXT,
                    imeOptions = imeAction
                ),
                smartEnterEnabled = true
            )
            assertEquals(expectedSmartAction, resolved.action)
            assertEquals(imeAction, resolved.editorActionId)
            assertTrue(resolved.executesEditorAction)
            assertEquals(
                imeAction == EditorInfo.IME_ACTION_NEXT || imeAction == EditorInfo.IME_ACTION_PREVIOUS,
                resolved.isNavigationAction
            )
        }
    }

    @Test
    fun conflictResolutionRespectsNoEnterActionMultilineAndNeverGuessesFromInputType() {
        // IME_FLAG_NO_ENTER_ACTION must preserve Default Enter even if an action flag is also present
        listOf(
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_DONE,
            EditorInfo.IME_ACTION_NEXT,
            EditorInfo.IME_ACTION_PREVIOUS
        ).forEach { imeAction ->
            val resolved = SmartEnterResolver.resolve(
                EditorInputSnapshot(
                    inputType = InputType.TYPE_CLASS_TEXT,
                    imeOptions = imeAction or EditorInfo.IME_FLAG_NO_ENTER_ACTION,
                    actionId = 1001,
                    actionLabel = "Finish"
                ),
                smartEnterEnabled = true
            )
            assertEquals(SmartEnterAction.DEFAULT_ENTER, resolved.action)
            assertNull(resolved.editorActionId)
            assertFalse(resolved.executesEditorAction)
        }

        // Multiline editor without explicit action keeps New Line
        val multiline = SmartEnterResolver.resolve(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED
            ),
            smartEnterEnabled = true
        )
        assertEquals(SmartEnterAction.DEFAULT_ENTER, multiline.action)
        assertFalse(multiline.executesEditorAction)

        // Multiline chat compose with explicit IME_ACTION_SEND (no NO_ENTER_ACTION flag) honors Send
        val chatEnterIsSend = SmartEnterResolver.resolve(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                imeOptions = EditorInfo.IME_ACTION_SEND
            ),
            smartEnterEnabled = true
        )
        assertEquals(SmartEnterAction.SEND, chatEnterIsSend.action)
        assertEquals(EditorInfo.IME_ACTION_SEND, chatEnterIsSend.editorActionId)

        // Password fields without explicit action must NOT guess Done
        listOf(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        ).forEach { pwdType ->
            val resolved = SmartEnterResolver.resolve(
                EditorInputSnapshot(
                    inputType = pwdType,
                    imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED
                ),
                smartEnterEnabled = true
            )
            assertEquals(SmartEnterAction.DEFAULT_ENTER, resolved.action)
        }

        // Password field WITH explicit IME_ACTION_DONE honors Done
        val explicitPwdDone = SmartEnterResolver.resolve(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
                imeOptions = EditorInfo.IME_ACTION_DONE
            ),
            smartEnterEnabled = true
        )
        assertEquals(SmartEnterAction.DONE, explicitPwdDone.action)

        // Filter / Search-like / URI inputs without explicit IME action must NOT guess Search or Go
        listOf(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_FILTER,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_CLASS_PHONE
        ).forEach { inputType ->
            val resolved = SmartEnterResolver.resolve(
                EditorInputSnapshot(
                    inputType = inputType,
                    imeOptions = EditorInfo.IME_ACTION_NONE
                ),
                smartEnterEnabled = true
            )
            assertEquals(SmartEnterAction.DEFAULT_ENTER, resolved.action)
        }
    }

    @Test
    fun customCompleteOnlyActivatesForGenuineCustomActionIds() {
        // Genuine custom actionId -> CUSTOM_COMPLETE
        val custom = SmartEnterResolver.resolve(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT,
                imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED,
                actionId = 1042,
                actionLabel = "Complete"
            ),
            smartEnterEnabled = true
        )
        assertEquals(SmartEnterAction.CUSTOM_COMPLETE, custom.action)
        assertEquals(1042, custom.editorActionId)
        assertTrue(custom.executesEditorAction)

        // actionLabel alone with actionId == 0 and IME_ACTION_NONE must NOT fake Done/Custom
        val labelOnly = SmartEnterResolver.resolve(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT,
                imeOptions = EditorInfo.IME_ACTION_NONE,
                actionId = 0,
                actionLabel = "Submit"
            ),
            smartEnterEnabled = true
        )
        assertEquals(SmartEnterAction.DEFAULT_ENTER, labelOnly.action)
        assertNull(labelOnly.editorActionId)
    }

    @Test
    fun browserAndWebInputProfilesStayConsistentWithPrivacyGuards() {
        val helper = InputConnectionHelper()

        val webSearchProfile = helper.inspectSnapshot(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
                imeOptions = EditorInfo.IME_ACTION_SEARCH
            )
        )
        assertEquals(SmartEnterAction.SEARCH, webSearchProfile.smartEnter.action)
        assertTrue(webSearchProfile.allowAutoCorrect)

        val urlBarProfile = helper.inspectSnapshot(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
                imeOptions = EditorInfo.IME_ACTION_GO
            )
        )
        assertEquals(SmartEnterAction.GO, urlBarProfile.smartEnter.action)
        assertTrue(urlBarProfile.isEmailOrUrl)
        assertFalse(urlBarProfile.allowAutoCorrect)

        val textareaProfile = helper.inspectSnapshot(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                imeOptions = EditorInfo.IME_ACTION_NONE
            )
        )
        assertTrue(textareaProfile.isMultiLine)
        assertEquals(SmartEnterAction.DEFAULT_ENTER, textareaProfile.smartEnter.action)
    }

    @Test
    fun enterExecutionMatchesDisplayedActionAndPreventsNewlineOnFailedNavigation() {
        val helper = InputConnectionHelper()

        // Successful Go execution
        val goProfile = helper.inspectSnapshot(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
                imeOptions = EditorInfo.IME_ACTION_GO
            )
        )
        val goIc = RecordingInputConnection(editorActionResult = true)
        assertTrue(helper.sendEnterOrAction(goIc.proxy, goProfile, smartEnterEnabled = true))
        assertEquals(listOf(EditorInfo.IME_ACTION_GO), goIc.performedActions)
        assertTrue(goIc.committedTexts.isEmpty())

        // Failed Next / Previous navigation must NEVER insert '\n'
        val nextProfile = helper.inspectSnapshot(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT,
                imeOptions = EditorInfo.IME_ACTION_NEXT
            )
        )
        val failedNextIc = RecordingInputConnection(editorActionResult = false)
        assertFalse(helper.sendEnterOrAction(failedNextIc.proxy, nextProfile, smartEnterEnabled = true))
        assertEquals(listOf(EditorInfo.IME_ACTION_NEXT), failedNextIc.performedActions)
        assertTrue(failedNextIc.committedTexts.isEmpty())

        val prevProfile = helper.inspectSnapshot(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT,
                imeOptions = EditorInfo.IME_ACTION_PREVIOUS
            )
        )
        val failedPrevIc = RecordingInputConnection(editorActionResult = false)
        assertFalse(helper.sendEnterOrAction(failedPrevIc.proxy, prevProfile, smartEnterEnabled = true))
        assertEquals(listOf(EditorInfo.IME_ACTION_PREVIOUS), failedPrevIc.performedActions)
        assertTrue(failedPrevIc.committedTexts.isEmpty())

        // Custom Complete executes exact customActionId
        val customProfile = helper.inspectSnapshot(
            EditorInputSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT,
                imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED,
                actionId = 2026,
                actionLabel = "Finish"
            )
        )
        val customIc = RecordingInputConnection(editorActionResult = true)
        assertTrue(helper.sendEnterOrAction(customIc.proxy, customProfile, smartEnterEnabled = true))
        assertEquals(listOf(2026), customIc.performedActions)
        assertTrue(customIc.committedTexts.isEmpty())
    }

    @Test
    fun smartEnterSettingOffDisablesDetectionAndForcesStandardNewLine() {
        val helper = InputConnectionHelper()

        val allActions = listOf(
            EditorInputSnapshot(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH),
            EditorInputSnapshot(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_GO),
            EditorInputSnapshot(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEND),
            EditorInputSnapshot(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE),
            EditorInputSnapshot(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_NEXT),
            EditorInputSnapshot(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_PREVIOUS),
            EditorInputSnapshot(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_UNSPECIFIED, actionId = 999)
        )

        allActions.forEach { snapshot ->
            val disabledResolution = SmartEnterResolver.resolve(snapshot, smartEnterEnabled = false)
            assertEquals(SmartEnterAction.DEFAULT_ENTER, disabledResolution.action)
            assertNull(disabledResolution.editorActionId)
            assertFalse(disabledResolution.executesEditorAction)

            val profile = helper.inspectSnapshot(snapshot)
            assertEquals(SmartEnterAction.DEFAULT_ENTER, profile.resolveSmartEnter(false).action)

            val ic = RecordingInputConnection()
            assertTrue(helper.sendEnterOrAction(ic.proxy, profile, smartEnterEnabled = false))
            assertTrue(ic.performedActions.isEmpty())
            assertEquals(listOf("\n"), ic.committedTexts)
        }
    }
}
