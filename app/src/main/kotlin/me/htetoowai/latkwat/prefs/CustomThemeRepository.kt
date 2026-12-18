package me.htetoowai.latkwat.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.core.QuickSwitchPair
import me.htetoowai.latkwat.core.QuickSwitchPolicy

/** Editable custom theme color slots matching the 9 user-configurable keyboard channels. */
enum class CustomThemeColorSlot {
    BACKGROUND,
    CANDIDATE_STRIP_BACKGROUND,
    KEY_COLOR,
    MODIFIER_KEY_COLOR,
    KEY_BORDER,
    KEY_TEXT,
    HINT_TEXT,
    ACTION_KEY_ACCENT,
    KEY_PRESS_HIGHLIGHT,
}

/** Three discrete key spacing presets adjusting inter-key horizontal & vertical gaps. */
enum class KeySpacingPreset(
    val horizontalGapDp: Float,
    val verticalGapDp: Float,
) {
    TIGHT(horizontalGapDp = 1.5f, verticalGapDp = 1.25f),
    NORMAL(horizontalGapDp = 2.5f, verticalGapDp = 2.25f),
    SPACIOUS(horizontalGapDp = 4.0f, verticalGapDp = 3.75f),
    ;

    companion object {
        /**
         * Resolves stored spacing preset with transparent legacy `KeyButtonSizePreset` migration
         * (`"SMALL"` -> [SPACIOUS], `"NORMAL"` -> [NORMAL]).
         */
        fun fromStored(value: String?, legacySizePreset: String? = null): KeySpacingPreset {
            parseWithLegacy(value)?.let { return it }
            parseWithLegacy(legacySizePreset)?.let { return it }
            return NORMAL
        }

        /** Strict parser used by [ThemeShareCodec] (rejects unknown or legacy enum strings). */
        fun parseStrict(value: String?): KeySpacingPreset? {
            val normalized = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
        }

        private fun parseWithLegacy(raw: String?): KeySpacingPreset? {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
                ?: return null
            if (normalized == "SMALL") return SPACIOUS
            return entries.firstOrNull { it.name == normalized }
        }
    }
}

/** Keycap corner radius bounds (`4dp`..`12dp`, default `6dp`). */
object KeyCornerRadius {
    const val MIN_DP = 4
    const val MAX_DP = 12
    const val DEFAULT_DP = 6

    fun clampDp(dp: Int): Int = dp.coerceIn(MIN_DP, MAX_DP)
}

/** Backdrop image and blur configuration for [ThemeMode.CUSTOM]. */
data class CustomThemeBackdropConfig(
    val imagePath: String? = null,
    val blurEnabled: Boolean = false,
    val imageDimPercent: Int = DEFAULT_IMAGE_DIM_PERCENT,
    val blurOpacityPercent: Int = DEFAULT_BLUR_OPACITY_PERCENT,
) {
    val hasImage: Boolean
        get() = !imagePath.isNullOrBlank()

    companion object {
        const val MIN_IMAGE_DIM_PERCENT = 0
        const val MAX_IMAGE_DIM_PERCENT = 85
        const val DEFAULT_IMAGE_DIM_PERCENT = 10
        const val MIN_BLUR_OPACITY_PERCENT = 40
        const val MAX_BLUR_OPACITY_PERCENT = 90
        const val DEFAULT_BLUR_OPACITY_PERCENT = 75

        val Default = CustomThemeBackdropConfig()

        fun clampImageDimPercent(percent: Int): Int =
            percent.coerceIn(MIN_IMAGE_DIM_PERCENT, MAX_IMAGE_DIM_PERCENT)

        fun clampBlurOpacityPercent(percent: Int): Int =
            percent.coerceIn(MIN_BLUR_OPACITY_PERCENT, MAX_BLUR_OPACITY_PERCENT)
    }
}

