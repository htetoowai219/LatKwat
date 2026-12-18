package me.htetoowai.latkwat.settings

import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.core.QuickSwitchPair
import me.htetoowai.latkwat.core.QuickSwitchPolicy
import me.htetoowai.latkwat.core.SwitchableLanguageOption
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.CustomThemeRepository
import me.htetoowai.latkwat.prefs.CustomThemeSlot
import me.htetoowai.latkwat.prefs.CustomThemeSlotsState
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyCornerRadius
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.SharedThemePayload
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
    val keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL,
    val keyCornerRadiusDp: Int = KeyCornerRadius.DEFAULT_DP,
    val keyDepthEnabled: Boolean = false,
    val showKeyBorders: Boolean = true,
    val customThemeSlots: CustomThemeSlotsState = CustomThemeSlotsState.Default,
    val customThemeColors: CustomThemeColors = CustomThemeColors.Default,
    val customBackdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default,
    val customSpacebarText: String = "",
    val quickSwitchPair: QuickSwitchPair = QuickSwitchPair(),
    val japaneseEnabled: Boolean = false,
    val japaneseLayoutId: String = ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID,
    val koreanEnabled: Boolean = false,
    val clipboardHistoryEnabled: Boolean = true,
    val enabledLanguages: List<SwitchableLanguageOption> = buildSwitchableLanguages(
        japaneseEnabled = false,
        koreanEnabled = false,
    ),
)

