package me.htetoowai.latkwat.ui

import android.content.res.Configuration
import me.htetoowai.latkwat.prefs.CustomThemeColors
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
    val keyBorder: Int = 0x804E5664.toInt(),
    val keyCornerRadiusDp: Float = 6f,
    val topStripHeightDp: Float = 42f,
) {
    /** ITU-R BT.601 luminance check on [background] so IME navigation bar icons stay legible. */
    fun isLightBackground(): Boolean {
        val r = (background ushr 16) and 0xFF
        val g = (background ushr 8) and 0xFF
        val b = background and 0xFF
        val luminance = 0.299 * r + 0.587 * g + 0.114 * b
        return luminance >= 128.0
    }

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
            keyBorder = 0x804E5664.toInt(),
        )

        val Light = KeyboardTheme(
            background = 0xFFE9EDF2.toInt(),
            keyFill = 0xFFFFFFFF.toInt(),
            keyPressedFill = 0xFFD8DFE7.toInt(),
            modifierKeyFill = 0xFFDDE3EB.toInt(),
            enterKeyFill = 0xFFD5E2EE.toInt(),
            keyText = 0xFF191C20.toInt(),
            hintText = 0xFF717983.toInt(),
            numberBarText = 0xFF474E57.toInt(),
            stripDivider = 0xFFD8DFE7.toInt(),
            candidateChipFill = 0xFFE1E6EC.toInt(),
            candidatePrimaryText = 0xFF191C20.toInt(),
            wordmarkText = 0xFF474E57.toInt(),
            popupBackground = 0xFFFFFFFF.toInt(),
            popupHighlight = 0xFFD5E2EE.toInt(),
            popupBorder = 0xFFC4CBD4.toInt(),
            keyBorder = 0x80C4CBD4.toInt(),
        )

        fun fromCustom(custom: CustomThemeColors): KeyboardTheme = KeyboardTheme(
            background = custom.background,
            keyFill = custom.keyColor,
            keyPressedFill = custom.accentColor,
            modifierKeyFill = custom.modifierKeyColor,
            enterKeyFill = custom.accentColor,
            keyText = custom.keyText,
            hintText = custom.hintText,
            numberBarText = custom.keyText,
            stripDivider = custom.modifierKeyColor,
            candidateChipFill = custom.modifierKeyColor,
            candidatePrimaryText = custom.keyText,
            wordmarkText = custom.hintText,
            popupBackground = custom.modifierKeyColor,
            popupHighlight = custom.accentColor,
            popupBorder = custom.accentColor,
            keyBorder = (custom.hintText and 0x00FFFFFF) or 0x4D000000,
        )

        fun fromConfiguration(
            configuration: Configuration,
            themeMode: ThemeMode,
            customColors: CustomThemeColors = CustomThemeColors.Default,
        ): KeyboardTheme =
            when (themeMode) {
                ThemeMode.DARK -> Dark
                ThemeMode.LIGHT -> Light
                ThemeMode.CUSTOM -> fromCustom(customColors)
                ThemeMode.SYSTEM -> {
                    val nightMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    if (nightMode == Configuration.UI_MODE_NIGHT_YES) Dark else Light
                }
            }
    }
}
