package me.htetoowai.latkwat.core

/** Configurable 2-language pair toggled by quick-tapping the Globe key. */
data class QuickSwitchPair(
    val firstEngineId: String = QuickSwitchPolicy.DEFAULT_FIRST_ENGINE_ID,
    val secondEngineId: String = QuickSwitchPolicy.DEFAULT_SECOND_ENGINE_ID,
)

/** Display metadata for an enabled internal input engine across switcher surfaces. */
data class SwitchableLanguageOption(
    val engineId: String,
    val displayName: String,
    val shortLabel: String,
)

/**
 * Pure-Kotlin helper governing quick-tap Globe toggling and active-layout resolution.
 */
object QuickSwitchPolicy {
    const val DEFAULT_FIRST_ENGINE_ID: String = "en"
    const val DEFAULT_SECOND_ENGINE_ID: String = "my"

    /**
     * Normalizes [pair] so both endpoints reference enabled engines and remain distinct
     * whenever at least two enabled languages exist.
     */
    fun normalize(pair: QuickSwitchPair, enabledEngineIds: List<String>): QuickSwitchPair {
        if (enabledEngineIds.isEmpty()) return pair
        if (enabledEngineIds.size == 1) {
            val only = enabledEngineIds.first()
            return QuickSwitchPair(firstEngineId = only, secondEngineId = only)
        }

        val first = if (pair.firstEngineId in enabledEngineIds) {
            pair.firstEngineId
        } else {
            enabledEngineIds.first()
        }
        val second = pair.secondEngineId.takeIf { it in enabledEngineIds && it != first }
            ?: enabledEngineIds.firstOrNull { it != first }
            ?: first
        return QuickSwitchPair(firstEngineId = first, secondEngineId = second)
    }

    /**
     * Returns the target engine ID for a quick tap on [KeyCodes.GLOBE].
     *
     * Toggles strictly between `first` and `second` in the normalized pair, or jumps to
     * `first` when [currentEngineId] is a third language outside the pair.
     */
    fun nextOnQuickTap(
        currentEngineId: String,
        enabledEngineIds: List<String>,
        configuredPair: QuickSwitchPair,
    ): String {
        if (enabledEngineIds.isEmpty()) return currentEngineId
        if (enabledEngineIds.size == 1) return enabledEngineIds.first()

        val normalized = normalize(configuredPair, enabledEngineIds)
        return when (currentEngineId) {
            normalized.firstEngineId -> normalized.secondEngineId
            normalized.secondEngineId -> normalized.firstEngineId
            else -> normalized.firstEngineId
        }
    }

    /** Returns compact display badge for Hold-Globe strips and compact switchers. */
    fun shortLabelForEngine(engineId: String, fallbackName: String = engineId.uppercase()): String =
        when (engineId) {
            "en" -> "EN"
            "my" -> "မြန်မာ"
            "ja" -> "日本語"
            "ko" -> "한국어"
            else -> fallbackName
        }

    /** Resolves the active [KeyboardLayoutVariant] for [engine] given [state], or null if none. */
    fun activeLayoutVariant(engine: InputEngine, state: KeyboardState): KeyboardLayoutVariant? {
        val layouts = engine.supportedLayouts()
        if (layouts.isEmpty()) return null
        val selectedId = state.activeLayoutIds[engine.id]
        return layouts.firstOrNull { it.id == selectedId } ?: layouts.first()
    }

    /** Cycles to the next [KeyboardLayoutVariant.id] for [engine], or null if single-layout. */
    fun nextLayoutId(engine: InputEngine, state: KeyboardState): String? {
        val layouts = engine.supportedLayouts()
        if (layouts.size <= 1) return null
        val current = activeLayoutVariant(engine, state) ?: return layouts.first().id
        val currentIndex = layouts.indexOfFirst { it.id == current.id }
        val nextIndex = if (currentIndex < 0) 0 else (currentIndex + 1) % layouts.size
        return layouts[nextIndex].id
    }
}
