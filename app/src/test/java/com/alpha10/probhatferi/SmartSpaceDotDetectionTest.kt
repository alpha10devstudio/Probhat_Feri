package com.alpha10.probhatferi

import android.text.InputType
import android.view.inputmethod.InputConnection
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.typing.DotEditorContext
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.SmartSpaceDotDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class SmartSpaceDotDetectionTest {

    /**
     * Stateful fake InputConnection simulating real-time cursor movement,
     * surrounding text queries, selection replacement, batch edits, and deletions.
     */
    private class FakeEditorInputConnection(initialText: String = "", initialCursor: Int = initialText.length) {
        private val buffer = StringBuilder(initialText)
        var cursor: Int = initialCursor.coerceIn(0, buffer.length)
            private set
        private var selStart: Int = cursor
        private var selEnd: Int = cursor

        val text: String
            get() = buffer.toString()

        fun moveCursor(pos: Int) {
            cursor = pos.coerceIn(0, buffer.length)
            selStart = cursor
            selEnd = cursor
        }

        fun setSelectionRange(start: Int, end: Int) {
            selStart = start.coerceIn(0, buffer.length)
            selEnd = end.coerceIn(0, buffer.length)
            cursor = selEnd
        }

        val proxy: InputConnection = Proxy.newProxyInstance(
            InputConnection::class.java.classLoader,
            arrayOf(InputConnection::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getTextBeforeCursor" -> {
                    val max = (args[0] as Int).coerceAtLeast(0)
                    val start = (cursor - max).coerceAtLeast(0)
                    buffer.substring(start, cursor)
                }
                "getTextAfterCursor" -> {
                    val max = (args[0] as Int).coerceAtLeast(0)
                    val end = (cursor + max).coerceAtMost(buffer.length)
                    buffer.substring(cursor, end)
                }
                "getSelectedText" -> {
                    val min = minOf(selStart, selEnd)
                    val max = maxOf(selStart, selEnd)
                    if (min == max) null else buffer.substring(min, max)
                }
                "commitText" -> {
                    val incoming = (args[0] as CharSequence).toString()
                    val newPos = args[1] as Int
                    val min = minOf(selStart, selEnd)
                    val max = maxOf(selStart, selEnd)
                    buffer.replace(min, max, incoming)
                    cursor = if (newPos > 0) {
                        (min + incoming.length + newPos - 1).coerceIn(0, buffer.length)
                    } else {
                        (min + newPos).coerceIn(0, buffer.length)
                    }
                    selStart = cursor
                    selEnd = cursor
                    true
                }
                "deleteSurroundingText" -> {
                    val beforeLen = (args[0] as Int).coerceAtLeast(0)
                    val afterLen = (args[1] as Int).coerceAtLeast(0)
                    val delStart = (cursor - beforeLen).coerceAtLeast(0)
                    val delEnd = (cursor + afterLen).coerceAtMost(buffer.length)
                    buffer.delete(delStart, delEnd)
                    cursor = delStart
                    selStart = cursor
                    selEnd = cursor
                    true
                }
                "setSelection" -> {
                    val start = (args[0] as Int).coerceIn(0, buffer.length)
                    val end = (args[1] as Int).coerceIn(0, buffer.length)
                    selStart = start
                    selEnd = end
                    cursor = end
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

    private fun typeCharByCharEnglish(
        helper: InputConnectionHelper,
        editor: FakeEditorInputConnection,
        sequence: String,
        settings: KeyboardSettings = KeyboardSettings(),
        profile: InputConnectionHelper.EditorProfile = InputConnectionHelper.EditorProfile()
    ): String {
        for (ch in sequence) {
            helper.commitSmartPunctuation(editor.proxy, ch.toString(), settings, profile)
        }
        return editor.text
    }

    @Test
    fun specificationSection11_all19TestCasesPassRealTimeTyping() {
        val cases = listOf(
            "index.html" to "index.html",
            "style.css" to "style.css",
            "script.js" to "script.js",
            "data.json" to "data.json",
            "archive.tar.gz" to "archive.tar.gz",
            "app.config.js" to "app.config.js",
            "github.com" to "github.com",
            "www.google.com" to "www.google.com",
            "https://example.com" to "https://example.com",
            "user@example.com" to "user@example.com",
            "192.168.1.1" to "192.168.1.1",
            "127.0.0.1" to "127.0.0.1",
            "3.14" to "3.14",
            "console.log" to "console.log",
            "document.getElementById" to "document.getElementById",
            "com.example.app" to "com.example.app",
            "Hello.World" to "Hello. World",
            "I am going home.Today" to "I am going home. Today",
            "Hello. World" to "Hello. World"
        )

        cases.forEach { (typed, expected) ->
            val helper = InputConnectionHelper()
            val editor = FakeEditorInputConnection()
            val actual = typeCharByCharEnglish(helper, editor, typed)
            assertEquals("Failed for typed sequence '$typed'", expected, actual)
        }
    }

    @Test
    fun incrementalTypingAfterDotNeverCorruptsFilenameUrlOrCode() {
        val noSpaceCases = listOf(
            "index." to "h",
            "style." to "c",
            "script." to "j",
            "app.py" to "",
            "MainActivity." to "kt",
            "AndroidManifest." to "xml",
            "README." to "md",
            "backup.sql." to "gz",
            "https://sub.example." to "com",
            "developer.android." to "com",
            "console." to "l",
            "window." to "location",
            "Math." to "random",
            "Math." to "PI",
            "Console." to "WriteLine",
            "my.application." to "module",
            "10.0.0." to "1",
            "1.2.3." to "4",
            "25." to "75",
            "১." to "৫"
        )

        noSpaceCases.forEach { (before, next) ->
            if (next.isNotEmpty()) {
                assertFalse(
                    "Expected NO space for '$before' + '$next'",
                    InputConnectionHelper.shouldInsertSmartSpaceBefore(before, next)
                )
            }
        }

        // Character-by-character verification for additional multi-dot & path expressions
        listOf(
            "MainActivity.kt",
            "AndroidManifest.xml",
            "README.md",
            "backup.sql.gz",
            "https://sub.example.com/path",
            "developer.android.com",
            "package.json",
            "window.location",
            "Math.random",
            "my.application.module",
            "10.0.0.1",
            "25.75"
        ).forEach { target ->
            val helper = InputConnectionHelper()
            val editor = FakeEditorInputConnection()
            assertEquals(target, typeCharByCharEnglish(helper, editor, target))
        }
    }

    @Test
    fun unknownExtensionsAndAmbiguousLowercaseTokensTakeConservativeNoSpaceDecision() {
        listOf(
            "file.unknown",
            "hello.world",
            "my.name",
            "example.test",
            "report_final.custom9",
            "config-v2.local",
            ".gitignore",
            ".env"
        ).forEach { target ->
            val helper = InputConnectionHelper()
            val editor = FakeEditorInputConnection()
            assertEquals(
                "Expected conservative no-space for '$target'",
                target,
                typeCharByCharEnglish(helper, editor, target)
            )
        }
    }

    @Test
    fun normalSentencesAndCctldWordCollisionsInsertSingleSpace() {
        val helper = InputConnectionHelper()

        // TitleCase English words after sentence dot (including ccTLD word collisions: It, In, To, No, Go)
        listOf(
            "I am going home.It is late." to "I am going home. It is late.",
            "Hello.In this case it works." to "Hello. In this case it works.",
            "Done.No problem." to "Done. No problem.",
            "Ready.Go now." to "Ready. Go now.",
            "Wait...What happened?" to "Wait... What happened?",
            "I love GitHub.Today I shipped it." to "I love GitHub. Today I shipped it."
        ).forEach { (typed, expected) ->
            val editor = FakeEditorInputConnection()
            assertEquals(expected, typeCharByCharEnglish(helper, editor, typed))
        }

        // Bengali word following English sentence dot
        val bnEditor = FakeEditorInputConnection("Hello.")
        helper.commitBengaliText(bnEditor.proxy, "আ")
        helper.commitBengaliText(bnEditor.proxy, "ম")
        helper.commitBengaliText(bnEditor.proxy, "ি")
        assertEquals("Hello. আমি", bnEditor.text)
    }

    @Test
    fun cursorPositionMidTokenEditsDuplicateSpaceAndBackspaceAreHandledDynamically() {
        val helper = InputConnectionHelper()

        // 1. Mid-token cursor edit: "index.|html" -> type 'x' -> "index.xhtml" (no space)
        val midFile = FakeEditorInputConnection("index.html", initialCursor = "index.".length)
        helper.commitSmartPunctuation(
            midFile.proxy,
            "x",
            KeyboardSettings(),
            InputConnectionHelper.EditorProfile()
        )
        assertEquals("index.xhtml", midFile.text)

        // 2. Mid-token multi-dot edit: "archive.|tar.gz" -> type '2' -> "archive.2tar.gz"
        val midMulti = FakeEditorInputConnection("archive.tar.gz", initialCursor = "archive.".length)
        helper.commitSmartPunctuation(
            midMulti.proxy,
            "2",
            KeyboardSettings(),
            InputConnectionHelper.EditorProfile()
        )
        assertEquals("archive.2tar.gz", midMulti.text)

        // 3. Duplicate space prevention when cursor is right before an existing space ("Hello.| World")
        val beforeSpace = FakeEditorInputConnection("Hello. World", initialCursor = "Hello.".length)
        assertFalse(
            InputConnectionHelper.shouldInsertSmartSpaceBefore(
                before = "Hello.",
                nextText = "W",
                after = " World"
            )
        )
        helper.commitSmartPunctuation(
            beforeSpace.proxy,
            "X",
            KeyboardSettings(),
            InputConnectionHelper.EditorProfile()
        )
        assertEquals("Hello.X World", beforeSpace.text)

        // 4. Backspace deletes auto-inserted space and suppresses re-insertion right at that spot
        val bsEditor = FakeEditorInputConnection()
        typeCharByCharEnglish(helper, bsEditor, "Hello. ")
        assertEquals("Hello. ", bsEditor.text)
        helper.backspace(bsEditor.proxy, KeyboardLanguage.ENGLISH, KeyboardSettings())
        assertEquals("Hello.", bsEditor.text)
        helper.commitSmartPunctuation(
            bsEditor.proxy,
            "W",
            KeyboardSettings(),
            InputConnectionHelper.EditorProfile()
        )
        assertEquals("Hello.W", bsEditor.text)

        // 5. Moving cursor to another sentence dot after backspace does NOT leak suppression
        val jumpEditor = FakeEditorInputConnection("Hello.  Today.")
        jumpEditor.moveCursor("Hello. ".length)
        helper.backspace(jumpEditor.proxy, KeyboardLanguage.ENGLISH, KeyboardSettings())
        jumpEditor.moveCursor(jumpEditor.text.length)
        helper.commitSmartPunctuation(
            jumpEditor.proxy,
            "Is",
            KeyboardSettings(),
            InputConnectionHelper.EditorProfile()
        )
        assertEquals("Hello. Today. Is", jumpEditor.text)
    }

    @Test
    fun pasteAndSelectionReplacementBehaveSafely() {
        val helper = InputConnectionHelper()
        val settings = KeyboardSettings()
        val profile = InputConnectionHelper.EditorProfile()

        // Pasting extension after dot keeps filename intact
        val pasteExt = FakeEditorInputConnection("index.")
        helper.commitPastedText(pasteExt.proxy, "html", settings, profile)
        assertEquals("index.html", pasteExt.text)

        // Pasting multi-dot suffix after dot keeps archive intact
        val pasteTarGz = FakeEditorInputConnection("archive.")
        helper.commitPastedText(pasteTarGz.proxy, "tar.gz", settings, profile)
        assertEquals("archive.tar.gz", pasteTarGz.text)

        // Pasting capitalized sentence word after sentence dot inserts single space
        val pasteWord = FakeEditorInputConnection("Hello.")
        helper.commitPastedText(pasteWord.proxy, "World", settings, profile)
        assertEquals("Hello. World", pasteWord.text)

        // Pasting URL preserves all dots cleanly
        val pasteUrl = FakeEditorInputConnection("Visit ")
        helper.commitPastedText(pasteUrl.proxy, "https://sub.example.com/app.config.js", settings, profile)
        assertEquals("Visit https://sub.example.com/app.config.js", pasteUrl.text)
    }

    @Test
    fun inputTypeAndEditorContextOverrideSuppressesDotSpacesInTechnicalFields() {
        val urlContext = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
            isEmailOrUrl = true
        )
        val emailContext = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            isEmailOrUrl = true
        )
        val numberContext = DotEditorContext(
            inputType = InputType.TYPE_CLASS_NUMBER,
            isNumberOrPhone = true
        )
        val codeContext = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT,
            isTechnicalOrCodeField = true
        )

        listOf(urlContext, emailContext, numberContext, codeContext).forEach { ctx ->
            assertFalse(
                SmartSpaceDotDetector.shouldInsertSpaceAfterDot(
                    before = "Hello.",
                    nextText = "World",
                    after = null,
                    editorContext = ctx
                )
            )
        }

        // Technical hint recognition avoids false positives on prose fields like "Postal code"
        assertTrue(InputConnectionHelper.containsTechnicalFieldHint("enter website url"))
        assertTrue(InputConnectionHelper.containsTechnicalFieldHint("filename"))
        assertTrue(InputConnectionHelper.containsTechnicalFieldHint("", "com.termux"))
        assertFalse(InputConnectionHelper.containsTechnicalFieldHint("postal code"))
        assertFalse(InputConnectionHelper.containsTechnicalFieldHint("write your message"))
    }

    @Test
    fun nonDotPunctuationBehaviorRemainsUnchanged() {
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("আমি।", "তুমি"))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("Hello,", "world"))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("Why?", "Because"))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("Stop!", "Wait"))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("Note;", "also"))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("10:", "30"))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("1,", "000"))
    }
}
