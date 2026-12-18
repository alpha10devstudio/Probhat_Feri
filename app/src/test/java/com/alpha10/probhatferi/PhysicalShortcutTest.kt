package com.alpha10.probhatferi

import android.view.KeyEvent
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.LanguageOrder
import com.alpha10.probhatferi.ime.ShortcutManager
import com.alpha10.probhatferi.ime.ShortcutManager.ConflictSeverity
import com.alpha10.probhatferi.ime.ShortcutManager.KeyHandleOutcome
import com.alpha10.probhatferi.ime.ShortcutManager.ShortcutCombo
import com.alpha10.probhatferi.ime.ShortcutManager.ShortcutKeySnapshot
import com.alpha10.probhatferi.ime.ShortcutManager.ShortcutPreset
import com.alpha10.probhatferi.ime.ShortcutManager.ValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated JVM unit tests + Hardware Verification Matrix for Probhat Feri's
 * Physical Keyboard Language Switching Shortcut system.
 *
 * Manual Physical Hardware Testing Matrix (Bluetooth, USB OTG, Wired USB, API 21+):
 * 1. Fresh Install Default: Connect Bluetooth/USB OTG keyboard -> press Alt + P -> toggles Bangla <-> English.
 * 2. Preset B: Settings -> Typing -> Physical Keyboard Shortcut -> select Ctrl + Alt + P -> press Ctrl + Alt + P -> toggles; Alt + P no longer toggles.
 * 3. Custom Valid: Select Custom Shortcut -> tap Record Custom Shortcut -> press Ctrl + L -> save -> Ctrl + L toggles immediately without IME restart.
 * 4. Edit Custom: Tap Change Custom Shortcut -> press Alt + Shift + Space -> Ctrl + L stops toggling, Alt + Shift + Space toggles.
 * 5. Invalid Rejection: Try recording Shift + A or modifier-only Ctrl or bare P -> dialog blocks saving with clear error reason.
 * 6. Conflict Warning: Try recording Ctrl + C / Ctrl + V -> dialog displays high-severity conflict warning before saving.
 * 7. Standard App Shortcuts: With Alt + P active, press Ctrl + C, Ctrl + V, Ctrl + X, Ctrl + A, Ctrl + Z -> editor copy/paste/undo work normally.
 * 8. Key Repeat: Hold Alt + P for 2+ seconds -> toggles ONLY once per physical press until key release.
 * 9. On-Screen Touch Isolation: Tap virtual keyboard keys while hardware keyboard connected -> physical shortcut logic never blocks touch typing.
 * 10. Panel Preservation: Open Emoji / Clipboard / Number panel on IME and press Alt + P -> active panel mode stays intact while Spacebar label updates.
 * 11. Toggle Disable / Re-enable: Turn off Enable Physical Keyboard Shortcut -> Alt + P inserts nothing/does not switch language; turn on -> works immediately.
 * 12. Reset to Default: Tap Reset to Default -> restores Alt + P (Default) and clears custom selection immediately.
 */
class PhysicalShortcutTest {

    private fun nextLanguageInCycle(
        current: KeyboardLanguage,
        order: LanguageOrder = LanguageOrder.BENGALI_FIRST
    ): KeyboardLanguage {
        val sequence = order.sequence
        val idx = sequence.indexOf(current)
        return if (idx >= 0) sequence[(idx + 1) % sequence.size] else sequence.first()
    }

