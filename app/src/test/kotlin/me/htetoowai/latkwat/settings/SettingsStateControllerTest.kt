package me.htetoowai.latkwat.settings

import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStateControllerTest {

    @Test
    fun `initial load reflects stored preferences and setters write through cleanly`() {
        val prefs = FakeImePreferences(
            burmeseTypingStyle = BurmeseTypingStyle.THIN_BONE_GYI,
            doubleTapEnabled = false,
            numberBarVisible = true,
            hapticEnabled = false,
            soundEnabled = true,
            themeMode = ThemeMode.DARK,
            keyboardHeightPreset = KeyboardHeightPreset.TALL,
        )
        val controller = SettingsStateController(prefs)

        assertEquals(
            SettingsUiState(
                burmeseTypingStyle = BurmeseTypingStyle.THIN_BONE_GYI,
                doubleTapEnabled = false,
                numberBarVisible = true,
                hapticEnabled = false,
                soundEnabled = true,
                themeMode = ThemeMode.DARK,
                keyboardHeightPreset = KeyboardHeightPreset.TALL,
            ),
            controller.currentState(),
        )

        controller.setBurmeseTypingStyle(BurmeseTypingStyle.UNICODE)
        controller.setDoubleTapEnabled(true)
        controller.setNumberBarVisible(false)
        controller.setHapticEnabled(true)
        controller.setSoundEnabled(false)
        controller.setThemeMode(ThemeMode.LIGHT)
        controller.setKeyboardHeightPreset(KeyboardHeightPreset.COMPACT)

        assertEquals(BurmeseTypingStyle.UNICODE, prefs.burmeseTypingStyle)
        assertTrue(prefs.doubleTapEnabled)
        assertFalse(prefs.numberBarVisible)
        assertTrue(prefs.hapticEnabled)
        assertFalse(prefs.soundEnabled)
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
        assertEquals(KeyboardHeightPreset.COMPACT, prefs.keyboardHeightPreset)

        assertEquals(
            SettingsUiState(
                burmeseTypingStyle = BurmeseTypingStyle.UNICODE,
                doubleTapEnabled = true,
                numberBarVisible = false,
                hapticEnabled = true,
                soundEnabled = false,
                themeMode = ThemeMode.LIGHT,
                keyboardHeightPreset = KeyboardHeightPreset.COMPACT,
            ),
            controller.uiState,
        )
        controller.dispose()
    }

    @Test
    fun `external preference mutations sync bidirectionally until dispose`() {
        val prefs = FakeImePreferences()
        val controller = SettingsStateController(prefs)

        assertFalse(controller.uiState.numberBarVisible)
        assertEquals(KeyboardHeightPreset.BAGAN, controller.uiState.keyboardHeightPreset)
        // Simulate Row 0 Col 4 number bar toggle originating from LatKwatImeService.
        prefs.numberBarVisible = true
        assertTrue(controller.uiState.numberBarVisible)

        prefs.keyboardHeightPreset = KeyboardHeightPreset.TALL
        assertEquals(KeyboardHeightPreset.TALL, controller.uiState.keyboardHeightPreset)

        controller.dispose()
        assertEquals(0, prefs.listenerCount)

        prefs.numberBarVisible = false
        assertTrue(controller.uiState.numberBarVisible)
    }

    @Test
    fun `ignores activeEngineId changes without re-reading settings snapshot`() {
        val prefs = FakeImePreferences()
        val controller = SettingsStateController(prefs)
        val initialReads = prefs.snapshotReadCount

        prefs.activeEngineId = "my"

        assertEquals(initialReads, prefs.snapshotReadCount)
        controller.dispose()
    }

    @Test
    fun `resolveDarkTheme honors system dark mode and explicit overrides`() {
        assertFalse(resolveDarkTheme(ThemeMode.SYSTEM, isSystemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.SYSTEM, isSystemDark = true))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, isSystemDark = false))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, isSystemDark = true))
    }

    private class FakeImePreferences(
        themeMode: ThemeMode = ThemeMode.SYSTEM,
        keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.BAGAN,
        numberBarVisible: Boolean = false,
        hapticEnabled: Boolean = true,
        soundEnabled: Boolean = false,
        activeEngineId: String = "en",
        burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN,
        doubleTapEnabled: Boolean = true,
    ) : ImePreferences {
        private val listeners = linkedSetOf<(String) -> Unit>()

        val listenerCount: Int
            get() = listeners.size

        var snapshotReadCount: Int = 0
            private set

        override var themeMode: ThemeMode = themeMode
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_THEME_MODE)
            }

        override var keyboardHeightPreset: KeyboardHeightPreset = keyboardHeightPreset
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_KEYBOARD_HEIGHT)
            }

        private var storedNumberBarVisible: Boolean = numberBarVisible
        override var numberBarVisible: Boolean
            get() {
                snapshotReadCount += 1
                return storedNumberBarVisible
            }
            set(value) {
                storedNumberBarVisible = value
                notify(SharedPreferencesImePreferences.KEY_NUMBER_BAR_VISIBLE)
            }

        override var hapticEnabled: Boolean = hapticEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_HAPTIC_ENABLED)
            }

        override var soundEnabled: Boolean = soundEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_SOUND_ENABLED)
            }

        override var activeEngineId: String = activeEngineId
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_ACTIVE_ENGINE_ID)
            }

        override var burmeseTypingStyle: BurmeseTypingStyle = burmeseTypingStyle
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_BURMESE_TYPING_STYLE)
            }

        override var doubleTapEnabled: Boolean = doubleTapEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_DOUBLE_TAP_ENABLED)
            }

        override fun registerListener(listener: (key: String) -> Unit) {
            listeners.add(listener)
        }

        override fun unregisterListener(listener: (key: String) -> Unit) {
            listeners.remove(listener)
        }

        private fun notify(key: String) {
            listeners.toList().forEach { it.invoke(key) }
        }
    }
}
