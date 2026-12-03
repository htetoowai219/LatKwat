package me.htetoowai.latkwat.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.HexColorCodec
import me.htetoowai.latkwat.ui.KeyboardTheme

private val CuratedSwatches: List<Int> = listOf(
    0xFF1C1F24.toInt(),
    0xFF2E333B.toInt(),
    0xFF24282F.toInt(),
    0xFFECEFF4.toInt(),
    0xFFFFFFFF.toInt(),
    0xFF1E232A.toInt(),
    0xFF5E81AC.toInt(),
    0xFF3B82F6.toInt(),
    0xFF10B981.toInt(),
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
        CustomThemeColorSlot.KEY_TEXT -> R.string.custom_theme_slot_key_text
        CustomThemeColorSlot.HINT_TEXT -> R.string.custom_theme_slot_hint_text
        CustomThemeColorSlot.ACCENT_COLOR -> R.string.custom_theme_slot_accent
    }

/** Inline custom theme editor with live miniature keyboard preview and 6 editable colors. */
@Composable
fun CustomThemeEditor(
    colors: CustomThemeColors,
    onUpdateColor: (CustomThemeColorSlot, Int) -> Unit,
    onResetCustomTheme: () -> Unit,
) {
    var editingSlot by rememberSaveable { mutableStateOf<CustomThemeColorSlot?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.custom_theme_preview_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        KeyboardThemePreview(
            colors = colors,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Text(
            text = stringResource(R.string.custom_theme_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp),
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            CustomThemeColorSlot.entries.forEachIndexed { index, slot ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                CustomColorSlotRow(
                    label = stringResource(slotLabelRes(slot)),
                    argb = colors.colorFor(slot),
                    onClick = { editingSlot = slot },
                )
            }
        }

        OutlinedButton(
            onClick = onResetCustomTheme,
            shape = RoundedCornerShape(8.dp),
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

/** Miniature live IME surface rendered directly from [KeyboardTheme.fromCustom]. */
@Composable
fun KeyboardThemePreview(
    colors: CustomThemeColors,
    modifier: Modifier = Modifier,
) {
    val theme = KeyboardTheme.fromCustom(colors)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(theme.background),
        border = BorderStroke(1.dp, Color(theme.stripDivider)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Top candidate / wordmark strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    color = Color(theme.wordmarkText),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                PreviewChip(
                    label = "lat",
                    fill = Color(theme.candidateChipFill),
                    textColor = Color(theme.candidatePrimaryText),
                )
                PreviewChip(
                    label = "လက်ကွက်",
                    fill = Color(theme.candidateChipFill),
                    textColor = Color(theme.candidatePrimaryText),
                )
            }

            HorizontalDivider(color = Color(theme.stripDivider))

            // Row 1: regular character keys + pressed sample showing accentColor
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val row1 = listOf("Q" to "1", "W" to "2", "E" to "3", "R" to "4", "T" to "5")
                row1.forEachIndexed { idx, (label, hint) ->
                    val keyFill = if (idx == 2) theme.keyPressedFill else theme.keyFill
                    PreviewKey(
                        label = label,
                        hint = hint,
                        fill = Color(keyFill),
                        textColor = Color(theme.keyText),
                        hintColor = Color(theme.hintText),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Row 2: modifier + alpha keys + backspace
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PreviewKey(
                    label = "⇧",
                    hint = null,
                    fill = Color(theme.modifierKeyFill),
                    textColor = Color(theme.keyText),
                    hintColor = Color(theme.hintText),
                    modifier = Modifier.weight(1.25f),
                )
                listOf("A" to "@", "S" to "#", "D" to "$").forEach { (label, hint) ->
                    PreviewKey(
                        label = label,
                        hint = hint,
                        fill = Color(theme.keyFill),
                        textColor = Color(theme.keyText),
                        hintColor = Color(theme.hintText),
                        modifier = Modifier.weight(1f),
                    )
                }
                PreviewKey(
                    label = "⌫",
                    hint = null,
                    fill = Color(theme.modifierKeyFill),
                    textColor = Color(theme.keyText),
                    hintColor = Color(theme.hintText),
                    modifier = Modifier.weight(1.25f),
                )
            }

            // Row 3: bottom row with modifier, spacebar, and accent enter key
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PreviewKey(
                    label = "?123",
                    hint = null,
                    fill = Color(theme.modifierKeyFill),
                    textColor = Color(theme.keyText),
                    hintColor = Color(theme.hintText),
                    modifier = Modifier.weight(1.4f),
                )
                PreviewKey(
                    label = "English",
                    hint = null,
                    fill = Color(theme.keyFill),
                    textColor = Color(theme.keyText),
                    hintColor = Color(theme.hintText),
                    modifier = Modifier.weight(3.2f),
                )
                PreviewKey(
                    label = "↵",
                    hint = null,
                    fill = Color(theme.enterKeyFill),
                    textColor = Color(theme.keyText),
                    hintColor = Color(theme.hintText),
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}

@Composable
private fun PreviewChip(
    label: String,
    fill: Color,
    textColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(fill)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PreviewKey(
    label: String,
    hint: String?,
    fill: Color,
    textColor: Color,
    hintColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(fill)
            .padding(horizontal = 3.dp, vertical = 2.dp),
    ) {
        if (hint != null) {
            Text(
                text = hint,
                color = hintColor,
                fontSize = 7.sp,
                lineHeight = 8.sp,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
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
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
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
