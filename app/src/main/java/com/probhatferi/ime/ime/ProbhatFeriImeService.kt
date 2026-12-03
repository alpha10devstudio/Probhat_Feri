package com.probhatferi.ime.ime

import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.probhatferi.ime.data.KeyboardLanguage
import com.probhatferi.ime.data.KeyboardSettings
import com.probhatferi.ime.data.KeyboardThemeMode
import com.probhatferi.ime.databinding.KeyboardRootBinding
import com.probhatferi.ime.keyboard.ProbhatKeyboardView
import com.probhatferi.ime.layout.Bijoy52Mapping
import com.probhatferi.ime.settings.SettingsRepository
import com.probhatferi.ime.typing.InputConnectionHelper
import com.probhatferi.ime.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ProbhatFeriImeService : InputMethodService(), ProbhatKeyboardView.Listener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var settingsRepository: SettingsRepository
    private val inputHelper = InputConnectionHelper()

    private var binding: KeyboardRootBinding? = null
    private var currentSettings: KeyboardSettings = KeyboardSettings()
    private var editorProfile: InputConnectionHelper.EditorProfile = InputConnectionHelper.EditorProfile()

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                binding?.probhatKeyboardView?.updateSettings(settings, isSystemDarkMode())
            }
        }
    }

    override fun onCreateInputView(): View {
        val rootBinding = KeyboardRootBinding.inflate(layoutInflater)
        binding = rootBinding
        rootBinding.probhatKeyboardView.setListener(this)
        rootBinding.probhatKeyboardView.updateSettings(currentSettings, isSystemDarkMode())
        return rootBinding.root
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        editorProfile = inputHelper.inspectEditor(attribute)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        editorProfile = inputHelper.inspectEditor(info)
        val kbView = binding?.probhatKeyboardView ?: return
        kbView.updateSettings(currentSettings, isSystemDarkMode())
        if (editorProfile.isPassword || editorProfile.isEmailOrUrl) {
            kbView.setLanguage(KeyboardLanguage.ENGLISH)
        }
    }

    override fun onFinishInput() {
        super.onFinishInput()
        binding?.probhatKeyboardView?.dismissPopups()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        binding?.probhatKeyboardView?.dismissPopups()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart,
            oldSelEnd,
            newSelStart,
            newSelEnd,
            candidatesStart,
            candidatesEnd
        )
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        if (keyCode == KeyEvent.KEYCODE_CAPS_LOCK) {
            binding?.probhatKeyboardView?.setCapsLockActive(event.isCapsLockOn)
            return super.onKeyDown(keyCode, event)
        }

        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_SPACE) {
            val kb = binding?.probhatKeyboardView
            val next = if (kb?.getLanguage() == KeyboardLanguage.BENGALI) {
                KeyboardLanguage.ENGLISH
            } else {
                KeyboardLanguage.BENGALI
            }
            kb?.setLanguage(next)
            return true
        }

        if (!event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
            val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
            if (lang == KeyboardLanguage.BENGALI) {
                if (keyCode == KeyEvent.KEYCODE_DEL) {
                    inputHelper.backspace(currentInputConnection, KeyboardLanguage.BENGALI)
                    return true
                }
                val mapped = mapPhysicalKeyToBangla(keyCode, event.isShiftPressed)
                if (mapped != null) {
                    inputHelper.commitBengaliText(currentInputConnection, mapped)
                    return true
                }
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        binding?.probhatKeyboardView?.dismissPopups()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onCommitText(text: String) {
        val kbView = binding?.probhatKeyboardView
        val lang = kbView?.getLanguage() ?: currentSettings.defaultLanguage
        if (lang == KeyboardLanguage.BENGALI && kbView?.isSymbolMode() != true) {
            inputHelper.commitBengaliText(currentInputConnection, text)
        } else {
            inputHelper.commitText(currentInputConnection, text)
        }
    }

    override fun onCommitPair(open: String, close: String) {
        inputHelper.commitPair(
            ic = currentInputConnection,
            open = open,
            close = close,
            isSensitiveField = editorProfile.isPassword || editorProfile.isNumberOrPhone
        )
    }

    override fun onBackspace() {
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: KeyboardLanguage.BENGALI
        inputHelper.backspace(currentInputConnection, lang)
    }

    override fun onEnter() {
        inputHelper.sendEnterOrAction(currentInputConnection, editorProfile)
    }

    override fun onLanguageChanged(language: KeyboardLanguage) {
        // Language state is reflected in ProbhatKeyboardView; Phase 2 will add optional persistence
    }

    override fun onThemeToggleRequested(newMode: KeyboardThemeMode) {
        serviceScope.launch {
            settingsRepository.setThemeMode(newMode)
        }
    }

    override fun onOpenSettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun isSystemDarkMode(): Boolean {
        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun mapPhysicalKeyToBangla(keyCode: Int, shifted: Boolean): String? {
        if (!shifted && keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            val idx = if (keyCode == KeyEvent.KEYCODE_0) 9 else keyCode - KeyEvent.KEYCODE_1
            return Bijoy52Mapping.BENGALI_DIGITS.getOrNull(idx)
        }
        val codeName = when (keyCode) {
            KeyEvent.KEYCODE_Q -> "KeyQ"
            KeyEvent.KEYCODE_W -> "KeyW"
            KeyEvent.KEYCODE_E -> "KeyE"
            KeyEvent.KEYCODE_R -> "KeyR"
            KeyEvent.KEYCODE_T -> "KeyT"
            KeyEvent.KEYCODE_Y -> "KeyY"
            KeyEvent.KEYCODE_U -> "KeyU"
            KeyEvent.KEYCODE_I -> "KeyI"
            KeyEvent.KEYCODE_O -> "KeyO"
            KeyEvent.KEYCODE_P -> "KeyP"
            KeyEvent.KEYCODE_A -> "KeyA"
            KeyEvent.KEYCODE_S -> "KeyS"
            KeyEvent.KEYCODE_D -> "KeyD"
            KeyEvent.KEYCODE_F -> "KeyF"
            KeyEvent.KEYCODE_G -> "KeyG"
            KeyEvent.KEYCODE_H -> "KeyH"
            KeyEvent.KEYCODE_J -> "KeyJ"
            KeyEvent.KEYCODE_K -> "KeyK"
            KeyEvent.KEYCODE_L -> "KeyL"
            KeyEvent.KEYCODE_Z -> "KeyZ"
            KeyEvent.KEYCODE_X -> "KeyX"
            KeyEvent.KEYCODE_C -> "KeyC"
            KeyEvent.KEYCODE_V -> "KeyV"
            KeyEvent.KEYCODE_B -> "KeyB"
            KeyEvent.KEYCODE_N -> "KeyN"
            KeyEvent.KEYCODE_M -> "KeyM"
            else -> null
        } ?: return null

        val mapping = Bijoy52Mapping.KEYS[codeName] ?: return null
        return if (shifted) mapping.shift else mapping.base
    }
}
