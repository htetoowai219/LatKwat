package me.htetoowai.latkwat.settings

import android.os.Build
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
import me.htetoowai.latkwat.core.QuickSwitchPair
import me.htetoowai.latkwat.core.QuickSwitchPolicy
import me.htetoowai.latkwat.core.SwitchableLanguageOption
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.CustomThemeRepository
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.ThemeMode

/** Immutable Compose UI state representing the user-facing LatKwat settings. */
data class SettingsUiState(
    val burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN,
    val doubleTapEnabled: Boolean = true,
    val numberBarVisible: Boolean = false,
    val doubleSpacePeriodEnabled: Boolean = true,
    val autoCapitalizeEnabled: Boolean = true,
    val hapticEnabled: Boolean = true,
    val soundEnabled: Boolean = false,
    val handwritingAutoShiftDelay: HandwritingAutoShiftDelay = HandwritingAutoShiftDelay.NORMAL,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val frostedOpacityPercent: Int = ImePreferences.DEFAULT_FROSTED_OPACITY_PERCENT,
    val keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL,
    val keyboardBottomPaddingDp: Int = 0,
    val frostedSupported: Boolean = Build.VERSION.SDK_INT >= ThemeMode.FROSTED_MIN_API,
    val isCrossWindowBlurEnabled: Boolean = true,
    val keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT,
    val showKeyBorders: Boolean = true,
    val customThemeColors: CustomThemeColors = CustomThemeColors.Default,
    val quickSwitchPair: QuickSwitchPair = QuickSwitchPair(),
    val japaneseEnabled: Boolean = false,
    val japaneseLayoutId: String = ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID,
    val enabledLanguages: List<SwitchableLanguageOption> = buildSwitchableLanguages(japaneseEnabled = false),
)

private fun buildSwitchableLanguages(japaneseEnabled: Boolean): List<SwitchableLanguageOption> =
    buildList {
        add(
            SwitchableLanguageOption(
                engineId = "en",
                displayName = "English",
                shortLabel = QuickSwitchPolicy.shortLabelForEngine("en"),
            ),
        )
        add(
            SwitchableLanguageOption(
                engineId = "my",
                displayName = "Burmese",
                shortLabel = QuickSwitchPolicy.shortLabelForEngine("my"),
            ),
        )
        if (japaneseEnabled) {
            add(
                SwitchableLanguageOption(
                    engineId = "ja",
                    displayName = "Japanese",
                    shortLabel = QuickSwitchPolicy.shortLabelForEngine("ja"),
                ),
            )
        }
    }