/** 6-stop discrete percentage helper applied to keyboard key labels and hints (`80%`..`130%`). */
object KeyFontSize {
    val STEPS: List<Int> = listOf(80, 90, 100, 110, 120, 130)
    const val MIN_PERCENT = 80
    const val MAX_PERCENT = 130
    const val STEP_PERCENT = 10
    const val DEFAULT_PERCENT = 100

    /**
     * Resolves stored font percentage with transparent legacy preset/percent migration:
     * `85` / `"SMALL"` -> `90`, `115` / `"LARGE"` -> `120`, `"NORMAL"` / `null` -> `100`,
     * and any other number clamps to `[80, 130]` rounded to the nearest `10%`.
     */
    fun migrateAndClampPercent(
        storedPercent: Int?,
        legacyPreset: String? = null,
    ): Int {
        if (storedPercent != null) {
            val clamped = storedPercent.coerceIn(MIN_PERCENT, MAX_PERCENT)
            val offset = clamped - MIN_PERCENT
            val snappedSteps = (offset + STEP_PERCENT / 2) / STEP_PERCENT
            return (MIN_PERCENT + snappedSteps * STEP_PERCENT)
                .coerceIn(MIN_PERCENT, MAX_PERCENT)
        }
        return when (legacyPreset?.trim()?.uppercase(Locale.ROOT)) {
            null, "", "NORMAL" -> DEFAULT_PERCENT
            "SMALL" -> 90
            "LARGE" -> 120
            else -> legacyPreset.trim().toIntOrNull()?.let { migrateAndClampPercent(it, null) }
                ?: DEFAULT_PERCENT
        }
    }

    fun toScale(percent: Int): Float = migrateAndClampPercent(percent) / 100f
}

/** 9-channel ARGB palette for [ThemeMode.CUSTOM]. Defaults match LatKwat's dark base palette. */
data class CustomThemeColors(
    val background: Int = DEFAULT_BACKGROUND,
    val candidateStripBackground: Int = DEFAULT_CANDIDATE_STRIP_BACKGROUND,
    val keyColor: Int = DEFAULT_KEY_COLOR,
    val modifierKeyColor: Int = DEFAULT_MODIFIER_KEY_COLOR,
    val keyText: Int = DEFAULT_KEY_TEXT,
    val hintText: Int = DEFAULT_HINT_TEXT,
    val actionKeyAccent: Int = DEFAULT_ACTION_KEY_ACCENT,
    val keyPressHighlight: Int = DEFAULT_KEY_PRESS_HIGHLIGHT,
    val keyBorder: Int = DEFAULT_KEY_BORDER,
) {
    fun colorFor(slot: CustomThemeColorSlot): Int =
        when (slot) {
            CustomThemeColorSlot.BACKGROUND -> background
            CustomThemeColorSlot.CANDIDATE_STRIP_BACKGROUND -> candidateStripBackground
            CustomThemeColorSlot.KEY_COLOR -> keyColor
            CustomThemeColorSlot.MODIFIER_KEY_COLOR -> modifierKeyColor
            CustomThemeColorSlot.KEY_BORDER -> keyBorder
            CustomThemeColorSlot.KEY_TEXT -> keyText
            CustomThemeColorSlot.HINT_TEXT -> hintText
            CustomThemeColorSlot.ACTION_KEY_ACCENT -> actionKeyAccent
            CustomThemeColorSlot.KEY_PRESS_HIGHLIGHT -> keyPressHighlight
        }

    fun withColor(slot: CustomThemeColorSlot, argb: Int): CustomThemeColors {
        val opaque = argb or OPAQUE_ALPHA_MASK
        return when (slot) {
            CustomThemeColorSlot.BACKGROUND -> copy(background = opaque)
            CustomThemeColorSlot.CANDIDATE_STRIP_BACKGROUND -> copy(candidateStripBackground = opaque)
            CustomThemeColorSlot.KEY_COLOR -> copy(keyColor = opaque)
            CustomThemeColorSlot.MODIFIER_KEY_COLOR -> copy(modifierKeyColor = opaque)
            CustomThemeColorSlot.KEY_BORDER -> copy(keyBorder = opaque)
            CustomThemeColorSlot.KEY_TEXT -> copy(keyText = opaque)
            CustomThemeColorSlot.HINT_TEXT -> copy(hintText = opaque)
            CustomThemeColorSlot.ACTION_KEY_ACCENT -> copy(actionKeyAccent = opaque)
            CustomThemeColorSlot.KEY_PRESS_HIGHLIGHT -> copy(keyPressHighlight = opaque)
        }
    }

    /** Restores backdrop and key-surface colors to neutral defaults when a background image is applied. */
    fun withImageBackdropDefaults(): CustomThemeColors = copy(
        background = DEFAULT_BACKGROUND,
        candidateStripBackground = DEFAULT_CANDIDATE_STRIP_BACKGROUND,
        keyColor = DEFAULT_KEY_COLOR,
        modifierKeyColor = DEFAULT_MODIFIER_KEY_COLOR,
        keyBorder = DEFAULT_KEY_BORDER,
    )

    companion object {
        private const val OPAQUE_ALPHA_MASK = 0xFF000000.toInt()
        const val DEFAULT_BACKGROUND = 0xFF1C1F24.toInt()
        const val DEFAULT_CANDIDATE_STRIP_BACKGROUND = 0xFF1C1F24.toInt()
        const val DEFAULT_KEY_COLOR = 0xFF2E333B.toInt()
        const val DEFAULT_MODIFIER_KEY_COLOR = 0xFF24282F.toInt()
        const val DEFAULT_KEY_BORDER = 0xFF4E5664.toInt()
        const val DEFAULT_KEY_TEXT = 0xFFF5F7FA.toInt()
        const val DEFAULT_HINT_TEXT = 0xFF9AA2AE.toInt()
        const val DEFAULT_ACTION_KEY_ACCENT = 0xFF5E81AC.toInt()
        const val DEFAULT_KEY_PRESS_HIGHLIGHT = 0xFF5E81AC.toInt()

        val Default = CustomThemeColors()
    }
}

