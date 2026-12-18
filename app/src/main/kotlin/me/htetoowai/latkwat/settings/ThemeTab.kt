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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.SymbolKeymaps
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyCornerRadius
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.ThemeImportError
import me.htetoowai.latkwat.prefs.ThemeImportResult
import me.htetoowai.latkwat.prefs.ThemeMode
import me.htetoowai.latkwat.ui.CustomBackgroundImageStore
import me.htetoowai.latkwat.ui.KeyboardTheme

private val KeyboardHeightStops = listOf(
    KeyboardHeightPreset.COMPACT,
    KeyboardHeightPreset.NORMAL,
    KeyboardHeightPreset.TALL,
)

private val KeySpacingStops = listOf(
    KeySpacingPreset.TIGHT,
    KeySpacingPreset.NORMAL,
    KeySpacingPreset.SPACIOUS,
)

/** Themes tab: pinned Live Keyboard Preview, theme grid, conditional Frosted opacity slider, custom palette, and unified Layout & Sizing sliders. */
@Composable
fun ThemeTab(
    uiState: SettingsUiState,
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
    onKeyboardBottomPaddingChanged: (Int) -> Unit = {},
    onKeyFontSizePercentChanged: (Int) -> Unit,
    onKeySpacingSelected: (KeySpacingPreset) -> Unit = {},
    onKeyCornerRadiusChanged: (Int) -> Unit = {},
    onKeyDepthEnabledChanged: (Boolean) -> Unit = {},
    onFrostedOpacityChanged: (Int) -> Unit = {},
    onResetLayoutAndSizing: () -> Unit = {},
    onShowKeyBordersChanged: (Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onSelectCustomThemeSlot: (String) -> Unit = {},
    onCreateCustomThemeSlot: () -> Unit = {},
    onRenameCustomThemeSlot: (String, String) -> Unit = { _, _ -> },
    onDeleteCustomThemeSlot: (String) -> Unit = {},
    onCustomSpacebarTextChanged: (String) -> Unit = {},
    onUpdateCustomColor: (CustomThemeColorSlot, Int) -> Unit,
    onPickCustomBackgroundImage: () -> Unit = {},
    onClearCustomBackgroundImage: () -> Unit = {},
    onCustomBlurChanged: (Boolean) -> Unit = {},
    onCustomImageDimChanged: (Int) -> Unit = {},
    onCustomBlurOpacityChanged: (Int) -> Unit = {},
    detectedClipboardCode: String? = null,
    onDismissDetectedClipboardCode: () -> Unit = {},
    onCopyThemeCode: () -> Unit = {},
    onImportThemeCode: (String) -> ThemeImportResult = {
        ThemeImportResult.Error(ThemeImportError.EMPTY_INPUT, "Import unavailable")
    },
    onRefreshClipboardCode: () -> String? = { null },
    onExportThemeJson: () -> Unit = {},
    onImportThemeJson: () -> Unit = {},
    onResetCustomTheme: () -> Unit,
    scrollState: ScrollState,
) {
    val systemDark = isSystemInDarkTheme()
    val frostedActive = uiState.frostedSupported && uiState.themeMode.isFrosted
    val customWindowBlurActive = uiState.themeMode == ThemeMode.CUSTOM &&
        !uiState.customBackdropConfig.hasImage &&
        uiState.customBackdropConfig.blurEnabled &&
        uiState.frostedSupported &&
        uiState.isCrossWindowBlurEnabled
    val showTranslucentBackdrop = frostedActive || customWindowBlurActive
    var previewBackdropTone by rememberSaveable(uiState.themeMode) {
        mutableStateOf(
            if (uiState.themeMode == ThemeMode.FROSTED_LIGHT) {
                PreviewBackdropTone.DARK
            } else {
                PreviewBackdropTone.LIGHT
            },
        )
    }

    val customBackgroundPreviewBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = uiState.themeMode,
        key2 = uiState.customBackdropConfig.imagePath,
        key3 = uiState.customBackdropConfig.blurEnabled,
    ) {
        val path = uiState.customBackdropConfig.imagePath
        value = if (uiState.themeMode == ThemeMode.CUSTOM && !path.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                CustomBackgroundImageStore.loadBitmap(
                    imagePath = path,
                    blur = uiState.customBackdropConfig.blurEnabled,
                    maxEdgePx = 720,
                )?.asImageBitmap()
            }
        } else {
            null
        }
    }

    val radiusFloat = KeyCornerRadius.clampDp(uiState.keyCornerRadiusDp).toFloat()
    val previewTheme = when (uiState.themeMode) {
        ThemeMode.SYSTEM -> (if (systemDark) KeyboardTheme.Dark else KeyboardTheme.Light)
            .copy(keyCornerRadiusDp = radiusFloat)
        ThemeMode.DARK -> KeyboardTheme.Dark.copy(keyCornerRadiusDp = radiusFloat)
        ThemeMode.LIGHT -> KeyboardTheme.Light.copy(keyCornerRadiusDp = radiusFloat)
        ThemeMode.FROSTED_DARK -> if (uiState.isCrossWindowBlurEnabled) {
            KeyboardTheme.frostedDark(uiState.frostedOpacityPercent, uiState.keyCornerRadiusDp)
        } else {
            KeyboardTheme.FrostedDarkOpaque.copy(keyCornerRadiusDp = radiusFloat)
        }
        ThemeMode.FROSTED_LIGHT -> if (uiState.isCrossWindowBlurEnabled) {
            KeyboardTheme.frostedLight(uiState.frostedOpacityPercent, uiState.keyCornerRadiusDp)
        } else {
            KeyboardTheme.FrostedLightOpaque.copy(keyCornerRadiusDp = radiusFloat)
        }
        ThemeMode.CUSTOM -> KeyboardTheme.fromCustom(
            custom = uiState.customThemeColors,
            backdropConfig = uiState.customBackdropConfig,
            isCrossWindowBlurEnabled = uiState.isCrossWindowBlurEnabled,
            keyCornerRadiusDp = uiState.keyCornerRadiusDp,
        )
    }

    val activeCustomSlot = uiState.customThemeSlots.activeSlot
    val customCardTitle = if (
        uiState.customThemeSlots.slots.size > 1 ||
        activeCustomSlot.name != me.htetoowai.latkwat.prefs.CustomThemeSlotsState.DEFAULT_SLOT_NAME
    ) {
        activeCustomSlot.name
    } else {
        stringResource(R.string.theme_custom)
    }
    val effectivePreviewSpacebarLabel = if (uiState.themeMode == ThemeMode.CUSTOM) {
        uiState.customSpacebarText.ifBlank { SymbolKeymaps.SPACEBAR_BRAND_LABEL }
    } else {
        SymbolKeymaps.SPACEBAR_BRAND_LABEL
    }

    val themeName = when (uiState.themeMode) {
        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.FROSTED_DARK -> stringResource(R.string.theme_frosted_dark)
        ThemeMode.FROSTED_LIGHT -> stringResource(R.string.theme_frosted_light)
        ThemeMode.CUSTOM -> activeCustomSlot.name
    }
    val heightName = when (uiState.keyboardHeightPreset) {
        KeyboardHeightPreset.COMPACT -> stringResource(R.string.keyboard_height_compact)
        KeyboardHeightPreset.NORMAL -> stringResource(R.string.keyboard_height_normal)
        KeyboardHeightPreset.TALL -> stringResource(R.string.keyboard_height_tall)
    }
    val keySpacingName = when (uiState.keySpacingPreset) {
        KeySpacingPreset.TIGHT -> stringResource(R.string.key_spacing_tight)
        KeySpacingPreset.NORMAL -> stringResource(R.string.key_spacing_normal)
        KeySpacingPreset.SPACIOUS -> stringResource(R.string.key_spacing_spacious)
    }
    val fontPct = stringResource(R.string.key_font_size_pct_value, uiState.keyFontSizePercent)
    val previewSummary = when {
        frostedActive -> {
            val opacityPct = stringResource(R.string.frosted_opacity_value, uiState.frostedOpacityPercent)
            "$themeName · $opacityPct · $heightName · $keySpacingName · $fontPct"
        }
        else -> "$themeName · $heightName · $keySpacingName · $fontPct"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Live Keyboard Preview with non-colliding two-line header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.section_live_preview),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (showTranslucentBackdrop) {
                        PreviewBackdropToggleChip(
                            tone = previewBackdropTone,
                            onToggle = {
                                previewBackdropTone = if (previewBackdropTone == PreviewBackdropTone.DARK) {
                                    PreviewBackdropTone.LIGHT
                                } else {
                                    PreviewBackdropTone.DARK
                                }
                            },
                        )
                    }
                }
                Text(
                    text = previewSummary,
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            KeyboardThemePreview(
                theme = previewTheme,
                keyboardHeightPreset = uiState.keyboardHeightPreset,
                keyFontSizePercent = uiState.keyFontSizePercent,
                keySpacingPreset = uiState.keySpacingPreset,
                showKeyBorders = uiState.showKeyBorders,
                keyDepthEnabled = uiState.keyDepthEnabled,
                bottomPaddingDp = uiState.keyboardBottomPaddingDp,
                isFrosted = showTranslucentBackdrop,
                previewBackdropTone = previewBackdropTone,
                backdropConfig = if (uiState.themeMode == ThemeMode.CUSTOM) {
                    uiState.customBackdropConfig
                } else {
                    CustomThemeBackdropConfig.Default
                },
                backgroundImageBitmap = if (uiState.themeMode == ThemeMode.CUSTOM) {
                    customBackgroundPreviewBitmap
                } else {
                    null
                },
                spacebarLabel = effectivePreviewSpacebarLabel,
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
                    AnimatedVisibility(visible = detectedClipboardCode != null) {
                        val codeToImport = detectedClipboardCode.orEmpty()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            ),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.custom_theme_clipboard_banner_title),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = onDismissDetectedClipboardCode,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(text = stringResource(R.string.action_close))
                                    }
                                    TextButton(
                                        onClick = { onImportThemeCode(codeToImport) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(text = stringResource(R.string.custom_theme_clipboard_banner_action))
                                    }
                                }
                            }
                        }
                    }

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
                                title = customCardTitle,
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
                                title = customCardTitle,
                                selected = uiState.themeMode == ThemeMode.CUSTOM,
                                onClick = { onThemeModeSelected(ThemeMode.CUSTOM) },
                                modifier = Modifier.weight(1f),
                            ) {
                                CustomThumbnailPreview(colors = uiState.customThemeColors)
                            }
                        }
                    }

                    AnimatedVisibility(visible = frostedActive) {
                        SettingsCard(
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            FrostedOpacitySliderContent(
                                opacityPercent = uiState.frostedOpacityPercent,
                                onOpacityChanged = onFrostedOpacityChanged,
                            )
                        }
                    }

                    AnimatedVisibility(visible = uiState.themeMode == ThemeMode.CUSTOM) {
                        SettingsCard(
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            CustomThemeEditor(
                                slotsState = uiState.customThemeSlots,
                                colors = uiState.customThemeColors,
                                backdropConfig = uiState.customBackdropConfig,
                                spacebarText = uiState.customSpacebarText,
                                frostedSupported = uiState.frostedSupported,
                                isCrossWindowBlurEnabled = uiState.isCrossWindowBlurEnabled,
                                onSelectSlot = onSelectCustomThemeSlot,
                                onCreateSlot = onCreateCustomThemeSlot,
                                onRenameSlot = onRenameCustomThemeSlot,
                                onDeleteSlot = onDeleteCustomThemeSlot,
                                onSpacebarTextChanged = onCustomSpacebarTextChanged,
                                onUpdateColor = onUpdateCustomColor,
                                onPickBackgroundImage = onPickCustomBackgroundImage,
                                onClearBackgroundImage = onClearCustomBackgroundImage,
                                onBlurEnabledChanged = onCustomBlurChanged,
                                onImageDimPercentChanged = onCustomImageDimChanged,
                                onBlurOpacityPercentChanged = onCustomBlurOpacityChanged,
                                onCopyThemeCode = onCopyThemeCode,
                                onImportThemeCode = onImportThemeCode,
                                onRefreshClipboardCode = onRefreshClipboardCode,
                                onExportThemeJson = onExportThemeJson,
                                onImportThemeJson = onImportThemeJson,
                                onResetCustomTheme = onResetCustomTheme,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.section_layout_sizing),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = onResetLayoutAndSizing,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_reset),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                SettingsCard(
                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    KeyboardHeightSliderContent(
                        selectedPreset = uiState.keyboardHeightPreset,
                        onHeightSelected = onKeyboardHeightSelected,
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    KeyFontSizeSliderContent(
                        fontSizePercent = uiState.keyFontSizePercent,
                        onFontSizePercentChanged = onKeyFontSizePercentChanged,
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    KeySpacingSliderContent(
                        selectedPreset = uiState.keySpacingPreset,
                        onPresetSelected = onKeySpacingSelected,
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    KeyCornerRadiusSliderContent(
                        cornerRadiusDp = uiState.keyCornerRadiusDp,
                        onCornerRadiusChanged = onKeyCornerRadiusChanged,
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    BottomPaddingSliderContent(
                        bottomPaddingDp = uiState.keyboardBottomPaddingDp,
                        onBottomPaddingChanged = onKeyboardBottomPaddingChanged,
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    SwitchSettingRow(
                        title = stringResource(R.string.show_key_borders_title),
                        description = null,
                        checked = uiState.showKeyBorders,
                        onCheckedChange = onShowKeyBordersChanged,
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    SwitchSettingRow(
                        title = stringResource(R.string.key_depth_title),
                        description = stringResource(R.string.key_depth_desc),
                        checked = uiState.keyDepthEnabled,
                        onCheckedChange = onKeyDepthEnabledChanged,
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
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
private fun PreviewBackdropToggleChip(
    tone: PreviewBackdropTone,
    onToggle: () -> Unit,
) {
    val labelRes = if (tone == PreviewBackdropTone.DARK) {
        R.string.preview_backdrop_dark
    } else {
        R.string.preview_backdrop_light
    }
    val swatchColor = if (tone == PreviewBackdropTone.DARK) {
        Color(0xFF0F172A)
    } else {
        Color(0xFFE2E8F0)
    }

    Surface(
        modifier = Modifier.clickable(onClick = onToggle),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    ),
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FrostedOpacitySliderContent(
    opacityPercent: Int,
    onOpacityChanged: (Int) -> Unit,
) {
    val clamped = ImePreferences.clampFrostedOpacityPercent(opacityPercent)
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
                text = stringResource(R.string.frosted_opacity_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.frosted_opacity_value, clamped),
                style = LatKwatMonoSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = clamped.toFloat(),
            onValueChange = { rawValue ->
                val snapped = ImePreferences.clampFrostedOpacityPercent(rawValue.roundToInt())
                if (snapped != clamped) {
                    onOpacityChanged(snapped)
                }
            },
            valueRange = ImePreferences.MIN_FROSTED_OPACITY_PERCENT.toFloat()..
                ImePreferences.MAX_FROSTED_OPACITY_PERCENT.toFloat(),
            steps = (
                (ImePreferences.MAX_FROSTED_OPACITY_PERCENT - ImePreferences.MIN_FROSTED_OPACITY_PERCENT) /
                    ImePreferences.FROSTED_OPACITY_STEP_PERCENT
                ) - 1,
        )
    }
}

@Composable
private fun KeyboardHeightSliderContent(
    selectedPreset: KeyboardHeightPreset,
    onHeightSelected: (KeyboardHeightPreset) -> Unit,
) {
    val currentIndex = KeyboardHeightStops.indexOf(selectedPreset).coerceAtLeast(0)
    val activeLabelRes = when (selectedPreset) {
        KeyboardHeightPreset.COMPACT -> R.string.keyboard_height_compact
        KeyboardHeightPreset.NORMAL -> R.string.keyboard_height_normal
        KeyboardHeightPreset.TALL -> R.string.keyboard_height_tall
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
                text = stringResource(R.string.keyboard_height_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(activeLabelRes),
                style = LatKwatMonoSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = currentIndex.toFloat(),
            onValueChange = { raw ->
                val idx = raw.roundToInt().coerceIn(0, KeyboardHeightStops.lastIndex)
                val target = KeyboardHeightStops[idx]
                if (target != selectedPreset) {
                    onHeightSelected(target)
                }
            },
            valueRange = 0f..KeyboardHeightStops.lastIndex.toFloat(),
            steps = KeyboardHeightStops.size - 2,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.keyboard_height_compact),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.keyboard_height_normal),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.keyboard_height_tall),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun KeyFontSizeSliderContent(
    fontSizePercent: Int,
    onFontSizePercentChanged: (Int) -> Unit,
) {
    val normalized = KeyFontSize.migrateAndClampPercent(fontSizePercent)
    val currentIndex = KeyFontSize.STEPS.indexOf(normalized).coerceAtLeast(0)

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
                text = stringResource(R.string.key_font_size_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.key_font_size_pct_value, normalized),
                style = LatKwatMonoSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = currentIndex.toFloat(),
            onValueChange = { raw ->
                val idx = raw.roundToInt().coerceIn(0, KeyFontSize.STEPS.lastIndex)
                val target = KeyFontSize.STEPS[idx]
                if (target != normalized) {
                    onFontSizePercentChanged(target)
                }
            },
            valueRange = 0f..KeyFontSize.STEPS.lastIndex.toFloat(),
            steps = KeyFontSize.STEPS.size - 2,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            KeyFontSize.STEPS.forEach { stepPercent ->
                Text(
                    text = stringResource(R.string.key_font_size_pct_value, stepPercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun KeySpacingSliderContent(
    selectedPreset: KeySpacingPreset,
    onPresetSelected: (KeySpacingPreset) -> Unit,
) {
    val currentIndex = KeySpacingStops.indexOf(selectedPreset).coerceAtLeast(0)
    val activeLabelRes = when (selectedPreset) {
        KeySpacingPreset.TIGHT -> R.string.key_spacing_tight
        KeySpacingPreset.NORMAL -> R.string.key_spacing_normal
        KeySpacingPreset.SPACIOUS -> R.string.key_spacing_spacious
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
                text = stringResource(R.string.key_spacing_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(activeLabelRes),
                style = LatKwatMonoSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = currentIndex.toFloat(),
            onValueChange = { raw ->
                val idx = raw.roundToInt().coerceIn(0, KeySpacingStops.lastIndex)
                val target = KeySpacingStops[idx]
                if (target != selectedPreset) {
                    onPresetSelected(target)
                }
            },
            valueRange = 0f..KeySpacingStops.lastIndex.toFloat(),
            steps = KeySpacingStops.size - 2,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.key_spacing_tight),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.key_spacing_normal),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.key_spacing_spacious),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun KeyCornerRadiusSliderContent(
    cornerRadiusDp: Int,
    onCornerRadiusChanged: (Int) -> Unit,
) {
    val clamped = KeyCornerRadius.clampDp(cornerRadiusDp)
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
                text = stringResource(R.string.key_corner_radius_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.bottom_padding_dp_value, clamped),
                style = LatKwatMonoSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = clamped.toFloat(),
            onValueChange = { rawValue ->
                val snapped = KeyCornerRadius.clampDp(rawValue.roundToInt())
                if (snapped != clamped) {
                    onCornerRadiusChanged(snapped)
                }
            },
            valueRange = KeyCornerRadius.MIN_DP.toFloat()..KeyCornerRadius.MAX_DP.toFloat(),
            steps = (KeyCornerRadius.MAX_DP - KeyCornerRadius.MIN_DP) - 1,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.bottom_padding_dp_value, KeyCornerRadius.MIN_DP),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.bottom_padding_dp_value, KeyCornerRadius.DEFAULT_DP),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.bottom_padding_dp_value, KeyCornerRadius.MAX_DP),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        listOf(colors.background, colors.keyColor, colors.actionKeyAccent).forEach { argb ->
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