/** Plain state bridge keeping [SettingsUiState], [ImePreferences], and [CustomThemeRepository] synchronized. */
class SettingsStateController(
    private val preferences: ImePreferences,
    private val customThemeRepository: CustomThemeRepository? = null,
    coroutineScope: CoroutineScope? = null,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val blurEnabledProvider: () -> Boolean = { true },
) {
    private val ownsScope = customThemeRepository != null && coroutineScope == null
    private val scope: CoroutineScope? = when {
        coroutineScope != null -> coroutineScope
        customThemeRepository != null -> CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        else -> null
    }

    private var rawQuickSwitchPair: QuickSwitchPair = QuickSwitchPair()

    var uiState: SettingsUiState by mutableStateOf(readSnapshot())
        private set

    private val listener: (String) -> Unit = { key ->
        if (key != SharedPreferencesImePreferences.KEY_ACTIVE_ENGINE_ID) {
            uiState = readSnapshot(
                customColors = uiState.customThemeColors,
                keyFontSizePercent = uiState.keyFontSizePercent,
                showKeyBorders = uiState.showKeyBorders,
                quickSwitchPair = rawQuickSwitchPair,
            )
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
            scope.launch {
                customThemeRepository.keyFontSizePercentFlow.collect { fontSizePercent ->
                    uiState = uiState.copy(keyFontSizePercent = fontSizePercent)
                }
            }
            scope.launch {
                customThemeRepository.showKeyBordersFlow.collect { showBorders ->
                    uiState = uiState.copy(showKeyBorders = showBorders)
                }
            }
            scope.launch {
                customThemeRepository.quickSwitchPairFlow.collect { pair ->
                    rawQuickSwitchPair = pair
                    val normalized = QuickSwitchPolicy.normalize(
                        pair = pair,
                        enabledEngineIds = uiState.enabledLanguages.map { it.engineId },
                    )
                    uiState = uiState.copy(quickSwitchPair = normalized)
                }
            }
        }
    }

    fun currentState(): SettingsUiState = uiState

    private fun refreshPrefsSnapshot() {
        uiState = readSnapshot(
            customColors = uiState.customThemeColors,
            keyFontSizePercent = uiState.keyFontSizePercent,
            showKeyBorders = uiState.showKeyBorders,
            quickSwitchPair = rawQuickSwitchPair,
        )
    }

    fun setBurmeseTypingStyle(style: BurmeseTypingStyle) {
        preferences.burmeseTypingStyle = style
        refreshPrefsSnapshot()
    }

    fun setDoubleTapEnabled(enabled: Boolean) {
        preferences.doubleTapEnabled = enabled
        refreshPrefsSnapshot()
    }

    fun setNumberBarVisible(visible: Boolean) {
        preferences.numberBarVisible = visible
        refreshPrefsSnapshot()
    }

    fun setDoubleSpacePeriodEnabled(enabled: Boolean) {
        preferences.doubleSpacePeriodEnabled = enabled
        refreshPrefsSnapshot()
    }

    fun setAutoCapitalizeEnabled(enabled: Boolean) {
        preferences.autoCapitalizeEnabled = enabled
        refreshPrefsSnapshot()
    }

    fun setJapaneseEnabled(enabled: Boolean) {
        preferences.japaneseEnabled = enabled
        refreshPrefsSnapshot()
    }

    fun setJapaneseLayoutId(layoutId: String) {
        preferences.japaneseLayoutId = ImePreferences.normalizeJapaneseLayoutId(layoutId)
        refreshPrefsSnapshot()
    }

    fun setHapticEnabled(enabled: Boolean) {
        preferences.hapticEnabled = enabled
        refreshPrefsSnapshot()
    }

    fun setSoundEnabled(enabled: Boolean) {
        preferences.soundEnabled = enabled
        refreshPrefsSnapshot()
    }

    fun setHandwritingAutoShiftDelay(delay: HandwritingAutoShiftDelay) {
        preferences.handwritingAutoShiftDelay = delay
        refreshPrefsSnapshot()
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.themeMode = mode.resolveForApi(sdkInt)
        refreshPrefsSnapshot()
    }

    fun setFrostedOpacityPercent(percent: Int) {
        val clamped = ImePreferences.clampFrostedOpacityPercent(percent)
        if (uiState.frostedOpacityPercent == clamped &&
            preferences.frostedOpacityPercent == clamped
        ) {
            return
        }
        preferences.frostedOpacityPercent = clamped
        refreshPrefsSnapshot()
    }

    fun setKeyboardHeightPreset(preset: KeyboardHeightPreset) {
        preferences.keyboardHeightPreset = preset
        refreshPrefsSnapshot()
    }

    fun setKeyboardBottomPaddingDp(valueDp: Int) {
        val clamped = ImePreferences.clampBottomPaddingDp(valueDp)
        if (uiState.keyboardBottomPaddingDp == clamped &&
            preferences.keyboardBottomPaddingDp == clamped
        ) {
            return
        }
        preferences.keyboardBottomPaddingDp = clamped
        refreshPrefsSnapshot()
    }

    fun setCrossWindowBlurEnabled(enabled: Boolean) {
        if (uiState.isCrossWindowBlurEnabled != enabled) {
            uiState = uiState.copy(isCrossWindowBlurEnabled = enabled)
        }
    }

    fun setKeyFontSizePercent(percent: Int) {
        val clamped = KeyFontSize.migrateAndClampPercent(percent)
        uiState = uiState.copy(keyFontSizePercent = clamped)
        val repo = customThemeRepository ?: return
        scope?.launch {
            withContext(NonCancellable) {
                try {
                    repo.updateKeyFontSizePercent(clamped)
                } catch (_: IOException) {
                    // Best-effort persistence; UI state remains consistent.
                }
            }
        }
    }

    /** Restores sizing defaults (`Normal` height, `100%` font, `0dp` bottom padding) and `70%` Frosted opacity when active. */
    fun resetLayoutAndSizing() {
        preferences.keyboardHeightPreset = KeyboardHeightPreset.NORMAL
        preferences.keyboardBottomPaddingDp = ImePreferences.DEFAULT_BOTTOM_PADDING_DP
        if (uiState.themeMode.isFrosted) {
            preferences.frostedOpacityPercent = ImePreferences.DEFAULT_FROSTED_OPACITY_PERCENT
        }
        setKeyFontSizePercent(KeyFontSize.DEFAULT_PERCENT)
        refreshPrefsSnapshot()
    }

    fun setShowKeyBorders(enabled: Boolean) {
        uiState = uiState.copy(showKeyBorders = enabled)
        val repo = customThemeRepository ?: return
        scope?.launch {
            withContext(NonCancellable) {
                try {
                    repo.updateShowKeyBorders(enabled)
                } catch (_: IOException) {
                    // Best-effort persistence; UI state remains consistent.
                }
            }
        }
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

    fun setQuickSwitchPair(firstEngineId: String, secondEngineId: String) {
        val normalized = QuickSwitchPolicy.normalize(
            pair = QuickSwitchPair(firstEngineId, secondEngineId),
            enabledEngineIds = uiState.enabledLanguages.map { it.engineId },
        )
        rawQuickSwitchPair = normalized
        uiState = uiState.copy(quickSwitchPair = normalized)
        val repo = customThemeRepository ?: return
        scope?.launch {
            withContext(NonCancellable) {
                try {
                    repo.updateQuickSwitchPair(
                        firstEngineId = normalized.firstEngineId,
                        secondEngineId = normalized.secondEngineId,
                    )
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
        keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT,
        showKeyBorders: Boolean = true,
        quickSwitchPair: QuickSwitchPair = QuickSwitchPair(),
    ): SettingsUiState {
        val japaneseEnabled = preferences.japaneseEnabled
        val enabled = buildSwitchableLanguages(japaneseEnabled = japaneseEnabled)
        val normalizedPair = QuickSwitchPolicy.normalize(
            pair = quickSwitchPair,
            enabledEngineIds = enabled.map { it.engineId },
        )
        return SettingsUiState(
            burmeseTypingStyle = preferences.burmeseTypingStyle,
            doubleTapEnabled = preferences.doubleTapEnabled,
            numberBarVisible = preferences.numberBarVisible,
            doubleSpacePeriodEnabled = preferences.doubleSpacePeriodEnabled,
            autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
            hapticEnabled = preferences.hapticEnabled,
            soundEnabled = preferences.soundEnabled,
            handwritingAutoShiftDelay = preferences.handwritingAutoShiftDelay,
            themeMode = preferences.themeMode.resolveForApi(sdkInt),
            frostedOpacityPercent = ImePreferences.clampFrostedOpacityPercent(
                preferences.frostedOpacityPercent,
            ),
            keyboardHeightPreset = preferences.keyboardHeightPreset,
            keyboardBottomPaddingDp = ImePreferences.clampBottomPaddingDp(
                preferences.keyboardBottomPaddingDp,
            ),
            frostedSupported = sdkInt >= ThemeMode.FROSTED_MIN_API,
            isCrossWindowBlurEnabled = blurEnabledProvider(),
            keyFontSizePercent = KeyFontSize.migrateAndClampPercent(keyFontSizePercent),
            showKeyBorders = showKeyBorders,
            customThemeColors = customColors,
            quickSwitchPair = normalizedPair,
            japaneseEnabled = japaneseEnabled,
            japaneseLayoutId = ImePreferences.normalizeJapaneseLayoutId(preferences.japaneseLayoutId),
            enabledLanguages = enabled,
        )
    }
}
