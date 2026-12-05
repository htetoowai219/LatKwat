package me.htetoowai.latkwat.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.htetoowai.latkwat.prefs.ThemeMode

private val LatKwatDarkColorScheme = darkColorScheme(
    primary = Color(0xFF9BB5CE),
    onPrimary = Color(0xFF132B40),
    primaryContainer = Color(0xFF48637E),
    onPrimaryContainer = Color(0xFFF2F7FC),
    secondary = Color(0xFFB4C2D0),
    onSecondary = Color(0xFF22303D),
    secondaryContainer = Color(0xFF334150),
    onSecondaryContainer = Color(0xFFD6E4F0),
    tertiary = Color(0xFFD0BFE8),
    onTertiary = Color(0xFF362A4A),
    tertiaryContainer = Color(0xFF7E7096),
    onTertiaryContainer = Color(0xFFFFFFFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF141619),
    onBackground = Color(0xFFE4E6EB),
    surface = Color(0xFF141619),
    onSurface = Color(0xFFE4E6EB),
    surfaceVariant = Color(0xFF3A404A),
    onSurfaceVariant = Color(0xFFB4BAC4),
    surfaceDim = Color(0xFF141619),
    surfaceBright = Color(0xFF343A44),
    surfaceContainerLowest = Color(0xFF0F1114),
    surfaceContainerLow = Color(0xFF1B1E23),
    surfaceContainer = Color(0xFF22262C),
    surfaceContainerHigh = Color(0xFF2B3038),
    surfaceContainerHighest = Color(0xFF343A44),
    outline = Color(0xFF7D8590),
    outlineVariant = Color(0xFF3A404A),
    inverseSurface = Color(0xFFE4E6EB),
    inverseOnSurface = Color(0xFF2E3136),
    inversePrimary = Color(0xFF3B5B78),
)

private val LatKwatLightColorScheme = lightColorScheme(
    primary = Color(0xFF3B5B78),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF557694),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF51606F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E2EE),
    onSecondaryContainer = Color(0xFF1B3247),
    tertiary = Color(0xFF65587B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF7E7096),
    onTertiaryContainer = Color(0xFFFFFFFF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF3F5F8),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF3F5F8),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFDDE3EB),
    onSurfaceVariant = Color(0xFF474E57),
    surfaceDim = Color(0xFFD8DFE7),
    surfaceBright = Color(0xFFF3F5F8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFE9EDF2),
    surfaceContainer = Color(0xFFE1E6EC),
    surfaceContainerHigh = Color(0xFFD8DFE7),
    surfaceContainerHighest = Color(0xFFCFD7E0),
    outline = Color(0xFF717983),
    outlineVariant = Color(0xFFC4CBD4),
    inverseSurface = Color(0xFF2E3136),
    inverseOnSurface = Color(0xFFF0F2F5),
    inversePrimary = Color(0xFF9BB5CE),
)

/** Monospace metadata typography token matching `mono-sm` in `latkwat_design_system.md`. */
val LatKwatMonoSmall = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 16.sp,
    letterSpacing = 0.sp,
)

private val LatKwatTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 24.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
)

private val LatKwatShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Resolves whether dark colors should be active for the given [themeMode] and system state. */
fun resolveDarkTheme(themeMode: ThemeMode, isSystemDark: Boolean): Boolean =
    when (themeMode) {
        ThemeMode.SYSTEM,
        ThemeMode.CUSTOM,
        -> isSystemDark
        ThemeMode.DARK,
        ThemeMode.FROSTED_DARK,
        -> true
        ThemeMode.LIGHT,
        ThemeMode.FROSTED_LIGHT,
        -> false
    }

/** Minimalist Material 3 theme using botanical sage, forest-charcoal dark, and milky oat-cream light tokens. */
@Composable
fun LatKwatSettingsTheme(
    themeMode: ThemeMode,
    content: @Composable (isDarkTheme: Boolean) -> Unit,
) {
    val isDarkTheme = resolveDarkTheme(themeMode = themeMode, isSystemDark = isSystemInDarkTheme())
    MaterialTheme(
        colorScheme = if (isDarkTheme) LatKwatDarkColorScheme else LatKwatLightColorScheme,
        typography = LatKwatTypography,
        shapes = LatKwatShapes,
        content = { content(isDarkTheme) },
    )
}
