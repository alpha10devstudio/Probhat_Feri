package com.alpha10.probhatferi.ui

import android.Manifest
import android.content.ComponentName
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.alpha10.probhatferi.BuildConfig
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.clipboard.ClipboardRepository
import com.alpha10.probhatferi.data.BracketPairMode
import com.alpha10.probhatferi.data.CustomThemeConfig
import com.alpha10.probhatferi.data.KeyFontWeightOption
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.data.LanguageOrder
import com.alpha10.probhatferi.data.ThemeImageStorage
import com.alpha10.probhatferi.data.ThemePresetCatalog
import com.alpha10.probhatferi.data.VoiceLanguageMode
import com.alpha10.probhatferi.databinding.ActivityMainBinding
import com.alpha10.probhatferi.ime.ProbhatFeriImeService
import com.alpha10.probhatferi.ime.ShortcutManager
import com.alpha10.probhatferi.keyboard.FontManager
import com.alpha10.probhatferi.keyboard.KeyFeedbackController
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.LayoutManager
import com.alpha10.probhatferi.settings.SettingsRepository
import com.alpha10.probhatferi.typing.PersonalizedSuggestionRepository
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_REQUEST_MIC_PERMISSION = "extra_request_mic_permission"
        private const val KEY_ACTIVE_TAB = "key_active_tab"
    }

    private enum class NavTab {
        HOME,
        TYPING,
        APPEARANCE,
        THEMES,
        MORE
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var personalizedRepository: PersonalizedSuggestionRepository
    private lateinit var fontManager: FontManager
    private lateinit var shortcutManager: ShortcutManager
    private var previewFeedbackController: KeyFeedbackController? = null

    private var currentTab: NavTab = NavTab.HOME
    private var latestSettings: KeyboardSettings = KeyboardSettings()
    private var isBindingSettings = false
    private var isBindingShortcutUi = false
    private var showAllPresetThemes = false
    private var editingCustomThemeId: String? = null
    private var isThemeMultiDeleteMode = false
    private val selectedThemeIdsForDelete = mutableSetOf<String>()

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val msg = if (granted) {
            "মাইক্রোফোন অনুমতি দেওয়া হয়েছে — এখন কিবোর্ডের Mic ব্যবহার করতে পারেন"
        } else {
            getString(R.string.msg_mic_permission_needed)
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        refreshDiagnosticsIfVisible()
    }

    private val pickThemeImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                ThemeImageStorage.importImageFromUri(applicationContext, uri)
            }
            if (savedPath == null) {
                Toast.makeText(this@MainActivity, "ছবি লোড করা যায়নি", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val oldPath = latestSettings.builderTheme.imagePath
            settingsRepository.updateBuilderTheme { it.copy(imagePath = savedPath) }
            val referenced = buildSet {
                latestSettings.savedCustomThemes.mapNotNullTo(this) { it.imagePath }
                add(savedPath)
            }
            withContext(Dispatchers.IO) {
                ThemeImageStorage.deleteImageIfUnreferenced(oldPath, referenced)
            }
            Toast.makeText(this@MainActivity, "ব্যাকগ্রাউন্ড ছবি যুক্ত হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        settingsRepository = SettingsRepository(applicationContext)
        LayoutManager.ensureLoaded(applicationContext)
        personalizedRepository = PersonalizedSuggestionRepository.getInstance(applicationContext)
        fontManager = FontManager(applicationContext)
        shortcutManager = ShortcutManager(applicationContext)
        shortcutManager.startListening {
            runOnUiThread {
                if (!isDestroyed) {
                    bindPhysicalShortcutSettings()
                }
            }
        }

        savedInstanceState?.getString(KEY_ACTIVE_TAB)?.let { saved ->
            runCatching { NavTab.valueOf(saved) }.getOrNull()?.let { currentTab = it }
        }

        setupNavigation()
        setupHomeListeners()
        setupTypingListeners()
        setupAppearanceListeners()
        setupThemesListeners()
        setupMoreListeners()

        selectTab(currentTab)
        lifecycleScope.launch {
            settingsRepository.ensureDefaultThemesSeeded()
        }
        observeSettings()
        observePersonalizedWords()
        handleMicPermissionIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_ACTIVE_TAB, currentTab.name)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleMicPermissionIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatus()
        refreshDiagnosticsIfVisible()
        refreshPersonalizedSummary()
        bindPhysicalShortcutSettings()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshImeStatus()
    }

    override fun onDestroy() {
        shortcutManager.stopListening()
        previewFeedbackController?.release()
        previewFeedbackController = null
        super.onDestroy()
    }

    private fun handleMicPermissionIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC_PERMISSION, false) == true) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // ========== 5-TAB BOTTOM NAVIGATION ==========

    private fun setupNavigation() {
        binding.navTabHome.setOnClickListener { selectTab(NavTab.HOME) }
        binding.navTabTyping.setOnClickListener { selectTab(NavTab.TYPING) }
        binding.navTabAppearance.setOnClickListener { selectTab(NavTab.APPEARANCE) }
        binding.navTabThemes.setOnClickListener { selectTab(NavTab.THEMES) }
        binding.navTabMore.setOnClickListener { selectTab(NavTab.MORE) }
    }

    private fun selectTab(tab: NavTab) {
        currentTab = tab
        binding.pageHome.root.visibility = if (tab == NavTab.HOME) View.VISIBLE else View.GONE
        binding.pageTyping.root.visibility = if (tab == NavTab.TYPING) View.VISIBLE else View.GONE
        binding.pageAppearance.root.visibility = if (tab == NavTab.APPEARANCE) View.VISIBLE else View.GONE
        binding.pageThemes.root.visibility = if (tab == NavTab.THEMES) View.VISIBLE else View.GONE
        binding.pageMore.root.visibility = if (tab == NavTab.MORE) View.VISIBLE else View.GONE

        val activeBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val mutedColor = ContextCompat.getColor(this, R.color.app_text_secondary)

        val tabs = listOf(
            Triple(NavTab.HOME, binding.navTabHome, binding.navIconHome to binding.navLabelHome),
            Triple(NavTab.TYPING, binding.navTabTyping, binding.navIconTyping to binding.navLabelTyping),
            Triple(NavTab.APPEARANCE, binding.navTabAppearance, binding.navIconAppearance to binding.navLabelAppearance),
            Triple(NavTab.THEMES, binding.navTabThemes, binding.navIconThemes to binding.navLabelThemes),
            Triple(NavTab.MORE, binding.navTabMore, binding.navIconMore to binding.navLabelMore)
        )

        tabs.forEach { (navTab, container, iconAndLabel) ->
            val (icon, label) = iconAndLabel
            val isActive = navTab == tab
            container.setBackgroundResource(if (isActive) R.drawable.bg_nav_active else 0)
            icon.setColorFilter(if (isActive) activeBlue else mutedColor)
            label.setTextColor(if (isActive) activeBlue else mutedColor)
            label.setTypeface(null, if (isActive) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    // ========== PAGE 1: HOME LISTENERS & STATUS ==========

    private fun setupHomeListeners() {
        val h = binding.pageHome
        h.btnEnableIme.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        h.btnSelectIme.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
        h.btnHomeViewThemes.setOnClickListener { selectTab(NavTab.THEMES) }
        h.rowHomeCfgAppearance.setOnClickListener { selectTab(NavTab.APPEARANCE) }
        h.rowHomeCfgLanguage.setOnClickListener {
            selectTab(NavTab.TYPING)
            h.svHome.post {
                binding.pageTyping.svTyping.smoothScrollTo(0, binding.pageTyping.cardLanguageLayout.top)
            }
        }
        h.rowHomeCfgVoice.setOnClickListener {
            selectTab(NavTab.TYPING)
            binding.pageTyping.svTyping.post {
                binding.pageTyping.svTyping.smoothScrollTo(0, binding.pageTyping.cardVoiceTyping.top)
            }
        }
        h.rowHomeCfgClipboard.setOnClickListener { selectTab(NavTab.MORE) }

        h.cardLearningCenter.setOnClickListener { LearningCenterDialog.show(this) }
        h.btnStartLearning.setOnClickListener { LearningCenterDialog.show(this) }
        h.cardShadhinBangla.setOnClickListener {
            startActivity(Intent(this, ShadhinBanglaEditorActivity::class.java))
        }

        h.rowQuickTestKeyboard.setOnClickListener {
            h.etTestKeyboard.requestFocus()
            h.svHome.smoothScrollTo(0, h.etTestKeyboard.top)
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(h.etTestKeyboard, InputMethodManager.SHOW_IMPLICIT)
        }
        h.rowQuickDiagnostics.setOnClickListener {
            ThemeDialogs.showInfoDialog(this, "System Diagnostics", buildDiagnosticsReport())
        }

        h.btnHomeInfo.setOnClickListener { showAboutDialog() }
        h.btnHomeFooterAbout.setOnClickListener { showAboutDialog() }
        h.btnHomeFooterPrivacy.setOnClickListener { showPrivacyDialog() }
        h.btnHomeFooterDeveloper.setOnClickListener { showDeveloperDialog() }

        h.tvHomeFooterVersion.text = "Version ${BuildConfig.VERSION_NAME}"
    }

    private fun refreshImeStatus() {
        val h = binding.pageHome
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        val serviceComponent = ComponentName(this, ProbhatFeriImeService::class.java)
        val enabledList = imm?.enabledInputMethodList.orEmpty()
        val isEnabled = enabledList.any {
            it.packageName == packageName && it.serviceName == serviceComponent.className
        }

        val currentDefault = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        )
        val isSelected = currentDefault == serviceComponent.flattenToShortString() ||
            currentDefault == serviceComponent.flattenToString()

        if (isEnabled) {
            h.tvHomeStatusBadge.text = getString(R.string.home_badge_enabled)
            h.tvHomeStatusBadge.setBackgroundResource(R.drawable.bg_pill_green)
            h.tvHomeStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            h.ivHomeStatusIcon.setColorFilter(ContextCompat.getColor(this, R.color.status_ok))
            h.tvEnabledStatus.text = getString(R.string.status_enabled)
            h.tvEnabledDesc.text = getString(R.string.status_enabled_desc)
        } else {
            h.tvHomeStatusBadge.text = getString(R.string.home_badge_disabled)
            h.tvHomeStatusBadge.setBackgroundResource(R.drawable.bg_pill_amber)
            h.tvHomeStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            h.ivHomeStatusIcon.setColorFilter(ContextCompat.getColor(this, R.color.status_warn))
            h.tvEnabledStatus.text = getString(R.string.status_disabled)
            h.tvEnabledDesc.text = getString(R.string.status_disabled_desc)
        }

        h.tvSelectedStatus.text = getString(
            if (isSelected) R.string.status_selected else R.string.status_not_selected
        )
        h.tvSelectedStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (isSelected) R.color.status_ok else R.color.app_text_secondary
            )
        )
    }

    // ========== PAGE 2: TYPING LISTENERS & SEARCH ==========

    private fun setupTypingListeners() {
        val t = binding.pageTyping

        t.btnToggleTypingSearch.setOnClickListener {
            val showing = t.tilTypingSearch.visibility == View.VISIBLE
            if (showing) {
                t.tilTypingSearch.visibility = View.GONE
                t.etTypingSearch.setText("")
            } else {
                t.tilTypingSearch.visibility = View.VISIBLE
                t.etTypingSearch.requestFocus()
            }
        }

        t.etTypingSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterTypingSettings(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        fun highlightTypingChip(selected: TextView) {
            listOf(
                t.chipJumpTyping,
                t.chipJumpSuggestions,
                t.chipJumpVoice,
                t.chipJumpLanguage,
                t.chipJumpPhysical
            ).forEach { chip ->
                val isSel = chip == selected
                chip.setBackgroundResource(if (isSel) R.drawable.bg_pill_blue else R.drawable.bg_pill_neutral)
                chip.backgroundTintList = if (isSel) {
                    ContextCompat.getColorStateList(this, R.color.accent_blue)
                } else {
                    null
                }
                chip.setTextColor(
                    if (isSel) Color.WHITE else ContextCompat.getColor(this, R.color.app_text_primary)
                )
            }
        }

        t.chipJumpTyping.setOnClickListener {
            highlightTypingChip(t.chipJumpTyping)
            t.svTyping.smoothScrollTo(0, t.cardTypingGestures.top)
        }
        t.chipJumpSuggestions.setOnClickListener {
            highlightTypingChip(t.chipJumpSuggestions)
            t.svTyping.smoothScrollTo(0, t.cardSmartSuggestions.top)
        }
        t.chipJumpVoice.setOnClickListener {
            highlightTypingChip(t.chipJumpVoice)
            t.svTyping.smoothScrollTo(0, t.cardVoiceTyping.top)
        }
        t.chipJumpLanguage.setOnClickListener {
            highlightTypingChip(t.chipJumpLanguage)
            t.svTyping.smoothScrollTo(0, t.cardLanguageLayout.top)
        }
        t.chipJumpPhysical.setOnClickListener {
            highlightTypingChip(t.chipJumpPhysical)
            t.svTyping.smoothScrollTo(0, t.cardPhysicalShortcuts.top)
        }

        t.switchAutoCorrectWord.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setAutoCorrectEnabled(checked) }
        }
        t.switchPersonalizedSuggestions.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setPersonalizedSuggestionsEnabled(checked) }
        }
        t.btnManagePersonalizedWords.setOnClickListener {
            PersonalizedWordsDialog.show(
                context = this,
                scope = lifecycleScope,
                repository = personalizedRepository,
                onDataChanged = { refreshPersonalizedSummary() }
            )
        }
        t.btnResetPersonalizedWords.setOnClickListener {
            ThemeDialogs.showConfirmation(
                context = this,
                title = "১-ক্লিক রিসেট",
                message = "সব সংরক্ষিত পার্সোনালাইজড শব্দ ও নেক্সট ওয়ার্ড ইতিহাস মুছে ডিফল্ট অবস্থায় ফিরিয়ে নেওয়া হবে?",
                positiveText = "Reset All",
                isDestructive = true
            ) {
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        personalizedRepository.resetAll()
                    }
                    refreshPersonalizedSummary()
                    Toast.makeText(
                        this@MainActivity,
                        R.string.msg_personalized_reset_done,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        t.switchDirectShiftLongPress.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setDirectShiftLongPressEnabled(checked) }
        }
        t.switchDevCombos.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setDeveloperCombosEnabled(checked) }
        }
        t.sliderLongPressDelay.addOnChangeListener { _, value, fromUser ->
            val sec = value.coerceIn(KeyboardSettings.MIN_LONG_PRESS_SEC, KeyboardSettings.MAX_LONG_PRESS_SEC)
            val ms = (sec * 1000f).roundToInt()
            t.tvLongPressDelay.text = getString(R.string.setting_long_press_delay, sec)
            if (fromUser && !isBindingSettings) {
                val formatted = String.format(Locale.US, "%.2f", sec)
                if (t.etLongPressSec.text?.toString() != formatted) t.etLongPressSec.setText(formatted)
                lifecycleScope.launch { settingsRepository.setLongPressDelayMs(ms) }
            }
        }
        t.etLongPressSec.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                commitDecimalLongPressInput()
                true
            } else {
                false
            }
        }
        t.etLongPressSec.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && !isBindingSettings) commitDecimalLongPressInput()
        }
        t.btnResetLongPressDuration.setOnClickListener {
            lifecycleScope.launch { settingsRepository.setLongPressDelayMs(KeyboardSettings.DEFAULT_LONG_PRESS_DELAY_MS) }
        }
        t.switchSpaceSwipeLang.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setSpaceSwipeLanguageSwitch(checked) }
        }
        t.switchVolumeCursor.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setVolumeCursorControlEnabled(checked) }
        }
        t.switchEnglishCaseConvert.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setEnglishSelectionCaseConversionEnabled(checked) }
        }
        t.switchSmartPunctuation.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setSmartPunctuationEnabled(checked) }
        }
        t.switchSmartSpace.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setSmartSpaceEnabled(checked) }
        }
        t.switchSmartSpaceClear.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setSmartSpaceClearEnabled(checked) }
        }
        t.switchSmartEnterBehavior.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setSmartEnterEnabled(checked) }
        }
        t.switchSmartEnterLongPressSend.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setSmartEnterLongPressSendEnabled(checked) }
            }
        }
        t.switchPreviewBubble.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setPreviewBubbleEnabled(checked) }
        }
        t.sliderPreviewDuration.addOnChangeListener { _, value, fromUser ->
            val ms = value.roundToInt().coerceIn(KeyboardSettings.MIN_PREVIEW_DURATION_MS, KeyboardSettings.MAX_PREVIEW_DURATION_MS)
            t.tvPreviewDuration.text = getString(R.string.setting_preview_duration, ms)
            if (fromUser && !isBindingSettings) {
                if (t.etPreviewDurationMs.text?.toString() != ms.toString()) t.etPreviewDurationMs.setText(ms.toString())
                lifecycleScope.launch { settingsRepository.setPreviewBubbleDurationMs(ms) }
            }
        }
        t.etPreviewDurationMs.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                commitPreviewDurationInput()
                true
            } else {
                false
            }
        }
        t.etPreviewDurationMs.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && !isBindingSettings) commitPreviewDurationInput()
        }
        t.sliderLongPressSendDuration.addOnChangeListener { _, value, fromUser ->
            val ms = value.roundToInt().coerceIn(
                KeyboardSettings.MIN_SMART_ENTER_LONG_PRESS_SEND_MS,
                KeyboardSettings.MAX_SMART_ENTER_LONG_PRESS_SEND_MS
            )
            t.tvLongPressSendDuration.text = getString(R.string.setting_long_press_send_duration, ms)
            if (fromUser && !isBindingSettings) {
                if (t.etLongPressSendMs.text?.toString() != ms.toString()) t.etLongPressSendMs.setText(ms.toString())
                lifecycleScope.launch { settingsRepository.setSmartEnterLongPressSendDurationMs(ms) }
            }
        }
        t.etLongPressSendMs.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                commitLongPressSendDurationInput()
                true
            } else {
                false
            }
        }
        t.etLongPressSendMs.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && !isBindingSettings) commitLongPressSendDurationInput()
        }
        t.btnResetLongPressSendDuration.setOnClickListener {
            lifecycleScope.launch {
                settingsRepository.setSmartEnterLongPressSendDurationMs(
                    KeyboardSettings.DEFAULT_SMART_ENTER_LONG_PRESS_SEND_MS
                )
            }
        }
        t.switchHaptic.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setHapticFeedbackEnabled(checked) }
                if (checked) {
                    val feedback = previewFeedbackController ?: KeyFeedbackController(applicationContext).also {
                        previewFeedbackController = it
                    }
                    feedback.playKeyVibration(t.switchHaptic)
                }
            }
        }
        t.switchKeypressSound.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setKeypressSoundEnabled(checked) }
        }
        t.switchAutoShiftReset.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setAutoShiftReset(checked) }
        }
        t.switchCapsLock.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setCapsLockEnabled(checked) }
        }

        // Voice Typing
        t.switchVoiceTypingEnabled.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setVoiceTypingEnabled(checked) }
        }
        t.rgVoiceLanguageMode.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.rbVoiceBn -> VoiceLanguageMode.BENGALI
                R.id.rbVoiceEn -> VoiceLanguageMode.ENGLISH
                else -> VoiceLanguageMode.FOLLOW_KEYBOARD
            }
            lifecycleScope.launch { settingsRepository.setVoiceLanguageMode(mode) }
        }
        t.rgVoiceBnLocale.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val locale = if (checkedId == R.id.rbVoiceBnIn) "bn-IN" else "bn-BD"
            lifecycleScope.launch { settingsRepository.setBengaliVoiceLocale(locale) }
        }
        t.rgVoiceEnLocale.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val locale = when (checkedId) {
                R.id.rbVoiceEnGb -> "en-GB"
                R.id.rbVoiceEnIn -> "en-IN"
                else -> "en-US"
            }
            lifecycleScope.launch { settingsRepository.setEnglishVoiceLocale(locale) }
        }
        t.switchVoiceAutoRetry.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setVoiceAutoRetryEnabled(checked) }
        }
        t.sliderVoiceRetryDelay.addOnChangeListener { _, value, fromUser ->
            val sec = ((value * 10f).roundToInt() / 10f).coerceIn(0.2f, 5.0f)
            val ms = (sec * 1000f).roundToInt()
            t.tvVoiceRetryDelay.text = getString(R.string.setting_voice_retry_delay, sec)
            if (fromUser && !isBindingSettings) {
                val formatted = String.format(Locale.US, "%.1f", sec)
                if (t.etVoiceRetrySec.text?.toString() != formatted) t.etVoiceRetrySec.setText(formatted)
                lifecycleScope.launch { settingsRepository.setVoiceRetryDelayMs(ms) }
            }
        }
        t.etVoiceRetrySec.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                commitVoiceRetryDelayInput()
                true
            } else {
                false
            }
        }
        t.etVoiceRetrySec.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && !isBindingSettings) commitVoiceRetryDelayInput()
        }
        t.switchVoicePartialResults.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setVoicePartialResultsEnabled(checked) }
        }
        t.switchVoiceFeedback.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setVoiceInputFeedbackEnabled(checked) }
        }

        // Language
        t.rgDefaultLanguage.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val lang = if (checkedId == R.id.rbLangEnglish) KeyboardLanguage.ENGLISH else KeyboardLanguage.BENGALI
            lifecycleScope.launch { settingsRepository.setDefaultLanguage(lang) }
        }
        t.rgBanglaLayout.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val layoutId = if (checkedId == R.id.rbLayoutBetaDraft6) {
                BanglaLayoutId.BETA_DRAFT_6
            } else {
                BanglaLayoutId.ORIGINAL
            }
            lifecycleScope.launch { settingsRepository.setBanglaLayoutId(layoutId) }
        }
        t.rgLanguageOrder.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val order = if (checkedId == R.id.rbOrderEnFirst) LanguageOrder.ENGLISH_FIRST else LanguageOrder.BENGALI_FIRST
            lifecycleScope.launch { settingsRepository.setAvailableLanguageOrder(order) }
        }
        t.switchLanguageKey.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setLanguageKeyEnabled(checked) }
        }
        t.switchNumberRow.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setNumberRowEnabled(checked) }
        }
        t.switchShowKeyIds.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setShowKeyIds(checked) }
        }

        // Physical Keyboard Shortcut
        t.switchPhysicalShortcutEnabled.setOnCheckedChangeListener { _, checked ->
            if (!isBindingShortcutUi) {
                shortcutManager.setShortcutEnabled(checked)
                bindPhysicalShortcutSettings()
            }
        }
        t.rgShortcutPreset.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingShortcutUi) return@setOnCheckedChangeListener
            val preset = when (checkedId) {
                R.id.rbShortcutCtrlAltP -> ShortcutManager.ShortcutPreset.CTRL_ALT_P
                R.id.rbShortcutCustom -> ShortcutManager.ShortcutPreset.CUSTOM
                else -> ShortcutManager.ShortcutPreset.ALT_P
            }
            shortcutManager.savePresetSelection(preset)
            bindPhysicalShortcutSettings()
        }
        t.btnRecordCustomShortcut.setOnClickListener {
            showRecordShortcutDialog()
        }
        t.btnResetShortcutDefault.setOnClickListener {
            shortcutManager.resetToDefault()
            bindPhysicalShortcutSettings()
            Toast.makeText(this, R.string.msg_shortcut_reset, Toast.LENGTH_SHORT).show()
        }
        bindPhysicalShortcutSettings()
    }

    private fun bindPhysicalShortcutSettings() {
        if (!::binding.isInitialized || !::shortcutManager.isInitialized) return
        val t = binding.pageTyping
        isBindingShortcutUi = true
        try {
            val prefs = shortcutManager.loadUserPreferences()
            bindEnabledBadge(t.tvPhysicalShortcutBadge, prefs.shortcutEnabled)
            t.switchPhysicalShortcutEnabled.isChecked = prefs.shortcutEnabled
            t.tvActiveShortcutSummary.text = getString(
                R.string.physical_shortcut_active_label,
                prefs.activeDisplayLabel()
            )

            val radioId = when (prefs.preset) {
                ShortcutManager.ShortcutPreset.ALT_P -> R.id.rbShortcutAltP
                ShortcutManager.ShortcutPreset.CTRL_ALT_P -> R.id.rbShortcutCtrlAltP
                ShortcutManager.ShortcutPreset.CUSTOM -> R.id.rbShortcutCustom
            }
            t.rgShortcutPreset.check(radioId)

            val controlsAlpha = if (prefs.shortcutEnabled) 1f else 0.55f
            t.rgShortcutPreset.alpha = controlsAlpha
            t.rbShortcutAltP.isEnabled = prefs.shortcutEnabled
            t.rbShortcutCtrlAltP.isEnabled = prefs.shortcutEnabled
            t.rbShortcutCustom.isEnabled = prefs.shortcutEnabled
            t.layoutCustomShortcutControls.alpha = controlsAlpha
            t.btnRecordCustomShortcut.isEnabled = prefs.shortcutEnabled

            t.layoutCustomShortcutControls.visibility =
                if (prefs.preset == ShortcutManager.ShortcutPreset.CUSTOM) View.VISIBLE else View.GONE

            val customCombo = prefs.customCombo
            t.tvCustomShortcutValue.text = if (customCombo != null) {
                getString(R.string.physical_shortcut_custom_current, customCombo.formatDisplayLabel())
            } else {
                getString(R.string.physical_shortcut_custom_not_set)
            }
            t.btnRecordCustomShortcut.setText(
                if (customCombo != null) R.string.btn_change_custom_shortcut else R.string.btn_record_custom_shortcut
            )

            val inspectedCombo = prefs.activeCombo()
                ?: if (prefs.preset == ShortcutManager.ShortcutPreset.CUSTOM) prefs.customCombo else null
            val conflict = inspectedCombo?.let { ShortcutManager.detectPotentialConflict(it) }
            if (prefs.shortcutEnabled && conflict != null) {
                t.cardShortcutConflictWarning.visibility = View.VISIBLE
                val isHigh = conflict.severity == ShortcutManager.ConflictSeverity.HIGH
                t.cardShortcutConflictWarning.setCardBackgroundColor(
                    ContextCompat.getColor(this, if (isHigh) R.color.card_danger_bg else R.color.pill_amber_bg)
                )
                t.cardShortcutConflictWarning.strokeColor = ContextCompat.getColor(
                    this,
                    if (isHigh) R.color.card_danger_stroke else R.color.status_warn
                )
                t.tvShortcutConflictWarning.setTextColor(
                    ContextCompat.getColor(this, if (isHigh) R.color.danger_text else R.color.status_warn)
                )
                t.tvShortcutConflictWarning.text = if (isHigh) {
                    "⚠ Warning: ${conflict.warningMessage}"
                } else {
                    "ℹ ${conflict.warningMessage}"
                }
            } else {
                t.cardShortcutConflictWarning.visibility = View.GONE
            }
        } finally {
            isBindingShortcutUi = false
        }
    }

    private fun showRecordShortcutDialog() {
        val prefs = shortcutManager.getCurrentPreferences()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(6))
        }

        val promptTv = TextView(this).apply {
            text = getString(R.string.dialog_record_shortcut_prompt)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        container.addView(promptTv)

        val previewCard = MaterialCardView(this).apply {
            radius = dp(12).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            strokeColor = ContextCompat.getColor(this@MainActivity, R.color.card_learning_stroke)
            setCardBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.accent_blue_soft))
        }
        val previewTv = TextView(this).apply {
            text = prefs.customCombo?.formatDisplayLabel() ?: getString(R.string.dialog_record_shortcut_waiting)
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.accent_blue))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(14), dp(16), dp(14), dp(16))
        }
        previewCard.addView(previewTv)
        container.addView(
            previewCard,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        )

        val statusTv = TextView(this).apply {
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(10), 0, 0)
        }
        container.addView(statusTv)

        var pendingCombo: ShortcutManager.ShortcutCombo? = null
        var heldModifierBits = 0

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_record_shortcut_title)
            .setView(container)
            .setPositiveButton(R.string.dialog_record_shortcut_btn_save) { _, _ ->
                val chosen = pendingCombo
                if (chosen != null) {
                    val result = shortcutManager.saveCustomShortcut(chosen)
                    if (result is ShortcutManager.ValidationResult.Valid) {
                        bindPhysicalShortcutSettings()
                        Toast.makeText(
                            this,
                            getString(R.string.msg_shortcut_saved, chosen.formatDisplayLabel()),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .create()

        dialog.setOnShowListener {
            val saveButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            saveButton.isEnabled = false

            dialog.setOnKeyListener { _, keyCode, event ->
                if (!ShortcutManager.defaultIsPhysicalKeyEvent(event)) {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        statusTv.visibility = View.VISIBLE
                        statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.status_warn))
                        statusTv.text = getString(R.string.msg_shortcut_physical_only)
                    }
                    return@setOnKeyListener false
                }

                var nextModBits = 0
                if (event.isCtrlPressed) nextModBits = nextModBits or ShortcutManager.MOD_CTRL
                if (event.isAltPressed) nextModBits = nextModBits or ShortcutManager.MOD_ALT
                if (event.isShiftPressed) nextModBits = nextModBits or ShortcutManager.MOD_SHIFT
                val keyModBit = ShortcutManager.modifierBitForKeyCode(keyCode)
                if (keyModBit != 0) {
                    nextModBits = if (event.action == KeyEvent.ACTION_UP) {
                        nextModBits and keyModBit.inv()
                    } else {
                        nextModBits or keyModBit
                    }
                }
                heldModifierBits = nextModBits

                if (ShortcutManager.isModifierKey(keyCode)) {
                    if (event.action == KeyEvent.ACTION_DOWN && pendingCombo == null) {
                        val modLabels = buildList {
                            if ((heldModifierBits and ShortcutManager.MOD_CTRL) != 0) add("Ctrl")
                            if ((heldModifierBits and ShortcutManager.MOD_ALT) != 0) add("Alt")
                            if ((heldModifierBits and ShortcutManager.MOD_SHIFT) != 0) add("Shift")
                        }
                        if (modLabels.isNotEmpty()) {
                            previewTv.text = "${modLabels.joinToString(" + ")} + …"
                            statusTv.visibility = View.VISIBLE
                            statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_secondary))
                            statusTv.text = "এখন একটি মূল কী (যেমন P, L বা Space) চাপুন।"
                        } else {
                            statusTv.visibility = View.VISIBLE
                            statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.danger_text))
                            statusTv.text = "শুধু Ctrl, Alt বা Shift ছাড়া অন্য Modifier গ্রহণযোগ্য নয়।"
                        }
                    } else if (event.action == KeyEvent.ACTION_UP && pendingCombo == null) {
                        previewTv.text = getString(R.string.dialog_record_shortcut_waiting)
                    }
                    return@setOnKeyListener true
                }

                if (event.action == KeyEvent.ACTION_UP) {
                    return@setOnKeyListener true
                }
                if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) {
                    return@setOnKeyListener true
                }

                if (event.isMetaPressed) {
                    pendingCombo = null
                    saveButton.isEnabled = false
                    saveButton.setText(R.string.dialog_record_shortcut_btn_save)
                    previewTv.text = "Meta + ${ShortcutManager.formatKeyCodeName(keyCode)}"
                    statusTv.visibility = View.VISIBLE
                    statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.danger_text))
                    statusTv.text = "Meta / Windows কী শর্টকাট হিসেবে ব্যবহার করা যাবে না — Ctrl, Alt বা Shift ব্যবহার করুন।"
                    return@setOnKeyListener true
                }

                val candidate = ShortcutManager.ShortcutCombo(
                    ctrl = event.isCtrlPressed || (heldModifierBits and ShortcutManager.MOD_CTRL) != 0,
                    alt = event.isAltPressed || (heldModifierBits and ShortcutManager.MOD_ALT) != 0,
                    shift = event.isShiftPressed || (heldModifierBits and ShortcutManager.MOD_SHIFT) != 0,
                    keyCode = keyCode
                )
                previewTv.text = candidate.formatDisplayLabel()

                when (val validation = ShortcutManager.validateShortcutCombo(candidate)) {
                    is ShortcutManager.ValidationResult.Invalid -> {
                        pendingCombo = null
                        saveButton.isEnabled = false
                        saveButton.setText(R.string.dialog_record_shortcut_btn_save)
                        statusTv.visibility = View.VISIBLE
                        statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.danger_text))
                        statusTv.text = validation.reason
                    }
                    is ShortcutManager.ValidationResult.Valid -> {
                        pendingCombo = validation.combo
                        saveButton.isEnabled = true
                        statusTv.visibility = View.VISIBLE
                        val conflict = validation.conflict
                        when {
                            conflict != null && conflict.severity == ShortcutManager.ConflictSeverity.HIGH -> {
                                statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.danger_text))
                                statusTv.text = "⚠ Warning: ${conflict.warningMessage}"
                                saveButton.setText(R.string.dialog_record_shortcut_btn_save_anyway)
                            }
                            conflict != null -> {
                                statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.status_warn))
                                statusTv.text = "ℹ ${conflict.warningMessage}"
                                saveButton.setText(R.string.dialog_record_shortcut_btn_save)
                            }
                            else -> {
                                statusTv.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.status_ok))
                                statusTv.text = "✓ প্রস্তুত — সংরক্ষণ করতে Save Shortcut চাপুন।"
                                saveButton.setText(R.string.dialog_record_shortcut_btn_save)
                            }
                        }
                    }
                }
                true
            }
        }
        dialog.show()
    }

    private fun filterTypingSettings(queryRaw: String) {
        val q = queryRaw.trim().lowercase(Locale.getDefault())
        val t = binding.pageTyping
        val taggedRows = listOf(
            t.switchKeypressSound,
            t.switchHaptic,
            t.switchSmartPunctuation,
            t.switchSmartSpace,
            t.switchSmartSpaceClear,
            t.switchSmartEnterBehavior,
            t.switchSmartEnterLongPressSend,
            t.switchDirectShiftLongPress,
            t.switchDevCombos,
            t.switchSpaceSwipeLang,
            t.switchVolumeCursor,
            t.switchEnglishCaseConvert,
            t.switchAutoShiftReset,
            t.switchCapsLock,
            t.switchPreviewBubble,
            t.switchAutoCorrectWord,
            t.switchPersonalizedSuggestions,
            t.switchVoiceTypingEnabled,
            t.switchVoicePartialResults,
            t.switchVoiceFeedback,
            t.switchVoiceAutoRetry,
            t.switchNumberRow,
            t.switchLanguageKey,
            t.switchShowKeyIds,
            t.switchPhysicalShortcutEnabled
        )
        taggedRows.forEach { view ->
            if (q.isEmpty()) {
                view.visibility = View.VISIBLE
            } else {
                val searchable = "${view.text} ${view.tag ?: ""}".lowercase(Locale.getDefault())
                view.visibility = if (searchable.contains(q)) View.VISIBLE else View.GONE
            }
        }
        t.tvSmartEnterBehaviorSub.visibility = t.switchSmartEnterBehavior.visibility
        t.tvSmartEnterLongPressSendSub.visibility = t.switchSmartEnterLongPressSend.visibility
        t.tvPhysicalShortcutEnabledSub.visibility = t.switchPhysicalShortcutEnabled.visibility
        t.layoutLongPressSendDuration.visibility = if (q.isEmpty()) {
            View.VISIBLE
        } else {
            val durTag = "${t.tvLongPressSendDuration.text} ${t.layoutLongPressSendDuration.tag ?: ""}".lowercase(Locale.getDefault())
            if (durTag.contains(q)) View.VISIBLE else View.GONE
        }
    }

    // ========== PAGE 3: APPEARANCE LISTENERS ==========

    private fun setupAppearanceListeners() {
        val a = binding.pageAppearance

        a.cardModeDark.setOnClickListener {
            lifecycleScope.launch {
                settingsRepository.setThemeMode(KeyboardThemeMode.DARK)
            }
        }
        a.cardModeLight.setOnClickListener {
            lifecycleScope.launch {
                settingsRepository.setThemeMode(KeyboardThemeMode.LIGHT)
            }
        }
        a.cardModeSystem.setOnClickListener {
            lifecycleScope.launch {
                settingsRepository.setThemeMode(KeyboardThemeMode.SYSTEM)
            }
        }

        a.sliderKeyboardHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvKeyboardHeight.text = getString(R.string.setting_keyboard_height, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setKeyboardHeightDp(v) }
        }
        a.sliderLandscapeKeyboardHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt().coerceIn(
                KeyboardSettings.MIN_LANDSCAPE_HEIGHT_PERCENT,
                KeyboardSettings.MAX_LANDSCAPE_HEIGHT_PERCENT
            )
            a.tvLandscapeKeyboardHeight.text = getString(R.string.setting_landscape_keyboard_height, v)
            a.tvLandscapeKeyboardHeightSub.text = getString(R.string.setting_landscape_keyboard_height_sub, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setLandscapeHeightPercent(v) }
            }
        }
        a.btnResetLandscapeHeight.setOnClickListener {
            lifecycleScope.launch {
                settingsRepository.setLandscapeHeightPercent(KeyboardSettings.DEFAULT_LANDSCAPE_HEIGHT_PERCENT)
                Toast.makeText(this@MainActivity, R.string.msg_landscape_height_reset, Toast.LENGTH_SHORT).show()
            }
        }
        a.sliderKeyHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvKeyHeight.text = getString(R.string.setting_key_height, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setKeyHeightDp(v) }
        }
        a.sliderKeySpacing.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvKeySpacing.text = getString(R.string.setting_key_spacing, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setKeySpacingDp(v) }
        }
        a.sliderKeyPadding.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvKeyPadding.text = getString(R.string.setting_key_padding, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setKeyPaddingDp(v) }
        }
        a.sliderCornerRadius.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvCornerRadius.text = getString(R.string.setting_corner_radius, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setCornerRadiusDp(v) }
        }
        a.sliderToolbarHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvToolbarHeight.text = getString(R.string.setting_toolbar_height, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setToolbarHeightDp(v) }
        }
        a.sliderContextRowHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvContextRowHeight.text = getString(R.string.setting_context_height, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setContextRowHeightDp(v) }
        }

        a.sliderBnFontSize.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvBnFontSize.text = getString(R.string.setting_bn_font_size, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setBengaliFontSizeSp(v) }
        }
        a.sliderEnFontSize.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvEnFontSize.text = getString(R.string.setting_en_font_size, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setEnglishFontSizeSp(v) }
        }
        a.sliderSymbolSize.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvSymbolSize.text = getString(R.string.setting_symbol_size, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setSymbolSizeSp(v) }
        }
        a.sliderPreviewTextSize.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvPreviewTextSize.text = getString(R.string.setting_preview_text_size, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setPreviewBubbleTextSizeSp(v) }
        }
        a.sliderPreviewOffset.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            a.tvPreviewOffset.text = getString(R.string.setting_preview_offset, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setPreviewBubbleVerticalOffsetDp(v) }
        }

        a.btnResetFontSettings.setOnClickListener {
            ThemeDialogs.showConfirmation(
                context = this,
                title = "Reset Font Sizes & Weight",
                message = "বাংলা, English ও Symbol-এর ফন্ট সাইজ এবং Font Weight ডিফল্ট অবস্থায় ফিরে যাবে।",
                positiveText = "Reset"
            ) {
                lifecycleScope.launch {
                    settingsRepository.resetFontSettingsToDefaults()
                    Toast.makeText(this@MainActivity, R.string.msg_fonts_reset, Toast.LENGTH_SHORT).show()
                }
            }
        }

        a.rowBnFontWeight.setOnClickListener {
            ThemeDialogs.showFontWeightPicker(this, getString(R.string.setting_bn_font_weight), latestSettings.bengaliFontWeight) { chosen ->
                lifecycleScope.launch { settingsRepository.setBengaliFontWeight(chosen) }
            }
        }
        a.rowEnFontWeight.setOnClickListener {
            ThemeDialogs.showFontWeightPicker(this, getString(R.string.setting_en_font_weight), latestSettings.englishFontWeight) { chosen ->
                lifecycleScope.launch { settingsRepository.setEnglishFontWeight(chosen) }
            }
        }
        a.rowGeneralFontWeight.setOnClickListener {
            ThemeDialogs.showFontWeightPicker(this, getString(R.string.setting_general_font_weight), latestSettings.keyFontWeight) { chosen ->
                lifecycleScope.launch { settingsRepository.setKeyFontWeight(chosen) }
            }
        }

        a.switchShowKeyBorder.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setShowKeyBorder(checked) }
        }
        a.switchShowKeyShadow.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setShowKeyShadow(checked) }
        }
        a.switchShowSecondaryLabels.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setShowSecondaryLabels(checked) }
        }
        a.switchAppearancePopup.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setPreviewBubbleEnabled(checked) }
        }

        a.cardResetAppearance.setOnClickListener {
            ThemeDialogs.showConfirmation(
                context = this,
                title = getString(R.string.btn_reset_appearance),
                message = "Keyboard Dimensions, Typography, Font Weights, Key Border/Shadow ও Display Mode ডিফল্ট অবস্থায় ফিরিয়ে নেওয়া হবে। আপনার Saved Custom Theme অক্ষত থাকবে।",
                positiveText = "Reset"
            ) {
                lifecycleScope.launch {
                    settingsRepository.resetAppearanceToDefaults()
                    Toast.makeText(this@MainActivity, R.string.msg_appearance_reset, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ========== PAGE 4: THEMES & CUSTOM BUILDER ==========

    private fun setupThemesListeners() {
        val th = binding.pageThemes

        fun highlightThemePill(selected: TextView) {
            listOf(th.chipMyThemes, th.chipCustomBuilder).forEach { chip ->
                val isSel = chip == selected
                chip.setBackgroundResource(if (isSel) R.drawable.bg_pill_blue else R.drawable.bg_pill_neutral)
                chip.backgroundTintList = if (isSel) {
                    ContextCompat.getColorStateList(this, R.color.accent_blue)
                } else {
                    null
                }
                chip.setTextColor(
                    if (isSel) Color.WHITE else ContextCompat.getColor(this, R.color.app_text_primary)
                )
            }
        }

        th.chipMyThemes.setOnClickListener {
            highlightThemePill(th.chipMyThemes)
            th.svThemes.smoothScrollTo(0, th.cardThemeLibrary.top)
        }
        th.chipCustomBuilder.setOnClickListener {
            highlightThemePill(th.chipCustomBuilder)
            th.svThemes.smoothScrollTo(0, th.cardCustomBuilder.top)
        }

        th.btnThemesViewAll.setOnClickListener {
            showAllPresetThemes = !showAllPresetThemes
            th.btnThemesViewAll.text = getString(
                if (showAllPresetThemes) R.string.view_featured_themes else R.string.view_all_themes
            )
            renderThemeLibrary(latestSettings)
        }

        th.btnChooseThemeImage.setOnClickListener {
            pickThemeImageLauncher.launch("image/*")
        }
        th.btnRemoveThemeImage.setOnClickListener {
            val oldPath = latestSettings.builderTheme.imagePath ?: return@setOnClickListener
            ThemeDialogs.showConfirmation(
                context = this,
                title = "Remove Background Image",
                message = "থিম বিল্ডার থেকে ব্যাকগ্রাউন্ড ছবিটি সরিয়ে ফেলা হবে?",
                positiveText = "Remove",
                isDestructive = true
            ) {
                lifecycleScope.launch {
                    settingsRepository.updateBuilderTheme { it.copy(imagePath = null) }
                    val referenced = latestSettings.savedCustomThemes.mapNotNull { it.imagePath }.toSet()
                    withContext(Dispatchers.IO) {
                        ThemeImageStorage.deleteImageIfUnreferenced(oldPath, referenced)
                    }
                    Toast.makeText(this@MainActivity, "ব্যাকগ্রাউন্ড ছবি সরানো হয়েছে", Toast.LENGTH_SHORT).show()
                }
            }
        }

        fun bindColorPicker(
            row: View,
            titleRes: Int,
            currentHex: () -> String,
            updater: (com.alpha10.probhatferi.data.CustomThemeConfig, String) -> com.alpha10.probhatferi.data.CustomThemeConfig
        ) {
            row.setOnClickListener {
                ThemeDialogs.showColorPicker(this, getString(titleRes), currentHex()) { hex ->
                    lifecycleScope.launch { settingsRepository.updateBuilderTheme { updater(it, hex) } }
                }
            }
        }

        bindColorPicker(th.rowColorKbBg, R.string.color_kb_bg, { latestSettings.builderTheme.kbBgHex }) { cfg, hex ->
            cfg.copy(kbBgHex = hex)
        }
        bindColorPicker(th.rowColorContextBg, R.string.color_context_bg, { latestSettings.builderTheme.resolvedContextBgHex() }) { cfg, hex ->
            cfg.copy(contextBgHex = hex)
        }
        bindColorPicker(th.rowColorContextText, R.string.color_context_text, { latestSettings.builderTheme.resolvedContextTextHex() }) { cfg, hex ->
            cfg.copy(contextTextHex = hex)
        }
        bindColorPicker(th.rowColorToolbarBg, R.string.color_toolbar_bg, { latestSettings.builderTheme.resolvedToolbarBgHex() }) { cfg, hex ->
            cfg.copy(toolbarBgHex = hex)
        }
        bindColorPicker(th.rowColorToolbarIcon, R.string.color_toolbar_icon, { latestSettings.builderTheme.resolvedToolbarIconHex() }) { cfg, hex ->
            cfg.copy(toolbarIconHex = hex)
        }
        bindColorPicker(th.rowColorToolbarActiveBg, R.string.color_toolbar_active_bg, { latestSettings.builderTheme.resolvedToolbarActiveBgHex() }) { cfg, hex ->
            cfg.copy(toolbarActiveBgHex = hex)
        }
        bindColorPicker(th.rowColorToolbarActiveIcon, R.string.color_toolbar_active_icon, { latestSettings.builderTheme.resolvedToolbarActiveIconHex() }) { cfg, hex ->
            cfg.copy(toolbarActiveIconHex = hex)
        }
        bindColorPicker(th.rowColorKeyBg, R.string.color_key_bg, { latestSettings.builderTheme.keyBgHex }) { cfg, hex ->
            cfg.copy(keyBgHex = hex)
        }
        bindColorPicker(th.rowColorKeyText, R.string.color_key_text, { latestSettings.builderTheme.keyTextHex }) { cfg, hex ->
            cfg.copy(keyTextHex = hex)
        }
        bindColorPicker(th.rowColorMutedText, R.string.color_muted_text, { latestSettings.builderTheme.mutedHex }) { cfg, hex ->
            cfg.copy(mutedHex = hex)
        }
        bindColorPicker(th.rowColorBorder, R.string.color_key_border, { latestSettings.builderTheme.borderHex }) { cfg, hex ->
            cfg.copy(borderHex = hex)
        }
        bindColorPicker(th.rowColorSpecialKey, R.string.color_special_key, { latestSettings.builderTheme.specialKeyHex }) { cfg, hex ->
            cfg.copy(specialKeyHex = hex)
        }
        bindColorPicker(th.rowColorSpecialKeyText, R.string.color_special_key_text, { latestSettings.builderTheme.resolvedSpecialKeyTextHex() }) { cfg, hex ->
            cfg.copy(specialKeyTextHex = hex)
        }
        bindColorPicker(th.rowColorEnterBg, R.string.color_enter_bg, { latestSettings.builderTheme.enterBgHex }) { cfg, hex ->
            cfg.copy(enterBgHex = hex)
        }
        bindColorPicker(th.rowColorEnterIcon, R.string.color_enter_icon, { latestSettings.builderTheme.resolvedEnterIconHex() }) { cfg, hex ->
            cfg.copy(enterIconHex = hex)
        }

        th.sliderThemeBrightness.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            th.tvThemeBrightness.text = getString(R.string.ctrl_img_brightness, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.updateBuilderTheme { it.copy(imageBrightness = v) } }
            }
        }
        th.sliderThemeBlur.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            th.tvThemeBlur.text = getString(R.string.ctrl_bg_blur, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.updateBuilderTheme { it.copy(bgBlur = v) } }
            }
        }
        th.sliderThemeOverlay.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            th.tvThemeOverlay.text = getString(R.string.ctrl_bg_overlay, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.updateBuilderTheme { it.copy(bgOverlay = v) } }
            }
        }
        th.sliderThemeTransparency.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            th.tvThemeTransparency.text = getString(R.string.ctrl_kb_transparency, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.updateBuilderTheme { it.copy(kbTransparency = v) } }
            }
        }

        th.btnCancelThemeEdit.setOnClickListener {
            exitCustomThemeEditMode(clearNameInput = true)
        }

        th.btnSaveCustomTheme.setOnClickListener {
            val enteredName = th.etCustomThemeName.text?.toString().orEmpty()
            th.etCustomThemeName.error = null
            val wasEditingId = editingCustomThemeId
            lifecycleScope.launch {
                when (val result = settingsRepository.saveOrUpdateCustomTheme(wasEditingId, enteredName)) {
                    is SettingsRepository.ThemeSaveResult.Success -> {
                        exitCustomThemeEditMode(clearNameInput = true)
                        val msg = if (wasEditingId != null) {
                            "\"${result.theme.name}\" আপডেট ও সক্রিয় হয়েছে"
                        } else {
                            "\"${result.theme.name}\" সেভ ও সক্রিয় হয়েছে"
                        }
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                    SettingsRepository.ThemeSaveResult.DuplicateName -> {
                        th.etCustomThemeName.error = getString(R.string.msg_duplicate_theme_name)
                        Toast.makeText(
                            this@MainActivity,
                            R.string.msg_duplicate_theme_name,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    SettingsRepository.ThemeSaveResult.NotFound -> {
                        exitCustomThemeEditMode(clearNameInput = true)
                        Toast.makeText(this@MainActivity, "থিমটি খুঁজে পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        th.btnToggleThemeMultiSelect.setOnClickListener {
            isThemeMultiDeleteMode = !isThemeMultiDeleteMode
            if (!isThemeMultiDeleteMode) {
                selectedThemeIdsForDelete.clear()
            }
            renderSavedCustomThemes(latestSettings)
        }

        th.btnDeleteSelectedThemes.setOnClickListener {
            val count = selectedThemeIdsForDelete.size
            if (count == 0) return@setOnClickListener
            ThemeDialogs.showConfirmation(
                context = this,
                title = "Delete $count Custom Themes",
                message = "নির্বাচিত ${count}টি Custom Theme স্থায়ীভাবে মুছে ফেলা হবে?",
                positiveText = "Delete All ($count)",
                isDestructive = true
            ) {
                val toDelete = selectedThemeIdsForDelete.toSet()
                lifecycleScope.launch {
                    settingsRepository.deleteCustomThemes(toDelete)
                    if (editingCustomThemeId in toDelete) {
                        exitCustomThemeEditMode(clearNameInput = true)
                    }
                    selectedThemeIdsForDelete.clear()
                    isThemeMultiDeleteMode = false
                    Toast.makeText(
                        this@MainActivity,
                        "${toDelete.size}টি Custom Theme মুছে ফেলা হয়েছে",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun exitCustomThemeEditMode(clearNameInput: Boolean) {
        val th = binding.pageThemes
        editingCustomThemeId = null
        th.layoutEditingThemeBanner.visibility = View.GONE
        th.btnSaveCustomTheme.setText(R.string.btn_save_theme)
        th.etCustomThemeName.error = null
        if (clearNameInput) {
            th.etCustomThemeName.setText("")
        }
    }

    private fun renderThemeLibrary(settings: KeyboardSettings) {
        val th = binding.pageThemes
        th.themeLibraryGrid.removeAllViews()
        val items = if (showAllPresetThemes) {
            ThemePresetCatalog.ALL_PRESETS
        } else {
            ThemePresetCatalog.FEATURED_PRESETS
        }
        val activeBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val strokeDefault = ContextCompat.getColor(this, R.color.app_card_stroke)
        val okColor = ContextCompat.getColor(this, R.color.status_ok)

        items.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            pair.forEachIndexed { idx, preset ->
                val isActive = settings.activeThemeId == preset.id
                val card = MaterialCardView(this).apply {
                    setCardBackgroundColor(Color.WHITE)
                    radius = dp(14).toFloat()
                    cardElevation = 0f
                    strokeColor = if (isActive) activeBlue else strokeDefault
                    strokeWidth = if (isActive) dp(2) else dp(1)
                    setOnClickListener {
                        lifecycleScope.launch {
                            settingsRepository.setActiveThemeId(preset.id)
                            settingsRepository.setThemeMode(
                                if (preset.isDarkTone()) KeyboardThemeMode.DARK else KeyboardThemeMode.LIGHT
                            )
                        }
                    }
                }
                val inner = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                }
                inner.addView(
                    KeyboardPreviewHelper.buildThemeCardThumbnail(this, preset, fontManager),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                )
                val footer = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8), 0, 0)
                }
                footer.addView(TextView(this).apply {
                    text = preset.name
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, Typeface.BOLD)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (isActive) {
                    footer.addView(TextView(this).apply {
                        text = getString(R.string.theme_active_badge)
                        setTextColor(okColor)
                        setBackgroundResource(R.drawable.bg_pill_green)
                        setPadding(dp(8), dp(2), dp(8), dp(2))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                        setTypeface(null, Typeface.BOLD)
                    })
                }
                inner.addView(footer)
                card.addView(inner)
                row.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx == 0) marginEnd = dp(6) else marginStart = dp(6)
                })
            }
            if (pair.size == 1) {
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(6) })
            }
            th.themeLibraryGrid.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }
    }

    private fun renderSavedCustomThemes(settings: KeyboardSettings) {
        val th = binding.pageThemes
        th.savedThemesContainer.removeAllViews()
        val list = settings.savedCustomThemes
        val existingIds = list.map { it.id }.toSet()
        selectedThemeIdsForDelete.retainAll(existingIds)
        if (list.isEmpty()) {
            isThemeMultiDeleteMode = false
            selectedThemeIdsForDelete.clear()
        }

        th.tvSavedThemesEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        th.btnToggleThemeMultiSelect.visibility = if (list.isNotEmpty()) View.VISIBLE else View.GONE
        th.btnToggleThemeMultiSelect.setText(
            if (isThemeMultiDeleteMode) R.string.btn_cancel_select else R.string.btn_select_themes
        )
        th.layoutThemeMultiActions.visibility = if (isThemeMultiDeleteMode && list.isNotEmpty()) View.VISIBLE else View.GONE
        th.tvSelectedThemesCount.text = "${selectedThemeIdsForDelete.size}টি নির্বাচিত"
        th.btnDeleteSelectedThemes.isEnabled = selectedThemeIdsForDelete.isNotEmpty()
        th.btnDeleteSelectedThemes.alpha = if (selectedThemeIdsForDelete.isNotEmpty()) 1f else 0.5f

        if (list.isEmpty()) return

        val activeBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val strokeDefault = ContextCompat.getColor(this, R.color.app_card_stroke)
        val dangerColor = ContextCompat.getColor(this, R.color.danger_text)
        val okColor = ContextCompat.getColor(this, R.color.status_ok)

        list.forEach { theme ->
            val isActive = settings.activeThemeId == theme.id
            val isSelectedForDelete = theme.id in selectedThemeIdsForDelete
            val card = MaterialCardView(this).apply {
                setCardBackgroundColor(Color.WHITE)
                radius = dp(12).toFloat()
                cardElevation = 0f
                strokeColor = when {
                    isThemeMultiDeleteMode && isSelectedForDelete -> dangerColor
                    isActive -> activeBlue
                    else -> strokeDefault
                }
                strokeWidth = if ((isThemeMultiDeleteMode && isSelectedForDelete) || isActive) dp(2) else dp(1)
                if (isThemeMultiDeleteMode) {
                    setOnClickListener {
                        if (!selectedThemeIdsForDelete.add(theme.id)) {
                            selectedThemeIdsForDelete.remove(theme.id)
                        }
                        renderSavedCustomThemes(latestSettings)
                    }
                }
            }
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            if (isThemeMultiDeleteMode) {
                val cb = CheckBox(this).apply {
                    isChecked = isSelectedForDelete
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) {
                            selectedThemeIdsForDelete.add(theme.id)
                        } else {
                            selectedThemeIdsForDelete.remove(theme.id)
                        }
                        renderSavedCustomThemes(latestSettings)
                    }
                }
                top.addView(cb, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(4) })
            }

            val thumbWrap = FrameLayout(this)
            thumbWrap.addView(KeyboardPreviewHelper.buildThemeCardThumbnail(this, theme, fontManager))
            top.addView(thumbWrap, LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            })
            val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            titleCol.addView(TextView(this).apply {
                text = theme.name
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.app_text_primary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
            })
            if (isActive) {
                titleCol.addView(TextView(this).apply {
                    text = getString(R.string.theme_active_badge)
                    setTextColor(okColor)
                    setBackgroundResource(R.drawable.bg_pill_green)
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    setTypeface(null, Typeface.BOLD)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(4)
                })
            }
            top.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(top)

            if (!isThemeMultiDeleteMode) {
                val actionScroll = HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                }
                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(8), 0, 0)
                }
                fun actionChip(label: String, tint: Int, onClick: () -> Unit) {
                    val btn = TextView(this).apply {
                        text = label
                        setTextColor(tint)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setTypeface(null, Typeface.BOLD)
                        setPadding(dp(10), dp(5), dp(10), dp(5))
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#F8FAFC"))
                            cornerRadius = dp(8).toFloat()
                            setStroke(1, strokeDefault)
                        }
                        setOnClickListener { onClick() }
                    }
                    actions.addView(btn, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) })
                }

                actionChip(if (isActive) "Applied" else "Apply", activeBlue) {
                    lifecycleScope.launch {
                        settingsRepository.setActiveThemeId(theme.id)
                        settingsRepository.setThemeMode(
                            if (theme.isDarkTone()) KeyboardThemeMode.DARK else KeyboardThemeMode.LIGHT
                        )
                    }
                }
                actionChip("Edit", activeBlue) {
                    editingCustomThemeId = theme.id
                    th.layoutEditingThemeBanner.visibility = View.VISIBLE
                    th.tvEditingThemeLabel.text = getString(R.string.theme_editing_label, theme.name)
                    th.btnSaveCustomTheme.setText(R.string.btn_update_theme)
                    th.etCustomThemeName.setText(theme.name)
                    th.etCustomThemeName.error = null
                    lifecycleScope.launch {
                        settingsRepository.loadThemeIntoBuilder(theme)
                        th.svThemes.smoothScrollTo(0, th.cardCustomBuilder.top)
                    }
                }
                actionChip("Rename", ContextCompat.getColor(this, R.color.app_text_primary)) {
                    ThemeDialogs.showRenameDialog(
                        context = this,
                        currentName = theme.name,
                        isDuplicate = { candidate ->
                            ThemePresetCatalog.isDuplicateCustomName(
                                candidate = candidate,
                                existingThemes = latestSettings.savedCustomThemes,
                                excludeThemeId = theme.id
                            )
                        }
                    ) { nextName ->
                        lifecycleScope.launch {
                            val ok = settingsRepository.renameCustomTheme(theme.id, nextName)
                            if (!ok) {
                                Toast.makeText(
                                    this@MainActivity,
                                    R.string.msg_duplicate_theme_name,
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else if (editingCustomThemeId == theme.id) {
                                th.tvEditingThemeLabel.text = getString(R.string.theme_editing_label, nextName)
                                th.etCustomThemeName.setText(nextName)
                            }
                        }
                    }
                }
                actionChip("Duplicate", ContextCompat.getColor(this, R.color.app_text_primary)) {
                    lifecycleScope.launch {
                        val dup = settingsRepository.duplicateCustomTheme(theme.id)
                        if (dup != null) {
                            Toast.makeText(
                                this@MainActivity,
                                "\"${dup.name}\" তৈরি হয়েছে",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                actionChip("Delete", dangerColor) {
                    ThemeDialogs.showConfirmation(
                        context = this,
                        title = "Delete Custom Theme",
                        message = "\"${theme.name}\" থিমটি স্থায়ীভাবে মুছে ফেলা হবে?",
                        positiveText = "Delete",
                        isDestructive = true
                    ) {
                        lifecycleScope.launch {
                            settingsRepository.deleteCustomTheme(theme.id)
                            if (editingCustomThemeId == theme.id) {
                                exitCustomThemeEditMode(clearNameInput = true)
                            }
                        }
                    }
                }

                actionScroll.addView(actions)
                root.addView(actionScroll)
            }
            card.addView(root)
            th.savedThemesContainer.addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
    }

    // ========== PAGE 5: MORE SETTINGS LISTENERS ==========

    private fun setupMoreListeners() {
        val m = binding.pageMore
        m.tvAppVersion.text = BuildConfig.VERSION_NAME

        m.rgBracketPairMode.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.rbPairOff -> BracketPairMode.OFF
                R.id.rbPairAuto -> BracketPairMode.AUTO_PAIR
                else -> BracketPairMode.LONG_PRESS_ONLY
            }
            lifecycleScope.launch { settingsRepository.setBracketPairMode(mode) }
        }
        m.switchTypeOver.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setTypeOverEnabled(checked) }
        }
        m.switchBsPair.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setBackspacePairDelete(checked) }
        }
        m.sliderRecentSymbolsLimit.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            m.tvRecentSymbolsLimit.text = getString(R.string.setting_recent_sym_limit, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setRecentSymbolsLimit(v) }
        }

        m.switchClipboardEnabled.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setClipboardEnabled(checked) }
        }
        m.switchClipboardInPassword.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setClipboardInPasswordFieldsEnabled(checked) }
            }
        }
        m.sliderClipLimit.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            m.tvClipLimit.text = getString(R.string.setting_clip_limit, v)
            if (fromUser && !isBindingSettings) lifecycleScope.launch { settingsRepository.setClipboardHistoryLimit(v) }
        }
        m.rgClipAutoDelete.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val hours = when (checkedId) {
                R.id.rbClip1h -> 1
                R.id.rbClip3h -> 3
                R.id.rbClip12h -> 12
                R.id.rbClip24h -> 24
                R.id.rbClip7d -> 168
                else -> 0
            }
            lifecycleScope.launch {
                settingsRepository.setClipboardAutoDeleteHours(hours)
                if (hours > 0) {
                    ClipboardRepository(applicationContext).pruneExpiredNow(hours)
                }
            }
        }

        m.switchDiagnosticMode.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) lifecycleScope.launch { settingsRepository.setDeveloperDiagnosticMode(checked) }
        }

        m.btnResetNewFeatureSettings.setOnClickListener {
            ThemeDialogs.showConfirmation(
                context = this,
                title = getString(R.string.reset_new_features_title),
                message = "শুধু নতুন ফিচারের সেটিংস ডিফল্ট অবস্থায় ফিরিয়ে নেওয়া হবে। আপনার Saved Custom Themes, Clipboard ও সাম্প্রতিক তালিকা অক্ষত থাকবে।",
                positiveText = "Reset Features"
            ) {
                lifecycleScope.launch {
                    settingsRepository.resetNewFeatureSettings()
                    Toast.makeText(this@MainActivity, R.string.msg_new_settings_reset, Toast.LENGTH_SHORT).show()
                }
            }
        }

        m.btnResetAllSettings.setOnClickListener {
            ThemeDialogs.showConfirmation(
                context = this,
                title = getString(R.string.reset_all_title),
                message = "সকল কিবোর্ড কনফিগারেশন ডিফল্ট অবস্থায় ফিরে যাবে। তবে আপনার তৈরি করা Saved Custom Theme ও আপলোড করা ছবি সংরক্ষিত থাকবে।",
                positiveText = "Reset Everything",
                isDestructive = true
            ) {
                lifecycleScope.launch {
                    settingsRepository.resetToDefaults()
                    shortcutManager.resetToDefault()
                    bindPhysicalShortcutSettings()
                    Toast.makeText(this@MainActivity, R.string.msg_settings_reset, Toast.LENGTH_SHORT).show()
                }
            }
        }

        m.rowMorePrivacy.setOnClickListener { showPrivacyDialog() }
        m.rowMoreDeveloper.setOnClickListener { showDeveloperDialog() }
    }

    // ========== INPUT PARSERS ==========

    private fun commitDecimalLongPressInput() {
        val t = binding.pageTyping
        val raw = t.etLongPressSec.text?.toString()?.trim()?.replace(',', '.')
        val parsed = raw?.toFloatOrNull()
        val validSec = if (parsed != null && !parsed.isNaN() && !parsed.isInfinite()) {
            parsed.coerceIn(KeyboardSettings.MIN_LONG_PRESS_SEC, KeyboardSettings.MAX_LONG_PRESS_SEC)
        } else {
            KeyboardSettings.DEFAULT_LONG_PRESS_SEC
        }
        val snappedMs = ((validSec * 100f).roundToInt() * 10).coerceIn(
            KeyboardSettings.MIN_LONG_PRESS_DELAY_MS,
            KeyboardSettings.MAX_LONG_PRESS_DELAY_MS
        )
        t.etLongPressSec.setText(String.format(Locale.US, "%.2f", snappedMs / 1000f))
        t.etLongPressSec.error = if (parsed == null || parsed < 0.15f || parsed > 1.00f) "Range 0.15–1.00" else null
        lifecycleScope.launch { settingsRepository.setLongPressDelayMs(snappedMs) }
    }

    private fun commitPreviewDurationInput() {
        val t = binding.pageTyping
        val parsed = t.etPreviewDurationMs.text?.toString()?.trim()?.toIntOrNull()
        val snapped = ((parsed ?: KeyboardSettings.DEFAULT_PREVIEW_DURATION_MS) / 10f).roundToInt() * 10
        val clamped = snapped.coerceIn(KeyboardSettings.MIN_PREVIEW_DURATION_MS, KeyboardSettings.MAX_PREVIEW_DURATION_MS)
        t.etPreviewDurationMs.setText(clamped.toString())
        t.etPreviewDurationMs.error = if (parsed == null || parsed < 50 || parsed > 800) "Range 50–800" else null
        lifecycleScope.launch { settingsRepository.setPreviewBubbleDurationMs(clamped) }
    }

    private fun commitLongPressSendDurationInput() {
        val t = binding.pageTyping
        val parsed = t.etLongPressSendMs.text?.toString()?.trim()?.toIntOrNull()
        val snapped = ((parsed ?: KeyboardSettings.DEFAULT_SMART_ENTER_LONG_PRESS_SEND_MS) / 10f).roundToInt() * 10
        val clamped = snapped.coerceIn(
            KeyboardSettings.MIN_SMART_ENTER_LONG_PRESS_SEND_MS,
            KeyboardSettings.MAX_SMART_ENTER_LONG_PRESS_SEND_MS
        )
        t.etLongPressSendMs.setText(clamped.toString())
        t.etLongPressSendMs.error = if (
            parsed == null ||
            parsed < KeyboardSettings.MIN_SMART_ENTER_LONG_PRESS_SEND_MS ||
            parsed > KeyboardSettings.MAX_SMART_ENTER_LONG_PRESS_SEND_MS
        ) {
            "Range 300–1500"
        } else {
            null
        }
        lifecycleScope.launch { settingsRepository.setSmartEnterLongPressSendDurationMs(clamped) }
    }

    private fun commitVoiceRetryDelayInput() {
        val t = binding.pageTyping
        val raw = t.etVoiceRetrySec.text?.toString()?.trim()?.replace(',', '.')
        val parsed = raw?.toFloatOrNull()
        val validSec = if (parsed != null && !parsed.isNaN() && !parsed.isInfinite()) parsed.coerceIn(0.2f, 5.0f) else 1.0f
        val snappedMs = ((validSec * 10f).roundToInt() * 100).coerceIn(
            KeyboardSettings.MIN_VOICE_RETRY_DELAY_MS,
            KeyboardSettings.MAX_VOICE_RETRY_DELAY_MS
        )
        t.etVoiceRetrySec.setText(String.format(Locale.US, "%.1f", snappedMs / 1000f))
        t.etVoiceRetrySec.error = if (parsed == null || parsed < 0.2f || parsed > 5.0f) "Range 0.2–5.0" else null
        lifecycleScope.launch { settingsRepository.setVoiceRetryDelayMs(snappedMs) }
    }

    // ========== DIAGNOSTICS & ABOUT DIALOGS ==========

    private fun buildDiagnosticsReport(): String {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val vibrateGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.VIBRATE
        ) == PackageManager.PERMISSION_GRANTED
        val hasVibrator = (previewFeedbackController ?: KeyFeedbackController(applicationContext).also {
            previewFeedbackController = it
        }).isVibratorAvailable
        val speechAvailable = SpeechRecognizer.isRecognitionAvailable(this)
        val onDeviceAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        } else {
            false
        }
        val fonts = fontManager.buildDiagnosticReport()

        return buildString {
            appendLine("Package: $packageName")
            appendLine("Speech Recognition Available: $speechAvailable")
            appendLine("On-Device Recognition (API 31+): $onDeviceAvailable")
            appendLine("RECORD_AUDIO Permission: ${if (micGranted) "GRANTED" else "DENIED"}")
            appendLine("Vibrator Hardware: $hasVibrator | VIBRATE Permission: ${if (vibrateGranted) "GRANTED" else "DENIED"}")
            appendLine("---")
            appendLine("Font inter_english: ${if (fonts.englishLoaded) "Loaded" else "System Fallback"} (Glyph 'A': ${fonts.englishSampleSupported})")
            appendLine("Font notosans_bengali: ${if (fonts.bengaliLoaded) "Loaded" else "System Fallback"} (Glyph 'ক': ${fonts.bengaliSampleSupported})")
            append("Font notosans_symbols2: ${if (fonts.symbols2Loaded) "Loaded" else "System Fallback"} (Glyph '₿': ${fonts.symbols2SampleSupported})")
        }
    }

    private fun refreshDiagnosticsIfVisible() {
        val panel = binding.pageMore.tvDiagnosticsPanel
        if (panel.visibility == View.VISIBLE) {
            panel.text = buildDiagnosticsReport()
        }
    }

    private fun showAboutDialog() {
        ThemeDialogs.showInfoDialog(
            this,
            "About PROBHAT FERI",
            "PROBHAT FERI বাংলা ও English কিবোর্ড।\n" +
                "Version: ${BuildConfig.VERSION_NAME}\n" +
                "Package ID: $packageName\n\n" +
                "স্বাধীন বাংলা টাইপিং অভিজ্ঞতা — দ্রুত যুক্তবর্ণ, ভয়েস টাইপিং, কাস্টম থিম স্টুডিও এবং স্মার্ট ক্লিপবোর্ড।"
        )
    }

    private fun showPrivacyDialog() {
        ThemeDialogs.showInfoDialog(
            this,
            "Privacy Policy",
            "• PROBHAT FERI সম্পূর্ণ অফলাইন ও অন-ডিভাইস ইনপুট পদ্ধতি।\n" +
                "• আপনার টাইপ করা কোনো লেখা, পাসওয়ার্ড বা ক্লিপবোর্ড ডেটা কোনো সার্ভারে পাঠানো হয় না।\n" +
                "• পাসওয়ার্ড ফিল্ডে ক্লিপবোর্ড ও অটো-সেভ স্বয়ংক্রিয়ভাবে নিষ্ক্রিয় থাকে।\n" +
                "• কাস্টম থিমের ছবি কেবল অ্যাপের প্রাইভেট স্টোরেজে সংরক্ষিত থাকে।"
        )
    }

    private fun showDeveloperDialog() {
        ThemeDialogs.showInfoDialog(
            this,
            "Developer Information",
            "Developer Studio: ALPHA 10 DEV STUDIO\n" +
                "Product: PROBHAT FERI Keyboard\n" +
                "Application ID: com.alpha10.probhatferi\n" +
                "Platform: Android (Kotlin + Material 3)"
        )
    }

    // ========== SETTINGS BINDING ==========

    private fun isSystemDarkMode(): Boolean {
        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun updateSwatchView(view: View, hex: String) {
        val parsed = runCatching { Color.parseColor(hex) }.getOrDefault(Color.DKGRAY)
        view.background = GradientDrawable().apply {
            setColor(parsed)
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), ContextCompat.getColor(this@MainActivity, R.color.app_card_stroke))
        }
    }

    private fun bindAppearanceDisplayModeCards(mode: KeyboardThemeMode) {
        val a = binding.pageAppearance
        val activeBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val muted = ContextCompat.getColor(this, R.color.app_text_secondary)
        val strokeDefault = ContextCompat.getColor(this, R.color.app_card_stroke)

        val items = listOf(
            Triple(KeyboardThemeMode.DARK, a.cardModeDark, a.ivModeDark to a.tvModeDark),
            Triple(KeyboardThemeMode.LIGHT, a.cardModeLight, a.ivModeLight to a.tvModeLight),
            Triple(KeyboardThemeMode.SYSTEM, a.cardModeSystem, a.ivModeSystem to a.tvModeSystem)
        )
        items.forEach { (m, card, iconAndTv) ->
            val (iv, tv) = iconAndTv
            val sel = m == mode
            card.strokeColor = if (sel) activeBlue else strokeDefault
            card.strokeWidth = if (sel) dp(2) else dp(1)
            iv.setColorFilter(if (sel) activeBlue else muted)
            tv.setTextColor(if (sel) activeBlue else muted)
            tv.setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun bindEnabledBadge(tv: TextView, enabled: Boolean) {
        if (enabled) {
            tv.text = getString(R.string.state_enabled)
            tv.setBackgroundResource(R.drawable.bg_pill_green)
            tv.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        } else {
            tv.text = getString(R.string.state_disabled)
            tv.setBackgroundResource(R.drawable.bg_pill_neutral)
            tv.setTextColor(ContextCompat.getColor(this, R.color.pill_neutral_text))
        }
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepository.settingsFlow.collectLatest { s ->
                    latestSettings = s
                    isBindingSettings = true
                    val systemDark = isSystemDarkMode()

                    // Page 1: Home Summaries & Preview
                    val h = binding.pageHome
                    val themeName = ThemePresetCatalog.resolveDisplayName(s.activeThemeId, s.savedCustomThemes)
                    h.tvHomeActiveTheme.text = getString(R.string.home_active_theme, themeName)
                    val modeLabel = when (s.themeMode) {
                        KeyboardThemeMode.DARK -> "Dark"
                        KeyboardThemeMode.LIGHT -> "Light"
                        KeyboardThemeMode.SYSTEM -> "System"
                    }
                    h.tvHomeCfgAppearanceValue.text = if (s.activeThemeId == ThemePresetCatalog.DEFAULT_PRESET_ID) {
                        modeLabel
                    } else {
                        "$themeName · $modeLabel"
                    }
                    h.tvHomeCfgLanguageValue.text = when (s.availableLanguageOrder) {
                        LanguageOrder.BENGALI_FIRST -> "বাংলা + English"
                        LanguageOrder.ENGLISH_FIRST -> "English + বাংলা"
                    }
                    bindEnabledBadge(h.tvHomeCfgVoiceBadge, s.voiceTypingEnabled)
                    bindEnabledBadge(h.tvHomeCfgClipboardBadge, s.clipboardEnabled)
                    KeyboardPreviewHelper.renderFullMiniKeyboard(
                        context = this@MainActivity,
                        container = h.homeMiniKeyboardContainer,
                        settings = s,
                        fontManager = fontManager,
                        systemDark = systemDark,
                        showSampleBar = false
                    )

                    // Page 2: Typing
                    val t = binding.pageTyping
                    t.switchDirectShiftLongPress.isChecked = s.directShiftLongPressEnabled
                    t.switchDevCombos.isChecked = s.developerCombosEnabled
                    val sec = (s.longPressDelayMs / 1000f).coerceIn(KeyboardSettings.MIN_LONG_PRESS_SEC, KeyboardSettings.MAX_LONG_PRESS_SEC)
                    t.sliderLongPressDelay.value = ((sec * 100f).roundToInt() / 100f).coerceIn(0.15f, 1.00f)
                    t.tvLongPressDelay.text = getString(R.string.setting_long_press_delay, sec)
                    if (!t.etLongPressSec.hasFocus()) {
                        t.etLongPressSec.setText(String.format(Locale.US, "%.2f", sec))
                        t.etLongPressSec.error = null
                    }
                    t.switchSpaceSwipeLang.isChecked = s.spaceSwipeLanguageSwitch
                    t.switchVolumeCursor.isChecked = s.volumeCursorControlEnabled
                    t.switchEnglishCaseConvert.isChecked = s.englishSelectionCaseConversionEnabled
                    t.switchSmartPunctuation.isChecked = s.smartPunctuationEnabled
                    t.switchSmartSpace.isChecked = s.smartSpaceEnabled
                    t.switchSmartSpaceClear.isChecked = s.smartSpaceClearEnabled
                    t.switchSmartEnterBehavior.isChecked = s.smartEnterEnabled
                    t.switchSmartEnterLongPressSend.isChecked = s.smartEnterLongPressSendEnabled
                    val longPressSendActive = s.smartEnterEnabled && s.smartEnterLongPressSendEnabled
                    t.switchSmartEnterLongPressSend.isEnabled = s.smartEnterEnabled
                    t.switchSmartEnterLongPressSend.alpha = if (s.smartEnterEnabled) 1f else 0.55f
                    t.tvSmartEnterLongPressSendSub.alpha = if (s.smartEnterEnabled) 1f else 0.55f
                    t.switchPreviewBubble.isChecked = s.previewBubbleEnabled
                    val durSnapped = ((s.previewBubbleDurationMs / 10f).roundToInt() * 10).coerceIn(50, 800)
                    t.sliderPreviewDuration.value = durSnapped.toFloat()
                    t.tvPreviewDuration.text = getString(R.string.setting_preview_duration, durSnapped)
                    if (!t.etPreviewDurationMs.hasFocus()) {
                        t.etPreviewDurationMs.setText(durSnapped.toString())
                        t.etPreviewDurationMs.error = null
                    }
                    val sendHoldSnapped = ((s.smartEnterLongPressSendDurationMs / 10f).roundToInt() * 10).coerceIn(
                        KeyboardSettings.MIN_SMART_ENTER_LONG_PRESS_SEND_MS,
                        KeyboardSettings.MAX_SMART_ENTER_LONG_PRESS_SEND_MS
                    )
                    t.sliderLongPressSendDuration.value = sendHoldSnapped.toFloat()
                    t.sliderLongPressSendDuration.isEnabled = longPressSendActive
                    t.tvLongPressSendDuration.text = getString(R.string.setting_long_press_send_duration, sendHoldSnapped)
                    t.layoutLongPressSendDuration.alpha = if (longPressSendActive) 1f else 0.55f
                    t.etLongPressSendMs.isEnabled = longPressSendActive
                    t.btnResetLongPressSendDuration.isEnabled = longPressSendActive
                    if (!t.etLongPressSendMs.hasFocus()) {
                        t.etLongPressSendMs.setText(sendHoldSnapped.toString())
                        t.etLongPressSendMs.error = null
                    }
                    t.switchHaptic.isChecked = s.hapticFeedbackEnabled
                    t.switchKeypressSound.isChecked = s.keypressSoundEnabled
                    t.switchAutoShiftReset.isChecked = s.autoShiftReset
                    t.switchCapsLock.isChecked = s.capsLockEnabled

                    t.switchAutoCorrectWord.isChecked = s.autoCorrectEnabled
                    t.switchPersonalizedSuggestions.isChecked = s.personalizedSuggestionsEnabled
                    bindEnabledBadge(t.tvSuggestionsPersonalBadge, s.personalizedSuggestionsEnabled)
                    refreshPersonalizedSummary()

                    bindEnabledBadge(t.tvTypingVoiceBadge, s.voiceTypingEnabled)
                    t.switchVoiceTypingEnabled.isChecked = s.voiceTypingEnabled
                    when (s.voiceLanguageMode) {
                        VoiceLanguageMode.FOLLOW_KEYBOARD -> t.rgVoiceLanguageMode.check(R.id.rbVoiceFollow)
                        VoiceLanguageMode.BENGALI -> t.rgVoiceLanguageMode.check(R.id.rbVoiceBn)
                        VoiceLanguageMode.ENGLISH -> t.rgVoiceLanguageMode.check(R.id.rbVoiceEn)
                    }
                    t.rgVoiceBnLocale.check(if (s.bengaliVoiceLocale == "bn-IN") R.id.rbVoiceBnIn else R.id.rbVoiceBnBd)
                    t.rgVoiceEnLocale.check(
                        when (s.englishVoiceLocale) {
                            "en-GB" -> R.id.rbVoiceEnGb
                            "en-IN" -> R.id.rbVoiceEnIn
                            else -> R.id.rbVoiceEnUs
                        }
                    )
                    t.switchVoiceAutoRetry.isChecked = s.voiceAutoRetryEnabled
                    val retrySec = (((s.voiceRetryDelayMs / 1000f) * 10f).roundToInt() / 10f).coerceIn(0.2f, 5.0f)
                    t.sliderVoiceRetryDelay.value = retrySec
                    t.tvVoiceRetryDelay.text = getString(R.string.setting_voice_retry_delay, retrySec)
                    if (!t.etVoiceRetrySec.hasFocus()) {
                        t.etVoiceRetrySec.setText(String.format(Locale.US, "%.1f", retrySec))
                        t.etVoiceRetrySec.error = null
                    }
                    t.switchVoicePartialResults.isChecked = s.voicePartialResultsEnabled
                    t.switchVoiceFeedback.isChecked = s.voiceInputFeedbackEnabled

                    when (s.defaultLanguage) {
                        KeyboardLanguage.BENGALI -> t.rgDefaultLanguage.check(R.id.rbLangBengali)
                        KeyboardLanguage.ENGLISH -> t.rgDefaultLanguage.check(R.id.rbLangEnglish)
                    }
                    when (s.banglaLayoutId) {
                        BanglaLayoutId.ORIGINAL -> t.rgBanglaLayout.check(R.id.rbLayoutOriginal)
                        BanglaLayoutId.BETA_DRAFT_6 -> t.rgBanglaLayout.check(R.id.rbLayoutBetaDraft6)
                        BanglaLayoutId.CUSTOM -> t.rgBanglaLayout.clearCheck()
                    }
                    when (s.availableLanguageOrder) {
                        LanguageOrder.BENGALI_FIRST -> t.rgLanguageOrder.check(R.id.rbOrderBnFirst)
                        LanguageOrder.ENGLISH_FIRST -> t.rgLanguageOrder.check(R.id.rbOrderEnFirst)
                    }
                    t.switchLanguageKey.isChecked = s.languageKeyEnabled
                    t.switchNumberRow.isChecked = s.numberRowEnabled
                    t.switchShowKeyIds.isChecked = s.showKeyIds

                    // Page 3: Appearance
                    val a = binding.pageAppearance
                    bindAppearanceDisplayModeCards(s.themeMode)
                    a.sliderKeyboardHeight.value = s.keyboardHeightDp.toFloat()
                    a.tvKeyboardHeight.text = getString(R.string.setting_keyboard_height, s.keyboardHeightDp)
                    a.sliderLandscapeKeyboardHeight.value = s.landscapeHeightPercent.toFloat()
                    a.tvLandscapeKeyboardHeight.text = getString(
                        R.string.setting_landscape_keyboard_height,
                        s.landscapeHeightPercent
                    )
                    a.tvLandscapeKeyboardHeightSub.text = getString(
                        R.string.setting_landscape_keyboard_height_sub,
                        s.landscapeHeightPercent
                    )
                    val canResetLandscape =
                        s.landscapeHeightPercent != KeyboardSettings.DEFAULT_LANDSCAPE_HEIGHT_PERCENT
                    a.btnResetLandscapeHeight.isEnabled = canResetLandscape
                    a.btnResetLandscapeHeight.alpha = if (canResetLandscape) 1f else 0.55f
                    a.sliderKeyHeight.value = s.keyHeightDp.toFloat()
                    a.tvKeyHeight.text = getString(R.string.setting_key_height, s.keyHeightDp)
                    a.sliderKeySpacing.value = s.keySpacingDp.toFloat()
                    a.tvKeySpacing.text = getString(R.string.setting_key_spacing, s.keySpacingDp)
                    a.sliderKeyPadding.value = s.keyPaddingDp.toFloat()
                    a.tvKeyPadding.text = getString(R.string.setting_key_padding, s.keyPaddingDp)
                    a.sliderCornerRadius.value = s.cornerRadiusDp.toFloat()
                    a.tvCornerRadius.text = getString(R.string.setting_corner_radius, s.cornerRadiusDp)
                    a.sliderToolbarHeight.value = s.toolbarHeightDp.toFloat()
                    a.tvToolbarHeight.text = getString(R.string.setting_toolbar_height, s.toolbarHeightDp)
                    a.sliderContextRowHeight.value = s.contextRowHeightDp.toFloat()
                    a.tvContextRowHeight.text = getString(R.string.setting_context_height, s.contextRowHeightDp)

                    a.sliderBnFontSize.value = s.bengaliFontSizeSp.toFloat()
                    a.tvBnFontSize.text = getString(R.string.setting_bn_font_size, s.bengaliFontSizeSp)
                    a.sliderEnFontSize.value = s.englishFontSizeSp.toFloat()
                    a.tvEnFontSize.text = getString(R.string.setting_en_font_size, s.englishFontSizeSp)
                    a.sliderSymbolSize.value = s.symbolSizeSp.toFloat()
                    a.tvSymbolSize.text = getString(R.string.setting_symbol_size, s.symbolSizeSp)
                    a.sliderPreviewTextSize.value = s.previewBubbleTextSizeSp.toFloat()
                    a.tvPreviewTextSize.text = getString(R.string.setting_preview_text_size, s.previewBubbleTextSizeSp)
                    a.sliderPreviewOffset.value = s.previewBubbleVerticalOffsetDp.toFloat()
                    a.tvPreviewOffset.text = getString(R.string.setting_preview_offset, s.previewBubbleVerticalOffsetDp)

                    a.tvBnFontWeightPill.text = s.bengaliFontWeight.label
                    a.tvEnFontWeightPill.text = s.englishFontWeight.label
                    a.tvGeneralFontWeightPill.text = s.keyFontWeight.label

                    a.switchShowKeyBorder.isChecked = s.showKeyBorder
                    a.switchShowKeyShadow.isChecked = s.showKeyShadow
                    a.switchShowSecondaryLabels.isChecked = s.showSecondaryLabels
                    a.switchAppearancePopup.isChecked = s.previewBubbleEnabled

                    KeyboardPreviewHelper.renderFullMiniKeyboard(
                        context = this@MainActivity,
                        container = a.appearanceMiniKeyboardContainer,
                        settings = s,
                        fontManager = fontManager,
                        systemDark = systemDark,
                        showSampleBar = true
                    )

                    // Page 4: Themes & Custom Builder
                    val th = binding.pageThemes
                    val builder = s.builderTheme
                    renderThemeLibrary(s)
                    renderSavedCustomThemes(s)
                    th.btnRemoveThemeImage.visibility = if (builder.imagePath.isNullOrBlank()) View.GONE else View.VISIBLE
                    th.tvUploadBgSub.text = if (builder.imagePath.isNullOrBlank()) {
                        getString(R.string.upload_bg_sub)
                    } else {
                        "ব্যাকগ্রাউন্ড ছবি নির্বাচিত হয়েছে — নিচের স্লাইডার দিয়ে adjust করুন"
                    }
                    updateSwatchView(th.swatchKbBg, builder.kbBgHex)
                    updateSwatchView(th.swatchContextBg, builder.resolvedContextBgHex())
                    updateSwatchView(th.swatchContextText, builder.resolvedContextTextHex())
                    updateSwatchView(th.swatchToolbarBg, builder.resolvedToolbarBgHex())
                    updateSwatchView(th.swatchToolbarIcon, builder.resolvedToolbarIconHex())
                    updateSwatchView(th.swatchToolbarActiveBg, builder.resolvedToolbarActiveBgHex())
                    updateSwatchView(th.swatchToolbarActiveIcon, builder.resolvedToolbarActiveIconHex())
                    updateSwatchView(th.swatchKeyBg, builder.keyBgHex)
                    updateSwatchView(th.swatchKeyText, builder.keyTextHex)
                    updateSwatchView(th.swatchMutedText, builder.mutedHex)
                    updateSwatchView(th.swatchKeyBorder, builder.borderHex)
                    updateSwatchView(th.swatchSpecialKey, builder.specialKeyHex)
                    updateSwatchView(th.swatchSpecialKeyText, builder.resolvedSpecialKeyTextHex())
                    updateSwatchView(th.swatchEnterBg, builder.enterBgHex)
                    updateSwatchView(th.swatchEnterIcon, builder.resolvedEnterIconHex())

                    th.sliderThemeBrightness.value = ((builder.imageBrightness / 5) * 5).coerceIn(10, 150).toFloat()
                    th.tvThemeBrightness.text = getString(R.string.ctrl_img_brightness, builder.imageBrightness)
                    th.sliderThemeBlur.value = ((builder.bgBlur / 5) * 5).coerceIn(0, 100).toFloat()
                    th.tvThemeBlur.text = getString(R.string.ctrl_bg_blur, builder.bgBlur)
                    th.sliderThemeOverlay.value = ((builder.bgOverlay / 5) * 5).coerceIn(0, 90).toFloat()
                    th.tvThemeOverlay.text = getString(R.string.ctrl_bg_overlay, builder.bgOverlay)
                    th.sliderThemeTransparency.value = ((builder.kbTransparency / 5) * 5).coerceIn(20, 100).toFloat()
                    th.tvThemeTransparency.text = getString(R.string.ctrl_kb_transparency, builder.kbTransparency)

                    KeyboardPreviewHelper.renderFullMiniKeyboard(
                        context = this@MainActivity,
                        container = th.builderMiniKeyboardContainer,
                        settings = s,
                        fontManager = fontManager,
                        systemDark = systemDark,
                        overrideTheme = builder,
                        showSampleBar = false
                    )

                    // Page 5: More
                    val m = binding.pageMore
                    when (s.bracketPairMode) {
                        BracketPairMode.OFF -> m.rgBracketPairMode.check(R.id.rbPairOff)
                        BracketPairMode.LONG_PRESS_ONLY -> m.rgBracketPairMode.check(R.id.rbPairLong)
                        BracketPairMode.AUTO_PAIR -> m.rgBracketPairMode.check(R.id.rbPairAuto)
                    }
                    m.switchTypeOver.isChecked = s.typeOverEnabled
                    m.switchBsPair.isChecked = s.backspacePairDelete
                    m.sliderRecentSymbolsLimit.value = s.recentSymbolsLimit.toFloat()
                    m.tvRecentSymbolsLimit.text = getString(R.string.setting_recent_sym_limit, s.recentSymbolsLimit)

                    bindEnabledBadge(m.tvMoreClipboardBadge, s.clipboardEnabled)
                    m.switchClipboardEnabled.isChecked = s.clipboardEnabled
                    m.switchClipboardInPassword.isChecked = s.clipboardInPasswordFieldsEnabled
                    m.sliderClipLimit.value = s.clipboardHistoryLimit.toFloat()
                    m.tvClipLimit.text = getString(R.string.setting_clip_limit, s.clipboardHistoryLimit)
                    when (s.clipboardAutoDeleteHours) {
                        1 -> m.rgClipAutoDelete.check(R.id.rbClip1h)
                        3 -> m.rgClipAutoDelete.check(R.id.rbClip3h)
                        12 -> m.rgClipAutoDelete.check(R.id.rbClip12h)
                        24 -> m.rgClipAutoDelete.check(R.id.rbClip24h)
                        168 -> m.rgClipAutoDelete.check(R.id.rbClip7d)
                        else -> m.rgClipAutoDelete.check(R.id.rbClipNever)
                    }

                    m.switchDiagnosticMode.isChecked = s.developerDiagnosticMode
                    m.tvDiagnosticsPanel.visibility = if (s.developerDiagnosticMode) View.VISIBLE else View.GONE
                    refreshDiagnosticsIfVisible()

                    isBindingSettings = false
                }
            }
        }
    }

    private fun observePersonalizedWords() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                personalizedRepository.entriesFlow.collectLatest { entries ->
                    updatePersonalizedSummaryText(entries)
                }
            }
        }
    }

    private fun refreshPersonalizedSummary() {
        updatePersonalizedSummaryText(personalizedRepository.store.getEntriesSnapshot())
    }

    private fun updatePersonalizedSummaryText(entries: List<com.alpha10.probhatferi.typing.PersonalizedWordEntry>) {
        val wordCount = entries.size
        val nextLinkCount = entries.sumOf { it.nextWords.size }
        binding.pageTyping.tvPersonalizedWordsSummary.text = getString(
            R.string.personalized_stats_summary,
            wordCount,
            nextLinkCount
        )
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
