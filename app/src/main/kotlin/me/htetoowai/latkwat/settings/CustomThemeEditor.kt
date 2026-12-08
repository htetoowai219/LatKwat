package me.htetoowai.latkwat.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.HexColorCodec
import me.htetoowai.latkwat.prefs.KeyButtonSizePreset
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.ui.KeyboardTheme

enum class PreviewBackdropTone {
    DARK,
    LIGHT,
}

private val CuratedSwatches: List<Int> = listOf(
    0xFF1C1F24.toInt(),
    0xFF2E333B.toInt(),
    0xFF24282F.toInt(),
    0xFFF3F5F8.toInt(),
    0xFFFFFFFF.toInt(),
    0xFF141619.toInt(),
    0xFF3B5B78.toInt(),
    0xFF9BB5CE.toInt(),
    0xFF5E81AC.toInt(),
    0xFF0D9488.toInt(),
    0xFFF59E0B.toInt(),
    0xFFEF4444.toInt(),
    0xFFEC4899.toInt(),
    0xFF8B5CF6.toInt(),
    0xFF6B7280.toInt(),
    0xFF9AA2AE.toInt(),
)

private fun slotLabelRes(slot: CustomThemeColorSlot): Int =
    when (slot) {
        CustomThemeColorSlot.BACKGROUND -> R.string.custom_theme_slot_background
        CustomThemeColorSlot.KEY_COLOR -> R.string.custom_theme_slot_key_color
        CustomThemeColorSlot.MODIFIER_KEY_COLOR -> R.string.custom_theme_slot_modifier_key
        CustomThemeColorSlot.KEY_BORDER -> R.string.custom_theme_slot_key_border
        CustomThemeColorSlot.KEY_TEXT -> R.string.custom_theme_slot_key_text
        CustomThemeColorSlot.HINT_TEXT -> R.string.custom_theme_slot_hint_text
        CustomThemeColorSlot.ACCENT_COLOR -> R.string.custom_theme_slot_accent
    }

