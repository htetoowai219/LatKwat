package me.htetoowai.latkwat.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.ThemeMode

/** Immutable Compose UI state representing the user-facing LatKwat settings. */
data class SettingsUiState(
    val burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN,
    val doubleTapEnabled: Boolean = true,
    val numberBarVisible: Boolean = false,
    val hapticEnabled: Boolean = true,
    val soundEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.BAGAN,
)

/** Plain state bridge keeping [SettingsUiState] and [ImePreferences] bidirectionally synchronized. */
class SettingsStateController(
    private val preferences: ImePreferences,
) {
    var uiState: SettingsUiState by mutableStateOf(readSnapshot())
        private set

    private val listener: (String) -> Unit = { key ->
        if (key != SharedPreferencesImePreferences.KEY_ACTIVE_ENGINE_ID) {
            uiState = readSnapshot()
        }
    }

    init {
        preferences.registerListener(listener)
    }

    fun currentState(): SettingsUiState = uiState

    fun setBurmeseTypingStyle(style: BurmeseTypingStyle) {
        preferences.burmeseTypingStyle = style
        uiState = readSnapshot()
    }

    fun setDoubleTapEnabled(enabled: Boolean) {
        preferences.doubleTapEnabled = enabled
        uiState = readSnapshot()
    }

    fun setNumberBarVisible(visible: Boolean) {
        preferences.numberBarVisible = visible
        uiState = readSnapshot()
    }

    fun setHapticEnabled(enabled: Boolean) {
        preferences.hapticEnabled = enabled
        uiState = readSnapshot()
    }

    fun setSoundEnabled(enabled: Boolean) {
        preferences.soundEnabled = enabled
        uiState = readSnapshot()
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.themeMode = mode
        uiState = readSnapshot()
    }

    fun setKeyboardHeightPreset(preset: KeyboardHeightPreset) {
        preferences.keyboardHeightPreset = preset
        uiState = readSnapshot()
    }

    fun dispose() {
        preferences.unregisterListener(listener)
    }

    private fun readSnapshot(): SettingsUiState = SettingsUiState(
        burmeseTypingStyle = preferences.burmeseTypingStyle,
        doubleTapEnabled = preferences.doubleTapEnabled,
        numberBarVisible = preferences.numberBarVisible,
        hapticEnabled = preferences.hapticEnabled,
        soundEnabled = preferences.soundEnabled,
        themeMode = preferences.themeMode,
        keyboardHeightPreset = preferences.keyboardHeightPreset,
    )
}
