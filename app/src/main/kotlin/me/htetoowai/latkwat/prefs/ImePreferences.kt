package me.htetoowai.latkwat.prefs

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import me.htetoowai.latkwat.core.BurmeseTypingStyle

/** Theme preference controlling light/dark/frosted/custom keyboard palette selection. */
enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
    FROSTED_DARK,
    FROSTED_LIGHT,
    CUSTOM,
    ;

    /** Whether this mode uses Android 12+ cross-window frosted glass blur. */
    val isFrosted: Boolean
        get() = this == FROSTED_DARK || this == FROSTED_LIGHT

    /** Resolves frosted modes to Dark/Light on unsupported Android 11 and below devices. */
    fun resolveForApi(sdkInt: Int = Build.VERSION.SDK_INT): ThemeMode =
        when {
            sdkInt >= FROSTED_MIN_API -> this
            this == FROSTED_DARK -> DARK
            this == FROSTED_LIGHT -> LIGHT
            else -> this
        }

    companion object {
        const val FROSTED_MIN_API = 31

        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

/** Portrait row height presets balancing compactness and Bagan proportions. */
enum class KeyboardHeightPreset(val portraitRowHeightDp: Float) {
    COMPACT(48f),
    NORMAL(56f),
    TALL(62f),
    ;

    companion object {
        fun fromStored(value: String?): KeyboardHeightPreset =
            when (value) {
                "BAGAN" -> NORMAL
                else -> entries.firstOrNull { it.name == value } ?: NORMAL
            }
    }
}

/** Auto-commit + slide-left delay presets for the Handwriting Pad (`null` disables auto-shift). */
enum class HandwritingAutoShiftDelay(val delayMs: Long?) {
    FAST(1_000L),
    NORMAL(1_800L),
    SLOW(2_500L),
    OFF(null),
    ;

    companion object {
        fun fromStored(value: String?): HandwritingAutoShiftDelay =
            entries.firstOrNull { it.name == value } ?: NORMAL
    }
}

/** Reactive settings contract shared between the IME service and future Settings UI. */
interface ImePreferences {
    var themeMode: ThemeMode
    var keyboardHeightPreset: KeyboardHeightPreset
    var keyboardBottomPaddingDp: Int
    var numberBarVisible: Boolean
    var hapticEnabled: Boolean
    var soundEnabled: Boolean
    var activeEngineId: String
    var burmeseTypingStyle: BurmeseTypingStyle
    var doubleTapEnabled: Boolean
    var doubleSpacePeriodEnabled: Boolean
    var autoCapitalizeEnabled: Boolean
    var handwritingAutoShiftDelay: HandwritingAutoShiftDelay
    var frostedOpacityPercent: Int
    var japaneseEnabled: Boolean
    var japaneseLayoutId: String
    var koreanEnabled: Boolean
    var clipboardHistoryEnabled: Boolean
    var lastSeenVersion: String?

    fun hasPriorUserPrefs(): Boolean
    fun recordVersionSeenIfUnset(version: String)

    fun registerListener(listener: (key: String) -> Unit)
    fun unregisterListener(listener: (key: String) -> Unit)

    companion object {
        const val DEFAULT_JAPANESE_LAYOUT_ID = "romaji_qwerty"
        const val FLICK_JAPANESE_LAYOUT_ID = "flick_12"

        /** Normalizes stored Japanese layout IDs to either `"romaji_qwerty"` or `"flick_12"`. */
        fun normalizeJapaneseLayoutId(value: String?): String =
            if (value == FLICK_JAPANESE_LAYOUT_ID) FLICK_JAPANESE_LAYOUT_ID else DEFAULT_JAPANESE_LAYOUT_ID

        const val MIN_FROSTED_OPACITY_PERCENT = 40
        const val MAX_FROSTED_OPACITY_PERCENT = 90
        const val FROSTED_OPACITY_STEP_PERCENT = 5
        const val DEFAULT_FROSTED_OPACITY_PERCENT = 70

        /** Clamps and snaps Frosted Glass backdrop opacity to 40%..90% in 5% steps. */
        fun clampFrostedOpacityPercent(percent: Int): Int {
            val clamped = percent.coerceIn(MIN_FROSTED_OPACITY_PERCENT, MAX_FROSTED_OPACITY_PERCENT)
            val offset = clamped - MIN_FROSTED_OPACITY_PERCENT
            val snappedSteps = (offset + FROSTED_OPACITY_STEP_PERCENT / 2) / FROSTED_OPACITY_STEP_PERCENT
            return (MIN_FROSTED_OPACITY_PERCENT + snappedSteps * FROSTED_OPACITY_STEP_PERCENT)
                .coerceIn(MIN_FROSTED_OPACITY_PERCENT, MAX_FROSTED_OPACITY_PERCENT)
        }

        const val MIN_BOTTOM_PADDING_DP = 0
        const val MAX_BOTTOM_PADDING_DP = 48
        const val BOTTOM_PADDING_STEP_DP = 4
        const val DEFAULT_BOTTOM_PADDING_DP = 0

        /** Clamps and snaps optional keyboard bottom padding to 0..48dp in 4dp steps. */
        fun clampBottomPaddingDp(valueDp: Int): Int {
            val clamped = valueDp.coerceIn(MIN_BOTTOM_PADDING_DP, MAX_BOTTOM_PADDING_DP)
            val snappedSteps = (clamped + BOTTOM_PADDING_STEP_DP / 2) / BOTTOM_PADDING_STEP_DP
            return (snappedSteps * BOTTOM_PADDING_STEP_DP)
                .coerceIn(MIN_BOTTOM_PADDING_DP, MAX_BOTTOM_PADDING_DP)
        }
    }
}

/** Synchronous [SharedPreferences] implementation for zero-flicker IME startup. */
class SharedPreferencesImePreferences internal constructor(
    private val prefs: SharedPreferences,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : ImePreferences {

    constructor(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        sdkInt = sdkInt,
    )

    private val listeners = linkedSetOf<(String) -> Unit>()

    // Retain strong reference because SharedPreferences keeps listeners in a WeakHashMap.
    private val spListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != null) {
            listeners.toList().forEach { it.invoke(key) }
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(spListener)
    }

    override var themeMode: ThemeMode
        get() = ThemeMode.fromStored(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name))
            .resolveForApi(sdkInt)
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    override var keyboardHeightPreset: KeyboardHeightPreset
        get() = KeyboardHeightPreset.fromStored(
            prefs.getString(KEY_KEYBOARD_HEIGHT, KeyboardHeightPreset.NORMAL.name),
        )
        set(value) {
            prefs.edit().putString(KEY_KEYBOARD_HEIGHT, value.name).apply()
        }

    override var keyboardBottomPaddingDp: Int
        get() = ImePreferences.clampBottomPaddingDp(
            prefs.getInt(KEY_KEYBOARD_BOTTOM_PADDING_DP, ImePreferences.DEFAULT_BOTTOM_PADDING_DP),
        )
        set(value) {
            prefs.edit()
                .putInt(KEY_KEYBOARD_BOTTOM_PADDING_DP, ImePreferences.clampBottomPaddingDp(value))
                .apply()
        }

    override var numberBarVisible: Boolean
        get() = prefs.getBoolean(KEY_NUMBER_BAR_VISIBLE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_NUMBER_BAR_VISIBLE, value).apply()
        }

    override var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, value).apply()
        }

    override var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()
        }

    override var activeEngineId: String
        get() = prefs.getString(KEY_ACTIVE_ENGINE_ID, DEFAULT_ENGINE_ID) ?: DEFAULT_ENGINE_ID
        set(value) {
            prefs.edit().putString(KEY_ACTIVE_ENGINE_ID, value).apply()
        }

    override var burmeseTypingStyle: BurmeseTypingStyle
        get() = BurmeseTypingStyle.fromStored(
            prefs.getString(KEY_BURMESE_TYPING_STYLE, BurmeseTypingStyle.BAGAN.name),
        )
        set(value) {
            prefs.edit().putString(KEY_BURMESE_TYPING_STYLE, value.name).apply()
        }

    override var doubleTapEnabled: Boolean
        get() = prefs.getBoolean(KEY_DOUBLE_TAP_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DOUBLE_TAP_ENABLED, value).apply()
        }

    override var doubleSpacePeriodEnabled: Boolean
        get() = prefs.getBoolean(KEY_DOUBLE_SPACE_PERIOD, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DOUBLE_SPACE_PERIOD, value).apply()
        }

    override var autoCapitalizeEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CAPITALIZE_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_CAPITALIZE_ENABLED, value).apply()
        }

    override var handwritingAutoShiftDelay: HandwritingAutoShiftDelay
        get() = HandwritingAutoShiftDelay.fromStored(
            prefs.getString(KEY_HANDWRITING_AUTO_SHIFT_DELAY, HandwritingAutoShiftDelay.NORMAL.name),
        )
        set(value) {
            prefs.edit().putString(KEY_HANDWRITING_AUTO_SHIFT_DELAY, value.name).apply()
        }

    override var frostedOpacityPercent: Int
        get() = ImePreferences.clampFrostedOpacityPercent(
            prefs.getInt(KEY_FROSTED_OPACITY_PERCENT, ImePreferences.DEFAULT_FROSTED_OPACITY_PERCENT),
        )
        set(value) {
            prefs.edit()
                .putInt(KEY_FROSTED_OPACITY_PERCENT, ImePreferences.clampFrostedOpacityPercent(value))
                .apply()
        }

    // Opt-in Japanese mode (off by default; enabled via JapaneseSettingsScreen).
    override var japaneseEnabled: Boolean
        get() = prefs.getBoolean(KEY_JAPANESE_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_JAPANESE_ENABLED, value).apply()
        }

    override var japaneseLayoutId: String
        get() = ImePreferences.normalizeJapaneseLayoutId(
            prefs.getString(KEY_JAPANESE_LAYOUT_ID, ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID),
        )
        set(value) {
            prefs.edit().putString(
                KEY_JAPANESE_LAYOUT_ID,
                ImePreferences.normalizeJapaneseLayoutId(value),
            ).apply()
        }

    // Opt-in Korean 2-Bulsik mode (off by default; enabled via KoreanSettingsScreen).
    override var koreanEnabled: Boolean
        get() = prefs.getBoolean(KEY_KOREAN_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_KOREAN_ENABLED, value).apply()
        }

    override var clipboardHistoryEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLIPBOARD_HISTORY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CLIPBOARD_HISTORY_ENABLED, value).apply()
        }

    override var lastSeenVersion: String?
        get() = prefs.getString(KEY_LAST_SEEN_VERSION, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_LAST_SEEN_VERSION, value).apply()
        }

    override fun hasPriorUserPrefs(): Boolean =
        prefs.all.keys.any { it != KEY_LAST_SEEN_VERSION }

    override fun recordVersionSeenIfUnset(version: String) {
        if (lastSeenVersion == null) {
            lastSeenVersion = version
        }
    }

    override fun registerListener(listener: (key: String) -> Unit) {
        listeners.add(listener)
    }

    override fun unregisterListener(listener: (key: String) -> Unit) {
        listeners.remove(listener)
    }

    companion object {
        const val PREFS_NAME = "latkwat_prefs"
        const val KEY_THEME_MODE = "pref_theme_mode"
        const val KEY_KEYBOARD_HEIGHT = "pref_keyboard_height"
        const val KEY_KEYBOARD_BOTTOM_PADDING_DP = "pref_keyboard_bottom_padding_dp"
        const val KEY_FROSTED_OPACITY_PERCENT = "pref_frosted_opacity_percent"
        const val KEY_NUMBER_BAR_VISIBLE = "pref_number_bar_visible"
        const val KEY_HAPTIC_ENABLED = "pref_haptic_enabled"
        const val KEY_SOUND_ENABLED = "pref_sound_enabled"
        const val KEY_ACTIVE_ENGINE_ID = "pref_active_engine_id"
        const val KEY_BURMESE_TYPING_STYLE = "pref_burmese_typing_style"
        const val KEY_DOUBLE_TAP_ENABLED = "pref_double_tap_enabled"
        const val KEY_DOUBLE_SPACE_PERIOD = "pref_double_space_period"
        const val KEY_AUTO_CAPITALIZE_ENABLED = "pref_auto_capitalize_enabled"
        const val KEY_HANDWRITING_AUTO_SHIFT_DELAY = "pref_handwriting_auto_shift_delay"
        const val KEY_JAPANESE_ENABLED = "pref_japanese_enabled"
        const val KEY_JAPANESE_LAYOUT_ID = "pref_japanese_layout_id"
        const val KEY_KOREAN_ENABLED = "pref_korean_enabled"
        const val KEY_CLIPBOARD_HISTORY_ENABLED = "pref_clipboard_history_enabled"
        const val KEY_LAST_SEEN_VERSION = "pref_last_seen_version"
        private const val DEFAULT_ENGINE_ID = "en"
    }
}
