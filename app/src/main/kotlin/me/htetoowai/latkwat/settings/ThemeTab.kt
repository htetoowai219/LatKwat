package me.htetoowai.latkwat.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyFontSizePreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.ThemeMode
import me.htetoowai.latkwat.ui.KeyboardTheme

private val KeyboardHeightOptions = listOf(
    KeyboardHeightPreset.COMPACT to R.string.keyboard_height_compact,
    KeyboardHeightPreset.NORMAL to R.string.keyboard_height_normal,
    KeyboardHeightPreset.TALL to R.string.keyboard_height_tall,
)

private val KeyFontSizeOptions = listOf(
    KeyFontSizePreset.SMALL to R.string.key_font_size_small,
    KeyFontSizePreset.NORMAL to R.string.key_font_size_normal,
    KeyFontSizePreset.LARGE to R.string.key_font_size_large,
)

/** Themes tab: pinned Live Keyboard Preview, theme grid, bottom padding slider, custom palette, and Layout & Sizing. */
@Composable
fun ThemeTab(
    uiState: SettingsUiState,
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
    onKeyboardBottomPaddingChanged: (Int) -> Unit = {},
    onKeyFontSizeSelected: (KeyFontSizePreset) -> Unit,
    onShowKeyBordersChanged: (Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onUpdateCustomColor: (CustomThemeColorSlot, Int) -> Unit,
    onResetCustomTheme: () -> Unit,
    scrollState: ScrollState,
) {
    val systemDark = isSystemInDarkTheme()
    val previewTheme = when (uiState.themeMode) {
        ThemeMode.SYSTEM -> if (systemDark) KeyboardTheme.Dark else KeyboardTheme.Light
        ThemeMode.DARK -> KeyboardTheme.Dark
        ThemeMode.LIGHT -> KeyboardTheme.Light
        ThemeMode.FROSTED_DARK -> if (uiState.isCrossWindowBlurEnabled) {
            KeyboardTheme.FrostedDark
        } else {
            KeyboardTheme.FrostedDarkOpaque
        }
        ThemeMode.FROSTED_LIGHT -> if (uiState.isCrossWindowBlurEnabled) {
            KeyboardTheme.FrostedLight
        } else {
            KeyboardTheme.FrostedLightOpaque
        }
        ThemeMode.CUSTOM -> KeyboardTheme.fromCustom(uiState.customThemeColors)
    }

    val themeName = when (uiState.themeMode) {
        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.FROSTED_DARK -> stringResource(R.string.theme_frosted_dark)
        ThemeMode.FROSTED_LIGHT -> stringResource(R.string.theme_frosted_light)
        ThemeMode.CUSTOM -> stringResource(R.string.theme_custom)
    }
    val heightName = when (uiState.keyboardHeightPreset) {
        KeyboardHeightPreset.COMPACT -> stringResource(R.string.keyboard_height_compact)
        KeyboardHeightPreset.NORMAL -> stringResource(R.string.keyboard_height_normal)
        KeyboardHeightPreset.TALL -> stringResource(R.string.keyboard_height_tall)
    }
    val fontPct = when (uiState.keyFontSizePreset) {
        KeyFontSizePreset.SMALL -> stringResource(R.string.key_font_size_small_pct)
        KeyFontSizePreset.NORMAL -> stringResource(R.string.key_font_size_normal_pct)
        KeyFontSizePreset.LARGE -> stringResource(R.string.key_font_size_large_pct)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Live Keyboard Preview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.section_live_preview),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "$themeName · $heightName · $fontPct",
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            KeyboardThemePreview(
                theme = previewTheme,
                keyboardHeightPreset = uiState.keyboardHeightPreset,
                keyFontSizePreset = uiState.keyFontSizePreset,
                showKeyBorders = uiState.showKeyBorders,
                bottomPaddingDp = uiState.keyboardBottomPaddingDp,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // Scrollable controls below pinned preview
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            SettingsSection(title = stringResource(R.string.theme_label)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeVisualCard(
                            title = stringResource(R.string.theme_system),
                            selected = uiState.themeMode == ThemeMode.SYSTEM,
                            onClick = { onThemeModeSelected(ThemeMode.SYSTEM) },
                            modifier = Modifier.weight(1f),
                        ) {
                            SystemThumbnailPreview()
                        }
                        ThemeVisualCard(
                            title = stringResource(R.string.theme_dark),
                            selected = uiState.themeMode == ThemeMode.DARK,
                            onClick = { onThemeModeSelected(ThemeMode.DARK) },
                            modifier = Modifier.weight(1f),
                        ) {
                            MonotoneThumbnailPreview(
                                containerColor = Color(0xFF1B1E23),
                                keyColor = Color(0xFF2B3038),
                                modifierKeyColor = Color(0xFF334150),
                                accentColor = Color(0xFF9BB5CE),
                                borderColor = Color(0xFF3A404A).copy(alpha = 0.6f),
                            )
                        }
                    }

                    if (uiState.frostedSupported) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeVisualCard(
                                title = stringResource(R.string.theme_light),
                                selected = uiState.themeMode == ThemeMode.LIGHT,
                                onClick = { onThemeModeSelected(ThemeMode.LIGHT) },
                                modifier = Modifier.weight(1f),
                            ) {
                                MonotoneThumbnailPreview(
                                    containerColor = Color(0xFFE1E6EC),
                                    keyColor = Color(0xFFFFFFFF),
                                    modifierKeyColor = Color(0xFFD5E2EE),
                                    accentColor = Color(0xFF3B5B78),
                                    borderColor = Color(0xFFC4CBD4).copy(alpha = 0.6f),
                                )
                            }
                            ThemeVisualCard(
                                title = stringResource(R.string.theme_frosted_dark),
                                selected = uiState.themeMode == ThemeMode.FROSTED_DARK,
                                onClick = { onThemeModeSelected(ThemeMode.FROSTED_DARK) },
                                modifier = Modifier.weight(1f),
                            ) {
                                MonotoneThumbnailPreview(
                                    containerColor = Color(0xCC0F172A),
                                    keyColor = Color(0x3DFFFFFF),
                                    modifierKeyColor = Color(0x52FFFFFF),
                                    accentColor = Color(0x70FFFFFF),
                                    borderColor = Color(0x38FFFFFF),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeVisualCard(
                                title = stringResource(R.string.theme_frosted_light),
                                selected = uiState.themeMode == ThemeMode.FROSTED_LIGHT,
                                onClick = { onThemeModeSelected(ThemeMode.FROSTED_LIGHT) },
                                modifier = Modifier.weight(1f),
                            ) {
                                MonotoneThumbnailPreview(
                                    containerColor = Color(0xFFF1F5F9),
                                    keyColor = Color(0xFFFFFFFF),
                                    modifierKeyColor = Color(0xFFE2E8F0),
                                    accentColor = Color(0xFF94A3B8),
                                    borderColor = Color(0x260F172A),
                                )
                            }
                            ThemeVisualCard(
                                title = stringResource(R.string.theme_custom),
                                selected = uiState.themeMode == ThemeMode.CUSTOM,
                                onClick = { onThemeModeSelected(ThemeMode.CUSTOM) },
                                modifier = Modifier.weight(1f),
                            ) {
                                CustomThumbnailPreview(colors = uiState.customThemeColors)
                            }
                        }

                        AnimatedVisibility(
                            visible = uiState.themeMode.isFrosted && !uiState.isCrossWindowBlurEnabled,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.theme_frosted_blur_paused),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeVisualCard(
                                title = stringResource(R.string.theme_light),
                                selected = uiState.themeMode == ThemeMode.LIGHT,
                                onClick = { onThemeModeSelected(ThemeMode.LIGHT) },
                                modifier = Modifier.weight(1f),
                            ) {
                                MonotoneThumbnailPreview(
                                    containerColor = Color(0xFFE1E6EC),
                                    keyColor = Color(0xFFFFFFFF),
                                    modifierKeyColor = Color(0xFFD5E2EE),
                                    accentColor = Color(0xFF3B5B78),
                                    borderColor = Color(0xFFC4CBD4).copy(alpha = 0.6f),
                                )
                            }
                            ThemeVisualCard(
                                title = stringResource(R.string.theme_custom),
                                selected = uiState.themeMode == ThemeMode.CUSTOM,
                                onClick = { onThemeModeSelected(ThemeMode.CUSTOM) },
                                modifier = Modifier.weight(1f),
                            ) {
                                CustomThumbnailPreview(colors = uiState.customThemeColors)
                            }
                        }
                    }

                    AnimatedVisibility(visible = uiState.themeMode == ThemeMode.CUSTOM) {
                        SettingsCard(
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            CustomThemeEditor(
                                colors = uiState.customThemeColors,
                                onUpdateColor = onUpdateCustomColor,
                                onResetCustomTheme = onResetCustomTheme,
                            )
                        }
                    }

                    SettingsCard(
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        BottomPaddingSliderContent(
                            bottomPaddingDp = uiState.keyboardBottomPaddingDp,
                            onBottomPaddingChanged = onKeyboardBottomPaddingChanged,
                        )
                    }
                }
            }

            SettingsSection(title = stringResource(R.string.section_layout_sizing)) {
                SettingsCard(
                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        SegmentedOptionGroup(
                            label = stringResource(R.string.keyboard_height_label),
                            options = KeyboardHeightOptions,
                            selectedOption = uiState.keyboardHeightPreset,
                            onOptionSelected = onKeyboardHeightSelected,
                        )

                        SegmentedOptionGroup(
                            label = stringResource(R.string.key_font_size_label),
                            options = KeyFontSizeOptions,
                            selectedOption = uiState.keyFontSizePreset,
                            onOptionSelected = onKeyFontSizeSelected,
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    SwitchSettingRow(
                        title = stringResource(R.string.show_key_borders_title),
                        description = null,
                        checked = uiState.showKeyBorders,
                        onCheckedChange = onShowKeyBordersChanged,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ThemeVisualCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            thumbnail()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SystemThumbnailPreview() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(12.dp),
            ),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xFFE1E6EC))
                .padding(6.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFFFFFFF)),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF3B5B78)),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xFF22262C))
                .padding(6.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF2B3038)),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF9BB5CE)),
            )
        }
    }
}

