package me.htetoowai.latkwat.ui

import android.content.res.Configuration
import me.htetoowai.latkwat.prefs.ThemeMode

/** Flat dark and light color/dimension tokens for Canvas [KeyboardView], top strip, and popups. */
data class KeyboardTheme(
    val background: Int,
    val keyFill: Int,
    val keyPressedFill: Int,
    val modifierKeyFill: Int,
    val enterKeyFill: Int,
    val keyText: Int,
    val hintText: Int,
    val numberBarText: Int,
    val stripDivider: Int,
    val candidateChipFill: Int,
    val candidatePrimaryText: Int,
    val wordmarkText: Int,
    val popupBackground: Int,
    val popupHighlight: Int,
    val popupBorder: Int,
    val keyCornerRadiusDp: Float = 6f,
    val topStripHeightDp: Float = 42f,
) {
    companion object {
        val Dark = KeyboardTheme(
            background = 0xFF1C1F24.toInt(),
            keyFill = 0xFF2E333B.toInt(),
            keyPressedFill = 0xFF454C57.toInt(),
            modifierKeyFill = 0xFF24282F.toInt(),
            enterKeyFill = 0xFF3A404A.toInt(),
            keyText = 0xFFF5F7FA.toInt(),
            hintText = 0xFF9AA2AE.toInt(),
            numberBarText = 0xFFE5E9F0.toInt(),
            stripDivider = 0xFF2B3038.toInt(),
            candidateChipFill = 0xFF282D35.toInt(),
            candidatePrimaryText = 0xFFF5F7FA.toInt(),
            wordmarkText = 0xFFB8C0CC.toInt(),
            popupBackground = 0xFF363C46.toInt(),
            popupHighlight = 0xFF4E5664.toInt(),
            popupBorder = 0xFF4E5664.toInt(),
        )

        val Light = KeyboardTheme(
            background = 0xFFECEFF4.toInt(),
            keyFill = 0xFFFFFFFF.toInt(),
            keyPressedFill = 0xFFD8DEE9.toInt(),
            modifierKeyFill = 0xFFDCE1E9.toInt(),
            enterKeyFill = 0xFFC8D0DC.toInt(),
            keyText = 0xFF1E232A.toInt(),
            hintText = 0xFF6B7280.toInt(),
            numberBarText = 0xFF2E3440.toInt(),
            stripDivider = 0xFFD5DCE6.toInt(),
            candidateChipFill = 0xFFE2E6EE.toInt(),
            candidatePrimaryText = 0xFF1E232A.toInt(),
            wordmarkText = 0xFF4C566A.toInt(),
            popupBackground = 0xFFFFFFFF.toInt(),
            popupHighlight = 0xFFD8DEE9.toInt(),
            popupBorder = 0xFFC8D0DC.toInt(),
        )

        fun fromConfiguration(configuration: Configuration, themeMode: ThemeMode): KeyboardTheme =
            when (themeMode) {
                ThemeMode.DARK -> Dark
                ThemeMode.LIGHT -> Light
                ThemeMode.SYSTEM -> {
                    val nightMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    if (nightMode == Configuration.UI_MODE_NIGHT_YES) Dark else Light
                }
            }
    }
}
