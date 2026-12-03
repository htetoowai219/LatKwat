package me.htetoowai.latkwat.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import me.htetoowai.latkwat.prefs.ThemeMode
import me.htetoowai.latkwat.ui.KeyboardTheme

private val LatKwatDarkAccent = Color(0xFF5E81AC)
private val LatKwatLightAccent = Color(0xFF3B5B84)

private val LatKwatDarkColorScheme = darkColorScheme(
    primary = LatKwatDarkAccent,
    onPrimary = Color(KeyboardTheme.Dark.keyText),
    secondary = LatKwatDarkAccent,
    onSecondary = Color(KeyboardTheme.Dark.keyText),
    secondaryContainer = LatKwatDarkAccent,
    onSecondaryContainer = Color(KeyboardTheme.Dark.keyText),
    background = Color(KeyboardTheme.Dark.background),
    onBackground = Color(KeyboardTheme.Dark.keyText),
    surface = Color(KeyboardTheme.Dark.background),
    onSurface = Color(KeyboardTheme.Dark.keyText),
    surfaceVariant = Color(KeyboardTheme.Dark.keyFill),
    onSurfaceVariant = Color(KeyboardTheme.Dark.hintText),
    surfaceContainer = Color(KeyboardTheme.Dark.modifierKeyFill),
    surfaceContainerLow = Color(KeyboardTheme.Dark.modifierKeyFill),
    surfaceContainerHigh = Color(KeyboardTheme.Dark.keyFill),
    surfaceContainerHighest = Color(KeyboardTheme.Dark.popupBackground),
    outline = Color(KeyboardTheme.Dark.keyPressedFill),
    outlineVariant = Color(KeyboardTheme.Dark.popupBackground),
)

private val LatKwatLightColorScheme = lightColorScheme(
    primary = LatKwatLightAccent,
    onPrimary = Color(0xFFFFFFFF),
    secondary = LatKwatLightAccent,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = LatKwatLightAccent,
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(KeyboardTheme.Light.background),
    onBackground = Color(KeyboardTheme.Light.keyText),
    surface = Color(KeyboardTheme.Light.background),
    onSurface = Color(KeyboardTheme.Light.keyText),
    surfaceVariant = Color(KeyboardTheme.Light.modifierKeyFill),
    onSurfaceVariant = Color(KeyboardTheme.Light.hintText),
    surfaceContainer = Color(KeyboardTheme.Light.keyFill),
    surfaceContainerLow = Color(KeyboardTheme.Light.keyFill),
    surfaceContainerHigh = Color(KeyboardTheme.Light.modifierKeyFill),
    surfaceContainerHighest = Color(KeyboardTheme.Light.keyPressedFill),
    outline = Color(KeyboardTheme.Light.enterKeyFill),
    outlineVariant = Color(KeyboardTheme.Light.keyPressedFill),
)

/** Resolves whether dark colors should be active for the given [themeMode] and system state. */
fun resolveDarkTheme(themeMode: ThemeMode, isSystemDark: Boolean): Boolean =
    when (themeMode) {
        ThemeMode.SYSTEM,
        ThemeMode.CUSTOM,
        -> isSystemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

/** Material 3 theme matching [KeyboardTheme.Dark] and [KeyboardTheme.Light] flat palettes. */
@Composable
fun LatKwatSettingsTheme(
    themeMode: ThemeMode,
    content: @Composable (isDarkTheme: Boolean) -> Unit,
) {
    val isDarkTheme = resolveDarkTheme(themeMode = themeMode, isSystemDark = isSystemInDarkTheme())
    MaterialTheme(
        colorScheme = if (isDarkTheme) LatKwatDarkColorScheme else LatKwatLightColorScheme,
        content = { content(isDarkTheme) },
    )
}
