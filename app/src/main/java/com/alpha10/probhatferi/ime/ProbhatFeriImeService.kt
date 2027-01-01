package com.alpha10.probhatferi.ime

import android.Manifest
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.clipboard.ClipboardPayloadStore
import com.alpha10.probhatferi.clipboard.ClipboardRepository
import com.alpha10.probhatferi.data.ClipboardEntry
import com.alpha10.probhatferi.data.EditingAction
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.data.SmartEnterAction
import com.alpha10.probhatferi.data.ThemePresetCatalog
import com.alpha10.probhatferi.data.VoiceLanguageMode
import com.alpha10.probhatferi.databinding.KeyboardRootBinding
import com.alpha10.probhatferi.keyboard.ProbhatKeyboardView
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.LayoutManager
import com.alpha10.probhatferi.layout.shadhin.ShadhinBanglaRepository
import com.alpha10.probhatferi.settings.SettingsRepository
import com.alpha10.probhatferi.typing.DictionaryRepository
import com.alpha10.probhatferi.typing.InputConnectionHelper
import com.alpha10.probhatferi.typing.PersonalizedSuggestionRepository
import com.alpha10.probhatferi.typing.SmartCalculatorEngine
import com.alpha10.probhatferi.typing.VoiceSessionGuard
import com.alpha10.probhatferi.typing.WordSuggestionEngine
import com.alpha10.probhatferi.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class ProbhatFeriImeService : InputMethodService(), ProbhatKeyboardView.Listener {

    private data class AutoCorrectionUndo(
        val originalWord: String,
        val correctedWord: String,
        val trailingBoundary: String
    )

    private data class SuggestionFingerprint(
        val language: KeyboardLanguage,
        val banglaLayoutId: BanglaLayoutId,
        val activeCustomLayoutId: String?,
        val beforeText: String,
        val personalizedEnabled: Boolean,
        val autoCorrectEnabled: Boolean,
        val allowPersonalized: Boolean,
        val allowAutoCorrect: Boolean,
        val isSensitive: Boolean
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val voiceHandler = Handler(Looper.getMainLooper())
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var clipboardRepository: ClipboardRepository
    private lateinit var dictionaryRepository: DictionaryRepository
    private lateinit var personalizedRepository: PersonalizedSuggestionRepository
    private lateinit var shortcutManager: ShortcutManager
    private val inputHelper = InputConnectionHelper()

    private var binding: KeyboardRootBinding? = null
    private var currentSettings: KeyboardSettings = KeyboardSettings()
    private var activeLanguage: KeyboardLanguage = KeyboardLanguage.BENGALI
    private var hasInitializedDefaultLanguage = false
    private var editorProfile: InputConnectionHelper.EditorProfile = InputConnectionHelper.EditorProfile()
    private var latestClipboardItems: List<ClipboardEntry> = emptyList()
    private var lastAutoCorrection: AutoCorrectionUndo? = null
    private var suppressedAutoCorrectWord: String? = null
    private var lastSuggestionFingerprint: SuggestionFingerprint? = null
    private var activePasteJob: Job? = null

    private var clipboardManager: ClipboardManager? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureClipboardChange()
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isUsingOnDeviceRecognizer = false
    private var allowOnDevicePreference = true
    private val voiceSessionGuard = VoiceSessionGuard()
    private var isRecognizerBusy = false
    private var hasPartialComposing = false
    private var hasCommittedUtterance = false
    private var consecutiveServiceErrors = 0
    private var pendingVoiceRestartRunnable: Runnable? = null
    private val suggestionExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ProbhatSuggestWorker").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }
    private val suggestionGeneration = AtomicInteger(0)
    private var pendingSuggestionRunnable: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        clipboardRepository = ClipboardRepository(applicationContext)
        personalizedRepository = PersonalizedSuggestionRepository.getInstance(applicationContext)
        LayoutManager.ensureLoaded(applicationContext)
        shortcutManager = ShortcutManager(applicationContext) {
            toggleLanguageFromShortcut()
        }
        shortcutManager.startListening()
        dictionaryRepository = DictionaryRepository.fromAndroidContext(applicationContext) {
            voiceHandler.post {
                lastSuggestionFingerprint = null
                scheduleRefreshSuggestions()
            }
        }
        WordSuggestionEngine.attachRepositories(dictionaryRepository, personalizedRepository.store)

        clipboardManager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)

        serviceScope.launch {
            settingsRepository.ensureDefaultThemesSeeded()
        }

        serviceScope.launch(Dispatchers.IO) {
            personalizedRepository.ensureLoaded()
        }

        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                val voiceDisabledNow = currentSettings.voiceTypingEnabled && !settings.voiceTypingEnabled
                val autoDeleteChanged = currentSettings.clipboardAutoDeleteHours != settings.clipboardAutoDeleteHours
                val defaultLangChanged = !hasInitializedDefaultLanguage ||
                    currentSettings.defaultLanguage != settings.defaultLanguage
                currentSettings = settings
                if (defaultLangChanged) {
                    hasInitializedDefaultLanguage = true
                    activeLanguage = settings.defaultLanguage
                }
                dictionaryRepository.preloadBaseAsync(settings.autoCorrectEnabled)
                binding?.probhatKeyboardView?.let { kbView ->
                    kbView.updateSettings(settings, isSystemDarkMode())
                    syncSmartEnterState(kbView)
                }
                if (voiceDisabledNow && voiceSessionGuard.isSessionActive) {
                    stopVoiceSession(clearStatus = true)
                }
                if (autoDeleteChanged && settings.clipboardAutoDeleteHours > 0) {
                    clipboardRepository.pruneExpiredNow(settings.clipboardAutoDeleteHours)
                }
                lastSuggestionFingerprint = null
                scheduleRefreshSuggestions()
            }
        }

        serviceScope.launch {
            personalizedRepository.entriesFlow.collectLatest {
                lastSuggestionFingerprint = null
                scheduleRefreshSuggestions()
            }
        }

        serviceScope.launch {
            clipboardRepository.entriesFlow.collectLatest { entries ->
                latestClipboardItems = entries
                binding?.probhatKeyboardView?.setClipboardEntries(entries)
            }
        }

        serviceScope.launch {
            ShadhinBanglaRepository.layoutsFlow.collectLatest {
                if (currentSettings.banglaLayoutId == BanglaLayoutId.CUSTOM) {
                    binding?.probhatKeyboardView?.refreshCustomLayout()
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        val rootBinding = KeyboardRootBinding.inflate(layoutInflater)
        binding = rootBinding
        rootBinding.probhatKeyboardView.setListener(this)
        rootBinding.probhatKeyboardView.updateSettings(currentSettings, isSystemDarkMode())
        rootBinding.probhatKeyboardView.setLanguage(activeLanguage)
        rootBinding.probhatKeyboardView.setClipboardEntries(latestClipboardItems)
        rootBinding.probhatKeyboardView.setSensitiveField(editorProfile.isPassword || editorProfile.isOtpPinOrCard)
        syncSmartEnterState(rootBinding.probhatKeyboardView)
        scheduleRefreshSuggestions()
        return rootBinding.root
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        shortcutManager.resetTransientKeyState()
        if (!restarting) {
            inputHelper.resetSessionState()
            lastAutoCorrection = null
            suppressedAutoCorrectWord = null
        }
        lastSuggestionFingerprint = null
        editorProfile = inputHelper.inspectEditor(attribute)
        syncSmartEnterState(binding?.probhatKeyboardView)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        shortcutManager.loadUserPreferences()
        shortcutManager.resetTransientKeyState()
        editorProfile = inputHelper.inspectEditor(info)
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        lastSuggestionFingerprint = null
        val kbView = binding?.probhatKeyboardView ?: return
        kbView.resetEnterHoldState()
        if (!restarting) {
            kbView.resetToMainPanel(forceRender = false)
        }
        kbView.updateSettings(currentSettings, isSystemDarkMode())
        kbView.setSensitiveField(editorProfile.isPassword || editorProfile.isOtpPinOrCard)
        syncSmartEnterState(kbView)
        runCatching {
            android.util.Log.d(
                InputConnectionHelper.TAG_SMART_ENTER,
                "onStartInputView pkg=${info?.packageName} " +
                    "imeOptions=0x${(info?.imeOptions ?: 0).toString(16)} " +
                    "inputType=0x${(info?.inputType ?: 0).toString(16)} " +
                    "smartEnter=${effectiveSmartEnterAction()} " +
                    "longPressSendActionId=${effectiveLongPressSendActionId()}"
            )
        }
        if (editorProfile.isPassword || editorProfile.isEmailOrUrl) {
            activeLanguage = KeyboardLanguage.ENGLISH
            kbView.setLanguage(KeyboardLanguage.ENGLISH)
        } else {
            kbView.setLanguage(activeLanguage)
        }
        if (restarting && kbView.isNumericMode()) {
            syncNumericDisplayFromEditor()
        }
        serviceScope.launch {
            clipboardRepository.pruneExpiredNow(currentSettings.clipboardAutoDeleteHours)
        }
        refreshSuggestionsIfImmediate()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopVoiceSession(clearStatus = true)
        binding?.probhatKeyboardView?.resetToMainPanel(forceRender = false)
    }

    override fun onFinishInput() {
        super.onFinishInput()
        shortcutManager.resetTransientKeyState()
        cancelPendingSuggestionRefresh()
        inputHelper.resetSessionState()
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        lastSuggestionFingerprint = null
        stopVoiceSession(clearStatus = true)
        binding?.probhatKeyboardView?.resetToMainPanel(forceRender = false)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        shortcutManager.resetTransientKeyState()
        stopVoiceSession(clearStatus = true)
        binding?.probhatKeyboardView?.resetToMainPanel(forceRender = false)
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        binding?.probhatKeyboardView?.onHostConfigurationChanged(isSystemDarkMode())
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
        inputHelper.notifyExternalSelectionChanged(newSelStart, newSelEnd)
        syncNumericDisplayFromEditor()
        scheduleRefreshSuggestions()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        if (currentSettings.volumeCursorControlEnabled &&
            isInputViewShown &&
            currentInputConnection != null &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            val delta = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 1 else -1
            inputHelper.moveCursorByCharacter(currentInputConnection, delta)
            scheduleRefreshSuggestions()
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_CAPS_LOCK) {
            binding?.probhatKeyboardView?.setCapsLockActive(event.isCapsLockOn)
            return super.onKeyDown(keyCode, event)
        }

        when (shortcutManager.handlePhysicalKeyDown(keyCode, event)) {
            ShortcutManager.KeyHandleOutcome.TRIGGERED_TOGGLE,
            ShortcutManager.KeyHandleOutcome.CONSUMED_REPEAT -> return true
            ShortcutManager.KeyHandleOutcome.NOT_HANDLED -> Unit
        }

        if (!event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
            if (event.isPrintingKey ||
                keyCode == KeyEvent.KEYCODE_DEL ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_SPACE
            ) {
                stopVoiceIfActive()
            }
            val lang = binding?.probhatKeyboardView?.getLanguage() ?: activeLanguage
            if (lang == KeyboardLanguage.BENGALI) {
                if (keyCode == KeyEvent.KEYCODE_DEL) {
                    inputHelper.backspace(currentInputConnection, KeyboardLanguage.BENGALI, currentSettings)
                    syncNumericDisplayFromEditor()
                    scheduleRefreshSuggestions()
                    return true
                }
                val mapped = mapPhysicalKeyToBangla(keyCode, event.isShiftPressed)
                if (mapped != null) {
                    inputHelper.commitBengaliText(currentInputConnection, mapped, currentSettings, editorProfile)
                    syncNumericDisplayFromEditor()
                    scheduleRefreshSuggestions()
                    return true
                }
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (currentSettings.volumeCursorControlEnabled &&
            isInputViewShown &&
            currentInputConnection != null &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            return true
        }
        if (shortcutManager.handlePhysicalKeyUp(keyCode, event)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onDestroy() {
        shortcutManager.stopListening()
        shortcutManager.resetTransientKeyState()
        cancelPendingSuggestionRefresh()
        activePasteJob?.cancel()
        activePasteJob = null
        runCatching { suggestionExecutor.shutdownNow() }
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        stopVoiceSession(clearStatus = false)
        destroySpeechRecognizer()
        binding?.probhatKeyboardView?.dismissPopups()
        binding = null
        serviceScope.cancel()
        super.onDestroy()
    }

    // ========== ProbhatKeyboardView.Listener ==========

    override fun onCommitText(text: String) {
        stopVoiceIfActive()
        val kbView = binding?.probhatKeyboardView
        val lang = kbView?.getLanguage() ?: currentSettings.defaultLanguage
        val isBoundary = text == " " || text in InputConnectionHelper.PUNCTUATION_ATTACH_SET
        if (isBoundary) {
            handleWordBoundaryBeforeCommit(lang, text)
        } else {
            lastAutoCorrection = null
            suppressedAutoCorrectWord = null
        }

        if (lang == KeyboardLanguage.BENGALI && kbView?.isSymbolMode() != true) {
            inputHelper.commitBengaliText(currentInputConnection, text, currentSettings, editorProfile)
        } else {
            inputHelper.commitSmartPunctuation(currentInputConnection, text, currentSettings, editorProfile)
        }
        scheduleRefreshSuggestions()
    }

    override fun onCommitSymbol(symbol: String) {
        stopVoiceIfActive()
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
        if (symbol == " " || symbol in InputConnectionHelper.PUNCTUATION_ATTACH_SET) {
            handleWordBoundaryBeforeCommit(lang, symbol)
        } else {
            lastAutoCorrection = null
            suppressedAutoCorrectWord = null
        }

        inputHelper.commitSymbolWithPairing(
            ic = currentInputConnection,
            symbol = symbol,
            settings = currentSettings,
            profile = editorProfile
        )
        if (!editorProfile.isPassword) {
            serviceScope.launch(Dispatchers.IO) {
                settingsRepository.recordRecentSymbol(
                    ExtraSymbolItem(symbol, symbol),
                    currentSettings.recentSymbolsLimit
                )
            }
        }
        scheduleRefreshSuggestions()
    }

    override fun onCommitPair(open: String, close: String) {
        stopVoiceIfActive()
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        inputHelper.commitPair(
            ic = currentInputConnection,
            open = open,
            close = close,
            isSensitiveField = editorProfile.isSensitive
        )
        scheduleRefreshSuggestions()
    }

    override fun onBackspace() {
        stopVoiceIfActive()
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: KeyboardLanguage.BENGALI
        val pendingUndo = lastAutoCorrection
        if (pendingUndo != null && tryRevertAutoCorrectionOnBackspace(pendingUndo)) {
            scheduleRefreshSuggestions()
            return
        }
        lastAutoCorrection = null
        inputHelper.backspace(currentInputConnection, lang, currentSettings)
        scheduleRefreshSuggestions()
    }

    override fun onEnter() {
        stopVoiceIfActive()
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
        val resolution = editorProfile.resolveSmartEnter(
            smartEnterEnabled = currentSettings.smartEnterEnabled,
            longPressSendEnabled = currentSettings.smartEnterLongPressSendEnabled
        )
        handleWordBoundaryBeforeCommit(
            language = lang,
            boundaryText = if (resolution.executesEditorAction) "" else "\n"
        )
        inputHelper.sendEnterOrAction(
            ic = currentInputConnection,
            profile = editorProfile,
            smartEnterEnabled = currentSettings.smartEnterEnabled,
            longPressSendEnabled = currentSettings.smartEnterLongPressSendEnabled
        )
        syncNumericDisplayFromEditor()
        scheduleRefreshSuggestions()
    }

    override fun onLongPressSend() {
        stopVoiceIfActive()
        if (effectiveLongPressSendActionId() == null) return
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
        handleWordBoundaryBeforeCommit(
            language = lang,
            boundaryText = ""
        )
        inputHelper.sendLongPressEditorAction(
            ic = currentInputConnection,
            profile = editorProfile,
            smartEnterEnabled = currentSettings.smartEnterEnabled,
            longPressSendEnabled = currentSettings.smartEnterLongPressSendEnabled
        )
        syncNumericDisplayFromEditor()
        scheduleRefreshSuggestions()
    }

    private fun syncSmartEnterState(kbView: ProbhatKeyboardView?) {
        kbView ?: return
        kbView.setSmartEnterAction(effectiveSmartEnterAction())
        kbView.setLongPressSendActionId(effectiveLongPressSendActionId())
    }

    private fun effectiveSmartEnterAction(): SmartEnterAction {
        return editorProfile.resolveSmartEnter(
            smartEnterEnabled = currentSettings.smartEnterEnabled,
            longPressSendEnabled = currentSettings.smartEnterLongPressSendEnabled
        ).action
    }

    private fun effectiveLongPressSendActionId(): Int? {
        return editorProfile.resolveLongPressSendActionId(
            smartEnterEnabled = currentSettings.smartEnterEnabled,
            longPressSendEnabled = currentSettings.smartEnterLongPressSendEnabled
        )
    }

    override fun onShiftSelectionCaseRequested(): Boolean {
        if (!currentSettings.englishSelectionCaseConversionEnabled) return false
        val handled = inputHelper.cycleEnglishSelectionCase(currentInputConnection, editorProfile)
        if (handled) {
            scheduleRefreshSuggestions()
        }
        return handled
    }

    override fun onLanguageChanged(language: KeyboardLanguage) {
        stopVoiceIfActive()
        activeLanguage = language
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        lastSuggestionFingerprint = null
        scheduleRefreshSuggestions()
    }

    override fun onBanglaLayoutChanged(layoutId: BanglaLayoutId, customLayoutId: String?) {
        stopVoiceIfActive()
        val normalizedCustomId = if (layoutId == BanglaLayoutId.CUSTOM) customLayoutId else null
        if (currentSettings.banglaLayoutId == layoutId &&
            currentSettings.activeCustomLayoutId == normalizedCustomId
        ) {
            return
        }
        currentSettings = currentSettings.copy(
            banglaLayoutId = layoutId,
            activeCustomLayoutId = normalizedCustomId
        )
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        lastSuggestionFingerprint = null
        scheduleRefreshSuggestions()
        serviceScope.launch {
            if (layoutId == BanglaLayoutId.CUSTOM && !normalizedCustomId.isNullOrBlank()) {
                settingsRepository.setActiveCustomLayout(normalizedCustomId)
            } else {
                settingsRepository.setBanglaLayoutId(layoutId)
                settingsRepository.setActiveCustomLayout(null)
            }
        }
    }

    private fun toggleLanguageFromShortcut() {
        stopVoiceIfActive()
        val kbView = binding?.probhatKeyboardView
        val currentLang = kbView?.getLanguage() ?: activeLanguage
        val seq = currentSettings.availableLanguageOrder.sequence
        val currentIdx = seq.indexOf(currentLang).coerceAtLeast(0)
        val nextLang = seq[(currentIdx + 1) % seq.size]
        activeLanguage = nextLang
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        lastSuggestionFingerprint = null
        if (kbView != null) {
            kbView.setLanguage(nextLang)
            kbView.playShortcutHapticFeedback()
        }
        scheduleRefreshSuggestions()
    }

    override fun onThemeToggleRequested(newMode: KeyboardThemeMode) {
        serviceScope.launch {
            settingsRepository.setThemeMode(newMode)
        }
    }

    override fun onOpenSettings() {
        stopVoiceIfActive()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    override fun onToggleVoiceTyping() {
        if (!currentSettings.voiceTypingEnabled) {
            binding?.probhatKeyboardView?.setVoiceState(
                listening = false,
                statusMessage = getString(R.string.msg_voice_disabled)
            )
            return
        }
        if (voiceSessionGuard.isSessionActive) {
            stopVoiceSession(clearStatus = true)
            return
        }
        startVoiceSession()
    }

    override fun onCancelVoiceTyping() {
        stopVoiceSession(clearStatus = true)
    }

    override fun onSuggestionSelected(word: String) {
        stopVoiceIfActive()
        val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        val before = runCatching { currentInputConnection?.getTextBeforeCursor(64, 0) }.getOrNull()
        val activePrefix = WordSuggestionEngine.extractActivePrefix(before, lang)
        val prevWord = WordSuggestionEngine.extractPreviousWordBeforeActivePrefix(before, lang, activePrefix)

        val commitWord = if (lang == KeyboardLanguage.BENGALI) {
            LayoutManager.normalizeSuggestionOutput(currentSettings.banglaLayoutId, word)
        } else {
            word
        }
        val applied = inputHelper.applySuggestion(currentInputConnection, lang, commitWord)
        if (applied && currentSettings.personalizedSuggestionsEnabled && editorProfile.allowPersonalizedLearning) {
            personalizedRepository.recordCommittedWordAsync(
                word = commitWord,
                prevWord = prevWord.takeIf { it.isNotEmpty() },
                language = lang
            )
        }
        scheduleRefreshSuggestions()
    }

    override fun onExtraSymbolSelected(item: ExtraSymbolItem) {
        stopVoiceIfActive()
        inputHelper.commitSmartPunctuation(currentInputConnection, item.output, currentSettings, editorProfile)
        if (!editorProfile.isPassword) {
            serviceScope.launch(Dispatchers.IO) {
                settingsRepository.recordRecentSymbol(item, currentSettings.recentSymbolsLimit)
            }
        }
        scheduleRefreshSuggestions()
    }

    override fun onEmojiSelected(emoji: String, baseEmoji: String?) {
        stopVoiceIfActive()
        inputHelper.commitText(currentInputConnection, emoji)
        if (!editorProfile.isPassword) {
            serviceScope.launch(Dispatchers.IO) {
                settingsRepository.recordRecentEmoji(emoji, baseEmoji)
            }
        }
        scheduleRefreshSuggestions()
    }

    override fun onEditingAction(action: EditingAction, selectMode: Boolean) {
        stopVoiceIfActive()
        val clipboardAllowed = !editorProfile.isPassword || currentSettings.clipboardInPasswordFieldsEnabled
        val latestEntry = if (clipboardAllowed) latestClipboardItems.firstOrNull() else null
        val fallbackPaste = if (latestEntry != null && !latestEntry.isExternalPayload) latestEntry.text else null
        val handled = inputHelper.performEditingAction(
            ic = currentInputConnection,
            action = action,
            pasteFallbackText = fallbackPaste,
            settings = currentSettings,
            profile = editorProfile,
            selectMode = selectMode
        )
        if (!handled && action == EditingAction.PASTE && latestEntry != null && latestEntry.isExternalPayload) {
            onPasteClipboardItem(latestEntry)
            return
        }
        if ((action == EditingAction.COPY || action == EditingAction.CUT) && !editorProfile.isPassword) {
            captureClipboardChange()
        }
        scheduleRefreshSuggestions()
    }

    override fun onPasteClipboardItem(entry: ClipboardEntry) {
        stopVoiceIfActive()
        if (editorProfile.isPassword && !currentSettings.clipboardInPasswordFieldsEnabled) return

        val ic = currentInputConnection ?: return
        val profileSnapshot = editorProfile
        val settingsSnapshot = currentSettings

        // Fast inline path for normal short clips
        if (!entry.isExternalPayload && entry.text.length <= ClipboardPayloadStore.PASTE_CHUNK_CHARS) {
            if (profileSnapshot.isPassword) {
                inputHelper.commitText(ic, entry.text)
            } else {
                inputHelper.commitPastedText(ic, entry.text, settingsSnapshot, profileSnapshot)
            }
            scheduleRefreshSuggestions()
            return
        }

        // Data-Plane chunked streaming path for large code blocks (4k–5k+ lines)
        activePasteJob?.cancel()
        activePasteJob = serviceScope.launch {
            val chunks = clipboardRepository.readPayloadChunks(entry)
            if (chunks.isEmpty()) return@launch
            val targetIc = currentInputConnection ?: return@launch
            if (profileSnapshot.isPassword && !currentSettings.clipboardInPasswordFieldsEnabled) return@launch

            var batchStarted = false
            try {
                batchStarted = runCatching { targetIc.beginBatchEdit() }.getOrDefault(false)
                for (idx in chunks.indices) {
                    inputHelper.commitPastedChunk(
                        ic = targetIc,
                        chunk = chunks[idx],
                        isFirstChunk = idx == 0,
                        settings = settingsSnapshot,
                        profile = profileSnapshot
                    )
                }
            } finally {
                if (batchStarted) {
                    runCatching { targetIc.endBatchEdit() }
                }
            }
            scheduleRefreshSuggestions()
        }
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

    override fun onClipboardOpened() {
        serviceScope.launch {
            clipboardRepository.pruneExpiredNow(currentSettings.clipboardAutoDeleteHours)
        }
    }

    override fun onNumericPanelOpened() {
        stopVoiceIfActive()
        syncNumericDisplayFromEditor()
    }

    override fun onNumericKeyInput(text: String) {
        stopVoiceIfActive()
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        val ic = currentInputConnection
        val beforePrev = runCatching {
            ic?.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)?.toString()
        }.getOrNull()
        val committed = inputHelper.commitText(ic, text)
        if (committed) {
            val after = runCatching {
                ic?.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)?.toString()
            }.getOrNull()
            val effectiveBefore = if (after != null && after != beforePrev) {
                after
            } else {
                (beforePrev ?: "") + text
            }
            syncNumericDisplayFromEditor(effectiveBefore)
        } else {
            syncNumericDisplayFromEditor()
        }
        scheduleRefreshSuggestions()
    }

    override fun onNumericBackspace() {
        stopVoiceIfActive()
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        val ic = currentInputConnection
        val selected = runCatching { ic?.getSelectedText(0) }.getOrNull()
        val beforePrev = runCatching {
            ic?.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)?.toString()
        }.getOrNull()
        val deleted = inputHelper.backspaceSingleChar(ic)
        val after = runCatching {
            ic?.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)?.toString()
        }.getOrNull()
        when {
            after != null && (after != beforePrev || !selected.isNullOrEmpty()) -> {
                syncNumericDisplayFromEditor(after)
            }
            deleted && !beforePrev.isNullOrEmpty() -> {
                val cp = Character.codePointBefore(beforePrev, beforePrev.length)
                val fallback = beforePrev.substring(0, beforePrev.length - Character.charCount(cp))
                syncNumericDisplayFromEditor(fallback)
            }
            else -> syncNumericDisplayFromEditor()
        }
        scheduleRefreshSuggestions()
    }

    override fun onReplaceNumericExpressionWithResult(expectedExpression: String, result: String) {
        stopVoiceIfActive()
        lastAutoCorrection = null
        suppressedAutoCorrectWord = null
        val ic = currentInputConnection
        val beforePrev = runCatching {
            ic?.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)?.toString()
        }.getOrNull()
        val replaced = inputHelper.replaceExpressionBeforeCursor(ic, expectedExpression, result)
        if (replaced) {
            val after = runCatching {
                ic?.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)?.toString()
            }.getOrNull()
            val effectiveBefore = if (after != null && after != beforePrev) {
                after
            } else if (beforePrev != null && beforePrev.endsWith(expectedExpression)) {
                beforePrev.dropLast(expectedExpression.length) + result
            } else {
                result
            }
            syncNumericDisplayFromEditor(effectiveBefore)
        } else {
            syncNumericDisplayFromEditor()
        }
        scheduleRefreshSuggestions()
    }

    // ========== INTERNAL HELPERS ==========

    private fun syncNumericDisplayFromEditor(explicitBeforeText: String? = null) {
        val kbView = binding?.probhatKeyboardView ?: return
        if (!kbView.isNumericMode()) return
        val before = explicitBeforeText ?: runCatching {
            currentInputConnection
                ?.getTextBeforeCursor(SmartCalculatorEngine.MAX_EXPRESSION_LENGTH, 0)
                ?.toString()
        }.getOrNull().orEmpty()
        val expr = SmartCalculatorEngine.extractNumericExpressionBeforeCursor(before)
        kbView.syncNumericExpressionFromEditor(expr)
    }

    private fun handleWordBoundaryBeforeCommit(language: KeyboardLanguage, boundaryText: String) {
        val ic = currentInputConnection ?: return
        val before = runCatching { ic.getTextBeforeCursor(64, 0) }.getOrNull()
        val activeWord = WordSuggestionEngine.extractActivePrefix(before, language)
        if (activeWord.isEmpty()) {
            lastAutoCorrection = null
            suppressedAutoCorrectWord = null
            return
        }

        val prevWord = WordSuggestionEngine.extractPreviousWordBeforeActivePrefix(before, language, activeWord)
        val isSuppressed = activeWord == suppressedAutoCorrectWord
        suppressedAutoCorrectWord = null

        val correctedWord = if (!isSuppressed) {
            WordSuggestionEngine.findAutoCorrectionForBoundary(
                word = activeWord,
                language = language,
                personalizedEnabled = currentSettings.personalizedSuggestionsEnabled,
                allowPersonalized = editorProfile.allowPersonalizedLearning,
                autoCorrectEnabled = currentSettings.autoCorrectEnabled,
                allowAutoCorrect = editorProfile.allowAutoCorrect
            )
        } else {
            null
        }

        val committedWord = if (correctedWord != null &&
            correctedWord != activeWord &&
            inputHelper.replaceWordBeforeCursor(ic, activeWord, correctedWord)
        ) {
            lastAutoCorrection = if (boundaryText.isNotEmpty()) {
                AutoCorrectionUndo(
                    originalWord = activeWord,
                    correctedWord = correctedWord,
                    trailingBoundary = boundaryText
                )
            } else {
                null
            }
            correctedWord
        } else {
            lastAutoCorrection = null
            activeWord
        }

        if (currentSettings.personalizedSuggestionsEnabled && editorProfile.allowPersonalizedLearning) {
            personalizedRepository.recordCommittedWordAsync(
                word = committedWord,
                prevWord = prevWord.takeIf { it.isNotEmpty() },
                language = language
            )
        }
    }

    private fun tryRevertAutoCorrectionOnBackspace(undo: AutoCorrectionUndo): Boolean {
        val ic = currentInputConnection ?: return false
        val expectedTail = undo.correctedWord + undo.trailingBoundary
        val reverted = inputHelper.replaceWordBeforeCursor(ic, expectedTail, undo.originalWord)
        if (reverted) {
            suppressedAutoCorrectWord = undo.originalWord
            lastAutoCorrection = null
            return true
        }
        return false
    }

    private fun cancelPendingSuggestionRefresh() {
        pendingSuggestionRunnable?.let { voiceHandler.removeCallbacks(it) }
        pendingSuggestionRunnable = null
        suggestionGeneration.incrementAndGet()
    }

    private fun scheduleRefreshSuggestions() {
        if (pendingSuggestionRunnable != null) return
        val runnable = Runnable {
            pendingSuggestionRunnable = null
            refreshSuggestionsIfImmediate()
        }
        pendingSuggestionRunnable = runnable
        voiceHandler.post(runnable)
    }

    private fun refreshSuggestionsIfImmediate() {
        val kbView = binding?.probhatKeyboardView ?: return
        val isSensitive = editorProfile.isPassword || editorProfile.isOtpPinOrCard
        if (isSensitive) {
            suggestionGeneration.incrementAndGet()
            lastSuggestionFingerprint = null
            kbView.setSuggestions(emptyList())
            return
        }
        val lang = kbView.getLanguage()
        val before = runCatching { currentInputConnection?.getTextBeforeCursor(40, 0) }
            .getOrNull()
            ?.toString()
            .orEmpty()
        val personalizedEnabled = currentSettings.personalizedSuggestionsEnabled
        val autoCorrectEnabled = currentSettings.autoCorrectEnabled
        val allowPersonalized = editorProfile.allowPersonalizedLearning
        val allowAutoCorrect = editorProfile.allowAutoCorrect
        val layoutId = currentSettings.banglaLayoutId
        val customLayoutId = currentSettings.activeCustomLayoutId
        val fingerprint = SuggestionFingerprint(
            language = lang,
            banglaLayoutId = layoutId,
            activeCustomLayoutId = customLayoutId,
            beforeText = before,
            personalizedEnabled = personalizedEnabled,
            autoCorrectEnabled = autoCorrectEnabled,
            allowPersonalized = allowPersonalized,
            allowAutoCorrect = allowAutoCorrect,
            isSensitive = false
        )
        if (fingerprint == lastSuggestionFingerprint) {
            return
        }
        lastSuggestionFingerprint = fingerprint
        val gen = suggestionGeneration.incrementAndGet()
        if (suggestionExecutor.isShutdown) return
        runCatching {
            suggestionExecutor.execute {
                if (suggestionGeneration.get() != gen) return@execute
                val rawItems = WordSuggestionEngine.suggestContextual(
                    textBeforeCursor = before,
                    language = lang,
                    limit = 3,
                    personalizedEnabled = personalizedEnabled,
                    autoCorrectEnabled = autoCorrectEnabled,
                    allowPersonalized = allowPersonalized,
                    allowAutoCorrect = allowAutoCorrect
                )
                val items = if (lang == KeyboardLanguage.BENGALI) {
                    rawItems.map { LayoutManager.normalizeSuggestionOutput(layoutId, it) }
                } else {
                    rawItems
                }
                if (suggestionGeneration.get() != gen) return@execute
                voiceHandler.post {
                    if (suggestionGeneration.get() == gen && binding?.probhatKeyboardView === kbView) {
                        kbView.setSuggestions(items)
                    }
                }
            }
        }
    }

    private fun captureClipboardChange() {
        if (!currentSettings.clipboardEnabled || editorProfile.isPassword) return
        val clip = runCatching { clipboardManager?.primaryClip }.getOrNull() ?: return
        val extras = clip.description?.extras
        val isMarkedSensitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
        } else {
            extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true
        }
        if (isMarkedSensitive) return
        if (clip.itemCount <= 0) return

        val item = runCatching { clip.getItemAt(0) }.getOrNull() ?: return
        val maxLimit = currentSettings.clipboardHistoryLimit
        val autoDeleteHours = currentSettings.clipboardAutoDeleteHours
        val appContext = applicationContext

        // Extract and persist potentially huge payloads strictly off the main thread
        serviceScope.launch(Dispatchers.IO) {
            val clipText = runCatching {
                item.text?.toString()
                    ?: item.coerceToText(appContext)?.toString()
            }.getOrNull()
            if (!clipText.isNullOrBlank()) {
                clipboardRepository.addClip(
                    text = clipText,
                    maxLimit = maxLimit,
                    autoDeleteHours = autoDeleteHours
                )
            }
        }
    }

    // ========== CONTINUOUS VOICE TYPING ENGINE ==========

    private fun resolveVoiceLocaleTag(): String {
        return when (currentSettings.voiceLanguageMode) {
            VoiceLanguageMode.BENGALI -> currentSettings.bengaliVoiceLocale
            VoiceLanguageMode.ENGLISH -> currentSettings.englishVoiceLocale
            VoiceLanguageMode.FOLLOW_KEYBOARD -> {
                val lang = binding?.probhatKeyboardView?.getLanguage() ?: currentSettings.defaultLanguage
                if (lang == KeyboardLanguage.BENGALI) {
                    currentSettings.bengaliVoiceLocale
                } else {
                    currentSettings.englishVoiceLocale
                }
            }
        }
    }

    private fun startVoiceSession() {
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

        if (currentInputConnection == null) {
            binding?.probhatKeyboardView?.setVoiceState(
                listening = false,
                statusMessage = getString(R.string.msg_mic_unavailable)
            )
            return
        }

        cancelPendingVoiceRestart()
        allowOnDevicePreference = true
        consecutiveServiceErrors = 0
        voiceSessionGuard.startSession()
        updateListeningUi(partialText = null)
        beginRecognitionUtterance()
    }

    private fun ensureSpeechRecognizer(): SpeechRecognizer {
        speechRecognizer?.let { return it }

        val shouldTryOnDevice = allowOnDevicePreference &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)

        val recognizer = if (shouldTryOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isUsingOnDeviceRecognizer = true
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } else {
            isUsingOnDeviceRecognizer = false
            SpeechRecognizer.createSpeechRecognizer(this)
        }

        recognizer.setRecognitionListener(createRecognitionListener())
        speechRecognizer = recognizer
        return recognizer
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (!voiceSessionGuard.shouldAcceptCallback()) return
                consecutiveServiceErrors = 0
                updateListeningUi(partialText = null)
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                if (voiceSessionGuard.shouldAcceptCallback()) {
                    binding?.probhatKeyboardView?.updateVoiceRms(rmsdB)
                }
            }
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                // Continuous Listening: never close voice session on end-of-speech.
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!voiceSessionGuard.shouldAcceptCallback() ||
                    hasCommittedUtterance ||
                    !currentSettings.voicePartialResultsEnabled
                ) {
                    return
                }
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!partial.isNullOrEmpty()) {
                    currentInputConnection?.setComposingText(partial, 1)
                    hasPartialComposing = true
                    if (currentSettings.voiceInputFeedbackEnabled) {
                        updateListeningUi(partialText = partial)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                isRecognizerBusy = false
                if (!voiceSessionGuard.shouldAcceptCallback()) return
                consecutiveServiceErrors = 0
                if (!hasCommittedUtterance) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!spoken.isNullOrEmpty()) {
                        hasCommittedUtterance = true
                        inputHelper.commitPastedText(
                            currentInputConnection,
                            "$spoken ",
                            currentSettings,
                            editorProfile
                        )
                        hasPartialComposing = false
                        scheduleRefreshSuggestions()
                    } else if (hasPartialComposing) {
                        currentInputConnection?.finishComposingText()
                        hasPartialComposing = false
                    }
                }

                if (voiceSessionGuard.isSessionActive && currentInputConnection != null && isInputViewShown) {
                    updateListeningUi(partialText = null)
                    scheduleVoiceRestart(delayMs = 150L)
                } else {
                    stopVoiceSession(clearStatus = true)
                }
            }

            override fun onError(error: Int) {
                isRecognizerBusy = false
                if (!voiceSessionGuard.shouldAcceptCallback()) {
                    // Late recognizer error after voice session stopped: preserve text and cursor untouched.
                    return
                }
                if (hasPartialComposing) {
                    if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        currentInputConnection?.setComposingText("", 1)
                    } else {
                        currentInputConnection?.finishComposingText()
                    }
                    hasPartialComposing = false
                }

                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    stopVoiceSession(clearStatus = false)
                    binding?.probhatKeyboardView?.setVoiceState(
                        listening = false,
                        statusMessage = getString(R.string.msg_mic_permission_needed)
                    )
                    return
                }

                // Fallback from on-device recognizer to standard recognizer if offline locale unavailable
                if (isUsingOnDeviceRecognizer && (error == 12 || error == 13)) {
                    allowOnDevicePreference = false
                    destroySpeechRecognizer()
                    scheduleVoiceRestart(delayMs = 150L)
                    return
                }

                // Silence / pause between sentences must keep Continuous Listening active
                if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                ) {
                    if (currentInputConnection != null && isInputViewShown) {
                        updateListeningUi(partialText = null)
                        scheduleVoiceRestart(delayMs = 200L)
                    } else {
                        stopVoiceSession(clearStatus = true)
                    }
                    return
                }

                if (!currentSettings.voiceAutoRetryEnabled) {
                    stopVoiceSession(clearStatus = false)
                    binding?.probhatKeyboardView?.setVoiceState(
                        listening = false,
                        statusMessage = "ভয়েস সার্ভিসে ত্রুটি ($error)"
                    )
                    return
                }

                consecutiveServiceErrors++
                if (consecutiveServiceErrors > 5) {
                    stopVoiceSession(clearStatus = false)
                    binding?.probhatKeyboardView?.setVoiceState(
                        listening = false,
                        statusMessage = getString(R.string.msg_mic_unavailable)
                    )
                    return
                }

                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                    destroySpeechRecognizer()
                }
                if (currentSettings.voiceInputFeedbackEnabled) {
                    binding?.probhatKeyboardView?.setVoiceState(
                        listening = true,
                        statusMessage = getString(R.string.msg_mic_retrying)
                    )
                }
                scheduleVoiceRestart(delayMs = currentSettings.voiceRetryDelayMs.toLong())
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    private fun beginRecognitionUtterance() {
        if (!voiceSessionGuard.isSessionActive || isRecognizerBusy || currentInputConnection == null) return
        val hasPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            stopVoiceSession(clearStatus = false)
            binding?.probhatKeyboardView?.setVoiceState(
                listening = false,
                statusMessage = getString(R.string.msg_mic_permission_needed)
            )
            return
        }

        val recognizer = ensureSpeechRecognizer()
        if (voiceSessionGuard.beginUtterance() == null) return
        hasPartialComposing = false
        hasCommittedUtterance = false

        val localeTag = resolveVoiceLocaleTag()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, currentSettings.voicePartialResultsEnabled)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        isRecognizerBusy = true
        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            isRecognizerBusy = false
            stopVoiceSession(clearStatus = false)
            binding?.probhatKeyboardView?.setVoiceState(
                listening = false,
                statusMessage = getString(R.string.msg_mic_unavailable)
            )
        }
    }

    private fun scheduleVoiceRestart(delayMs: Long) {
        cancelPendingVoiceRestart()
        val scheduledGen = voiceSessionGuard.sessionGeneration
        val runnable = Runnable {
            pendingVoiceRestartRunnable = null
            if (voiceSessionGuard.shouldRestart(scheduledGen) &&
                currentInputConnection != null &&
                isInputViewShown
            ) {
                beginRecognitionUtterance()
            }
        }
        pendingVoiceRestartRunnable = runnable
        voiceHandler.postDelayed(runnable, delayMs.coerceAtLeast(100L))
    }

    private fun cancelPendingVoiceRestart() {
        pendingVoiceRestartRunnable?.let { voiceHandler.removeCallbacks(it) }
        pendingVoiceRestartRunnable = null
    }

    private fun updateListeningUi(partialText: String?) {
        val feedbackOn = currentSettings.voiceInputFeedbackEnabled
        val localeLabel = if (resolveVoiceLocaleTag().startsWith("bn")) "বাংলা" else "English"
        val statusMsg = when {
            !partialText.isNullOrEmpty() && feedbackOn -> partialText
            feedbackOn -> getString(R.string.msg_mic_listening, localeLabel)
            else -> null
        }
        binding?.probhatKeyboardView?.setVoiceState(
            listening = true,
            statusMessage = statusMsg
        )
    }

    private fun stopVoiceIfActive() {
        if (voiceSessionGuard.isSessionActive || isRecognizerBusy || hasPartialComposing) {
            stopVoiceSession(clearStatus = true)
        }
    }

    private fun stopVoiceSession(clearStatus: Boolean) {
        cancelPendingVoiceRestart()
        val wasActive = voiceSessionGuard.isSessionActive || isRecognizerBusy
        voiceSessionGuard.stopSession()
        isRecognizerBusy = false
        if (hasPartialComposing) {
            runCatching { currentInputConnection?.finishComposingText() }
            hasPartialComposing = false
        }
        if (wasActive) {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
        }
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
        return LayoutManager.resolvePhysicalKey(
            layoutId = currentSettings.banglaLayoutId,
            keyCode = keyCode,
            shifted = shifted,
            context = applicationContext,
            customLayoutId = currentSettings.activeCustomLayoutId
        )
    }
}
