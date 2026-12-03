package com.alpha10.probhatferi.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alpha10.probhatferi.data.BracketPairMode
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.KeyFontWeightOption
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.data.LanguageOrder
import com.alpha10.probhatferi.data.SymbolCategory
import com.alpha10.probhatferi.data.VoiceLanguageMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.probhatSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "probhat_feri_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DIRECT_SHIFT_LONG_PRESS = booleanPreferencesKey("long_press_enabled")
        val LONG_PRESS_DELAY_MS = intPreferencesKey("long_press_delay_ms")
        val DEV_COMBOS_ENABLED = booleanPreferencesKey("dev_combos_enabled")
        val SPACE_SWIPE_LANG = booleanPreferencesKey("space_swipe_lang")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val AUTO_SHIFT_RESET = booleanPreferencesKey("auto_shift_reset")
        val CAPS_LOCK_ENABLED = booleanPreferencesKey("caps_lock_enabled")
        val VOLUME_CURSOR_CONTROL = booleanPreferencesKey("volume_cursor_control")
        val ENGLISH_SELECTION_CASE = booleanPreferencesKey("english_selection_case")
        val PREVIEW_BUBBLE_ENABLED = booleanPreferencesKey("preview_bubble_enabled")
        val PREVIEW_BUBBLE_DURATION_MS = intPreferencesKey("preview_bubble_duration_ms")

        val VOICE_TYPING_ENABLED = booleanPreferencesKey("voice_typing_enabled")
        val VOICE_LANGUAGE_MODE = stringPreferencesKey("voice_language_mode")
        val BENGALI_VOICE_LOCALE = stringPreferencesKey("bengali_voice_locale")
        val ENGLISH_VOICE_LOCALE = stringPreferencesKey("english_voice_locale")
        val VOICE_AUTO_RETRY = booleanPreferencesKey("voice_auto_retry")
        val VOICE_RETRY_DELAY_MS = intPreferencesKey("voice_retry_delay_ms")
        val VOICE_PARTIAL_RESULTS = booleanPreferencesKey("voice_partial_results")
        val VOICE_INPUT_FEEDBACK = booleanPreferencesKey("voice_input_feedback")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val KEYBOARD_HEIGHT_DP = intPreferencesKey("keyboard_height_dp")
        val KEY_HEIGHT_DP = intPreferencesKey("key_height_dp")
        val KEY_SPACING_DP = intPreferencesKey("key_spacing_dp")
        val KEY_PADDING_DP = intPreferencesKey("key_padding_dp")
        val CORNER_RADIUS_DP = intPreferencesKey("corner_radius_dp")
        val FONT_SIZE_SP = intPreferencesKey("font_size_sp") // legacy fallback key
        val BENGALI_FONT_SIZE_SP = intPreferencesKey("bengali_font_size_sp")
        val ENGLISH_FONT_SIZE_SP = intPreferencesKey("english_font_size_sp")
        val SYMBOL_SIZE_SP = intPreferencesKey("symbol_size_sp")
        val KEY_FONT_WEIGHT = stringPreferencesKey("key_font_weight")
        val PREVIEW_BUBBLE_TEXT_SIZE_SP = intPreferencesKey("preview_bubble_text_size_sp")
        val PREVIEW_BUBBLE_OFFSET_DP = intPreferencesKey("preview_bubble_offset_dp")
        val TOOLBAR_HEIGHT_DP = intPreferencesKey("toolbar_height_dp")
        val CONTEXT_ROW_HEIGHT_DP = intPreferencesKey("context_row_height_dp")

        val DEFAULT_LANGUAGE = stringPreferencesKey("default_language")
        val AVAILABLE_LANGUAGE_ORDER = stringPreferencesKey("available_language_order")
        val LANGUAGE_ARROWS_VISIBLE = booleanPreferencesKey("language_arrows_visible")
        val LANGUAGE_KEY_ENABLED = booleanPreferencesKey("language_key_enabled")
        val NUMBER_ROW_ENABLED = booleanPreferencesKey("number_row_enabled")
        val SHOW_KEY_IDS = booleanPreferencesKey("show_key_ids")

        val BRACKET_PAIR_MODE = stringPreferencesKey("bracket_pair_mode")
        val TYPE_OVER_ENABLED = booleanPreferencesKey("type_over_enabled")
        val BACKSPACE_PAIR_DELETE = booleanPreferencesKey("backspace_pair_delete")
        val REMEMBER_LAST_SYMBOL_CAT = booleanPreferencesKey("remember_last_symbol_cat")
        val LAST_SYMBOL_CATEGORY = stringPreferencesKey("last_symbol_category")
        val RECENT_SYMBOLS_LIMIT = intPreferencesKey("recent_symbols_limit")
        val RECENT_SYMBOLS_JSON = stringPreferencesKey("recent_symbols_json")
        val RECENT_EMOJIS_JSON = stringPreferencesKey("recent_emojis_json")

        val CLIPBOARD_LIMIT = intPreferencesKey("clipboard_limit")
        val CLIPBOARD_AUTO_DELETE_HOURS = intPreferencesKey("clipboard_auto_delete_hours")

        val DEVELOPER_DIAGNOSTIC_MODE = booleanPreferencesKey("developer_diagnostic_mode")
    }

    val settingsFlow: Flow<KeyboardSettings> = context.probhatSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val rememberCat = prefs[Keys.REMEMBER_LAST_SYMBOL_CAT] ?: true
            val savedCategory = prefs[Keys.LAST_SYMBOL_CATEGORY]?.let {
                runCatching { SymbolCategory.valueOf(it) }.getOrNull()
            } ?: SymbolCategory.RECENT
            val legacyFontSp = prefs[Keys.FONT_SIZE_SP]

            KeyboardSettings(
                directShiftLongPressEnabled = prefs[Keys.DIRECT_SHIFT_LONG_PRESS] ?: true,
                longPressDelayMs = (prefs[Keys.LONG_PRESS_DELAY_MS]
                    ?: KeyboardSettings.DEFAULT_LONG_PRESS_DELAY_MS)
                    .coerceIn(
                        KeyboardSettings.MIN_LONG_PRESS_DELAY_MS,
                        KeyboardSettings.MAX_LONG_PRESS_DELAY_MS
                    ),
                developerCombosEnabled = prefs[Keys.DEV_COMBOS_ENABLED] ?: true,
                spaceSwipeLanguageSwitch = prefs[Keys.SPACE_SWIPE_LANG] ?: true,
                hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                keypressSoundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
                autoShiftReset = prefs[Keys.AUTO_SHIFT_RESET] ?: true,
                capsLockEnabled = prefs[Keys.CAPS_LOCK_ENABLED] ?: true,
                volumeCursorControlEnabled = prefs[Keys.VOLUME_CURSOR_CONTROL] ?: true,
                englishSelectionCaseConversionEnabled = prefs[Keys.ENGLISH_SELECTION_CASE] ?: true,
                previewBubbleEnabled = prefs[Keys.PREVIEW_BUBBLE_ENABLED] ?: true,
                previewBubbleDurationMs = (prefs[Keys.PREVIEW_BUBBLE_DURATION_MS]
                    ?: KeyboardSettings.DEFAULT_PREVIEW_DURATION_MS)
                    .coerceIn(
                        KeyboardSettings.MIN_PREVIEW_DURATION_MS,
                        KeyboardSettings.MAX_PREVIEW_DURATION_MS
                    ),

                voiceTypingEnabled = prefs[Keys.VOICE_TYPING_ENABLED] ?: true,
                voiceLanguageMode = prefs[Keys.VOICE_LANGUAGE_MODE]?.let {
                    runCatching { VoiceLanguageMode.valueOf(it) }.getOrNull()
                } ?: VoiceLanguageMode.FOLLOW_KEYBOARD,
                bengaliVoiceLocale = prefs[Keys.BENGALI_VOICE_LOCALE]
                    ?: KeyboardSettings.DEFAULT_BENGALI_VOICE_LOCALE,
                englishVoiceLocale = prefs[Keys.ENGLISH_VOICE_LOCALE]
                    ?: KeyboardSettings.DEFAULT_ENGLISH_VOICE_LOCALE,
                voiceAutoRetryEnabled = prefs[Keys.VOICE_AUTO_RETRY] ?: true,
                voiceRetryDelayMs = (prefs[Keys.VOICE_RETRY_DELAY_MS]
                    ?: KeyboardSettings.DEFAULT_VOICE_RETRY_DELAY_MS)
                    .coerceIn(
                        KeyboardSettings.MIN_VOICE_RETRY_DELAY_MS,
                        KeyboardSettings.MAX_VOICE_RETRY_DELAY_MS
                    ),
                voicePartialResultsEnabled = prefs[Keys.VOICE_PARTIAL_RESULTS] ?: true,
                voiceInputFeedbackEnabled = prefs[Keys.VOICE_INPUT_FEEDBACK] ?: true,

                themeMode = prefs[Keys.THEME_MODE]?.let {
                    runCatching { KeyboardThemeMode.valueOf(it) }.getOrNull()
                } ?: KeyboardThemeMode.DARK,
                keyboardHeightDp = (prefs[Keys.KEYBOARD_HEIGHT_DP] ?: 248).coerceIn(190, 340),
                keyHeightDp = (prefs[Keys.KEY_HEIGHT_DP] ?: 46).coerceIn(34, 64),
                keySpacingDp = (prefs[Keys.KEY_SPACING_DP] ?: 5).coerceIn(2, 10),
                keyPaddingDp = (prefs[Keys.KEY_PADDING_DP] ?: 2).coerceIn(0, 8),
                cornerRadiusDp = (prefs[Keys.CORNER_RADIUS_DP] ?: 8).coerceIn(2, 18),
                bengaliFontSizeSp = (prefs[Keys.BENGALI_FONT_SIZE_SP]
                    ?: legacyFontSp
                    ?: KeyboardSettings.DEFAULT_BENGALI_FONT_SIZE_SP)
                    .coerceIn(
                        KeyboardSettings.MIN_BENGALI_FONT_SIZE_SP,
                        KeyboardSettings.MAX_BENGALI_FONT_SIZE_SP
                    ),
                englishFontSizeSp = (prefs[Keys.ENGLISH_FONT_SIZE_SP]
                    ?: legacyFontSp
                    ?: KeyboardSettings.DEFAULT_ENGLISH_FONT_SIZE_SP)
                    .coerceIn(
                        KeyboardSettings.MIN_ENGLISH_FONT_SIZE_SP,
                        KeyboardSettings.MAX_ENGLISH_FONT_SIZE_SP
                    ),
                symbolSizeSp = (prefs[Keys.SYMBOL_SIZE_SP]
                    ?: KeyboardSettings.DEFAULT_SYMBOL_FONT_SIZE_SP)
                    .coerceIn(
                        KeyboardSettings.MIN_SYMBOL_FONT_SIZE_SP,
                        KeyboardSettings.MAX_SYMBOL_FONT_SIZE_SP
                    ),
                keyFontWeight = prefs[Keys.KEY_FONT_WEIGHT]?.let {
                    runCatching { KeyFontWeightOption.valueOf(it) }.getOrNull()
                } ?: KeyFontWeightOption.REGULAR,
                previewBubbleTextSizeSp = (prefs[Keys.PREVIEW_BUBBLE_TEXT_SIZE_SP]
                    ?: KeyboardSettings.DEFAULT_PREVIEW_TEXT_SIZE_SP)
                    .coerceIn(
                        KeyboardSettings.MIN_PREVIEW_TEXT_SIZE_SP,
                        KeyboardSettings.MAX_PREVIEW_TEXT_SIZE_SP
                    ),
                previewBubbleVerticalOffsetDp = (prefs[Keys.PREVIEW_BUBBLE_OFFSET_DP]
                    ?: KeyboardSettings.DEFAULT_PREVIEW_OFFSET_DP)
                    .coerceIn(
                        KeyboardSettings.MIN_PREVIEW_OFFSET_DP,
                        KeyboardSettings.MAX_PREVIEW_OFFSET_DP
                    ),
                toolbarHeightDp = (prefs[Keys.TOOLBAR_HEIGHT_DP] ?: 40).coerceIn(32, 56),
                contextRowHeightDp = (prefs[Keys.CONTEXT_ROW_HEIGHT_DP] ?: 36).coerceIn(28, 52),

                defaultLanguage = prefs[Keys.DEFAULT_LANGUAGE]?.let {
                    runCatching { KeyboardLanguage.valueOf(it) }.getOrNull()
                } ?: KeyboardLanguage.BENGALI,
                availableLanguageOrder = prefs[Keys.AVAILABLE_LANGUAGE_ORDER]?.let {
                    runCatching { LanguageOrder.valueOf(it) }.getOrNull()
                } ?: LanguageOrder.BENGALI_FIRST,
                languageArrowsVisible = prefs[Keys.LANGUAGE_ARROWS_VISIBLE] ?: true,
                languageKeyEnabled = prefs[Keys.LANGUAGE_KEY_ENABLED] ?: true,
                numberRowEnabled = prefs[Keys.NUMBER_ROW_ENABLED] ?: true,
                showKeyIds = prefs[Keys.SHOW_KEY_IDS] ?: false,

                bracketPairMode = prefs[Keys.BRACKET_PAIR_MODE]?.let {
                    runCatching { BracketPairMode.valueOf(it) }.getOrNull()
                } ?: BracketPairMode.LONG_PRESS_ONLY,
                typeOverEnabled = prefs[Keys.TYPE_OVER_ENABLED] ?: true,
                backspacePairDelete = prefs[Keys.BACKSPACE_PAIR_DELETE] ?: true,
                rememberLastSymbolCategory = rememberCat,
                lastSymbolCategory = if (rememberCat) savedCategory else SymbolCategory.RECENT,
                recentSymbolsLimit = (prefs[Keys.RECENT_SYMBOLS_LIMIT] ?: 24).coerceIn(8, 48),
                recentSymbols = decodeRecentSymbols(prefs[Keys.RECENT_SYMBOLS_JSON]),
                recentEmojis = decodeStringList(prefs[Keys.RECENT_EMOJIS_JSON]),

                clipboardHistoryLimit = (prefs[Keys.CLIPBOARD_LIMIT] ?: 20).coerceIn(5, 50),
                clipboardAutoDeleteHours = prefs[Keys.CLIPBOARD_AUTO_DELETE_HOURS] ?: 0,
                developerDiagnosticMode = prefs[Keys.DEVELOPER_DIAGNOSTIC_MODE] ?: false
            )
        }

    // Typing & Gestures
    suspend fun setDirectShiftLongPressEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.DIRECT_SHIFT_LONG_PRESS] = enabled }
    }

    suspend fun setLongPressDelayMs(delayMs: Int) {
        val clamped = delayMs.coerceIn(
            KeyboardSettings.MIN_LONG_PRESS_DELAY_MS,
            KeyboardSettings.MAX_LONG_PRESS_DELAY_MS
        )
        context.probhatSettingsDataStore.edit { it[Keys.LONG_PRESS_DELAY_MS] = clamped }
    }

    suspend fun setDeveloperCombosEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.DEV_COMBOS_ENABLED] = enabled }
    }

    suspend fun setSpaceSwipeLanguageSwitch(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SPACE_SWIPE_LANG] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setKeypressSoundEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setAutoShiftReset(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.AUTO_SHIFT_RESET] = enabled }
    }

    suspend fun setCapsLockEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.CAPS_LOCK_ENABLED] = enabled }
    }

    suspend fun setVolumeCursorControlEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.VOLUME_CURSOR_CONTROL] = enabled }
    }

    suspend fun setEnglishSelectionCaseConversionEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.ENGLISH_SELECTION_CASE] = enabled }
    }

    suspend fun setPreviewBubbleEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.PREVIEW_BUBBLE_ENABLED] = enabled }
    }

    suspend fun setPreviewBubbleDurationMs(durationMs: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.PREVIEW_BUBBLE_DURATION_MS] = durationMs.coerceIn(
                KeyboardSettings.MIN_PREVIEW_DURATION_MS,
                KeyboardSettings.MAX_PREVIEW_DURATION_MS
            )
        }
    }

    // Voice Typing
    suspend fun setVoiceTypingEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.VOICE_TYPING_ENABLED] = enabled }
    }

    suspend fun setVoiceLanguageMode(mode: VoiceLanguageMode) {
        context.probhatSettingsDataStore.edit { it[Keys.VOICE_LANGUAGE_MODE] = mode.name }
    }

    suspend fun setBengaliVoiceLocale(locale: String) {
        context.probhatSettingsDataStore.edit { it[Keys.BENGALI_VOICE_LOCALE] = locale }
    }

    suspend fun setEnglishVoiceLocale(locale: String) {
        context.probhatSettingsDataStore.edit { it[Keys.ENGLISH_VOICE_LOCALE] = locale }
    }

    suspend fun setVoiceAutoRetryEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.VOICE_AUTO_RETRY] = enabled }
    }

    suspend fun setVoiceRetryDelayMs(delayMs: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.VOICE_RETRY_DELAY_MS] = delayMs.coerceIn(
                KeyboardSettings.MIN_VOICE_RETRY_DELAY_MS,
                KeyboardSettings.MAX_VOICE_RETRY_DELAY_MS
            )
        }
    }

    suspend fun setVoicePartialResultsEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.VOICE_PARTIAL_RESULTS] = enabled }
    }

    suspend fun setVoiceInputFeedbackEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.VOICE_INPUT_FEEDBACK] = enabled }
    }

    // Appearance & Typography
    suspend fun setThemeMode(mode: KeyboardThemeMode) {
        context.probhatSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setKeyboardHeightDp(value: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.KEYBOARD_HEIGHT_DP] = value.coerceIn(190, 340) }
    }

    suspend fun setKeyHeightDp(value: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.KEY_HEIGHT_DP] = value.coerceIn(34, 64) }
    }

    suspend fun setKeySpacingDp(value: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.KEY_SPACING_DP] = value.coerceIn(2, 10) }
    }

    suspend fun setKeyPaddingDp(value: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.KEY_PADDING_DP] = value.coerceIn(0, 8) }
    }

    suspend fun setCornerRadiusDp(value: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.CORNER_RADIUS_DP] = value.coerceIn(2, 18) }
    }

    suspend fun setBengaliFontSizeSp(value: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.BENGALI_FONT_SIZE_SP] = value.coerceIn(
                KeyboardSettings.MIN_BENGALI_FONT_SIZE_SP,
                KeyboardSettings.MAX_BENGALI_FONT_SIZE_SP
            )
        }
    }

    suspend fun setEnglishFontSizeSp(value: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.ENGLISH_FONT_SIZE_SP] = value.coerceIn(
                KeyboardSettings.MIN_ENGLISH_FONT_SIZE_SP,
                KeyboardSettings.MAX_ENGLISH_FONT_SIZE_SP
            )
        }
    }

    suspend fun setSymbolSizeSp(value: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.SYMBOL_SIZE_SP] = value.coerceIn(
                KeyboardSettings.MIN_SYMBOL_FONT_SIZE_SP,
                KeyboardSettings.MAX_SYMBOL_FONT_SIZE_SP
            )
        }
    }

    suspend fun setKeyFontWeight(option: KeyFontWeightOption) {
        context.probhatSettingsDataStore.edit { it[Keys.KEY_FONT_WEIGHT] = option.name }
    }

    suspend fun resetFontSettingsToDefaults() {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs.remove(Keys.BENGALI_FONT_SIZE_SP)
            prefs.remove(Keys.ENGLISH_FONT_SIZE_SP)
            prefs.remove(Keys.SYMBOL_SIZE_SP)
            prefs.remove(Keys.FONT_SIZE_SP)
            prefs.remove(Keys.KEY_FONT_WEIGHT)
        }
    }

    suspend fun setPreviewBubbleTextSizeSp(value: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.PREVIEW_BUBBLE_TEXT_SIZE_SP] = value.coerceIn(
                KeyboardSettings.MIN_PREVIEW_TEXT_SIZE_SP,
                KeyboardSettings.MAX_PREVIEW_TEXT_SIZE_SP
            )
        }
    }

    suspend fun setPreviewBubbleVerticalOffsetDp(value: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.PREVIEW_BUBBLE_OFFSET_DP] = value.coerceIn(
                KeyboardSettings.MIN_PREVIEW_OFFSET_DP,
                KeyboardSettings.MAX_PREVIEW_OFFSET_DP
            )
        }
    }

    suspend fun setToolbarHeightDp(value: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.TOOLBAR_HEIGHT_DP] = value.coerceIn(32, 56) }
    }

    suspend fun setContextRowHeightDp(value: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.CONTEXT_ROW_HEIGHT_DP] = value.coerceIn(28, 52) }
    }

    // Language
    suspend fun setDefaultLanguage(language: KeyboardLanguage) {
        context.probhatSettingsDataStore.edit { it[Keys.DEFAULT_LANGUAGE] = language.name }
    }

    suspend fun setAvailableLanguageOrder(order: LanguageOrder) {
        context.probhatSettingsDataStore.edit { it[Keys.AVAILABLE_LANGUAGE_ORDER] = order.name }
    }

    suspend fun setLanguageArrowsVisible(visible: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.LANGUAGE_ARROWS_VISIBLE] = visible }
    }

    suspend fun setLanguageKeyEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.LANGUAGE_KEY_ENABLED] = enabled }
    }

    suspend fun setNumberRowEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.NUMBER_ROW_ENABLED] = enabled }
    }

    suspend fun setShowKeyIds(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SHOW_KEY_IDS] = enabled }
    }

    // Symbols & Pairing
    suspend fun setBracketPairMode(mode: BracketPairMode) {
        context.probhatSettingsDataStore.edit { it[Keys.BRACKET_PAIR_MODE] = mode.name }
    }

    suspend fun setTypeOverEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.TYPE_OVER_ENABLED] = enabled }
    }

    suspend fun setBackspacePairDelete(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.BACKSPACE_PAIR_DELETE] = enabled }
    }

    suspend fun setRememberLastSymbolCategory(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.REMEMBER_LAST_SYMBOL_CAT] = enabled }
    }

    suspend fun setLastSymbolCategory(category: SymbolCategory) {
        context.probhatSettingsDataStore.edit { it[Keys.LAST_SYMBOL_CATEGORY] = category.name }
    }

    suspend fun setRecentSymbolsLimit(limit: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.RECENT_SYMBOLS_LIMIT] = limit.coerceIn(8, 48) }
    }

    suspend fun recordRecentSymbol(item: ExtraSymbolItem, limit: Int) {
        context.probhatSettingsDataStore.edit { prefs ->
            val current = decodeRecentSymbols(prefs[Keys.RECENT_SYMBOLS_JSON]).toMutableList()
            current.removeAll { it.output == item.output }
            current.add(0, item)
            val trimmed = current.take(limit.coerceIn(8, 48))
            prefs[Keys.RECENT_SYMBOLS_JSON] = encodeRecentSymbols(trimmed)
        }
    }

    suspend fun recordRecentEmoji(emoji: String) {
        context.probhatSettingsDataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.RECENT_EMOJIS_JSON]).toMutableList()
            current.removeAll { it == emoji }
            current.add(0, emoji)
            prefs[Keys.RECENT_EMOJIS_JSON] = encodeStringList(current.take(24))
        }
    }

    // Clipboard
    suspend fun setClipboardHistoryLimit(limit: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.CLIPBOARD_LIMIT] = limit.coerceIn(5, 50) }
    }

    suspend fun setClipboardAutoDeleteHours(hours: Int) {
        context.probhatSettingsDataStore.edit { it[Keys.CLIPBOARD_AUTO_DELETE_HOURS] = hours.coerceAtLeast(0) }
    }

    // Advanced
    suspend fun setDeveloperDiagnosticMode(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.DEVELOPER_DIAGNOSTIC_MODE] = enabled }
    }

    /**
     * Resets only newly added feature preferences without deleting clipboard history,
     * recent symbols/emojis, or core keyboard preferences.
     */
    suspend fun resetNewFeatureSettings() {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs.remove(Keys.VOLUME_CURSOR_CONTROL)
            prefs.remove(Keys.ENGLISH_SELECTION_CASE)
            prefs.remove(Keys.PREVIEW_BUBBLE_ENABLED)
            prefs.remove(Keys.PREVIEW_BUBBLE_DURATION_MS)
            prefs.remove(Keys.PREVIEW_BUBBLE_TEXT_SIZE_SP)
            prefs.remove(Keys.PREVIEW_BUBBLE_OFFSET_DP)
            prefs.remove(Keys.BENGALI_FONT_SIZE_SP)
            prefs.remove(Keys.ENGLISH_FONT_SIZE_SP)
            prefs.remove(Keys.SYMBOL_SIZE_SP)
            prefs.remove(Keys.KEY_FONT_WEIGHT)
            prefs.remove(Keys.VOICE_TYPING_ENABLED)
            prefs.remove(Keys.VOICE_LANGUAGE_MODE)
            prefs.remove(Keys.BENGALI_VOICE_LOCALE)
            prefs.remove(Keys.ENGLISH_VOICE_LOCALE)
            prefs.remove(Keys.VOICE_AUTO_RETRY)
            prefs.remove(Keys.VOICE_RETRY_DELAY_MS)
            prefs.remove(Keys.VOICE_PARTIAL_RESULTS)
            prefs.remove(Keys.VOICE_INPUT_FEEDBACK)
            prefs.remove(Keys.LANGUAGE_ARROWS_VISIBLE)
            prefs.remove(Keys.AVAILABLE_LANGUAGE_ORDER)
            prefs.remove(Keys.DEVELOPER_DIAGNOSTIC_MODE)
        }
    }

    /**
     * Resets keyboard settings to defaults while preserving user-created recent lists.
     */
    suspend fun resetToDefaults() {
        context.probhatSettingsDataStore.edit { prefs ->
            val savedRecentSymbols = prefs[Keys.RECENT_SYMBOLS_JSON]
            val savedRecentEmojis = prefs[Keys.RECENT_EMOJIS_JSON]
            prefs.clear()
            if (!savedRecentSymbols.isNullOrBlank()) {
                prefs[Keys.RECENT_SYMBOLS_JSON] = savedRecentSymbols
            }
            if (!savedRecentEmojis.isNullOrBlank()) {
                prefs[Keys.RECENT_EMOJIS_JSON] = savedRecentEmojis
            }
        }
    }

    private fun decodeRecentSymbols(raw: String?): List<ExtraSymbolItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val label = obj.optString("label")
                    val output = obj.optString("output")
                    if (label.isNotEmpty() && output.isNotEmpty()) {
                        add(ExtraSymbolItem(label, output))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeRecentSymbols(items: List<ExtraSymbolItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("label", item.label)
                put("output", item.output)
            })
        }
        return arr.toString()
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }
}
