package me.htetoowai.latkwat.ui

import android.content.res.Configuration
import android.os.Build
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

        val FrostedDark = KeyboardTheme(
            background = 0xAD0F172A.toInt(),
            keyFill = 0x24FFFFFF.toInt(),
            keyPressedFill = 0x52FFFFFF.toInt(),
            modifierKeyFill = 0x38FFFFFF.toInt(),
            enterKeyFill = 0x38FFFFFF.toInt(),
            keyText = 0xFFF8FAFC.toInt(),
            hintText = 0xFFCBD5E1.toInt(),
            numberBarText = 0xFFF8FAFC.toInt(),
            stripDivider = 0x1FFFFFFF.toInt(),
            candidateChipFill = 0x38FFFFFF.toInt(),
            candidatePrimaryText = 0xFFF8FAFC.toInt(),
            wordmarkText = 0xFFCBD5E1.toInt(),
            popupBackground = 0xEB0F172A.toInt(),
            popupHighlight = 0xFF334155.toInt(),
            popupBorder = 0x38FFFFFF.toInt(),
            keyBorder = 0x1FFFFFFF.toInt(),
        )

        val FrostedDarkOpaque = KeyboardTheme(
            background = 0xFF0F172A.toInt(),
            keyFill = 0xFF1E293B.toInt(),
            keyPressedFill = 0xFF334155.toInt(),
            modifierKeyFill = 0xFF283548.toInt(),
            enterKeyFill = 0xFF334155.toInt(),
            keyText = 0xFFF8FAFC.toInt(),
            hintText = 0xFF94A3B8.toInt(),
            numberBarText = 0xFFF8FAFC.toInt(),
            stripDivider = 0xFF1E293B.toInt(),
            candidateChipFill = 0xFF283548.toInt(),
            candidatePrimaryText = 0xFFF8FAFC.toInt(),
            wordmarkText = 0xFF94A3B8.toInt(),
            popupBackground = 0xFF1E293B.toInt(),
            popupHighlight = 0xFF334155.toInt(),
            popupBorder = 0xFF475569.toInt(),
            keyBorder = 0x38FFFFFF.toInt(),
        )

        val FrostedLight = KeyboardTheme(
            background = 0xBDF1F5F9.toInt(),
            keyFill = 0x9EFFFFFF.toInt(),
            keyPressedFill = 0xE6E2E8F0.toInt(),
            modifierKeyFill = 0xCCFFFFFF.toInt(),
            enterKeyFill = 0xCCFFFFFF.toInt(),
            keyText = 0xFF0F172A.toInt(),
            hintText = 0xFF475569.toInt(),
            numberBarText = 0xFF0F172A.toInt(),
            stripDivider = 0x1A0F172A.toInt(),
            candidateChipFill = 0xCCFFFFFF.toInt(),
            candidatePrimaryText = 0xFF0F172A.toInt(),
            wordmarkText = 0xFF475569.toInt(),
            popupBackground = 0xF0FFFFFF.toInt(),
            popupHighlight = 0xFFE2E8F0.toInt(),
            popupBorder = 0x330F172A.toInt(),
            keyBorder = 0x1A0F172A.toInt(),
        )

        val FrostedLightOpaque = KeyboardTheme(
            background = 0xFFF1F5F9.toInt(),
            keyFill = 0xFFFFFFFF.toInt(),
            keyPressedFill = 0xFFCBD5E1.toInt(),
            modifierKeyFill = 0xFFE2E8F0.toInt(),
            enterKeyFill = 0xFFCBD5E1.toInt(),
            keyText = 0xFF0F172A.toInt(),
            hintText = 0xFF475569.toInt(),
            numberBarText = 0xFF0F172A.toInt(),
            stripDivider = 0xFFCBD5E1.toInt(),
            candidateChipFill = 0xFFE2E8F0.toInt(),
            candidatePrimaryText = 0xFF0F172A.toInt(),
            wordmarkText = 0xFF475569.toInt(),
            popupBackground = 0xFFFFFFFF.toInt(),
            popupHighlight = 0xFFE2E8F0.toInt(),
            popupBorder = 0xFF94A3B8.toInt(),
            keyBorder = 0x1A0F172A.toInt(),
        )

        const val FROSTED_BLUR_RADIUS_DP = 28f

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
            sdkInt: Int = Build.VERSION.SDK_INT,
            isCrossWindowBlurEnabled: Boolean = true,
        ): KeyboardTheme =
            when (themeMode.resolveForApi(sdkInt)) {
                ThemeMode.DARK -> Dark
                ThemeMode.LIGHT -> Light
                ThemeMode.FROSTED_DARK -> if (isCrossWindowBlurEnabled) FrostedDark else FrostedDarkOpaque
                ThemeMode.FROSTED_LIGHT -> if (isCrossWindowBlurEnabled) FrostedLight else FrostedLightOpaque
                ThemeMode.CUSTOM -> fromCustom(customColors)
                ThemeMode.SYSTEM -> {
                    val nightMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    if (nightMode == Configuration.UI_MODE_NIGHT_YES) Dark else Light
                }
            }
    }
}
