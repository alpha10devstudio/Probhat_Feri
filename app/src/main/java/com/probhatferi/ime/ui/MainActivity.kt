package com.probhatferi.ime.ui

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.probhatferi.ime.R
import com.probhatferi.ime.data.KeyboardThemeMode
import com.probhatferi.ime.databinding.ActivityMainBinding
import com.probhatferi.ime.ime.ProbhatFeriImeService
import com.probhatferi.ime.settings.SettingsRepository
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var settingsRepository: SettingsRepository
    private var isBindingSettings = false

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

        setupQuickSettingsListeners()
        observeSettings()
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

    private fun setupQuickSettingsListeners() {
        binding.rgTheme.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.rbThemeLight -> KeyboardThemeMode.LIGHT
                R.id.rbThemeSystem -> KeyboardThemeMode.SYSTEM
                else -> KeyboardThemeMode.DARK
            }
            lifecycleScope.launch {
                settingsRepository.setThemeMode(mode)
            }
        }

        binding.switchLongPress.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                settingsRepository.setLongPressEnabled(isChecked)
            }
        }

        binding.sliderLongPressDelay.addOnChangeListener { _, value, fromUser ->
            val ms = value.toInt()
            binding.tvLongPressDelay.text = getString(R.string.setting_long_press_delay, ms)
            if (fromUser && !isBindingSettings) {
                lifecycleScope.launch {
                    settingsRepository.setLongPressDelayMs(ms)
                }
            }
        }

        binding.switchNumberRow.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                settingsRepository.setNumberRowEnabled(isChecked)
            }
        }

        binding.switchHaptic.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                settingsRepository.setHapticFeedbackEnabled(isChecked)
            }
        }
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepository.settingsFlow.collectLatest { settings ->
                    isBindingSettings = true
                    when (settings.themeMode) {
                        KeyboardThemeMode.DARK -> binding.rgTheme.check(R.id.rbThemeDark)
                        KeyboardThemeMode.LIGHT -> binding.rgTheme.check(R.id.rbThemeLight)
                        KeyboardThemeMode.SYSTEM -> binding.rgTheme.check(R.id.rbThemeSystem)
                    }
                    binding.switchLongPress.isChecked = settings.longPressEnabled
                    binding.sliderLongPressDelay.value = settings.longPressDelayMs.toFloat()
                    binding.tvLongPressDelay.text = getString(
                        R.string.setting_long_press_delay,
                        settings.longPressDelayMs
                    )
                    binding.switchNumberRow.isChecked = settings.numberRowEnabled
                    binding.switchHaptic.isChecked = settings.hapticFeedbackEnabled
                    isBindingSettings = false
                }
            }
        }
    }
}