/** Inline custom theme editor exposing the 7 color slots, background image picker, blur toggle, and reset button. */
@Composable
fun CustomThemeEditor(
    colors: CustomThemeColors,
    backdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default,
    frostedSupported: Boolean = false,
    isCrossWindowBlurEnabled: Boolean = false,
    onUpdateColor: (CustomThemeColorSlot, Int) -> Unit,
    onPickBackgroundImage: () -> Unit = {},
    onClearBackgroundImage: () -> Unit = {},
    onBlurEnabledChanged: (Boolean) -> Unit = {},
    onImageDimPercentChanged: (Int) -> Unit = {},
    onBlurOpacityPercentChanged: (Int) -> Unit = {},
    onResetCustomTheme: () -> Unit,
) {
    var editingSlot by rememberSaveable { mutableStateOf<CustomThemeColorSlot?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.custom_theme_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            CustomThemeColorSlot.entries.forEachIndexed { index, slot ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                CustomColorSlotRow(
                    label = stringResource(slotLabelRes(slot)),
                    argb = colors.colorFor(slot),
                    onClick = { editingSlot = slot },
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            // Custom Background Image row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_bg_image_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            if (backdropConfig.hasImage) {
                                R.string.custom_theme_bg_image_set
                            } else {
                                R.string.custom_theme_bg_image_unset
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (backdropConfig.hasImage) {
                        TextButton(
                            onClick = onClearBackgroundImage,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(text = stringResource(R.string.custom_theme_bg_clear))
                        }
                    }
                    OutlinedButton(
                        onClick = onPickBackgroundImage,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = stringResource(R.string.custom_theme_bg_choose))
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            // Dual-mode Blur toggle row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = backdropConfig.blurEnabled,
                        onValueChange = onBlurEnabledChanged,
                        role = Role.Switch,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_blur_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            if (backdropConfig.hasImage) {
                                R.string.custom_theme_blur_desc_image
                            } else {
                                R.string.custom_theme_blur_desc_window
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = backdropConfig.blurEnabled,
                    onCheckedChange = null,
                )
            }

            AnimatedVisibility(visible = backdropConfig.hasImage) {
                CustomBackdropPercentSlider(
                    label = stringResource(R.string.custom_theme_image_dim_label),
                    percent = backdropConfig.imageDimPercent,
                    minPercent = CustomThemeBackdropConfig.MIN_IMAGE_DIM_PERCENT,
                    maxPercent = CustomThemeBackdropConfig.MAX_IMAGE_DIM_PERCENT,
                    stepPercent = 5,
                    onPercentChanged = onImageDimPercentChanged,
                )
            }

            AnimatedVisibility(
                visible = !backdropConfig.hasImage &&
                    backdropConfig.blurEnabled &&
                    frostedSupported &&
                    isCrossWindowBlurEnabled,
            ) {
                CustomBackdropPercentSlider(
                    label = stringResource(R.string.custom_theme_blur_opacity_label),
                    percent = backdropConfig.blurOpacityPercent,
                    minPercent = CustomThemeBackdropConfig.MIN_BLUR_OPACITY_PERCENT,
                    maxPercent = CustomThemeBackdropConfig.MAX_BLUR_OPACITY_PERCENT,
                    stepPercent = 5,
                    onPercentChanged = onBlurOpacityPercentChanged,
                )
            }

            AnimatedVisibility(
                visible = !backdropConfig.hasImage &&
                    backdropConfig.blurEnabled &&
                    (!frostedSupported || !isCrossWindowBlurEnabled),
            ) {
                Text(
                    text = stringResource(R.string.custom_theme_blur_paused),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        OutlinedButton(
            onClick = onResetCustomTheme,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.custom_theme_reset))
        }
    }

    editingSlot?.let { slot ->
        ColorPickerDialog(
            slotLabel = stringResource(slotLabelRes(slot)),
            initialColor = colors.colorFor(slot),
            onDismiss = { editingSlot = null },
            onApply = { selectedArgb ->
                onUpdateColor(slot, selectedArgb)
                editingSlot = null
            },
        )
    }
}

@Composable
private fun CustomBackdropPercentSlider(
    label: String,
    percent: Int,
    minPercent: Int,
    maxPercent: Int,
    stepPercent: Int,
    onPercentChanged: (Int) -> Unit,
) {
    val clamped = percent.coerceIn(minPercent, maxPercent)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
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
            onValueChange = { raw ->
                val offset = ((raw - minPercent) / stepPercent.toFloat()).roundToInt() * stepPercent
                val snapped = (minPercent + offset).coerceIn(minPercent, maxPercent)
                if (snapped != clamped) {
                    onPercentChanged(snapped)
                }
            },
            valueRange = minPercent.toFloat()..maxPercent.toFloat(),
            steps = ((maxPercent - minPercent) / stepPercent) - 1,
        )
    }
}