@Composable
private fun MonotoneThumbnailPreview(
    containerColor: Color,
    keyColor: Color,
    modifierKeyColor: Color,
    accentColor: Color,
    borderColor: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(5) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(keyColor),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(modifierKeyColor),
            )
            Box(
                modifier = Modifier
                    .weight(2f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(keyColor),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accentColor),
            )
        }
    }
}

@Composable
private fun BottomPaddingSliderContent(
    bottomPaddingDp: Int,
    onBottomPaddingChanged: (Int) -> Unit,
) {
    val activeLabel = if (bottomPaddingDp <= ImePreferences.MIN_BOTTOM_PADDING_DP) {
        stringResource(R.string.bottom_padding_default)
    } else {
        stringResource(R.string.bottom_padding_dp_value, bottomPaddingDp)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.bottom_padding_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = activeLabel,
                style = LatKwatMonoSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = stringResource(R.string.bottom_padding_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = bottomPaddingDp.toFloat(),
            onValueChange = { rawValue ->
                val snapped = ImePreferences.clampBottomPaddingDp(rawValue.roundToInt())
                if (snapped != bottomPaddingDp) {
                    onBottomPaddingChanged(snapped)
                }
            },
            valueRange = ImePreferences.MIN_BOTTOM_PADDING_DP.toFloat()..
                ImePreferences.MAX_BOTTOM_PADDING_DP.toFloat(),
            steps = (
                (ImePreferences.MAX_BOTTOM_PADDING_DP - ImePreferences.MIN_BOTTOM_PADDING_DP) /
                    ImePreferences.BOTTOM_PADDING_STEP_DP
                ) - 1,
        )
    }
}

@Composable
private fun CustomThumbnailPreview(
    colors: CustomThemeColors,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                RoundedCornerShape(12.dp),
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        listOf(colors.background, colors.keyColor, colors.accentColor).forEach { argb ->
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
    }
}
