package com.probhatferi.ime.keyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.probhatferi.ime.R
import com.probhatferi.ime.data.BracketPairMode
import com.probhatferi.ime.data.KeyboardLanguage
import com.probhatferi.ime.data.KeyboardSettings
import com.probhatferi.ime.data.KeyboardThemeMode
import com.probhatferi.ime.data.LongPressOption
import com.probhatferi.ime.data.ShiftState
import com.probhatferi.ime.layout.Bijoy52Mapping
import com.probhatferi.ime.layout.EnglishLayout
import com.probhatferi.ime.layout.SymbolLayout
import kotlin.math.abs

class ProbhatKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onCommitText(text: String)
        fun onCommitPair(open: String, close: String)
        fun onBackspace()
        fun onEnter()
        fun onLanguageChanged(language: KeyboardLanguage)
        fun onThemeToggleRequested(newMode: KeyboardThemeMode)
        fun onOpenSettings()
    }

    private data class ThemeColors(
        val kbBg: Int,
        val keyBg: Int,
        val specialBg: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val activeBlue: Int
    )

    private var listener: Listener? = null
    private var settings: KeyboardSettings = KeyboardSettings()
    private var language: KeyboardLanguage = KeyboardLanguage.BENGALI
    private var shiftState: ShiftState = ShiftState.OFF
    private var symbolMode: Boolean = false
    private var showMoreInfoDrawer: Boolean = false
    private var isSystemDark: Boolean = true

    private val handler = Handler(Looper.getMainLooper())
    private var activePopup: PopupWindow? = null

    private val toolbarContainer = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val infoDrawerContainer = ScrollView(context).apply {
        visibility = View.GONE
    }
    private val keysContainer = LinearLayout(context).apply {
        orientation = VERTICAL
    }

    init {
        orientation = VERTICAL
        setPadding(dp(4), dp(6), dp(4), dp(8))
        addView(
            toolbarContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
        addView(
            infoDrawerContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(150)).apply {
                setMargins(dp(4), dp(2), dp(4), dp(6))
            }
        )
        addView(
            keysContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
        render()
    }

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    fun updateSettings(newSettings: KeyboardSettings, systemDark: Boolean) {
        val prevDefaultLang = settings.defaultLanguage
        settings = newSettings
        isSystemDark = systemDark
        if (prevDefaultLang != newSettings.defaultLanguage) {
            language = newSettings.defaultLanguage
        }
        render()
    }

    fun setLanguage(newLanguage: KeyboardLanguage) {
        if (language != newLanguage) {
            language = newLanguage
            shiftState = ShiftState.OFF
            symbolMode = false
            render()
        }
    }

    fun getLanguage(): KeyboardLanguage = language

    fun isSymbolMode(): Boolean = symbolMode

    fun setCapsLockActive(active: Boolean) {
        shiftState = if (active) ShiftState.CAPS_LOCK else ShiftState.OFF
        render()
    }

    fun dismissPopups() {
        activePopup?.dismiss()
        activePopup = null
    }

    private fun resolveColors(): ThemeColors {
        val useDark = when (settings.themeMode) {
            KeyboardThemeMode.DARK -> true
            KeyboardThemeMode.LIGHT -> false
            KeyboardThemeMode.SYSTEM -> isSystemDark
        }
        return if (useDark) {
            ThemeColors(
                kbBg = Color.parseColor("#2A2D31"),
                keyBg = Color.parseColor("#3D4147"),
                specialBg = Color.parseColor("#33373C"),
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
                text = Color.parseColor("#111316"),
                muted = Color.parseColor("#56606B"),
                accent = Color.parseColor("#0A8AA8"),
                activeBlue = Color.parseColor("#2F7BF5")
            )
        }
    }

    private fun render() {
        dismissPopups()
        val colors = resolveColors()
        setBackgroundColor(colors.kbBg)

        renderToolbar(colors)
        renderInfoDrawer(colors)
        renderKeyRows(colors)
    }

    private fun renderToolbar(colors: ThemeColors) {
        toolbarContainer.visibility = if (settings.toolbarVisible) View.VISIBLE else View.GONE
        toolbarContainer.removeAllViews()
        if (!settings.toolbarVisible) return

        toolbarContainer.setPadding(dp(4), dp(2), dp(4), dp(6))

        val items = listOf(
            Triple(R.drawable.ic_symbols, context.getString(R.string.toolbar_symbols)) {
                symbolMode = !symbolMode
                shiftState = ShiftState.OFF
                render()
            },
            Triple(R.drawable.ic_language, context.getString(R.string.toolbar_language)) {
                switchLanguage()
            },
            Triple(R.drawable.ic_theme, context.getString(R.string.toolbar_theme)) {
                val nextTheme = if (settings.themeMode == KeyboardThemeMode.LIGHT) {
                    KeyboardThemeMode.DARK
                } else {
                    KeyboardThemeMode.LIGHT
                }
                listener?.onThemeToggleRequested(nextTheme)
            },
            Triple(R.drawable.ic_settings, context.getString(R.string.toolbar_settings)) {
                listener?.onOpenSettings()
            },
            Triple(R.drawable.ic_more, context.getString(R.string.toolbar_more)) {
                showMoreInfoDrawer = !showMoreInfoDrawer
                render()
            }
        )

        items.forEachIndexed { index, (iconRes, desc, action) ->
            val isHighlighted = (index == 0 && symbolMode) || (index == 4 && showMoreInfoDrawer)
            val btn = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(6), dp(8), dp(6))
                background = roundedDrawable(
                    color = if (isHighlighted) colors.keyBg else Color.TRANSPARENT,
                    radiusDp = 8
                )
                contentDescription = desc
                setOnClickListener {
                    performHapticIfEnabled(this)
                    action()
                }
            }
            val iv = ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(colors.accent)
            }
            btn.addView(iv, LayoutParams(dp(20), dp(20)))
            toolbarContainer.addView(btn, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun renderInfoDrawer(colors: ThemeColors) {
        infoDrawerContainer.visibility = if (showMoreInfoDrawer) View.VISIBLE else View.GONE
        if (!showMoreInfoDrawer) return

        infoDrawerContainer.removeAllViews()
        infoDrawerContainer.background = roundedDrawable(colors.specialBg, 10)
        val tv = TextView(context).apply {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextColor(colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            text = buildString {
                append("PROBHAT FERI · Phase 1 Mapping Audit\n")
                append("Language: ${if (language == KeyboardLanguage.BENGALI) "বাংলা (Bijoy 52)" else "English (QWERTY)"}\n")
                append("Unverified keys (need confirmation):\n")
                Bijoy52Mapping.UNVERIFIED_ITEMS.forEach { item ->
                    append("• $item\n")
                }
            }
        }
        infoDrawerContainer.addView(tv)
    }

    private fun renderKeyRows(colors: ThemeColors) {
        keysContainer.removeAllViews()
        val shifted = shiftState != ShiftState.OFF
        val keySpacingPx = dp(settings.keySpacingDp)
        val keyHeightPx = dp(settings.keyHeightDp)

        // Number Row
        if (settings.numberRowEnabled) {
            val numRow = createRowLayout(keySpacingPx, horizontalPaddingPx = 0)
            for (i in 0 until 10) {
                val bnDigit = Bijoy52Mapping.BENGALI_DIGITS[i]
                val enDigit = EnglishLayout.DIGITS_NORMAL[i]
                val enShift = EnglishLayout.DIGITS_SHIFT[i]

                val primary = when {
                    symbolMode && language == KeyboardLanguage.BENGALI -> bnDigit
                    symbolMode -> enDigit
                    language == KeyboardLanguage.BENGALI -> bnDigit
                    shifted -> enShift
                    else -> enDigit
                }
                val lpOptions = if (language == KeyboardLanguage.ENGLISH && !symbolMode) {
                    val alt = if (shifted) enDigit else enShift
                    listOf(LongPressOption.Text(alt))
                } else {
                    emptyList()
                }
                numRow.addView(
                    buildTextKey(
                        label = primary,
                        hint = null,
                        keyId = null,
                        isSpecial = true,
                        colors = colors,
                        longPressOptions = lpOptions,
                        onTap = {
                            listener?.onCommitText(primary)
                            afterCharacterTap()
                        }
                    ),
                    LayoutParams(0, keyHeightPx, 1f).apply {
                        if (i < 9) marginEnd = keySpacingPx
                    }
                )
            }
            keysContainer.addView(numRow)
        }

        // 3 Alpha / Symbol Rows
        Bijoy52Mapping.ALL_ROWS.forEachIndexed { rowIndex, rowCodes ->
            val padPx = if (rowIndex == 1) dp(16) else 0
            val rowLayout = createRowLayout(keySpacingPx, horizontalPaddingPx = padPx)

            if (rowIndex == 2) {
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
                rowLayout.addView(
                    buildIconKey(
                        iconRes = shiftIcon,
                        iconTint = shiftTint,
                        bgColor = shiftBg,
                        colors = colors,
                        contentDescription = "Shift",
                        onTap = { toggleShift() },
                        onLongPressAction = {
                            if (!symbolMode && settings.capsLockEnabled) {
                                shiftState = if (shiftState == ShiftState.CAPS_LOCK) {
                                    ShiftState.OFF
                                } else {
                                    ShiftState.CAPS_LOCK
                                }
                                render()
                            }
                        }
                    ),
                    LayoutParams(0, keyHeightPx, 1.5f).apply {
                        marginEnd = keySpacingPx
                    }
                )
            }

            rowCodes.forEachIndexed { colIndex, code ->
                val view = if (symbolMode) {
                    val normalChar = SymbolLayout.NORMAL_ROWS[rowIndex][colIndex]
                    val shiftChar = SymbolLayout.SHIFT_ROWS[rowIndex][colIndex]
                    val current = if (shifted) shiftChar else normalChar
                    val hint = if (shifted) normalChar else shiftChar
                    val lpOptions = SymbolLayout.longPressOptionsFor(
                        symbol = current,
                        oppositeLayerSymbol = hint,
                        includeDevCombos = settings.developerCombosEnabled,
                        includePairs = settings.bracketPairMode != BracketPairMode.OFF,
                        isShiftLayer = shifted
                    )
                    buildTextKey(
                        label = current,
                        hint = hint,
                        keyId = null,
                        isSpecial = false,
                        colors = colors,
                        longPressOptions = lpOptions,
                        onTap = {
                            listener?.onCommitText(current)
                        }
                    )
                } else if (language == KeyboardLanguage.BENGALI) {
                    val mapping = Bijoy52Mapping.KEYS.getValue(code)
                    val rawChar = if (shifted) mapping.shift else mapping.base
                    val rawHint = if (shifted) mapping.base else mapping.shift
                    val lpList = buildList {
                        add(LongPressOption.Text(rawHint, Bijoy52Mapping.displayLabel(rawHint)))
                        mapping.longPress.forEach { lp ->
                            add(LongPressOption.Text(lp, Bijoy52Mapping.displayLabel(lp)))
                        }
                    }.distinctBy { (it as LongPressOption.Text).text }
                        .filter { (it as LongPressOption.Text).text != rawChar }

                    buildTextKey(
                        label = Bijoy52Mapping.displayLabel(rawChar),
                        hint = Bijoy52Mapping.displayLabel(rawHint),
                        keyId = if (settings.showKeyIds) mapping.id else null,
                        isSpecial = false,
                        colors = colors,
                        longPressOptions = lpList,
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
                    val variants = EnglishLayout.LONG_PRESS_VARIANTS[lower].orEmpty()
                    val lpList = buildList {
                        add(LongPressOption.Text(hint))
                        variants.forEach { v ->
                            val value = if (shifted) v.uppercase() else v
                            add(LongPressOption.Text(value))
                        }
                    }.distinctBy { (it as LongPressOption.Text).text }
                        .filter { (it as LongPressOption.Text).text != current }

                    buildTextKey(
                        label = current,
                        hint = hint,
                        keyId = if (settings.showKeyIds) lower else null,
                        isSpecial = false,
                        colors = colors,
                        longPressOptions = lpList,
                        onTap = {
                            listener?.onCommitText(current)
                            afterCharacterTap()
                        }
                    )
                }

                rowLayout.addView(
                    view,
                    LayoutParams(0, keyHeightPx, 1f).apply {
                        if (colIndex < rowCodes.lastIndex || rowIndex == 2) {
                            marginEnd = keySpacingPx
                        }
                    }
                )
            }

            if (rowIndex == 2) {
                rowLayout.addView(
                    buildIconKey(
                        iconRes = R.drawable.ic_backspace,
                        iconTint = colors.text,
                        bgColor = colors.specialBg,
                        colors = colors,
                        contentDescription = "Backspace",
                        repeatOnHold = true,
                        onTap = { listener?.onBackspace() }
                    ),
                    LayoutParams(0, keyHeightPx, 1.5f)
                )
            }

            keysContainer.addView(rowLayout)
        }

        // Bottom Row
        val bottomRow = createRowLayout(keySpacingPx, horizontalPaddingPx = 0)
        val symToggleLabel = when {
            symbolMode && language == KeyboardLanguage.BENGALI -> "কখ"
            symbolMode -> "ABC"
            else -> "?১২৩"
        }
        bottomRow.addView(
            buildTextKey(
                label = symToggleLabel,
                hint = null,
                keyId = null,
                isSpecial = true,
                colors = colors,
                longPressOptions = emptyList(),
                textSizeOverrideSp = 14f,
                onTap = {
                    symbolMode = !symbolMode
                    shiftState = ShiftState.OFF
                    render()
                }
            ),
            LayoutParams(0, keyHeightPx, 1.5f).apply { marginEnd = keySpacingPx }
        )

        if (settings.languageKeyEnabled) {
            bottomRow.addView(
                buildIconKey(
                    iconRes = R.drawable.ic_language,
                    iconTint = colors.text,
                    bgColor = colors.specialBg,
                    colors = colors,
                    contentDescription = "Switch Language",
                    onTap = { switchLanguage() }
                ),
                LayoutParams(0, keyHeightPx, 1f).apply { marginEnd = keySpacingPx }
            )
        }

        bottomRow.addView(
            buildTextKey(
                label = ",",
                hint = null,
                keyId = null,
                isSpecial = true,
                colors = colors,
                longPressOptions = emptyList(),
                onTap = { listener?.onCommitText(",") }
            ),
            LayoutParams(0, keyHeightPx, 1f).apply { marginEnd = keySpacingPx }
        )

        val spaceLabel = if (language == KeyboardLanguage.BENGALI) "প্রভাত ফেরী" else "English"
        bottomRow.addView(
            buildSpaceKey(
                label = spaceLabel,
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) {
                        switchLanguage()
                    }
                }
            ),
            LayoutParams(0, keyHeightPx, 4.5f).apply { marginEnd = keySpacingPx }
        )

        val periodChar = if (language == KeyboardLanguage.BENGALI && !symbolMode) "।" else "."
        bottomRow.addView(
            buildTextKey(
                label = periodChar,
                hint = if (periodChar == "।") "." else "।",
                keyId = null,
                isSpecial = true,
                colors = colors,
                longPressOptions = listOf(LongPressOption.Text(if (periodChar == "।") "." else "।")),
                onTap = { listener?.onCommitText(periodChar) }
            ),
            LayoutParams(0, keyHeightPx, 1f).apply { marginEnd = keySpacingPx }
        )

        bottomRow.addView(
            buildIconKey(
                iconRes = R.drawable.ic_enter,
                iconTint = colors.text,
                bgColor = colors.specialBg,
                colors = colors,
                contentDescription = "Enter",
                onTap = { listener?.onEnter() }
            ),
            LayoutParams(0, keyHeightPx, 1.5f)
        )

        keysContainer.addView(bottomRow)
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
        colors: ThemeColors,
        longPressOptions: List<LongPressOption>,
        textSizeOverrideSp: Float? = null,
        onTap: () -> Unit
    ): View {
        val baseColor = if (isSpecial) colors.specialBg else colors.keyBg
        val container = android.widget.FrameLayout(context).apply {
            background = roundedDrawable(baseColor, settings.cornerRadiusDp)
        }

        val mainText = TextView(context).apply {
            text = label
            setTextColor(colors.text)
            setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                textSizeOverrideSp ?: if (isSpecial) 16f else settings.fontSizeSp.toFloat()
            )
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        container.addView(
            mainText,
            android.widget.FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )

        if (!hint.isNullOrEmpty()) {
            val hintView = TextView(context).apply {
                text = hint
                setTextColor(colors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.keyHintSizeSp.toFloat())
                includeFontPadding = false
            }
            container.addView(
                hintView,
                android.widget.FrameLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                ).apply {
                    topMargin = dp(2)
                    marginEnd = dp(4)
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
                android.widget.FrameLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.START
                ).apply {
                    bottomMargin = dp(1)
                    marginStart = dp(4)
                }
            )
        }

        attachKeyTouchHandler(
            view = container,
            normalBg = baseColor,
            pressedBg = colors.activeBlue,
            repeatOnHold = false,
            longPressOptions = longPressOptions,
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
        onLongPressAction: (() -> Unit)? = null,
        onTap: () -> Unit
    ): View {
        val container = android.widget.FrameLayout(context).apply {
            background = roundedDrawable(bgColor, settings.cornerRadiusDp)
            this.contentDescription = contentDescription
        }
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(iconTint)
        }
        container.addView(
            icon,
            android.widget.FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
        )

        attachKeyTouchHandler(
            view = container,
            normalBg = bgColor,
            pressedBg = colors.activeBlue,
            repeatOnHold = repeatOnHold,
            longPressOptions = emptyList(),
            colors = colors,
            onLongPressAction = onLongPressAction,
            onTap = onTap
        )
        return container
    }

    private fun buildSpaceKey(
        label: String,
        colors: ThemeColors,
        onTap: () -> Unit,
        onHorizontalSwipe: () -> Unit
    ): View {
        val container = android.widget.FrameLayout(context).apply {
            background = roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
        }
        val tv = TextView(context).apply {
            text = label
            setTextColor(colors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
        }
        container.addView(
            tv,
            android.widget.FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )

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
                    performHapticIfEnabled(v)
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
                    v.background = roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
                    if (!swiped) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.background = roundedDrawable(colors.keyBg, settings.cornerRadiusDp)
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
        longPressOptions: List<LongPressOption>,
        colors: ThemeColors,
        onLongPressAction: (() -> Unit)? = null,
        onTap: () -> Unit
    ) {
        var longPressFired = false
        var downX = 0f
        var downY = 0f
        val cancelSlop = dp(24)

        val longPressRunnable = Runnable {
            longPressFired = true
            if (onLongPressAction != null) {
                performHapticIfEnabled(view)
                onLongPressAction()
            } else if (settings.longPressEnabled && longPressOptions.isNotEmpty()) {
                performHapticIfEnabled(view)
                showLongPressPopup(view, longPressOptions, colors)
            }
        }

        val repeatRunnable = object : Runnable {
            override fun run() {
                onTap()
                handler.postDelayed(this, 70L)
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dismissPopups()
                    longPressFired = false
                    downX = event.x
                    downY = event.y
                    v.background = roundedDrawable(pressedBg, settings.cornerRadiusDp)
                    performHapticIfEnabled(v)

                    if (repeatOnHold) {
                        onTap()
                        handler.postDelayed(repeatRunnable, 400L)
                    } else if (onLongPressAction != null || (settings.longPressEnabled && longPressOptions.isNotEmpty())) {
                        handler.postDelayed(longPressRunnable, settings.longPressDelayMs.toLong())
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.x - downX) > cancelSlop || abs(event.y - downY) > cancelSlop) {
                        handler.removeCallbacks(longPressRunnable)
                        handler.removeCallbacks(repeatRunnable)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(repeatRunnable)
                    v.background = roundedDrawable(normalBg, settings.cornerRadiusDp)
                    if (!repeatOnHold && !longPressFired) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(repeatRunnable)
                    v.background = roundedDrawable(normalBg, settings.cornerRadiusDp)
                    true
                }
                else -> false
            }
        }
    }

    private fun showLongPressPopup(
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
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (option.label.length > 2) 15f else 19f)
                gravity = Gravity.CENTER
                minWidth = dp(40)
                height = dp(44)
                setPadding(dp(10), 0, dp(10), 0)
                background = roundedDrawable(colors.keyBg, 7)
                setOnClickListener {
                    performHapticIfEnabled(this)
                    when (option) {
                        is LongPressOption.Text -> listener?.onCommitText(option.text)
                        is LongPressOption.Pair -> listener?.onCommitPair(option.open, option.close)
                    }
                    dismissPopups()
                    if (shiftState == ShiftState.ON && !symbolMode) {
                        shiftState = ShiftState.OFF
                        render()
                    }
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

    private fun toggleShift() {
        shiftState = if (symbolMode) {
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
        if (settings.autoShiftReset && shiftState == ShiftState.ON && !symbolMode) {
            shiftState = ShiftState.OFF
            render()
        }
    }

    private fun switchLanguage() {
        val next = if (language == KeyboardLanguage.BENGALI) {
            KeyboardLanguage.ENGLISH
        } else {
            KeyboardLanguage.BENGALI
        }
        setLanguage(next)
        listener?.onLanguageChanged(next)
    }

    private fun performHapticIfEnabled(view: View) {
        if (settings.hapticFeedbackEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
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