    @Test
    fun scenario01_defaultOptionAAltPTogglesBanglaAndEnglishBothDirections() {
        val store = mutableMapOf<String, Any?>()
        var currentLang = KeyboardLanguage.BENGALI
        var toggleCount = 0
        val manager = ShortcutManager(store) {
            toggleCount++
            currentLang = nextLanguageInCycle(currentLang)
        }

        val prefs = manager.loadUserPreferences()
        assertTrue(prefs.shortcutEnabled)
        assertEquals(ShortcutPreset.ALT_P, prefs.preset)
        assertEquals(ShortcutManager.ALT_P_COMBO, prefs.activeCombo())
        assertEquals("Alt + P", prefs.activeDisplayLabel())

        // Bangla -> English
        val first = manager.handlePhysicalKeyDown(
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true)
        )
        assertEquals(KeyHandleOutcome.TRIGGERED_TOGGLE, first)
        assertEquals(KeyboardLanguage.ENGLISH, currentLang)
        assertTrue(
            manager.handlePhysicalKeyUp(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true)
            )
        )

        // English -> Bangla
        val second = manager.handlePhysicalKeyDown(
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true)
        )
        assertEquals(KeyHandleOutcome.TRIGGERED_TOGGLE, second)
        assertEquals(KeyboardLanguage.BENGALI, currentLang)
        assertEquals(2, toggleCount)
    }

    @Test
    fun scenario02_optionBCtrlAltPTogglesAndAltPIsIgnored() {
        val store = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val manager = ShortcutManager(store) { toggleCount++ }

        manager.savePresetSelection(ShortcutPreset.CTRL_ALT_P)
        assertEquals("CTRL_ALT_P", store[ShortcutManager.KEY_SHORTCUT_PRESET])
        assertEquals(ShortcutManager.CTRL_ALT_P_COMBO, manager.getCurrentPreferences().activeCombo())

        // Alt + P alone must NOT trigger Option B
        val altOnly = manager.handlePhysicalKeyDown(
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true)
        )
        assertEquals(KeyHandleOutcome.NOT_HANDLED, altOnly)
        assertEquals(0, toggleCount)

        // Ctrl + Alt + P triggers Option B
        val ctrlAltP = manager.handlePhysicalKeyDown(
            ShortcutKeySnapshot(
                keyCode = KeyEvent.KEYCODE_P,
                ctrlPressed = true,
                altPressed = true
            )
        )
        assertEquals(KeyHandleOutcome.TRIGGERED_TOGGLE, ctrlAltP)
        assertEquals(1, toggleCount)
    }

    @Test
    fun scenario03_customShortcutSavePersistAndUpdateWorkCleanly() {
        val store = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val manager = ShortcutManager(store) { toggleCount++ }

        val ctrlL = ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_L)
        val saveResult = manager.saveCustomShortcut(ctrlL)
        assertTrue(saveResult is ValidationResult.Valid)

        assertEquals("CUSTOM", store[ShortcutManager.KEY_SHORTCUT_PRESET])
        assertEquals("CTRL+KEYCODE_L", store[ShortcutManager.KEY_CUSTOM_SHORTCUT_COMBO])
        assertEquals(true, store[ShortcutManager.KEY_CUSTOM_SHORTCUT_ENABLED])
        assertEquals(true, store[ShortcutManager.KEY_SHORTCUT_ENABLED])

        assertEquals(
            KeyHandleOutcome.TRIGGERED_TOGGLE,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_L, ctrlPressed = true)
            )
        )
        manager.handlePhysicalKeyUp(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_L, ctrlPressed = true))
        assertEquals(1, toggleCount)

        // Update custom shortcut to Alt + Shift + Space
        val altShiftSpace = ShortcutCombo(alt = true, shift = true, keyCode = KeyEvent.KEYCODE_SPACE)
        assertTrue(manager.saveCustomShortcut(altShiftSpace) is ValidationResult.Valid)

        assertEquals(
            KeyHandleOutcome.NOT_HANDLED,
            manager.handlePhysicalKeyDown(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_L, ctrlPressed = true))
        )
        assertEquals(
            KeyHandleOutcome.TRIGGERED_TOGGLE,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(
                    keyCode = KeyEvent.KEYCODE_SPACE,
                    altPressed = true,
                    shiftPressed = true
                )
            )
        )
        assertEquals(2, toggleCount)
    }

    @Test
    fun scenario04_invalidShortcutsAreRejected() {
        val store = mutableMapOf<String, Any?>()
        val manager = ShortcutManager(store)

        // Null / unknown
        assertTrue(manager.validateCustomShortcut(null) is ValidationResult.Invalid)
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_UNKNOWN)) is ValidationResult.Invalid
        )

        // Modifier-only keys
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_CTRL_LEFT)) is ValidationResult.Invalid
        )
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(alt = true, keyCode = KeyEvent.KEYCODE_ALT_RIGHT)) is ValidationResult.Invalid
        )
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(shift = true, keyCode = KeyEvent.KEYCODE_SHIFT_LEFT)) is ValidationResult.Invalid
        )

        // Single key without modifier
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(keyCode = KeyEvent.KEYCODE_P)) is ValidationResult.Invalid
        )
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(keyCode = KeyEvent.KEYCODE_SPACE)) is ValidationResult.Invalid
        )

        // Shift-only + typing interfering keys
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(shift = true, keyCode = KeyEvent.KEYCODE_A)) is ValidationResult.Invalid
        )
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(shift = true, keyCode = KeyEvent.KEYCODE_SPACE)) is ValidationResult.Invalid
        )
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(shift = true, keyCode = KeyEvent.KEYCODE_1)) is ValidationResult.Invalid
        )

        // System / media keys
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_VOLUME_UP)) is ValidationResult.Invalid
        )
        assertTrue(
            manager.validateCustomShortcut(ShortcutCombo(alt = true, keyCode = KeyEvent.KEYCODE_HOME)) is ValidationResult.Invalid
        )
    }

    @Test
    fun scenario05_reservedAppShortcutsProduceConflictWarnings() {
        val reservedCtrlKeys = listOf(
            KeyEvent.KEYCODE_C,
            KeyEvent.KEYCODE_V,
            KeyEvent.KEYCODE_X,
            KeyEvent.KEYCODE_A,
            KeyEvent.KEYCODE_Z,
            KeyEvent.KEYCODE_Y,
            KeyEvent.KEYCODE_S,
            KeyEvent.KEYCODE_P,
            KeyEvent.KEYCODE_N,
            KeyEvent.KEYCODE_O,
            KeyEvent.KEYCODE_T
        )

        reservedCtrlKeys.forEach { keyCode ->
            val combo = ShortcutCombo(ctrl = true, keyCode = keyCode)
            val result = ShortcutManager.validateShortcutCombo(combo)
            assertTrue("Expected Valid with warning for ${combo.formatDisplayLabel()}", result is ValidationResult.Valid)
            val valid = result as ValidationResult.Valid
            assertNotNull("Expected conflict warning for ${combo.formatDisplayLabel()}", valid.conflict)
            assertEquals(ConflictSeverity.HIGH, valid.conflict?.severity)
        }

        // Advisory conflicts for Ctrl + Space and default presets (never claim 100% conflict-free)
        val ctrlSpaceConflict = ShortcutManager.detectPotentialConflict(
            ShortcutCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_SPACE)
        )
        assertEquals(ConflictSeverity.ADVISORY, ctrlSpaceConflict?.severity)

        val altPConflict = ShortcutManager.detectPotentialConflict(ShortcutManager.ALT_P_COMBO)
        assertEquals(ConflictSeverity.ADVISORY, altPConflict?.severity)

        // Clean custom shortcut like Ctrl + Alt + L has no known reserved conflict
        val ctrlAltLConflict = ShortcutManager.detectPotentialConflict(
            ShortcutCombo(ctrl = true, alt = true, keyCode = KeyEvent.KEYCODE_L)
        )
        assertNull(ctrlAltLConflict)
    }

    @Test
    fun scenario06_liveSharedPreferenceUpdatesApplyWithoutRestart() {
        val sharedStore = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val imeSideManager = ShortcutManager(sharedStore) { toggleCount++ }
        val settingsSideManager = ShortcutManager(sharedStore)

        imeSideManager.startListening()

        // Settings switches preset to Option B -> IME manager receives instant update
        settingsSideManager.savePresetSelection(ShortcutPreset.CTRL_ALT_P)
        assertEquals(ShortcutManager.CTRL_ALT_P_COMBO, imeSideManager.getCurrentPreferences().activeCombo())

        assertEquals(
            KeyHandleOutcome.NOT_HANDLED,
            imeSideManager.handlePhysicalKeyDown(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true))
        )
        assertEquals(
            KeyHandleOutcome.TRIGGERED_TOGGLE,
            imeSideManager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, ctrlPressed = true, altPressed = true)
            )
        )
        assertEquals(1, toggleCount)

        imeSideManager.stopListening()
    }

    @Test
    fun scenario07_standardAppShortcutsAreNeverIntercepted() {
        val store = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val manager = ShortcutManager(store) { toggleCount++ }

        val standardAppShortcuts = listOf(
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_C, ctrlPressed = true),
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_V, ctrlPressed = true),
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_X, ctrlPressed = true),
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_A, ctrlPressed = true),
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_Z, ctrlPressed = true),
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_Y, ctrlPressed = true),
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_S, ctrlPressed = true),
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, ctrlPressed = true)
        )

        standardAppShortcuts.forEach { snapshot ->
            assertEquals(KeyHandleOutcome.NOT_HANDLED, manager.handlePhysicalKeyDown(snapshot))
            assertFalse(manager.detectShortcut(snapshot))
        }
        assertEquals(0, toggleCount)
    }

    @Test
    fun scenario08_keyRepeatAndHoldPreventMultipleToggles() {
        val store = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val manager = ShortcutManager(store) { toggleCount++ }

        // Initial press triggers once
        assertEquals(
            KeyHandleOutcome.TRIGGERED_TOGGLE,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true, repeatCount = 0)
            )
        )
        assertEquals(1, toggleCount)

        // Held key repeat events must NOT trigger another toggle
        assertEquals(
            KeyHandleOutcome.CONSUMED_REPEAT,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true, repeatCount = 1)
            )
        )
        assertEquals(
            KeyHandleOutcome.CONSUMED_REPEAT,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true, repeatCount = 2)
            )
        )
        assertEquals(1, toggleCount)

        // Release key P -> next press toggles cleanly
        assertTrue(
            manager.handlePhysicalKeyUp(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true)
            )
        )
        assertEquals(
            KeyHandleOutcome.TRIGGERED_TOGGLE,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true, repeatCount = 0)
            )
        )
        assertEquals(2, toggleCount)
    }

    @Test
    fun scenario09_nonPhysicalVirtualEventsAreIgnored() {
        val store = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val manager = ShortcutManager(store) { toggleCount++ }

        val virtualEvent = ShortcutKeySnapshot(
            keyCode = KeyEvent.KEYCODE_P,
            altPressed = true,
            isPhysicalKeyboard = false
        )
        assertEquals(KeyHandleOutcome.NOT_HANDLED, manager.handlePhysicalKeyDown(virtualEvent))
        assertFalse(manager.handlePhysicalKeyUp(virtualEvent))
        assertEquals(0, toggleCount)
    }

    @Test
    fun scenario10_sequentialModifierTrackingAndResetPreventStuckKeys() {
        val store = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val manager = ShortcutManager(store) { toggleCount++ }

        // User holds Left Alt first
        assertEquals(
            KeyHandleOutcome.NOT_HANDLED,
            manager.handlePhysicalKeyDown(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_ALT_LEFT))
        )
        assertTrue(manager.isTrackedModifierDown(ShortcutManager.MOD_ALT))

        // Even if snapshot omits altPressed flag, tracked modifier detects Alt + P cleanly
        assertEquals(
            KeyHandleOutcome.TRIGGERED_TOGGLE,
            manager.handlePhysicalKeyDown(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P))
        )
        assertEquals(1, toggleCount)

        // Releasing Alt resets modifier tracking and clears activeTriggerKeyCode
        manager.handlePhysicalKeyUp(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_ALT_LEFT))
        assertFalse(manager.isTrackedModifierDown(ShortcutManager.MOD_ALT))

        // Pressing P alone now must NOT toggle
        assertEquals(
            KeyHandleOutcome.NOT_HANDLED,
            manager.handlePhysicalKeyDown(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P))
        )
        assertEquals(1, toggleCount)

        // Transient reset also clears held modifiers (e.g., focus change)
        manager.handlePhysicalKeyDown(ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_CTRL_LEFT))
        assertTrue(manager.isTrackedModifierDown(ShortcutManager.MOD_CTRL))
        manager.resetTransientKeyState()
        assertFalse(manager.isTrackedModifierDown(ShortcutManager.MOD_CTRL))
    }

    @Test
    fun scenario11_disableEnableAndResetToDefaultPreserveConsistency() {
        val store = mutableMapOf<String, Any?>()
        var toggleCount = 0
        val manager = ShortcutManager(store) { toggleCount++ }

        val custom = ShortcutCombo(ctrl = true, alt = true, keyCode = KeyEvent.KEYCODE_K)
        manager.saveCustomShortcut(custom)
        manager.setShortcutEnabled(false)

        assertFalse(manager.getCurrentPreferences().shortcutEnabled)
        assertNull(manager.getCurrentPreferences().activeCombo())
        assertEquals("Disabled", manager.getCurrentPreferences().activeDisplayLabel())
        assertEquals(
            KeyHandleOutcome.NOT_HANDLED,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_K, ctrlPressed = true, altPressed = true)
            )
        )
        assertEquals(0, toggleCount)

        // Re-enable keeps saved custom shortcut intact
        manager.setShortcutEnabled(true)
        assertEquals(custom, manager.getCurrentPreferences().activeCombo())
        assertEquals(
            KeyHandleOutcome.TRIGGERED_TOGGLE,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_K, ctrlPressed = true, altPressed = true)
            )
        )
        manager.handlePhysicalKeyUp(
            ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_K, ctrlPressed = true, altPressed = true)
        )
        assertEquals(1, toggleCount)

        // Reset to Default restores Option A (Alt + P)
        manager.resetToDefault()
        val resetPrefs = manager.getCurrentPreferences()
        assertTrue(resetPrefs.shortcutEnabled)
        assertEquals(ShortcutPreset.ALT_P, resetPrefs.preset)
        assertNull(resetPrefs.customCombo)
        assertFalse(resetPrefs.customShortcutEnabled)
        assertEquals(ShortcutManager.ALT_P_COMBO, resetPrefs.activeCombo())
    }

    @Test
    fun scenario12_storageRoundTripAndMetaKeyExclusion() {
        val combos = listOf(
            ShortcutCombo(alt = true, keyCode = KeyEvent.KEYCODE_P),
            ShortcutCombo(ctrl = true, alt = true, keyCode = KeyEvent.KEYCODE_P),
            ShortcutCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_SPACE),
            ShortcutCombo(ctrl = true, alt = true, keyCode = KeyEvent.KEYCODE_F12)
        )
        combos.forEach { combo ->
            val encoded = combo.toStorageString()
            val decoded = ShortcutCombo.fromStorageString(encoded)
            assertEquals(combo, decoded)
        }

        // Meta + Alt + P must not falsely match Alt + P
        val store = mutableMapOf<String, Any?>()
        val manager = ShortcutManager(store)
        assertEquals(
            KeyHandleOutcome.NOT_HANDLED,
            manager.handlePhysicalKeyDown(
                ShortcutKeySnapshot(keyCode = KeyEvent.KEYCODE_P, altPressed = true, metaPressed = true)
            )
        )
    }
}