/** Pure-Kotlin `#RRGGBB` codec so unit tests run without Android framework stubs. */
object HexColorCodec {
    private val HEX_6_REGEX = Regex("^[0-9a-fA-F]{6}$")
    private const val OPAQUE_ALPHA_MASK = 0xFF000000.toInt()

    fun parse(raw: String): Int? {
        val trimmed = raw.trim().removePrefix("#")
        if (!HEX_6_REGEX.matches(trimmed)) return null
        val rgb = trimmed.toIntOrNull(16) ?: return null
        return OPAQUE_ALPHA_MASK or rgb
    }

    fun format(argb: Int): String =
        String.format(Locale.ROOT, "#%06X", argb and 0x00FFFFFF)
}

/** Persistence contract for multi-slot [CustomThemeSlotsState], sizing, key borders, depth, and [QuickSwitchPair]. */
interface CustomThemeRepository {
    val customThemeSlotsFlow: Flow<CustomThemeSlotsState>
    val customColorsFlow: Flow<CustomThemeColors>
    val customBackdropConfigFlow: Flow<CustomThemeBackdropConfig>
    val customSpacebarTextFlow: Flow<String>
    val keyFontSizePercentFlow: Flow<Int>
    val keySpacingPresetFlow: Flow<KeySpacingPreset>
    val keyCornerRadiusDpFlow: Flow<Int>
    val keyDepthEnabledFlow: Flow<Boolean>
    val showKeyBordersFlow: Flow<Boolean>
    val quickSwitchPairFlow: Flow<QuickSwitchPair>
    suspend fun selectSlot(slotId: String)
    suspend fun createSlot()
    suspend fun renameSlot(slotId: String, name: String)
    suspend fun deleteSlot(slotId: String)
    suspend fun updateSpacebarText(text: String)
    suspend fun updateColor(slot: CustomThemeColorSlot, argb: Int)
    suspend fun resetToDefault(slotId: String? = null)
    suspend fun updateBackdropImagePath(imagePath: String?, slotId: String? = null)
    suspend fun applyBackgroundImage(imagePath: String)
    suspend fun updateCustomBlurEnabled(enabled: Boolean)
    suspend fun updateCustomImageDimPercent(percent: Int)
    suspend fun updateCustomBlurOpacityPercent(percent: Int)
    suspend fun updateKeyFontSizePercent(percent: Int)
    suspend fun updateKeySpacingPreset(preset: KeySpacingPreset)
    suspend fun updateKeyCornerRadiusDp(dp: Int)
    suspend fun updateKeyDepthEnabled(enabled: Boolean)
    suspend fun updateShowKeyBorders(enabled: Boolean)
    suspend fun updateQuickSwitchPair(firstEngineId: String, secondEngineId: String)
    suspend fun applyImportedTheme(payload: SharedThemePayload)
}