/** Miniature live IME surface previewing [KeyboardTheme], height, size preset, key font scale, borders, and backdrop. */
@Composable
fun KeyboardThemePreview(
    theme: KeyboardTheme,
    keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL,
    keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT,
    keyButtonSizePreset: KeyButtonSizePreset = KeyButtonSizePreset.NORMAL,
    showKeyBorders: Boolean = true,
    bottomPaddingDp: Int = 0,
    isFrosted: Boolean = false,
    previewBackdropTone: PreviewBackdropTone = PreviewBackdropTone.DARK,
    backdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default,
    backgroundImageBitmap: ImageBitmap? = null,
    modifier: Modifier = Modifier,
) {
    val fontScale = KeyFontSize.toScale(keyFontSizePercent)
    val keyHeight = when (keyboardHeightPreset) {
        KeyboardHeightPreset.COMPACT -> 24.dp
        KeyboardHeightPreset.NORMAL -> 28.dp
        KeyboardHeightPreset.TALL -> 32.dp
    }
    val keyGap = when (keyButtonSizePreset) {
        KeyButtonSizePreset.NORMAL -> 3.dp
        KeyButtonSizePreset.SMALL -> 5.dp
    }
    val extraBottomPreviewPadding = (bottomPaddingDp.coerceIn(0, 48) * 0.45f).dp
    val borderStroke = if (showKeyBorders) BorderStroke(1.dp, Color(theme.keyBorder)) else null

    val keyboardCard: @Composable (Modifier) -> Unit = { surfaceModifier ->
        Surface(
            modifier = surfaceModifier,
            shape = RoundedCornerShape(16.dp),
            color = Color(theme.background),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, Color(theme.stripDivider)),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (backgroundImageBitmap != null && backdropConfig.hasImage) {
                    Image(
                        bitmap = backgroundImageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Color(
                                    KeyboardTheme.dimOverlayColor(
                                        backgroundArgb = theme.background,
                                        dimPercent = backdropConfig.imageDimPercent,
                                    ),
                                ),
                            ),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 8.dp,
                            top = 8.dp,
                            end = 8.dp,
                            bottom = 8.dp + extraBottomPreviewPadding,
                        ),
                    verticalArrangement = Arrangement.spacedBy(keyGap + 1.dp),
                ) {
                    // Borderless top strip with `|` separated candidates (and no strip divider below)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "lat",
                            color = Color(theme.candidatePrimaryText),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "|",
                            color = Color(theme.hintText),
                            fontSize = 11.sp,
                        )
                        Text(
                            text = "လက်ကွက်",
                            color = Color(theme.candidatePrimaryText),
                            fontSize = 11.sp,
                        )
                        Text(
                            text = "|",
                            color = Color(theme.hintText),
                            fontSize = 11.sp,
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            color = Color(theme.wordmarkText),
                            fontSize = 10.sp,
                        )
                    }

                    // Row 1: regular character keys + pressed sample showing accentColor
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(keyGap),
                    ) {
                        val row1 = listOf("q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5")
                        row1.forEachIndexed { idx, (label, hint) ->
                            val keyFill = if (idx == 2) theme.keyPressedFill else theme.keyFill
                            PreviewKey(
                                label = label,
                                hint = hint,
                                fill = Color(keyFill),
                                textColor = Color(theme.keyText),
                                hintColor = Color(theme.hintText),
                                fontScale = fontScale,
                                keyHeight = keyHeight,
                                borderStroke = borderStroke,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Row 2: modifier + alpha keys + backspace
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(keyGap),
                    ) {
                        PreviewKey(
                            label = "⇧",
                            hint = null,
                            fill = Color(theme.modifierKeyFill),
                            textColor = Color(theme.keyText),
                            hintColor = Color(theme.hintText),
                            fontScale = fontScale,
                            keyHeight = keyHeight,
                            borderStroke = borderStroke,
                            modifier = Modifier.weight(1.25f),
                        )
                        listOf("a" to "@", "s" to "#", "d" to "$").forEach { (label, hint) ->
                            PreviewKey(
                                label = label,
                                hint = hint,
                                fill = Color(theme.keyFill),
                                textColor = Color(theme.keyText),
                                hintColor = Color(theme.hintText),
                                fontScale = fontScale,
                                keyHeight = keyHeight,
                                borderStroke = borderStroke,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        PreviewKey(
                            label = "⌫",
                            hint = null,
                            fill = Color(theme.modifierKeyFill),
                            textColor = Color(theme.keyText),
                            hintColor = Color(theme.hintText),
                            fontScale = fontScale,
                            keyHeight = keyHeight,
                            borderStroke = borderStroke,
                            modifier = Modifier.weight(1.25f),
                        )
                    }

                    // Row 3: bottom row with modifier, spacebar, and accent enter key
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(keyGap),
                    ) {
                        PreviewKey(
                            label = "123",
                            hint = null,
                            fill = Color(theme.modifierKeyFill),
                            textColor = Color(theme.keyText),
                            hintColor = Color(theme.hintText),
                            fontScale = fontScale,
                            keyHeight = keyHeight,
                            borderStroke = borderStroke,
                            modifier = Modifier.weight(1.4f),
                        )
                        PreviewKey(
                            label = stringResource(R.string.lang_english_title),
                            hint = null,
                            fill = Color(theme.keyFill),
                            textColor = Color(theme.keyText),
                            hintColor = Color(theme.hintText),
                            fontScale = fontScale,
                            keyHeight = keyHeight,
                            borderStroke = borderStroke,
                            modifier = Modifier.weight(3.2f),
                        )
                        PreviewKey(
                            label = "↵",
                            hint = null,
                            fill = Color(theme.enterKeyFill),
                            textColor = Color(theme.keyText),
                            hintColor = Color(theme.hintText),
                            fontScale = fontScale,
                            keyHeight = keyHeight,
                            borderStroke = borderStroke,
                            modifier = Modifier.weight(1.4f),
                        )
                    }
                }
            }
        }
    }

    if (isFrosted) {
        val backdropColor = when (previewBackdropTone) {
            PreviewBackdropTone.DARK -> Color(0xFF0B1120)
            PreviewBackdropTone.LIGHT -> Color(0xFFE2E8F0)
        }
        val blockColor = when (previewBackdropTone) {
            PreviewBackdropTone.DARK -> Color(0xFF1E293B)
            PreviewBackdropTone.LIGHT -> Color(0xFFFFFFFF)
        }
        val accentBlockColor = when (previewBackdropTone) {
            PreviewBackdropTone.DARK -> Color(0xFF334155)
            PreviewBackdropTone.LIGHT -> Color(0xFFCBD5E1)
        }

        Box(
            modifier = modifier
                .clip(RoundedCornerShape(18.dp))
                .background(backdropColor)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    RoundedCornerShape(18.dp),
                )
                .padding(6.dp),
        ) {
            // Flat contrasting app placeholder bars behind the translucent surface so opacity changes read clearly.
            Column(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.6f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(blockColor),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentBlockColor),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentBlockColor),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1.8f)
                            .height(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(blockColor),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(blockColor),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentBlockColor),
                )
            }

            keyboardCard(Modifier.fillMaxWidth())
        }
    } else {
        keyboardCard(modifier)
    }
}

