package com.alpha10.probhatferi.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.data.BracketPairMode
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.databinding.ActivityMainBinding
import com.alpha10.probhatferi.ime.ProbhatFeriImeService
import com.alpha10.probhatferi.settings.SettingsRepository
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_REQUEST_MIC_PERMISSION = "extra_request_mic_permission"
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var settingsRepository: SettingsRepository
    private var isBindingSettings = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val msg = if (granted) {
            "মাইক্রোফোন অনুমতি দেওয়া হয়েছে — এখন কিবোর্ডের Mic ব্যবহার করতে পারেন"
        } else {
            getString(R.string.msg_mic_permission_needed)
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        settingsRepository = SettingsRepository(applicationContext)

        binding.btnEnableIme.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        binding.btnSelectIme.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }

        setupSettingsListeners()
        observeSettings()
        handleMicPermissionIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleMicPermissionIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshImeStatus()
        }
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

    private fun refreshImeStatus() {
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

        binding.tvEnabledStatus.text = getString(
            if (isEnabled) R.string.status_enabled else R.string.status_disabled
        )
        binding.tvEnabledStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (isEnabled) R.color.status_ok else R.color.status_warn
            )
        )

        binding.tvSelectedStatus.text = getString(
            if (isSelected) R.string.status_selected else R.string.status_not_selected
        )
        binding.tvSelectedStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (isSelected) R.color.status_ok else R.color.app_text_secondary
            )
        )
    }

    private fun setupSettingsListeners() {
        // Typing & Gestures
        binding.switchDirectShiftLongPress.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setDirectShiftLongPressEnabled(checked) }
            }
        }
        binding.switchDevCombos.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setDeveloperCombosEnabled(checked) }
            }
        }
        binding.sliderLongPressDelay.addOnChangeListener { _, value, fromUser ->
            val sec = value.coerceIn(
                KeyboardSettings.MIN_LONG_PRESS_SEC,
                KeyboardSettings.MAX_LONG_PRESS_SEC
            )
            val ms = (sec * 1000f).roundToInt()
            binding.tvLongPressDelay.text = getString(R.string.setting_long_press_delay, sec)
            if (fromUser && !isBindingSettings) {
                val formatted = String.format(Locale.US, "%.2f", sec)
                if (binding.etLongPressSec.text?.toString() != formatted) {
                    binding.etLongPressSec.setText(formatted)
                }
                lifecycleScope.launch { settingsRepository.setLongPressDelayMs(ms) }
            }
        }
        binding.etLongPressSec.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                commitDecimalLongPressInput()
                true
            } else {
                false
            }
        }
        binding.etLongPressSec.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && !isBindingSettings) {
                commitDecimalLongPressInput()
            }
        }
        binding.btnResetLongPressDuration.setOnClickListener {
            lifecycleScope.launch {
                settingsRepository.setLongPressDelayMs(KeyboardSettings.DEFAULT_LONG_PRESS_DELAY_MS)
            }
        }
        binding.switchSpaceSwipeLang.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setSpaceSwipeLanguageSwitch(checked) }
            }
        }
        binding.switchHaptic.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setHapticFeedbackEnabled(checked) }
            }
        }
        binding.switchKeypressSound.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setKeypressSoundEnabled(checked) }
            }
        }
        binding.switchAutoShiftReset.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setAutoShiftReset(checked) }
            }
        }
        binding.switchCapsLock.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setCapsLockEnabled(checked) }
            }
        }

        // Appearance
        binding.rgTheme.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.rbThemeLight -> KeyboardThemeMode.LIGHT
                R.id.rbThemeSystem -> KeyboardThemeMode.SYSTEM
                else -> KeyboardThemeMode.DARK
            }
            lifecycleScope.launch { settingsRepository.setThemeMode(mode) }
        }
        binding.sliderKeyboardHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvKeyboardHeight.text = getString(R.string.setting_keyboard_height, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setKeyboardHeightDp(v) }
            }
        }
        binding.sliderKeyHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvKeyHeight.text = getString(R.string.setting_key_height, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setKeyHeightDp(v) }
            }
        }
        binding.sliderKeySpacing.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvKeySpacing.text = getString(R.string.setting_key_spacing, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setKeySpacingDp(v) }
            }
        }
        binding.sliderKeyPadding.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvKeyPadding.text = getString(R.string.setting_key_padding, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setKeyPaddingDp(v) }
            }
        }
        binding.sliderCornerRadius.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvCornerRadius.text = getString(R.string.setting_corner_radius, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setCornerRadiusDp(v) }
            }
        }
        binding.sliderFontSize.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvFontSize.text = getString(R.string.setting_font_size, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setFontSizeSp(v) }
            }
        }
        binding.sliderSymbolSize.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvSymbolSize.text = getString(R.string.setting_symbol_size, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setSymbolSizeSp(v) }
            }
        }
        binding.sliderToolbarHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvToolbarHeight.text = getString(R.string.setting_toolbar_height, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setToolbarHeightDp(v) }
            }
        }
        binding.sliderContextRowHeight.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvContextRowHeight.text = getString(R.string.setting_context_height, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setContextRowHeightDp(v) }
            }
        }

        // Language
        binding.rgDefaultLanguage.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val lang = if (checkedId == R.id.rbLangEnglish) {
                KeyboardLanguage.ENGLISH
            } else {
                KeyboardLanguage.BENGALI
            }
            lifecycleScope.launch { settingsRepository.setDefaultLanguage(lang) }
        }
        binding.switchLanguageKey.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setLanguageKeyEnabled(checked) }
            }
        }
        binding.switchNumberRow.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setNumberRowEnabled(checked) }
            }
        }
        binding.switchShowKeyIds.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setShowKeyIds(checked) }
            }
        }

        // Symbols, Emoji & Pairing
        binding.rgBracketPairMode.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.rbPairOff -> BracketPairMode.OFF
                R.id.rbPairAuto -> BracketPairMode.AUTO_PAIR
                else -> BracketPairMode.LONG_PRESS_ONLY
            }
            lifecycleScope.launch { settingsRepository.setBracketPairMode(mode) }
        }
        binding.switchTypeOver.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setTypeOverEnabled(checked) }
            }
        }
        binding.switchBsPair.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setBackspacePairDelete(checked) }
            }
        }
        binding.switchRememberCategory.setOnCheckedChangeListener { _, checked ->
            if (!isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setRememberLastSymbolCategory(checked) }
            }
        }
        binding.sliderRecentSymbolsLimit.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvRecentSymbolsLimit.text = getString(R.string.setting_recent_sym_limit, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setRecentSymbolsLimit(v) }
            }
        }

        // Clipboard
        binding.sliderClipLimit.addOnChangeListener { _, value, fromUser ->
            val v = value.roundToInt()
            binding.tvClipLimit.text = getString(R.string.setting_clip_limit, v)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch { settingsRepository.setClipboardHistoryLimit(v) }
            }
        }
        binding.rgClipAutoDelete.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val hours = when (checkedId) {
                R.id.rbClip1h -> 1
                R.id.rbClip24h -> 24
                R.id.rbClip7d -> 168
                else -> 0
            }
            lifecycleScope.launch { settingsRepository.setClipboardAutoDeleteHours(hours) }
        }

        // Reset All
        binding.btnResetAllSettings.setOnClickListener {
            lifecycleScope.launch {
                settingsRepository.resetToDefaults()
                Toast.makeText(this@MainActivity, R.string.msg_settings_reset, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun commitDecimalLongPressInput() {
        val raw = binding.etLongPressSec.text?.toString()?.trim()?.replace(',', '.')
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
        val normalizedSec = snappedMs / 1000f
        binding.etLongPressSec.setText(String.format(Locale.US, "%.2f", normalizedSec))
        binding.etLongPressSec.error = if (parsed == null || parsed < 0.15f || parsed > 1.00f) {
            "Range 0.15–1.00"
        } else {
            null
        }
        lifecycleScope.launch {
            settingsRepository.setLongPressDelayMs(snappedMs)
        }
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepository.settingsFlow.collectLatest { s ->
                    isBindingSettings = true

                    // Typing & Gestures
                    binding.switchDirectShiftLongPress.isChecked = s.directShiftLongPressEnabled
                    binding.switchDevCombos.isChecked = s.developerCombosEnabled
                    val sec = (s.longPressDelayMs / 1000f).coerceIn(
                        KeyboardSettings.MIN_LONG_PRESS_SEC,
                        KeyboardSettings.MAX_LONG_PRESS_SEC
                    )
                    binding.sliderLongPressDelay.value = ((sec * 100f).roundToInt() / 100f)
                    binding.tvLongPressDelay.text = getString(R.string.setting_long_press_delay, sec)
                    if (!binding.etLongPressSec.hasFocus()) {
                        binding.etLongPressSec.setText(String.format(Locale.US, "%.2f", sec))
                        binding.etLongPressSec.error = null
                    }
                    binding.switchSpaceSwipeLang.isChecked = s.spaceSwipeLanguageSwitch
                    binding.switchHaptic.isChecked = s.hapticFeedbackEnabled
                    binding.switchKeypressSound.isChecked = s.keypressSoundEnabled
                    binding.switchAutoShiftReset.isChecked = s.autoShiftReset
                    binding.switchCapsLock.isChecked = s.capsLockEnabled

                    // Appearance
                    when (s.themeMode) {
                        KeyboardThemeMode.DARK -> binding.rgTheme.check(R.id.rbThemeDark)
                        KeyboardThemeMode.LIGHT -> binding.rgTheme.check(R.id.rbThemeLight)
                        KeyboardThemeMode.SYSTEM -> binding.rgTheme.check(R.id.rbThemeSystem)
                    }
                    binding.sliderKeyboardHeight.value = s.keyboardHeightDp.toFloat()
                    binding.tvKeyboardHeight.text = getString(R.string.setting_keyboard_height, s.keyboardHeightDp)

                    binding.sliderKeyHeight.value = s.keyHeightDp.toFloat()
                    binding.tvKeyHeight.text = getString(R.string.setting_key_height, s.keyHeightDp)

                    binding.sliderKeySpacing.value = s.keySpacingDp.toFloat()
                    binding.tvKeySpacing.text = getString(R.string.setting_key_spacing, s.keySpacingDp)

                    binding.sliderKeyPadding.value = s.keyPaddingDp.toFloat()
                    binding.tvKeyPadding.text = getString(R.string.setting_key_padding, s.keyPaddingDp)

                    binding.sliderCornerRadius.value = s.cornerRadiusDp.toFloat()
                    binding.tvCornerRadius.text = getString(R.string.setting_corner_radius, s.cornerRadiusDp)

                    binding.sliderFontSize.value = s.fontSizeSp.toFloat()
                    binding.tvFontSize.text = getString(R.string.setting_font_size, s.fontSizeSp)

                    binding.sliderSymbolSize.value = s.symbolSizeSp.toFloat()
                    binding.tvSymbolSize.text = getString(R.string.setting_symbol_size, s.symbolSizeSp)

                    binding.sliderToolbarHeight.value = s.toolbarHeightDp.toFloat()
                    binding.tvToolbarHeight.text = getString(R.string.setting_toolbar_height, s.toolbarHeightDp)

                    binding.sliderContextRowHeight.value = s.contextRowHeightDp.toFloat()
                    binding.tvContextRowHeight.text = getString(R.string.setting_context_height, s.contextRowHeightDp)

                    // Language
                    when (s.defaultLanguage) {
                        KeyboardLanguage.BENGALI -> binding.rgDefaultLanguage.check(R.id.rbLangBengali)
                        KeyboardLanguage.ENGLISH -> binding.rgDefaultLanguage.check(R.id.rbLangEnglish)
                    }
                    binding.switchLanguageKey.isChecked = s.languageKeyEnabled
                    binding.switchNumberRow.isChecked = s.numberRowEnabled
                    binding.switchShowKeyIds.isChecked = s.showKeyIds

                    // Symbols & Pairing
                    when (s.bracketPairMode) {
                        BracketPairMode.OFF -> binding.rgBracketPairMode.check(R.id.rbPairOff)
                        BracketPairMode.LONG_PRESS_ONLY -> binding.rgBracketPairMode.check(R.id.rbPairLong)
                        BracketPairMode.AUTO_PAIR -> binding.rgBracketPairMode.check(R.id.rbPairAuto)
                    }
                    binding.switchTypeOver.isChecked = s.typeOverEnabled
                    binding.switchBsPair.isChecked = s.backspacePairDelete
                    binding.switchRememberCategory.isChecked = s.rememberLastSymbolCategory
                    binding.sliderRecentSymbolsLimit.value = s.recentSymbolsLimit.toFloat()
                    binding.tvRecentSymbolsLimit.text = getString(R.string.setting_recent_sym_limit, s.recentSymbolsLimit)

                    // Clipboard
                    binding.sliderClipLimit.value = s.clipboardHistoryLimit.toFloat()
                    binding.tvClipLimit.text = getString(R.string.setting_clip_limit, s.clipboardHistoryLimit)
                    when (s.clipboardAutoDeleteHours) {
                        1 -> binding.rgClipAutoDelete.check(R.id.rbClip1h)
                        24 -> binding.rgClipAutoDelete.check(R.id.rbClip24h)
                        168 -> binding.rgClipAutoDelete.check(R.id.rbClip7d)
                        else -> binding.rgClipAutoDelete.check(R.id.rbClipNever)
                    }

                    isBindingSettings = false
                }
            }
        }
    }
}