private fun buildSwitchableLanguages(
    japaneseEnabled: Boolean,
    koreanEnabled: Boolean,
): List<SwitchableLanguageOption> =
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
        if (koreanEnabled) {
            add(
                SwitchableLanguageOption(
                    engineId = "ko",
                    displayName = "Korean",
                    shortLabel = QuickSwitchPolicy.shortLabelForEngine("ko"),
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
    private val onClipboardHistoryChanged: ((Boolean) -> Unit)? = null,
) {
    private val ownsScope = customThemeRepository != null && coroutineScope == null
    private val scope: CoroutineScope? = when {
        coroutineScope != null -> coroutineScope
        customThemeRepository != null -> CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        else -> null
    }

    private val imageMutationMutex = Mutex()
    private var rawQuickSwitchPair: QuickSwitchPair = QuickSwitchPair()

    var uiState: SettingsUiState by mutableStateOf(readSnapshot())
        private set

    private val listener: (String) -> Unit = { key ->
        if (key != SharedPreferencesImePreferences.KEY_ACTIVE_ENGINE_ID) {
            uiState = readSnapshot(
                customThemeSlots = uiState.customThemeSlots,
                keyFontSizePercent = uiState.keyFontSizePercent,
                keySpacingPreset = uiState.keySpacingPreset,
                keyCornerRadiusDp = uiState.keyCornerRadiusDp,
                keyDepthEnabled = uiState.keyDepthEnabled,
                showKeyBorders = uiState.showKeyBorders,
                quickSwitchPair = rawQuickSwitchPair,
            )
        }
    }

    init {
        preferences.registerListener(listener)
        if (customThemeRepository != null && scope != null) {
            scope.launch {
                customThemeRepository.customThemeSlotsFlow.collect { slotsState ->
                    applySlotsState(slotsState)
                }
            }
            scope.launch {
                customThemeRepository.keyFontSizePercentFlow.collect { fontSizePercent ->
                    uiState = uiState.copy(keyFontSizePercent = fontSizePercent)
                }
            }
            scope.launch {
                customThemeRepository.keySpacingPresetFlow.collect { preset ->
                    uiState = uiState.copy(keySpacingPreset = preset)
                }
            }
            scope.launch {
                customThemeRepository.keyCornerRadiusDpFlow.collect { radiusDp ->
                    uiState = uiState.copy(keyCornerRadiusDp = radiusDp)
                }
            }
            scope.launch {
                customThemeRepository.keyDepthEnabledFlow.collect { depthEnabled ->
                    uiState = uiState.copy(keyDepthEnabled = depthEnabled)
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
            customThemeSlots = uiState.customThemeSlots,
            keyFontSizePercent = uiState.keyFontSizePercent,
            keySpacingPreset = uiState.keySpacingPreset,
            keyCornerRadiusDp = uiState.keyCornerRadiusDp,
            keyDepthEnabled = uiState.keyDepthEnabled,
            showKeyBorders = uiState.showKeyBorders,
            quickSwitchPair = rawQuickSwitchPair,
        )
    }

    private fun applySlotsState(nextSlots: CustomThemeSlotsState) {
        val active = nextSlots.activeSlot
        uiState = uiState.copy(
            customThemeSlots = nextSlots,
            customThemeColors = active.colors,
            customBackdropConfig = active.backdrop,
            customSpacebarText = active.spacebarText,
        )
    }

    private fun updateActiveSlotLocally(transform: (CustomThemeSlot) -> CustomThemeSlot) {
        val current = uiState.customThemeSlots
        val active = current.activeSlot
        val updated = current.slots.map { slot ->
            if (slot.id == active.id) transform(slot) else slot
        }
        applySlotsState(current.copy(slots = updated, activeSlotId = active.id))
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

    fun setKoreanEnabled(enabled: Boolean) {
        preferences.koreanEnabled = enabled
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

    fun setClipboardHistoryEnabled(enabled: Boolean) {
        preferences.clipboardHistoryEnabled = enabled
        onClipboardHistoryChanged?.invoke(enabled)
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

    fun setKeySpacingPreset(preset: KeySpacingPreset) {
        uiState = uiState.copy(keySpacingPreset = preset)
        persistRepo { updateKeySpacingPreset(preset) }
    }

    fun setKeyCornerRadiusDp(dp: Int) {
        val clamped = KeyCornerRadius.clampDp(dp)
        if (uiState.keyCornerRadiusDp == clamped) return
        uiState = uiState.copy(keyCornerRadiusDp = clamped)
        persistRepo { updateKeyCornerRadiusDp(clamped) }
    }

    fun setKeyDepthEnabled(enabled: Boolean) {
        uiState = uiState.copy(keyDepthEnabled = enabled)
        persistRepo { updateKeyDepthEnabled(enabled) }
    }

    /**
     * Imports a custom background image on [ioDispatcher], persists the new path via [customThemeRepository]
     * first, and only cleans up unreferenced images once DataStore persistence succeeds. Runs under
     * [NonCancellable] so Activity rotation mid-import cannot orphan files or point DataStore at a deleted image.
     */
    fun importCustomBackgroundImage(
        importTask: () -> String?,
        cleanupOtherImages: (keepPaths: Set<String>) -> Unit,
        deleteImageFile: (String?) -> Unit,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        onSucceeded: () -> Unit = {},
        onFailed: () -> Unit = {},
    ) {
        val activeScope = scope
        if (activeScope == null) {
            val importedPath = try {
                importTask()
            } catch (_: Exception) {
                null
            }
            if (importedPath == null) {
                onFailed()
                return
            }
            updateActiveSlotLocally { active ->
                active.copy(
                    colors = active.colors.withImageBackdropDefaults(),
                    backdrop = active.backdrop.copy(
                        imagePath = importedPath,
                        imageDimPercent = CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
                    ),
                )
            }
            cleanupOtherImages(uiState.customThemeSlots.allImagePaths)
            onSucceeded()
            return
        }

        activeScope.launch {
            withContext(NonCancellable) {
                imageMutationMutex.withLock {
                    val importedPath = try {
                        withContext(ioDispatcher) { importTask() }
                    } catch (_: Exception) {
                        null
                    }
                    if (importedPath == null) {
                        onFailed()
                        return@withLock
                    }

                    val repo = customThemeRepository
                    if (repo != null) {
                        try {
                            repo.applyBackgroundImage(importedPath)
                        } catch (_: IOException) {
                            withContext(ioDispatcher) { deleteImageFile(importedPath) }
                            onFailed()
                            return@withLock
                        }
                    }

                    updateActiveSlotLocally { active ->
                        active.copy(
                            colors = active.colors.withImageBackdropDefaults(),
                            backdrop = active.backdrop.copy(
                                imagePath = importedPath,
                                imageDimPercent = CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
                            ),
                        )
                    }
                    val keepPaths = uiState.customThemeSlots.allImagePaths + importedPath
                    withContext(ioDispatcher) { cleanupOtherImages(keepPaths) }
                    onSucceeded()
                }
            }
        }
    }

    /** Clears the active slot's custom background image in DataStore before deleting the old file if unreferenced. */
    fun clearCustomBackgroundImage(
        deleteImageFile: (String?) -> Unit = {},
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        val activeSlotId = uiState.customThemeSlots.activeSlot.id
        val existingPath = uiState.customBackdropConfig.imagePath
        updateActiveSlotLocally { active ->
            active.copy(backdrop = active.backdrop.copy(imagePath = null))
        }
        val stillReferenced = existingPath != null &&
            uiState.customThemeSlots.slots.any { it.id != activeSlotId && it.backdrop.imagePath == existingPath }
        val repo = customThemeRepository
        val activeScope = scope
        if (repo == null || activeScope == null) {
            if (!stillReferenced) deleteImageFile(existingPath)
            return
        }
        activeScope.launch {
            withContext(NonCancellable) {
                imageMutationMutex.withLock {
                    try {
                        repo.updateBackdropImagePath(imagePath = null, slotId = activeSlotId)
                        if (!stillReferenced) {
                            withContext(ioDispatcher) { deleteImageFile(existingPath) }
                        }
                    } catch (_: IOException) {
                        // Keep on-disk file intact if DataStore failed to persist null.
                    }
                }
            }
        }
    }

    fun setCustomBackdropImagePath(imagePath: String?) {
        val normalized = imagePath?.trim()?.ifEmpty { null }
        updateActiveSlotLocally { active ->
            active.copy(backdrop = active.backdrop.copy(imagePath = normalized))
        }
        persistRepo { updateBackdropImagePath(normalized) }
    }

    fun setCustomBlurEnabled(enabled: Boolean) {
        updateActiveSlotLocally { active ->
            active.copy(backdrop = active.backdrop.copy(blurEnabled = enabled))
        }
        persistRepo { updateCustomBlurEnabled(enabled) }
    }

    fun setCustomImageDimPercent(percent: Int) {
        val clamped = CustomThemeBackdropConfig.clampImageDimPercent(percent)
        updateActiveSlotLocally { active ->
            active.copy(backdrop = active.backdrop.copy(imageDimPercent = clamped))
        }
        persistRepo { updateCustomImageDimPercent(clamped) }
    }

    fun setCustomBlurOpacityPercent(percent: Int) {
        val clamped = CustomThemeBackdropConfig.clampBlurOpacityPercent(percent)
        updateActiveSlotLocally { active ->
            active.copy(backdrop = active.backdrop.copy(blurOpacityPercent = clamped))
        }
        persistRepo { updateCustomBlurOpacityPercent(clamped) }
    }

    fun selectCustomThemeSlot(slotId: String) {
        val current = uiState.customThemeSlots
        if (current.slots.none { it.id == slotId }) return
        applySlotsState(current.copy(activeSlotId = slotId))
        persistRepo { selectSlot(slotId) }
    }

    fun createCustomThemeSlot() {
        val current = uiState.customThemeSlots
        if (!current.canAddSlot) return
        val newSlot = CustomThemeSlot(
            id = CustomThemeSlotsState.nextSlotId(current.slots),
            name = CustomThemeSlotsState.nextDefaultSlotName(current.slots),
        )
        applySlotsState(
            CustomThemeSlotsState(
                slots = current.slots + newSlot,
                activeSlotId = newSlot.id,
            ),
        )
        persistRepo { createSlot() }
    }

    fun renameCustomThemeSlot(slotId: String, name: String) {
        val current = uiState.customThemeSlots
        val index = current.slots.indexOfFirst { it.id == slotId }
        if (index < 0) return
        val sanitized = CustomThemeSlotsState.sanitizeSlotName(name, fallback = "Custom ${index + 1}")
        val updated = current.slots.toMutableList().apply {
            this[index] = this[index].copy(name = sanitized)
        }
        applySlotsState(current.copy(slots = updated))
        persistRepo { renameSlot(slotId, sanitized) }
    }

    fun deleteCustomThemeSlot(
        slotId: String,
        deleteImageFile: (String?) -> Unit = {},
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        val current = uiState.customThemeSlots
        if (!current.canDeleteSlot) return
        val index = current.slots.indexOfFirst { it.id == slotId }
        if (index < 0) return
        val removedSlot = current.slots[index]
        val remaining = current.slots.filterNot { it.id == slotId }
        val nextActiveId = if (current.activeSlotId == slotId) {
            remaining[index.coerceAtMost(remaining.lastIndex)].id
        } else {
            current.activeSlotId
        }
        applySlotsState(CustomThemeSlotsState(slots = remaining, activeSlotId = nextActiveId))

        val removedPath = removedSlot.backdrop.imagePath
        val stillReferenced = removedPath != null &&
            remaining.any { it.backdrop.imagePath == removedPath }
        val repo = customThemeRepository
        val activeScope = scope
        if (repo == null || activeScope == null) {
            if (!stillReferenced) deleteImageFile(removedPath)
            return
        }
        activeScope.launch {
            withContext(NonCancellable) {
                imageMutationMutex.withLock {
                    try {
                        repo.deleteSlot(slotId)
                        if (!stillReferenced) {
                            withContext(ioDispatcher) { deleteImageFile(removedPath) }
                        }
                    } catch (_: IOException) {
                        // Preserve on-disk file if DataStore delete failed.
                    }
                }
            }
        }
    }

    fun setCustomSpacebarText(text: String) {
        val sanitized = CustomThemeSlotsState.sanitizeSpacebarText(text)
        updateActiveSlotLocally { active ->
            active.copy(spacebarText = sanitized)
        }
        persistRepo { updateSpacebarText(sanitized) }
    }

    /** Restores sizing defaults (`Normal` height, `Normal` spacing, `6dp` corner radius, `100%` font, `0dp` bottom padding) and `70%` Frosted opacity when active. */
    fun resetLayoutAndSizing() {
        preferences.keyboardHeightPreset = KeyboardHeightPreset.NORMAL
        preferences.keyboardBottomPaddingDp = ImePreferences.DEFAULT_BOTTOM_PADDING_DP
        if (uiState.themeMode.isFrosted) {
            preferences.frostedOpacityPercent = ImePreferences.DEFAULT_FROSTED_OPACITY_PERCENT
        }
        setKeyFontSizePercent(KeyFontSize.DEFAULT_PERCENT)
        setKeySpacingPreset(KeySpacingPreset.NORMAL)
        setKeyCornerRadiusDp(KeyCornerRadius.DEFAULT_DP)
        refreshPrefsSnapshot()
    }

    fun setShowKeyBorders(enabled: Boolean) {
        uiState = uiState.copy(showKeyBorders = enabled)
        persistRepo { updateShowKeyBorders(enabled) }
    }

    fun exportSharedThemePayload(): SharedThemePayload {
        val state = uiState
        return SharedThemePayload(
            colors = state.customThemeColors,
            keyCornerRadiusDp = KeyCornerRadius.clampDp(state.keyCornerRadiusDp),
            keySpacing = state.keySpacingPreset,
            keyDepthEnabled = state.keyDepthEnabled,
            showKeyBorders = state.showKeyBorders,
            blurEnabled = state.customBackdropConfig.blurEnabled,
            imageDimPercent = state.customBackdropConfig.imageDimPercent,
            blurOpacityPercent = state.customBackdropConfig.blurOpacityPercent,
            name = state.customThemeSlots.activeSlot.name,
            spacebarText = state.customSpacebarText,
        )
    }

    fun importSharedTheme(payload: SharedThemePayload) {
        val cornerRadius = KeyCornerRadius.clampDp(payload.keyCornerRadiusDp)
        val normalizedDim = CustomThemeBackdropConfig.clampImageDimPercent(payload.imageDimPercent)
        val normalizedBlurOpacity =
            CustomThemeBackdropConfig.clampBlurOpacityPercent(payload.blurOpacityPercent)
        val importedName = CustomThemeSlotsState.sanitizeOptionalSlotName(payload.name)
        val importedSpacebarText = CustomThemeSlotsState.sanitizeSpacebarText(payload.spacebarText)
        preferences.themeMode = ThemeMode.CUSTOM
        updateActiveSlotLocally { active ->
            active.copy(
                name = importedName ?: active.name,
                colors = payload.colors,
                backdrop = active.backdrop.copy(
                    blurEnabled = payload.blurEnabled,
                    imageDimPercent = normalizedDim,
                    blurOpacityPercent = normalizedBlurOpacity,
                ),
                spacebarText = importedSpacebarText,
            )
        }
        uiState = uiState.copy(
            themeMode = ThemeMode.CUSTOM,
            keyCornerRadiusDp = cornerRadius,
            keySpacingPreset = payload.keySpacing,
            keyDepthEnabled = payload.keyDepthEnabled,
            showKeyBorders = payload.showKeyBorders,
        )
        persistRepo { applyImportedTheme(payload) }
        refreshPrefsSnapshot()
    }

    fun updateCustomColor(slot: CustomThemeColorSlot, argb: Int) {
        updateActiveSlotLocally { active ->
            active.copy(colors = active.colors.withColor(slot, argb))
        }
        persistRepo { updateColor(slot, argb) }
    }

    fun resetCustomTheme(
        deleteImageFile: (String?) -> Unit = {},
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        val activeSlotId = uiState.customThemeSlots.activeSlot.id
        val existingPath = uiState.customBackdropConfig.imagePath
        updateActiveSlotLocally { active ->
            active.copy(
                colors = CustomThemeColors.Default,
                backdrop = CustomThemeBackdropConfig.Default,
                spacebarText = "",
            )
        }
        val stillReferenced = existingPath != null &&
            uiState.customThemeSlots.slots.any { it.id != activeSlotId && it.backdrop.imagePath == existingPath }
        val repo = customThemeRepository
        val activeScope = scope
        if (repo == null || activeScope == null) {
            if (!stillReferenced) deleteImageFile(existingPath)
            return
        }
        activeScope.launch {
            withContext(NonCancellable) {
                imageMutationMutex.withLock {
                    try {
                        repo.resetToDefault(slotId = activeSlotId)
                        if (!stillReferenced) {
                            withContext(ioDispatcher) { deleteImageFile(existingPath) }
                        }
                    } catch (_: IOException) {
                        // Preserve on-disk files if DataStore reset failed.
                    }
                }
            }
        }
    }

    private fun persistRepo(block: suspend CustomThemeRepository.() -> Unit) {
        val repo = customThemeRepository ?: return
        scope?.launch {
            withContext(NonCancellable) {
                try {
                    repo.block()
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
        customThemeSlots: CustomThemeSlotsState = CustomThemeSlotsState.Default,
        keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT,
        keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL,
        keyCornerRadiusDp: Int = KeyCornerRadius.DEFAULT_DP,
        keyDepthEnabled: Boolean = false,
        showKeyBorders: Boolean = true,
        quickSwitchPair: QuickSwitchPair = QuickSwitchPair(),
    ): SettingsUiState {
        val japaneseEnabled = preferences.japaneseEnabled
        val koreanEnabled = preferences.koreanEnabled
        val enabled = buildSwitchableLanguages(
            japaneseEnabled = japaneseEnabled,
            koreanEnabled = koreanEnabled,
        )
        val normalizedPair = QuickSwitchPolicy.normalize(
            pair = quickSwitchPair,
            enabledEngineIds = enabled.map { it.engineId },
        )
        val activeSlot = customThemeSlots.activeSlot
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
            keySpacingPreset = keySpacingPreset,
            keyCornerRadiusDp = KeyCornerRadius.clampDp(keyCornerRadiusDp),
            keyDepthEnabled = keyDepthEnabled,
            showKeyBorders = showKeyBorders,
            customThemeSlots = customThemeSlots,
            customThemeColors = activeSlot.colors,
            customBackdropConfig = activeSlot.backdrop,
            customSpacebarText = activeSlot.spacebarText,
            quickSwitchPair = normalizedPair,
            japaneseEnabled = japaneseEnabled,
            japaneseLayoutId = ImePreferences.normalizeJapaneseLayoutId(preferences.japaneseLayoutId),
            koreanEnabled = koreanEnabled,
            clipboardHistoryEnabled = preferences.clipboardHistoryEnabled,
            enabledLanguages = enabled,
        )
    }
}
