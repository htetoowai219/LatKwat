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

/** Editable custom theme color slots matching the 6 user-configurable keyboard channels. */
enum class CustomThemeColorSlot {
    BACKGROUND,
    KEY_COLOR,
    MODIFIER_KEY_COLOR,
    KEY_TEXT,
    HINT_TEXT,
    ACCENT_COLOR,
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

/** 6-channel ARGB palette for [ThemeMode.CUSTOM]. Defaults match LatKwat's dark base palette. */
data class CustomThemeColors(
    val background: Int = DEFAULT_BACKGROUND,
    val keyColor: Int = DEFAULT_KEY_COLOR,
    val modifierKeyColor: Int = DEFAULT_MODIFIER_KEY_COLOR,
    val keyText: Int = DEFAULT_KEY_TEXT,
    val hintText: Int = DEFAULT_HINT_TEXT,
    val accentColor: Int = DEFAULT_ACCENT_COLOR,
) {
    fun colorFor(slot: CustomThemeColorSlot): Int =
        when (slot) {
            CustomThemeColorSlot.BACKGROUND -> background
            CustomThemeColorSlot.KEY_COLOR -> keyColor
            CustomThemeColorSlot.MODIFIER_KEY_COLOR -> modifierKeyColor
            CustomThemeColorSlot.KEY_TEXT -> keyText
            CustomThemeColorSlot.HINT_TEXT -> hintText
            CustomThemeColorSlot.ACCENT_COLOR -> accentColor
        }

    fun withColor(slot: CustomThemeColorSlot, argb: Int): CustomThemeColors {
        val opaque = argb or OPAQUE_ALPHA_MASK
        return when (slot) {
            CustomThemeColorSlot.BACKGROUND -> copy(background = opaque)
            CustomThemeColorSlot.KEY_COLOR -> copy(keyColor = opaque)
            CustomThemeColorSlot.MODIFIER_KEY_COLOR -> copy(modifierKeyColor = opaque)
            CustomThemeColorSlot.KEY_TEXT -> copy(keyText = opaque)
            CustomThemeColorSlot.HINT_TEXT -> copy(hintText = opaque)
            CustomThemeColorSlot.ACCENT_COLOR -> copy(accentColor = opaque)
        }
    }

    companion object {
        private const val OPAQUE_ALPHA_MASK = 0xFF000000.toInt()
        const val DEFAULT_BACKGROUND = 0xFF1C1F24.toInt()
        const val DEFAULT_KEY_COLOR = 0xFF2E333B.toInt()
        const val DEFAULT_MODIFIER_KEY_COLOR = 0xFF24282F.toInt()
        const val DEFAULT_KEY_TEXT = 0xFFF5F7FA.toInt()
        const val DEFAULT_HINT_TEXT = 0xFF9AA2AE.toInt()
        const val DEFAULT_ACCENT_COLOR = 0xFF5E81AC.toInt()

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

/** Persistence contract for [CustomThemeColors], [KeyFontSize], key borders, and [QuickSwitchPair]. */
interface CustomThemeRepository {
    val customColorsFlow: Flow<CustomThemeColors>
    val keyFontSizePercentFlow: Flow<Int>
    val showKeyBordersFlow: Flow<Boolean>
    val quickSwitchPairFlow: Flow<QuickSwitchPair>
    suspend fun updateColor(slot: CustomThemeColorSlot, argb: Int)
    suspend fun resetToDefault()
    suspend fun updateKeyFontSizePercent(percent: Int)
    suspend fun updateShowKeyBorders(enabled: Boolean)
    suspend fun updateQuickSwitchPair(firstEngineId: String, secondEngineId: String)
}

/** Jetpack DataStore Preferences implementation storing custom theme colors and key font scale. */
class DataStoreCustomThemeRepository(
    private val dataStore: DataStore<Preferences>,
) : CustomThemeRepository {

    override val customColorsFlow: Flow<CustomThemeColors> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            CustomThemeColors(
                background = prefs[KEY_BACKGROUND] ?: CustomThemeColors.DEFAULT_BACKGROUND,
                keyColor = prefs[KEY_KEY_COLOR] ?: CustomThemeColors.DEFAULT_KEY_COLOR,
                modifierKeyColor = prefs[KEY_MODIFIER_KEY_COLOR]
                    ?: CustomThemeColors.DEFAULT_MODIFIER_KEY_COLOR,
                keyText = prefs[KEY_KEY_TEXT] ?: CustomThemeColors.DEFAULT_KEY_TEXT,
                hintText = prefs[KEY_HINT_TEXT] ?: CustomThemeColors.DEFAULT_HINT_TEXT,
                accentColor = prefs[KEY_ACCENT_COLOR] ?: CustomThemeColors.DEFAULT_ACCENT_COLOR,
            )
        }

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

    override suspend fun updateColor(slot: CustomThemeColorSlot, argb: Int) {
        val opaque = argb or OPAQUE_ALPHA_MASK
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs[keyForSlot(slot)] = opaque
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
        }
    }

    override suspend fun resetToDefault() {
        withContext(NonCancellable) {
            try {
                dataStore.edit { prefs ->
                    prefs.remove(KEY_BACKGROUND)
                    prefs.remove(KEY_KEY_COLOR)
                    prefs.remove(KEY_MODIFIER_KEY_COLOR)
                    prefs.remove(KEY_KEY_TEXT)
                    prefs.remove(KEY_HINT_TEXT)
                    prefs.remove(KEY_ACCENT_COLOR)
                }
            } catch (_: IOException) {
                // Preserve in-memory state if disk persistence fails.
            }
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

    private fun keyForSlot(slot: CustomThemeColorSlot): Preferences.Key<Int> =
        when (slot) {
            CustomThemeColorSlot.BACKGROUND -> KEY_BACKGROUND
            CustomThemeColorSlot.KEY_COLOR -> KEY_KEY_COLOR
            CustomThemeColorSlot.MODIFIER_KEY_COLOR -> KEY_MODIFIER_KEY_COLOR
            CustomThemeColorSlot.KEY_TEXT -> KEY_KEY_TEXT
            CustomThemeColorSlot.HINT_TEXT -> KEY_HINT_TEXT
            CustomThemeColorSlot.ACCENT_COLOR -> KEY_ACCENT_COLOR
        }

    companion object {
        private const val OPAQUE_ALPHA_MASK = 0xFF000000.toInt()
        val KEY_BACKGROUND = intPreferencesKey("custom_theme_background")
        val KEY_KEY_COLOR = intPreferencesKey("custom_theme_key_color")
        val KEY_MODIFIER_KEY_COLOR = intPreferencesKey("custom_theme_modifier_key_color")
        val KEY_KEY_TEXT = intPreferencesKey("custom_theme_key_text")
        val KEY_HINT_TEXT = intPreferencesKey("custom_theme_hint_text")
        val KEY_ACCENT_COLOR = intPreferencesKey("custom_theme_accent_color")
        val KEY_FONT_SIZE_PERCENT = intPreferencesKey("key_font_size_percent")
        val KEY_FONT_SIZE_PRESET = stringPreferencesKey("key_font_size_preset")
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
