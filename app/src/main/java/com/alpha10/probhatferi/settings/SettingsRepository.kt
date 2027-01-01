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
import com.alpha10.probhatferi.data.CustomThemeConfig
import com.alpha10.probhatferi.data.ExtraSymbolItem
import com.alpha10.probhatferi.data.KeyFontWeightOption
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.KeyboardThemeMode
import com.alpha10.probhatferi.data.LanguageOrder
import com.alpha10.probhatferi.data.ThemeCodec
import com.alpha10.probhatferi.data.ThemeImageStorage
import com.alpha10.probhatferi.data.ThemePresetCatalog
import com.alpha10.probhatferi.data.VoiceLanguageMode
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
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
        val SMART_PUNCTUATION_ENABLED = booleanPreferencesKey("smart_punctuation_enabled")
        val SMART_SPACE_ENABLED = booleanPreferencesKey("smart_space_enabled")
        val SMART_SPACE_CLEAR_ENABLED = booleanPreferencesKey("smart_space_clear_enabled")
        val SMART_ENTER_ENABLED = booleanPreferencesKey("smart_enter_enabled")
        val SMART_ENTER_LONG_PRESS_SEND_ENABLED = booleanPreferencesKey("smart_enter_long_press_send_enabled")
        val SMART_ENTER_LONG_PRESS_SEND_DURATION_MS = intPreferencesKey("smart_enter_long_press_send_duration_ms")
        val PERSONALIZED_SUGGESTIONS_ENABLED = booleanPreferencesKey("personalized_suggestions_enabled")
        val AUTO_CORRECT_ENABLED = booleanPreferencesKey("auto_correct_enabled")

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
        val BENGALI_FONT_WEIGHT = stringPreferencesKey("bengali_font_weight")
        val ENGLISH_FONT_WEIGHT = stringPreferencesKey("english_font_weight")
        val SHOW_KEY_BORDER = booleanPreferencesKey("show_key_border")
        val SHOW_KEY_SHADOW = booleanPreferencesKey("show_key_shadow")
        val SHOW_SECONDARY_LABELS = booleanPreferencesKey("show_secondary_labels")
        val PREVIEW_BUBBLE_TEXT_SIZE_SP = intPreferencesKey("preview_bubble_text_size_sp")
        val PREVIEW_BUBBLE_OFFSET_DP = intPreferencesKey("preview_bubble_offset_dp")
        val TOOLBAR_HEIGHT_DP = intPreferencesKey("toolbar_height_dp")
        val CONTEXT_ROW_HEIGHT_DP = intPreferencesKey("context_row_height_dp")
        val LANDSCAPE_HEIGHT_PERCENT = intPreferencesKey("landscape_height_percent")

        val ACTIVE_THEME_ID = stringPreferencesKey("active_theme_id")
        val SAVED_CUSTOM_THEMES_JSON = stringPreferencesKey("saved_custom_themes_json")
        val BUILDER_THEME_JSON = stringPreferencesKey("builder_theme_json")
        val DEFAULT_3D_SEEDED = booleanPreferencesKey("default_3d_keys_seeded")

        val DEFAULT_LANGUAGE = stringPreferencesKey("default_language")
        val BANGLA_LAYOUT_ID = stringPreferencesKey("bangla_layout_id")
        val ACTIVE_CUSTOM_LAYOUT_ID = stringPreferencesKey("active_custom_layout_id")
        val AVAILABLE_LANGUAGE_ORDER = stringPreferencesKey("available_language_order")
        val LANGUAGE_KEY_ENABLED = booleanPreferencesKey("language_key_enabled")
        val NUMBER_ROW_ENABLED = booleanPreferencesKey("number_row_enabled")
        val SHOW_KEY_IDS = booleanPreferencesKey("show_key_ids")

        val BRACKET_PAIR_MODE = stringPreferencesKey("bracket_pair_mode")
        val TYPE_OVER_ENABLED = booleanPreferencesKey("type_over_enabled")
        val BACKSPACE_PAIR_DELETE = booleanPreferencesKey("backspace_pair_delete")
        val RECENT_SYMBOLS_LIMIT = intPreferencesKey("recent_symbols_limit")
        val RECENT_SYMBOLS_JSON = stringPreferencesKey("recent_symbols_json")
        val RECENT_EMOJIS_JSON = stringPreferencesKey("recent_emojis_json")
        val PREFERRED_EMOJI_VARIANTS_JSON = stringPreferencesKey("preferred_emoji_variants_json")

        val CLIPBOARD_ENABLED = booleanPreferencesKey("clipboard_enabled")
        val CLIPBOARD_IN_PASSWORD_FIELDS = booleanPreferencesKey("clipboard_in_password_fields")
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
                hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: false,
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
                smartPunctuationEnabled = prefs[Keys.SMART_PUNCTUATION_ENABLED] ?: true,
                smartSpaceEnabled = prefs[Keys.SMART_SPACE_ENABLED] ?: true,
                smartSpaceClearEnabled = prefs[Keys.SMART_SPACE_CLEAR_ENABLED] ?: true,
                smartEnterEnabled = prefs[Keys.SMART_ENTER_ENABLED] ?: true,
                smartEnterLongPressSendEnabled = prefs[Keys.SMART_ENTER_LONG_PRESS_SEND_ENABLED] ?: true,
                smartEnterLongPressSendDurationMs = (prefs[Keys.SMART_ENTER_LONG_PRESS_SEND_DURATION_MS]
                    ?: KeyboardSettings.DEFAULT_SMART_ENTER_LONG_PRESS_SEND_MS)
                    .coerceIn(
                        KeyboardSettings.MIN_SMART_ENTER_LONG_PRESS_SEND_MS,
                        KeyboardSettings.MAX_SMART_ENTER_LONG_PRESS_SEND_MS
                    ),
                personalizedSuggestionsEnabled = prefs[Keys.PERSONALIZED_SUGGESTIONS_ENABLED] ?: true,
                autoCorrectEnabled = prefs[Keys.AUTO_CORRECT_ENABLED] ?: true,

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
                bengaliFontWeight = (prefs[Keys.BENGALI_FONT_WEIGHT] ?: prefs[Keys.KEY_FONT_WEIGHT])?.let {
                    runCatching { KeyFontWeightOption.valueOf(it) }.getOrNull()
                } ?: KeyFontWeightOption.REGULAR,
                englishFontWeight = (prefs[Keys.ENGLISH_FONT_WEIGHT] ?: prefs[Keys.KEY_FONT_WEIGHT])?.let {
                    runCatching { KeyFontWeightOption.valueOf(it) }.getOrNull()
                } ?: KeyFontWeightOption.REGULAR,
                showKeyBorder = prefs[Keys.SHOW_KEY_BORDER] ?: false,
                showKeyShadow = prefs[Keys.SHOW_KEY_SHADOW] ?: false,
                showSecondaryLabels = prefs[Keys.SHOW_SECONDARY_LABELS] ?: true,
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
                landscapeHeightPercent = (prefs[Keys.LANDSCAPE_HEIGHT_PERCENT]
                    ?: KeyboardSettings.DEFAULT_LANDSCAPE_HEIGHT_PERCENT)
                    .coerceIn(
                        KeyboardSettings.MIN_LANDSCAPE_HEIGHT_PERCENT,
                        KeyboardSettings.MAX_LANDSCAPE_HEIGHT_PERCENT
                    ),

                activeThemeId = (prefs[Keys.ACTIVE_THEME_ID] ?: ThemePresetCatalog.DEFAULT_PRESET_ID).let {
                    if (it == ThemePresetCatalog.LEGACY_3D_THEME_ID) ThemePresetCatalog.DEFAULT_3D_THEME_ID else it
                },
                savedCustomThemes = ThemeCodec.decodeThemeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON])
                    .filterNot { it.id == ThemePresetCatalog.LEGACY_3D_THEME_ID || it.id == ThemePresetCatalog.DEFAULT_3D_THEME_ID },
                builderTheme = ThemeCodec.decodeTheme(prefs[Keys.BUILDER_THEME_JSON])
                    ?: CustomThemeConfig(id = "builder_draft", name = "My Custom Theme"),

                defaultLanguage = prefs[Keys.DEFAULT_LANGUAGE]?.let {
                    runCatching { KeyboardLanguage.valueOf(it) }.getOrNull()
                } ?: KeyboardLanguage.BENGALI,
                banglaLayoutId = prefs[Keys.BANGLA_LAYOUT_ID]?.let {
                    runCatching { BanglaLayoutId.valueOf(it) }.getOrNull()
                } ?: BanglaLayoutId.ORIGINAL,
                activeCustomLayoutId = prefs[Keys.ACTIVE_CUSTOM_LAYOUT_ID],
                availableLanguageOrder = prefs[Keys.AVAILABLE_LANGUAGE_ORDER]?.let {
                    runCatching { LanguageOrder.valueOf(it) }.getOrNull()
                } ?: LanguageOrder.BENGALI_FIRST,
                languageKeyEnabled = prefs[Keys.LANGUAGE_KEY_ENABLED] ?: true,
                numberRowEnabled = prefs[Keys.NUMBER_ROW_ENABLED] ?: true,
                showKeyIds = prefs[Keys.SHOW_KEY_IDS] ?: false,

                bracketPairMode = prefs[Keys.BRACKET_PAIR_MODE]?.let {
                    runCatching { BracketPairMode.valueOf(it) }.getOrNull()
                } ?: BracketPairMode.LONG_PRESS_ONLY,
                typeOverEnabled = prefs[Keys.TYPE_OVER_ENABLED] ?: true,
                backspacePairDelete = prefs[Keys.BACKSPACE_PAIR_DELETE] ?: true,
                recentSymbolsLimit = (prefs[Keys.RECENT_SYMBOLS_LIMIT]
                    ?: KeyboardSettings.DEFAULT_RECENT_SYMBOLS_LIMIT).coerceIn(8, 48),
                recentSymbols = decodeRecentSymbols(prefs[Keys.RECENT_SYMBOLS_JSON]),
                recentEmojis = decodeStringList(prefs[Keys.RECENT_EMOJIS_JSON]),
                preferredEmojiVariants = decodeStringMap(prefs[Keys.PREFERRED_EMOJI_VARIANTS_JSON]),

                clipboardEnabled = prefs[Keys.CLIPBOARD_ENABLED] ?: true,
                clipboardInPasswordFieldsEnabled = prefs[Keys.CLIPBOARD_IN_PASSWORD_FIELDS] ?: false,
                clipboardHistoryLimit = (prefs[Keys.CLIPBOARD_LIMIT] ?: 20).coerceIn(5, 50),
                clipboardAutoDeleteHours = prefs[Keys.CLIPBOARD_AUTO_DELETE_HOURS]
                    ?: KeyboardSettings.DEFAULT_CLIPBOARD_AUTO_DELETE_HOURS,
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

    suspend fun setSmartPunctuationEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SMART_PUNCTUATION_ENABLED] = enabled }
    }

    suspend fun setSmartSpaceEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SMART_SPACE_ENABLED] = enabled }
    }

    suspend fun setSmartSpaceClearEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SMART_SPACE_CLEAR_ENABLED] = enabled }
    }

    suspend fun setSmartEnterEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SMART_ENTER_ENABLED] = enabled }
    }

    suspend fun setSmartEnterLongPressSendEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SMART_ENTER_LONG_PRESS_SEND_ENABLED] = enabled }
    }

    suspend fun setSmartEnterLongPressSendDurationMs(durationMs: Int) {
        val clamped = durationMs.coerceIn(
            KeyboardSettings.MIN_SMART_ENTER_LONG_PRESS_SEND_MS,
            KeyboardSettings.MAX_SMART_ENTER_LONG_PRESS_SEND_MS
        )
        context.probhatSettingsDataStore.edit { it[Keys.SMART_ENTER_LONG_PRESS_SEND_DURATION_MS] = clamped }
    }

    suspend fun setPersonalizedSuggestionsEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.PERSONALIZED_SUGGESTIONS_ENABLED] = enabled }
    }

    suspend fun setAutoCorrectEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.AUTO_CORRECT_ENABLED] = enabled }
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
        context.probhatSettingsDataStore.edit {
            it[Keys.KEY_FONT_WEIGHT] = option.name
            it[Keys.BENGALI_FONT_WEIGHT] = option.name
            it[Keys.ENGLISH_FONT_WEIGHT] = option.name
        }
    }

    suspend fun setBengaliFontWeight(option: KeyFontWeightOption) {
        context.probhatSettingsDataStore.edit {
            it[Keys.BENGALI_FONT_WEIGHT] = option.name
            it[Keys.KEY_FONT_WEIGHT] = option.name
        }
    }

    suspend fun setEnglishFontWeight(option: KeyFontWeightOption) {
        context.probhatSettingsDataStore.edit { it[Keys.ENGLISH_FONT_WEIGHT] = option.name }
    }

    suspend fun setShowKeyBorder(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SHOW_KEY_BORDER] = enabled }
    }

    suspend fun setShowKeyShadow(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SHOW_KEY_SHADOW] = enabled }
    }

    suspend fun setShowSecondaryLabels(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.SHOW_SECONDARY_LABELS] = enabled }
    }

    suspend fun resetFontSettingsToDefaults() {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs.remove(Keys.BENGALI_FONT_SIZE_SP)
            prefs.remove(Keys.ENGLISH_FONT_SIZE_SP)
            prefs.remove(Keys.SYMBOL_SIZE_SP)
            prefs.remove(Keys.FONT_SIZE_SP)
            prefs.remove(Keys.KEY_FONT_WEIGHT)
            prefs.remove(Keys.BENGALI_FONT_WEIGHT)
            prefs.remove(Keys.ENGLISH_FONT_WEIGHT)
        }
    }

    suspend fun resetAppearanceToDefaults() {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs.remove(Keys.THEME_MODE)
            prefs.remove(Keys.KEYBOARD_HEIGHT_DP)
            prefs.remove(Keys.KEY_HEIGHT_DP)
            prefs.remove(Keys.KEY_SPACING_DP)
            prefs.remove(Keys.KEY_PADDING_DP)
            prefs.remove(Keys.CORNER_RADIUS_DP)
            prefs.remove(Keys.BENGALI_FONT_SIZE_SP)
            prefs.remove(Keys.ENGLISH_FONT_SIZE_SP)
            prefs.remove(Keys.SYMBOL_SIZE_SP)
            prefs.remove(Keys.FONT_SIZE_SP)
            prefs.remove(Keys.KEY_FONT_WEIGHT)
            prefs.remove(Keys.BENGALI_FONT_WEIGHT)
            prefs.remove(Keys.ENGLISH_FONT_WEIGHT)
            prefs.remove(Keys.SHOW_KEY_BORDER)
            prefs.remove(Keys.SHOW_KEY_SHADOW)
            prefs.remove(Keys.SHOW_SECONDARY_LABELS)
            prefs.remove(Keys.PREVIEW_BUBBLE_ENABLED)
            prefs.remove(Keys.PREVIEW_BUBBLE_TEXT_SIZE_SP)
            prefs.remove(Keys.PREVIEW_BUBBLE_OFFSET_DP)
            prefs.remove(Keys.TOOLBAR_HEIGHT_DP)
            prefs.remove(Keys.CONTEXT_ROW_HEIGHT_DP)
            prefs.remove(Keys.LANDSCAPE_HEIGHT_PERCENT)
        }
    }

    sealed interface ThemeSaveResult {
        data class Success(val theme: CustomThemeConfig) : ThemeSaveResult
        data object DuplicateName : ThemeSaveResult
        data object NotFound : ThemeSaveResult
    }

    // Themes & Custom Builder
    suspend fun ensureDefaultThemesSeeded() {
        context.probhatSettingsDataStore.edit { prefs ->
            val current = ThemeCodec.decodeThemeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON])
            val cleaned = current.filterNot {
                it.id == ThemePresetCatalog.LEGACY_3D_THEME_ID ||
                    it.id == ThemePresetCatalog.DEFAULT_3D_THEME_ID
            }
            if (cleaned.size != current.size) {
                prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = ThemeCodec.encodeThemeList(cleaned)
            }
            if (prefs[Keys.ACTIVE_THEME_ID] == ThemePresetCatalog.LEGACY_3D_THEME_ID) {
                prefs[Keys.ACTIVE_THEME_ID] = ThemePresetCatalog.DEFAULT_3D_THEME_ID
            }
            prefs[Keys.DEFAULT_3D_SEEDED] = true
        }
    }

    suspend fun setActiveThemeId(themeId: String) {
        val normalized = if (themeId == ThemePresetCatalog.LEGACY_3D_THEME_ID) {
            ThemePresetCatalog.DEFAULT_3D_THEME_ID
        } else {
            themeId
        }
        context.probhatSettingsDataStore.edit { it[Keys.ACTIVE_THEME_ID] = normalized }
    }

    suspend fun updateBuilderTheme(transform: (CustomThemeConfig) -> CustomThemeConfig) {
        context.probhatSettingsDataStore.edit { prefs ->
            val current = ThemeCodec.decodeTheme(prefs[Keys.BUILDER_THEME_JSON])
                ?: CustomThemeConfig(id = "builder_draft", name = "My Custom Theme")
            val updated = transform(current)
            prefs[Keys.BUILDER_THEME_JSON] = ThemeCodec.encodeTheme(updated)
        }
    }

    suspend fun loadThemeIntoBuilder(theme: CustomThemeConfig) {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs[Keys.BUILDER_THEME_JSON] = ThemeCodec.encodeTheme(
                theme.copy(id = "builder_draft", isPreset = false)
            )
        }
    }

    suspend fun saveOrUpdateCustomTheme(editingThemeId: String?, name: String): ThemeSaveResult {
        var result: ThemeSaveResult = ThemeSaveResult.NotFound
        context.probhatSettingsDataStore.edit { prefs ->
            val draft = ThemeCodec.decodeTheme(prefs[Keys.BUILDER_THEME_JSON])
                ?: CustomThemeConfig(id = "builder_draft", name = "My Custom Theme")
            val existing = ThemeCodec.decodeThemeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON])
                .filterNot {
                    it.id == ThemePresetCatalog.LEGACY_3D_THEME_ID ||
                        it.id == ThemePresetCatalog.DEFAULT_3D_THEME_ID
                }
                .toMutableList()

            val cleanedInput = name.trim()

            if (editingThemeId == null) {
                val finalName = cleanedInput.ifEmpty {
                    ThemePresetCatalog.generateDefaultUniqueName(existing)
                }
                if (ThemePresetCatalog.isDuplicateCustomName(finalName, existing)) {
                    result = ThemeSaveResult.DuplicateName
                    return@edit
                }
                val savedTheme = draft.copy(
                    id = "custom_${System.currentTimeMillis()}",
                    name = finalName,
                    isPreset = false
                )
                existing.add(0, savedTheme)
                prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = ThemeCodec.encodeThemeList(existing)
                prefs[Keys.ACTIVE_THEME_ID] = savedTheme.id
                prefs[Keys.THEME_MODE] = if (savedTheme.isDarkTone()) {
                    KeyboardThemeMode.DARK.name
                } else {
                    KeyboardThemeMode.LIGHT.name
                }
                result = ThemeSaveResult.Success(savedTheme)
            } else {
                val idx = existing.indexOfFirst { it.id == editingThemeId }
                if (idx < 0) {
                    result = ThemeSaveResult.NotFound
                    return@edit
                }
                val oldTheme = existing[idx]
                val finalName = cleanedInput.ifEmpty { oldTheme.name }
                if (ThemePresetCatalog.isDuplicateCustomName(finalName, existing, excludeThemeId = editingThemeId)) {
                    result = ThemeSaveResult.DuplicateName
                    return@edit
                }
                val updatedTheme = draft.copy(
                    id = oldTheme.id,
                    name = finalName,
                    isPreset = false,
                    is3dKeys = oldTheme.is3dKeys
                )
                existing[idx] = updatedTheme
                prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = ThemeCodec.encodeThemeList(existing)
                prefs[Keys.ACTIVE_THEME_ID] = updatedTheme.id
                prefs[Keys.THEME_MODE] = if (updatedTheme.isDarkTone()) {
                    KeyboardThemeMode.DARK.name
                } else {
                    KeyboardThemeMode.LIGHT.name
                }
                val refs = existing.mapNotNull { it.imagePath }.toSet()
                if (oldTheme.imagePath != updatedTheme.imagePath) {
                    ThemeImageStorage.deleteImageIfUnreferenced(oldTheme.imagePath, refs)
                }
                result = ThemeSaveResult.Success(updatedTheme)
            }
        }
        return result
    }

    suspend fun renameCustomTheme(themeId: String, newName: String): Boolean {
        val cleaned = newName.trim()
        if (cleaned.isEmpty()) return false
        var renamed = false
        context.probhatSettingsDataStore.edit { prefs ->
            val current = ThemeCodec.decodeThemeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON])
            if (ThemePresetCatalog.isDuplicateCustomName(cleaned, current, excludeThemeId = themeId)) {
                renamed = false
                return@edit
            }
            val updated = current.map {
                if (it.id == themeId) it.copy(name = cleaned) else it
            }
            prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = ThemeCodec.encodeThemeList(updated)
            renamed = true
        }
        return renamed
    }

    suspend fun duplicateCustomTheme(themeId: String): CustomThemeConfig? {
        var duplicated: CustomThemeConfig? = null
        context.probhatSettingsDataStore.edit { prefs ->
            val current = ThemeCodec.decodeThemeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON]).toMutableList()
            val target = current.firstOrNull { it.id == themeId } ?: return@edit
            val copiedImg = ThemeImageStorage.copyImageForDuplicate(context, target.imagePath)
            val uniqueName = ThemePresetCatalog.generateUniqueCopyName(target.name, current)
            val dup = target.copy(
                id = "custom_${System.currentTimeMillis()}",
                name = uniqueName,
                isPreset = false,
                imagePath = copiedImg
            )
            current.add(0, dup)
            prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = ThemeCodec.encodeThemeList(current)
            duplicated = dup
        }
        return duplicated
    }

    suspend fun deleteCustomTheme(themeId: String) {
        deleteCustomThemes(setOf(themeId))
    }

    suspend fun deleteCustomThemes(themeIds: Set<String>) {
        if (themeIds.isEmpty()) return
        context.probhatSettingsDataStore.edit { prefs ->
            val current = ThemeCodec.decodeThemeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON])
            val deleted = current.filter { it.id in themeIds }
            val remaining = current.filterNot { it.id in themeIds }
            prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = ThemeCodec.encodeThemeList(remaining)
            if (prefs[Keys.ACTIVE_THEME_ID] in themeIds) {
                prefs[Keys.ACTIVE_THEME_ID] = ThemePresetCatalog.DEFAULT_PRESET_ID
            }
            val builderImg = ThemeCodec.decodeTheme(prefs[Keys.BUILDER_THEME_JSON])?.imagePath
            val refs = buildSet {
                remaining.mapNotNullTo(this) { it.imagePath }
                if (!builderImg.isNullOrBlank()) add(builderImg)
            }
            deleted.forEach { ThemeImageStorage.deleteImageIfUnreferenced(it.imagePath, refs) }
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

    suspend fun setLandscapeHeightPercent(percent: Int) {
        context.probhatSettingsDataStore.edit {
            it[Keys.LANDSCAPE_HEIGHT_PERCENT] = percent.coerceIn(
                KeyboardSettings.MIN_LANDSCAPE_HEIGHT_PERCENT,
                KeyboardSettings.MAX_LANDSCAPE_HEIGHT_PERCENT
            )
        }
    }

    // Language
    suspend fun setDefaultLanguage(language: KeyboardLanguage) {
        context.probhatSettingsDataStore.edit { it[Keys.DEFAULT_LANGUAGE] = language.name }
    }

    suspend fun setBanglaLayoutId(layoutId: BanglaLayoutId) {
        context.probhatSettingsDataStore.edit { it[Keys.BANGLA_LAYOUT_ID] = layoutId.name }
    }

    suspend fun setActiveCustomLayout(layoutId: String?) {
        context.probhatSettingsDataStore.edit { prefs ->
            if (layoutId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_CUSTOM_LAYOUT_ID)
            } else {
                prefs[Keys.BANGLA_LAYOUT_ID] = BanglaLayoutId.CUSTOM.name
                prefs[Keys.ACTIVE_CUSTOM_LAYOUT_ID] = layoutId
            }
        }
    }

    suspend fun setAvailableLanguageOrder(order: LanguageOrder) {
        context.probhatSettingsDataStore.edit { it[Keys.AVAILABLE_LANGUAGE_ORDER] = order.name }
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

    suspend fun recordRecentEmoji(emoji: String, baseEmoji: String? = null) {
        if (emoji.isEmpty()) return
        context.probhatSettingsDataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.RECENT_EMOJIS_JSON]).toMutableList()
            current.removeAll { it == emoji }
            current.add(0, emoji)
            prefs[Keys.RECENT_EMOJIS_JSON] = encodeStringList(current.take(KeyboardSettings.MAX_RECENT_EMOJIS))
            if (!baseEmoji.isNullOrEmpty()) {
                val map = decodeStringMap(prefs[Keys.PREFERRED_EMOJI_VARIANTS_JSON]).toMutableMap()
                if (emoji == baseEmoji) {
                    map.remove(baseEmoji)
                } else {
                    map[baseEmoji] = emoji
                }
                prefs[Keys.PREFERRED_EMOJI_VARIANTS_JSON] = encodeStringMap(map)
            }
        }
    }

    // Clipboard
    suspend fun setClipboardEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.CLIPBOARD_ENABLED] = enabled }
    }

    suspend fun setClipboardInPasswordFieldsEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { it[Keys.CLIPBOARD_IN_PASSWORD_FIELDS] = enabled }
    }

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
     * recent symbols/emojis, saved custom themes, or uploaded theme images.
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
            prefs.remove(Keys.BENGALI_FONT_WEIGHT)
            prefs.remove(Keys.ENGLISH_FONT_WEIGHT)
            prefs.remove(Keys.SHOW_KEY_BORDER)
            prefs.remove(Keys.SHOW_KEY_SHADOW)
            prefs.remove(Keys.SHOW_SECONDARY_LABELS)
            prefs.remove(Keys.CLIPBOARD_ENABLED)
            prefs.remove(Keys.CLIPBOARD_IN_PASSWORD_FIELDS)
            prefs.remove(Keys.VOICE_TYPING_ENABLED)
            prefs.remove(Keys.VOICE_LANGUAGE_MODE)
            prefs.remove(Keys.BENGALI_VOICE_LOCALE)
            prefs.remove(Keys.ENGLISH_VOICE_LOCALE)
            prefs.remove(Keys.VOICE_AUTO_RETRY)
            prefs.remove(Keys.VOICE_RETRY_DELAY_MS)
            prefs.remove(Keys.VOICE_PARTIAL_RESULTS)
            prefs.remove(Keys.VOICE_INPUT_FEEDBACK)
            prefs.remove(Keys.SMART_PUNCTUATION_ENABLED)
            prefs.remove(Keys.SMART_SPACE_ENABLED)
            prefs.remove(Keys.SMART_SPACE_CLEAR_ENABLED)
            prefs.remove(Keys.SMART_ENTER_ENABLED)
            prefs.remove(Keys.SMART_ENTER_LONG_PRESS_SEND_ENABLED)
            prefs.remove(Keys.SMART_ENTER_LONG_PRESS_SEND_DURATION_MS)
            prefs.remove(Keys.PERSONALIZED_SUGGESTIONS_ENABLED)
            prefs.remove(Keys.AUTO_CORRECT_ENABLED)
            prefs.remove(Keys.BANGLA_LAYOUT_ID)
            prefs.remove(Keys.ACTIVE_CUSTOM_LAYOUT_ID)
            prefs.remove(Keys.AVAILABLE_LANGUAGE_ORDER)
            prefs.remove(Keys.DEVELOPER_DIAGNOSTIC_MODE)
        }
    }

    /**
     * Resets keyboard settings to defaults while strictly preserving user-created
     * recent lists, saved custom themes, and uploaded background images.
     */
    suspend fun resetToDefaults() {
        context.probhatSettingsDataStore.edit { prefs ->
            val savedRecentSymbols = prefs[Keys.RECENT_SYMBOLS_JSON]
            val savedRecentEmojis = prefs[Keys.RECENT_EMOJIS_JSON]
            val savedCustomThemes = prefs[Keys.SAVED_CUSTOM_THEMES_JSON]
            val savedBuilderTheme = prefs[Keys.BUILDER_THEME_JSON]
            val savedSeedFlag = prefs[Keys.DEFAULT_3D_SEEDED] ?: true
            prefs.clear()
            prefs[Keys.DEFAULT_3D_SEEDED] = savedSeedFlag
            if (!savedRecentSymbols.isNullOrBlank()) {
                prefs[Keys.RECENT_SYMBOLS_JSON] = savedRecentSymbols
            }
            if (!savedRecentEmojis.isNullOrBlank()) {
                prefs[Keys.RECENT_EMOJIS_JSON] = savedRecentEmojis
            }
            if (!savedCustomThemes.isNullOrBlank()) {
                prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = savedCustomThemes
            }
            if (!savedBuilderTheme.isNullOrBlank()) {
                prefs[Keys.BUILDER_THEME_JSON] = savedBuilderTheme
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

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.optString(key)
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        put(key, value)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeStringMap(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }
}
