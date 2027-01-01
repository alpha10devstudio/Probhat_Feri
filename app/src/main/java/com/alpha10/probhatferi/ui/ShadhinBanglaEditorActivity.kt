package com.alpha10.probhatferi.ui

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.ResolvedThemePalette
import com.alpha10.probhatferi.data.ThemePaletteResolver
import com.alpha10.probhatferi.databinding.ActivityShadhinBanglaEditorBinding
import com.alpha10.probhatferi.keyboard.FontManager
import com.alpha10.probhatferi.keyboard.KeyFontRole
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.LayoutManager
import com.alpha10.probhatferi.layout.shadhin.CustomBanglaLayout
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaCharacters
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaRepository
import com.alpha10.probhatferi.settings.SettingsRepository
import com.alpha10.probhatferi.typing.UnicodeComposer
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Dedicated, distraction-free full-screen Custom Layout Editor for স্বাধীন বাংলা.
 * Suppresses Android system IME strictly inside this Activity's preview box so
 * users type and customize solely via the built-in 10–9–7 interactive keyboard.
 */
class ShadhinBanglaEditorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityShadhinBanglaEditorBinding
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var fontManager: FontManager

    private var currentSettings: KeyboardSettings = KeyboardSettings()
    private lateinit var workingLayout: CustomBanglaLayout
    private var isShiftLayer: Boolean = false
    private var isLiveTypeMode: Boolean = false
    private var hasUnsavedChanges: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        )
        binding = ActivityShadhinBanglaEditorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        settingsRepository = SettingsRepository(applicationContext)
        fontManager = FontManager(applicationContext)
        LayoutManager.ensureLoaded(applicationContext)
        ShadhinBanglaRepository.ensureLoaded(applicationContext)

        // Start with the currently active custom layout (if any) or create a clean starter draft.
        val existing = ShadhinBanglaRepository.getAll()
        workingLayout = existing.firstOrNull() ?: ShadhinBanglaRepository.createNewDraft()

        setupSystemImeSuppression()
        setupTopBar()
        setupSegmentedControls()
        updateHeaderTitle()
        updateSegmentedUi()
        renderKeyboardEditor()

        lifecycleScope.launch {
            currentSettings = runCatching { settingsRepository.settingsFlow.first() }
                .getOrDefault(KeyboardSettings())
            val activeCustom = ShadhinBanglaRepository.getById(currentSettings.activeCustomLayoutId)
            if (activeCustom != null) {
                workingLayout = activeCustom
                updateHeaderTitle()
            }
            binding.etShadhinPreview.typeface = fontManager.resolveTypeface(
                "বাংলা",
                KeyFontRole.BENGALI,
                currentSettings.bengaliFontWeight.weight
            )
            renderKeyboardEditor()
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemIme()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSystemImeSuppression() {
        val et = binding.etShadhinPreview
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            et.showSoftInputOnFocus = false
        }
        et.typeface = fontManager.resolveTypeface("বাংলা", KeyFontRole.BENGALI, 400)
        et.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) hideSystemIme()
        }
        et.setOnClickListener {
            hideSystemIme()
        }
        et.setOnTouchListener { view, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_DOWN) {
                view.post { hideSystemIme() }
            }
            false // Preserve cursor movement, scrolling, and text selection handles
        }
        et.requestFocus()
        et.post { hideSystemIme() }
    }

    private fun hideSystemIme() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        imm.hideSoftInputFromWindow(binding.etShadhinPreview.windowToken, 0)
    }

    private fun setupTopBar() {
        binding.btnShadhinBack.setOnClickListener {
            finish()
        }
        binding.btnShadhinClear.setOnClickListener {
            binding.etShadhinPreview.text?.clear()
            binding.etShadhinPreview.requestFocus()
            hideSystemIme()
        }
        binding.btnShadhinSave.setOnClickListener {
            saveCurrentLayout()
        }
        binding.btnShadhinSavedLayouts.setOnClickListener {
            showSavedLayoutsDialog()
        }
    }

    private fun setupSegmentedControls() {
        binding.tabShadhinNormal.setOnClickListener {
            if (isShiftLayer) {
                isShiftLayer = false
                updateSegmentedUi()
                renderKeyboardEditor()
            }
        }
        binding.tabShadhinShift.setOnClickListener {
            if (!isShiftLayer) {
                isShiftLayer = true
                updateSegmentedUi()
                renderKeyboardEditor()
            }
        }
        binding.tabShadhinModeEdit.setOnClickListener {
            if (isLiveTypeMode) {
                isLiveTypeMode = false
                updateSegmentedUi()
                renderKeyboardEditor()
            }
        }
        binding.tabShadhinModeType.setOnClickListener {
            if (!isLiveTypeMode) {
                isLiveTypeMode = true
                updateSegmentedUi()
                renderKeyboardEditor()
            }
        }
    }

    private fun updateHeaderTitle() {
        binding.tvShadhinTitle.text = if (hasUnsavedChanges) {
            "${workingLayout.name} *"
        } else {
            workingLayout.name
        }
        val savedCount = ShadhinBanglaRepository.getAll().size
        binding.btnShadhinSavedLayouts.text = if (savedCount > 0) {
            "${getString(R.string.shadhin_saved_list)} ($savedCount)"
        } else {
            getString(R.string.shadhin_saved_list)
        }
    }

    private fun updateSegmentedUi() {
        val activeColor = ContextCompat.getColor(this, R.color.accent_blue)
        val inactiveText = ContextCompat.getColor(this, R.color.pill_neutral_text)

        fun styleTab(view: TextView, active: Boolean) {
            view.background = if (active) {
                GradientDrawable().apply {
                    setColor(activeColor)
                    cornerRadius = dp(10).toFloat()
                }
            } else {
                null
            }
            view.setTextColor(if (active) Color.WHITE else inactiveText)
        }

        styleTab(binding.tabShadhinNormal, !isShiftLayer)
        styleTab(binding.tabShadhinShift, isShiftLayer)
        styleTab(binding.tabShadhinModeEdit, !isLiveTypeMode)
        styleTab(binding.tabShadhinModeType, isLiveTypeMode)
    }

    private fun saveCurrentLayout() {
        val saved = ShadhinBanglaRepository.saveLayout(applicationContext, workingLayout)
        workingLayout = saved
        hasUnsavedChanges = false
        updateHeaderTitle()
        Toast.makeText(
            this,
            getString(R.string.shadhin_saved_toast, saved.name),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun activateCustomLayout(layout: CustomBanglaLayout) {
        val saved = ShadhinBanglaRepository.saveLayout(applicationContext, layout)
        workingLayout = saved
        hasUnsavedChanges = false
        lifecycleScope.launch {
            settingsRepository.setActiveCustomLayout(saved.id)
            currentSettings = currentSettings.copy(
                banglaLayoutId = BanglaLayoutId.CUSTOM,
                activeCustomLayoutId = saved.id
            )
            updateHeaderTitle()
            renderKeyboardEditor()
            Toast.makeText(
                this@ShadhinBanglaEditorActivity,
                getString(R.string.shadhin_activated_toast, saved.name),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun renderKeyboardEditor() {
        val container = binding.shadhinKeyboardContainer
        container.removeAllViews()

        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val palette: ResolvedThemePalette = ThemePaletteResolver.resolve(currentSettings, systemDark)
        val spacingPx = dp(5)
        val keyRadiusPx = dp(8).toFloat()

        val tray = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.kbBg)
            setPadding(dp(6), dp(8), dp(6), dp(10))
        }

        val keyHeightPx = dp(50)
        ProbhatBanglaLayout.ALL_ROWS.forEachIndexed { rowIndex, rowCodes ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rowIndex == 1) {
                    setPadding(dp(16), 0, dp(16), 0)
                }
            }

            if (rowIndex == 2) {
                row.addView(
                    buildActionIconKey(
                        iconRes = if (isShiftLayer) R.drawable.ic_shift_filled else R.drawable.ic_shift,
                        bgColor = if (isShiftLayer) palette.activeBlue else palette.specialBg,
                        iconTint = if (isShiftLayer) Color.WHITE else palette.specialKeyText,
                        radiusPx = keyRadiusPx,
                        onTap = {
                            isShiftLayer = !isShiftLayer
                            updateSegmentedUi()
                            renderKeyboardEditor()
                        }
                    ),
                    LinearLayout.LayoutParams(0, keyHeightPx, 1.45f).apply { marginEnd = spacingPx }
                )
            }

            rowCodes.forEachIndexed { colIndex, code ->
                val keyId = code.removePrefix("Key").lowercase()
                val activeVal = workingLayout.valueForKey(keyId, isShiftLayer)
                val oppositeVal = workingLayout.valueForKey(keyId, !isShiftLayer)

                val cell = buildEditableKeyCell(
                    keyId = keyId,
                    primaryRaw = activeVal,
                    secondaryRaw = oppositeVal,
                    palette = palette,
                    radiusPx = keyRadiusPx,
                    onTap = {
                        if (isLiveTypeMode) {
                            insertViaComposer(activeVal)
                        } else {
                            showCharacterPickerDialog(keyId, isShiftLayer)
                        }
                    },
                    onLongPress = {
                        showCharacterPickerDialog(keyId, isShiftLayer)
                    }
                )
                row.addView(
                    cell,
                    LinearLayout.LayoutParams(0, keyHeightPx, 1f).apply {
                        if (colIndex < rowCodes.lastIndex || rowIndex == 2) {
                            marginEnd = spacingPx
                        }
                    }
                )
            }

            if (rowIndex == 2) {
                row.addView(
                    buildActionIconKey(
                        iconRes = R.drawable.ic_backspace,
                        bgColor = palette.specialBg,
                        iconTint = palette.specialKeyText,
                        radiusPx = keyRadiusPx,
                        onTap = { performBackspace() }
                    ),
                    LinearLayout.LayoutParams(0, keyHeightPx, 1.45f)
                )
            }

            tray.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = spacingPx }
            )
        }

        // Compact bottom row: Shift indicator spacebar + Enter
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val modeHintText = if (isLiveTypeMode) "টাইপ" else "সাজান"
        bottomRow.addView(
            buildTextActionKey(
                label = modeHintText,
                bgColor = if (isLiveTypeMode) palette.activeBlue else palette.specialBg,
                textColor = if (isLiveTypeMode) Color.WHITE else palette.specialKeyText,
                radiusPx = keyRadiusPx,
                onTap = {
                    isLiveTypeMode = !isLiveTypeMode
                    updateSegmentedUi()
                    renderKeyboardEditor()
                }
            ),
            LinearLayout.LayoutParams(0, dp(44), 1.55f).apply { marginEnd = spacingPx }
        )

        bottomRow.addView(
            buildTextActionKey(
                label = workingLayout.name,
                bgColor = palette.keyBg,
                textColor = palette.muted,
                radiusPx = keyRadiusPx,
                onTap = { insertPlainText(" ") }
            ),
            LinearLayout.LayoutParams(0, dp(44), 4.9f).apply { marginEnd = spacingPx }
        )

        bottomRow.addView(
            buildActionIconKey(
                iconRes = R.drawable.ic_enter,
                bgColor = palette.enterBg,
                iconTint = palette.enterIcon,
                radiusPx = keyRadiusPx,
                onTap = { insertPlainText("\n") }
            ),
            LinearLayout.LayoutParams(0, dp(44), 1.55f)
        )

        tray.addView(
            bottomRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        container.addView(
            tray,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
    }

    private fun buildEditableKeyCell(
        keyId: String,
        primaryRaw: String,
        secondaryRaw: String,
        palette: ResolvedThemePalette,
        radiusPx: Float,
        onTap: () -> Unit,
        onLongPress: () -> Unit
    ): View {
        val primaryDisplay = LayoutManager.displayLabel(primaryRaw)
        val secondaryDisplay = LayoutManager.displayLabel(secondaryRaw)

        val cell = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(palette.keyBg)
                cornerRadius = radiusPx
                if (!isLiveTypeMode) {
                    setStroke(dp(1), Color.argb(70, Color.red(palette.activeBlue), Color.green(palette.activeBlue), Color.blue(palette.activeBlue)))
                } else if (currentSettings.showKeyBorder) {
                    setStroke(dp(1), palette.borderColor)
                }
            }
            foreground = ContextCompat.getDrawable(
                this@ShadhinBanglaEditorActivity,
                android.R.drawable.list_selector_background
            )
            isClickable = true
            isFocusable = false
            setOnClickListener { onTap() }
            setOnLongClickListener {
                onLongPress()
                true
            }
        }

        // Key ID label at top-left
        cell.addView(
            TextView(this).apply {
                text = keyId.uppercase()
                setTextColor(palette.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                includeFontPadding = false
            },
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply {
                topMargin = dp(2)
                marginStart = dp(4)
            }
        )

        // Opposite-layer preview at top-right
        cell.addView(
            TextView(this).apply {
                text = secondaryDisplay
                setTextColor(palette.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                typeface = fontManager.resolveTypeface(secondaryDisplay, KeyFontRole.BENGALI, 400)
                includeFontPadding = false
                maxLines = 1
            },
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = dp(2)
                marginEnd = dp(3)
            }
        )

        // Active-layer primary glyph centered
        cell.addView(
            TextView(this).apply {
                text = primaryDisplay
                setTextColor(palette.text)
                setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    if (primaryRaw.length > 2) 13f else 18f
                )
                typeface = fontManager.resolveTypeface(
                    primaryDisplay,
                    KeyFontRole.BENGALI,
                    currentSettings.bengaliFontWeight.weight
                )
                gravity = Gravity.CENTER
                includeFontPadding = true
                maxLines = 1
            },
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                topMargin = dp(7)
            }
        )

        return cell
    }

    private fun buildActionIconKey(
        iconRes: Int,
        bgColor: Int,
        iconTint: Int,
        radiusPx: Float,
        onTap: () -> Unit
    ): View {
        val frame = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = radiusPx
            }
            isClickable = true
            isFocusable = false
            setOnClickListener { onTap() }
        }
        frame.addView(
            ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(iconTint)
            },
            FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
        )
        return frame
    }

    private fun buildTextActionKey(
        label: String,
        bgColor: Int,
        textColor: Int,
        radiusPx: Float,
        onTap: () -> Unit
    ): View {
        return TextView(this).apply {
            text = label
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = fontManager.resolveTypeface(label, KeyFontRole.BENGALI, 500)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = radiusPx
            }
            isClickable = true
            isFocusable = false
            setOnClickListener { onTap() }
        }
    }

    // ========== LIVE TYPING INTO PREVIEW BOX ==========

    private fun insertViaComposer(rawChar: String) {
        if (rawChar.isEmpty()) return
        val et = binding.etShadhinPreview
        val editable = et.text ?: return
        val start = et.selectionStart.coerceAtLeast(0)
        val end = et.selectionEnd.coerceAtLeast(0)
        val selStart = minOf(start, end)
        val selEnd = maxOf(start, end)
        if (selEnd > selStart) {
            editable.delete(selStart, selEnd)
        }
        val beforeStart = (selStart - 16).coerceAtLeast(0)
        val before = editable.subSequence(beforeStart, selStart)
        val composed = UnicodeComposer.composeBengaliInput(before, rawChar)
        val delStart = (selStart - composed.deleteBefore).coerceAtLeast(0)
        if (composed.deleteBefore > 0) {
            editable.delete(delStart, selStart)
        }
        editable.insert(delStart, composed.commitText)
        et.setSelection((delStart + composed.commitText.length).coerceAtMost(editable.length))
        et.requestFocus()
        hideSystemIme()
    }

    private fun insertPlainText(text: String) {
        val et = binding.etShadhinPreview
        val editable = et.text ?: return
        val start = et.selectionStart.coerceAtLeast(0)
        val end = et.selectionEnd.coerceAtLeast(0)
        val selStart = minOf(start, end)
        val selEnd = maxOf(start, end)
        editable.replace(selStart, selEnd, text)
        et.setSelection((selStart + text.length).coerceAtMost(editable.length))
        et.requestFocus()
        hideSystemIme()
    }

    private fun performBackspace() {
        val et = binding.etShadhinPreview
        val editable = et.text ?: return
        val start = et.selectionStart.coerceAtLeast(0)
        val end = et.selectionEnd.coerceAtLeast(0)
        val selStart = minOf(start, end)
        val selEnd = maxOf(start, end)
        if (selEnd > selStart) {
            editable.delete(selStart, selEnd)
            et.setSelection(selStart)
            return
        }
        if (selStart <= 0) return
        val beforeStart = (selStart - 12).coerceAtLeast(0)
        val before = editable.subSequence(beforeStart, selStart).toString()
        val deleteLen = UnicodeComposer.backspaceDeleteLength(before, KeyboardLanguage.BENGALI)
            .coerceAtMost(selStart)
        editable.delete(selStart - deleteLen, selStart)
        et.setSelection((selStart - deleteLen).coerceAtLeast(0))
        et.requestFocus()
        hideSystemIme()
    }

    // ========== CHARACTER SELECTION & KEY SWAP INTERFACE ==========

    private fun showCharacterPickerDialog(keyId: String, targetShift: Boolean) {
        val layerLabel = if (targetShift) "SHIFT" else "NORMAL"
        val currentVal = workingLayout.valueForKey(keyId, targetShift)
        var dialogRef: AlertDialog? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(12))
        }

        val currentBadge = TextView(this).apply {
            text = "Key ${keyId.uppercase()} ($layerLabel) · বর্তমান: ${LayoutManager.displayLabel(currentVal)}"
            setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.accent_blue))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = fontManager.resolveTypeface(text.toString(), KeyFontRole.BENGALI, 600)
        }
        root.addView(currentBadge)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(290)
            ).apply { topMargin = dp(10) }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        ShadhinBanglaCharacters.CATEGORIES.forEach { category ->
            val catTitle = TextView(this).apply {
                text = category.title
                setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_secondary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(8), 0, dp(4))
            }
            content.addView(catTitle)

            val chunkSize = 6
            category.characters.chunked(chunkSize).forEach { rowChars ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                rowChars.forEachIndexed { idx, ch ->
                    val display = LayoutManager.displayLabel(ch)
                    val chip = TextView(this).apply {
                        text = display
                        setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_primary))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (ch.length > 2) 13f else 17f)
                        typeface = fontManager.resolveTypeface(display, KeyFontRole.BENGALI, 500)
                        gravity = Gravity.CENTER
                        background = GradientDrawable().apply {
                            setColor(
                                if (ch == currentVal) {
                                    ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.accent_blue_soft)
                                } else {
                                    ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.pill_neutral_bg)
                                }
                            )
                            cornerRadius = dp(8).toFloat()
                            if (ch == currentVal) {
                                setStroke(
                                    dp(1),
                                    ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.accent_blue)
                                )
                            }
                        }
                        setOnClickListener {
                            applyKeyMapping(keyId, targetShift, ch)
                            dialogRef?.dismiss()
                        }
                    }
                    row.addView(
                        chip,
                        LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                            if (idx < chunkSize - 1) marginEnd = dp(4)
                        }
                    )
                }
                repeat(chunkSize - rowChars.size) {
                    row.addView(View(this), LinearLayout.LayoutParams(0, dp(40), 1f))
                }
                content.addView(
                    row,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(4) }
                )
            }
        }

        // Swap / move with another key on the same layer
        val swapTitle = TextView(this).apply {
            text = "অন্য কী-এর সাথে অদলবদল ($layerLabel)"
            setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(10), 0, dp(4))
        }
        content.addView(swapTitle)

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val swapRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        CustomBanglaLayout.REQUIRED_KEY_IDS.filter { it != keyId }.forEach { otherKeyId ->
            val otherChar = LayoutManager.displayLabel(workingLayout.valueForKey(otherKeyId, targetShift))
            val btn = TextView(this).apply {
                text = "${otherKeyId.uppercase()}: $otherChar"
                setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_primary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = fontManager.resolveTypeface(otherChar, KeyFontRole.BENGALI, 500)
                setPadding(dp(10), dp(7), dp(10), dp(7))
                background = GradientDrawable().apply {
                    setColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.pill_neutral_bg))
                    cornerRadius = dp(8).toFloat()
                }
                setOnClickListener {
                    workingLayout = workingLayout.swapKeys(keyId, otherKeyId, targetShift)
                    hasUnsavedChanges = true
                    updateHeaderTitle()
                    renderKeyboardEditor()
                    dialogRef?.dismiss()
                }
            }
            swapRow.addView(
                btn,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
            )
        }
        hScroll.addView(swapRow)
        content.addView(hScroll)

        // Custom Unicode input field
        val customInput = EditText(this).apply {
            hint = "কাস্টম অক্ষর বা Unicode (যেমন: ক্ষ)"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(currentVal)
            setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_primary))
            textSize = 15f
        }
        content.addView(
            customInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        )

        scroll.addView(content)
        root.addView(scroll)

        dialogRef = MaterialAlertDialogBuilder(this)
            .setTitle("${keyId.uppercase()} · $layerLabel")
            .setView(root)
            .setPositiveButton("প্রয়োগ") { _, _ ->
                val custom = customInput.text?.toString().orEmpty()
                if (custom.isNotEmpty()) {
                    applyKeyMapping(keyId, targetShift, custom)
                }
            }
            .setNegativeButton("বাতিল", null)
            .create()
        dialogRef.setOnDismissListener { hideSystemIme() }
        dialogRef.show()
    }

    private fun applyKeyMapping(keyId: String, targetShift: Boolean, value: String) {
        workingLayout = if (targetShift) {
            workingLayout.withShiftKey(keyId, value)
        } else {
            workingLayout.withNormalKey(keyId, value)
        }
        hasUnsavedChanges = true
        updateHeaderTitle()
        renderKeyboardEditor()
    }

    // ========== SAVED LAYOUTS MANAGEMENT ==========

    private fun showSavedLayoutsDialog() {
        var dialogRef: Dialog? = null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(12))
        }

        val btnNew = MaterialButton(this).apply {
            text = "+ ${getString(R.string.shadhin_new_layout)}"
            isAllCaps = false
            setBackgroundColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.accent_blue))
            setTextColor(Color.WHITE)
            cornerRadius = dp(10)
            setOnClickListener {
                val draft = ShadhinBanglaRepository.createNewDraft()
                workingLayout = draft
                hasUnsavedChanges = true
                isLiveTypeMode = false
                updateSegmentedUi()
                updateHeaderTitle()
                renderKeyboardEditor()
                dialogRef?.dismiss()
            }
        }
        root.addView(
            btnNew,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            ).apply { bottomMargin = dp(10) }
        )

        val layouts = ShadhinBanglaRepository.getAll()
        if (layouts.isEmpty()) {
            root.addView(
                TextView(this).apply {
                    text = getString(R.string.shadhin_empty_saved)
                    setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_secondary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(20), 0, dp(20))
                }
            )
        } else {
            val scroll = ScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(320)
                )
            }
            val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

            layouts.forEach { item ->
                val isActive = currentSettings.banglaLayoutId == BanglaLayoutId.CUSTOM &&
                    currentSettings.activeCustomLayoutId == item.id

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = GradientDrawable().apply {
                        setColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_surface))
                        cornerRadius = dp(12).toFloat()
                        setStroke(
                            dp(1),
                            ContextCompat.getColor(
                                this@ShadhinBanglaEditorActivity,
                                if (isActive) R.color.accent_blue else R.color.app_card_stroke
                            )
                        )
                    }
                }

                val titleRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                titleRow.addView(
                    TextView(this).apply {
                        text = item.name
                        setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_primary))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                        typeface = fontManager.resolveTypeface(item.name, KeyFontRole.BENGALI, 600)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                if (isActive) {
                    titleRow.addView(
                        TextView(this).apply {
                            text = getString(R.string.shadhin_active_badge)
                            setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.status_ok))
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                            setPadding(dp(8), dp(2), dp(8), dp(2))
                            background = ContextCompat.getDrawable(
                                this@ShadhinBanglaEditorActivity,
                                R.drawable.bg_pill_green
                            )
                        }
                    )
                }
                card.addView(titleRow)

                val actionRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(8), 0, 0)
                }

                fun addAction(label: String, colorRes: Int, onClick: () -> Unit) {
                    val tv = TextView(this).apply {
                        text = label
                        setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, colorRes))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        gravity = Gravity.CENTER
                        setPadding(dp(4), dp(6), dp(4), dp(6))
                        background = GradientDrawable().apply {
                            setColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.pill_neutral_bg))
                            cornerRadius = dp(7).toFloat()
                        }
                        setOnClickListener { onClick() }
                    }
                    actionRow.addView(
                        tv,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(4)
                        }
                    )
                }

                addAction(getString(R.string.shadhin_action_open), R.color.app_text_primary) {
                    workingLayout = item
                    hasUnsavedChanges = false
                    updateHeaderTitle()
                    renderKeyboardEditor()
                    dialogRef?.dismiss()
                }
                addAction(getString(R.string.shadhin_action_edit), R.color.accent_blue) {
                    workingLayout = item
                    hasUnsavedChanges = false
                    isLiveTypeMode = false
                    updateSegmentedUi()
                    updateHeaderTitle()
                    renderKeyboardEditor()
                    dialogRef?.dismiss()
                }
                addAction(getString(R.string.shadhin_action_rename), R.color.app_text_primary) {
                    dialogRef?.dismiss()
                    showRenameLayoutDialog(item)
                }
                addAction(getString(R.string.shadhin_action_use), R.color.status_ok) {
                    activateCustomLayout(item)
                    dialogRef?.dismiss()
                }
                addAction(getString(R.string.shadhin_action_delete), R.color.danger_text) {
                    dialogRef?.dismiss()
                    confirmDeleteLayout(item)
                }

                card.addView(actionRow)
                list.addView(
                    card,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                )
            }
            scroll.addView(list)
            root.addView(scroll)
        }

        dialogRef = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.shadhin_saved_list))
            .setView(root)
            .setNegativeButton("বন্ধ", null)
            .create()
        dialogRef.setOnDismissListener { hideSystemIme() }
        dialogRef.show()
    }

    private fun showRenameLayoutDialog(target: CustomBanglaLayout) {
        val input = EditText(this).apply {
            setText(target.name)
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(ContextCompat.getColor(this@ShadhinBanglaEditorActivity, R.color.app_text_primary))
        }
        val wrap = FrameLayout(this).apply {
            setPadding(dp(20), dp(12), dp(20), dp(4))
            addView(input)
        }
        val d = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.shadhin_action_rename))
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text?.toString()?.trim().orEmpty()
                if (newName.isNotEmpty() && ShadhinBanglaRepository.renameLayout(applicationContext, target.id, newName)) {
                    if (workingLayout.id == target.id) {
                        workingLayout = workingLayout.copy(name = newName)
                        updateHeaderTitle()
                        renderKeyboardEditor()
                    }
                }
            }
            .setNegativeButton("বাতিল", null)
            .create()
        d.setOnDismissListener { hideSystemIme() }
        d.show()
    }

    private fun confirmDeleteLayout(target: CustomBanglaLayout) {
        val d = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.shadhin_delete_confirm_title))
            .setMessage(getString(R.string.shadhin_delete_confirm_msg, target.name))
            .setPositiveButton(getString(R.string.shadhin_action_delete)) { _, _ ->
                ShadhinBanglaRepository.deleteLayout(applicationContext, target.id)
                if (currentSettings.activeCustomLayoutId == target.id) {
                    lifecycleScope.launch {
                        settingsRepository.setBanglaLayoutId(BanglaLayoutId.ORIGINAL)
                        settingsRepository.setActiveCustomLayout(null)
                        currentSettings = currentSettings.copy(
                            banglaLayoutId = BanglaLayoutId.ORIGINAL,
                            activeCustomLayoutId = null
                        )
                    }
                }
                if (workingLayout.id == target.id) {
                    workingLayout = ShadhinBanglaRepository.getAll().firstOrNull()
                        ?: ShadhinBanglaRepository.createNewDraft()
                    hasUnsavedChanges = false
                }
                updateHeaderTitle()
                renderKeyboardEditor()
            }
            .setNegativeButton("বাতিল", null)
            .create()
        d.setOnDismissListener { hideSystemIme() }
        d.show()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