@Composable
private fun PreviewKey(
    label: String,
    hint: String?,
    fill: Color,
    textColor: Color,
    hintColor: Color,
    fontScale: Float,
    keyHeight: androidx.compose.ui.unit.Dp,
    borderStroke: BorderStroke?,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val labelDp = (if (label.length >= 2) 9.5f else 11.5f) * fontScale
    val hintDp = 7f * fontScale
    val labelSize = with(density) { labelDp.dp.toSp() }
    val labelLineHeight = with(density) { (labelDp + 2f).dp.toSp() }
    val hintSize = with(density) { hintDp.dp.toSp() }
    val hintLineHeight = with(density) { (hintDp + 1f).dp.toSp() }
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = modifier
            .height(keyHeight)
            .clip(shape)
            .background(fill)
            .then(
                if (borderStroke != null) Modifier.border(borderStroke, shape) else Modifier,
            )
            .padding(horizontal = 3.dp, vertical = 2.dp),
    ) {
        if (hint != null) {
            Text(
                text = hint,
                color = hintColor,
                fontSize = hintSize,
                lineHeight = hintLineHeight,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Text(
            text = label,
            color = textColor,
            fontSize = labelSize,
            lineHeight = labelLineHeight,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun CustomColorSlotRow(
    label: String,
    argb: Int,
    onClick: () -> Unit,
) {
    val hex = remember(argb) { HexColorCodec.format(argb) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(argb))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = hex,
            style = LatKwatMonoSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ColorPickerDialog(
    slotLabel: String,
    initialColor: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    var hexInput by rememberSaveable(initialColor) { mutableStateOf(HexColorCodec.format(initialColor)) }
    val parsedColor = HexColorCodec.parse(hexInput)
    val previewArgb = parsedColor ?: initialColor

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        title = {
            Text(text = stringResource(R.string.custom_theme_dialog_title, slotLabel))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(previewArgb))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                    )
                    Text(
                        text = HexColorCodec.format(previewArgb),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CuratedSwatches.chunked(4).forEach { rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            rowColors.forEach { swatchArgb ->
                                val selected = parsedColor == swatchArgb
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(swatchArgb))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            hexInput = HexColorCodec.format(swatchArgb)
                                        },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val normalized = raw.trim()
                        if (normalized.length <= 10) {
                            hexInput = normalized
                        }
                    },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.custom_theme_hex_label)) },
                    isError = parsedColor == null,
                    supportingText = if (parsedColor == null) {
                        { Text(text = stringResource(R.string.custom_theme_hex_error)) }
                    } else {
                        null
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { parsedColor?.let(onApply) },
                enabled = parsedColor != null,
            ) {
                Text(text = stringResource(R.string.action_apply))
            }
        },
    )
}
