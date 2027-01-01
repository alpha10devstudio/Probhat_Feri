package com.alpha10.probhatferi.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.AttributeSet
import android.util.StateSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.graphics.Outline
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.data.BracketPairMode
import com.alpha10.probhatferi.data.CenterCropImageDrawable
import com.alpha10.probhatferi.data.ClipboardEntry
import com.alpha10.probhatferi.data.CustomThemeConfig
import com.alpha10.probhatferi.data.DisplayPanelMode
import com.alpha10.probhatferi.data.EditingAction
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.data.LanguageOrder
import com.alpha10.probhatferi.data.LongPressOption
import com.alpha10.probhatferi.data.ResolvedThemePalette
import com.alpha10.probhatferi.data.ShiftState
import com.alpha10.probhatferi.data.SmartEnterAction
import com.alpha10.probhatferi.data.SymbolCategory
import com.alpha10.probhatferi.data.ThemeImageStorage
import com.alpha10.probhatferi.data.ThemePaletteResolver
import com.alpha10.probhatferi.data.ThemePresetCatalog
import com.alpha10.probhatferi.layout.EmojiCatalog
import com.alpha10.probhatferi.layout.EnglishLayout
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.layout.SymbolLayout
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.LayoutManager
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaRepository
import com.alpha10.probhatferi.typing.CalculatorEvaluation
import com.alpha10.probhatferi.typing.SmartCalculatorEngine
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Three-section fixed-height PROBHAT FERI keyboard view:
 *  1. Context Row (Suggestions in Normal mode; 8 Category Tabs in Symbol mode; Voice banner when Mic active)
 *  2. Main Toolbar (Settings, Theme Toggle, Emoji, Mic, Clipboard, and Reset-to-Keyboard at far right)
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
        fun onLongPressSend()
        fun onShiftSelectionCaseRequested(): Boolean
        fun onLanguageChanged(language: KeyboardLanguage)
        fun onBanglaLayoutChanged(layoutId: BanglaLayoutId, customLayoutId: String? = null)
        fun onThemeToggleRequested(newMode: KeyboardThemeMode)
        fun onOpenSettings()
        fun onToggleVoiceTyping()
        fun onCancelVoiceTyping()
        fun onSuggestionSelected(word: String)
        fun onExtraSymbolSelected(item: ExtraSymbolItem)
        fun onEmojiSelected(emoji: String, baseEmoji: String? = null)
        fun onEditingAction(action: EditingAction, selectMode: Boolean = false)
        fun onPasteClipboardItem(entry: ClipboardEntry)
        fun onTogglePinClipboardItem(entry: ClipboardEntry)
        fun onDeleteClipboardItem(entry: ClipboardEntry)
        fun onClearUnpinnedClipboard()
        fun onClipboardOpened()
        fun onNumericPanelOpened()
        fun onNumericKeyInput(text: String)
        fun onNumericBackspace()
        fun onReplaceNumericExpressionWithResult(expectedExpression: String, result: String)
    }

    private var listener: Listener? = null
    private var settings: KeyboardSettings = KeyboardSettings()
    private var language: KeyboardLanguage = KeyboardLanguage.BENGALI
    private var shiftState: ShiftState = ShiftState.OFF
    private var displayMode: DisplayPanelMode = DisplayPanelMode.NORMAL
    private var activeSymbolCategory: SymbolCategory = SymbolCategory.GENERAL
    private var generalSymbolGridMode: Boolean = false
    private var activeEmojiCategoryIndex: Int = 1
    private var isEditingSelectActive: Boolean = false
    private var isSystemDark: Boolean = true
    private var isSensitiveField: Boolean = false
    private var smartEnterAction: SmartEnterAction = SmartEnterAction.DEFAULT_ENTER
    private var displayedSmartEnterAction: SmartEnterAction = SmartEnterAction.DEFAULT_ENTER
    private var enterKeyContainer: View? = null
    private var enterKeyIconView: ImageView? = null
    private var enterLongPressSendActionId: Int? = null
    private var enterHoldAnimator: ValueAnimator? = null
    private var enterHoldCompleteRunnable: Runnable? = null
    private var enterHoldFillDrawable: EnterHoldFillDrawable? = null
    private var spacebarAnimFromLabel: String? = null
    private var spacebarAnimDir: Int = 0
    private var spacebarAnimGen: Int = 0
    private var activeSpacebarOutgoingTv: TextView? = null
    private var activeSpacebarIncomingTv: TextView? = null
    private val spacebarAnimInterpolator = DecelerateInterpolator()
    private val localPreferredVariants = HashMap<String, String>()
    private var symbolLoadGeneration: Int = 0
    private var emojiLoadGeneration: Int = 0
    private var lastSymbolTabScrollX: Int = 0
    private var animateSymbolTabScroll: Boolean = false
    private var symbolTabScrollView: HorizontalScrollView? = null
    private var lastEmojiTabScrollX: Int = 0
    private var animateEmojiTabScroll: Boolean = false

    private enum class ClipboardTab {
        PINNED,
        RECENT
    }

    private data class KeyboardConfirmState(
        val title: String,
        val message: String,
        val positiveLabel: String,
        val onConfirm: () -> Unit
    )

    private var activeClipboardTab: ClipboardTab = ClipboardTab.RECENT
    private var pendingConfirmation: KeyboardConfirmState? = null
    private val clipboardViewPool = RecyclerView.RecycledViewPool()
    private val emojiViewPool = RecyclerView.RecycledViewPool()
    private val symbolViewPool = RecyclerView.RecycledViewPool()
    private var lastViewPoolSignature: Int = 0
    private var clipboardAdapterRef: ClipboardAdapter? = null
    private var clipboardRecyclerRef: RecyclerView? = null
    private var clipboardEmptyViewRef: TextView? = null
    private var clipboardClearBtnRef: TextView? = null
    private var clipboardPinnedTabRef: TextView? = null
    private var clipboardRecentTabRef: TextView? = null
    private var clipboardPaletteRef: ResolvedThemePalette? = null

    private var suggestions: List<String> = emptyList()
    private var clipboardEntries: List<ClipboardEntry> = emptyList()
    private var isVoiceListening: Boolean = false
    private var voiceStatusMessage: String? = null
    private var voiceWaveformView: VoiceWaveformView? = null

    private val handler = Handler(Looper.getMainLooper())
    private val imageExecutor = Executors.newSingleThreadExecutor()
    private var cachedBgKey: String? = null
    private var cachedBgBitmap: Bitmap? = null

    private val fontManager = FontManager(context)
    private var activePopup: PopupWindow? = null
    private val tmpAnchorLoc = IntArray(2)

    private var previewPopup: PopupWindow? = null
    private var previewTextView: TextView? = null
    private var previewBgDrawable: GradientDrawable? = null
    private var previewBgColorCached: Int = 0
    private var previewStrokeColorCached: Int = 0
    private var previewStrokeWidthCached: Int = 0
    private var previewWidthCached: Int = 0
    private var previewHeightCached: Int = 0
    private var previewShownAtMs: Long = 0L
    private val dismissPreviewRunnable = Runnable { dismissPreviewBubble() }

    private var suggestionSlotContainer: LinearLayout? = null
    private var suggestionPlaceholderView: TextView? = null
    private val suggestionChipViews = ArrayList<TextView>(3)
    private var suggestionEditBtn: FrameLayout? = null
    private var suggestionEditIcon: ImageView? = null

    private var numericLanguage: KeyboardLanguage = language
    private var syncedNumericExpression: String = ""
    private var numericEvaluationHighlighted: Boolean = false
    private var calculatorScrollView: HorizontalScrollView? = null
    private var calculatorExpressionView: TextView? = null
    private var calculatorLiveResultView: TextView? = null
    private var calculatorInsertBtn: FrameLayout? = null
    private var calculatorInsertIcon: ImageView? = null

    private var feedbackController: KeyFeedbackController? = KeyFeedbackController(context)
    private var lastRenderedOrientation: Int = resources.configuration.orientation
    private var lastRenderedScreenHeightPx: Int = resources.displayMetrics.heightPixels
    private var resolvedDimensions: KeyboardDimensionCalculator.ResolvedDimensions = resolveDimensions()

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
        isHapticFeedbackEnabled = true
        setPadding(
            resolvedDimensions.outerPadHorizontalPx,
            resolvedDimensions.outerPadTopPx,
            resolvedDimensions.outerPadHorizontalPx,
            resolvedDimensions.outerPadBottomPx
        )
        addView(
            contextRowContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, resolvedDimensions.contextRowHeightPx)
        )
        addView(
            toolbarContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, resolvedDimensions.toolbarHeightPx)
        )
        addView(
            displayAreaContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, resolvedDimensions.displayAreaHeightPx)
        )
        render()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (feedbackController == null) {
            feedbackController = KeyFeedbackController(context)
        }
    }

    override fun onDetachedFromWindow() {
        cancelEnterHoldAnimation()
        cancelSpacebarLabelAnimation()
        dismissPopups()
        feedbackController?.release()
        feedbackController = null
        clipboardViewPool.clear()
        emojiViewPool.clear()
        symbolViewPool.clear()
        lastViewPoolSignature = 0
        super.onDetachedFromWindow()
    }

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    fun updateSettings(newSettings: KeyboardSettings, systemDark: Boolean) {
        val oldSettings = settings
        val prevSystemDark = isSystemDark
        settings = newSettings
        isSystemDark = systemDark
        newSettings.preferredEmojiVariants.forEach { (k, v) ->
            localPreferredVariants[k] = v
        }
        if (oldSettings.defaultLanguage != newSettings.defaultLanguage) {
            language = newSettings.defaultLanguage
            if (displayMode != DisplayPanelMode.NUMBER) {
                numericLanguage = newSettings.defaultLanguage
            }
        }
        if (displayMode != DisplayPanelMode.SYMBOL) {
            activeSymbolCategory = SymbolCategory.GENERAL
            generalSymbolGridMode = false
        }
        if (displayMode == DisplayPanelMode.CLIPBOARD && isClipboardHiddenInPassword()) {
            displayMode = DisplayPanelMode.NORMAL
        }

        val configChanged = lastRenderedOrientation != resources.configuration.orientation ||
            lastRenderedScreenHeightPx != resources.displayMetrics.heightPixels

        val coreChanged = prevSystemDark != systemDark ||
            configChanged ||
            oldSettings.copy(
                recentSymbols = emptyList(),
                recentEmojis = emptyList(),
                preferredEmojiVariants = emptyMap()
            ) != newSettings.copy(
                recentSymbols = emptyList(),
                recentEmojis = emptyList(),
                preferredEmojiVariants = emptyMap()
            )

        if (coreChanged) {
            render()
            return
        }

        if (oldSettings.recentSymbols != newSettings.recentSymbols &&
            displayMode == DisplayPanelMode.SYMBOL &&
            activeSymbolCategory == SymbolCategory.RECENT
        ) {
            renderDisplayArea(resolveColors())
        } else if (oldSettings.recentEmojis != newSettings.recentEmojis &&
            displayMode == DisplayPanelMode.EMOJI &&
            activeEmojiCategoryIndex == 0
        ) {
            renderDisplayArea(resolveColors())
        }
    }

    fun setLanguage(newLanguage: KeyboardLanguage) {
        if (language != newLanguage) {
            language = newLanguage
            numericLanguage = newLanguage
            shiftState = ShiftState.OFF
            if (displayMode == DisplayPanelMode.SYMBOL) {
                displayMode = DisplayPanelMode.NORMAL
                activeSymbolCategory = SymbolCategory.GENERAL
                generalSymbolGridMode = false
                lastSymbolTabScrollX = 0
                animateSymbolTabScroll = false
                symbolTabScrollView = null
            }
            render()
        }
    }

    fun getLanguage(): KeyboardLanguage = language

    fun refreshCustomLayout() {
        if (settings.banglaLayoutId == BanglaLayoutId.CUSTOM) {
            render()
        }
    }

    fun isSymbolMode(): Boolean = displayMode == DisplayPanelMode.SYMBOL

    fun isNumericMode(): Boolean = displayMode == DisplayPanelMode.NUMBER

    fun syncNumericExpressionFromEditor(expression: String) {
        if (syncedNumericExpression == expression && !numericEvaluationHighlighted) return
        syncedNumericExpression = expression
        numericEvaluationHighlighted = false
        if (displayMode == DisplayPanelMode.NUMBER && !isVoiceListening && voiceStatusMessage == null) {
            updateCalculatorContextRow(resolveColors(), scrollToEnd = true)
        }
    }

    fun setSensitiveField(sensitive: Boolean) {
        if (isSensitiveField != sensitive) {
            isSensitiveField = sensitive
            if (displayMode == DisplayPanelMode.CLIPBOARD && isClipboardHiddenInPassword()) {
                displayMode = DisplayPanelMode.NORMAL
                render()
            } else {
                val colors = resolveColors()
                renderToolbar(colors)
                if (displayMode == DisplayPanelMode.CLIPBOARD) {
                    renderDisplayArea(colors)
                }
            }
        }
    }

    private fun isClipboardHiddenInPassword(): Boolean {
        return isSensitiveField && !settings.clipboardInPasswordFieldsEnabled
    }

    fun setSmartEnterAction(action: SmartEnterAction) {
        smartEnterAction = action
        val effective = resolveEffectiveSmartEnterAction()
        if (effective != SmartEnterAction.DEFAULT_ENTER) {
            cancelEnterHoldAnimation()
        }
        val iconView = enterKeyIconView ?: run {
            displayedSmartEnterAction = effective
            return
        }
        val container = enterKeyContainer
        val targetIconRes = iconResForSmartEnter(effective)
        val targetDesc = effective.contentDescription
        container?.contentDescription = targetDesc
        if (displayedSmartEnterAction == effective) {
            iconView.setImageResource(targetIconRes)
            iconView.setColorFilter(resolveColors().enterIcon)
            return
        }
        displayedSmartEnterAction = effective
        iconView.animate().cancel()
        iconView.animate()
            .alpha(0.3f)
            .scaleX(0.85f)
            .scaleY(0.85f)
            .setDuration(55L)
            .withEndAction {
                if (enterKeyIconView !== iconView) return@withEndAction
                val latestEffective = resolveEffectiveSmartEnterAction()
                iconView.setImageResource(iconResForSmartEnter(latestEffective))
                iconView.setColorFilter(resolveColors().enterIcon)
                container?.contentDescription = latestEffective.contentDescription
                displayedSmartEnterAction = latestEffective
                iconView.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(85L)
                    .start()
            }
            .start()
    }

    fun setLongPressSendActionId(actionId: Int?) {
        if (enterLongPressSendActionId == actionId) return
        enterLongPressSendActionId = actionId
        if (actionId == null) {
            cancelEnterHoldAnimation()
        }
    }

    fun resetEnterHoldState() {
        cancelEnterHoldAnimation()
    }

    private fun canEnterLongPressSendNow(): Boolean {
        return enterLongPressSendActionId != null &&
            settings.smartEnterEnabled &&
            settings.smartEnterLongPressSendEnabled &&
            resolveEffectiveSmartEnterAction() == SmartEnterAction.DEFAULT_ENTER
    }

    private fun cancelEnterHoldAnimation() {
        enterHoldCompleteRunnable?.let { handler.removeCallbacks(it) }
        enterHoldCompleteRunnable = null
        enterHoldAnimator?.cancel()
        enterHoldAnimator = null
        enterHoldFillDrawable?.progress = 0f
    }

    fun setSuggestions(newSuggestions: List<String>) {
        val limited = newSuggestions.take(3)
        if (suggestions == limited) return
        suggestions = limited
        if (displayMode != DisplayPanelMode.SYMBOL &&
            displayMode != DisplayPanelMode.NUMBER &&
            !isVoiceListening &&
            voiceStatusMessage == null
        ) {
            renderContextRow(resolveColors())
        }
    }

    fun setClipboardEntries(entries: List<ClipboardEntry>) {
        clipboardEntries = entries
        if (displayMode == DisplayPanelMode.CLIPBOARD) {
            val adapter = clipboardAdapterRef
            val recycler = clipboardRecyclerRef
            val palette = clipboardPaletteRef
            if (adapter != null && recycler != null && palette != null && pendingConfirmation == null) {
                refreshClipboardPanelInPlace(adapter, recycler, palette)
            } else {
                renderDisplayArea(resolveColors())
            }
        }
    }

    fun setVoiceState(listening: Boolean, statusMessage: String? = null) {
        isVoiceListening = listening
        voiceStatusMessage = statusMessage
        voiceWaveformView?.setListening(listening)
        val colors = resolveColors()
        renderContextRow(colors)
        renderToolbar(colors)
    }

    fun updateVoiceRms(rmsdB: Float) {
        if (isVoiceListening) {
            voiceWaveformView?.updateRmsDb(rmsdB)
        }
    }

    private fun cancelVoiceIfActive() {
        if (isVoiceListening || !voiceStatusMessage.isNullOrEmpty()) {
            voiceStatusMessage = null
            isVoiceListening = false
            voiceWaveformView?.setListening(false)
            listener?.onCancelVoiceTyping()
        }
    }

    fun setCapsLockActive(active: Boolean) {
        val target = if (active) ShiftState.CAPS_LOCK else ShiftState.OFF
        if (shiftState != target) {
            shiftState = target
            renderDisplayArea(resolveColors())
        }
    }

    fun resetToMainPanel(forceRender: Boolean = false) {
        val stateChanged = displayMode != DisplayPanelMode.NORMAL ||
            activeSymbolCategory != SymbolCategory.GENERAL ||
            generalSymbolGridMode ||
            shiftState != ShiftState.OFF ||
            pendingConfirmation != null ||
            isEditingSelectActive ||
            activeClipboardTab != ClipboardTab.RECENT ||
            syncedNumericExpression.isNotEmpty() ||
            numericEvaluationHighlighted ||
            numericLanguage != language
        displayMode = DisplayPanelMode.NORMAL
        activeSymbolCategory = SymbolCategory.GENERAL
        generalSymbolGridMode = false
        lastSymbolTabScrollX = 0
        animateSymbolTabScroll = false
        symbolTabScrollView = null
        lastEmojiTabScrollX = 0
        animateEmojiTabScroll = false
        shiftState = ShiftState.OFF
        pendingConfirmation = null
        isEditingSelectActive = false
        activeClipboardTab = ClipboardTab.RECENT
        numericLanguage = language
        syncedNumericExpression = ""
        numericEvaluationHighlighted = false
        dismissPopups()
        if (stateChanged || forceRender) {
            render()
        }
    }

    fun dismissPopups() {
        cancelEnterHoldAnimation()
        if (activePopup?.isShowing == true) {
            runCatching { activePopup?.dismiss() }
        }
        activePopup = null
        dismissPreviewBubble()
        if (pendingConfirmation != null && displayMode != DisplayPanelMode.CLIPBOARD) {
            pendingConfirmation = null
        }
    }

    private fun dismissPreviewBubble() {
        handler.removeCallbacks(dismissPreviewRunnable)
        if (previewPopup?.isShowing == true) {
            runCatching { previewPopup?.dismiss() }
        }
    }

    private fun isDarkThemeActive(): Boolean {
        return ThemePaletteResolver.isDarkEffective(settings, isSystemDark)
    }

    private fun resolveColors(): ResolvedThemePalette {
        return ThemePaletteResolver.resolve(settings, isSystemDark)
    }

    private fun blendColor(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt()
        val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt()
        val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt()
        return Color.rgb(r, g, b)
    }

    private fun applyKeyboardBackground(colors: ResolvedThemePalette) {
        val custom = colors.customTheme
        val imgPath = custom?.imagePath
        if (custom == null || imgPath.isNullOrBlank()) {
            cachedBgKey = null
            background = ColorDrawable(colors.kbBg)
            return
        }
        val key = "$imgPath|${custom.imageBrightness}|${custom.bgBlur}|${custom.bgOverlay}"
        if (cachedBgKey == key && cachedBgBitmap != null) {
            background = CenterCropImageDrawable(cachedBgBitmap!!)
            return
        }
        background = ColorDrawable(colors.kbBg)
        imageExecutor.execute {
            val rendered = ThemeImageStorage.renderStyledBitmap(
                imagePath = imgPath,
                brightnessPercent = custom.imageBrightness,
                blurPercent = custom.bgBlur,
                overlayPercent = custom.bgOverlay
            )
            handler.post {
                val activeCustom = ThemePresetCatalog.resolveActiveTheme(settings.activeThemeId, settings.savedCustomThemes)
                val activeKey = activeCustom?.let { "${it.imagePath}|${it.imageBrightness}|${it.bgBlur}|${it.bgOverlay}" }
                if (activeKey == key && rendered != null) {
                    cachedBgKey = key
                    cachedBgBitmap = rendered
                    background = CenterCropImageDrawable(rendered)
                } else {
                    rendered?.recycle()
                }
            }
        }
    }

    private fun isLandscapeMode(): Boolean {
        return resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    private fun resolveDimensions(): KeyboardDimensionCalculator.ResolvedDimensions {
        return KeyboardDimensionCalculator.resolve(
            isLandscape = isLandscapeMode(),
            availableScreenHeightPx = resources.displayMetrics.heightPixels,
            settings = settings,
            density = resources.displayMetrics.density,
            dpToPx = { value -> dp(value) }
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        val curOrientation = resources.configuration.orientation
        val curScreenHeight = resources.displayMetrics.heightPixels
        if (curOrientation != lastRenderedOrientation || curScreenHeight != lastRenderedScreenHeightPx) {
            render()
        }
    }

    fun onHostConfigurationChanged(systemDark: Boolean) {
        val curOrientation = resources.configuration.orientation
        val curScreenHeight = resources.displayMetrics.heightPixels
        if (isSystemDark != systemDark ||
            curOrientation != lastRenderedOrientation ||
            curScreenHeight != lastRenderedScreenHeightPx
        ) {
            isSystemDark = systemDark
            render()
        }
    }

    private fun clearSuggestionRowRefs() {
        suggestionSlotContainer = null
        suggestionPlaceholderView = null
        suggestionChipViews.clear()
        suggestionEditBtn = null
        suggestionEditIcon = null
    }

    private fun clearCalculatorRowRefs() {
        calculatorScrollView = null
        calculatorExpressionView = null
        calculatorLiveResultView = null
        calculatorInsertBtn = null
        calculatorInsertIcon = null
    }

    private fun render() {
        dismissPopups()
        clearSuggestionRowRefs()
        clearCalculatorRowRefs()
        lastRenderedOrientation = resources.configuration.orientation
        lastRenderedScreenHeightPx = resources.displayMetrics.heightPixels
        val dim = resolveDimensions()
        resolvedDimensions = dim
        val colors = resolveColors()
        applyKeyboardBackground(colors)
        setPadding(dim.outerPadHorizontalPx, dim.outerPadTopPx, dim.outerPadHorizontalPx, dim.outerPadBottomPx)

        contextRowContainer.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            dim.contextRowHeightPx
        )
        toolbarContainer.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            dim.toolbarHeightPx
        ).apply {
            topMargin = dim.toolbarTopMarginPx
            bottomMargin = dim.toolbarBottomMarginPx
        }
        displayAreaContainer.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            dim.displayAreaHeightPx
        )

        renderContextRow(colors)
        renderToolbar(colors)
        renderDisplayArea(colors)
    }

    // ========== SECTION 1: CONTEXT ROW (SUGGESTIONS, CALCULATOR, SYMBOL CATEGORIES, OR VOICE) ==========

    private fun renderContextRow(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        contextRowContainer.setPadding(
            dim.outerPadHorizontalPx,
            dim.contextRowVerticalPadPx,
            dim.outerPadHorizontalPx,
            dim.contextRowVerticalPadPx
        )

        if (isVoiceListening || !voiceStatusMessage.isNullOrEmpty()) {
            symbolTabScrollView = null
            clearSuggestionRowRefs()
            clearCalculatorRowRefs()
            contextRowContainer.removeAllViews()
            renderVoiceStatusInContextRow(colors)
            return
        }

        if (displayMode == DisplayPanelMode.SYMBOL) {
            clearSuggestionRowRefs()
            clearCalculatorRowRefs()
            contextRowContainer.removeAllViews()
            renderSymbolCategoryTabs(colors)
            return
        }

        if (displayMode == DisplayPanelMode.NUMBER) {
            symbolTabScrollView = null
            clearSuggestionRowRefs()
            val cachedExpr = calculatorExpressionView
            val cachedScroll = calculatorScrollView
            if (cachedExpr != null && cachedScroll != null && cachedScroll.parent === contextRowContainer) {
                updateCalculatorContextRow(colors, scrollToEnd = false)
            } else {
                clearCalculatorRowRefs()
                contextRowContainer.removeAllViews()
                renderCalculatorContextRow(colors)
            }
            return
        }

        symbolTabScrollView = null
        clearCalculatorRowRefs()
        val cachedSlot = suggestionSlotContainer
        if (cachedSlot != null && cachedSlot.parent === contextRowContainer) {
            updateSuggestionRowContent(colors)
        } else {
            clearSuggestionRowRefs()
            contextRowContainer.removeAllViews()
            renderSuggestionRow(colors)
        }
    }

    private fun renderCalculatorContextRow(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val leftSlot = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedDrawable(colors.contextBg, 7)
            setPadding(dp(6), dim.contextChipVerticalPadPx, dp(6), dim.contextChipVerticalPadPx)
        }

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isFillViewport = true
        }

        val exprView = TextView(context).apply {
            setPadding(dp(2), 0, dp(4), 0)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            maxLines = 1
            setSingleLine(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.scaleUiFont(13.5f, minSp = 9f))
        }
        scroll.addView(
            exprView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        calculatorScrollView = scroll
        calculatorExpressionView = exprView
        leftSlot.addView(scroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val liveResultView = TextView(context).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.contextChipTextSizeSp)
            maxWidth = dp(128)
            setPadding(dp(8), 0, dp(8), 0)
            visibility = View.GONE
        }
        calculatorLiveResultView = liveResultView
        leftSlot.addView(
            liveResultView,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                marginStart = dp(4)
            }
        )

        contextRowContainer.addView(leftSlot, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val insertBtn = FrameLayout(context).apply {
            contentDescription = context.getString(R.string.calc_insert_result_desc)
            setOnClickListener {
                val expr = syncedNumericExpression
                val eval = SmartCalculatorEngine.evaluate(expr, numericLanguage)
                if (expr.isNotEmpty() && eval is CalculatorEvaluation.Valid) {
                    performKeyFeedback(this)
                    listener?.onReplaceNumericExpressionWithResult(expr, eval.formattedResult)
                }
            }
        }
        val insertIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_insert_result)
        }
        insertBtn.addView(
            insertIcon,
            FrameLayout.LayoutParams(dim.contextActionIconPx, dim.contextActionIconPx, Gravity.CENTER)
        )
        calculatorInsertBtn = insertBtn
        calculatorInsertIcon = insertIcon
        contextRowContainer.addView(
            insertBtn,
            LayoutParams(dim.contextActionWidthPx, LayoutParams.MATCH_PARENT).apply {
                marginStart = dp(6)
            }
        )

        updateCalculatorContextRow(colors, scrollToEnd = true)
    }

    private fun updateCalculatorContextRow(colors: ResolvedThemePalette, scrollToEnd: Boolean) {
        val exprView = calculatorExpressionView ?: return
        val scrollView = calculatorScrollView
        val liveResultView = calculatorLiveResultView ?: return
        val insertBtn = calculatorInsertBtn ?: return
        val insertIcon = calculatorInsertIcon ?: return

        val expr = syncedNumericExpression
        val role = if (numericLanguage == KeyboardLanguage.BENGALI) {
            KeyFontRole.BENGALI
        } else {
            KeyFontRole.ENGLISH
        }
        val hintText = context.getString(
            if (numericLanguage == KeyboardLanguage.BENGALI) R.string.calc_hint else R.string.calc_hint_en
        )

        (scrollView?.parent as? View)?.background = roundedDrawable(colors.contextBg, 7)

        if (expr.isEmpty()) {
            exprView.text = hintText
            exprView.setTextColor(colors.muted)
            exprView.typeface = fontManager.resolveTypeface(hintText, role, settings.keyFontWeight.weight)
        } else {
            exprView.text = expr
            exprView.setTextColor(colors.text)
            exprView.typeface = fontManager.resolveTypeface(expr, role, settings.keyFontWeight.weight)
        }

        val eval = SmartCalculatorEngine.evaluate(expr, numericLanguage)
        when (eval) {
            is CalculatorEvaluation.Valid -> {
                val label = "= ${eval.formattedResult}"
                liveResultView.visibility = View.VISIBLE
                liveResultView.text = label
                liveResultView.setTextColor(
                    if (numericEvaluationHighlighted) colors.toolbarActiveIcon else colors.accent
                )
                liveResultView.typeface = fontManager.resolveTypeface(label, role, 700)
                liveResultView.background = roundedDrawable(
                    if (numericEvaluationHighlighted) colors.toolbarActiveBg else colors.specialBg,
                    6
                )

                insertBtn.isEnabled = true
                insertBtn.isClickable = true
                insertBtn.alpha = 1f
                insertBtn.background = roundedDrawable(colors.toolbarActiveBg, 7)
                insertIcon.setColorFilter(colors.toolbarActiveIcon)
            }
            is CalculatorEvaluation.DivisionByZero -> {
                val msg = context.getString(
                    if (numericLanguage == KeyboardLanguage.BENGALI) R.string.calc_div_zero else R.string.calc_div_zero_en
                )
                liveResultView.visibility = View.VISIBLE
                liveResultView.text = msg
                liveResultView.setTextColor(Color.parseColor("#F87171"))
                liveResultView.typeface = fontManager.resolveTypeface(msg, role, 600)
                liveResultView.background = roundedDrawable(colors.specialBg, 6)

                insertBtn.isEnabled = false
                insertBtn.isClickable = false
                insertBtn.alpha = 0.35f
                insertBtn.background = roundedDrawable(colors.contextBg, 7)
                insertIcon.setColorFilter(colors.muted)
            }
            is CalculatorEvaluation.Invalid -> {
                if (numericEvaluationHighlighted) {
                    val msg = context.getString(
                        if (numericLanguage == KeyboardLanguage.BENGALI) R.string.calc_error else R.string.calc_error_en
                    )
                    liveResultView.visibility = View.VISIBLE
                    liveResultView.text = msg
                    liveResultView.setTextColor(Color.parseColor("#F87171"))
                    liveResultView.typeface = fontManager.resolveTypeface(msg, role, 600)
                    liveResultView.background = roundedDrawable(colors.specialBg, 6)
                } else {
                    liveResultView.visibility = View.GONE
                    liveResultView.text = ""
                }
                insertBtn.isEnabled = false
                insertBtn.isClickable = false
                insertBtn.alpha = 0.35f
                insertBtn.background = roundedDrawable(colors.contextBg, 7)
                insertIcon.setColorFilter(colors.muted)
            }
            is CalculatorEvaluation.Empty,
            is CalculatorEvaluation.PlainNumber,
            is CalculatorEvaluation.Incomplete -> {
                liveResultView.visibility = View.GONE
                liveResultView.text = ""
                insertBtn.isEnabled = false
                insertBtn.isClickable = false
                insertBtn.alpha = 0.35f
                insertBtn.background = roundedDrawable(colors.contextBg, 7)
                insertIcon.setColorFilter(colors.muted)
            }
        }

        if (scrollToEnd && scrollView != null) {
            scrollView.post {
                val svWidth = scrollView.width
                if (svWidth <= 0) return@post
                if (expr.isEmpty()) {
                    scrollView.scrollTo(0, 0)
                } else {
                    val maxScroll = (exprView.width - svWidth).coerceAtLeast(0)
                    scrollView.scrollTo(maxScroll, 0)
                }
            }
        }
    }

    private fun renderVoiceStatusInContextRow(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        if (isVoiceListening) {
            val wave = VoiceWaveformView(context).apply {
                setBarColor(colors.accent)
                setListening(true)
            }
            voiceWaveformView = wave
            contextRowContainer.addView(
                wave,
                LayoutParams(dp(44), LayoutParams.MATCH_PARENT).apply {
                    marginEnd = dp(6)
                }
            )
        } else {
            voiceWaveformView?.setListening(false)
            voiceWaveformView = null
        }

        val msgView = TextView(context).apply {
            text = voiceStatusMessage ?: context.getString(
                R.string.msg_mic_listening,
                if (language == KeyboardLanguage.BENGALI) "বাংলা" else "English"
            )
            setTextColor(if (isVoiceListening) colors.accent else colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.contextPlaceholderTextSizeSp)
            typeface = fontManager.resolveTypeface(
                text.toString(),
                KeyFontRole.BENGALI,
                weightForRole(KeyFontRole.BENGALI)
            )
            ellipsize = TextUtils.TruncateAt.END
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
        }
        contextRowContainer.addView(msgView, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val cancelBtn = TextView(context).apply {
            text = if (isVoiceListening) "Stop" else "OK"
            setTextColor(colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.contextPlaceholderTextSizeSp)
            gravity = Gravity.CENTER
            setPadding(dp(10), dim.contextChipVerticalPadPx, dp(10), dim.contextChipVerticalPadPx)
            background = roundedDrawable(colors.specialBg, 6)
            setOnClickListener {
                voiceStatusMessage = null
                isVoiceListening = false
                voiceWaveformView?.setListening(false)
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

    private fun renderSuggestionRow(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val slotContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val placeholder = TextView(context).apply {
            text = "PROBHAT FERI"
            setTextColor(colors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.contextPlaceholderTextSizeSp)
            typeface = fontManager.resolveTypeface(
                "PROBHAT FERI",
                KeyFontRole.ENGLISH,
                settings.keyFontWeight.weight
            )
            gravity = Gravity.CENTER
        }
        slotContainer.addView(placeholder, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        for (i in 0 until 3) {
            val chip = TextView(context).apply {
                setTextColor(colors.contextText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.contextChipTextSizeSp)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(8), dim.contextChipVerticalPadPx, dp(8), dim.contextChipVerticalPadPx)
                background = roundedDrawable(colors.contextBg, 7)
                visibility = View.GONE
                setOnClickListener { v ->
                    val word = v.tag as? String ?: return@setOnClickListener
                    performKeyFeedback(v)
                    listener?.onSuggestionSelected(word)
                }
            }
            slotContainer.addView(
                chip,
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i < 2) marginEnd = dp(5)
                }
            )
            suggestionChipViews.add(chip)
        }

        suggestionSlotContainer = slotContainer
        suggestionPlaceholderView = placeholder
        contextRowContainer.addView(slotContainer, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        // Compact Editing Tools trigger at far right of Context Row
        val editActive = displayMode == DisplayPanelMode.EDITING
        val editBtn = FrameLayout(context).apply {
            background = roundedDrawable(
                if (editActive) colors.toolbarActiveBg else colors.contextBg,
                7
            )
            tag = editActive
            contentDescription = context.getString(R.string.toolbar_edit)
            setOnClickListener {
                performKeyFeedback(this)
                cancelVoiceIfActive()
                isEditingSelectActive = false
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
            setColorFilter(if (editActive) colors.toolbarActiveIcon else colors.contextText)
        }
        editBtn.addView(
            editIcon,
            FrameLayout.LayoutParams(dim.contextActionIconPx, dim.contextActionIconPx, Gravity.CENTER)
        )
        suggestionEditBtn = editBtn
        suggestionEditIcon = editIcon
        contextRowContainer.addView(
            editBtn,
            LayoutParams(dim.contextActionWidthPx, LayoutParams.MATCH_PARENT).apply {
                marginStart = dp(6)
            }
        )

        updateSuggestionRowContent(colors)
    }

    private fun updateSuggestionRowContent(colors: ResolvedThemePalette) {
        val visibleSuggestions = suggestions.take(3)
        val placeholder = suggestionPlaceholderView
        if (visibleSuggestions.isEmpty()) {
            placeholder?.visibility = View.VISIBLE
            for (chip in suggestionChipViews) {
                chip.visibility = View.GONE
                chip.tag = null
            }
        } else {
            placeholder?.visibility = View.GONE
            val role = if (language == KeyboardLanguage.BENGALI) {
                KeyFontRole.BENGALI
            } else {
                KeyFontRole.ENGLISH
            }
            for (i in suggestionChipViews.indices) {
                val chip = suggestionChipViews[i]
                if (i < visibleSuggestions.size) {
                    val word = visibleSuggestions[i]
                    chip.visibility = View.VISIBLE
                    if (chip.tag != word) {
                        chip.tag = word
                        chip.text = word
                        chip.typeface = fontManager.resolveTypeface(word, role, settings.keyFontWeight.weight)
                    }
                    (chip.layoutParams as? LayoutParams)?.let { lp ->
                        val desiredEnd = if (i < visibleSuggestions.lastIndex) dp(5) else 0
                        if (lp.marginEnd != desiredEnd) {
                            lp.marginEnd = desiredEnd
                            chip.layoutParams = lp
                        }
                    }
                } else {
                    chip.visibility = View.GONE
                    chip.tag = null
                }
            }
        }

        val editActive = displayMode == DisplayPanelMode.EDITING
        val editBtn = suggestionEditBtn
        if (editBtn != null && editBtn.tag != editActive) {
            editBtn.tag = editActive
            editBtn.background = roundedDrawable(
                if (editActive) colors.toolbarActiveBg else colors.contextBg,
                7
            )
            suggestionEditIcon?.setColorFilter(
                if (editActive) colors.toolbarActiveIcon else colors.contextText
            )
        }
    }

    private fun renderSymbolCategoryTabs(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        var selectedTabView: View? = null

        SymbolLayout.CATEGORY_ORDER.forEachIndexed { idx, category ->
            val selected = category == activeSymbolCategory
            val tab = TextView(context).apply {
                text = category.title
                setTextColor(if (selected) colors.toolbarActiveIcon else colors.contextText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.contextPlaceholderTextSizeSp)
                typeface = fontManager.resolveTypeface(
                    category.title,
                    KeyFontRole.ENGLISH,
                    settings.keyFontWeight.weight
                )
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(dp(10), dim.contextChipVerticalPadPx, dp(10), dim.contextChipVerticalPadPx)
                background = roundedDrawable(
                    if (selected) colors.toolbarActiveBg else colors.contextBg,
                    7
                )
                setOnClickListener {
                    performKeyFeedback(this)
                    if (activeSymbolCategory != category) {
                        lastSymbolTabScrollX = scroll.scrollX
                        animateSymbolTabScroll = true
                        activeSymbolCategory = category
                        generalSymbolGridMode = false
                        shiftState = ShiftState.OFF
                        renderContextRow(colors)
                        renderDisplayArea(colors)
                    }
                }
            }
            if (selected) {
                selectedTabView = tab
            }
            row.addView(
                tab,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                    if (idx < SymbolLayout.CATEGORY_ORDER.lastIndex) marginEnd = dp(4)
                }
            )
        }

        scroll.addView(row)
        symbolTabScrollView = scroll
        contextRowContainer.addView(scroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        scrollTabIntoSmartCenter(
            scrollView = scroll,
            tabView = selectedTabView,
            previousScrollX = lastSymbolTabScrollX,
            animate = animateSymbolTabScroll
        ) { targetX ->
            lastSymbolTabScrollX = targetX
            animateSymbolTabScroll = false
        }

        if (activeSymbolCategory == SymbolCategory.GENERAL) {
            val toggleBtn = TextView(context).apply {
                text = if (generalSymbolGridMode) "Keypad" else "All"
                setTextColor(if (generalSymbolGridMode) colors.toolbarActiveIcon else colors.contextText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.contextSecondaryTextSizeSp)
                typeface = fontManager.resolveTypeface(text.toString(), KeyFontRole.ENGLISH, 600)
                gravity = Gravity.CENTER
                setPadding(dp(9), dim.contextChipVerticalPadPx, dp(9), dim.contextChipVerticalPadPx)
                background = roundedDrawable(
                    if (generalSymbolGridMode) colors.toolbarActiveBg else colors.specialBg,
                    7
                )
                setOnClickListener {
                    performKeyFeedback(this)
                    lastSymbolTabScrollX = scroll.scrollX
                    animateSymbolTabScroll = false
                    generalSymbolGridMode = !generalSymbolGridMode
                    renderContextRow(colors)
                    renderDisplayArea(colors)
                }
            }
            contextRowContainer.addView(
                toggleBtn,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                    marginStart = dp(4)
                }
            )
        }
    }

    // ========== SECTION 2: MAIN TOOLBAR (SETTINGS, THEME, EMOJI, MIC, NUMBER, CLIPBOARD, KEYBOARD) ==========

    private enum class ToolbarHighlight {
        NONE,
        KEYBOARD,
        NUMBER,
        EMOJI,
        MIC,
        CLIPBOARD
    }

    private fun resolveToolbarHighlight(): ToolbarHighlight {
        return when {
            isVoiceListening -> ToolbarHighlight.MIC
            displayMode == DisplayPanelMode.NUMBER -> ToolbarHighlight.NUMBER
            displayMode == DisplayPanelMode.EMOJI -> ToolbarHighlight.EMOJI
            displayMode == DisplayPanelMode.CLIPBOARD -> ToolbarHighlight.CLIPBOARD
            displayMode == DisplayPanelMode.NORMAL -> ToolbarHighlight.KEYBOARD
            else -> ToolbarHighlight.NONE
        }
    }

    private data class ToolbarActionItem(
        val id: ToolbarHighlight,
        val iconRes: Int? = null,
        val labelText: String? = null,
        val labelFontRole: KeyFontRole = KeyFontRole.ENGLISH,
        val contentDescription: String,
        val isActive: Boolean,
        val isMic: Boolean = false,
        val onClick: () -> Unit
    )

    private fun renderToolbar(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        toolbarContainer.removeAllViews()
        val borderAlpha = Color.argb(
            64,
            Color.red(colors.borderColor),
            Color.green(colors.borderColor),
            Color.blue(colors.borderColor)
        )
        toolbarContainer.background = GradientDrawable().apply {
            setColor(colors.toolbarBg)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), borderAlpha)
        }
        toolbarContainer.setPadding(dp(4), dim.toolbarVerticalPadPx, dp(4), dim.toolbarVerticalPadPx)

        val darkActive = isDarkThemeActive()
        val themeIcon = if (darkActive) R.drawable.ic_sun else R.drawable.ic_moon
        val activeHighlight = resolveToolbarHighlight()
        val numberBtnLabel = if (language == KeyboardLanguage.BENGALI) "১২৩" else "123"
        val numberBtnRole = if (language == KeyboardLanguage.BENGALI) KeyFontRole.BENGALI else KeyFontRole.ENGLISH

        val actions = buildList {
            add(
                ToolbarActionItem(
                    id = ToolbarHighlight.NONE,
                    iconRes = R.drawable.ic_settings,
                    contentDescription = context.getString(R.string.toolbar_settings),
                    isActive = false
                ) {
                    cancelVoiceIfActive()
                    listener?.onOpenSettings()
                }
            )
            add(
                ToolbarActionItem(
                    id = ToolbarHighlight.NONE,
                    iconRes = themeIcon,
                    contentDescription = context.getString(R.string.toolbar_theme),
                    isActive = false
                ) {
                    val next = if (darkActive) KeyboardThemeMode.LIGHT else KeyboardThemeMode.DARK
                    listener?.onThemeToggleRequested(next)
                }
            )
            add(
                ToolbarActionItem(
                    id = ToolbarHighlight.EMOJI,
                    iconRes = R.drawable.ic_emoji,
                    contentDescription = context.getString(R.string.toolbar_emoji),
                    isActive = activeHighlight == ToolbarHighlight.EMOJI
                ) {
                    cancelVoiceIfActive()
                    isEditingSelectActive = false
                    if (displayMode == DisplayPanelMode.EMOJI) {
                        displayMode = DisplayPanelMode.NORMAL
                    } else {
                        // Default to Recent tab; if empty, show Smileys & Emotion automatically.
                        activeEmojiCategoryIndex = if (settings.recentEmojis.isNotEmpty()) 0 else 1
                        lastEmojiTabScrollX = 0
                        animateEmojiTabScroll = false
                        displayMode = DisplayPanelMode.EMOJI
                    }
                    activeSymbolCategory = SymbolCategory.GENERAL
                    generalSymbolGridMode = false
                    lastSymbolTabScrollX = 0
                    animateSymbolTabScroll = false
                    symbolTabScrollView = null
                    render()
                }
            )
            add(
                ToolbarActionItem(
                    id = ToolbarHighlight.MIC,
                    iconRes = R.drawable.ic_mic,
                    contentDescription = context.getString(R.string.toolbar_mic),
                    isActive = activeHighlight == ToolbarHighlight.MIC,
                    isMic = true
                ) {
                    isEditingSelectActive = false
                    if (!isVoiceListening && displayMode != DisplayPanelMode.NORMAL) {
                        displayMode = DisplayPanelMode.NORMAL
                        activeSymbolCategory = SymbolCategory.GENERAL
                        generalSymbolGridMode = false
                        lastSymbolTabScrollX = 0
                        animateSymbolTabScroll = false
                        symbolTabScrollView = null
                        render()
                    }
                    listener?.onToggleVoiceTyping()
                }
            )
            add(
                ToolbarActionItem(
                    id = ToolbarHighlight.NUMBER,
                    labelText = numberBtnLabel,
                    labelFontRole = numberBtnRole,
                    contentDescription = context.getString(R.string.toolbar_number),
                    isActive = activeHighlight == ToolbarHighlight.NUMBER
                ) {
                    cancelVoiceIfActive()
                    isEditingSelectActive = false
                    val openingNumeric = displayMode != DisplayPanelMode.NUMBER
                    if (openingNumeric) {
                        numericLanguage = language
                        numericEvaluationHighlighted = false
                        displayMode = DisplayPanelMode.NUMBER
                    } else {
                        displayMode = DisplayPanelMode.NORMAL
                    }
                    activeSymbolCategory = SymbolCategory.GENERAL
                    generalSymbolGridMode = false
                    lastSymbolTabScrollX = 0
                    animateSymbolTabScroll = false
                    symbolTabScrollView = null
                    render()
                    if (openingNumeric) {
                        listener?.onNumericPanelOpened()
                    }
                }
            )
            if (!isClipboardHiddenInPassword()) {
                add(
                    ToolbarActionItem(
                        id = ToolbarHighlight.CLIPBOARD,
                        iconRes = R.drawable.ic_clipboard,
                        contentDescription = context.getString(R.string.toolbar_clipboard),
                        isActive = activeHighlight == ToolbarHighlight.CLIPBOARD
                    ) {
                        cancelVoiceIfActive()
                        isEditingSelectActive = false
                        pendingConfirmation = null
                        if (displayMode == DisplayPanelMode.CLIPBOARD) {
                            displayMode = DisplayPanelMode.NORMAL
                        } else {
                            activeClipboardTab = ClipboardTab.RECENT
                            displayMode = DisplayPanelMode.CLIPBOARD
                            listener?.onClipboardOpened()
                        }
                        activeSymbolCategory = SymbolCategory.GENERAL
                        generalSymbolGridMode = false
                        lastSymbolTabScrollX = 0
                        animateSymbolTabScroll = false
                        symbolTabScrollView = null
                        render()
                    }
                )
            }
            add(
                ToolbarActionItem(
                    id = ToolbarHighlight.KEYBOARD,
                    iconRes = R.drawable.ic_keyboard_return,
                    contentDescription = context.getString(R.string.toolbar_reset_keyboard),
                    isActive = activeHighlight == ToolbarHighlight.KEYBOARD
                ) {
                    cancelVoiceIfActive()
                    isEditingSelectActive = false
                    if (displayMode != DisplayPanelMode.NORMAL || shiftState != ShiftState.OFF) {
                        displayMode = DisplayPanelMode.NORMAL
                        activeSymbolCategory = SymbolCategory.GENERAL
                        generalSymbolGridMode = false
                        lastSymbolTabScrollX = 0
                        animateSymbolTabScroll = false
                        symbolTabScrollView = null
                        lastEmojiTabScrollX = 0
                        animateEmojiTabScroll = false
                        shiftState = ShiftState.OFF
                        dismissPopups()
                        render()
                    } else {
                        renderToolbar(resolveColors())
                    }
                }
            )
        }

        actions.forEachIndexed { idx, item ->
            val isMicActive = item.isMic && item.isActive
            val pillBg = when {
                isMicActive -> Color.parseColor("#EF4444")
                item.isActive -> colors.toolbarActiveBg
                else -> Color.TRANSPARENT
            }
            val iconTint = when {
                isMicActive -> Color.WHITE
                item.isActive -> colors.toolbarActiveIcon
                else -> colors.toolbarIcon
            }
            val btn = FrameLayout(context).apply {
                background = if (pillBg == Color.TRANSPARENT) null else roundedDrawable(pillBg, 8)
                contentDescription = item.contentDescription
                setOnClickListener {
                    performKeyFeedback(this)
                    item.onClick()
                }
            }
            val label = item.labelText
            if (label != null) {
                val tv = TextView(context).apply {
                    text = label
                    setTextColor(iconTint)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.toolbarTextSizeSp)
                    typeface = fontManager.resolveTypeface(label, item.labelFontRole, 700)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    includeFontPadding = item.labelFontRole == KeyFontRole.BENGALI
                }
                btn.addView(tv, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            } else if (item.iconRes != null) {
                val iv = ImageView(context).apply {
                    setImageResource(item.iconRes)
                    setColorFilter(iconTint)
                }
                btn.addView(iv, FrameLayout.LayoutParams(dim.toolbarIconSizePx, dim.toolbarIconSizePx, Gravity.CENTER))
            }
            toolbarContainer.addView(
                btn,
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx < actions.lastIndex) marginEnd = dp(2)
                }
            )
        }
    }

    // ========== SECTION 3: KEYBOARD DISPLAY AREA (FIXED HEIGHT) ==========

    private fun renderDisplayArea(colors: ResolvedThemePalette, preservePreviewBubble: Boolean = false) {
        if (preservePreviewBubble) {
            if (activePopup?.isShowing == true) {
                runCatching { activePopup?.dismiss() }
            }
            activePopup = null
        } else {
            dismissPopups()
        }
        if (displayMode != DisplayPanelMode.CLIPBOARD) {
            pendingConfirmation = null
        }
        cancelEnterHoldAnimation()
        enterKeyIconView?.animate()?.cancel()
        enterKeyContainer = null
        enterKeyIconView = null
        enterHoldFillDrawable = null
        val poolSignature = computeViewPoolSignature(colors)
        if (poolSignature != lastViewPoolSignature) {
            clipboardViewPool.clear()
            emojiViewPool.clear()
            symbolViewPool.clear()
            lastViewPoolSignature = poolSignature
        }
        clipboardAdapterRef = null
        clipboardRecyclerRef = null
        clipboardEmptyViewRef = null
        clipboardClearBtnRef = null
        clipboardPinnedTabRef = null
        clipboardRecentTabRef = null
        clipboardPaletteRef = null
        displayAreaContainer.removeAllViews()

        when (displayMode) {
            DisplayPanelMode.NORMAL -> renderNormalKeyboard(colors)
            DisplayPanelMode.NUMBER -> renderNumberKeyboard(colors)
            DisplayPanelMode.SYMBOL -> {
                if (activeSymbolCategory == SymbolCategory.GENERAL && !generalSymbolGridMode) {
                    // Warm General category JSON lazily in background without touching other categories.
                    SymbolLayout.loadCategoryAsync(context, SymbolCategory.GENERAL) { }
                    renderGeneralSymbolKeyboard(colors)
                } else {
                    renderCategorySymbolPanel(colors)
                }
            }
            DisplayPanelMode.CLIPBOARD -> {
                renderClipboardPanel(colors)
                pendingConfirmation?.let { renderClipboardConfirmOverlay(it, colors) }
            }
            DisplayPanelMode.EMOJI -> renderEmojiPanel(colors)
            DisplayPanelMode.EDITING -> renderEditingPanel(colors)
        }
    }

    private fun renderNumberKeyboard(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val spacingPx = dim.keySpacingPx
        val digitRole = if (numericLanguage == KeyboardLanguage.BENGALI) {
            KeyFontRole.BENGALI
        } else {
            KeyFontRole.ENGLISH
        }
        val baseDigitSizeSp = if (numericLanguage == KeyboardLanguage.BENGALI) {
            settings.bengaliFontSizeSp.toFloat().coerceAtMost(20f)
        } else {
            settings.englishFontSizeSp.toFloat().coerceAtMost(20f)
        }
        val digitSizeSp = dim.scaleKeyFont(baseDigitSizeSp)

        fun digitLabel(enDigit: Int): String {
            return if (numericLanguage == KeyboardLanguage.BENGALI) {
                val idx = if (enDigit == 0) 9 else enDigit - 1
                ProbhatBanglaLayout.BENGALI_DIGITS[idx]
            } else {
                enDigit.toString()
            }
        }

        fun sendNumericToken(token: String) {
            cancelVoiceIfActive()
            numericEvaluationHighlighted = false
            listener?.onNumericKeyInput(token)
        }

        fun buildNumberDigitKey(enDigit: Int): View {
            val label = digitLabel(enDigit)
            return buildTextKey(
                label = label,
                hint = null,
                keyId = null,
                isSpecial = false,
                fontRole = digitRole,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = digitSizeSp,
                enablePreviewBubble = true,
                onTap = { sendNumericToken(label) }
            )
        }

        fun buildCalcOpKey(label: String, isAccentAction: Boolean = false, onTap: () -> Unit): View {
            return buildTextKey(
                label = label,
                hint = null,
                keyId = null,
                isSpecial = true,
                fontRole = KeyFontRole.ASCII_SYMBOL,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = dim.calcOpTextSizeSp,
                enablePreviewBubble = true,
                bgColorOverride = if (isAccentAction) colors.toolbarActiveBg else colors.specialBg,
                textColorOverride = if (isAccentAction) colors.toolbarActiveIcon else colors.specialKeyText,
                onTap = onTap
            )
        }

        // Row 1 (6 Bracket Keys): { | } | [ | ] | ( | )
        val bracketRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
        val brackets = listOf("{", "}", "[", "]", "(", ")")
        brackets.forEachIndexed { idx, bracket ->
            bracketRow.addView(
                buildTextKey(
                    label = bracket,
                    hint = null,
                    keyId = null,
                    isSpecial = true,
                    fontRole = KeyFontRole.ASCII_SYMBOL,
                    colors = colors,
                    directShiftChar = null,
                    comboPopupOptions = emptyList(),
                    textSizeOverrideSp = dim.bracketKeyTextSizeSp,
                    enablePreviewBubble = true,
                    onTap = { sendNumericToken(bracket) }
                ),
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx < brackets.lastIndex) marginEnd = spacingPx
                }
            )
        }
        root.addView(bracketRow, LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.85f).apply {
            bottomMargin = spacingPx
        })

        // Rows 2-4 (5 Keys each):
        // Row 2: + | 1 | 2 | 3 | %
        // Row 3: − | 4 | 5 | 6 | =
        // Row 4: × | 7 | 8 | 9 | 🌐
        val rowSpecs = listOf(
            Triple("+", listOf(1, 2, 3), "%"),
            Triple("−", listOf(4, 5, 6), "="),
            Triple("×", listOf(7, 8, 9), "LANG")
        )

        rowSpecs.forEach { (leftOp, digits, rightKey) ->
            val row = createRowLayout(spacingPx, horizontalPaddingPx = 0)
            row.addView(
                buildCalcOpKey(leftOp) { sendNumericToken(leftOp) },
                LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f).apply { marginEnd = spacingPx }
            )
            digits.forEach { d ->
                row.addView(
                    buildNumberDigitKey(d),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1.15f).apply { marginEnd = spacingPx }
                )
            }
            val rightView = when (rightKey) {
                "%" -> buildCalcOpKey("%") { sendNumericToken("%") }
                "=" -> buildCalcOpKey("=", isAccentAction = true) {
                    cancelVoiceIfActive()
                    numericEvaluationHighlighted = true
                    updateCalculatorContextRow(resolveColors(), scrollToEnd = false)
                }
                else -> buildIconKey(
                    iconRes = R.drawable.ic_language,
                    iconTint = colors.specialKeyText,
                    bgColor = colors.specialBg,
                    colors = colors,
                    contentDescription = "Numeric Language Switch",
                    onTap = {
                        cancelVoiceIfActive()
                        numericLanguage = if (numericLanguage == KeyboardLanguage.BENGALI) {
                            KeyboardLanguage.ENGLISH
                        } else {
                            KeyboardLanguage.BENGALI
                        }
                        render()
                    }
                )
            }
            row.addView(rightView, LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f))
            root.addView(row, weightedRowParams(spacingPx))
        }

        // Row 5 (5 Keys): ÷ | . | 0 | ⌫ | ↵
        val bottomRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
        bottomRow.addView(
            buildCalcOpKey("÷") { sendNumericToken("÷") },
            LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f).apply { marginEnd = spacingPx }
        )
        bottomRow.addView(
            buildTextKey(
                label = ".",
                hint = null,
                keyId = null,
                isSpecial = true,
                fontRole = KeyFontRole.ASCII_SYMBOL,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = dim.calcDotTextSizeSp,
                enablePreviewBubble = true,
                onTap = { sendNumericToken(".") }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.15f).apply { marginEnd = spacingPx }
        )
        bottomRow.addView(
            buildNumberDigitKey(0),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.15f).apply { marginEnd = spacingPx }
        )
        bottomRow.addView(
            buildIconKey(
                iconRes = R.drawable.ic_backspace,
                iconTint = colors.specialKeyText,
                bgColor = colors.specialBg,
                colors = colors,
                contentDescription = "Backspace",
                repeatOnHold = true,
                isDeleteSound = true,
                onTap = {
                    cancelVoiceIfActive()
                    numericEvaluationHighlighted = false
                    listener?.onNumericBackspace()
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.15f).apply { marginEnd = spacingPx }
        )
        bottomRow.addView(
            buildEnterKey(colors),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f)
        )
        root.addView(bottomRow, weightedRowParams(0))

        displayAreaContainer.addView(
            root,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    private fun renderNormalKeyboard(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val spacingPx = dim.keySpacingPx
        val shifted = shiftState != ShiftState.OFF
        val bengaliTextSizeSp = dim.scaleKeyFont(settings.bengaliFontSizeSp.toFloat())
        val englishTextSizeSp = dim.scaleKeyFont(settings.englishFontSizeSp.toFloat())
        val activeBanglaLayout = LayoutManager.getLayout(
            settings.banglaLayoutId,
            context,
            settings.activeCustomLayoutId
        )

        if (settings.numberRowEnabled) {
            val numRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
            val numRole = if (language == KeyboardLanguage.BENGALI) {
                KeyFontRole.BENGALI
            } else {
                KeyFontRole.ENGLISH
            }
            val baseNumSizeSp = if (language == KeyboardLanguage.BENGALI) {
                settings.bengaliFontSizeSp.toFloat().coerceAtMost(18f)
            } else {
                settings.englishFontSizeSp.toFloat().coerceAtMost(18f)
            }
            val numSizeSp = dim.scaleKeyFont(baseNumSizeSp)
            for (i in 0 until 10) {
                val bnDigit = activeBanglaLayout.bengaliDigits[i]
                val enDigit = EnglishLayout.DIGITS_NORMAL[i]
                val enShift = EnglishLayout.DIGITS_SHIFT[i]
                val isOppositeDigitSwitch = language == KeyboardLanguage.BENGALI || !shifted
                val primary = when {
                    language == KeyboardLanguage.BENGALI -> bnDigit
                    shifted -> enShift
                    else -> enDigit
                }
                val directShiftAlt = when {
                    language == KeyboardLanguage.BENGALI -> enDigit
                    !shifted -> bnDigit
                    else -> enDigit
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
                        bgColorOverride = colors.numberKeyBg,
                        textColorOverride = colors.text,
                        alwaysAllowDirectLongPress = isOppositeDigitSwitch,
                        commitLongPressAsPlainText = isOppositeDigitSwitch,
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

        activeBanglaLayout.rows.forEachIndexed { rowIndex, rowCodes ->
            val padPx = if (rowIndex == 1) dp(16) else 0
            val rowLayout = createRowLayout(spacingPx, horizontalPaddingPx = padPx)

            if (rowIndex == 2) {
                rowLayout.addView(buildShiftKey(colors), LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f).apply {
                    marginEnd = spacingPx
                })
            }

            rowCodes.forEachIndexed { colIndex, code ->
                val view = if (language == KeyboardLanguage.BENGALI) {
                    val mapping = activeBanglaLayout.keys.getValue(code)
                    val rawChar = if (shifted) mapping.shift else mapping.base
                    val rawHint = if (shifted) mapping.base else mapping.shift
                    buildTextKey(
                        label = LayoutManager.displayLabel(rawChar),
                        hint = LayoutManager.displayLabel(rawHint),
                        keyId = if (settings.showKeyIds) mapping.id else null,
                        isSpecial = false,
                        fontRole = KeyFontRole.BENGALI,
                        colors = colors,
                        directShiftChar = rawHint,
                        comboPopupOptions = emptyList(),
                        textSizeOverrideSp = bengaliTextSizeSp,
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
                        textSizeOverrideSp = englishTextSizeSp,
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

    private fun renderGeneralSymbolKeyboard(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val spacingPx = dim.keySpacingPx
        val shifted = shiftState != ShiftState.OFF
        val symbolTextSizeSp = dim.scaleKeyFont(settings.symbolSizeSp.toFloat())
        val upperRowsColumn = LinearLayout(context).apply { orientation = VERTICAL }
        var upperRowCount = SymbolLayout.NORMAL_ROWS.size

        if (settings.numberRowEnabled) {
            upperRowCount++
            val numRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
            val numRole = if (language == KeyboardLanguage.BENGALI) {
                KeyFontRole.BENGALI
            } else {
                KeyFontRole.ENGLISH
            }
            for (i in 0 until 10) {
                val bnDigit = ProbhatBanglaLayout.BENGALI_DIGITS[i]
                val enDigit = EnglishLayout.DIGITS_NORMAL[i]
                val digit = if (language == KeyboardLanguage.BENGALI) bnDigit else enDigit
                val oppositeDigit = ProbhatBanglaLayout.pairedOppositeDigit(digit)
                numRow.addView(
                    buildTextKey(
                        label = digit,
                        hint = oppositeDigit,
                        keyId = null,
                        isSpecial = true,
                        fontRole = numRole,
                        colors = colors,
                        directShiftChar = oppositeDigit,
                        comboPopupOptions = emptyList(),
                        textSizeOverrideSp = symbolTextSizeSp,
                        enablePreviewBubble = true,
                        bgColorOverride = colors.numberKeyBg,
                        textColorOverride = colors.text,
                        alwaysAllowDirectLongPress = true,
                        commitLongPressAsPlainText = true,
                        onTap = { listener?.onCommitText(digit) }
                    ),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (i < 9) marginEnd = spacingPx
                    }
                )
            }
            upperRowsColumn.addView(numRow, weightedRowParams(spacingPx))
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
                        textSizeOverrideSp = symbolTextSizeSp,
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

            upperRowsColumn.addView(rowLayout, weightedRowParams(spacingPx))
        }

        lateinit var swipeContainer: SwipePageContainer
        swipeContainer = SwipePageContainer(
            context = context,
            interceptSlopPx = dp(28).toFloat(),
            swipeThresholdPx = dp(48).toFloat(),
            minFlingVelocityPx = dp(320).toFloat(),
            canIntercept = { activePopup?.isShowing != true },
            onSwipePage = { direction ->
                switchSymbolCategoryByOffset(direction, colors, feedbackAnchor = swipeContainer)
            }
        ).apply {
            addView(
                upperRowsColumn,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        root.addView(swipeContainer, LayoutParams(LayoutParams.MATCH_PARENT, 0, upperRowCount.toFloat()))
        root.addView(buildBottomRow(colors, inSymbolMode = true, includeBackspace = false), weightedRowParams(0))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun renderCategorySymbolPanel(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val spacingPx = dim.keySpacingPx
        val category = activeSymbolCategory
        val requestGen = ++symbolLoadGeneration

        val columns = when (category) {
            SymbolCategory.BANGLA, SymbolCategory.GREEK, SymbolCategory.CURRENCY -> 7
            SymbolCategory.MATH, SymbolCategory.SUPERSCRIPT_SUBSCRIPT, SymbolCategory.SHAPES -> 8
            else -> 6
        }

        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        lateinit var gridHost: SwipePageContainer
        gridHost = SwipePageContainer(
            context = context,
            interceptSlopPx = touchSlop.coerceAtLeast(dp(14)).toFloat(),
            swipeThresholdPx = dp(44).toFloat(),
            minFlingVelocityPx = dp(280).toFloat(),
            canIntercept = { activePopup?.isShowing != true },
            onSwipePage = { direction ->
                switchSymbolCategoryByOffset(direction, colors, feedbackAnchor = gridHost)
            }
        )
        val cellHeightPx = dim.categorySymbolCellHeightPx
        val adapter = SymbolGridAdapter(
            colors = colors,
            cellHeightPx = cellHeightPx,
            cornerRadiusDp = dim.cornerRadiusDp,
            symbolSizeSp = dim.scaleKeyFont(settings.symbolSizeSp.toFloat()),
            spacingPx = spacingPx
        ) { anchor, item ->
            listener?.onExtraSymbolSelected(item)
            if (settings.previewBubbleEnabled) {
                showPreviewBubble(
                    anchor = anchor,
                    label = item.label,
                    role = symbolFontRole(item.output),
                    colors = colors,
                    isSecondaryHighlight = false
                )
                schedulePreviewDismiss()
            }
        }

        val recyclerView = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, columns)
            setRecycledViewPool(symbolViewPool)
            setHasFixedSize(true)
            itemAnimator = null
            setItemViewCacheSize(24)
            overScrollMode = View.OVER_SCROLL_NEVER
            this.adapter = adapter
        }
        val emptyView = buildEmptyMessage(context.getString(R.string.recent_symbols_empty), colors).apply {
            visibility = View.GONE
        }
        gridHost.addView(
            recyclerView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        gridHost.addView(
            emptyView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )

        fun applySymbolItems(items: List<ExtraSymbolItem>) {
            if (requestGen != symbolLoadGeneration ||
                displayMode != DisplayPanelMode.SYMBOL ||
                activeSymbolCategory != category
            ) {
                return
            }
            if (items.isEmpty()) {
                recyclerView.visibility = View.GONE
                emptyView.visibility = View.VISIBLE
            } else {
                emptyView.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
                adapter.submitList(items)
            }
            SymbolLayout.prewarmAdjacentCategories(context, category)
        }

        if (category == SymbolCategory.RECENT) {
            val recent = settings.recentSymbols.take(settings.recentSymbolsLimit.coerceAtMost(30))
            applySymbolItems(recent)
        } else {
            val cached = SymbolLayout.getCachedCategory(category)
            if (cached != null) {
                applySymbolItems(cached)
            } else {
                recyclerView.visibility = View.GONE
                SymbolLayout.loadCategoryAsync(context, category) { loaded ->
                    applySymbolItems(loaded)
                }
            }
        }

        root.addView(gridHost, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = spacingPx
        })
        root.addView(
            buildBottomRow(colors, inSymbolMode = true, includeBackspace = true),
            LayoutParams(LayoutParams.MATCH_PARENT, dim.categorySymbolBottomKeyHeightPx)
        )
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun renderClipboardPanel(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val padMedium = dim.panelPadMediumPx
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            background = roundedDrawable(colors.panelBg, 10)
            setPadding(padMedium, padMedium, padMedium, padMedium)
        }
        val spacingPx = dim.keySpacingPx
        val headerBtnTextSp = if (dim.isLandscape) dim.scaleUiFont(12f, minSp = 9f) else 12f
        val headerBtnPadV = if (dim.isLandscape) (dim.panelPadSmallPx / 2).coerceAtLeast(1) else dp(4)

        val pinnedEntries = clipboardEntries.filter { it.isPinned }
        val recentEntries = clipboardEntries.filter { !it.isPinned }

        // Header Bar: Clear on the LEFT, Pinned & Recent tabs on the RIGHT (Recent default)
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val blockedByPassword = isClipboardHiddenInPassword()
        val canClearRecent = settings.clipboardEnabled && !blockedByPassword && recentEntries.isNotEmpty()
        val clearBtn = TextView(context).apply {
            text = context.getString(R.string.clipboard_clear_label)
            setTextColor(if (canClearRecent) Color.parseColor("#EF4444") else colors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, headerBtnTextSp)
            alpha = if (canClearRecent) 1f else 0.5f
            gravity = Gravity.CENTER
            setPadding(dp(10), headerBtnPadV, dp(10), headerBtnPadV)
            background = roundedDrawable(colors.keyBg, 7)
            isEnabled = canClearRecent
            setOnClickListener {
                val liveRecentCount = clipboardEntries.count { !it.isPinned }
                if (!settings.clipboardEnabled || isClipboardHiddenInPassword() || liveRecentCount <= 0) {
                    return@setOnClickListener
                }
                performKeyFeedback(this)
                pendingConfirmation = KeyboardConfirmState(
                    title = context.getString(R.string.clipboard_confirm_clear_title),
                    message = context.getString(R.string.clipboard_confirm_clear_msg, liveRecentCount),
                    positiveLabel = context.getString(R.string.clipboard_clear_label)
                ) {
                    listener?.onClearUnpinnedClipboard()
                }
                renderDisplayArea(resolveColors())
            }
        }
        header.addView(clearBtn, LayoutParams(LayoutParams.WRAP_CONTENT, dim.clipboardHeaderBtnHeightPx))

        header.addView(View(context), LayoutParams(0, 1, 1f))

        fun buildClipboardTabButton(
            label: String,
            selected: Boolean,
            onClickTab: () -> Unit
        ): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(if (selected) colors.toolbarActiveIcon else colors.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, headerBtnTextSp)
                gravity = Gravity.CENTER
                setPadding(dp(12), headerBtnPadV, dp(12), headerBtnPadV)
                background = roundedDrawable(
                    if (selected) colors.toolbarActiveBg else colors.specialBg,
                    7
                )
                setOnClickListener {
                    performKeyFeedback(this)
                    onClickTab()
                }
            }
        }

        val pinnedLabel = if (pinnedEntries.isNotEmpty()) {
            "${context.getString(R.string.clipboard_tab_pinned)} (${pinnedEntries.size})"
        } else {
            context.getString(R.string.clipboard_tab_pinned)
        }
        val recentLabel = if (recentEntries.isNotEmpty()) {
            "${context.getString(R.string.clipboard_tab_recent)} (${recentEntries.size})"
        } else {
            context.getString(R.string.clipboard_tab_recent)
        }

        header.addView(
            buildClipboardTabButton(
                label = pinnedLabel,
                selected = activeClipboardTab == ClipboardTab.PINNED
            ) {
                if (activeClipboardTab != ClipboardTab.PINNED) {
                    activeClipboardTab = ClipboardTab.PINNED
                    pendingConfirmation = null
                    renderDisplayArea(resolveColors())
                }
            },
            LayoutParams(LayoutParams.WRAP_CONTENT, dim.clipboardHeaderBtnHeightPx).apply { marginEnd = padMedium }
        )

        header.addView(
            buildClipboardTabButton(
                label = recentLabel,
                selected = activeClipboardTab == ClipboardTab.RECENT
            ) {
                if (activeClipboardTab != ClipboardTab.RECENT) {
                    activeClipboardTab = ClipboardTab.RECENT
                    pendingConfirmation = null
                    renderDisplayArea(resolveColors())
                }
            },
            LayoutParams(LayoutParams.WRAP_CONTENT, dim.clipboardHeaderBtnHeightPx)
        )

        root.addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = spacingPx
        })

        val listHost = FrameLayout(context)
        val itemActionIconPx = if (dim.isLandscape) {
            (dim.clipboardPinBtnSizePx * 0.53f).toInt().coerceAtLeast(dp(12))
        } else {
            dp(18)
        }
        val itemGapPx = if (dim.isLandscape) dim.panelPadSmallPx else dp(4)

        val clipAdapter = ClipboardAdapter(
            colors = colors,
            padVerticalPx = dim.clipboardItemPadVerticalPx,
            cornerRadiusDp = dim.cornerRadiusDp,
            itemTextSizeSp = dim.clipboardItemTextSizeSp,
            metaTextSizeSp = if (dim.isLandscape) dim.scaleUiFont(9.5f, minSp = 8f) else 9.5f,
            actionBtnSizePx = dim.clipboardPinBtnSizePx,
            actionIconPx = itemActionIconPx,
            itemGapPx = itemGapPx,
            onPaste = { entry ->
                listener?.onPasteClipboardItem(entry)
            },
            onTogglePin = { entry ->
                listener?.onTogglePinClipboardItem(entry)
            },
            onRequestDelete = { entry ->
                pendingConfirmation = KeyboardConfirmState(
                    title = context.getString(R.string.clipboard_confirm_delete_title),
                    message = context.getString(R.string.clipboard_confirm_delete_msg, entry.deleteSnippet),
                    positiveLabel = context.getString(R.string.action_delete)
                ) {
                    listener?.onDeleteClipboardItem(entry)
                }
                renderDisplayArea(resolveColors())
            }
        )

        val recyclerView = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            setRecycledViewPool(clipboardViewPool)
            itemAnimator = null
            setItemViewCacheSize(12)
            overScrollMode = View.OVER_SCROLL_NEVER
            adapter = clipAdapter
        }

        val emptyView = buildEmptyMessage("", colors).apply {
            visibility = View.GONE
        }
        listHost.addView(
            recyclerView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        listHost.addView(
            emptyView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )

        clipboardAdapterRef = clipAdapter
        clipboardRecyclerRef = recyclerView
        clipboardEmptyViewRef = emptyView
        clipboardClearBtnRef = clearBtn
        clipboardPaletteRef = colors

        // Capture tab views from header for zero-rebuild in-place label updates
        clipboardPinnedTabRef = header.getChildAt(2) as? TextView
        clipboardRecentTabRef = header.getChildAt(3) as? TextView

        refreshClipboardPanelInPlace(clipAdapter, recyclerView, colors)

        root.addView(listHost, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = spacingPx
        })
        val bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bottomBar.addView(
            buildSpaceKey(
                label = if (language == KeyboardLanguage.BENGALI) "প্রভাতফেরী" else "English",
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) switchLanguage(1)
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 5.3f).apply {
                marginEnd = spacingPx
            }
        )
        bottomBar.addView(
            buildBackspaceKey(colors),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.35f).apply {
                marginEnd = spacingPx
            }
        )
        bottomBar.addView(
            buildEnterKey(colors),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.35f)
        )
        root.addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dim.bottomUtilityBarHeightPx))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun refreshClipboardPanelInPlace(
        adapter: ClipboardAdapter,
        recyclerView: RecyclerView,
        colors: ResolvedThemePalette
    ) {
        val blockedByPassword = isClipboardHiddenInPassword()
        val pinnedEntries = clipboardEntries.filter { it.isPinned }
        val recentEntries = clipboardEntries.filter { !it.isPinned }
        val visibleEntries = if (activeClipboardTab == ClipboardTab.PINNED) pinnedEntries else recentEntries
        val canClearRecent = settings.clipboardEnabled && !blockedByPassword && recentEntries.isNotEmpty()

        clipboardClearBtnRef?.let { btn ->
            btn.isEnabled = canClearRecent
            btn.alpha = if (canClearRecent) 1f else 0.5f
            btn.setTextColor(if (canClearRecent) Color.parseColor("#EF4444") else colors.muted)
        }
        clipboardPinnedTabRef?.text = if (pinnedEntries.isNotEmpty()) {
            "${context.getString(R.string.clipboard_tab_pinned)} (${pinnedEntries.size})"
        } else {
            context.getString(R.string.clipboard_tab_pinned)
        }
        clipboardRecentTabRef?.text = if (recentEntries.isNotEmpty()) {
            "${context.getString(R.string.clipboard_tab_recent)} (${recentEntries.size})"
        } else {
            context.getString(R.string.clipboard_tab_recent)
        }

        val emptyView = clipboardEmptyViewRef
        when {
            !settings.clipboardEnabled -> {
                recyclerView.visibility = View.GONE
                emptyView?.text = context.getString(R.string.clipboard_disabled_msg)
                emptyView?.visibility = View.VISIBLE
                adapter.submitList(emptyList())
            }
            blockedByPassword -> {
                recyclerView.visibility = View.GONE
                emptyView?.text = context.getString(R.string.clipboard_sensitive_hidden)
                emptyView?.visibility = View.VISIBLE
                adapter.submitList(emptyList())
            }
            visibleEntries.isEmpty() -> {
                recyclerView.visibility = View.GONE
                val emptyRes = if (activeClipboardTab == ClipboardTab.PINNED) {
                    R.string.clipboard_pinned_empty
                } else {
                    R.string.clipboard_recent_empty
                }
                emptyView?.text = context.getString(emptyRes)
                emptyView?.visibility = View.VISIBLE
                adapter.submitList(emptyList())
            }
            else -> {
                emptyView?.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
                adapter.submitList(visibleEntries)
            }
        }
    }

    private fun renderClipboardConfirmOverlay(
        confirm: KeyboardConfirmState,
        colors: ResolvedThemePalette
    ) {
        val scrim = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(175, 0, 0, 0))
            isClickable = true
            isFocusable = true
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setOnClickListener {
                pendingConfirmation = null
                renderDisplayArea(resolveColors())
            }
        }

        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            isClickable = true
            background = GradientDrawable().apply {
                setColor(colors.keyBg)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), colors.borderColor)
            }
        }

        card.addView(TextView(context).apply {
            text = confirm.title
            setTextColor(colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })

        card.addView(TextView(context).apply {
            text = confirm.message
            setTextColor(colors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(6), 0, dp(12))
        })

        val buttonRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.END
        }

        val cancelBtn = TextView(context).apply {
            text = context.getString(R.string.action_cancel)
            setTextColor(colors.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = roundedDrawable(colors.specialBg, 8)
            setOnClickListener {
                performKeyFeedback(this)
                pendingConfirmation = null
                renderDisplayArea(resolveColors())
            }
        }
        buttonRow.addView(cancelBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(8)
        })

        val confirmBtn = TextView(context).apply {
            text = confirm.positiveLabel
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = roundedDrawable(Color.parseColor("#DC2626"), 8)
            setOnClickListener {
                performKeyFeedback(this)
                pendingConfirmation = null
                confirm.onConfirm()
                renderDisplayArea(resolveColors())
            }
        }
        buttonRow.addView(confirmBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        card.addView(buttonRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        scrim.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        displayAreaContainer.addView(
            scrim,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun renderEmojiPanel(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val padSmall = dim.panelPadSmallPx
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            background = roundedDrawable(colors.panelBg, 10)
            setPadding(padSmall, padSmall, padSmall, padSmall)
        }
        val spacingPx = dim.keySpacingPx
        val tabPadV = if (dim.isLandscape) (padSmall / 2).coerceAtLeast(1) else dp(4)

        val tabScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val tabRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val safeCatIdx = activeEmojiCategoryIndex.coerceIn(0, EmojiCatalog.CATEGORIES.lastIndex)
        activeEmojiCategoryIndex = safeCatIdx
        var selectedTabView: View? = null
        EmojiCatalog.CATEGORIES.forEachIndexed { idx, cat ->
            val selected = idx == safeCatIdx
            val tab = TextView(context).apply {
                text = cat.title
                setTextColor(if (selected) colors.toolbarActiveIcon else colors.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.emojiTabTextSizeSp)
                maxLines = 1
                setPadding(dp(10), tabPadV, dp(10), tabPadV)
                background = roundedDrawable(if (selected) colors.toolbarActiveBg else colors.specialBg, 7)
                setOnClickListener {
                    performKeyFeedback(this)
                    if (activeEmojiCategoryIndex != idx) {
                        lastEmojiTabScrollX = tabScroll.scrollX
                        animateEmojiTabScroll = true
                        activeEmojiCategoryIndex = idx
                        renderDisplayArea(colors)
                    }
                }
            }
            if (selected) {
                selectedTabView = tab
            }
            tabRow.addView(tab, LayoutParams(LayoutParams.WRAP_CONTENT, dim.emojiTabHeightPx).apply {
                if (idx < EmojiCatalog.CATEGORIES.lastIndex) marginEnd = padSmall
            })
        }
        tabScroll.addView(tabRow)
        root.addView(tabScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = padSmall
        })
        scrollTabIntoSmartCenter(
            scrollView = tabScroll,
            tabView = selectedTabView,
            previousScrollX = lastEmojiTabScrollX,
            animate = animateEmojiTabScroll
        ) { targetX ->
            lastEmojiTabScrollX = targetX
            animateEmojiTabScroll = false
        }

        val currentCategory = EmojiCatalog.CATEGORIES[safeCatIdx]
        val requestGen = ++emojiLoadGeneration
        val cellHeightPx = dim.emojiCellHeightPx
        val emojiCellMarginPx = if (dim.isLandscape && cellHeightPx < dp(32)) dp(1) else dp(2)
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        lateinit var gridHost: SwipePageContainer
        gridHost = SwipePageContainer(
            context = context,
            interceptSlopPx = touchSlop.coerceAtLeast(dp(14)).toFloat(),
            swipeThresholdPx = dp(44).toFloat(),
            minFlingVelocityPx = dp(280).toFloat(),
            canIntercept = { activePopup?.isShowing != true },
            onSwipePage = { direction ->
                val targetIdx = (activeEmojiCategoryIndex + direction).coerceIn(0, EmojiCatalog.CATEGORIES.lastIndex)
                if (targetIdx != activeEmojiCategoryIndex) {
                    performKeyFeedback(gridHost)
                    lastEmojiTabScrollX = tabScroll.scrollX
                    animateEmojiTabScroll = true
                    activeEmojiCategoryIndex = targetIdx
                    renderDisplayArea(colors)
                }
            }
        )

        lateinit var emojiAdapter: EmojiGridAdapter
        emojiAdapter = EmojiGridAdapter(
            colors = colors,
            cellHeightPx = cellHeightPx,
            cornerRadiusDp = dim.cornerRadiusDp,
            emojiTextSizeSp = dim.emojiCellTextSizeSp,
            cellMarginPx = emojiCellMarginPx,
            touchSlop = touchSlop,
            preferredVariants = localPreferredVariants,
            onEmojiTap = { chosenEmoji, entry ->
                listener?.onEmojiSelected(chosenEmoji, entry.base)
            },
            onEmojiLongPress = { anchor, entry, adapterPos ->
                showEmojiVariantPopup(
                    anchor = anchor,
                    entry = entry,
                    colors = colors
                ) { chosenVariant ->
                    localPreferredVariants[entry.base] = chosenVariant
                    listener?.onEmojiSelected(chosenVariant, entry.base)
                    emojiAdapter.notifyItemChanged(adapterPos)
                }
            }
        )

        val recyclerView = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 8)
            setRecycledViewPool(emojiViewPool)
            setHasFixedSize(true)
            itemAnimator = null
            setItemViewCacheSize(24)
            overScrollMode = View.OVER_SCROLL_NEVER
            this.adapter = emojiAdapter
        }
        val emptyView = buildEmptyMessage(context.getString(R.string.recent_emojis_empty), colors).apply {
            visibility = View.GONE
        }
        gridHost.addView(
            recyclerView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        gridHost.addView(
            emptyView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )

        fun applyEmojiEntries(items: List<EmojiCatalog.EmojiEntry>) {
            if (requestGen != emojiLoadGeneration ||
                displayMode != DisplayPanelMode.EMOJI ||
                activeEmojiCategoryIndex != safeCatIdx
            ) {
                return
            }
            if (items.isEmpty()) {
                recyclerView.visibility = View.GONE
                emptyView.visibility = View.VISIBLE
            } else {
                emptyView.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
                emojiAdapter.submitList(items)
            }
            EmojiCatalog.prewarmAdjacentCategories(context, currentCategory.id)
        }

        if (currentCategory.id == "recent") {
            applyEmojiEntries(EmojiCatalog.buildRecentEntries(settings.recentEmojis))
        } else {
            val cached = EmojiCatalog.getCachedCategory(currentCategory.id)
            if (cached != null) {
                applyEmojiEntries(cached)
            } else {
                recyclerView.visibility = View.GONE
                EmojiCatalog.loadCategoryAsync(context, currentCategory.id) { loaded ->
                    applyEmojiEntries(loaded)
                }
            }
        }

        root.addView(gridHost, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = padSmall
        })

        val bottomBarHeightPx = dim.bottomUtilityBarHeightPx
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
                textSizeOverrideSp = dim.toggleKeyTextSizeSp,
                enablePreviewBubble = false,
                onTap = {
                    cancelVoiceIfActive()
                    lastEmojiTabScrollX = 0
                    animateEmojiTabScroll = false
                    displayMode = DisplayPanelMode.NORMAL
                    render()
                }
            ),
            LayoutParams(0, bottomBarHeightPx, 1.35f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildSpaceKey(
                label = if (language == KeyboardLanguage.BENGALI) "প্রভাতফেরী" else "English",
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) switchLanguage(1)
                }
            ),
            LayoutParams(0, bottomBarHeightPx, 3.95f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildBackspaceKey(colors),
            LayoutParams(0, bottomBarHeightPx, 1.35f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildEnterKey(colors),
            LayoutParams(0, bottomBarHeightPx, 1.35f)
        )
        root.addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, bottomBarHeightPx))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun switchSymbolCategoryByOffset(
        direction: Int,
        colors: ResolvedThemePalette,
        feedbackAnchor: View
    ) {
        val currentIdx = SymbolLayout.CATEGORY_ORDER.indexOf(activeSymbolCategory).takeIf { it >= 0 } ?: 1
        val targetIdx = (currentIdx + direction).coerceIn(0, SymbolLayout.CATEGORY_ORDER.lastIndex)
        if (targetIdx == currentIdx) return
        performKeyFeedback(feedbackAnchor)
        lastSymbolTabScrollX = symbolTabScrollView?.scrollX ?: lastSymbolTabScrollX
        animateSymbolTabScroll = true
        activeSymbolCategory = SymbolLayout.CATEGORY_ORDER[targetIdx]
        generalSymbolGridMode = false
        shiftState = ShiftState.OFF
        renderContextRow(colors)
        renderDisplayArea(colors)
    }

    private fun scrollTabIntoSmartCenter(
        scrollView: HorizontalScrollView,
        tabView: View?,
        previousScrollX: Int,
        animate: Boolean,
        onTargetApplied: (Int) -> Unit
    ) {
        if (tabView == null) return
        scrollView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (scrollView.viewTreeObserver.isAlive) {
                    scrollView.viewTreeObserver.removeOnPreDrawListener(this)
                }
                val row = scrollView.getChildAt(0) ?: return true
                val scrollWidth = scrollView.width
                val contentWidth = row.width
                if (scrollWidth <= 0 || contentWidth <= 0) return true

                val maxScroll = (contentWidth - scrollWidth).coerceAtLeast(0)
                val desiredCenterX = tabView.left + (tabView.width / 2) - (scrollWidth / 2)
                var targetX = desiredCenterX.coerceIn(0, maxScroll)

                if (tabView.left < targetX) {
                    targetX = tabView.left.coerceIn(0, maxScroll)
                } else if (tabView.right > targetX + scrollWidth) {
                    targetX = (tabView.right - scrollWidth).coerceIn(0, maxScroll)
                }

                if (animate) {
                    val startX = previousScrollX.coerceIn(0, maxScroll)
                    scrollView.scrollTo(startX, 0)
                    if (startX != targetX) {
                        scrollView.smoothScrollTo(targetX, 0)
                    }
                } else {
                    scrollView.scrollTo(targetX, 0)
                }
                onTargetApplied(targetX)
                return true
            }
        })
    }

    private inner class SwipePageContainer(
        context: Context,
        private val interceptSlopPx: Float,
        private val swipeThresholdPx: Float,
        private val minFlingVelocityPx: Float,
        private val canIntercept: () -> Boolean,
        private val onSwipePage: (direction: Int) -> Unit
    ) : FrameLayout(context) {

        private var activePointerId = MotionEvent.INVALID_POINTER_ID
        private var downX = 0f
        private var downY = 0f
        private var isSwipingHorizontal = false
        private var decidedVertical = false
        private var velocityTracker: VelocityTracker? = null

        private fun resetTouchState() {
            velocityTracker?.recycle()
            velocityTracker = null
            activePointerId = MotionEvent.INVALID_POINTER_ID
            isSwipingHorizontal = false
            decidedVertical = false
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (!canIntercept()) {
                if (velocityTracker != null) resetTouchState()
                return false
            }
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    resetTouchState()
                    activePointerId = ev.getPointerId(0)
                    downX = ev.x
                    downY = ev.y
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isSwipingHorizontal) return true
                    if (decidedVertical) return false
                    val ptrIdx = ev.findPointerIndex(activePointerId)
                    if (ptrIdx < 0) return false
                    velocityTracker?.addMovement(ev)
                    val dx = ev.getX(ptrIdx) - downX
                    val dy = ev.getY(ptrIdx) - downY
                    if (abs(dy) > interceptSlopPx && abs(dy) > abs(dx)) {
                        decidedVertical = true
                        return false
                    }
                    if (abs(dx) > interceptSlopPx && abs(dx) > abs(dy) * 1.25f) {
                        isSwipingHorizontal = true
                        return true
                    }
                    return false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!isSwipingHorizontal) {
                        resetTouchState()
                    }
                    return false
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!canIntercept()) {
                resetTouchState()
                return false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                        activePointerId = event.getPointerId(0)
                        downX = event.x
                        downY = event.y
                        isSwipingHorizontal = false
                        decidedVertical = false
                        velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                    } else {
                        velocityTracker?.addMovement(event)
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    val ptrIdx = event.findPointerIndex(activePointerId)
                    if (ptrIdx >= 0 && !isSwipingHorizontal) {
                        val dx = event.getX(ptrIdx) - downX
                        val dy = event.getY(ptrIdx) - downY
                        if (abs(dx) > interceptSlopPx && abs(dx) > abs(dy) * 1.25f) {
                            isSwipingHorizontal = true
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    velocityTracker?.addMovement(event)
                    val ptrIdx = event.findPointerIndex(activePointerId)
                    val endX = if (ptrIdx >= 0) event.getX(ptrIdx) else event.x
                    val dx = endX - downX
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                        velocityTracker?.getXVelocity(activePointerId) ?: 0f
                    } else {
                        0f
                    }
                    resetTouchState()
                    val triggeredByDistance = abs(dx) >= swipeThresholdPx
                    val triggeredByVelocity = abs(vx) >= minFlingVelocityPx && abs(dx) >= interceptSlopPx * 1.2f
                    if (triggeredByDistance || triggeredByVelocity) {
                        val direction = if (dx < 0f) 1 else -1
                        onSwipePage(direction)
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    resetTouchState()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDetachedFromWindow() {
            resetTouchState()
            super.onDetachedFromWindow()
        }
    }

    private fun showEmojiVariantPopup(
        anchor: View,
        entry: EmojiCatalog.EmojiEntry,
        colors: ResolvedThemePalette,
        onVariantChosen: (String) -> Unit
    ) {
        if (entry.variants.isEmpty() || anchor.windowToken == null) return
        dismissPopups()

        val choices = (listOf(entry.base) + entry.variants).distinct()
        val columns = if (choices.size <= 6) choices.size else 5
        val cellW = dp(40)
        val cellH = dp(42)

        val grid = GridLayout(context).apply {
            columnCount = columns
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                setColor(colors.specialBg)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), colors.accent)
            }
        }

        choices.forEach { emojiVariant ->
            val btn = TextView(context).apply {
                text = emojiVariant
                typeface = Typeface.DEFAULT
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = roundedDrawable(colors.keyBg, 7)
                setOnClickListener {
                    performKeyFeedback(this)
                    dismissPopups()
                    onVariantChosen(emojiVariant)
                }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = cellW
                height = cellH
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            grid.addView(btn, lp)
        }

        grid.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        val popupW = grid.measuredWidth
        val popupH = grid.measuredHeight

        val popup = PopupWindow(
            grid,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            elevation = dp(8).toFloat()
        }

        val anchorLoc = IntArray(2)
        anchor.getLocationInWindow(anchorLoc)
        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels
        val targetX = (anchorLoc[0] + (anchor.width / 2) - (popupW / 2))
            .coerceIn(dp(4), (screenWidth - popupW - dp(4)).coerceAtLeast(dp(4)))
        val targetY = (anchorLoc[1] - popupH - dp(6))
            .coerceIn(dp(4), (screenHeight - popupH - dp(4)).coerceAtLeast(dp(4)))

        runCatching {
            popup.showAtLocation(this@ProbhatKeyboardView, Gravity.NO_GRAVITY, targetX, targetY)
            activePopup = popup
        }
    }

    private inner class EmojiGridAdapter(
        private val colors: ResolvedThemePalette,
        private val cellHeightPx: Int,
        private val cornerRadiusDp: Int,
        private val emojiTextSizeSp: Float,
        private val cellMarginPx: Int,
        private val touchSlop: Int,
        private val preferredVariants: Map<String, String>,
        private val onEmojiTap: (displayedEmoji: String, entry: EmojiCatalog.EmojiEntry) -> Unit,
        private val onEmojiLongPress: (anchor: View, entry: EmojiCatalog.EmojiEntry, adapterPos: Int) -> Unit
    ) : RecyclerView.Adapter<EmojiGridAdapter.VH>() {

        private var items: List<EmojiCatalog.EmojiEntry> = emptyList()
        private val dotColor = Color.argb(
            185,
            Color.red(colors.muted),
            Color.green(colors.muted),
            Color.blue(colors.muted)
        )

        fun submitList(newItems: List<EmojiCatalog.EmojiEntry>) {
            val oldItems = items
            if (oldItems === newItems) return
            if (oldItems.isEmpty() || newItems.isEmpty()) {
                items = newItems
                notifyDataSetChanged()
                return
            }
            val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                override fun getOldListSize(): Int = oldItems.size
                override fun getNewListSize(): Int = newItems.size
                override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    val o = oldItems[oldItemPosition]
                    val n = newItems[newItemPosition]
                    return o.base == n.base && o.displayOverride == n.displayOverride
                }
                override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    return oldItems[oldItemPosition] == newItems[newItemPosition]
                }
            })
            items = newItems
            diff.dispatchUpdatesTo(this)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val cellBg = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), roundedDrawable(colors.activeBlue, cornerRadiusDp))
                addState(StateSet.WILD_CARD, roundedDrawable(colors.keyBg, cornerRadiusDp))
            }
            val dotDrawable = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(dotColor)
            }
            val container = FrameLayout(parent.context).apply {
                background = cellBg
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    cellHeightPx
                ).apply {
                    setMargins(cellMarginPx, cellMarginPx, cellMarginPx, cellMarginPx)
                }
            }
            val textView = TextView(parent.context).apply {
                typeface = Typeface.DEFAULT
                setTextSize(TypedValue.COMPLEX_UNIT_SP, emojiTextSizeSp)
                gravity = Gravity.CENTER
                includeFontPadding = false
            }
            container.addView(
                textView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            val variantDot = View(parent.context).apply {
                background = dotDrawable
                visibility = View.GONE
            }
            container.addView(
                variantDot,
                FrameLayout.LayoutParams(dp(4), dp(4), Gravity.BOTTOM or Gravity.END).apply {
                    marginEnd = dp(3)
                    bottomMargin = dp(3)
                }
            )
            return VH(container, textView, variantDot)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.bind(items[position])
        }

        inner class VH(
            private val container: FrameLayout,
            private val textView: TextView,
            private val variantDot: View
        ) : RecyclerView.ViewHolder(container) {

            private var boundEntry: EmojiCatalog.EmojiEntry? = null
            private var boundDisplayEmoji: String = ""
            private var longPressFired = false
            private var pointerCancelled = false
            private var downRawX = 0f
            private var downRawY = 0f

            private val longPressRunnable = Runnable {
                val entry = boundEntry ?: return@Runnable
                if (pointerCancelled || entry.variants.isEmpty() || !container.isAttachedToWindow) {
                    return@Runnable
                }
                longPressFired = true
                container.isPressed = false
                container.parent?.requestDisallowInterceptTouchEvent(true)
                performKeyFeedback(container)
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    onEmojiLongPress(container, entry, pos)
                }
            }

            init {
                container.setOnTouchListener { v, event ->
                    val entry = boundEntry ?: return@setOnTouchListener false
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            longPressFired = false
                            pointerCancelled = false
                            downRawX = event.rawX
                            downRawY = event.rawY
                            v.isPressed = true
                            if (entry.variants.isNotEmpty()) {
                                handler.postDelayed(longPressRunnable, 350L)
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (!pointerCancelled &&
                                (abs(event.rawX - downRawX) > touchSlop || abs(event.rawY - downRawY) > touchSlop)
                            ) {
                                pointerCancelled = true
                                handler.removeCallbacks(longPressRunnable)
                                v.isPressed = false
                            }
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            pointerCancelled = true
                            handler.removeCallbacks(longPressRunnable)
                            v.isPressed = false
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            handler.removeCallbacks(longPressRunnable)
                            v.isPressed = false
                            if (!longPressFired && !pointerCancelled) {
                                performKeyFeedback(v)
                                onEmojiTap(boundDisplayEmoji, entry)
                            }
                            true
                        }
                        else -> false
                    }
                }
            }

            fun bind(entry: EmojiCatalog.EmojiEntry) {
                boundEntry = entry
                val preferred = if (entry.variants.isNotEmpty()) preferredVariants[entry.base] else null
                boundDisplayEmoji = entry.displayOverride ?: preferred ?: entry.base
                textView.text = boundDisplayEmoji
                variantDot.visibility = if (entry.variants.isNotEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private inner class SymbolGridAdapter(
        private val colors: ResolvedThemePalette,
        private val cellHeightPx: Int,
        private val cornerRadiusDp: Int,
        private val symbolSizeSp: Float,
        private val spacingPx: Int,
        private val onSymbolTap: (anchor: View, item: ExtraSymbolItem) -> Unit
    ) : RecyclerView.Adapter<SymbolGridAdapter.VH>() {

        private var items: List<ExtraSymbolItem> = emptyList()
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val marginHalf = if (resolvedDimensions.isLandscape) {
            (spacingPx / 2).coerceAtLeast(dp(1).coerceAtLeast(1))
        } else {
            (spacingPx / 2).coerceAtLeast(dp(2))
        }
        private val textLabelSp = if (resolvedDimensions.isLandscape) {
            resolvedDimensions.scaleUiFont(11f, minSp = 8.5f)
        } else {
            11f
        }
        private val unicodeTypeface = fontManager.resolveTypeface("∑", KeyFontRole.UNICODE_SYMBOL, settings.keyFontWeight.weight)
        private val bengaliTypeface = fontManager.resolveTypeface("।", KeyFontRole.BENGALI, settings.keyFontWeight.weight)
        private val asciiTypeface = fontManager.resolveTypeface("@", KeyFontRole.ASCII_SYMBOL, settings.keyFontWeight.weight)

        fun submitList(newItems: List<ExtraSymbolItem>) {
            val oldItems = items
            if (oldItems === newItems) return
            if (oldItems.isEmpty() || newItems.isEmpty()) {
                items = newItems
                notifyDataSetChanged()
                return
            }
            val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                override fun getOldListSize(): Int = oldItems.size
                override fun getNewListSize(): Int = newItems.size
                override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    return oldItems[oldItemPosition].output == newItems[newItemPosition].output &&
                        oldItems[oldItemPosition].label == newItems[newItemPosition].label
                }
                override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    return oldItems[oldItemPosition] == newItems[newItemPosition]
                }
            })
            items = newItems
            diff.dispatchUpdatesTo(this)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val bg = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), roundedDrawable(colors.activeBlue, cornerRadiusDp))
                addState(StateSet.WILD_CARD, keyDrawable(colors.keyBg, colors, isPressed = false))
            }
            val tv = TextView(parent.context).apply {
                background = bg
                setTextColor(colors.text)
                gravity = Gravity.CENTER
                includeFontPadding = true
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    cellHeightPx
                ).apply {
                    setMargins(marginHalf, marginHalf, marginHalf, marginHalf)
                }
            }
            return VH(tv)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.bind(items[position])
        }

        inner class VH(private val tv: TextView) : RecyclerView.ViewHolder(tv) {
            private var boundItem: ExtraSymbolItem? = null
            private var downRawX = 0f
            private var downRawY = 0f
            private var moved = false

            init {
                tv.setOnTouchListener { v, event ->
                    val item = boundItem ?: return@setOnTouchListener false
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            moved = false
                            downRawX = event.rawX
                            downRawY = event.rawY
                            v.isPressed = true
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (!moved && (abs(event.rawX - downRawX) > touchSlop || abs(event.rawY - downRawY) > touchSlop)) {
                                moved = true
                                v.isPressed = false
                            }
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            moved = true
                            v.isPressed = false
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            v.isPressed = false
                            if (!moved) {
                                performKeyFeedback(v)
                                onSymbolTap(v, item)
                            }
                            true
                        }
                        else -> false
                    }
                }
            }

            fun bind(item: ExtraSymbolItem) {
                boundItem = item
                tv.text = item.label
                val isTextLabel = item.label.length > 2
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isTextLabel) textLabelSp else symbolSizeSp)
                tv.typeface = when {
                    item.output.any { it in '\u0980'..'\u09FF' } -> bengaliTypeface
                    isTextLabel || item.output.all { it.code in 0x20..0x7E } -> asciiTypeface
                    else -> unicodeTypeface
                }
            }
        }
    }

    private inner class ClipboardAdapter(
        private val colors: ResolvedThemePalette,
        private val padVerticalPx: Int,
        private val cornerRadiusDp: Int,
        private val itemTextSizeSp: Float,
        private val metaTextSizeSp: Float,
        private val actionBtnSizePx: Int,
        private val actionIconPx: Int,
        private val itemGapPx: Int,
        private val onPaste: (ClipboardEntry) -> Unit,
        private val onTogglePin: (ClipboardEntry) -> Unit,
        private val onRequestDelete: (ClipboardEntry) -> Unit
    ) : RecyclerView.Adapter<ClipboardAdapter.VH>() {

        private var items: List<ClipboardEntry> = emptyList()

        fun submitList(newItems: List<ClipboardEntry>) {
            val oldItems = items
            if (oldItems === newItems) return
            if (oldItems.isEmpty() || newItems.isEmpty()) {
                items = newItems
                notifyDataSetChanged()
                return
            }
            val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                override fun getOldListSize(): Int = oldItems.size
                override fun getNewListSize(): Int = newItems.size
                override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    return oldItems[oldItemPosition].id == newItems[newItemPosition].id
                }
                override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    val o = oldItems[oldItemPosition]
                    val n = newItems[newItemPosition]
                    return o.isPinned == n.isPinned &&
                        o.displayPreview == n.displayPreview &&
                        o.metadataBadge == n.metadataBadge &&
                        o.timestampMs == n.timestampMs
                }
            })
            items = newItems
            diff.dispatchUpdatesTo(this)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val card = LinearLayout(parent.context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), padVerticalPx, dp(6), padVerticalPx)
                background = roundedDrawable(colors.keyBg, cornerRadiusDp)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = itemGapPx
                }
            }

            val textCol = LinearLayout(parent.context).apply {
                orientation = VERTICAL
            }
            val previewTv = TextView(parent.context).apply {
                setTextColor(colors.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, itemTextSizeSp)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            val metaTv = TextView(parent.context).apply {
                setTextColor(colors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, metaTextSizeSp)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(2), 0, 0)
                visibility = View.GONE
            }
            textCol.addView(previewTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            textCol.addView(metaTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            card.addView(textCol, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

            val pinIcon = ImageView(parent.context)
            val pinBtn = FrameLayout(parent.context).apply {
                setPadding(dp(6), dp(4), dp(6), dp(4))
                addView(pinIcon, FrameLayout.LayoutParams(actionIconPx, actionIconPx, Gravity.CENTER))
            }
            card.addView(pinBtn, LayoutParams(actionBtnSizePx, actionBtnSizePx))

            val delIcon = ImageView(parent.context).apply {
                setImageResource(R.drawable.ic_delete)
                setColorFilter(colors.muted)
                contentDescription = "Delete"
            }
            val delBtn = FrameLayout(parent.context).apply {
                setPadding(dp(6), dp(4), dp(6), dp(4))
                addView(delIcon, FrameLayout.LayoutParams(actionIconPx, actionIconPx, Gravity.CENTER))
            }
            card.addView(delBtn, LayoutParams(actionBtnSizePx, actionBtnSizePx))

            return VH(card, previewTv, metaTv, pinBtn, pinIcon, delBtn)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.bind(items[position])
        }

        inner class VH(
            private val card: LinearLayout,
            private val previewTv: TextView,
            private val metaTv: TextView,
            private val pinBtn: FrameLayout,
            private val pinIcon: ImageView,
            private val delBtn: FrameLayout
        ) : RecyclerView.ViewHolder(card) {

            private var boundEntry: ClipboardEntry? = null

            init {
                card.setOnClickListener {
                    val entry = boundEntry ?: return@setOnClickListener
                    performKeyFeedback(card)
                    onPaste(entry)
                }
                pinBtn.setOnClickListener {
                    val entry = boundEntry ?: return@setOnClickListener
                    performKeyFeedback(pinBtn)
                    onTogglePin(entry)
                }
                delBtn.setOnClickListener {
                    val entry = boundEntry ?: return@setOnClickListener
                    if (entry.isPinned) return@setOnClickListener
                    performKeyFeedback(delBtn)
                    onRequestDelete(entry)
                }
            }

            fun bind(entry: ClipboardEntry) {
                boundEntry = entry
                // Strictly bounded 2-line Control-Plane preview (never full large payload)
                previewTv.text = entry.displayPreview
                val badge = entry.metadataBadge
                if (badge != null) {
                    metaTv.text = badge
                    metaTv.visibility = View.VISIBLE
                } else {
                    metaTv.visibility = View.GONE
                }
                pinIcon.setImageResource(if (entry.isPinned) R.drawable.ic_pinned else R.drawable.ic_pin)
                pinIcon.setColorFilter(if (entry.isPinned) colors.accent else colors.muted)
                pinIcon.contentDescription = if (entry.isPinned) "Unpin" else "Pin"
                // Pinned items are protected from deletion until explicitly unpinned.
                delBtn.visibility = if (entry.isPinned) View.GONE else View.VISIBLE
            }
        }
    }

    private fun computeViewPoolSignature(colors: ResolvedThemePalette): Int {
        var h = colors.hashCode()
        val dim = resolvedDimensions
        h = 31 * h + dim.isLandscape.hashCode()
        h = 31 * h + dim.cornerRadiusDp
        h = 31 * h + dim.emojiCellHeightPx
        h = 31 * h + dim.categorySymbolCellHeightPx
        h = 31 * h + dim.clipboardItemPadVerticalPx
        h = 31 * h + dim.clipboardPinBtnSizePx
        h = 31 * h + settings.keyFontWeight.weight
        h = 31 * h + settings.symbolSizeSp
        return h
    }

    private fun renderEditingPanel(colors: ResolvedThemePalette) {
        val dim = resolvedDimensions
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            background = roundedDrawable(colors.panelBg, 10)
            setPadding(dim.panelPadSmallPx, dim.panelPadMediumPx, dim.panelPadSmallPx, dim.panelPadSmallPx)
        }
        val spacingPx = dim.keySpacingPx

        val row1Actions = listOf(
            EditingAction.SELECT to 0.95f,
            EditingAction.SELECT_ALL to 1.25f,
            EditingAction.CUT to 0.9f,
            EditingAction.COPY to 0.95f,
            EditingAction.PASTE to 0.95f
        )
        val row1 = createRowLayout(spacingPx, horizontalPaddingPx = 0)
        row1Actions.forEachIndexed { idx, (action, weight) ->
            val isSelectKey = action == EditingAction.SELECT
            val isActiveSelect = isSelectKey && isEditingSelectActive
            val btn = buildTextKey(
                label = action.label,
                hint = null,
                keyId = null,
                isSpecial = false,
                fontRole = KeyFontRole.ENGLISH,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = dim.editingRow1TextSizeSp,
                enablePreviewBubble = false,
                bgColorOverride = if (isActiveSelect) colors.toolbarActiveBg else null,
                textColorOverride = if (isActiveSelect) colors.toolbarActiveIcon else colors.text,
                onTap = {
                    if (isSelectKey) {
                        isEditingSelectActive = !isEditingSelectActive
                        listener?.onEditingAction(EditingAction.SELECT, isEditingSelectActive)
                        renderDisplayArea(resolveColors())
                    } else {
                        listener?.onEditingAction(action, isEditingSelectActive)
                        if (action == EditingAction.CUT || action == EditingAction.PASTE) {
                            isEditingSelectActive = false
                            renderDisplayArea(resolveColors())
                        }
                    }
                }
            )
            row1.addView(btn, LayoutParams(0, LayoutParams.MATCH_PARENT, weight).apply {
                if (idx < row1Actions.lastIndex) marginEnd = spacingPx
            })
        }
        root.addView(row1, weightedRowParams(spacingPx))

        val remainingRows = listOf(
            listOf(EditingAction.UNDO, EditingAction.REDO, EditingAction.HOME, EditingAction.END),
            listOf(EditingAction.UP, EditingAction.DOWN, EditingAction.LEFT, EditingAction.RIGHT)
        )

        remainingRows.forEachIndexed { rIdx, rowActions ->
            val row = createRowLayout(spacingPx, horizontalPaddingPx = 0)
            val isDirectionRow = rIdx == 1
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
                    textSizeOverrideSp = dim.editingKeyTextSizeSp,
                    enablePreviewBubble = false,
                    repeatOnHold = isDirectionRow,
                    onTap = { listener?.onEditingAction(action, isEditingSelectActive) }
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
                textSizeOverrideSp = dim.toggleKeyTextSizeSp,
                enablePreviewBubble = false,
                onTap = {
                    cancelVoiceIfActive()
                    isEditingSelectActive = false
                    listener?.onEditingAction(EditingAction.SELECT, false)
                    displayMode = DisplayPanelMode.NORMAL
                    render()
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.3f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildTextKey(
                label = EditingAction.SELECT.label,
                hint = null,
                keyId = null,
                isSpecial = !isEditingSelectActive,
                fontRole = KeyFontRole.ENGLISH,
                colors = colors,
                directShiftChar = null,
                comboPopupOptions = emptyList(),
                textSizeOverrideSp = dim.editingKeyTextSizeSp,
                enablePreviewBubble = false,
                bgColorOverride = if (isEditingSelectActive) colors.toolbarActiveBg else colors.specialBg,
                textColorOverride = if (isEditingSelectActive) colors.toolbarActiveIcon else colors.specialKeyText,
                onTap = {
                    isEditingSelectActive = !isEditingSelectActive
                    listener?.onEditingAction(EditingAction.SELECT, isEditingSelectActive)
                    renderDisplayArea(resolveColors())
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.35f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildSpaceKey(
                label = if (language == KeyboardLanguage.BENGALI) "প্রভাতফেরী" else "English",
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) switchLanguage(1)
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 3.35f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildBackspaceKey(colors),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f).apply { marginEnd = spacingPx }
        )
        bottomBar.addView(
            buildEnterKey(colors),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f)
        )
        root.addView(bottomBar, weightedRowParams(0))
        displayAreaContainer.addView(root, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    // ========== SHARED KEY & ROW BUILDERS ==========

    private fun buildShiftKey(colors: ResolvedThemePalette): View {
        val shiftBg = when (shiftState) {
            ShiftState.OFF -> colors.specialBg
            ShiftState.ON -> colors.toolbarActiveBg
            ShiftState.CAPS_LOCK -> colors.accent
        }
        val shiftIcon = if (shiftState == ShiftState.CAPS_LOCK) {
            R.drawable.ic_shift_filled
        } else {
            R.drawable.ic_shift
        }
        val shiftTint = when (shiftState) {
            ShiftState.OFF -> colors.specialKeyText
            ShiftState.ON -> colors.toolbarActiveIcon
            ShiftState.CAPS_LOCK -> Color.BLACK
        }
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

    private fun buildBackspaceKey(colors: ResolvedThemePalette): View {
        return buildIconKey(
            iconRes = R.drawable.ic_backspace,
            iconTint = colors.specialKeyText,
            bgColor = colors.specialBg,
            colors = colors,
            contentDescription = "Backspace",
            repeatOnHold = true,
            isDeleteSound = true,
            onTap = { listener?.onBackspace() }
        )
    }

    private fun resolveEffectiveSmartEnterAction(): SmartEnterAction {
        return if (settings.smartEnterEnabled) smartEnterAction else SmartEnterAction.DEFAULT_ENTER
    }

    private fun iconResForSmartEnter(action: SmartEnterAction): Int {
        return when (action) {
            SmartEnterAction.DEFAULT_ENTER -> R.drawable.ic_enter
            SmartEnterAction.SEARCH -> R.drawable.ic_smart_enter_search
            SmartEnterAction.GO -> R.drawable.ic_smart_enter_go
            SmartEnterAction.SEND -> R.drawable.ic_smart_enter_send
            SmartEnterAction.DONE -> R.drawable.ic_smart_enter_done
            SmartEnterAction.NEXT -> R.drawable.ic_smart_enter_next
            SmartEnterAction.PREVIOUS -> R.drawable.ic_smart_enter_previous
            SmartEnterAction.CUSTOM_COMPLETE -> R.drawable.ic_smart_enter_custom_complete
        }
    }

    private fun buildEnterKey(colors: ResolvedThemePalette): View {
        cancelEnterHoldAnimation()
        val dim = resolvedDimensions
        val effective = resolveEffectiveSmartEnterAction()
        displayedSmartEnterAction = effective

        val container = FrameLayout(context).apply {
            background = keyDrawable(colors.enterBg, colors)
            elevation = if (settings.showKeyShadow || colors.is3dKeys) dim.keyShadowElevationPx else 0f
            contentDescription = effective.contentDescription
        }
        val fillDrawable = EnterHoldFillDrawable(
            fillColor = resolveLongPressSendFillColor(colors),
            cornerRadiusPx = dp(dim.cornerRadiusDp).toFloat(),
            bottomInsetPx = if (colors.is3dKeys) dim.key3dPressShiftPx else 0
        )
        val fillOverlay = View(context).apply {
            background = fillDrawable
            isClickable = false
            isFocusable = false
        }
        container.addView(
            fillOverlay,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        val icon = ImageView(context).apply {
            setImageResource(iconResForSmartEnter(effective))
            setColorFilter(colors.enterIcon)
        }
        container.addView(
            icon,
            FrameLayout.LayoutParams(dim.keyIconSizePx, dim.keyIconSizePx, Gravity.CENTER)
        )

        enterKeyContainer = container
        enterKeyIconView = icon
        enterHoldFillDrawable = fillDrawable
        attachEnterKeyTouchHandler(container, colors, fillDrawable)
        return container
    }

    private fun resolveLongPressSendFillColor(colors: ResolvedThemePalette): Int {
        val candidates = intArrayOf(
            Color.parseColor("#10B981"),
            Color.parseColor("#1A73E8"),
            colors.accent,
            tintColor(colors.enterBg, 0.35f),
            shadeColor(colors.enterBg, 0.55f)
        )
        for (candidate in candidates) {
            if (colorDistanceSq(colors.enterBg, candidate) >= 7500) {
                return candidate
            }
        }
        return tintColor(colors.enterBg, 0.35f)
    }

    private fun colorDistanceSq(c1: Int, c2: Int): Int {
        val dr = Color.red(c1) - Color.red(c2)
        val dg = Color.green(c1) - Color.green(c2)
        val db = Color.blue(c1) - Color.blue(c2)
        return dr * dr + dg * dg + db * db
    }

    private fun attachEnterKeyTouchHandler(
        view: View,
        colors: ResolvedThemePalette,
        fillDrawable: EnterHoldFillDrawable
    ) {
        val dim = resolvedDimensions
        val normalDrawable = keyDrawable(colors.enterBg, colors, isPressed = false)
        val pressedDrawable = if (colors.is3dKeys) {
            keyDrawable(colors.enterBg, colors, isPressed = true)
        } else {
            roundedDrawable(colors.activeBlue, dim.cornerRadiusDp)
        }
        val holdPressedDrawable = if (colors.is3dKeys) {
            keyDrawable(colors.enterBg, colors, isPressed = true)
        } else {
            roundedDrawable(colors.enterBg, dim.cornerRadiusDp)
        }
        val pressShiftPx = if (colors.is3dKeys) {
            if (dim.isLandscape) dim.key3dPressShiftPx.toFloat() else dp(2).toFloat()
        } else {
            0f
        }
        view.background = normalDrawable

        var longPressSendFired = false
        var pointerCancelled = false
        var downX = 0f
        var downY = 0f
        val cancelSlop = dp(36)
        val boundsGrace = dp(18)

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (activePopup?.isShowing == true) {
                        runCatching { activePopup?.dismiss() }
                        activePopup = null
                    }
                    dismissPreviewBubble()
                    cancelEnterHoldAnimation()
                    longPressSendFired = false
                    pointerCancelled = false
                    downX = event.x
                    downY = event.y

                    val canHoldSend = canEnterLongPressSendNow()
                    if (canHoldSend) {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    v.background = if (canHoldSend) holdPressedDrawable else pressedDrawable
                    if (pressShiftPx > 0f) {
                        v.translationY = pressShiftPx
                    }
                    performKeyFeedback(v, AudioManager.FX_KEYPRESS_RETURN)

                    if (canHoldSend) {
                        val holdMs = settings.smartEnterLongPressSendDurationMs.coerceIn(
                            KeyboardSettings.MIN_SMART_ENTER_LONG_PRESS_SEND_MS,
                            KeyboardSettings.MAX_SMART_ENTER_LONG_PRESS_SEND_MS
                        ).toLong()
                        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
                            duration = holdMs
                            interpolator = LinearInterpolator()
                            addUpdateListener { va ->
                                if (!pointerCancelled && !longPressSendFired && isAttachedToWindow) {
                                    fillDrawable.progress = va.animatedValue as Float
                                }
                            }
                        }
                        enterHoldAnimator = animator
                        animator.start()

                        val completeRunnable = Runnable {
                            enterHoldCompleteRunnable = null
                            if (pointerCancelled || longPressSendFired || !isAttachedToWindow || !canEnterLongPressSendNow()) {
                                cancelEnterHoldAnimation()
                                return@Runnable
                            }
                            longPressSendFired = true
                            enterHoldAnimator?.cancel()
                            enterHoldAnimator = null
                            fillDrawable.progress = 1f
                            performKeyFeedback(v, AudioManager.FX_KEYPRESS_RETURN)
                            listener?.onLongPressSend()
                        }
                        enterHoldCompleteRunnable = completeRunnable
                        handler.postDelayed(completeRunnable, holdMs)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!pointerCancelled && !longPressSendFired) {
                        val movedFar = abs(event.x - downX) > cancelSlop || abs(event.y - downY) > cancelSlop
                        val leftBounds = event.x < -boundsGrace ||
                            event.x > v.width + boundsGrace ||
                            event.y < -boundsGrace ||
                            event.y > v.height + boundsGrace
                        if (movedFar || leftBounds) {
                            pointerCancelled = true
                            cancelEnterHoldAnimation()
                            v.background = normalDrawable
                            if (pressShiftPx > 0f) {
                                v.translationY = 0f
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    cancelEnterHoldAnimation()
                    v.background = normalDrawable
                    if (pressShiftPx > 0f) {
                        v.translationY = 0f
                    }
                    if (!longPressSendFired && !pointerCancelled) {
                        listener?.onEnter()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    pointerCancelled = true
                    cancelEnterHoldAnimation()
                    v.background = normalDrawable
                    if (pressShiftPx > 0f) {
                        v.translationY = 0f
                    }
                    true
                }
                else -> false
            }
        }
    }

    private class EnterHoldFillDrawable(
        fillColor: Int,
        private val cornerRadiusPx: Float,
        private val bottomInsetPx: Int
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        private val clipPath = Path()
        private val rect = RectF()
        var progress: Float = 0f
            set(value) {
                val clamped = value.coerceIn(0f, 1f)
                if (field != clamped) {
                    field = clamped
                    invalidateSelf()
                }
            }

        override fun draw(canvas: Canvas) {
            if (progress <= 0f) return
            val b = bounds
            val rightBound = b.right.toFloat()
            val bottomBound = (b.bottom - bottomInsetPx).coerceAtLeast(b.top).toFloat()
            if (rightBound <= b.left || bottomBound <= b.top) return
            rect.set(b.left.toFloat(), b.top.toFloat(), rightBound, bottomBound)
            clipPath.reset()
            clipPath.addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
            val saveCount = canvas.save()
            canvas.clipPath(clipPath)
            val fillRight = rect.left + (rect.width() * progress)
            canvas.drawRect(rect.left, rect.top, fillRight, rect.bottom, paint)
            canvas.restoreToCount(saveCount)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun buildBottomRow(
        colors: ResolvedThemePalette,
        inSymbolMode: Boolean,
        includeBackspace: Boolean = false
    ): LinearLayout {
        val dim = resolvedDimensions
        val spacingPx = dim.keySpacingPx
        val bottomRow = createRowLayout(spacingPx, horizontalPaddingPx = 0)
        val symToggleLabel = when {
            inSymbolMode && language == KeyboardLanguage.BENGALI -> "কখ"
            inSymbolMode -> "ABC"
            else -> "?১২৩"
        }

        val toggleWeight = if (includeBackspace) 1.35f else 1.5f
        val langWeight = if (includeBackspace) 0.95f else 1f
        val punctWeight = if (includeBackspace) 0.9f else 1f
        val spaceWeight = if (includeBackspace) {
            if (settings.languageKeyEnabled) 3.35f else 4.3f
        } else {
            if (settings.languageKeyEnabled) 4.5f else 5.5f
        }
        val enterWeight = if (includeBackspace) 1.35f else 1.5f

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
                textSizeOverrideSp = dim.toggleKeyTextSizeSp,
                enablePreviewBubble = false,
                onTap = {
                    cancelVoiceIfActive()
                    if (inSymbolMode) {
                        displayMode = DisplayPanelMode.NORMAL
                    } else {
                        displayMode = DisplayPanelMode.SYMBOL
                    }
                    activeSymbolCategory = SymbolCategory.GENERAL
                    generalSymbolGridMode = false
                    lastSymbolTabScrollX = 0
                    animateSymbolTabScroll = false
                    symbolTabScrollView = null
                    shiftState = ShiftState.OFF
                    render()
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, toggleWeight).apply { marginEnd = spacingPx }
        )

        if (settings.languageKeyEnabled) {
            bottomRow.addView(
                buildIconKey(
                    iconRes = R.drawable.ic_language,
                    iconTint = colors.specialKeyText,
                    bgColor = colors.specialBg,
                    colors = colors,
                    contentDescription = "Switch Language",
                    onTap = { switchLanguage(1) }
                ),
                LayoutParams(0, LayoutParams.MATCH_PARENT, langWeight).apply { marginEnd = spacingPx }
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
            LayoutParams(0, LayoutParams.MATCH_PARENT, punctWeight).apply { marginEnd = spacingPx }
        )

        val isNormalMode = !inSymbolMode
        val spaceLabel = currentSpacebarLabel()
        bottomRow.addView(
            buildSpaceKey(
                label = spaceLabel,
                colors = colors,
                onTap = { listener?.onCommitText(" ") },
                onHorizontalSwipe = {
                    if (settings.spaceSwipeLanguageSwitch) {
                        cycleKeyboardLayout(1)
                    }
                },
                onSwipeLeft = if (isNormalMode) {
                    { cycleKeyboardLayout(-1) }
                } else {
                    null
                },
                onSwipeRight = if (isNormalMode) {
                    { cycleKeyboardLayout(1) }
                } else {
                    null
                }
            ),
            LayoutParams(0, LayoutParams.MATCH_PARENT, spaceWeight)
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
            LayoutParams(0, LayoutParams.MATCH_PARENT, punctWeight).apply { marginEnd = spacingPx }
        )

        if (includeBackspace) {
            bottomRow.addView(
                buildBackspaceKey(colors),
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1.3f).apply { marginEnd = spacingPx }
            )
        }

        bottomRow.addView(
            buildEnterKey(colors),
            LayoutParams(0, LayoutParams.MATCH_PARENT, enterWeight)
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

    private fun weightForRole(role: KeyFontRole): Int {
        return when (role) {
            KeyFontRole.BENGALI -> settings.bengaliFontWeight.weight
            KeyFontRole.ENGLISH -> settings.englishFontWeight.weight
            else -> settings.keyFontWeight.weight
        }
    }

    private fun keyDrawable(color: Int, colors: ResolvedThemePalette, isPressed: Boolean = false): Drawable {
        val dim = resolvedDimensions
        val radiusPx = dp(dim.cornerRadiusDp).toFloat()
        if (!colors.is3dKeys) {
            return GradientDrawable().apply {
                setColor(color)
                cornerRadius = radiusPx
                if (settings.showKeyBorder) {
                    setStroke(dp(1), colors.borderColor)
                }
            }
        }

        val faceColor = if (isPressed) blendColor(color, colors.activeBlue, 0.55f) else color
        val baseLayer = GradientDrawable().apply {
            setColor(shadeColor(faceColor, 0.54f))
            cornerRadius = radiusPx
            setStroke(dp(1), colors.borderColor)
        }
        val topLayer = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                tintColor(faceColor, if (isPressed) 0.05f else 0.14f),
                faceColor,
                shadeColor(faceColor, 0.89f)
            )
        ).apply {
            cornerRadius = radiusPx
            setStroke(dp(1), tintColor(faceColor, if (isPressed) 0.12f else 0.24f))
        }
        return LayerDrawable(arrayOf(baseLayer, topLayer)).apply {
            setLayerInset(1, 0, 0, 0, if (isPressed) dim.key3dPressShiftPx else dim.key3dNormalInsetPx)
        }
    }

    private fun tintColor(color: Int, factor: Float): Int {
        val a = Color.alpha(color)
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun shadeColor(color: Int, factor: Float): Int {
        val a = Color.alpha(color)
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun buildTextKey(
        label: String,
        hint: String?,
        keyId: String?,
        isSpecial: Boolean,
        fontRole: KeyFontRole,
        colors: ResolvedThemePalette,
        directShiftChar: String?,
        comboPopupOptions: List<LongPressOption>,
        textSizeOverrideSp: Float? = null,
        enablePreviewBubble: Boolean = true,
        bgColorOverride: Int? = null,
        textColorOverride: Int? = null,
        repeatOnHold: Boolean = false,
        alwaysAllowDirectLongPress: Boolean = false,
        commitLongPressAsPlainText: Boolean = false,
        onTap: () -> Unit
    ): View {
        val dim = resolvedDimensions
        val baseColor = bgColorOverride ?: if (isSpecial) colors.specialBg else colors.keyBg
        val resolvedTextColor = textColorOverride ?: if (isSpecial) colors.specialKeyText else colors.text
        val padPx = dim.keyPaddingPx
        val container = FrameLayout(context).apply {
            setPadding(padPx, padPx, padPx, padPx)
            background = keyDrawable(baseColor, colors)
            elevation = if (settings.showKeyShadow || colors.is3dKeys) dim.keyShadowElevationPx else 0f
        }

        val defaultSp = when (fontRole) {
            KeyFontRole.BENGALI -> settings.bengaliFontSizeSp.toFloat()
            KeyFontRole.ENGLISH -> settings.englishFontSizeSp.toFloat()
            else -> settings.symbolSizeSp.toFloat()
        }
        val resolvedTextSizeSp = textSizeOverrideSp
            ?: dim.scaleKeyFont(if (isSpecial) defaultSp.coerceAtMost(17f) else defaultSp)

        val mainText = TextView(context).apply {
            text = label
            setTextColor(resolvedTextColor)
            typeface = fontManager.resolveTypeface(label, fontRole, weightForRole(fontRole))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, resolvedTextSizeSp)
            gravity = Gravity.CENTER
            includeFontPadding = fontRole == KeyFontRole.BENGALI
        }
        container.addView(
            mainText,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        if (!hint.isNullOrEmpty() && settings.showSecondaryLabels) {
            val hintRole = if (hint.any { it in '\u0980'..'\u09FF' }) KeyFontRole.BENGALI else symbolFontRole(hint)
            val hintView = TextView(context).apply {
                text = hint
                setTextColor(colors.muted)
                typeface = fontManager.resolveTypeface(hint, hintRole, weightForRole(hintRole))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.hintTextSizeSp)
                includeFontPadding = hintRole == KeyFontRole.BENGALI
            }
            container.addView(
                hintView,
                FrameLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                ).apply {
                    topMargin = dim.hintTopMarginPx
                    marginEnd = dp(3)
                }
            )
        }

        if (!keyId.isNullOrEmpty()) {
            val idView = TextView(context).apply {
                text = keyId
                setTextColor(colors.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.keyIdTextSizeSp)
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
            repeatOnHold = repeatOnHold,
            previewLabel = if (enablePreviewBubble) label else null,
            previewRole = fontRole,
            directShiftChar = directShiftChar,
            comboPopupOptions = comboPopupOptions,
            colors = colors,
            alwaysAllowDirectLongPress = alwaysAllowDirectLongPress,
            commitLongPressAsPlainText = commitLongPressAsPlainText,
            onTap = onTap
        )
        return container
    }

    private fun buildIconKey(
        iconRes: Int,
        iconTint: Int,
        bgColor: Int,
        colors: ResolvedThemePalette,
        contentDescription: String,
        repeatOnHold: Boolean = false,
        isDeleteSound: Boolean = false,
        isEnterSound: Boolean = false,
        onIconCreated: ((View, ImageView) -> Unit)? = null,
        onLongPressAction: (() -> Unit)? = null,
        onTap: () -> Unit
    ): View {
        val dim = resolvedDimensions
        val container = FrameLayout(context).apply {
            background = keyDrawable(bgColor, colors)
            elevation = if (settings.showKeyShadow || colors.is3dKeys) dim.keyShadowElevationPx else 0f
            this.contentDescription = contentDescription
        }
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(iconTint)
        }
        container.addView(icon, FrameLayout.LayoutParams(dim.keyIconSizePx, dim.keyIconSizePx, Gravity.CENTER))
        onIconCreated?.invoke(container, icon)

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
     * Spacebar supporting Space tap and optional horizontal swipe language switching.
     */
    private fun buildSpaceKey(
        label: String,
        colors: ResolvedThemePalette,
        onTap: () -> Unit,
        onHorizontalSwipe: () -> Unit,
        onSwipeLeft: (() -> Unit)? = null,
        onSwipeRight: (() -> Unit)? = null
    ): View {
        val dim = resolvedDimensions
        val normalBg = keyDrawable(colors.keyBg, colors, isPressed = false)
        val pressedBg = if (colors.is3dKeys) {
            keyDrawable(colors.keyBg, colors, isPressed = true)
        } else {
            roundedDrawable(colors.activeBlue, dim.cornerRadiusDp)
        }
        val pressShiftPx = if (colors.is3dKeys) {
            if (dim.isLandscape) dim.key3dPressShiftPx.toFloat() else dp(2).toFloat()
        } else {
            0f
        }
        val cornerPx = dp(dim.cornerRadiusDp).toFloat()
        val container = FrameLayout(context).apply {
            background = normalBg
            elevation = if (settings.showKeyShadow || colors.is3dKeys) dim.keyShadowElevationPx else 0f
            clipChildren = true
            clipToPadding = true
        }
        val labelViewport = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                }
            }
            clipToOutline = true
        }
        container.addView(labelViewport, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        fun buildSpaceLabelView(textValue: String): TextView {
            val role = if (textValue.any { it in '\u0980'..'\u09FF' }) KeyFontRole.BENGALI else KeyFontRole.ENGLISH
            return TextView(context).apply {
                text = textValue
                setTextColor(colors.muted)
                typeface = fontManager.resolveTypeface(textValue, role, weightForRole(role))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, dim.spaceTextSizeSp)
                gravity = Gravity.CENTER
                includeFontPadding = role == KeyFontRole.BENGALI
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        }

        val pendingFrom = spacebarAnimFromLabel
        val pendingDir = spacebarAnimDir
        if (pendingFrom != null && pendingDir != 0 && pendingFrom != label) {
            spacebarAnimFromLabel = null
            spacebarAnimDir = 0
            cancelSpacebarLabelAnimation()
            val animGen = ++spacebarAnimGen
            val outgoingTv = buildSpaceLabelView(pendingFrom)
            val incomingTv = buildSpaceLabelView(label).apply { alpha = 0f }
            activeSpacebarOutgoingTv = outgoingTv
            activeSpacebarIncomingTv = incomingTv
            labelViewport.addView(outgoingTv, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            labelViewport.addView(incomingTv, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

            labelViewport.post {
                if (animGen != spacebarAnimGen) return@post
                val travelPx = (if (labelViewport.width > 0) labelViewport.width else dp(120)).toFloat()
                val dirSign = if (pendingDir >= 0) 1f else -1f
                outgoingTv.translationX = 0f
                outgoingTv.alpha = 1f
                incomingTv.translationX = -dirSign * travelPx
                incomingTv.alpha = 0f

                outgoingTv.animate()
                    .translationX(dirSign * travelPx)
                    .alpha(0f)
                    .setDuration(SPACEBAR_CAROUSEL_DURATION_MS)
                    .setInterpolator(spacebarAnimInterpolator)
                    .withEndAction {
                        if (animGen == spacebarAnimGen) {
                            labelViewport.removeView(outgoingTv)
                            activeSpacebarOutgoingTv = null
                        }
                    }
                    .start()

                incomingTv.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(SPACEBAR_CAROUSEL_DURATION_MS)
                    .setInterpolator(spacebarAnimInterpolator)
                    .withEndAction {
                        if (animGen == spacebarAnimGen) {
                            activeSpacebarIncomingTv = null
                        }
                    }
                    .start()
            }
        } else {
            cancelSpacebarLabelAnimation()
            spacebarAnimFromLabel = null
            spacebarAnimDir = 0
            val tv = buildSpaceLabelView(label)
            activeSpacebarIncomingTv = tv
            labelViewport.addView(tv, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }

        var downX = 0f
        var swiped = false
        var tapFiredOnDown = false
        val swipeThreshold = dp(36)
        val hasDirectionalSwipe = onSwipeLeft != null || onSwipeRight != null
        val handleHorizontalSwipe = hasDirectionalSwipe || settings.spaceSwipeLanguageSwitch

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (activePopup?.isShowing == true) {
                        runCatching { activePopup?.dismiss() }
                        activePopup = null
                    }
                    dismissPreviewBubble()
                    downX = event.x
                    swiped = false
                    tapFiredOnDown = false
                    v.background = pressedBg
                    if (pressShiftPx > 0f) {
                        v.translationY = pressShiftPx
                    }
                    performKeyFeedback(v, AudioManager.FX_KEYPRESS_SPACEBAR)
                    if (!handleHorizontalSwipe) {
                        tapFiredOnDown = true
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - downX
                    if (handleHorizontalSwipe && !swiped && abs(dx) > swipeThreshold) {
                        swiped = true
                        if (hasDirectionalSwipe) {
                            if (dx < 0f) onSwipeLeft?.invoke() else onSwipeRight?.invoke()
                        } else {
                            onHorizontalSwipe()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.background = normalBg
                    if (pressShiftPx > 0f) {
                        v.translationY = 0f
                    }
                    if (!tapFiredOnDown && !swiped) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.background = normalBg
                    if (pressShiftPx > 0f) {
                        v.translationY = 0f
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
        colors: ResolvedThemePalette,
        isDeleteSound: Boolean = false,
        isEnterSound: Boolean = false,
        alwaysAllowDirectLongPress: Boolean = false,
        commitLongPressAsPlainText: Boolean = false,
        onLongPressAction: (() -> Unit)? = null,
        onTap: () -> Unit
    ) {
        val dim = resolvedDimensions
        val normalDrawable = keyDrawable(normalBg, colors, isPressed = false)
        val pressedDrawable = if (colors.is3dKeys) {
            keyDrawable(normalBg, colors, isPressed = true)
        } else {
            roundedDrawable(pressedBg, dim.cornerRadiusDp)
        }
        val pressShiftPx = if (colors.is3dKeys) {
            if (dim.isLandscape) dim.key3dPressShiftPx.toFloat() else dp(2).toFloat()
        } else {
            0f
        }
        view.background = normalDrawable

        var longPressFired = false
        var tapFiredOnDown = false
        var pointerCancelled = false
        var downX = 0f
        var downY = 0f
        val cancelSlop = dp(36)
        val boundsGrace = dp(18)

        val hasComboPopup = comboPopupOptions.isNotEmpty()
        val allowDirectShift = !hasComboPopup &&
            (settings.directShiftLongPressEnabled || alwaysAllowDirectLongPress)
        val hasDirectShift = allowDirectShift && !directShiftChar.isNullOrEmpty()
        val canLongPress = onLongPressAction != null || hasComboPopup || hasDirectShift
        val holdDelayMs = if (alwaysAllowDirectLongPress) {
            settings.longPressDelayMs.coerceAtLeast(300).toLong()
        } else {
            settings.longPressDelayMs.toLong()
        }

        val longPressRunnable = Runnable {
            if (pointerCancelled) return@Runnable
            longPressFired = true
            performKeyFeedback(view)
            when {
                onLongPressAction != null -> {
                    dismissPreviewBubble()
                    onLongPressAction()
                }
                hasComboPopup -> {
                    dismissPreviewBubble()
                    showDeveloperComboPopup(view, comboPopupOptions, colors)
                }
                allowDirectShift && !directShiftChar.isNullOrEmpty() -> {
                    // BUG 01 Fix: resolve secondary character once, display it in Preview Bubble, and commit cleanly without primary fallback
                    val secondaryDisplay = if (previewRole == KeyFontRole.BENGALI) {
                        ProbhatBanglaLayout.displayLabel(directShiftChar)
                    } else {
                        directShiftChar
                    }
                    val secondaryRole = if (directShiftChar.any { it in '\u0980'..'\u09FF' }) {
                        KeyFontRole.BENGALI
                    } else {
                        symbolFontRole(directShiftChar)
                    }
                    if (settings.previewBubbleEnabled) {
                        showPreviewBubble(
                            anchor = view,
                            label = secondaryDisplay,
                            role = secondaryRole,
                            colors = colors,
                            isSecondaryHighlight = true
                        )
                    }
                    if (commitLongPressAsPlainText || displayMode != DisplayPanelMode.SYMBOL) {
                        listener?.onCommitText(directShiftChar)
                        if (displayMode != DisplayPanelMode.SYMBOL) {
                            afterCharacterTap()
                        }
                    } else {
                        listener?.onCommitSymbol(directShiftChar)
                    }
                }
            }
        }

        val repeatRunnable = object : Runnable {
            override fun run() {
                if (pointerCancelled) return
                onTap()
                handler.postDelayed(this, 60L)
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (activePopup?.isShowing == true) {
                        runCatching { activePopup?.dismiss() }
                        activePopup = null
                    }
                    longPressFired = false
                    tapFiredOnDown = false
                    pointerCancelled = false
                    downX = event.x
                    downY = event.y
                    v.background = pressedDrawable
                    if (pressShiftPx > 0f) {
                        v.translationY = pressShiftPx
                    }
                    val soundType = when {
                        isDeleteSound -> AudioManager.FX_KEYPRESS_DELETE
                        isEnterSound -> AudioManager.FX_KEYPRESS_RETURN
                        else -> AudioManager.FX_KEYPRESS_STANDARD
                    }
                    performKeyFeedback(v, soundType)

                    if (settings.previewBubbleEnabled && !previewLabel.isNullOrEmpty()) {
                        showPreviewBubble(
                            anchor = v,
                            label = previewLabel,
                            role = previewRole,
                            colors = colors,
                            isSecondaryHighlight = false
                        )
                    }

                    if (repeatOnHold) {
                        onTap()
                        handler.postDelayed(repeatRunnable, 360L)
                    } else if (canLongPress) {
                        handler.postDelayed(longPressRunnable, holdDelayMs)
                    } else {
                        tapFiredOnDown = true
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!pointerCancelled && !tapFiredOnDown) {
                        val movedFar = abs(event.x - downX) > cancelSlop || abs(event.y - downY) > cancelSlop
                        val leftBounds = event.x < -boundsGrace ||
                            event.x > v.width + boundsGrace ||
                            event.y < -boundsGrace ||
                            event.y > v.height + boundsGrace
                        if (movedFar || leftBounds) {
                            pointerCancelled = true
                            handler.removeCallbacks(longPressRunnable)
                            handler.removeCallbacks(repeatRunnable)
                            dismissPreviewBubble()
                            v.background = normalDrawable
                            if (pressShiftPx > 0f) {
                                v.translationY = 0f
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(repeatRunnable)
                    v.background = normalDrawable
                    if (pressShiftPx > 0f) {
                        v.translationY = 0f
                    }
                    schedulePreviewDismiss()
                    if (!repeatOnHold && !tapFiredOnDown && !longPressFired && !pointerCancelled) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    pointerCancelled = true
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(repeatRunnable)
                    dismissPreviewBubble()
                    v.background = normalDrawable
                    if (pressShiftPx > 0f) {
                        v.translationY = 0f
                    }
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
        colors: ResolvedThemePalette,
        isSecondaryHighlight: Boolean = false
    ) {
        if (anchor.windowToken == null) return
        handler.removeCallbacks(dismissPreviewRunnable)

        val tv = previewTextView ?: TextView(context).apply {
            gravity = Gravity.CENTER
            includeFontPadding = true
        }.also { previewTextView = it }

        tv.text = label
        tv.setTextColor(if (isSecondaryHighlight) colors.toolbarActiveIcon else colors.text)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.previewBubbleTextSizeSp.toFloat())
        tv.typeface = fontManager.resolveTypeface(label, role, weightForRole(role))
        tv.setPadding(dp(12), dp(6), dp(12), dp(6))
        val targetBg = if (isSecondaryHighlight) colors.activeBlue else colors.specialBg
        val targetStroke = if (isSecondaryHighlight) colors.activeBlue else colors.accent
        val strokeWidth = if (isSecondaryHighlight) dp(2) else dp(1)
        if (previewBgDrawable == null ||
            previewBgColorCached != targetBg ||
            previewStrokeColorCached != targetStroke ||
            previewStrokeWidthCached != strokeWidth
        ) {
            previewBgColorCached = targetBg
            previewStrokeColorCached = targetStroke
            previewStrokeWidthCached = strokeWidth
            previewBgDrawable = GradientDrawable().apply {
                setColor(targetBg)
                cornerRadius = dp(12).toFloat()
                setStroke(strokeWidth, targetStroke)
            }
        }
        tv.background = previewBgDrawable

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

        anchor.getLocationInWindow(tmpAnchorLoc)
        val screenWidth = resources.displayMetrics.widthPixels
        val centeredX = tmpAnchorLoc[0] + (anchor.width / 2) - (bubbleWidth / 2)
        val clampedX = centeredX.coerceIn(dp(4), (screenWidth - bubbleWidth - dp(4)).coerceAtLeast(dp(4)))
        val dx = clampedX - tmpAnchorLoc[0]
        val dy = -(anchor.height + bubbleHeight + dp(settings.previewBubbleVerticalOffsetDp))

        previewShownAtMs = SystemClock.uptimeMillis()
        runCatching {
            if (popup.isShowing) {
                val updateW = if (previewWidthCached == bubbleWidth) -1 else bubbleWidth
                val updateH = if (previewHeightCached == bubbleHeight) -1 else bubbleHeight
                previewWidthCached = bubbleWidth
                previewHeightCached = bubbleHeight
                popup.update(anchor, dx, dy, updateW, updateH)
            } else {
                previewWidthCached = bubbleWidth
                previewHeightCached = bubbleHeight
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
        colors: ResolvedThemePalette
    ) {
        if (options.isEmpty() || anchor.windowToken == null) return
        dismissPopups()

        fun buildOptionButton(option: LongPressOption): TextView {
            return TextView(context).apply {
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
        }

        val popupBg = GradientDrawable().apply {
            setColor(colors.specialBg)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), colors.accent)
        }

        val singleRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = popupBg
        }
        options.forEachIndexed { index, option ->
            singleRow.addView(
                buildOptionButton(option),
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    if (index < options.lastIndex) marginEnd = dp(4)
                }
            )
        }

        singleRow.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )

        val screenWidth = resources.displayMetrics.widthPixels
        val contentContainer: View = if (singleRow.measuredWidth <= screenWidth - dp(16)) {
            singleRow
        } else {
            val cols = 4
            GridLayout(context).apply {
                columnCount = cols
                setPadding(dp(6), dp(6), dp(6), dp(6))
                background = popupBg
                options.forEach { option ->
                    val btn = buildOptionButton(option)
                    val lp = GridLayout.LayoutParams().apply {
                        width = GridLayout.LayoutParams.WRAP_CONTENT
                        height = GridLayout.LayoutParams.WRAP_CONTENT
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    }
                    addView(btn, lp)
                }
            }.also {
                it.measure(
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                )
            }
        }

        val popup = PopupWindow(
            contentContainer,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            elevation = dp(6).toFloat()
        }

        anchor.getLocationInWindow(tmpAnchorLoc)
        val xCenter = tmpAnchorLoc[0] + (anchor.width / 2) - (contentContainer.measuredWidth / 2)
        val clampedX = xCenter.coerceIn(dp(4), (screenWidth - contentContainer.measuredWidth - dp(4)).coerceAtLeast(dp(4)))
        val yOffset = -(anchor.height + contentContainer.measuredHeight + dp(8))

        runCatching {
            popup.showAsDropDown(anchor, clampedX - tmpAnchorLoc[0], yOffset)
            activePopup = popup
        }
    }

    private fun symbolFontRole(symbol: String): KeyFontRole {
        if (symbol.any { it in '\u0980'..'\u09FF' }) return KeyFontRole.BENGALI
        val isPureAscii = symbol.all { it.code in 0x20..0x7E }
        return if (isPureAscii) KeyFontRole.ASCII_SYMBOL else KeyFontRole.UNICODE_SYMBOL
    }

    private fun buildPanelNavButton(label: String, colors: ResolvedThemePalette, onClick: () -> Unit): TextView {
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

    private fun buildEmptyMessage(msg: String, colors: ResolvedThemePalette): TextView {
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
        renderDisplayArea(resolveColors())
    }

    private fun afterCharacterTap() {
        if (settings.autoShiftReset && shiftState == ShiftState.ON && displayMode == DisplayPanelMode.NORMAL) {
            shiftState = ShiftState.OFF
            handler.post {
                if (displayMode == DisplayPanelMode.NORMAL && shiftState == ShiftState.OFF && isAttachedToWindow) {
                    renderDisplayArea(resolveColors(), preservePreviewBubble = true)
                }
            }
        }
    }

    fun playShortcutHapticFeedback() {
        if (!settings.hapticFeedbackEnabled) return
        val controller = feedbackController ?: KeyFeedbackController(context).also {
            feedbackController = it
        }
        controller.playKeyVibration(this)
    }

    private fun switchLanguage(direction: Int = 1) {
        cancelVoiceIfActive()
        val seq = settings.availableLanguageOrder.sequence
        val currentIdx = seq.indexOf(language).coerceAtLeast(0)
        val nextIdx = (currentIdx + direction + seq.size) % seq.size
        val next = seq[nextIdx]
        setLanguage(next)
        listener?.onLanguageChanged(next)
    }

    private fun currentSpacebarLabel(): String {
        return if (language == KeyboardLanguage.BENGALI) {
            when (settings.banglaLayoutId) {
                BanglaLayoutId.BETA_DRAFT_6 -> "নবপল্লব"
                BanglaLayoutId.CUSTOM -> {
                    ShadhinBanglaRepository.getById(settings.activeCustomLayoutId)?.name
                        ?: "স্বাধীন বাংলা"
                }
                BanglaLayoutId.ORIGINAL -> "প্রভাতফেরী"
            }
        } else {
            "English"
        }
    }

    private fun cancelSpacebarLabelAnimation() {
        spacebarAnimGen++
        activeSpacebarOutgoingTv?.animate()?.cancel()
        activeSpacebarIncomingTv?.animate()?.cancel()
        activeSpacebarOutgoingTv = null
        activeSpacebarIncomingTv = null
    }

    private fun cycleKeyboardLayout(direction: Int) {
        cancelVoiceIfActive()
        ShadhinBanglaRepository.ensureLoaded(context)
        val englishFirst = settings.availableLanguageOrder == LanguageOrder.ENGLISH_FIRST
        val next = LayoutManager.nextKeyboardMode(
            currentLanguage = language,
            currentBanglaLayout = settings.banglaLayoutId,
            direction = direction,
            englishFirst = englishFirst,
            currentCustomLayoutId = settings.activeCustomLayoutId,
            customLayouts = ShadhinBanglaRepository.getAll()
        )
        val langChanged = next.language != language
        val layoutChanged = next.banglaLayoutId != settings.banglaLayoutId
        val customChanged = next.customLayoutId != settings.activeCustomLayoutId
        if (!langChanged && !layoutChanged && !customChanged) return

        val prevLabel = activeSpacebarIncomingTv?.text?.toString()?.takeIf { it.isNotEmpty() }
            ?: currentSpacebarLabel()
        spacebarAnimFromLabel = prevLabel
        spacebarAnimDir = if (direction >= 0) 1 else -1

        settings = settings.copy(
            banglaLayoutId = next.banglaLayoutId,
            activeCustomLayoutId = next.customLayoutId
        )
        if (langChanged) {
            setLanguage(next.language)
            listener?.onLanguageChanged(next.language)
        } else {
            render()
        }
        if (layoutChanged || customChanged) {
            listener?.onBanglaLayoutChanged(next.banglaLayoutId, next.customLayoutId)
        }
    }

    private fun performKeyFeedback(
        view: View,
        soundEffect: Int = AudioManager.FX_KEYPRESS_STANDARD
    ) {
        val controller = feedbackController ?: KeyFeedbackController(context).also {
            feedbackController = it
        }
        if (settings.hapticFeedbackEnabled) {
            controller.playKeyVibration(view)
        }
        if (settings.keypressSoundEnabled) {
            controller.playKeySound(soundEffect)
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

    companion object {
        private const val SPACEBAR_CAROUSEL_DURATION_MS = 210L
    }
}
