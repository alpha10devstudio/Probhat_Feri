package com.alpha10.probhatferi.ime

import android.content.Context
import android.content.SharedPreferences
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import java.util.IdentityHashMap

/**
 * Manages Physical / External Keyboard language-switching shortcuts (Bluetooth, USB OTG, Wired USB)
 * for Probhat Feri IME.
 *
 * Responsibilities:
 * - Preset management: Option A (Alt + P, default), Option B (Ctrl + Alt + P), Option C (Custom).
 * - Hardware/Physical KeyEvent verification (InputDevice + source + soft-keyboard flag checks).
 * - Modifier key state tracking & key-repeat / multiple-toggle prevention across ACTION_DOWN & ACTION_UP.
 * - Custom shortcut validation & potential conflict detection (without claiming system/app exclusivity).
 * - Instant SharedPreferences persistence and live reload without restarting the IME.
 */
class ShortcutManager private constructor(
    private val store: PreferenceStore,
    private val physicalEventChecker: (KeyEvent) -> Boolean,
    var onLanguageToggleRequested: (() -> Unit)? = null
) {

    constructor(
        context: Context,
        onLanguageToggleRequested: (() -> Unit)? = null
    ) : this(
        store = AndroidSharedPrefsStore(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ),
        physicalEventChecker = ::defaultIsPhysicalKeyEvent,
        onLanguageToggleRequested = onLanguageToggleRequested
    )

    internal constructor(
        inMemoryStore: MutableMap<String, Any?>,
        physicalEventChecker: (KeyEvent) -> Boolean = ::defaultIsPhysicalKeyEvent,
        onLanguageToggleRequested: (() -> Unit)? = null
    ) : this(
        store = InMemoryPreferenceStore(inMemoryStore),
        physicalEventChecker = physicalEventChecker,
        onLanguageToggleRequested = onLanguageToggleRequested
    )

    interface PreferenceStore {
        fun getString(key: String, default: String?): String?
        fun getBoolean(key: String, default: Boolean): Boolean
        fun edit(block: (MutableMap<String, Any?>) -> Unit)
        fun registerListener(listener: () -> Unit): Any?
        fun unregisterListener(token: Any?)
    }

    private class AndroidSharedPrefsStore(
        private val prefs: SharedPreferences
    ) : PreferenceStore {
        override fun getString(key: String, default: String?): String? = prefs.getString(key, default)

        override fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)

        override fun edit(block: (MutableMap<String, Any?>) -> Unit) {
            val updates = linkedMapOf<String, Any?>()
            block(updates)
            prefs.edit().apply {
                updates.forEach { (k, v) ->
                    when (v) {
                        null -> remove(k)
                        is Boolean -> putBoolean(k, v)
                        is String -> putString(k, v)
                    }
                }
            }.apply()
        }

        override fun registerListener(listener: () -> Unit): Any {
            val spListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                listener()
            }
            prefs.registerOnSharedPreferenceChangeListener(spListener)
            return spListener
        }

        override fun unregisterListener(token: Any?) {
            val spListener = token as? SharedPreferences.OnSharedPreferenceChangeListener ?: return
            prefs.unregisterOnSharedPreferenceChangeListener(spListener)
        }
    }

    internal class InMemoryPreferenceStore(
        private val map: MutableMap<String, Any?> = linkedMapOf()
    ) : PreferenceStore {
        override fun getString(key: String, default: String?): String? = map[key] as? String ?: default

        override fun getBoolean(key: String, default: Boolean): Boolean = map[key] as? Boolean ?: default

        override fun edit(block: (MutableMap<String, Any?>) -> Unit) {
            val updates = linkedMapOf<String, Any?>()
            block(updates)
            updates.forEach { (k, v) ->
                if (v == null) map.remove(k) else map[k] = v
            }
            val snapshot = synchronized(sharedListenersByMap) {
                sharedListenersByMap[map]?.toList().orEmpty()
            }
            snapshot.forEach { it() }
        }

        override fun registerListener(listener: () -> Unit): Any {
            synchronized(sharedListenersByMap) {
                val list = sharedListenersByMap.getOrPut(map) { mutableListOf() }
                list.add(listener)
            }
            return listener
        }

        override fun unregisterListener(token: Any?) {
            if (token == null) return
            synchronized(sharedListenersByMap) {
                val list = sharedListenersByMap[map] ?: return
                val iter = list.iterator()
                while (iter.hasNext()) {
                    if (iter.next() === token) {
                        iter.remove()
                    }
                }
                if (list.isEmpty()) {
                    sharedListenersByMap.remove(map)
                }
            }
        }

        companion object {
            private val sharedListenersByMap =
                IdentityHashMap<MutableMap<String, Any?>, MutableList<() -> Unit>>()
        }
    }

    enum class ShortcutPreset(val storageValue: String) {
        ALT_P("ALT_P"),
        CTRL_ALT_P("CTRL_ALT_P"),
        CUSTOM("CUSTOM");

        companion object {
            fun fromStorage(raw: String?): ShortcutPreset {
                return entries.firstOrNull { it.storageValue == raw } ?: ALT_P
            }
        }
    }

    enum class ConflictSeverity {
        NONE,
        ADVISORY,
        HIGH
    }

    enum class KeyHandleOutcome {
        NOT_HANDLED,
        TRIGGERED_TOGGLE,
        CONSUMED_REPEAT
    }

    data class ShortcutCombo(
        val ctrl: Boolean = false,
        val alt: Boolean = false,
        val shift: Boolean = false,
        val keyCode: Int
    ) {
        val hasAnyModifier: Boolean
            get() = ctrl || alt || shift

        val modifierMask: Int
            get() = (if (ctrl) MOD_CTRL else 0) or
                (if (alt) MOD_ALT else 0) or
                (if (shift) MOD_SHIFT else 0)

        fun matches(
            keyCode: Int,
            ctrlPressed: Boolean,
            altPressed: Boolean,
            shiftPressed: Boolean,
            metaPressed: Boolean
        ): Boolean {
            return !metaPressed &&
                this.keyCode == keyCode &&
                this.ctrl == ctrlPressed &&
                this.alt == altPressed &&
                this.shift == shiftPressed
        }

        fun formatDisplayLabel(): String {
            val parts = mutableListOf<String>()
            if (ctrl) parts.add("Ctrl")
            if (alt) parts.add("Alt")
            if (shift) parts.add("Shift")
            parts.add(formatKeyCodeName(keyCode))
            return parts.joinToString(" + ")
        }

        fun toStorageString(): String {
            val parts = mutableListOf<String>()
            if (ctrl) parts.add("CTRL")
            if (alt) parts.add("ALT")
            if (shift) parts.add("SHIFT")
            parts.add(keyCodeToToken(keyCode))
            return parts.joinToString("+")
        }

        companion object {
            fun fromStorageString(raw: String?): ShortcutCombo? {
                if (raw.isNullOrBlank()) return null
                val tokens = raw.split("+").map { it.trim() }.filter { it.isNotEmpty() }
                if (tokens.isEmpty()) return null
                var ctrl = false
                var alt = false
                var shift = false
                var keyCode: Int? = null
                for (token in tokens) {
                    when (token.uppercase()) {
                        "CTRL" -> ctrl = true
                        "ALT" -> alt = true
                        "SHIFT" -> shift = true
                        else -> keyCode = tokenToKeyCode(token) ?: return null
                    }
                }
                val resolvedKey = keyCode ?: return null
                return ShortcutCombo(ctrl = ctrl, alt = alt, shift = shift, keyCode = resolvedKey)
            }
        }
    }

    data class ShortcutKeySnapshot(
        val keyCode: Int,
        val ctrlPressed: Boolean = false,
        val altPressed: Boolean = false,
        val shiftPressed: Boolean = false,
        val metaPressed: Boolean = false,
        val repeatCount: Int = 0,
        val isPhysicalKeyboard: Boolean = true
    )

    data class ShortcutConflict(
        val severity: ConflictSeverity,
        val commonAction: String,
        val warningMessage: String
    )

    sealed interface ValidationResult {
        data class Valid(
            val combo: ShortcutCombo,
            val conflict: ShortcutConflict? = null
        ) : ValidationResult

        data class Invalid(
            val reason: String
        ) : ValidationResult
    }

    data class ShortcutPreferences(
        val shortcutEnabled: Boolean = true,
        val preset: ShortcutPreset = ShortcutPreset.ALT_P,
        val customCombo: ShortcutCombo? = null,
        val customShortcutEnabled: Boolean = false
    ) {
        fun activeCombo(): ShortcutCombo? {
            if (!shortcutEnabled) return null
            return when (preset) {
                ShortcutPreset.ALT_P -> ALT_P_COMBO
                ShortcutPreset.CTRL_ALT_P -> CTRL_ALT_P_COMBO
                ShortcutPreset.CUSTOM -> if (customShortcutEnabled) customCombo else null
            }
        }

        fun activeDisplayLabel(): String {
            if (!shortcutEnabled) return "Disabled"
            return activeCombo()?.formatDisplayLabel() ?: "Custom (Not Set)"
        }
    }

    private var currentPreferences: ShortcutPreferences = loadUserPreferences()
    private var prefListenerToken: Any? = null
    private var externalChangeListener: (() -> Unit)? = null
    private var trackedModifiers: Int = 0
    private var activeTriggerKeyCode: Int? = null

    fun startListening(onPreferencesUpdated: (() -> Unit)? = null) {
        stopListening()
        externalChangeListener = onPreferencesUpdated
        currentPreferences = loadUserPreferences()
        prefListenerToken = store.registerListener {
            currentPreferences = loadUserPreferences()
            resetTransientKeyState()
            externalChangeListener?.invoke()
        }
    }

    fun stopListening() {
        store.unregisterListener(prefListenerToken)
        prefListenerToken = null
        externalChangeListener = null
    }

    fun loadUserPreferences(): ShortcutPreferences {
        val enabled = store.getBoolean(KEY_SHORTCUT_ENABLED, true)
        val preset = ShortcutPreset.fromStorage(store.getString(KEY_SHORTCUT_PRESET, ShortcutPreset.ALT_P.storageValue))
        val customCombo = ShortcutCombo.fromStorageString(store.getString(KEY_CUSTOM_SHORTCUT_COMBO, null))
        val customEnabled = store.getBoolean(
            KEY_CUSTOM_SHORTCUT_ENABLED,
            preset == ShortcutPreset.CUSTOM && customCombo != null
        )
        val loaded = ShortcutPreferences(
            shortcutEnabled = enabled,
            preset = preset,
            customCombo = customCombo,
            customShortcutEnabled = customEnabled
        )
        currentPreferences = loaded
        return loaded
    }

    fun getCurrentPreferences(): ShortcutPreferences = currentPreferences

    fun saveShortcutPreference(
        preset: ShortcutPreset = currentPreferences.preset,
        customCombo: ShortcutCombo? = currentPreferences.customCombo,
        customShortcutEnabled: Boolean = (preset == ShortcutPreset.CUSTOM && customCombo != null),
        shortcutEnabled: Boolean = currentPreferences.shortcutEnabled
    ) {
        store.edit { map ->
            map[KEY_SHORTCUT_ENABLED] = shortcutEnabled
            map[KEY_SHORTCUT_PRESET] = preset.storageValue
            if (customCombo != null) {
                map[KEY_CUSTOM_SHORTCUT_COMBO] = customCombo.toStorageString()
            } else {
                map[KEY_CUSTOM_SHORTCUT_COMBO] = null
            }
            map[KEY_CUSTOM_SHORTCUT_ENABLED] = customShortcutEnabled
        }
        currentPreferences = loadUserPreferences()
        resetTransientKeyState()
    }

    fun setShortcutEnabled(enabled: Boolean) {
        saveShortcutPreference(
            preset = currentPreferences.preset,
            customCombo = currentPreferences.customCombo,
            customShortcutEnabled = currentPreferences.customShortcutEnabled,
            shortcutEnabled = enabled
        )
    }

    fun savePresetSelection(preset: ShortcutPreset) {
        val customEnabled = preset == ShortcutPreset.CUSTOM && currentPreferences.customCombo != null
        saveShortcutPreference(
            preset = preset,
            customCombo = currentPreferences.customCombo,
            customShortcutEnabled = customEnabled,
            shortcutEnabled = currentPreferences.shortcutEnabled
        )
    }

    fun saveCustomShortcut(combo: ShortcutCombo): ValidationResult {
        val validation = validateCustomShortcut(combo)
        if (validation is ValidationResult.Invalid) {
            return validation
        }
        saveShortcutPreference(
            preset = ShortcutPreset.CUSTOM,
            customCombo = combo,
            customShortcutEnabled = true,
            shortcutEnabled = currentPreferences.shortcutEnabled
        )
        return validation
    }

    fun resetToDefault() {
        store.edit { map ->
            map[KEY_SHORTCUT_ENABLED] = true
            map[KEY_SHORTCUT_PRESET] = ShortcutPreset.ALT_P.storageValue
            map[KEY_CUSTOM_SHORTCUT_ENABLED] = false
            map[KEY_CUSTOM_SHORTCUT_COMBO] = null
        }
        currentPreferences = loadUserPreferences()
        resetTransientKeyState()
    }

    fun validateCustomShortcut(combo: ShortcutCombo?): ValidationResult {
        return validateShortcutCombo(combo)
    }

    /**
     * Evaluates a hardware KeyEvent on ACTION_DOWN.
     * Returns true ONLY on the initial non-repeat press that toggles the keyboard language.
     * For full IME event consumption (including blocking key-repeat leaks while held),
     * use [handlePhysicalKeyDown].
     */
    fun detectShortcut(keyCode: Int, event: KeyEvent?): Boolean {
        return handlePhysicalKeyDown(keyCode, event) == KeyHandleOutcome.TRIGGERED_TOGGLE
    }

    fun detectShortcut(snapshot: ShortcutKeySnapshot): Boolean {
        return handlePhysicalKeyDown(snapshot) == KeyHandleOutcome.TRIGGERED_TOGGLE
    }

    fun handlePhysicalKeyDown(keyCode: Int, event: KeyEvent?): KeyHandleOutcome {
        if (event == null) return KeyHandleOutcome.NOT_HANDLED
        if (!physicalEventChecker(event)) return KeyHandleOutcome.NOT_HANDLED
        syncModifiersFromKeyEvent(event, keyCode, isKeyDown = true)
        return handlePhysicalKeyDown(
            ShortcutKeySnapshot(
                keyCode = keyCode,
                ctrlPressed = event.isCtrlPressed,
                altPressed = event.isAltPressed,
                shiftPressed = event.isShiftPressed,
                metaPressed = event.isMetaPressed,
                repeatCount = event.repeatCount,
                isPhysicalKeyboard = true
            )
        )
    }

    fun handlePhysicalKeyDown(snapshot: ShortcutKeySnapshot): KeyHandleOutcome {
        if (!snapshot.isPhysicalKeyboard) return KeyHandleOutcome.NOT_HANDLED

        val modifierBit = modifierBitForKeyCode(snapshot.keyCode)
        if (modifierBit != 0) {
            trackedModifiers = trackedModifiers or modifierBit
            return KeyHandleOutcome.NOT_HANDLED
        }

        // Prevent repeated toggles while user holds down the trigger key.
        if (activeTriggerKeyCode == snapshot.keyCode) {
            return KeyHandleOutcome.CONSUMED_REPEAT
        }

        val activeCombo = currentPreferences.activeCombo() ?: return KeyHandleOutcome.NOT_HANDLED

        val effectiveCtrl = snapshot.ctrlPressed || (trackedModifiers and MOD_CTRL) != 0
        val effectiveAlt = snapshot.altPressed || (trackedModifiers and MOD_ALT) != 0
        val effectiveShift = snapshot.shiftPressed || (trackedModifiers and MOD_SHIFT) != 0

        if (!activeCombo.matches(
                keyCode = snapshot.keyCode,
                ctrlPressed = effectiveCtrl,
                altPressed = effectiveAlt,
                shiftPressed = effectiveShift,
                metaPressed = snapshot.metaPressed
            )
        ) {
            return KeyHandleOutcome.NOT_HANDLED
        }

        if (snapshot.repeatCount > 0) {
            activeTriggerKeyCode = snapshot.keyCode
            return KeyHandleOutcome.CONSUMED_REPEAT
        }

        activeTriggerKeyCode = snapshot.keyCode
        onLanguageToggleRequested?.invoke()
        return KeyHandleOutcome.TRIGGERED_TOGGLE
    }

    fun handlePhysicalKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return false
        if (!physicalEventChecker(event)) return false
        syncModifiersFromKeyEvent(event, keyCode, isKeyDown = false)
        return handlePhysicalKeyUp(
            ShortcutKeySnapshot(
                keyCode = keyCode,
                ctrlPressed = event.isCtrlPressed,
                altPressed = event.isAltPressed,
                shiftPressed = event.isShiftPressed,
                metaPressed = event.isMetaPressed,
                repeatCount = event.repeatCount,
                isPhysicalKeyboard = true
            )
        )
    }

    private fun syncModifiersFromKeyEvent(event: KeyEvent, keyCode: Int, isKeyDown: Boolean) {
        var mask = 0
        if (event.isCtrlPressed) mask = mask or MOD_CTRL
        if (event.isAltPressed) mask = mask or MOD_ALT
        if (event.isShiftPressed) mask = mask or MOD_SHIFT
        val keyMod = modifierBitForKeyCode(keyCode)
        if (keyMod != 0 && !isKeyDown) {
            mask = mask and keyMod.inv()
        }
        trackedModifiers = mask
    }

    fun handlePhysicalKeyUp(snapshot: ShortcutKeySnapshot): Boolean {
        if (!snapshot.isPhysicalKeyboard) return false

        val modifierBit = modifierBitForKeyCode(snapshot.keyCode)
        if (modifierBit != 0) {
            trackedModifiers = trackedModifiers and modifierBit.inv()
            val activeCombo = currentPreferences.activeCombo()
            if (activeCombo != null && (activeCombo.modifierMask and modifierBit) != 0) {
                activeTriggerKeyCode = null
            }
            return false
        }

        if (activeTriggerKeyCode == snapshot.keyCode) {
            activeTriggerKeyCode = null
            return true
        }
        return false
    }

    fun resetTransientKeyState() {
        trackedModifiers = 0
        activeTriggerKeyCode = null
    }

    fun isTrackedModifierDown(modifierBit: Int): Boolean = (trackedModifiers and modifierBit) != 0

    companion object {
        const val PREFS_NAME = "probhat_feri_shortcut_prefs"
        const val KEY_SHORTCUT_PRESET = "shortcut_preset"
        const val KEY_CUSTOM_SHORTCUT_COMBO = "custom_shortcut_combo"
        const val KEY_CUSTOM_SHORTCUT_ENABLED = "custom_shortcut_enabled"
        const val KEY_SHORTCUT_ENABLED = "shortcut_enabled"

        const val MOD_CTRL = 1 shl 0
        const val MOD_ALT = 1 shl 1
        const val MOD_SHIFT = 1 shl 2

        val ALT_P_COMBO = ShortcutCombo(alt = true, keyCode = KeyEvent.KEYCODE_P)
        val CTRL_ALT_P_COMBO = ShortcutCombo(ctrl = true, alt = true, keyCode = KeyEvent.KEYCODE_P)

        private val MODIFIER_KEY_CODES = setOf(
            KeyEvent.KEYCODE_CTRL_LEFT,
            KeyEvent.KEYCODE_CTRL_RIGHT,
            KeyEvent.KEYCODE_ALT_LEFT,
            KeyEvent.KEYCODE_ALT_RIGHT,
            KeyEvent.KEYCODE_SHIFT_LEFT,
            KeyEvent.KEYCODE_SHIFT_RIGHT,
            KeyEvent.KEYCODE_META_LEFT,
            KeyEvent.KEYCODE_META_RIGHT,
            KeyEvent.KEYCODE_CAPS_LOCK,
            KeyEvent.KEYCODE_NUM_LOCK,
            KeyEvent.KEYCODE_SCROLL_LOCK,
            KeyEvent.KEYCODE_FUNCTION,
            KeyEvent.KEYCODE_SYM
        )

        private val UNSUPPORTED_SYSTEM_KEY_CODES = setOf(
            KeyEvent.KEYCODE_UNKNOWN,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_CALL,
            KeyEvent.KEYCODE_ENDCALL,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_SEARCH,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MUTE,
            KeyEvent.KEYCODE_BRIGHTNESS_DOWN,
            KeyEvent.KEYCODE_BRIGHTNESS_UP,
            KeyEvent.KEYCODE_SLEEP,
            KeyEvent.KEYCODE_WAKEUP
        )

        private data class ReservedConflictSpec(
            val combo: ShortcutCombo,
            val severity: ConflictSeverity,
            val commonAction: String
        )

        private val RESERVED_CONFLICTS = listOf(
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_C), ConflictSeverity.HIGH, "Copy"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_V), ConflictSeverity.HIGH, "Paste"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_X), ConflictSeverity.HIGH, "Cut"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_A), ConflictSeverity.HIGH, "Select All"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_Z), ConflictSeverity.HIGH, "Undo"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_Y), ConflictSeverity.HIGH, "Redo"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_S), ConflictSeverity.HIGH, "Save"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_P), ConflictSeverity.HIGH, "Print"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_N), ConflictSeverity.HIGH, "New"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_O), ConflictSeverity.HIGH, "Open"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_T), ConflictSeverity.HIGH, "New Tab"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_W), ConflictSeverity.HIGH, "Close Tab"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_F), ConflictSeverity.HIGH, "Find"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_R), ConflictSeverity.HIGH, "Reload"),
            ReservedConflictSpec(ShortcutCombo(alt = true, keyCode = KeyEvent.KEYCODE_TAB), ConflictSeverity.HIGH, "Switch Apps"),
            ReservedConflictSpec(ShortcutCombo(alt = true, keyCode = KeyEvent.KEYCODE_F4), ConflictSeverity.HIGH, "Close Window"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_Z), ConflictSeverity.HIGH, "Redo"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_T), ConflictSeverity.HIGH, "Reopen Tab"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_N), ConflictSeverity.HIGH, "New Window"),
            ReservedConflictSpec(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_SPACE), ConflictSeverity.ADVISORY, "Android System Input Switcher / Editor Autocomplete"),
            ReservedConflictSpec(ShortcutCombo(alt = true, keyCode = KeyEvent.KEYCODE_SPACE), ConflictSeverity.ADVISORY, "Window / Input Menu")
        )

        private val KEY_TOKEN_TABLE: List<Pair<Int, String>> = buildList {
            for (i in 0..25) {
                add((KeyEvent.KEYCODE_A + i) to "KEYCODE_${('A'.code + i).toChar()}")
            }
            for (i in 0..9) {
                add((KeyEvent.KEYCODE_0 + i) to "KEYCODE_$i")
            }
            for (i in 0..11) {
                add((KeyEvent.KEYCODE_F1 + i) to "KEYCODE_F${i + 1}")
            }
            add(KeyEvent.KEYCODE_SPACE to "KEYCODE_SPACE")
            add(KeyEvent.KEYCODE_TAB to "KEYCODE_TAB")
            add(KeyEvent.KEYCODE_ENTER to "KEYCODE_ENTER")
            add(KeyEvent.KEYCODE_DEL to "KEYCODE_DEL")
            add(KeyEvent.KEYCODE_FORWARD_DEL to "KEYCODE_FORWARD_DEL")
            add(KeyEvent.KEYCODE_ESCAPE to "KEYCODE_ESCAPE")
            add(KeyEvent.KEYCODE_GRAVE to "KEYCODE_GRAVE")
            add(KeyEvent.KEYCODE_MINUS to "KEYCODE_MINUS")
            add(KeyEvent.KEYCODE_EQUALS to "KEYCODE_EQUALS")
            add(KeyEvent.KEYCODE_LEFT_BRACKET to "KEYCODE_LEFT_BRACKET")
            add(KeyEvent.KEYCODE_RIGHT_BRACKET to "KEYCODE_RIGHT_BRACKET")
            add(KeyEvent.KEYCODE_BACKSLASH to "KEYCODE_BACKSLASH")
            add(KeyEvent.KEYCODE_SEMICOLON to "KEYCODE_SEMICOLON")
            add(KeyEvent.KEYCODE_APOSTROPHE to "KEYCODE_APOSTROPHE")
            add(KeyEvent.KEYCODE_COMMA to "KEYCODE_COMMA")
            add(KeyEvent.KEYCODE_PERIOD to "KEYCODE_PERIOD")
            add(KeyEvent.KEYCODE_SLASH to "KEYCODE_SLASH")
            add(KeyEvent.KEYCODE_DPAD_UP to "KEYCODE_DPAD_UP")
            add(KeyEvent.KEYCODE_DPAD_DOWN to "KEYCODE_DPAD_DOWN")
            add(KeyEvent.KEYCODE_DPAD_LEFT to "KEYCODE_DPAD_LEFT")
            add(KeyEvent.KEYCODE_DPAD_RIGHT to "KEYCODE_DPAD_RIGHT")
            add(KeyEvent.KEYCODE_MOVE_HOME to "KEYCODE_MOVE_HOME")
            add(KeyEvent.KEYCODE_MOVE_END to "KEYCODE_MOVE_END")
            add(KeyEvent.KEYCODE_PAGE_UP to "KEYCODE_PAGE_UP")
            add(KeyEvent.KEYCODE_PAGE_DOWN to "KEYCODE_PAGE_DOWN")
            add(KeyEvent.KEYCODE_INSERT to "KEYCODE_INSERT")
        }

        private val CODE_TO_TOKEN = KEY_TOKEN_TABLE.toMap()
        private val TOKEN_TO_CODE = KEY_TOKEN_TABLE.associate { it.second to it.first }

        fun defaultIsPhysicalKeyEvent(event: KeyEvent): Boolean {
            if ((event.flags and KeyEvent.FLAG_SOFT_KEYBOARD) != 0) return false
            if (event.deviceId <= 0 || event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
            if ((event.source and InputDevice.SOURCE_KEYBOARD) != InputDevice.SOURCE_KEYBOARD) return false
            val device = event.device ?: InputDevice.getDevice(event.deviceId) ?: return false
            if (device.isVirtual) return false
            return device.supportsSource(InputDevice.SOURCE_KEYBOARD)
        }

        fun isModifierKey(keyCode: Int): Boolean = keyCode in MODIFIER_KEY_CODES

        fun modifierBitForKeyCode(keyCode: Int): Int = when (keyCode) {
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> MOD_CTRL
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> MOD_ALT
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> MOD_SHIFT
            else -> 0
        }

        fun captureCandidateFromKeyEvent(event: KeyEvent): ShortcutCombo? {
            if (!defaultIsPhysicalKeyEvent(event)) return null
            if (event.isMetaPressed) return null
            return ShortcutCombo(
                ctrl = event.isCtrlPressed,
                alt = event.isAltPressed,
                shift = event.isShiftPressed,
                keyCode = event.keyCode
            )
        }

        fun validateShortcutCombo(combo: ShortcutCombo?): ValidationResult {
            if (combo == null || combo.keyCode == KeyEvent.KEYCODE_UNKNOWN) {
                return ValidationResult.Invalid("দয়া করে একটি Physical Keyboard কী কম্বিনেশন চাপুন।")
            }
            if (isModifierKey(combo.keyCode)) {
                return ValidationResult.Invalid("শুধু Ctrl, Alt বা Shift গ্রহণযোগ্য নয় — সাথে একটি মূল কী (যেমন P, L, Space) চাপুন।")
            }
            if (combo.keyCode in UNSUPPORTED_SYSTEM_KEY_CODES) {
                return ValidationResult.Invalid("এই সিস্টেম/মিডিয়া কী-টি শর্টকাট হিসেবে সংরক্ষণ করা যাবে না।")
            }
            if (!combo.hasAnyModifier) {
                return ValidationResult.Invalid("অবৈধ শর্টকাট: অন্তত একটি Modifier Key (Ctrl, Alt বা Shift) থাকতে হবে।")
            }
            if (combo.shift && !combo.ctrl && !combo.alt && isTypingInterferingKey(combo.keyCode)) {
                return ValidationResult.Invalid(
                    "শুধু Shift + ${formatKeyCodeName(combo.keyCode)} সাধারণ টাইপিংয়ের সাথে সংঘর্ষ করবে। অনুগ্রহ করে Ctrl বা Alt যোগ করুন।"
                )
            }

            val conflict = detectPotentialConflict(combo)
            return ValidationResult.Valid(combo = combo, conflict = conflict)
        }

        fun detectPotentialConflict(combo: ShortcutCombo): ShortcutConflict? {
            RESERVED_CONFLICTS.firstOrNull { it.combo == combo }?.let { spec ->
                return ShortcutConflict(
                    severity = spec.severity,
                    commonAction = spec.commonAction,
                    warningMessage = "${combo.formatDisplayLabel()} সাধারণত \"${spec.commonAction}\" শর্টকাট হিসেবে ব্যবহৃত হয়। এই কম্বিনেশন ব্যবহার করলে অ্যাপ বা ব্রাউজারের সাধারণ ${spec.commonAction} কাজের সাথে সংঘর্ষ হতে পারে।"
                )
            }
            if (combo.ctrl && !combo.alt && !combo.shift && combo.keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
                return ShortcutConflict(
                    severity = ConflictSeverity.ADVISORY,
                    commonAction = "App / Editor Shortcut",
                    warningMessage = "${combo.formatDisplayLabel()} অনেক অ্যাপ বা টেক্সট এডিটরে বিশেষ শর্টকাট হিসেবে ব্যবহৃত হতে পারে। অ্যাপ আগে এটি গ্রহণ করলে IME টগল নাও হতে পারে।"
                )
            }
            if (combo == ALT_P_COMBO || combo == CTRL_ALT_P_COMBO) {
                return ShortcutConflict(
                    severity = ConflictSeverity.ADVISORY,
                    commonAction = "Browser / System App Shortcut",
                    warningMessage = "${combo.formatDisplayLabel()} বেশিরভাগ ক্ষেত্রে কার্যকর হলেও কিছু ব্রাউজার, রিমোট ডেস্কটপ বা Android সিস্টেম শর্টকাটের সাথে সম্ভাব্য সংঘর্ষ হতে পারে।"
                )
            }
            return null
        }

        fun isTypingInterferingKey(keyCode: Int): Boolean {
            if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) return true
            if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) return true
            return keyCode in setOf(
                KeyEvent.KEYCODE_SPACE,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_DEL,
                KeyEvent.KEYCODE_TAB,
                KeyEvent.KEYCODE_GRAVE,
                KeyEvent.KEYCODE_MINUS,
                KeyEvent.KEYCODE_EQUALS,
                KeyEvent.KEYCODE_LEFT_BRACKET,
                KeyEvent.KEYCODE_RIGHT_BRACKET,
                KeyEvent.KEYCODE_BACKSLASH,
                KeyEvent.KEYCODE_SEMICOLON,
                KeyEvent.KEYCODE_APOSTROPHE,
                KeyEvent.KEYCODE_COMMA,
                KeyEvent.KEYCODE_PERIOD,
                KeyEvent.KEYCODE_SLASH
            )
        }

        fun keyCodeToToken(keyCode: Int): String {
            CODE_TO_TOKEN[keyCode]?.let { return it }
            val androidName = runCatching { KeyEvent.keyCodeToString(keyCode) }
                .getOrNull()
                ?.takeIf { it.startsWith("KEYCODE_") }
            return androidName ?: "KEYCODE_$keyCode"
        }

        fun tokenToKeyCode(token: String): Int? {
            val normalized = token.trim().uppercase()
            TOKEN_TO_CODE[normalized]?.let { return it }
            val androidParsed = runCatching { KeyEvent.keyCodeFromString(normalized) }.getOrNull()
            if (androidParsed != null && androidParsed != KeyEvent.KEYCODE_UNKNOWN) {
                return androidParsed
            }
            val numericSuffix = normalized.removePrefix("KEYCODE_").toIntOrNull()
            return numericSuffix?.takeIf { it > 0 }
        }

        fun formatKeyCodeName(keyCode: Int): String {
            if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
                return ('A'.code + (keyCode - KeyEvent.KEYCODE_A)).toChar().toString()
            }
            if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
                return ('0'.code + (keyCode - KeyEvent.KEYCODE_0)).toChar().toString()
            }
            if (keyCode in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12) {
                return "F${keyCode - KeyEvent.KEYCODE_F1 + 1}"
            }
            return when (keyCode) {
                KeyEvent.KEYCODE_SPACE -> "Space"
                KeyEvent.KEYCODE_TAB -> "Tab"
                KeyEvent.KEYCODE_ENTER -> "Enter"
                KeyEvent.KEYCODE_DEL -> "Backspace"
                KeyEvent.KEYCODE_FORWARD_DEL -> "Delete"
                KeyEvent.KEYCODE_ESCAPE -> "Esc"
                KeyEvent.KEYCODE_GRAVE -> "`"
                KeyEvent.KEYCODE_MINUS -> "-"
                KeyEvent.KEYCODE_EQUALS -> "="
                KeyEvent.KEYCODE_LEFT_BRACKET -> "["
                KeyEvent.KEYCODE_RIGHT_BRACKET -> "]"
                KeyEvent.KEYCODE_BACKSLASH -> "\\"
                KeyEvent.KEYCODE_SEMICOLON -> ";"
                KeyEvent.KEYCODE_APOSTROPHE -> "'"
                KeyEvent.KEYCODE_COMMA -> ","
                KeyEvent.KEYCODE_PERIOD -> "."
                KeyEvent.KEYCODE_SLASH -> "/"
                KeyEvent.KEYCODE_DPAD_UP -> "Up"
                KeyEvent.KEYCODE_DPAD_DOWN -> "Down"
                KeyEvent.KEYCODE_DPAD_LEFT -> "Left"
                KeyEvent.KEYCODE_DPAD_RIGHT -> "Right"
                KeyEvent.KEYCODE_MOVE_HOME -> "Home"
                KeyEvent.KEYCODE_MOVE_END -> "End"
                KeyEvent.KEYCODE_PAGE_UP -> "Page Up"
                KeyEvent.KEYCODE_PAGE_DOWN -> "Page Down"
                KeyEvent.KEYCODE_INSERT -> "Insert"
                else -> keyCodeToToken(keyCode)
                    .removePrefix("KEYCODE_")
                    .lowercase()
                    .replace('_', ' ')
                    .replaceFirstChar { it.uppercase() }
            }
        }
    }
}
