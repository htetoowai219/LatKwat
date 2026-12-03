package me.htetoowai.latkwat.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.CustomThemeRepository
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
    val keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL,
    val customThemeColors: CustomThemeColors = CustomThemeColors.Default,
)

/** Plain state bridge keeping [SettingsUiState], [ImePreferences], and [CustomThemeRepository] synchronized. */
class SettingsStateController(
    private val preferences: ImePreferences,
    private val customThemeRepository: CustomThemeRepository? = null,
    coroutineScope: CoroutineScope? = null,
) {
    private val ownsScope = customThemeRepository != null && coroutineScope == null
    private val scope: CoroutineScope? = when {
        coroutineScope != null -> coroutineScope
        customThemeRepository != null -> CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        else -> null
    }

    var uiState: SettingsUiState by mutableStateOf(readSnapshot())
        private set

    private val listener: (String) -> Unit = { key ->
        if (key != SharedPreferencesImePreferences.KEY_ACTIVE_ENGINE_ID) {
            uiState = readSnapshot(customColors = uiState.customThemeColors)
        }
    }

    init {
        preferences.registerListener(listener)
        if (customThemeRepository != null && scope != null) {
            scope.launch {
                customThemeRepository.customColorsFlow.collect { colors ->
                    uiState = uiState.copy(customThemeColors = colors)
                }
            }
        }
    }

    fun currentState(): SettingsUiState = uiState

    fun setBurmeseTypingStyle(style: BurmeseTypingStyle) {
        preferences.burmeseTypingStyle = style
        uiState = readSnapshot(customColors = uiState.customThemeColors)
    }

    fun setDoubleTapEnabled(enabled: Boolean) {
        preferences.doubleTapEnabled = enabled
        uiState = readSnapshot(customColors = uiState.customThemeColors)
    }

    fun setNumberBarVisible(visible: Boolean) {
        preferences.numberBarVisible = visible
        uiState = readSnapshot(customColors = uiState.customThemeColors)
    }

    fun setHapticEnabled(enabled: Boolean) {
        preferences.hapticEnabled = enabled
        uiState = readSnapshot(customColors = uiState.customThemeColors)
    }

    fun setSoundEnabled(enabled: Boolean) {
        preferences.soundEnabled = enabled
        uiState = readSnapshot(customColors = uiState.customThemeColors)
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.themeMode = mode
        uiState = readSnapshot(customColors = uiState.customThemeColors)
    }

    fun setKeyboardHeightPreset(preset: KeyboardHeightPreset) {
        preferences.keyboardHeightPreset = preset
        uiState = readSnapshot(customColors = uiState.customThemeColors)
    }

    fun updateCustomColor(slot: CustomThemeColorSlot, argb: Int) {
        val nextColors = uiState.customThemeColors.withColor(slot, argb)
        uiState = uiState.copy(customThemeColors = nextColors)
        val repo = customThemeRepository ?: return
        scope?.launch {
            withContext(NonCancellable) {
                try {
                    repo.updateColor(slot, argb)
                } catch (_: IOException) {
                    // Best-effort persistence; UI state remains consistent.
                }
            }
        }
    }

    fun resetCustomTheme() {
        uiState = uiState.copy(customThemeColors = CustomThemeColors.Default)
        val repo = customThemeRepository ?: return
        scope?.launch {
            withContext(NonCancellable) {
                try {
                    repo.resetToDefault()
                } catch (_: IOException) {
                    // Best-effort persistence; UI state remains consistent.
                }
            }
        }
    }

    fun dispose() {
        preferences.unregisterListener(listener)
        if (ownsScope) {
            scope?.cancel()
        }
    }

    private fun readSnapshot(
        customColors: CustomThemeColors = CustomThemeColors.Default,
    ): SettingsUiState = SettingsUiState(
        burmeseTypingStyle = preferences.burmeseTypingStyle,
        doubleTapEnabled = preferences.doubleTapEnabled,
        numberBarVisible = preferences.numberBarVisible,
        hapticEnabled = preferences.hapticEnabled,
        soundEnabled = preferences.soundEnabled,
        themeMode = preferences.themeMode,
        keyboardHeightPreset = preferences.keyboardHeightPreset,
        customThemeColors = customColors,
    )
}
