package com.alpha10.probhatferi.keyboard

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.data.BracketPairMode
import com.alpha10.probhatferi.data.ClipboardEntry
import com.alpha10.probhatferi.data.DisplayPanelMode
import com.alpha10.probhatferi.data.EditingAction
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.data.LongPressOption
import com.alpha10.probhatferi.data.ShiftState
import com.alpha10.probhatferi.data.SymbolCategory
import com.alpha10.probhatferi.layout.EmojiCatalog
import com.alpha10.probhatferi.layout.EnglishLayout
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.layout.SymbolLayout
import kotlin.math.abs

/**
 * Three-section fixed-height PROBHAT FERI keyboard view:
 *  1. Context Row (Suggestions in Normal mode; 8 Category Tabs in Symbol mode; Voice banner when Mic active)
 *  2. Main Toolbar (Settings, Theme Toggle, Mic, Clipboard, Emoji, and Reset-to-Keyboard at far right)
 *  3. Keyboard Display Area (Fixed height shared across Normal, Symbol, Clipboard, Emoji, Editing)
 */
class ProbhatKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onCommitText(text: String)
        fun onCommitSymbol(symbol: String)
        fun onCommitPair(open: String, close: String)
        fun onBackspace()
        fun onEnter()
        fun onShiftSelectionCaseRequested(): Boolean
        fun onLanguageChanged(language: KeyboardLanguage)
        fun onThemeToggleRequested(newMode: KeyboardThemeMode)
        fun onOpenSettings()
        fun onToggleVoiceTyping()
        fun onCancelVoiceTyping()
        fun onSuggestionSelected(word: String)
        fun onSymbolCategorySelected(category: SymbolCategory)
        fun onExtraSymbolSelected(item: ExtraSymbolItem)
        fun onEmojiSelected(emoji: String)
        fun onEditingAction(action: EditingAction)
        fun onPasteClipboardItem(entry: ClipboardEntry)
        fun onTogglePinClipboardItem(entry: ClipboardEntry)
        fun onDeleteClipboardItem(entry: ClipboardEntry)
        fun onClearUnpinnedClipboard()
    }

    private data class ThemeColors(
        val kbBg: Int,
        val keyBg: Int,
        val specialBg: Int,
        val panelBg: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val activeBlue: Int
    )

    private var listener: Listener? = null
    private var settings: KeyboardSettings = KeyboardSettings()
    private var language: KeyboardLanguage = KeyboardLanguage.BENGALI
    private var shiftState: ShiftState = ShiftState.OFF
    private var displayMode: DisplayPanelMode = DisplayPanelMode.NORMAL
    private var activeSymbolCategory: SymbolCategory = SymbolCategory.RECENT
    private var activeEmojiCategoryIndex: Int = 1 // Smileys by default
    private var isSystemDark: Boolean = true
    private var isSensitiveField: Boolean = false

    private var suggestions: List<String> = emptyList()
    private var clipboardEntries: List<ClipboardEntry> = emptyList()
    private var isVoiceListening: Boolean = false
    private var voiceStatusMessage: String? = null

    private val handler = Handler(Looper.getMainLooper())
    private val fontManager = FontManager(context)
    private var activePopup: PopupWindow? = null

    private var previewPopup: PopupWindow? = null
    private var previewTextView: TextView? = null
    private var previewShownAtMs: Long = 0L
    private val dismissPreviewRunnable = Runnable { dismissPreviewBubble() }

    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    // 3 primary vertical sections
    private val contextRowContainer = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val toolbarContainer = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val displayAreaContainer = FrameLayout(context)

    init {
        orientation = VERTICAL
        setPadding(dp(4), dp(4), dp(4), dp(6))
        addView(
            contextRowContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(settings.contextRowHeightDp))
        )
        addView(
            toolbarContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(settings.toolbarHeightDp))
        )
        addView(
            displayAreaContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(settings.keyboardHeightDp))
        )
        render()
    }

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    fun updateSettings(newSettings: KeyboardSettings, systemDark: Boolean) {
        val prevDefaultLang = settings.defaultLanguage
        val prevRememberCat = settings.rememberLastSymbolCategory
        settings = newSettings
        isSystemDark = systemDark
        if (prevDefaultLang != newSettings.defaultLanguage) {
            language = newSettings.defaultLanguage
        }
        if (newSettings.rememberLastSymbolCategory && !prevRememberCat) {
            activeSymbolCategory = newSettings.lastSymbolCategory
        } else if (displayMode != DisplayPanelMode.SYMBOL) {
            activeSymbolCategory = if (newSettings.rememberLastSymbolCategory) {
                newSettings.lastSymbolCategory
            } else {
                SymbolCategory.RECENT
            }
        }
        render()
    }

    fun setLanguage(newLanguage: KeyboardLanguage) {
        if (language != newLanguage) {
            language = newLanguage
            shiftState = ShiftState.OFF
            if (displayMode == DisplayPanelMode.SYMBOL) {
                displayMode = DisplayPanelMode.NORMAL
            }
            render()
        }
    }

    fun getLanguage(): KeyboardLanguage = language

    fun isSymbolMode(): Boolean = displayMode == DisplayPanelMode.SYMBOL

    fun setSensitiveField(sensitive: Boolean) {
        if (isSensitiveField != sensitive) {
            isSensitiveField = sensitive
            if (displayMode == DisplayPanelMode.CLIPBOARD) {
                renderDisplayArea(resolveColors())
            }
        }
    }

    fun setSuggestions(newSuggestions: List<String>) {
        suggestions = newSuggestions.take(3)
        if (displayMode != DisplayPanelMode.SYMBOL && !isVoiceListening && voiceStatusMessage == null) {
            renderContextRow(resolveColors())
        }
    }

    fun setClipboardEntries(entries: List<ClipboardEntry>) {
        clipboardEntries = entries
        if (displayMode == DisplayPanelMode.CLIPBOARD) {
            renderDisplayArea(resolveColors())
        }
    }

    fun setVoiceState(listening: Boolean, statusMessage: String? = null) {
        isVoiceListening = listening
        voiceStatusMessage = statusMessage
        val colors = resolveColors()
        renderContextRow(colors)
        renderToolbar(colors)
    }

    fun setCapsLockActive(active: Boolean) {
        shiftState = if (active) ShiftState.CAPS_LOCK else ShiftState.OFF
        render()
    }

    fun dismissPopups() {
        activePopup?.dismiss()
        activePopup = null
        dismissPreviewBubble()
    }

    private fun dismissPreviewBubble() {
        handler.removeCallbacks(dismissPreviewRunnable)
        runCatching { previewPopup?.dismiss() }
    }

    private fun isDarkThemeActive(): Boolean {
        return when (settings.themeMode) {
            KeyboardThemeMode.DARK -> true
            KeyboardThemeMode.LIGHT -> false
            KeyboardThemeMode.SYSTEM -> isSystemDark
        }
    }

    private fun resolveColors(): ThemeColors {
        return if (isDarkThemeActive()) {
            ThemeColors(
                kbBg = Color.parseColor("#2A2D31"),
                keyBg = Color.parseColor("#3D4147"),
                specialBg = Color.parseColor("#33373C"),
                panelBg = Color.parseColor("#23262A"),
                text = Color.parseColor("#FFFFFF"),
                muted = Color.parseColor("#9AA3AD"),
                accent = Color.parseColor("#22C3E6"),
                activeBlue = Color.parseColor("#2F7BF5")
            )
        } else {
            ThemeColors(
                kbBg = Color.parseColor("#CFD4DA"),
                keyBg = Color.parseColor("#FFFFFF"),
                specialBg = Color.parseColor("#E3E7EB"),
                panelBg = Color.parseColor("#DDE1E6"),
                text = Color.parseColor("#111316"),
                muted = Color.parseColor("#56606B"),
                accent = Color.parseColor("#0A8AA8"),
                activeBlue = Color.parseColor("#2F7BF5")
            )
        }
    }

    private fun computeDisplayAreaHeightPx(): Int {
        val rowCount = if (settings.numberRowEnabled) 5 else 4
        val spacingPx = dp(settings.keySpacingDp)
        val rowsHeightPx = (rowCount * dp(settings.keyHeightDp)) + ((rowCount - 1) * spacingPx)
        return maxOf(dp(settings.keyboardHeightDp), rowsHeightPx)
    }

    private fun render() {
        dismissPopups()
        val colors = resolveColors()
        setBackgroundColor(colors.kbBg)

        contextRowContainer.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(settings.contextRowHeightDp)
        )
        toolbarContainer.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(settings.toolbarHeightDp)
        )
        displayAreaContainer.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            computeDisplayAreaHeightPx()
        )

        renderContextRow(colors)
        renderToolbar(colors)
        renderDisplayArea(colors)
    }

    // ========== SECTION 1: CONTEXT ROW (SUGGESTIONS OR 8 SYMBOL CATEGORIES) ==========

    private fun renderContextRow(colors: ThemeColors) {
        contextRowContainer.removeAllViews()
        contextRowContainer.setPadding(dp(4), dp(2), dp(4), dp(2))

        if (isVoiceListening || !voiceStatusMessage.isNullOrEmpty()) {
            renderVoiceStatusInContextRow(colors)
            return
        }

        if (displayMode == DisplayPanelMode.SYMBOL) {
            renderSymbolCategoryTabs(colors)
        } else {
            renderSuggestionRow(colors)
        }
    }

    private fun renderVoiceStatusInContextRow(colors: ThemeColors) {
        val msgView = TextView(context).apply {
            text = voiceStatusMessage ?: context.getString(
                R.string.msg_mic_listening,
                if (language == KeyboardLanguage.BENGALI) "বাংলা" else "English"
            )
            setTextColor(if (isVoiceListening) colors.accent else colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = fontManager.resolveTypeface(
                text.toString(),
                KeyFontRole.BENGALI,
                settings.keyFontWeight.weight
            )
            ellipsize = TextUtils.TruncateAt.END
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
        }
        contextRowContainer.addView(msgView, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val cancelBtn = TextView(context).apply {
            text = if (isVoiceListening) "Stop" else "OK"
            setTextColor(colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundedDrawable(colors.specialBg, 6)
            setOnClickListener {
                voiceStatusMessage = null
                listener?.onCancelVoiceTyping()
            }
        }
        contextRowContainer.addView(
            cancelBtn,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                marginStart = dp(6)
            }
        )
    }

    private fun renderSuggestionRow(colors: ThemeColors) {
        val visibleSuggestions = suggestions.take(3)
        val slotContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        if (visibleSuggestions.isEmpty()) {
            val placeholder = TextView(context).apply {
                text = "PROBHAT FERI"
                setTextColor(colors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = fontManager.resolveTypeface(
                    "PROBHAT FERI",
                    KeyFontRole.ENGLISH,
                    settings.keyFontWeight.weight
                )
                gravity = Gravity.CENTER
            }
            slotContainer.addView(placeholder, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        } else {
            val role = if (language == KeyboardLanguage.BENGALI) {
                KeyFontRole.BENGALI
            } else {
                KeyFontRole.ENGLISH
            }
            visibleSuggestions.forEachIndexed { idx, word ->
                val chip = TextView(context).apply {
                    text = word
                    setTextColor(colors.text)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = fontManager.resolveTypeface(word, role, settings.keyFontWeight.weight)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    background = roundedDrawable(colors.specialBg, 7)
                    setOnClickListener {
                        performKeyFeedback(this)
                        listener?.onSuggestionSelected(word)
                    }
                }
                slotContainer.addView(
                    chip,
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (idx < visibleSuggestions.lastIndex) marginEnd = dp(5)
                    }
                )
            }
        }

        contextRowContainer.addView(slotContainer, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        // Compact Editing Tools trigger at far right of Context Row
        val editActive = displayMode == DisplayPanelMode.EDITING
        val editBtn = FrameLayout(context).apply {
            background = roundedDrawable(
                if (editActive) colors.activeBlue else colors.specialBg,
                7
            )
            contentDescription = context.getString(R.string.toolbar_edit)
            setOnClickListener {
                performKeyFeedback(this)
                displayMode = if (displayMode == DisplayPanelMode.EDITING) {
                    DisplayPanelMode.NORMAL
                } else {
                    DisplayPanelMode.EDITING
                }
                render()
            }
        }
        val editIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_edit)
            setColorFilter(if (editActive) Color.WHITE else colors.accent)
        }
        editBtn.addView(editIcon, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        contextRowContainer.addView(
            editBtn,
            LayoutParams(dp(34), LayoutParams.MATCH_PARENT).apply {
                marginStart = dp(6)
            }
        )
    }

    private fun renderSymbolCategoryTabs(colors: ThemeColors) {
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        SymbolLayout.CATEGORY_ORDER.forEachIndexed { idx, category ->
            val selected = category == activeSymbolCategory
            val role = if (category == SymbolCategory.BANGLA || category == SymbolCategory.LEKHA) {
                KeyFontRole.BENGALI
            } else {
                KeyFontRole.ENGLISH
            }
            val tab = TextView(context).apply {
                text = category.title
                setTextColor(if (selected) Color.WHITE else colors.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = fontManager.resolveTypeface(category.title, role, settings.keyFontWeight.weight)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = roundedDrawable(
                    if (selected) colors.activeBlue else colors.specialBg,
                    7
                )
                setOnClickListener {
                    performKeyFeedback(this)
                    activeSymbolCategory = category
                    shiftState = ShiftState.OFF
                    listener?.onSymbolCategorySelected(category)
                    render()
                }
            }
            row.addView(
                tab,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                    if (idx < SymbolLayout.CATEGORY_ORDER.lastIndex) marginEnd = dp(4)
                }
            )
        }

        scroll.addView(row)
        contextRowContainer.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    // ========== SECTION 2: MAIN TOOLBAR (SETTINGS, THEME, MIC, CLIPBOARD, EMOJI, RESET-TO-KEYBOARD) ==========

    private fun renderToolbar(colors: ThemeColors) {
        toolbarContainer.removeAllViews()
        toolbarContainer.setPadding(dp(4), dp(2), dp(4), dp(4))

        val darkActive = isDarkThemeActive()
        val themeIcon = if (darkActive) R.drawable.ic_sun else R.drawable.ic_moon
        val inAlternatePanel = displayMode != DisplayPanelMode.NORMAL

        val actions: List<Triple<Int, String, Pair<Boolean, () -> Unit>>> = listOf(
            Triple(
                R.drawable.ic_settings,
                context.getString(R.string.toolbar_settings),
                false to { listener?.onOpenSettings() }
            ),
            Triple(
                themeIcon,
                context.getString(R.string.toolbar_theme),
                false to {
                    val next = if (darkActive) KeyboardThemeMode.LIGHT else KeyboardThemeMode.DARK
                    listener?.onThemeToggleRequested(next)
                }
            ),
            Triple(
                R.drawable.ic_mic,
                context.getString(R.string.toolbar_mic),
                isVoiceListening to { listener?.onToggleVoiceTyping() }
            ),
            Triple(
                R.drawable.ic_clipboard,
                context.getString(R.string.toolbar_clipboard),
                (displayMode == DisplayPanelMode.CLIPBOARD) to {
                    displayMode = if (displayMode == DisplayPanelMode.CLIPBOARD) {
                        DisplayPanelMode.NORMAL
                    } else {
                        DisplayPanelMode.CLIPBOARD
                    }
                    render()
                }
            ),
            Triple(
                R.drawable.ic_emoji,
                context.getString(R.string.toolbar_emoji),
                (displayMode == DisplayPanelMode.EMOJI) to {
                    displayMode = if (displayMode == DisplayPanelMode.EMOJI) {
                        DisplayPanelMode.NORMAL
                    } else {
                        DisplayPanelMode.EMOJI
                    }
                    render()
                }
            ),
            // Far-right Reset-to-Keyboard icon: returns from any panel/sub-panel to Main Keyboard
            Triple(
                R.drawable.ic_keyboard_return,
                context.getString(R.string.toolbar_reset_keyboard),
                inAlternatePanel to {
                    if (displayMode != DisplayPanelMode.NORMAL || shiftState != ShiftState.OFF) {
                        displayMode = DisplayPanelMode.NORMAL
                        shiftState = ShiftState.OFF
                        dismissPopups()
                        render()
                    }
                }
            )
        )

        actions.forEach { (iconRes, desc, stateAndAction) ->
            val (active, onClick) = stateAndAction
            val btn = FrameLayout(context).apply {
                background = roundedDrawable(
                    if (active) colors.keyBg else Color.TRANSPARENT,
                    8
                )
                contentDescription = desc
                setOnClickListener {
                    performKeyFeedback(this)
                    onClick()
                }
            }
            val iv = ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(if (active) colors.activeBlue else colors.accent)
            }
            btn.addView(iv, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            toolbarContainer.addView(btn, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
    }

    // ========== SECTION 3: KEYBOARD DISPLAY AREA (FIXED HEIGHT) ==========

    private fun renderDisplayArea(colors: ThemeColors) {
        dismissPopups()
        displayAreaContainer.removeAllViews()

        when (displayMode) {
            DisplayPanelMode.NORMAL -> renderNormalKeyboard(colors)
            DisplayPanelMode.SYMBOL -> {
                if (activeSymbolCategory == SymbolCategory.GENERAL) {
                    renderGeneralSymbolKeyboard(colors)
                } else {
                    renderCategorySymbolPanel(colors)
                }
            }
            DisplayPanelMode.CLIPBOARD -> renderClipboardPanel(colors)
            DisplayPanelMode.EMOJI -> renderEmojiPanel(colors)
            DisplayPanelMode.EDITING -> renderEditingPanel(colors)
        }
    }

    private fun renderNormalKeyboard(colors: ThemeColors) {
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val spacingPx = dp(settings.keySpacingDp)
        val shifted = shiftState != ShiftState.OFF

        if (settings.numberRowEnabled) {
            val numRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
            val numRole = if (language == KeyboardLanguage.BENGALI) {
                KeyFontRole.BENGALI
            } else {
                KeyFontRole.ENGLISH
            }
            val numSizeSp = if (language == KeyboardLanguage.BENGALI) {
                settings.bengaliFontSizeSp.toFloat().coerceAtMost(18f)
            } else {
                settings.englishFontSizeSp.toFloat().coerceAtMost(18f)
            }
            for (i in 0 until 10) {
                val bnDigit = ProbhatBanglaLayout.BENGALI_DIGITS[i]
                val enDigit = EnglishLayout.DIGITS_NORMAL[i]
                val enShift = EnglishLayout.DIGITS_SHIFT[i]
                val primary = when {
                    language == KeyboardLanguage.BENGALI -> bnDigit
                    shifted -> enShift
                    else -> enDigit
                }
                val directShiftAlt = if (language == KeyboardLanguage.ENGLISH) {
                    if (shifted) enDigit else enShift
                } else {
                    null
                }
                numRow.addView(
                    buildTextKey(
                        label = primary,
                        hint = directShiftAlt,
                        keyId = null,
                        isSpecial = true,
                        fontRole = numRole,
                        colors = colors,
                        directShiftChar = directShiftAlt,
                        comboPopupOptions = emptyList(),
                        textSizeOverrideSp = numSizeSp,
                        enablePreviewBubble = true,
                        onTap = {
                            listener?.onCommitText(primary)
                            afterCharacterTap()
                        }
                    ),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (i < 9) marginEnd = spacingPx
                    }
                )
            }
            root.addView(numRow, weightedRowParams(spacingPx))
        }

        ProbhatBanglaLayout.ALL_ROWS.forEachIndexed { rowIndex, rowCodes ->
            val padPx = if (rowIndex == 1) dp(16) else 0
            val rowLayout = createRowLayout(spacingPx, horizontalPaddingPx = padPx)

            if (rowIndex == 2) {
                rowLayout.addView(buildShiftKey(colors), LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f).apply {
                    marginEnd = spacingPx
                })
            }

            rowCodes.forEachIndexed { colIndex, code ->
                val view = if (language == KeyboardLanguage.BENGALI) {
                    val mapping = ProbhatBanglaLayout.KEYS.getValue(code)
                    val rawChar = if (shifted) mapping.shift else mapping.base
                    val rawHint = if (shifted) mapping.base else mapping.shift
                    buildTextKey(
                        label = ProbhatBanglaLayout.displayLabel(rawChar),
                        hint = ProbhatBanglaLayout.displayLabel(rawHint),
                        keyId = if (settings.showKeyIds) mapping.id else null,
                        isSpecial = false,
                        fontRole = KeyFontRole.BENGALI,
                        colors = colors,
                        directShiftChar = rawHint,
                        comboPopupOptions = emptyList(),
                        textSizeOverrideSp = settings.bengaliFontSizeSp.toFloat(),
                        enablePreviewBubble = true,
                        onTap = {
                            listener?.onCommitText(rawChar)
                            afterCharacterTap()
                        }
                    )
                } else {
                    val lower = EnglishLayout.baseLetterForCode(code)
                    val upper = lower.uppercase()
                    val current = if (shifted) upper else lower
                    val hint = if (shifted) lower else upper
                    buildTextKey(
                        label = current,
                        hint = hint,
                        keyId = if (settings.showKeyIds) lower else null,
                        isSpecial = false,
                        fontRole = KeyFontRole.ENGLISH,
                        colors = colors,
                        directShiftChar = hint,
                        comboPopupOptions = emptyList(),
                        textSizeOverrideSp = settings.englishFontSizeSp.toFloat(),
                        enablePreviewBubble = true,
                        onTap = {
                            listener?.onCommitText(current)
                            afterCharacterTap()
                        }
                    )
                }

                rowLayout.addView(
                    view,
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (colIndex < rowCodes.lastIndex || rowIndex == 2) {
                            marginEnd = spacingPx
                        }
                    }
                )
            }

            if (rowIndex == 2) {
                rowLayout.addView(
                    buildBackspaceKey(colors),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f)
                )
            }

            root.addView(rowLayout, weightedRowParams(spacingPx))
        }

        root.addView(buildBottomRow(colors, inSymbolMode = false), weightedRowParams(0))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun renderGeneralSymbolKeyboard(colors: ThemeColors) {
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val spacingPx = dp(settings.keySpacingDp)
        val shifted = shiftState != ShiftState.OFF

        if (settings.numberRowEnabled) {
            val numRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
            val numRole = if (language == KeyboardLanguage.BENGALI) {
                KeyFontRole.BENGALI
            } else {
                KeyFontRole.ENGLISH
            }
            for (i in 0 until 10) {
                val digit = if (language == KeyboardLanguage.BENGALI) {
                    ProbhatBanglaLayout.BENGALI_DIGITS[i]
                } else {
                    EnglishLayout.DIGITS_NORMAL[i]
                }
                numRow.addView(
                    buildTextKey(
                        label = digit,
                        hint = null,
                        keyId = null,
                        isSpecial = true,
                        fontRole = numRole,
                        colors = colors,
                        directShiftChar = null,
                        comboPopupOptions = emptyList(),
                        textSizeOverrideSp = settings.symbolSizeSp.toFloat(),
                        enablePreviewBubble = true,
                        onTap = { listener?.onCommitText(digit) }
                    ),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (i < 9) marginEnd = spacingPx
                    }
                )
            }
            root.addView(numRow, weightedRowParams(spacingPx))
        }

        SymbolLayout.NORMAL_ROWS.forEachIndexed { rowIndex, rowSymbols ->
            val padPx = if (rowIndex == 1) dp(16) else 0
            val rowLayout = createRowLayout(spacingPx, horizontalPaddingPx = padPx)

            if (rowIndex == 2) {
                rowLayout.addView(buildShiftKey(colors), LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f).apply {
                    marginEnd = spacingPx
                })
            }

            rowSymbols.forEachIndexed { colIndex, normalChar ->
                val shiftChar = SymbolLayout.SHIFT_ROWS[rowIndex][colIndex]
                val current = if (shifted) shiftChar else normalChar
                val hint = if (shifted) normalChar else shiftChar

                val allOptions = SymbolLayout.longPressOptionsFor(
                    symbol = current,
                    oppositeLayerSymbol = hint,
                    includeDevCombos = settings.developerCombosEnabled,
                    includePairs = settings.bracketPairMode != BracketPairMode.OFF,
                    isShiftLayer = shifted
                )

                val hasPopupOptions = allOptions.size > 1 || allOptions.any { it is LongPressOption.Pair }
                val comboPopup = if (hasPopupOptions) allOptions else emptyList()
                val directShiftFallback = if (comboPopup.isEmpty()) hint else null

                rowLayout.addView(
                    buildTextKey(
                        label = current,
                        hint = hint,
                        keyId = null,
                        isSpecial = false,
                        fontRole = symbolFontRole(current),
                        colors = colors,
                        directShiftChar = directShiftFallback,
                        comboPopupOptions = comboPopup,
                        textSizeOverrideSp = settings.symbolSizeSp.toFloat(),
                        enablePreviewBubble = true,
                        onTap = { listener?.onCommitSymbol(current) }
                    ),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (colIndex < rowSymbols.lastIndex || rowIndex == 2) {
                            marginEnd = spacingPx
                        }
                    }
                )
            }

            if (rowIndex == 2) {
                rowLayout.addView(
                    buildBackspaceKey(colors),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f)
                )
            }

            root.addView(rowLayout, weightedRowParams(spacingPx))
        }

        root.addView(buildBottomRow(colors, inSymbolMode = true), weightedRowParams(0))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun renderCategorySymbolPanel(colors: ThemeColors) {
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val spacingPx = dp(settings.keySpacingDp)
        val items = SymbolLayout.itemsForCategory(activeSymbolCategory, settings.recentSymbols)

        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
        val content = LinearLayout(context).apply { orientation = VERTICAL }

        if (items.isEmpty()) {
            val emptyTv = TextView(context).apply {
                text = context.getString(R.string.recent_symbols_empty)
                setTextColor(colors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = fontManager.resolveTypeface(
                    text.toString(),
                    KeyFontRole.BENGALI,
                    settings.keyFontWeight.weight
                )
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(28), dp(16), dp(28))
            }
            content.addView(emptyTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        } else {
            val columns = when (activeSymbolCategory) {
                SymbolCategory.BANGLA, SymbolCategory.GREEK, SymbolCategory.CURRENCY -> 7
                SymbolCategory.MATH -> 8
                else -> 6
            }
            val rows = items.chunked(columns)
            rows.forEachIndexed { rIdx, rowItems ->
                val row = createRowLayout(spacingPx, horizontalPaddingPx = 0)
                rowItems.forEachIndexed { cIdx, item ->
                    val isTextLabel = item.label.length > 2
                    val role = when {
                        activeSymbolCategory == SymbolCategory.BANGLA -> KeyFontRole.BENGALI
                        isTextLabel -> KeyFontRole.ENGLISH
                        else -> symbolFontRole(item.output)
                    }
                    val btn = buildTextKey(
                        label = item.label,
                        hint = null,
                        keyId = null,
                        isSpecial = false,
                        fontRole = role,
                        colors = colors,
                        directShiftChar = null,
                        comboPopupOptions = emptyList(),
                        textSizeOverrideSp = if (isTextLabel) 11f else settings.symbolSizeSp.toFloat(),
                        enablePreviewBubble = true,
                        onTap = { listener?.onExtraSymbolSelected(item) }
                    )
                    row.addView(
                        btn,
                        LayoutParams(0, dp(settings.keyHeightDp), 1f).apply {
                            if (cIdx < rowItems.lastIndex) marginEnd = spacingPx
                        }
                    )
                }
                content.addView(
                    row,
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        if (rIdx < rows.lastIndex) bottomMargin = spacingPx
                    }
                )
            }
        }

        scroll.addView(content)
        root.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = spacingPx
        })
        root.addView(
            buildBottomRow(colors, inSymbolMode = true),
            LayoutParams(LayoutParams.MATCH_PARENT, dp(settings.keyHeightDp))
        )
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun renderClipboardPanel(colors: ThemeColors) {
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            background = roundedDrawable(colors.panelBg, 10)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val spacingPx = dp(settings.keySpacingDp)

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            buildPanelNavButton(
                label = if (language == KeyboardLanguage.BENGALI) "কখ" else "ABC",
                colors = colors,
                onClick = {
                    displayMode = DisplayPanelMode.NORMAL
                    render()
                }
            ),
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(32)).apply { marginEnd = dp(6) }
        )
        header.addView(
            buildPanelNavButton(
                label = "Editing",
                colors = colors,
                onClick = {
                    displayMode = DisplayPanelMode.EDITING
                    render()
                }
            ),
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(32))
        )
        header.addView(View(context), LayoutParams(0, 1, 1f))
        if (!isSensitiveField && clipboardEntries.any { !it.isPinned }) {
            header.addView(
                buildPanelNavButton(
                    label = "Clear",
                    colors = colors,
                    onClick = { listener?.onClearUnpinnedClipboard() }
                ),
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(32))
            )
        }
        root.addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = spacingPx
        })

        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = true }
        val list = LinearLayout(context).apply { orientation = VERTICAL }

        when {
            isSensitiveField -> {
                list.addView(buildEmptyMessage(context.getString(R.string.clipboard_sensitive_hidden), colors))
            }
            clipboardEntries.isEmpty() -> {
                list.addView(buildEmptyMessage(context.getString(R.string.clipboard_empty), colors))
            }
            else -> {
                clipboardEntries.forEachIndexed { idx, entry ->
                    val card = LinearLayout(context).apply {
                        orientation = HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(8), dp(6), dp(8))
                        background = roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
                    }
                    val tv = TextView(context).apply {
                        text = entry.text
                        setTextColor(colors.text)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setOnClickListener {
                            performKeyFeedback(this)
                            listener?.onPasteClipboardItem(entry)
                        }
                    }
                    card.addView(tv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

                    val pinBtn = FrameLayout(context).apply {
                        setPadding(dp(6), dp(4), dp(6), dp(4))
                        setOnClickListener {
                            performKeyFeedback(this)
                            listener?.onTogglePinClipboardItem(entry)
                        }
                    }
                    pinBtn.addView(ImageView(context).apply {
                        setImageResource(R.drawable.ic_pin)
                        setColorFilter(if (entry.isPinned) colors.accent else colors.muted)
                    }, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
                    card.addView(pinBtn, LayoutParams(dp(34), dp(34)))

                    val delBtn = FrameLayout(context).apply {
                        setPadding(dp(6), dp(4), dp(6), dp(4))
                        setOnClickListener {
                            performKeyFeedback(this)
                            listener?.onDeleteClipboardItem(entry)
                        }
                    }
                    delBtn.addView(ImageView(context).apply {
                        setImageResource(R.drawable.ic_delete)
                        setColorFilter(colors.muted)
                    }, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
                    card.addView(delBtn, LayoutParams(dp(34), dp(34)))

                    list.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        if (idx < clipboardEntries.lastIndex) bottomMargin = dp(4)
                    })
                }
            }
        }

        scroll.addView(list)
        root.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun renderEmojiPanel(colors: ThemeColors) {
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            background = roundedDrawable(colors.panelBg, 10)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val spacingPx = dp(settings.keySpacingDp)

        val tabScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val tabRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        EmojiCatalog.CATEGORIES.forEachIndexed { idx, cat ->
            val selected = idx == activeEmojiCategoryIndex
            val tab = TextView(context).apply {
                text = cat.title
                setTextColor(if (selected) Color.WHITE else colors.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = roundedDrawable(if (selected) colors.activeBlue else colors.specialBg, 7)
                setOnClickListener {
                    performKeyFeedback(this)
                    activeEmojiCategoryIndex = idx
                    renderDisplayArea(colors)
                }
            }
            tabRow.addView(tab, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
                if (idx < EmojiCatalog.CATEGORIES.lastIndex) marginEnd = dp(4)
            })
        }
        tabScroll.addView(tabRow)
        root.addView(tabScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(4)
        })

        val currentCategory = EmojiCatalog.CATEGORIES[activeEmojiCategoryIndex]
        val emojis = if (currentCategory.id == "recent") {
            settings.recentEmojis
        } else {
            currentCategory.emojis
        }

        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
        val grid = LinearLayout(context).apply { orientation = VERTICAL }

        if (emojis.isEmpty()) {
            grid.addView(buildEmptyMessage(context.getString(R.string.recent_emojis_empty), colors))
        } else {
            val rows = emojis.chunked(8)
            rows.forEachIndexed { rIdx, rowItems ->
                val row = createRowLayout(dp(3), horizontalPaddingPx = 0)
                rowItems.forEachIndexed { cIdx, emoji ->
                    val cell = TextView(context).apply {
                        text = emoji
                        typeface = fontManager.resolveTypeface(emoji, KeyFontRole.EMOJI, 400)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                        gravity = Gravity.CENTER
                        background = roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
                        setOnClickListener {
                            performKeyFeedback(this)
                            listener?.onEmojiSelected(emoji)
                        }
                    }
                    row.addView(cell, LayoutParams(0, dp(38), 1f).apply {
                        if (cIdx < rowItems.lastIndex) marginEnd = dp(3)
                    })
                }
                grid.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (rIdx < rows.lastIndex) bottomMargin = dp(3)
                })
            }
        }
        scroll.addView(grid)
        root.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = dp(4)
        })

        val bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bottomBar.addView(
            buildTextKey(
                label = if (language == KeyboardLanguage.BENGALI) "কখ" else "ABC",
                hint = null,
                keyId = null,
                isSpecial = true,
                fontRole = if (language == KeyboardLanguage.BENGALI) KeyFontRole.BENGALI else KeyFontRole.ENGLISH,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = 14f,
                enablePreviewBubble = false,
                onTap = {
                    displayMode = DisplayPanelMode.NORMAL
                    render()
                }
            ),
            LayoutParams(0, dp(38), 1.5f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildSpaceKey(
                label = if (language == KeyboardLanguage.BENGALI) "PROBHAT FERI" else "English",
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onArrowSwitch = { dir -> switchLanguage(dir) },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) switchLanguage(1)
                }
            ),
            LayoutParams(0, dp(38), 5f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildBackspaceKey(colors),
            LayoutParams(0, dp(38), 1.5f)
        )
        root.addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(38)))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun renderEditingPanel(colors: ThemeColors) {
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            background = roundedDrawable(colors.panelBg, 10)
            setPadding(dp(4), dp(6), dp(4), dp(4))
        }
        val spacingPx = dp(settings.keySpacingDp)

        val rows = listOf(
            listOf(EditingAction.SELECT_ALL, EditingAction.CUT, EditingAction.COPY, EditingAction.PASTE),
            listOf(EditingAction.UNDO, EditingAction.REDO, EditingAction.LEFT, EditingAction.RIGHT),
            listOf(EditingAction.UP, EditingAction.DOWN, EditingAction.HOME, EditingAction.END)
        )

        rows.forEach { rowActions ->
            val row = createRowLayout(spacingPx, horizontalPaddingPx = 0)
            rowActions.forEachIndexed { idx, action ->
                val btn = buildTextKey(
                    label = action.label,
                    hint = null,
                    keyId = null,
                    isSpecial = false,
                    fontRole = KeyFontRole.ENGLISH,
                    colors = colors,
                    directShiftChar = null,
                    comboPopupOptions = emptyList(),
                    textSizeOverrideSp = 13f,
                    enablePreviewBubble = false,
                    onTap = { listener?.onEditingAction(action) }
                )
                row.addView(btn, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx < rowActions.lastIndex) marginEnd = spacingPx
                })
            }
            root.addView(row, weightedRowParams(spacingPx))
        }

        val bottomBar = createRowLayout(spacingPx, horizontalPaddingPx = 0)
        bottomBar.addView(
            buildTextKey(
                label = if (language == KeyboardLanguage.BENGALI) "কখ" else "ABC",
                hint = null,
                keyId = null,
                isSpecial = true,
                fontRole = if (language == KeyboardLanguage.BENGALI) KeyFontRole.BENGALI else KeyFontRole.ENGLISH,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = 14f,
                enablePreviewBubble = false,
                onTap = {
                    displayMode = DisplayPanelMode.NORMAL
                    render()
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildSpaceKey(
                label = if (language == KeyboardLanguage.BENGALI) "PROBHAT FERI" else "English",
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onArrowSwitch = { dir -> switchLanguage(dir) },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) switchLanguage(1)
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 4.5f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildBackspaceKey(colors),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildIconKey(
                iconRes = R.drawable.ic_enter,
                iconTint = colors.text,
                bgColor = colors.specialBg,
                colors = colors,
                contentDescription = "Enter",
                onTap = { listener?.onEnter() }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f)
        )
        root.addView(bottomBar, weightedRowParams(0))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    // ========== SHARED KEY & ROW BUILDERS ==========

    private fun buildShiftKey(colors: ThemeColors): View {
        val shiftBg = when (shiftState) {
            ShiftState.OFF -> colors.specialBg
            ShiftState.ON -> colors.activeBlue
            ShiftState.CAPS_LOCK -> colors.accent
        }
        val shiftIcon = if (shiftState == ShiftState.CAPS_LOCK) {
            R.drawable.ic_shift_filled
        } else {
            R.drawable.ic_shift
        }
        val shiftTint = if (shiftState == ShiftState.CAPS_LOCK) Color.BLACK else colors.text
        return buildIconKey(
            iconRes = shiftIcon,
            iconTint = shiftTint,
            bgColor = shiftBg,
            colors = colors,
            contentDescription = "Shift",
            onTap = {
                if (displayMode == DisplayPanelMode.NORMAL &&
                    listener?.onShiftSelectionCaseRequested() == true
                ) {
                    return@buildIconKey
                }
                toggleShift()
            },
            onLongPressAction = {
                if (displayMode != DisplayPanelMode.SYMBOL && settings.capsLockEnabled) {
                    shiftState = if (shiftState == ShiftState.CAPS_LOCK) {
                        ShiftState.OFF
                    } else {
                        ShiftState.CAPS_LOCK
                    }
                    render()
                }
            }
        )
    }

    private fun buildBackspaceKey(colors: ThemeColors): View {
        return buildIconKey(
            iconRes = R.drawable.ic_backspace,
            iconTint = colors.text,
            bgColor = colors.specialBg,
            colors = colors,
            contentDescription = "Backspace",
            repeatOnHold = true,
            isDeleteSound = true,
            onTap = { listener?.onBackspace() }
        )
    }

    private fun buildBottomRow(colors: ThemeColors, inSymbolMode: Boolean): LinearLayout {
        val spacingPx = dp(settings.keySpacingDp)
        val bottomRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
        val symToggleLabel = when {
            inSymbolMode && language == KeyboardLanguage.BENGALI -> "কখ"
            inSymbolMode -> "ABC"
            else -> "?১২৩"
        }

        bottomRow.addView(
            buildTextKey(
                label = symToggleLabel,
                hint = null,
                keyId = null,
                isSpecial = true,
                fontRole = if (language == KeyboardLanguage.BENGALI) KeyFontRole.BENGALI else KeyFontRole.ENGLISH,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = 14f,
                enablePreviewBubble = false,
                onTap = {
                    if (inSymbolMode) {
                        displayMode = DisplayPanelMode.NORMAL
                    } else {
                        displayMode = DisplayPanelMode.SYMBOL
                        activeSymbolCategory = if (settings.rememberLastSymbolCategory) {
                            settings.lastSymbolCategory
                        } else {
                            SymbolCategory.RECENT
                        }
                    }
                    shiftState = ShiftState.OFF
                    render()
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f).apply { marginEnd = spacingPx }
        )

        if (settings.languageKeyEnabled) {
            bottomRow.addView(
                buildIconKey(
                    iconRes = R.drawable.ic_language,
                    iconTint = colors.text,
                    bgColor = colors.specialBg,
                    colors = colors,
                    contentDescription = "Switch Language",
                    onTap = { switchLanguage(1) }
                ),
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = spacingPx }
            )
        }

        bottomRow.addView(
            buildTextKey(
                label = ",",
                hint = null,
                keyId = null,
                isSpecial = true,
                fontRole = KeyFontRole.ASCII_SYMBOL,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                enablePreviewBubble = true,
                onTap = { listener?.onCommitText(",") }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = spacingPx }
        )

        val spaceLabel = if (language == KeyboardLanguage.BENGALI) "PROBHAT FERI" else "English"
        bottomRow.addView(
            buildSpaceKey(
                label = spaceLabel,
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onArrowSwitch = { dir -> switchLanguage(dir) },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) {
                        switchLanguage(1)
                    }
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, if (settings.languageKeyEnabled) 4.5f else 5.5f)
                .apply { marginEnd = spacingPx }
        )

        val periodChar = if (language == KeyboardLanguage.BENGALI && !inSymbolMode) "।" else "."
        val periodAlt = if (periodChar == "।") "." else "।"
        bottomRow.addView(
            buildTextKey(
                label = periodChar,
                hint = periodAlt,
                keyId = null,
                isSpecial = true,
                fontRole = if (periodChar == "।") KeyFontRole.BENGALI else KeyFontRole.ASCII_SYMBOL,
                colors = colors,
                directShiftChar = periodAlt,
                comboPopupOptions = emptyList(),
                enablePreviewBubble = true,
                onTap = { listener?.onCommitText(periodChar) }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = spacingPx }
        )

        bottomRow.addView(
            buildIconKey(
                iconRes = R.drawable.ic_enter,
                iconTint = colors.text,
                bgColor = colors.specialBg,
                colors = colors,
                contentDescription = "Enter",
                isEnterSound = true,
                onTap = { listener?.onEnter() }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f)
        )

        return bottomRow
    }

    private fun weightedRowParams(bottomMarginPx: Int): LayoutParams {
        return LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = bottomMarginPx
        }
    }

    private fun createRowLayout(keySpacingPx: Int, horizontalPaddingPx: Int): LinearLayout {
        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(horizontalPaddingPx, 0, horizontalPaddingPx, 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = keySpacingPx
            }
        }
    }

    private fun buildTextKey(
        label: String,
        hint: String?,
        keyId: String?,
        isSpecial: Boolean,
        fontRole: KeyFontRole,
        colors: ThemeColors,
        directShiftChar: String?,
        comboPopupOptions: List<LongPressOption>,
        textSizeOverrideSp: Float? = null,
        enablePreviewBubble: Boolean = true,
        onTap: () -> Unit
    ): View {
        val baseColor = if (isSpecial) colors.specialBg else colors.keyBg
        val padPx = dp(settings.keyPaddingDp)
        val container = FrameLayout(context).apply {
            setPadding(padPx, padPx, padPx, padPx)
            background = roundedDrawable(baseColor, settings.cornerRadiusDp)
        }

        val defaultSp = when (fontRole) {
            KeyFontRole.BENGALI -> settings.bengaliFontSizeSp.toFloat()
            KeyFontRole.ENGLISH -> settings.englishFontSizeSp.toFloat()
            else -> settings.symbolSizeSp.toFloat()
        }

        val mainText = TextView(context).apply {
            text = label
            setTextColor(colors.text)
            typeface = fontManager.resolveTypeface(label, fontRole, settings.keyFontWeight.weight)
            setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                textSizeOverrideSp ?: if (isSpecial) defaultSp.coerceAtMost(17f) else defaultSp
            )
            gravity = Gravity.CENTER
            includeFontPadding = fontRole == KeyFontRole.BENGALI
        }
        container.addView(
            mainText,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        if (!hint.isNullOrEmpty()) {
            val hintRole = if (hint.any { it in '\u0980'..'\u09FF' }) KeyFontRole.BENGALI else symbolFontRole(hint)
            val hintView = TextView(context).apply {
                text = hint
                setTextColor(colors.muted)
                typeface = fontManager.resolveTypeface(hint, hintRole, 400)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                includeFontPadding = hintRole == KeyFontRole.BENGALI
            }
            container.addView(
                hintView,
                FrameLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                ).apply {
                    topMargin = dp(1)
                    marginEnd = dp(3)
                }
            )
        }

        if (!keyId.isNullOrEmpty()) {
            val idView = TextView(context).apply {
                text = keyId
                setTextColor(colors.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
                includeFontPadding = false
            }
            container.addView(
                idView,
                FrameLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.START
                ).apply {
                    marginStart = dp(3)
                }
            )
        }

        attachKeyTouchHandler(
            view = container,
            normalBg = baseColor,
            pressedBg = colors.activeBlue,
            repeatOnHold = false,
            previewLabel = if (enablePreviewBubble) label else null,
            previewRole = fontRole,
            directShiftChar = directShiftChar,
            comboPopupOptions = comboPopupOptions,
            colors = colors,
            onTap = onTap
        )
        return container
    }

    private fun buildIconKey(
        iconRes: Int,
        iconTint: Int,
        bgColor: Int,
        colors: ThemeColors,
        contentDescription: String,
        repeatOnHold: Boolean = false,
        isDeleteSound: Boolean = false,
        isEnterSound: Boolean = false,
        onLongPressAction: (() -> Unit)? = null,
        onTap: () -> Unit
    ): View {
        val container = FrameLayout(context).apply {
            background = roundedDrawable(bgColor, settings.cornerRadiusDp)
            this.contentDescription = contentDescription
        }
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(iconTint)
        }
        container.addView(icon, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))

        attachKeyTouchHandler(
            view = container,
            normalBg = bgColor,
            pressedBg = colors.activeBlue,
            repeatOnHold = repeatOnHold,
            previewLabel = null,
            previewRole = KeyFontRole.ENGLISH,
            directShiftChar = null,
            comboPopupOptions = emptyList(),
            colors = colors,
            isDeleteSound = isDeleteSound,
            isEnterSound = isEnterSound,
            onLongPressAction = onLongPressAction,
            onTap = onTap
        )
        return container
    }

    /**
     * Spacebar supporting center Space tap, optional left/right Language Switch Arrows,
     * and horizontal swipe language switching.
     */
    private fun buildSpaceKey(
        label: String,
        colors: ThemeColors,
        onTap: () -> Unit,
        onArrowSwitch: (direction: Int) -> Unit,
        onHorizontalSwipe: () -> Unit
    ): View {
        if (!settings.languageArrowsVisible) {
            return buildPlainSpaceArea(
                label = label,
                colors = colors,
                onTap = onTap,
                onHorizontalSwipe = onHorizontalSwipe
            )
        }

        val container = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
        }

        val leftArrow = TextView(context).apply {
            text = "←"
            setTextColor(colors.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            contentDescription = "Previous Language"
            minimumWidth = dp(34)
            setOnClickListener {
                performKeyFeedback(this)
                onArrowSwitch(-1)
            }
        }
        container.addView(leftArrow, LayoutParams(dp(36), LayoutParams.MATCH_PARENT))

        val centerSpace = buildPlainSpaceArea(
            label = label,
            colors = colors,
            withBackground = false,
            onTap = onTap,
            onHorizontalSwipe = onHorizontalSwipe
        )
        container.addView(centerSpace, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val rightArrow = TextView(context).apply {
            text = "→"
            setTextColor(colors.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            contentDescription = "Next Language"
            minimumWidth = dp(34)
            setOnClickListener {
                performKeyFeedback(this)
                onArrowSwitch(1)
            }
        }
        container.addView(rightArrow, LayoutParams(dp(36), LayoutParams.MATCH_PARENT))

        return container
    }

    private fun buildPlainSpaceArea(
        label: String,
        colors: ThemeColors,
        withBackground: Boolean = true,
        onTap: () -> Unit,
        onHorizontalSwipe: () -> Unit
    ): View {
        val container = FrameLayout(context).apply {
            if (withBackground) {
                background = roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
            }
        }
        val tv = TextView(context).apply {
            text = label
            setTextColor(colors.muted)
            typeface = fontManager.resolveTypeface(label, KeyFontRole.ENGLISH, settings.keyFontWeight.weight)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        container.addView(tv, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        var downX = 0f
        var swiped = false
        val swipeThreshold = dp(36)

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dismissPopups()
                    downX = event.x
                    swiped = false
                    v.background = roundedDrawable(colors.activeBlue, settings.cornerRadiusDp)
                    performKeyFeedback(v, AudioManager.FX_KEYPRESS_SPACEBAR)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!swiped && abs(event.x - downX) > swipeThreshold) {
                        swiped = true
                        onHorizontalSwipe()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.background = if (withBackground) {
                        roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
                    } else {
                        null
                    }
                    if (!swiped) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.background = if (withBackground) {
                        roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
                    } else {
                        null
                    }
                    true
                }
                else -> false
            }
        }
        return container
    }

    private fun attachKeyTouchHandler(
        view: View,
        normalBg: Int,
        pressedBg: Int,
        repeatOnHold: Boolean,
        previewLabel: String?,
        previewRole: KeyFontRole,
        directShiftChar: String?,
        comboPopupOptions: List<LongPressOption>,
        colors: ThemeColors,
        isDeleteSound: Boolean = false,
        isEnterSound: Boolean = false,
        onLongPressAction: (() -> Unit)? = null,
        onTap: () -> Unit
    ) {
        var longPressFired = false
        var pointerCancelled = false
        var downX = 0f
        var downY = 0f
        val cancelSlop = dp(24)

        val hasComboPopup = comboPopupOptions.isNotEmpty()
        val hasDirectShift = !hasComboPopup && !directShiftChar.isNullOrEmpty() && settings.directShiftLongPressEnabled
        val canLongPress = onLongPressAction != null || hasComboPopup || hasDirectShift

        val longPressRunnable = Runnable {
            if (pointerCancelled) return@Runnable
            longPressFired = true
            dismissPreviewBubble()
            performKeyFeedback(view)
            when {
                onLongPressAction != null -> onLongPressAction()
                hasComboPopup -> showDeveloperComboPopup(view, comboPopupOptions, colors)
                hasDirectShift && directShiftChar != null -> {
                    if (displayMode == DisplayPanelMode.SYMBOL) {
                        listener?.onCommitSymbol(directShiftChar)
                    } else {
                        listener?.onCommitText(directShiftChar)
                    }
                }
            }
        }

        val repeatRunnable = object : Runnable {
            override fun run() {
                if (pointerCancelled) return
                onTap()
                handler.postDelayed(this, 70L)
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activePopup?.dismiss()
                    activePopup = null
                    longPressFired = false
                    pointerCancelled = false
                    downX = event.x
                    downY = event.y
                    v.background = roundedDrawable(pressedBg, settings.cornerRadiusDp)
                    val soundType = when {
                        isDeleteSound -> AudioManager.FX_KEYPRESS_DELETE
                        isEnterSound -> AudioManager.FX_KEYPRESS_RETURN
                        else -> AudioManager.FX_KEYPRESS_STANDARD
                    }
                    performKeyFeedback(v, soundType)

                    if (settings.previewBubbleEnabled && !previewLabel.isNullOrEmpty()) {
                        showPreviewBubble(v, previewLabel, previewRole, colors)
                    }

                    if (repeatOnHold) {
                        onTap()
                        handler.postDelayed(repeatRunnable, 400L)
                    } else if (canLongPress) {
                        handler.postDelayed(longPressRunnable, settings.longPressDelayMs.toLong())
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!pointerCancelled) {
                        val movedFar = abs(event.x - downX) > cancelSlop || abs(event.y - downY) > cancelSlop
                        val leftBounds = event.x < 0 || event.x > v.width || event.y < 0 || event.y > v.height
                        if (movedFar || leftBounds) {
                            pointerCancelled = true
                            handler.removeCallbacks(longPressRunnable)
                            handler.removeCallbacks(repeatRunnable)
                            dismissPreviewBubble()
                            v.background = roundedDrawable(normalBg, settings.cornerRadiusDp)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(repeatRunnable)
                    v.background = roundedDrawable(normalBg, settings.cornerRadiusDp)
                    schedulePreviewDismiss()
                    if (!repeatOnHold && !longPressFired && !pointerCancelled) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    pointerCancelled = true
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(repeatRunnable)
                    dismissPreviewBubble()
                    v.background = roundedDrawable(normalBg, settings.cornerRadiusDp)
                    true
                }
                else -> false
            }
        }
    }

    private fun showPreviewBubble(
        anchor: View,
        label: String,
        role: KeyFontRole,
        colors: ThemeColors
    ) {
        if (anchor.windowToken == null) return
        handler.removeCallbacks(dismissPreviewRunnable)

        val tv = previewTextView ?: TextView(context).apply {
            gravity = Gravity.CENTER
            includeFontPadding = true
        }.also { previewTextView = it }

        tv.text = label
        tv.setTextColor(colors.text)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.previewBubbleTextSizeSp.toFloat())
        tv.typeface = fontManager.resolveTypeface(label, role, settings.keyFontWeight.weight)
        tv.setPadding(dp(12), dp(6), dp(12), dp(6))
        tv.background = GradientDrawable().apply {
            setColor(colors.specialBg)
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), colors.accent)
        }

        val bubbleWidth = maxOf(anchor.width + dp(14), dp(48))
        val bubbleHeight = maxOf(anchor.height + dp(14), dp(52))

        val popup = previewPopup ?: PopupWindow(
            tv,
            bubbleWidth,
            bubbleHeight,
            false
        ).apply {
            isTouchable = false
            isFocusable = false
            isOutsideTouchable = false
            elevation = dp(8).toFloat()
        }.also { previewPopup = it }

        val anchorLoc = IntArray(2)
        anchor.getLocationInWindow(anchorLoc)
        val screenWidth = resources.displayMetrics.widthPixels
        val centeredX = anchorLoc[0] + (anchor.width / 2) - (bubbleWidth / 2)
        val clampedX = centeredX.coerceIn(dp(4), (screenWidth - bubbleWidth - dp(4)).coerceAtLeast(dp(4)))
        val dx = clampedX - anchorLoc[0]
        val dy = -(anchor.height + bubbleHeight + dp(settings.previewBubbleVerticalOffsetDp))

        previewShownAtMs = SystemClock.uptimeMillis()
        runCatching {
            if (popup.isShowing) {
                popup.update(anchor, dx, dy, bubbleWidth, bubbleHeight)
            } else {
                popup.width = bubbleWidth
                popup.height = bubbleHeight
                popup.showAsDropDown(anchor, dx, dy)
            }
        }
    }

    private fun schedulePreviewDismiss() {
        handler.removeCallbacks(dismissPreviewRunnable)
        val elapsed = SystemClock.uptimeMillis() - previewShownAtMs
        val remaining = (settings.previewBubbleDurationMs - elapsed).coerceAtLeast(0L)
        if (remaining <= 16L) {
            dismissPreviewBubble()
        } else {
            handler.postDelayed(dismissPreviewRunnable, remaining)
        }
    }

    private fun showDeveloperComboPopup(
        anchor: View,
        options: List<LongPressOption>,
        colors: ThemeColors
    ) {
        if (options.isEmpty()) return
        dismissPopups()

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                setColor(colors.specialBg)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), colors.accent)
            }
        }

        options.forEachIndexed { index, option ->
            val btn = TextView(context).apply {
                text = option.label
                setTextColor(colors.text)
                typeface = fontManager.resolveTypeface(
                    option.label,
                    symbolFontRole(option.label),
                    settings.keyFontWeight.weight
                )
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (option.label.length > 2) 15f else 19f)
                gravity = Gravity.CENTER
                minWidth = dp(40)
                height = dp(44)
                setPadding(dp(10), 0, dp(10), 0)
                background = roundedDrawable(colors.keyBg, 7)
                setOnClickListener {
                    performKeyFeedback(this)
                    when (option) {
                        is LongPressOption.Text -> listener?.onCommitText(option.text)
                        is LongPressOption.Pair -> listener?.onCommitPair(option.open, option.close)
                    }
                    dismissPopups()
                }
            }
            row.addView(
                btn,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    if (index < options.lastIndex) marginEnd = dp(4)
                }
            )
        }

        row.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )

        val popup = PopupWindow(
            row,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            elevation = dp(6).toFloat()
        }

        val anchorLoc = IntArray(2)
        anchor.getLocationInWindow(anchorLoc)
        val screenWidth = resources.displayMetrics.widthPixels
        val xCenter = anchorLoc[0] + (anchor.width / 2) - (row.measuredWidth / 2)
        val clampedX = xCenter.coerceIn(dp(4), (screenWidth - row.measuredWidth - dp(4)).coerceAtLeast(dp(4)))
        val yOffset = -(anchor.height + row.measuredHeight + dp(8))

        popup.showAsDropDown(anchor, clampedX - anchorLoc[0], yOffset)
        activePopup = popup
    }

    private fun symbolFontRole(symbol: String): KeyFontRole {
        if (symbol.any { it in '\u0980'..'\u09FF' }) return KeyFontRole.BENGALI
        val isPureAscii = symbol.all { it.code in 0x20..0x7E }
        return if (isPureAscii) KeyFontRole.ASCII_SYMBOL else KeyFontRole.UNICODE_SYMBOL
    }

    private fun buildPanelNavButton(label: String, colors: ThemeColors, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundedDrawable(colors.keyBg, 7)
            setOnClickListener {
                performKeyFeedback(this)
                onClick()
            }
        }
    }

    private fun buildEmptyMessage(msg: String, colors: ThemeColors): TextView {
        return TextView(context).apply {
            text = msg
            setTextColor(colors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(28), dp(16), dp(28))
        }
    }

    private fun toggleShift() {
        shiftState = if (displayMode == DisplayPanelMode.SYMBOL) {
            if (shiftState == ShiftState.OFF) ShiftState.ON else ShiftState.OFF
        } else {
            when (shiftState) {
                ShiftState.OFF -> ShiftState.ON
                ShiftState.ON -> if (settings.capsLockEnabled) ShiftState.CAPS_LOCK else ShiftState.OFF
                ShiftState.CAPS_LOCK -> ShiftState.OFF
            }
        }
        render()
    }

    private fun afterCharacterTap() {
        if (settings.autoShiftReset && shiftState == ShiftState.ON && displayMode == DisplayPanelMode.NORMAL) {
            shiftState = ShiftState.OFF
            render()
        }
    }

    private fun switchLanguage(direction: Int = 1) {
        val seq = settings.availableLanguageOrder.sequence
        val currentIdx = seq.indexOf(language).coerceAtLeast(0)
        val nextIdx = (currentIdx + direction + seq.size) % seq.size
        val next = seq[nextIdx]
        setLanguage(next)
        listener?.onLanguageChanged(next)
    }

    private fun performKeyFeedback(
        view: View,
        soundEffect: Int = AudioManager.FX_KEYPRESS_STANDARD
    ) {
        if (settings.hapticFeedbackEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (settings.keypressSoundEnabled) {
            runCatching { audioManager?.playSoundEffect(soundEffect) }
        }
    }

    private fun roundedDrawable(color: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
