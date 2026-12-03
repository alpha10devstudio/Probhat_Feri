package com.alpha10.probhatferi.ime

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.clipboard.ClipboardRepository
import com.alpha10.probhatferi.data.ClipboardEntry
import com.alpha10.probhatferi.data.EditingAction
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.data.SymbolCategory
import com.alpha10.probhatferi.databinding.KeyboardRootBinding
import com.alpha10.probhatferi.keyboard.ProbhatKeyboardView
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import com.alpha10.probhatferi.settings.SettingsRepository
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.WordSuggestionEngine
import com.alpha10.probhatferi.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ProbhatFeriImeService : InputMethodService(), ProbhatKeyboardView.Listener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var clipboardRepository: ClipboardRepository
    private val inputHelper = InputConnectionHelper()

    private var binding: KeyboardRootBinding? = null
    private var currentSettings: KeyboardSettings = KeyboardSettings()
    private var editorProfile: InputConnectionHelper.EditorProfile = InputConnectionHelper.EditorProfile()
    private var latestClipboardItems: List<ClipboardEntry> = emptyList()

    private var clipboardManager: ClipboardManager? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureClipboardChange()
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningVoice = false

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        clipboardRepository = ClipboardRepository(applicationContext)

        clipboardManager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)

        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                binding?.probhatKeyboardView?.updateSettings(settings, isSystemDarkMode())
                refreshSuggestions()
            }
        }

        serviceScope.launch {
            clipboardRepository.entriesFlow.collectLatest { entries ->
                latestClipboardItems = entries
                binding?.probhatKeyboardView?.setClipboardEntries(entries)
            }
        }
    }

    override fun onCreateInputView(): View {
        val rootBinding = KeyboardRootBinding.inflate(layoutInflater)
        binding = rootBinding
        rootBinding.probhatKeyboardView.setListener(this)
        rootBinding.probhatKeyboardView.updateSettings(currentSettings, isSystemDarkMode())
        rootBinding.probhatKeyboardView.setClipboardEntries(latestClipboardItems)
        rootBinding.probhatKeyboardView.setSensitiveField(editorProfile.isPassword)
        refreshSuggestions()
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
        kbView.setSensitiveField(editorProfile.isPassword)
        if (editorProfile.isPassword || editorProfile.isEmailOrUrl) {
            kbView.setLanguage(KeyboardLanguage.ENGLISH)
        }
        serviceScope.launch {
            clipboardRepository.pruneExpiredNow(currentSettings.clipboardAutoDeleteHours)
        }
        refreshSuggestions()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        stopVoiceRecognition(clearStatus = true)
        binding?.probhatKeyboardView?.dismissPopups()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        stopVoiceRecognition(clearStatus = true)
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
        refreshSuggestions()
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
            refreshSuggestions()
            return true
        }

        if (!event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
            val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
            if (lang == KeyboardLanguage.BENGALI) {
                if (keyCode == KeyEvent.KEYCODE_DEL) {
                    inputHelper.backspace(currentInputConnection, KeyboardLanguage.BENGALI, currentSettings)
                    refreshSuggestions()
                    return true
                }
                val mapped = mapPhysicalKeyToBangla(keyCode, event.isShiftPressed)
                if (mapped != null) {
                    inputHelper.commitBengaliText(currentInputConnection, mapped)
                    refreshSuggestions()
                    return true
                }
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        destroySpeechRecognizer()
        binding?.probhatKeyboardView?.dismissPopups()
        serviceScope.cancel()
        super.onDestroy()
    }

    // ========== ProbhatKeyboardView.Listener ==========

    override fun onCommitText(text: String) {
        val kbView = binding?.probhatKeyboardView
        val lang = kbView?.getLanguage() ?: currentSettings.defaultLanguage
        if (lang == KeyboardLanguage.BENGALI && kbView?.isSymbolMode() != true) {
            inputHelper.commitBengaliText(currentInputConnection, text)
        } else {
            inputHelper.commitText(currentInputConnection, text)
        }
        refreshSuggestions()
    }

    override fun onCommitSymbol(symbol: String) {
        inputHelper.commitSymbolWithPairing(
            ic = currentInputConnection,
            symbol = symbol,
            settings = currentSettings,
            profile = editorProfile
        )
        serviceScope.launch {
            settingsRepository.recordRecentSymbol(
                ExtraSymbolItem(symbol, symbol),
                currentSettings.recentSymbolsLimit
            )
        }
        refreshSuggestions()
    }

    override fun onCommitPair(open: String, close: String) {
        inputHelper.commitPair(
            ic = currentInputConnection,
            open = open,
            close = close,
            isSensitiveField = editorProfile.isSensitive
        )
        refreshSuggestions()
    }

    override fun onBackspace() {
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: KeyboardLanguage.BENGALI
        inputHelper.backspace(currentInputConnection, lang, currentSettings)
        refreshSuggestions()
    }

    override fun onEnter() {
        inputHelper.sendEnterOrAction(currentInputConnection, editorProfile)
        refreshSuggestions()
    }

    override fun onLanguageChanged(language: KeyboardLanguage) {
        refreshSuggestions()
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

    override fun onToggleVoiceTyping() {
        if (isListeningVoice) {
            stopVoiceRecognition(clearStatus = true)
            return
        }
        startVoiceRecognition()
    }

    override fun onCancelVoiceTyping() {
        stopVoiceRecognition(clearStatus = true)
    }

    override fun onSuggestionSelected(word: String) {
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
        inputHelper.applySuggestion(currentInputConnection, lang, word)
        refreshSuggestions()
    }

    override fun onSymbolCategorySelected(category: SymbolCategory) {
        if (currentSettings.rememberLastSymbolCategory) {
            serviceScope.launch {
                settingsRepository.setLastSymbolCategory(category)
            }
        }
    }

    override fun onExtraSymbolSelected(item: ExtraSymbolItem) {
        inputHelper.commitText(currentInputConnection, item.output)
        serviceScope.launch {
            settingsRepository.recordRecentSymbol(item, currentSettings.recentSymbolsLimit)
        }
        refreshSuggestions()
    }

    override fun onEmojiSelected(emoji: String) {
        inputHelper.commitText(currentInputConnection, emoji)
        serviceScope.launch {
            settingsRepository.recordRecentEmoji(emoji)
        }
        refreshSuggestions()
    }

    override fun onEditingAction(action: EditingAction) {
        val fallbackPaste = if (editorProfile.isPassword) null else latestClipboardItems.firstOrNull()?.text
        inputHelper.performEditingAction(currentInputConnection, action, fallbackPaste)
        if ((action == EditingAction.COPY || action == EditingAction.CUT) && !editorProfile.isPassword) {
            captureClipboardChange()
        }
        refreshSuggestions()
    }

    override fun onPasteClipboardItem(entry: ClipboardEntry) {
        if (editorProfile.isPassword) return
        inputHelper.commitText(currentInputConnection, entry.text)
        refreshSuggestions()
    }

    override fun onTogglePinClipboardItem(entry: ClipboardEntry) {
        serviceScope.launch {
            clipboardRepository.togglePin(entry.id)
        }
    }

    override fun onDeleteClipboardItem(entry: ClipboardEntry) {
        serviceScope.launch {
            clipboardRepository.deleteItem(entry.id)
        }
    }

    override fun onClearUnpinnedClipboard() {
        serviceScope.launch {
            clipboardRepository.clearUnpinned()
        }
    }

    // ========== INTERNAL HELPERS ==========

    private fun refreshSuggestions() {
        val kbView = binding?.probhatKeyboardView ?: return
        if (editorProfile.isPassword) {
            kbView.setSuggestions(emptyList())
            return
        }
        val lang = kbView.getLanguage()
        val before = runCatching { currentInputConnection?.getTextBeforeCursor(32, 0) }.getOrNull()
        val items = WordSuggestionEngine.suggest(before, lang, limit = 3)
        kbView.setSuggestions(items)
    }

    private fun captureClipboardChange() {
        if (editorProfile.isPassword) return
        val clipText = runCatching {
            clipboardManager?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(this)
                ?.toString()
        }.getOrNull()

        if (!clipText.isNullOrBlank()) {
            serviceScope.launch {
                clipboardRepository.addClip(
                    text = clipText,
                    maxLimit = currentSettings.clipboardHistoryLimit,
                    autoDeleteHours = currentSettings.clipboardAutoDeleteHours
                )
            }
        }
    }

    private fun startVoiceRecognition() {
        val hasPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) {
            binding?.probhatKeyboardView?.setVoiceState(
                listening = false,
                statusMessage = getString(R.string.msg_mic_permission_needed)
            )
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(MainActivity.EXTRA_REQUEST_MIC_PERMISSION, true)
            }
            startActivity(intent)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            binding?.probhatKeyboardView?.setVoiceState(
                listening = false,
                statusMessage = getString(R.string.msg_mic_unavailable)
            )
            return
        }

        val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    isListeningVoice = false
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            getString(R.string.msg_mic_permission_needed)
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কোনো কথা শনাক্ত হয়নি"
                        else -> "ভয়েস সার্ভিসে ত্রুটি ($error)"
                    }
                    binding?.probhatKeyboardView?.setVoiceState(listening = false, statusMessage = msg)
                }

                override fun onResults(results: Bundle?) {
                    isListeningVoice = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.trim()
                    if (!spoken.isNullOrEmpty()) {
                        inputHelper.commitText(currentInputConnection, "$spoken ")
                        refreshSuggestions()
                    }
                    binding?.probhatKeyboardView?.setVoiceState(listening = false, statusMessage = null)
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            speechRecognizer = it
        }

        val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
        val localeTag = if (lang == KeyboardLanguage.BENGALI) "bn-BD" else "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        isListeningVoice = true
        binding?.probhatKeyboardView?.setVoiceState(listening = true, statusMessage = null)
        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            isListeningVoice = false
            binding?.probhatKeyboardView?.setVoiceState(
                listening = false,
                statusMessage = getString(R.string.msg_mic_unavailable)
            )
        }
    }

    private fun stopVoiceRecognition(clearStatus: Boolean) {
        if (isListeningVoice) {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
        }
        isListeningVoice = false
        if (clearStatus) {
            binding?.probhatKeyboardView?.setVoiceState(listening = false, statusMessage = null)
        }
    }

    private fun destroySpeechRecognizer() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun isSystemDarkMode(): Boolean {
        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun mapPhysicalKeyToBangla(keyCode: Int, shifted: Boolean): String? {
        if (!shifted && keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            val idx = if (keyCode == KeyEvent.KEYCODE_0) 9 else keyCode - KeyEvent.KEYCODE_1
            return ProbhatBanglaLayout.BENGALI_DIGITS.getOrNull(idx)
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

        val mapping = ProbhatBanglaLayout.KEYS[codeName] ?: return null
        return if (shifted) mapping.shift else mapping.base
    }
}