/** Jetpack DataStore Preferences implementation storing multi-slot custom themes and layout sizing. */
class DataStoreCustomThemeRepository(
    private val dataStore: DataStore<Preferences>,
) : CustomThemeRepository {

    override val customThemeSlotsFlow: Flow<CustomThemeSlotsState> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs -> CustomThemeSlotsCodec.resolveFromPreferences(prefs) }

    override val customColorsFlow: Flow<CustomThemeColors> = customThemeSlotsFlow
        .map { state -> state.activeSlot.colors }

    override val customBackdropConfigFlow: Flow<CustomThemeBackdropConfig> = customThemeSlotsFlow
        .map { state -> state.activeSlot.backdrop }

    override val customSpacebarTextFlow: Flow<String> = customThemeSlotsFlow
        .map { state -> state.activeSlot.spacebarText }

    override val keyFontSizePercentFlow: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            KeyFontSize.migrateAndClampPercent(
                storedPercent = prefs[KEY_FONT_SIZE_PERCENT],
                legacyPreset = prefs[KEY_FONT_SIZE_PRESET],
            )
        }

    override val keySpacingPresetFlow: Flow<KeySpacingPreset> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            KeySpacingPreset.fromStored(
                value = prefs[KEY_SPACING_PRESET],
                legacySizePreset = prefs[KEY_BUTTON_SIZE_PRESET],
            )
        }

    override val keyCornerRadiusDpFlow: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            KeyCornerRadius.clampDp(prefs[KEY_CORNER_RADIUS_DP] ?: KeyCornerRadius.DEFAULT_DP)
        }

    override val keyDepthEnabledFlow: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            prefs[KEY_DEPTH_ENABLED] ?: false
        }

    override val showKeyBordersFlow: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            prefs[KEY_SHOW_KEY_BORDERS] ?: true
        }

    override val quickSwitchPairFlow: Flow<QuickSwitchPair> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            QuickSwitchPair(
                firstEngineId = prefs[KEY_QUICK_SWITCH_FIRST]
                    ?: QuickSwitchPolicy.DEFAULT_FIRST_ENGINE_ID,
                secondEngineId = prefs[KEY_QUICK_SWITCH_SECOND]
                    ?: QuickSwitchPolicy.DEFAULT_SECOND_ENGINE_ID,
            )
        }

    override suspend fun selectSlot(slotId: String) {
        editSlotsState { state ->
            if (state.slots.none { it.id == slotId }) return@editSlotsState null
            state.copy(activeSlotId = slotId)
        }
    }

    override suspend fun createSlot() {
        editSlotsState { state ->
            if (!state.canAddSlot) return@editSlotsState null
            val newSlot = CustomThemeSlot(
                id = CustomThemeSlotsState.nextSlotId(state.slots),
                name = CustomThemeSlotsState.nextDefaultSlotName(state.slots),
            )
            CustomThemeSlotsState(
                slots = state.slots + newSlot,
                activeSlotId = newSlot.id,
            )
        }
    }

    override suspend fun renameSlot(slotId: String, name: String) {
        editSlotsState { state ->
            val index = state.slots.indexOfFirst { it.id == slotId }
            if (index < 0) return@editSlotsState null
            val existing = state.slots[index]
            val fallback = "Custom ${index + 1}"
            val sanitized = CustomThemeSlotsState.sanitizeSlotName(name, fallback = fallback)
            val updated = state.slots.toMutableList().apply {
                this[index] = existing.copy(name = sanitized)
            }
            state.copy(slots = updated)
        }
    }

    override suspend fun deleteSlot(slotId: String) {
        editSlotsState { state ->
            if (!state.canDeleteSlot) return@editSlotsState null
            val index = state.slots.indexOfFirst { it.id == slotId }
            if (index < 0) return@editSlotsState null
            val remaining = state.slots.filterNot { it.id == slotId }
            val nextActiveId = if (state.activeSlotId == slotId) {
                remaining[index.coerceAtMost(remaining.lastIndex)].id
            } else {
                state.activeSlotId
            }
            CustomThemeSlotsState(
                slots = remaining,
                activeSlotId = nextActiveId,
            )
        }
    }

    override suspend fun updateSpacebarText(text: String) {
        val sanitized = CustomThemeSlotsState.sanitizeSpacebarText(text)
        editActiveSlot { slot -> slot.copy(spacebarText = sanitized) }
    }

    override suspend fun updateColor(slot: CustomThemeColorSlot, argb: Int) {
        val opaque = argb or OPAQUE_ALPHA_MASK
        editActiveSlot { active ->
            active.copy(colors = active.colors.withColor(slot, opaque))
        }
    }

    override suspend fun resetToDefault(slotId: String?) {
        editSlot(slotId) { target ->
            target.copy(
                colors = CustomThemeColors.Default,
                backdrop = CustomThemeBackdropConfig.Default,
                spacebarText = "",
            )
        }
    }

    override suspend fun updateBackdropImagePath(imagePath: String?, slotId: String?) {
        val trimmed = imagePath?.trim()?.takeIf(String::isNotEmpty)
        editSlot(slotId) { target ->
            target.copy(backdrop = target.backdrop.copy(imagePath = trimmed))
        }
    }

    override suspend fun applyBackgroundImage(imagePath: String) {
        val trimmed = imagePath.trim()
        if (trimmed.isEmpty()) return
        editActiveSlot { active ->
            active.copy(
                colors = active.colors.withImageBackdropDefaults(),
                backdrop = active.backdrop.copy(
                    imagePath = trimmed,
                    imageDimPercent = CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
                ),
            )
        }
    }

    override suspend fun updateCustomBlurEnabled(enabled: Boolean) {
        editActiveSlot { active ->
            active.copy(backdrop = active.backdrop.copy(blurEnabled = enabled))
        }
    }

    override suspend fun updateCustomImageDimPercent(percent: Int) {
        val clamped = CustomThemeBackdropConfig.clampImageDimPercent(percent)
        editActiveSlot { active ->
            active.copy(backdrop = active.backdrop.copy(imageDimPercent = clamped))
        }
    }

    override suspend fun updateCustomBlurOpacityPercent(percent: Int) {
        val clamped = CustomThemeBackdropConfig.clampBlurOpacityPercent(percent)
        editActiveSlot { active ->
            active.copy(backdrop = active.backdrop.copy(blurOpacityPercent = clamped))
        }
    }

    override suspend fun updateKeyFontSizePercent(percent: Int) {
        val clamped = KeyFontSize.migrateAndClampPercent(percent)
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[KEY_FONT_SIZE_PERCENT] = clamped
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    override suspend fun updateKeySpacingPreset(preset: KeySpacingPreset) {
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[KEY_SPACING_PRESET] = preset.name
                    prefs.remove(KEY_BUTTON_SIZE_PRESET)
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    override suspend fun updateKeyCornerRadiusDp(dp: Int) {
        val clamped = KeyCornerRadius.clampDp(dp)
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[KEY_CORNER_RADIUS_DP] = clamped
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    override suspend fun updateKeyDepthEnabled(enabled: Boolean) {
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[KEY_DEPTH_ENABLED] = enabled
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    override suspend fun updateShowKeyBorders(enabled: Boolean) {
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[KEY_SHOW_KEY_BORDERS] = enabled
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    override suspend fun updateQuickSwitchPair(firstEngineId: String, secondEngineId: String) {
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[KEY_QUICK_SWITCH_FIRST] = firstEngineId
                    prefs[KEY_QUICK_SWITCH_SECOND] = secondEngineId
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    override suspend fun applyImportedTheme(payload: SharedThemePayload) {
        val colors = CustomThemeColors(
            background = payload.colors.background or OPAQUE_ALPHA_MASK,
            candidateStripBackground = payload.colors.candidateStripBackground or OPAQUE_ALPHA_MASK,
            keyColor = payload.colors.keyColor or OPAQUE_ALPHA_MASK,
            modifierKeyColor = payload.colors.modifierKeyColor or OPAQUE_ALPHA_MASK,
            keyText = payload.colors.keyText or OPAQUE_ALPHA_MASK,
            hintText = payload.colors.hintText or OPAQUE_ALPHA_MASK,
            actionKeyAccent = payload.colors.actionKeyAccent or OPAQUE_ALPHA_MASK,
            keyPressHighlight = payload.colors.keyPressHighlight or OPAQUE_ALPHA_MASK,
            keyBorder = payload.colors.keyBorder or OPAQUE_ALPHA_MASK,
        )
        val cornerRadius = KeyCornerRadius.clampDp(payload.keyCornerRadiusDp)
        val dimPercent = CustomThemeBackdropConfig.clampImageDimPercent(payload.imageDimPercent)
        val blurOpacityPercent =
            CustomThemeBackdropConfig.clampBlurOpacityPercent(payload.blurOpacityPercent)
        val importedName = CustomThemeSlotsState.sanitizeOptionalSlotName(payload.name)
        val importedSpacebarText = CustomThemeSlotsState.sanitizeSpacebarText(payload.spacebarText)
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    val current = CustomThemeSlotsCodec.resolveFromPreferences(prefs)
                    val active = current.activeSlot
                    val updatedSlot = active.copy(
                        name = importedName ?: active.name,
                        colors = colors,
                        backdrop = active.backdrop.copy(
                            blurEnabled = payload.blurEnabled,
                            imageDimPercent = dimPercent,
                            blurOpacityPercent = blurOpacityPercent,
                        ),
                        spacebarText = importedSpacebarText,
                    )
                    val updatedSlots = current.slots.map { slot ->
                        if (slot.id == active.id) updatedSlot else slot
                    }
                    prefs[KEY_CUSTOM_SLOTS_JSON] = CustomThemeSlotsCodec.encode(updatedSlots)
                    prefs[KEY_ACTIVE_SLOT_ID] = active.id
                    prefs[KEY_CORNER_RADIUS_DP] = cornerRadius
                    prefs[KEY_SPACING_PRESET] = payload.keySpacing.name
                    prefs.remove(KEY_BUTTON_SIZE_PRESET)
                    prefs[KEY_DEPTH_ENABLED] = payload.keyDepthEnabled
                    prefs[KEY_SHOW_KEY_BORDERS] = payload.showKeyBorders
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    private suspend fun editActiveSlot(transform: (CustomThemeSlot) -> CustomThemeSlot) {
        editSlot(slotId = null, transform = transform)
    }

    private suspend fun editSlot(
        slotId: String?,
        transform: (CustomThemeSlot) -> CustomThemeSlot,
    ) {
        editSlotsState { state ->
            val targetId = slotId ?: state.activeSlot.id
            if (state.slots.none { it.id == targetId }) return@editSlotsState null
            val updated = state.slots.map { slot ->
                if (slot.id == targetId) transform(slot) else slot
            }
            state.copy(slots = updated, activeSlotId = state.activeSlot.id)
        }
    }

    private suspend fun editSlotsState(
        transform: (CustomThemeSlotsState) -> CustomThemeSlotsState?,
    ) {
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    val current = CustomThemeSlotsCodec.resolveFromPreferences(prefs)
                    val next = transform(current) ?: return@edit
                    prefs[KEY_CUSTOM_SLOTS_JSON] = CustomThemeSlotsCodec.encode(next.slots)
                    prefs[KEY_ACTIVE_SLOT_ID] = next.activeSlotId
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    companion object {
        private const val OPAQUE_ALPHA_MASK = 0xFF000000.toInt()
        val KEY_CUSTOM_SLOTS_JSON = stringPreferencesKey("custom_theme_slots_json")
        val KEY_ACTIVE_SLOT_ID = stringPreferencesKey("custom_theme_active_slot_id")
        val KEY_BACKGROUND = intPreferencesKey("custom_theme_background")
        val KEY_CANDIDATE_STRIP_BACKGROUND =
            intPreferencesKey("custom_theme_candidate_strip_background")
        val KEY_KEY_COLOR = intPreferencesKey("custom_theme_key_color")
        val KEY_MODIFIER_KEY_COLOR = intPreferencesKey("custom_theme_modifier_key_color")
        val KEY_KEY_BORDER = intPreferencesKey("custom_theme_key_border")
        val KEY_KEY_TEXT = intPreferencesKey("custom_theme_key_text")
        val KEY_HINT_TEXT = intPreferencesKey("custom_theme_hint_text")
        val KEY_ACTION_KEY_ACCENT = intPreferencesKey("custom_theme_action_key_accent")
        val KEY_KEY_PRESS_HIGHLIGHT = intPreferencesKey("custom_theme_key_press_highlight")
        val KEY_ACCENT_COLOR = intPreferencesKey("custom_theme_accent_color")
        val KEY_BG_IMAGE_PATH = stringPreferencesKey("custom_theme_bg_image_path")
        val KEY_CUSTOM_BLUR_ENABLED = booleanPreferencesKey("custom_theme_blur_enabled")
        val KEY_BG_DIM_PERCENT = intPreferencesKey("custom_theme_bg_dim_percent")
        val KEY_BLUR_OPACITY_PERCENT = intPreferencesKey("custom_theme_blur_opacity_percent")
        val KEY_FONT_SIZE_PERCENT = intPreferencesKey("key_font_size_percent")
        val KEY_FONT_SIZE_PRESET = stringPreferencesKey("key_font_size_preset")
        val KEY_SPACING_PRESET = stringPreferencesKey("key_spacing_preset")
        val KEY_BUTTON_SIZE_PRESET = stringPreferencesKey("key_button_size_preset")
        val KEY_CORNER_RADIUS_DP = intPreferencesKey("key_corner_radius_dp")
        val KEY_DEPTH_ENABLED = booleanPreferencesKey("key_depth_enabled")
        val KEY_SHOW_KEY_BORDERS = booleanPreferencesKey("show_key_borders")
        val KEY_QUICK_SWITCH_FIRST = stringPreferencesKey("quick_switch_first_engine")
        val KEY_QUICK_SWITCH_SECOND = stringPreferencesKey("quick_switch_second_engine")
    }
}

private val Context.customThemeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "latkwat_custom_theme",
)

/** Process-wide DataStore singleton shared between SettingsActivity and LatKwatImeService. */
object CustomThemeRegistry {
    @Volatile
    private var cachedRepository: CustomThemeRepository? = null

    fun get(context: Context): CustomThemeRepository {
        cachedRepository?.let { return it }
        return synchronized(this) {
            cachedRepository ?: DataStoreCustomThemeRepository(
                context.applicationContext.customThemeDataStore,
            ).also { cachedRepository = it }
        }
    }
}
