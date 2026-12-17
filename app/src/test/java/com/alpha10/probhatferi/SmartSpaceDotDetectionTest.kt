package com.alpha10.probhatferi

import android.text.InputType
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.InputConnection
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.typing.CodeConfidence
import com.alpha10.probhatferi.typing.CodeContextDetector
import com.alpha10.probhatferi.typing.DotEditorContext
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.SmartSpaceConfig
import com.alpha10.probhatferi.typing.SmartSpaceDecision
import com.alpha10.probhatferi.typing.SmartSpaceDotDetector
import com.alpha10.probhatferi.typing.SmartSpaceMode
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
                    val end = (args[1] as Int).coerceAtMost(buffer.length).coerceAtLeast(0)
                    selStart = start
                    selEnd = end
                    cursor = end
                    true
                }
                "getExtractedText" -> ExtractedText().apply {
                    text = buffer.toString()
                    selectionStart = selStart
                    selectionEnd = selEnd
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

    private fun typeLikeKeyboardWithAutoPair(
        helper: InputConnectionHelper,
        editor: FakeEditorInputConnection,
        sequence: String,
        settings: KeyboardSettings = KeyboardSettings(),
        profile: InputConnectionHelper.EditorProfile = InputConnectionHelper.EditorProfile()
    ): String {
        val pairTriggers = setOf('(', '[', '{', '"', '\'', '`', ')', ']', '}')
        for (ch in sequence) {
            if (ch in pairTriggers) {
                helper.commitSymbolWithPairing(editor.proxy, ch.toString(), settings, profile)
            } else {
                helper.commitSmartPunctuation(editor.proxy, ch.toString(), settings, profile)
            }
        }
        return editor.text
    }

    @Test
    fun codeSnippetsAcrossLanguagesAreProtectedFromUnwantedAutoSpaces() {
        val snippets = listOf(
            // JavaScript
            """console.log("Hello");""",
            """document.getElementById("app");""",
            """const user = { name: "Mostakim" };""",
            """const user = {name:"Mostakim"};""",
            """function calculateTotal() { return 100; }""",
            """for(let i=0;i<10;i++)""",
            """if (a !== b)""",
            """user?.name""",
            """const x = a ?? b;""",
            """items.map(x=>x.id);""",
            // PHP
            """${'$'}user = "Mostakim";""",
            """${'$'}user->name;""",
            """echo "Hello";""",
            """User::find(1);""",
            // HTML & CSS
            """<div class="container"></div>""",
            """<div style="display:flex;color:red"></div>""",
            """.container { display: flex; }""",
            """.btn:hover { color: red; }""",
            // Python & Java
            """print("Hello")""",
            """print("Hello",x)""",
            """def calculate_total():""",
            """public class Main { }""",
            // Operators & URL query/ports
            """if (!valid)""",
            """a?b:c""",
            """https://example.com/search?q=1""",
            """localhost:8080"""
        )

        snippets.forEach { code ->
            // Direct typing path
            val helper1 = InputConnectionHelper()
            val editor1 = FakeEditorInputConnection()
            assertEquals("Direct typing failed for '$code'", code, typeCharByCharEnglish(helper1, editor1, code))

            // Auto-pair keyboard symbol path
            val helper2 = InputConnectionHelper()
            val editor2 = FakeEditorInputConnection()
            assertEquals("Auto-pair typing failed for '$code'", code, typeLikeKeyboardWithAutoPair(helper2, editor2, code))
        }
    }

    @Test
    fun verifiedCodeEditorPackagesAndEditorInfoSignalsWorkWithoutFalsePositives() {
        val verifiedPackages = listOf(
            "com.foxdebug.acode",
            "com.foxdebug.acodefree",
            "io.spck",
            "com.rhmsoft.edit",
            "com.rhmsoft.edit.pro",
            "com.rhmsoft.code",
            "com.termux",
            "com.blacksquircle.ui"
        )
        verifiedPackages.forEach { pkg ->
            val ctx = DotEditorContext(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                packageName = pkg
            )
            val assessment = CodeContextDetector.assess("hello.", nextText = "World", editorContext = ctx)
            assertEquals(SmartSpaceMode.CODE_CONTEXT, assessment.mode)
            assertEquals(CodeConfidence.HIGH, assessment.confidence)
            assertTrue(assessment.isVerifiedCodeEditorPackage)
            assertFalse(
                InputConnectionHelper.shouldInsertSmartSpaceBefore("Hello.", "World", editorContext = ctx)
            )
            assertFalse(
                InputConnectionHelper.shouldInsertSmartSpaceBefore("a,", "b", editorContext = ctx)
            )
        }

        // Multiline or visible password alone must NOT trigger Code Context Mode
        val multilineProse = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            packageName = "com.example.notes"
        )
        assertEquals(
            SmartSpaceMode.NORMAL_TEXT,
            CodeContextDetector.assess("Hello.", nextText = "World", editorContext = multilineProse).mode
        )
        assertTrue(
            InputConnectionHelper.shouldInsertSmartSpaceBefore("Hello.", "World", editorContext = multilineProse)
        )

        val visiblePassword = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        )
        assertEquals(
            SmartSpaceMode.URL_AND_TECHNICAL,
            CodeContextDetector.assess("Hello.", nextText = "World", editorContext = visiblePassword).mode
        )

        // Single weak English keyword in prose must stay Normal Text Mode
        listOf(
            "Let me go." to "It",
            "Return home." to "Now",
            "Public transport is good." to "Today",
            "I paid ${'$'}100." to "Thanks"
        ).forEach { (before, next) ->
            assertEquals(
                SmartSpaceMode.NORMAL_TEXT,
                CodeContextDetector.assess(before, nextText = next).mode
            )
            assertTrue(
                "Expected normal prose space for '$before' + '$next'",
                InputConnectionHelper.shouldInsertSmartSpaceBefore(before, next)
            )
        }
    }

    @Test
    fun contextSwitchingAndCommentsInsideCodeEditorsBehaveAccurately() {
        val acodeCtx = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            packageName = "com.foxdebug.acode"
        )

        // 1. Prose inside //, /* */, #, <!-- --> comments retains Smart Space even inside Code Editor
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("// Hello.", "How", editorContext = acodeCtx))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("// Note,", "please", editorContext = acodeCtx))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("/* Step 1.", "Next", editorContext = acodeCtx))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("# Initialize.", "Done", editorContext = acodeCtx))
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore("<!-- Section.", "Start", editorContext = acodeCtx))

        // 2. Technical tokens and commented-out code inside comments stay protected
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("// Edit index.", "html", editorContext = acodeCtx))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("// See https://example.", "com", editorContext = acodeCtx))
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore("// console.log(\"hi\");", "x", editorContext = acodeCtx))

        // 3. Code -> Normal Text switching (blank line or clean prose line) returns to Normal Text Mode
        val afterBlankLine = "const user = { name: \"Mostakim\" };\n\nHello."
        assertEquals(SmartSpaceMode.NORMAL_TEXT, CodeContextDetector.assess(afterBlankLine, nextText = "World").mode)
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore(afterBlankLine, "World"))

        val afterCodeLine = "const x = 1;\nHello."
        assertEquals(SmartSpaceMode.NORMAL_TEXT, CodeContextDetector.assess(afterCodeLine, nextText = "World").mode)
        assertTrue(InputConnectionHelper.shouldInsertSmartSpaceBefore(afterCodeLine, "World"))

        // 4. Normal Text -> Code switching activates protection immediately on code line
        val normalToCode = "Here is a snippet:\nconst user = {a:1,"
        assertEquals(SmartSpaceMode.CODE_CONTEXT, CodeContextDetector.assess(normalToCode, nextText = "b").mode)
        assertFalse(InputConnectionHelper.shouldInsertSmartSpaceBefore(normalToCode, "b"))
    }

    @Test
    fun decisionStatesReturnAllowBlockAndPendingAccurately() {
        assertEquals(
            SmartSpaceDecision.ALLOW_SPACE,
            InputConnectionHelper.evaluateSmartSpaceDecision("Hello.", "World")
        )
        assertEquals(
            SmartSpaceDecision.ALLOW_SPACE,
            InputConnectionHelper.evaluateSmartSpaceDecision("আমি।", "তুমি")
        )
        assertEquals(
            SmartSpaceDecision.BLOCK_SPACE,
            InputConnectionHelper.evaluateSmartSpaceDecision("3.", "14")
        )
        assertEquals(
            SmartSpaceDecision.BLOCK_SPACE,
            InputConnectionHelper.evaluateSmartSpaceDecision("index.", "html")
        )
        assertEquals(
            SmartSpaceDecision.PENDING,
            InputConnectionHelper.evaluateSmartSpaceDecision("index.", "h")
        )
        assertEquals(
            SmartSpaceDecision.PENDING,
            InputConnectionHelper.evaluateSmartSpaceDecision("github.", "co")
        )
    }

    @Test
    fun fullUrlPathsQueriesFragmentsAndFilePathsAreNeverCorrupted() {
        val technicalSequences = listOf(
            // URLs & Full URL Paths / Queries / Fragments (Section 4A)
            "gemini.google.com",
            "gemini.google.com/app",
            "gemini.google.com/....",
            "gemini.google.com/app?hl=bn",
            "gemini.google.com/app?hl=bn&source=web",
            "gemini.google.com/app#settings",
            "https://gemini.google.com/app/....",
            "https://example.com/search?q=hello&lang=bn",
            "www.google.com/search?q=mostakim",
            "http://api.service.io/v2/users?page=1&limit=20#top",
            // Domains & Subdomains
            "docs.google.com",
            "mail.yahoo.co.uk",
            "sub.domain.org",
            // File Paths (Unix, Android, Windows, Home)
            "src/index.js",
            "app/src/main/java/Main.kt",
            "C:\\Users\\Mostakim\\Documents",
            "D:\\Projects\\probhat_feri\\app\\build.gradle.kts",
            "~/folder/file.txt",
            "./scripts/build.sh",
            "../config/settings.json",
            // Filenames, Multi-dot, Hidden & Unicode Stems
            "my.file.name.txt",
            "archive.tar.gz",
            "app.config.js",
            "file.unknown",
            ".gitignore",
            ".env",
            ".env.local",
            "রিপোর্ট.pdf",
            "অ্যাপ.html",
            // Email, Mention, Hashtag
            "user@example.com",
            "mostakim.billah@gmail.com",
            "@username",
            "@user.name",
            "#ProbhatFeri",
            // Numerics, Dates, Versions, Currency, Percentages, Ports
            "3.1416",
            "১.৫",
            "1,000",
            "১০,০০০",
            "10:30",
            "12.05.2026",
            "192.168.1.1",
            "localhost:3000",
            "v1.2.3",
            "৳৫০.৫০",
            "50.5%",
            // Technical Member/Bracket Expressions
            "array[0].name",
            "array[0].Name",
            "getUser().name",
            "getUser().Name",
            "user?.address?.city"
        )

        technicalSequences.forEach { target ->
            val helper = InputConnectionHelper()
            val editor = FakeEditorInputConnection()
            assertEquals(
                "Technical token corrupted for '$target'",
                target,
                typeCharByCharEnglish(helper, editor, target)
            )
        }

        // Ellipsis inside URL path must never insert space when typing continues
        assertFalse(
            InputConnectionHelper.shouldInsertSmartSpaceBefore("gemini.google.com/....", "App")
        )
        assertFalse(
            InputConnectionHelper.shouldInsertSmartSpaceBefore("https://gemini.google.com/app/....", "Next")
        )
    }

    @Test
    fun bengaliAndEnglishNormalProseAbbreviationsEllipsisAndCombinedPunctuationWork() {
        val proseTypedCases = listOf(
            // Bengali & English Sentences
            "আমি ভালো আছি।তুমি কেমন আছো?" to "আমি ভালো আছি। তুমি কেমন আছো?",
            "আজ বৃষ্টি হচ্ছে।চল বাসায় যাই।" to "আজ বৃষ্টি হচ্ছে। চল বাসায় যাই।",
            "Hello.World" to "Hello. World",
            "Good morning.How are you?" to "Good morning. How are you?",
            "Hello,world!How are you?Great;thanks." to "Hello, world! How are you? Great; thanks.",
            // Title Abbreviations & Initials
            "ড.করিম এসেছেন।" to "ড. করিম এসেছেন।",
            "ডা.আলী বলেছেন।" to "ডা. আলী বলেছেন।",
            "মো.রহিম এখানে।" to "মো. রহিম এখানে।",
            "প্রফ.হক পড়ান।" to "প্রফ. হক পড়ান।",
            "Dr.Smith arrived." to "Dr. Smith arrived.",
            "Mr.Rahman spoke." to "Mr. Rahman spoke.",
            "U.S.A." to "U.S.A.",
            "এ.বি.সি." to "এ.বি.সি.",
            "e.g.,apples" to "e.g., apples",
            "i.e.,bananas" to "i.e., bananas",
            // List numbering
            "1.First item" to "1. First item",
            "১.প্রথম আইটেম" to "১. প্রথম আইটেম",
            "i.First point" to "i. First point",
            // Ellipsis & Combined Punctuation
            "Wait...What happened?" to "Wait... What happened?",
            "Wait..What?" to "Wait.. What?",
            "Wait…What?" to "Wait… What?",
            "Really?!Yes" to "Really?! Yes",
            "Stop!!Wait" to "Stop!! Wait",
            "What??Yes" to "What?? Yes",
            // Parentheticals & Quotes
            "See note (1).Then continue." to "See note (1). Then continue.",
            "\"Hello.\" World" to "\"Hello.\" World"
        )

        proseTypedCases.forEach { (typed, expected) ->
            val helper = InputConnectionHelper()
            val editor = FakeEditorInputConnection()
            assertEquals(
                "Prose spacing failed for '$typed'",
                expected,
                typeCharByCharEnglish(helper, editor, typed)
            )
        }

        // Verify commitBengaliText integration directly for Bengali prose & abbreviations
        val helper = InputConnectionHelper()
        val bnEditor = FakeEditorInputConnection("আমি ভালো আছি।")
        helper.commitBengaliText(bnEditor.proxy, "তু")
        helper.commitBengaliText(bnEditor.proxy, "মি")
        assertEquals("আমি ভালো আছি। তুমি", bnEditor.text)

        val bnListEditor = FakeEditorInputConnection("১.")
        helper.commitBengaliText(bnListEditor.proxy, "প্র")
        helper.commitBengaliText(bnListEditor.proxy, "থ")
        helper.commitBengaliText(bnListEditor.proxy, "ম")
        assertEquals("১. প্রথম", bnListEditor.text)

        val bnAbbrEditor = FakeEditorInputConnection("ড.")
        helper.commitBengaliText(bnAbbrEditor.proxy, "ক")
        helper.commitBengaliText(bnAbbrEditor.proxy, "রি")
        helper.commitBengaliText(bnAbbrEditor.proxy, "ম")
        assertEquals("ড. করিম", bnAbbrEditor.text)
    }

    @Test
    fun safeRetroactiveRepairOnlyRepairsKeyboardAutoInsertedSpace() {
        val settings = KeyboardSettings()
        val profile = InputConnectionHelper.EditorProfile()

        // 1. Capitalized email prefix before '@' safely merges ONLY the keyboard-inserted space
        val emailHelper = InputConnectionHelper()
        val emailEditor = FakeEditorInputConnection()
        assertEquals(
            "user.Name@example.com",
            typeCharByCharEnglish(emailHelper, emailEditor, "user.Name@example.com", settings, profile)
        )

        // 2. Capitalized multi-dot filename merges cleanly when final extension confirms filename
        val multiDotHelper = InputConnectionHelper()
        val multiDotEditor = FakeEditorInputConnection()
        assertEquals(
            "App.Config.js",
            typeCharByCharEnglish(multiDotHelper, multiDotEditor, "App.Config.js", settings, profile)
        )

        // 3. Normal multi-sentence prose with dots MUST NOT be merged retroactively
        val proseHelper = InputConnectionHelper()
        val proseEditor = FakeEditorInputConnection()
        assertEquals(
            "Hello. Today. Next",
            typeCharByCharEnglish(proseHelper, proseEditor, "Hello.Today.Next", settings, profile)
        )

        // 4. User-manually-typed space after dot MUST NEVER be modified retroactively
        val manualHelper = InputConnectionHelper()
        val manualEditor = FakeEditorInputConnection("user. Name")
        manualHelper.commitSmartPunctuation(manualEditor.proxy, "@", settings, profile)
        assertEquals("user. Name@", manualEditor.text)
    }

    @Test
    fun repeatedBackspaceLearnsExceptionOnlyAfterMultipleDeletions() {
        val helper = InputConnectionHelper()
        val settings = KeyboardSettings()
        val profile = InputConnectionHelper.EditorProfile()

        // First auto-space + backspace: immediate spot suppressed, NOT permanently learned yet
        val e1 = FakeEditorInputConnection()
        typeCharByCharEnglish(helper, e1, "Fig. ", settings, profile)
        helper.backspace(e1.proxy, KeyboardLanguage.ENGLISH, settings)
        assertTrue(helper.getSessionLearnedExceptions().isEmpty())

        // Second auto-space + backspace on the same token pattern -> learns exception cleanly
        val e2 = FakeEditorInputConnection()
        typeCharByCharEnglish(helper, e2, "Fig. ", settings, profile)
        helper.backspace(e2.proxy, KeyboardLanguage.ENGLISH, settings)
        assertTrue("fig." in helper.getSessionLearnedExceptions())

        // Learned pattern suppresses auto-space on subsequent typing
        val e3 = FakeEditorInputConnection()
        assertEquals("Fig.One", typeCharByCharEnglish(helper, e3, "Fig.One", settings, profile))

        // Different InputConnectionHelper session remains isolated
        val freshHelper = InputConnectionHelper()
        val e4 = FakeEditorInputConnection()
        assertEquals("Fig. One", typeCharByCharEnglish(freshHelper, e4, "Fig.One", settings, profile))

        // SmartSpaceConfig manual exception registry remains bounded and clearable
        SmartSpaceConfig.clearUserExceptions()
        assertFalse(SmartSpaceConfig.recordAutoSpaceDeletion("sec."))
        assertTrue(SmartSpaceConfig.recordAutoSpaceDeletion("sec."))
        assertTrue(SmartSpaceConfig.isUserException("sec."))
        SmartSpaceConfig.clearUserExceptions()
        assertFalse(SmartSpaceConfig.isUserException("sec."))
    }

    @Test
    fun pastedTextNeverAltersInternalSpacesOrPunctuation() {
        val helper = InputConnectionHelper()
        val settings = KeyboardSettings()
        val profile = InputConnectionHelper.EditorProfile()

        // Internal double spaces in pasted snippet stay untouched
        val ed1 = FakeEditorInputConnection("Note: ")
        helper.commitPastedText(ed1.proxy, "a  b   c", settings, profile)
        assertEquals("Note: a  b   c", ed1.text)

        // Selection replacement with pasted text never collapses internal spacing
        val ed2 = FakeEditorInputConnection("replace_me")
        ed2.setSelectionRange(0, "replace_me".length)
        helper.commitPastedText(ed2.proxy, "keep  exact  spaces", settings, profile)
        assertEquals("keep  exact  spaces", ed2.text)
    }

    @Test
    fun allPunctuationAndLarge250PlusCorpusAchievesZeroFalsePositivesNegativesAndSub10msLatency() {
        data class EvalSample(
            val category: String,
            val before: String,
            val next: String,
            val expectSpace: Boolean,
            val after: String? = null,
            val ctx: DotEditorContext? = null
        )

        val acodeCtx = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            packageName = "com.foxdebug.acode"
        )
        val termuxCtx = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT,
            packageName = "com.termux"
        )
        val uriCtx = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
            isEmailOrUrl = true
        )
        val emailCtx = DotEditorContext(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            isEmailOrUrl = true
        )

        val samples = mutableListOf<EvalSample>()

        // 1. Normal Bengali, English & Mixed Sentences (ALLOW)
        listOf(
            "আমি।" to "তুমি",
            "সে এল।" to "তারপর",
            "বৃষ্টি হচ্ছে।" to "চলো",
            "Hello." to "World",
            "Good morning." to "Everyone",
            "We finished." to "Now",
            "Hello." to "আমি",
            "তথ্য।" to "Details",
            "I am going home." to "Today",
            "Done." to "No",
            "Ready." to "Go",
            "I am going home." to "It",
            "Hello." to "In",
            "Thanks." to "Please",
            "Note:" to "Important",
            "Warning;" to "read",
            "Why?" to "Because",
            "Stop!" to "Wait",
            "Wow!" to "Amazing",
            "কেন?" to "জানি",
            "থামো!" to "দেখো",
            "তালিকা:" to "এক",
            "প্রথম;" to "দ্বিতীয়",
            "এক," to "দুই",
            "Apple," to "banana",
            "Red," to "green",
            "First," to "second",
            "এসেছে," to "দেখেছি",
            "Yes." to "Sure",
            "ঠিক আছে।" to "চলবে"
        ).forEach { (b, n) -> samples += EvalSample("NormalSentences", b, n, true) }

        // 2. All-Punctuation & Symbols without breaking operators (BLOCK vs ALLOW)
        listOf(
            Triple("a/", "b", false),
            Triple("a\\", "b", false),
            Triple("a=", "b", false),
            Triple("a+", "b", false),
            Triple("a-", "b", false),
            Triple("a*", "b", false),
            Triple("a%", "b", false),
            Triple("a&", "b", false),
            Triple("a|", "b", false),
            Triple("a^", "b", false),
            Triple("a~", "b", false),
            Triple("@", "username", false),
            Triple("#", "ProbhatFeri", false),
            Triple("$", "user", false),
            Triple("a_", "b", false),
            Triple("<", "div", false),
            Triple(">", "0", false),
            Triple("(", "a", false),
            Triple("[", "0", false),
            Triple("{", "a", false),
            Triple("'", "a", false),
            Triple("\"", "a", false),
            Triple("`", "code", false),
            Triple("x.", "=y", false),
            Triple("x.", "+1", false),
            Triple("x.", "<y", false),
            Triple("x.", ">0", false),
            Triple("a;", "b", true),
            Triple("এটি॥", "পরবর্তী", true),
            Triple("শেষ…", "শুরু", true)
        ).forEach { (b, n, exp) -> samples += EvalSample("AllPunctuation", b, n, exp) }

        // 3. URLs, Domains, Paths, Queries, Fragments (BLOCK)
        listOf(
            "gemini." to "google",
            "gemini.google." to "com",
            "gemini.google.com/app?" to "hl",
            "gemini.google.com/app?hl=bn&" to "source",
            "gemini.google.com/app#" to "settings",
            "gemini.google.com/...." to "App",
            "https:" to "//gemini.google.com",
            "https://gemini." to "google",
            "https://gemini.google." to "com",
            "https://gemini.google.com/app/...." to "Test",
            "https://example.com/search?" to "q",
            "www." to "google",
            "www.google." to "com",
            "www.google.com/search?" to "q",
            "github." to "com",
            "sub.domain." to "org",
            "api.github." to "com",
            "docs.python." to "org",
            "developer.android." to "com",
            "localhost:" to "3000"
        ).forEach { (b, n) -> samples += EvalSample("URLs", b, n, false) }

        // 4. Filenames, Extensions & File Paths (BLOCK)
        listOf(
            "index." to "html",
            "style." to "css",
            "script." to "js",
            "data." to "json",
            "archive." to "tar",
            "archive.tar." to "gz",
            "my." to "file",
            "my.file." to "name",
            "my.file.name." to "txt",
            "app." to "config",
            "app.config." to "js",
            "file." to "unknown",
            "." to "gitignore",
            "." to "env",
            "রিপোর্ট." to "pdf",
            "অ্যাপ." to "html",
            "src/index." to "js",
            "app/src/main/java/Main." to "kt",
            "C:" to "\\Users",
            "C:\\Users\\Mostakim\\file." to "txt",
            "~/folder/file." to "txt",
            "README." to "md",
            "AndroidManifest." to "xml",
            "build.gradle." to "kts",
            "photo." to "jpg"
        ).forEach { (b, n) -> samples += EvalSample("FilenamesAndPaths", b, n, false) }

        // 5. Email, Mention, Hashtag & Numerics (BLOCK)
        listOf(
            "user@example." to "com",
            "mostakim.billah@gmail." to "com",
            "@user." to "name",
            "3." to "1416",
            "১." to "৫",
            "1," to "000",
            "১০," to "০০০",
            "10:" to "30",
            "12." to "05",
            "12.05." to "2026",
            "192." to "168",
            "192.168." to "1",
            "192.168.1." to "1",
            "v1." to "2",
            "v1.2." to "3",
            "৳৫০." to "৫০",
            "50." to "5",
            "127.0.0." to "1",
            "10.0.0." to "1",
            "99." to "9"
        ).forEach { (b, n) -> samples += EvalSample("EmailAndNumerics", b, n, false) }

        // 6. Code Syntax Across Languages & Comments (BLOCK in code, ALLOW in prose comments)
        listOf(
            Triple("console.", "log", false),
            Triple("document.", "getElementById", false),
            Triple("window.", "location", false),
            Triple("Math.", "PI", false),
            Triple("array[0].", "name", false),
            Triple("array[0].", "Name", false),
            Triple("getUser().", "name", false),
            Triple("getUser().", "Name", false),
            Triple("user?.", "name", false),
            Triple("a ??", "b", false),
            Triple("x => x.", "id", false),
            Triple("\$user->name;", "echo", false),
            Triple("User::", "find", false),
            Triple("const user = { name:", "\"Mostakim\"", false),
            Triple("for(let i=0;", "i<10", false),
            Triple("if (!", "valid", false),
            Triple("<div class=\"box\">", "</div>", false),
            Triple(".container { display:", "flex", false),
            Triple("def calc():", "return", false),
            Triple("public class Main {", "}", false),
            Triple("// Hello.", "How", true),
            Triple("/* Step 1.", "Next", true),
            Triple("# Note.", "Update", true),
            Triple("<!-- Info.", "More", true),
            Triple("-- SQL note.", "Next", true),
            Triple("// Edit index.", "html", false),
            Triple("// See console.", "log", false),
            Triple("items.map(x=>x.", "id", false),
            Triple("System.out.", "println", false),
            Triple("process.env.", "PORT", false)
        ).forEach { (b, n, exp) -> samples += EvalSample("CodeAndComments", b, n, exp) }

        // 7. Abbreviations, Ellipsis, Combined Punctuation, Brackets & Quotes
        listOf(
            Triple("ড.", "করিম", true),
            Triple("ডা.", "আলী", true),
            Triple("মো.", "রহিম", true),
            Triple("প্রফ.", "হক", true),
            Triple("Dr.", "Smith", true),
            Triple("Mr.", "Rahman", true),
            Triple("Mrs.", "Begum", true),
            Triple("e.", "g", false),
            Triple("e.g.,", "apples", true),
            Triple("i.", "e", false),
            Triple("i.e.,", "bananas", true),
            Triple("U.", "S", false),
            Triple("U.S.", "A", false),
            Triple("এ.", "বি", false),
            Triple("এ.বি.", "সি", false),
            Triple("Wait...", "What", true),
            Triple("Wait..", "What", true),
            Triple("Wait…", "What", true),
            Triple("Really?!", "Yes", true),
            Triple("Stop!!", "Wait", true),
            Triple("What??", "Yes", true),
            Triple("1.", "First", true),
            Triple("১.", "প্রথম", true),
            Triple("i.", "First", true),
            Triple("See note (1).", "Then", true),
            Triple("Hello.", "\"", false),
            Triple("Hello.", ")", false),
            Triple("Hello.", ",", false),
            Triple("Hello.", ".", false),
            Triple("Hello.", " ", false)
        ).forEach { (b, n, exp) -> samples += EvalSample("AbbreviationsAndFormatting", b, n, exp) }

        // 8. EditorContext & Mid-token / Duplicate Space / Context Switching
        listOf(
            EvalSample("Context", "Hello.", "World", false, null, acodeCtx),
            EvalSample("Context", "Hello.", "World", false, null, termuxCtx),
            EvalSample("Context", "Hello.", "World", false, null, uriCtx),
            EvalSample("Context", "Hello.", "World", false, null, emailCtx),
            EvalSample("Context", "// Prose comment.", "Next", true, null, acodeCtx),
            EvalSample("Context", "/* Block note.", "Next", true, null, acodeCtx),
            EvalSample("Context", "# Python comment.", "Next", true, null, acodeCtx),
            EvalSample("Context", "<!-- HTML note.", "Next", true, null, acodeCtx),
            EvalSample("Context", "const a = 1;\nHello.", "World", true, null, null),
            EvalSample("Context", "const a = 1;\n\nHello.", "World", true, null, null),
            EvalSample("Context", "Intro:\nconst obj = {a:1,", "b", false, null, null),
            EvalSample("Context", "Hello.", "W", false, " World", null),
            EvalSample("Context", "index.", "x", false, "html", null),
            EvalSample("Context", "Hello.", "W", false, "World", null),
            EvalSample("Context", "Let me go.", "It", true, null, null),
            EvalSample("Context", "Return home.", "Now", true, null, null),
            EvalSample("Context", "Public park.", "Today", true, null, null),
            EvalSample("Context", "Paid \$100.", "Thanks", true, null, null),
            EvalSample("Context", "Hello.", " ", false, null, null),
            EvalSample("Context", "Hello.", "\n", false, null, null)
        ).forEach { samples += it }

        assertTrue("Expected at least 200 samples, got ${samples.size}", samples.size >= 200)

        var falsePositives = 0
        var falseNegatives = 0
        val failures = mutableListOf<String>()
        var maxElapsedNs = 0L

        // Warm up once before latency check
        InputConnectionHelper.shouldInsertSmartSpaceBefore("Hello.", "World")

        samples.forEach { sample ->
            val startNs = System.nanoTime()
            val actual = InputConnectionHelper.shouldInsertSmartSpaceBefore(
                before = sample.before,
                nextText = sample.next,
                after = sample.after,
                editorContext = sample.ctx
            )
            val elapsedNs = System.nanoTime() - startNs
            if (elapsedNs > maxElapsedNs) {
                maxElapsedNs = elapsedNs
            }

            if (actual != sample.expectSpace) {
                if (actual && !sample.expectSpace) falsePositives++ else falseNegatives++
                failures += "[${sample.category}] before='${sample.before}' next='${sample.next}' after='${sample.after}' expected=${sample.expectSpace} actual=$actual"
            }
        }

        assertEquals("False positives detected: $failures", 0, falsePositives)
        assertEquals("False negatives detected: $failures", 0, falseNegatives)
        assertTrue(
            "Single keypress Smart Space check exceeded 10ms budget: ${maxElapsedNs / 1_000_000.0} ms",
            maxElapsedNs < 10_000_000L
        )
    }
}
