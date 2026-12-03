package com.probhatferi.ime.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.probhatferi.ime.data.BracketPairMode
import com.probhatferi.ime.data.KeyboardLanguage
import com.probhatferi.ime.data.KeyboardSettings
import com.probhatferi.ime.data.KeyboardThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.probhatSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "probhat_feri_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LONG_PRESS_ENABLED = booleanPreferencesKey("long_press_enabled")
        val LONG_PRESS_DELAY_MS = intPreferencesKey("long_press_delay_ms")
        val DEV_COMBOS_ENABLED = booleanPreferencesKey("dev_combos_enabled")
        val BRACKET_PAIR_MODE = stringPreferencesKey("bracket_pair_mode")
        val TYPE_OVER_ENABLED = booleanPreferencesKey("type_over_enabled")
        val BACKSPACE_PAIR_DELETE = booleanPreferencesKey("backspace_pair_delete")
        val SPACE_SWIPE_LANG = booleanPreferencesKey("space_swipe_lang")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_HEIGHT_DP = intPreferencesKey("key_height_dp")
        val KEY_SPACING_DP = intPreferencesKey("key_spacing_dp")
        val CORNER_RADIUS_DP = intPreferencesKey("corner_radius_dp")
        val FONT_SIZE_SP = intPreferencesKey("font_size_sp")
        val KEY_HINT_SIZE_SP = intPreferencesKey("key_hint_size_sp")
        val TOOLBAR_VISIBLE = booleanPreferencesKey("toolbar_visible")
        val NUMBER_ROW_ENABLED = booleanPreferencesKey("number_row_enabled")
        val LANGUAGE_KEY_ENABLED = booleanPreferencesKey("language_key_enabled")
        val SHOW_KEY_IDS = booleanPreferencesKey("show_key_ids")
        val AUTO_SHIFT_RESET = booleanPreferencesKey("auto_shift_reset")
        val CAPS_LOCK_ENABLED = booleanPreferencesKey("caps_lock_enabled")
        val CLIPBOARD_LIMIT = intPreferencesKey("clipboard_limit")
        val RECENT_SYMBOLS_LIMIT = intPreferencesKey("recent_symbols_limit")
        val DEFAULT_LANGUAGE = stringPreferencesKey("default_language")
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
            KeyboardSettings(
                longPressEnabled = prefs[Keys.LONG_PRESS_ENABLED] ?: true,
                longPressDelayMs = (prefs[Keys.LONG_PRESS_DELAY_MS]
                    ?: KeyboardSettings.DEFAULT_LONG_PRESS_DELAY_MS)
                    .coerceIn(
                        KeyboardSettings.MIN_LONG_PRESS_DELAY_MS,
                        KeyboardSettings.MAX_LONG_PRESS_DELAY_MS
                    ),
                developerCombosEnabled = prefs[Keys.DEV_COMBOS_ENABLED] ?: true,
                bracketPairMode = prefs[Keys.BRACKET_PAIR_MODE]?.let {
                    runCatching { BracketPairMode.valueOf(it) }.getOrNull()
                } ?: BracketPairMode.LONG_PRESS_ONLY,
                typeOverEnabled = prefs[Keys.TYPE_OVER_ENABLED] ?: true,
                backspacePairDelete = prefs[Keys.BACKSPACE_PAIR_DELETE] ?: true,
                spaceSwipeLanguageSwitch = prefs[Keys.SPACE_SWIPE_LANG] ?: true,
                hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                keypressSoundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
                themeMode = prefs[Keys.THEME_MODE]?.let {
                    runCatching { KeyboardThemeMode.valueOf(it) }.getOrNull()
                } ?: KeyboardThemeMode.DARK,
                keyHeightDp = prefs[Keys.KEY_HEIGHT_DP] ?: 46,
                keySpacingDp = prefs[Keys.KEY_SPACING_DP] ?: 5,
                cornerRadiusDp = prefs[Keys.CORNER_RADIUS_DP] ?: 8,
                fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 20,
                keyHintSizeSp = prefs[Keys.KEY_HINT_SIZE_SP] ?: 10,
                toolbarVisible = prefs[Keys.TOOLBAR_VISIBLE] ?: true,
                numberRowEnabled = prefs[Keys.NUMBER_ROW_ENABLED] ?: true,
                languageKeyEnabled = prefs[Keys.LANGUAGE_KEY_ENABLED] ?: true,
                showKeyIds = prefs[Keys.SHOW_KEY_IDS] ?: false,
                autoShiftReset = prefs[Keys.AUTO_SHIFT_RESET] ?: true,
                capsLockEnabled = prefs[Keys.CAPS_LOCK_ENABLED] ?: true,
                clipboardHistoryLimit = prefs[Keys.CLIPBOARD_LIMIT] ?: 20,
                recentSymbolsLimit = prefs[Keys.RECENT_SYMBOLS_LIMIT] ?: 24,
                defaultLanguage = prefs[Keys.DEFAULT_LANGUAGE]?.let {
                    runCatching { KeyboardLanguage.valueOf(it) }.getOrNull()
                } ?: KeyboardLanguage.BENGALI
            )
        }

    suspend fun setThemeMode(mode: KeyboardThemeMode) {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setLongPressEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs[Keys.LONG_PRESS_ENABLED] = enabled
        }
    }

    suspend fun setLongPressDelayMs(delayMs: Int) {
        val clamped = delayMs.coerceIn(
            KeyboardSettings.MIN_LONG_PRESS_DELAY_MS,
            KeyboardSettings.MAX_LONG_PRESS_DELAY_MS
        )
        context.probhatSettingsDataStore.edit { prefs ->
            prefs[Keys.LONG_PRESS_DELAY_MS] = clamped
        }
    }

    suspend fun setNumberRowEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs[Keys.NUMBER_ROW_ENABLED] = enabled
        }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs[Keys.HAPTIC_ENABLED] = enabled
        }
    }

    suspend fun setDefaultLanguage(language: KeyboardLanguage) {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_LANGUAGE] = language.name
        }
    }

    suspend fun resetToDefaults() {
        context.probhatSettingsDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
