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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.SymbolKeymaps
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.CustomThemeSlotsState
import me.htetoowai.latkwat.prefs.HexColorCodec
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.ThemeImportError
import me.htetoowai.latkwat.prefs.ThemeImportResult
import me.htetoowai.latkwat.prefs.ThemeShareCodec
import me.htetoowai.latkwat.ui.KeyboardTheme

enum class PreviewBackdropTone {
    DARK,
    LIGHT,
}

private fun slotLabelRes(slot: CustomThemeColorSlot): Int =
    when (slot) {
        CustomThemeColorSlot.BACKGROUND -> R.string.custom_theme_slot_background
        CustomThemeColorSlot.CANDIDATE_STRIP_BACKGROUND -> R.string.custom_theme_slot_candidate_strip
        CustomThemeColorSlot.KEY_COLOR -> R.string.custom_theme_slot_key_color
        CustomThemeColorSlot.MODIFIER_KEY_COLOR -> R.string.custom_theme_slot_modifier_key
        CustomThemeColorSlot.KEY_BORDER -> R.string.custom_theme_slot_key_border
        CustomThemeColorSlot.KEY_TEXT -> R.string.custom_theme_slot_key_text
        CustomThemeColorSlot.HINT_TEXT -> R.string.custom_theme_slot_hint_text
        CustomThemeColorSlot.ACTION_KEY_ACCENT -> R.string.custom_theme_slot_action_key_accent
        CustomThemeColorSlot.KEY_PRESS_HIGHLIGHT -> R.string.custom_theme_slot_key_press_highlight
    }

/** Inline custom theme editor exposing multi-slot selector, spacebar text, 9 color slots, background image picker, blur toggle, sharing, and reset button. */
@Composable
fun CustomThemeEditor(
    slotsState: CustomThemeSlotsState = CustomThemeSlotsState.Default,
    colors: CustomThemeColors,
    backdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default,
    spacebarText: String = "",
    frostedSupported: Boolean = false,
    isCrossWindowBlurEnabled: Boolean = false,
    onSelectSlot: (String) -> Unit = {},
    onCreateSlot: () -> Unit = {},
    onRenameSlot: (String, String) -> Unit = { _, _ -> },
    onDeleteSlot: (String) -> Unit = {},
    onSpacebarTextChanged: (String) -> Unit = {},
    onUpdateColor: (CustomThemeColorSlot, Int) -> Unit,
    onPickBackgroundImage: () -> Unit = {},
    onClearBackgroundImage: () -> Unit = {},
    onBlurEnabledChanged: (Boolean) -> Unit = {},
    onImageDimPercentChanged: (Int) -> Unit = {},
    onBlurOpacityPercentChanged: (Int) -> Unit = {},
    onCopyThemeCode: () -> Unit = {},
    onImportThemeCode: (String) -> ThemeImportResult = {
        ThemeImportResult.Error(ThemeImportError.EMPTY_INPUT, "Import unavailable")
    },
    onRefreshClipboardCode: () -> String? = { null },
    onExportThemeJson: () -> Unit = {},
    onImportThemeJson: () -> Unit = {},
    onResetCustomTheme: () -> Unit,
) {
    val activeSlot = slotsState.activeSlot
    var editingSlot by rememberSaveable { mutableStateOf<CustomThemeColorSlot?>(null) }
    var showImportCodeDialog by rememberSaveable { mutableStateOf(false) }
    var importCodePrefill by rememberSaveable { mutableStateOf<String?>(null) }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var spacebarDraft by remember(activeSlot.id) { mutableStateOf(spacebarText) }

    LaunchedEffect(activeSlot.id, spacebarText) {
        if (CustomThemeSlotsState.sanitizeSpacebarText(spacebarDraft) != spacebarText) {
            spacebarDraft = spacebarText
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.custom_theme_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TextButton(
                    onClick = { showRenameDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_slot_rename),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (slotsState.canDeleteSlot) {
                    TextButton(
                        onClick = { showDeleteDialog = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.custom_theme_slot_delete),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        // Compact 1..3 Custom Theme Slot selector strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            slotsState.slots.forEach { slot ->
                val isSelected = slot.id == activeSlot.id
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        },
                    ),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectSlot(slot.id) },
                ) {
                    Text(
                        text = slot.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
            if (slotsState.canAddSlot) {
                OutlinedButton(
                    onClick = onCreateSlot,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_slot_new),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }

        // Per-slot Spacebar Text input
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedTextField(
                value = spacebarDraft,
                onValueChange = { raw ->
                    val singleLine = CustomThemeSlotsState.truncateSingleLine(
                        raw = raw,
                        maxLength = CustomThemeSlotsState.MAX_SPACEBAR_TEXT_LENGTH,
                    )
                    spacebarDraft = singleLine
                    onSpacebarTextChanged(CustomThemeSlotsState.sanitizeSpacebarText(singleLine))
                },
                singleLine = true,
                label = { Text(text = stringResource(R.string.custom_theme_spacebar_label)) },
                placeholder = { Text(text = stringResource(R.string.custom_theme_spacebar_placeholder)) },
                trailingIcon = if (spacebarDraft.isNotEmpty()) {
                    {
                        TextButton(
                            onClick = {
                                spacebarDraft = ""
                                onSpacebarTextChanged("")
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.custom_theme_spacebar_clear),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                } else {
                    null
                },
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.custom_theme_spacebar_helper),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        Text(
                            text = stringResource(
                                R.string.custom_theme_char_count,
                                spacebarDraft.length,
                                CustomThemeSlotsState.MAX_SPACEBAR_TEXT_LENGTH,
                            ),
                            style = LatKwatMonoSmall,
                        )
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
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

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.custom_theme_sharing_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeShareButton(
                    label = stringResource(R.string.custom_theme_copy_code),
                    onClick = onCopyThemeCode,
                    modifier = Modifier.weight(1f),
                )
                ThemeShareButton(
                    label = stringResource(R.string.custom_theme_import_code),
                    onClick = {
                        importCodePrefill = onRefreshClipboardCode()
                        showImportCodeDialog = true
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeShareButton(
                    label = stringResource(R.string.custom_theme_export_json),
                    onClick = onExportThemeJson,
                    modifier = Modifier.weight(1f),
                )
                ThemeShareButton(
                    label = stringResource(R.string.custom_theme_import_json),
                    onClick = onImportThemeJson,
                    modifier = Modifier.weight(1f),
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
        ColorPickerBottomSheet(
            slotLabel = stringResource(slotLabelRes(slot)),
            initialColor = colors.colorFor(slot),
            onDismiss = { editingSlot = null },
            onApply = { selectedArgb ->
                onUpdateColor(slot, selectedArgb)
                editingSlot = null
            },
        )
    }

    if (showImportCodeDialog) {
        val prefill = importCodePrefill
        ImportThemeCodeDialog(
            initialCode = prefill.orEmpty(),
            prefilledFromClipboard = prefill != null,
            onDismiss = {
                showImportCodeDialog = false
                importCodePrefill = null
            },
            onImport = { rawCode ->
                val result = onImportThemeCode(rawCode)
                if (result is ThemeImportResult.Success) {
                    showImportCodeDialog = false
                    importCodePrefill = null
                }
                result
            },
        )
    }

    if (showRenameDialog) {
        RenameCustomThemeSlotDialog(
            initialName = activeSlot.name,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                onRenameSlot(activeSlot.id, newName)
                showRenameDialog = false
            },
        )
    }

    if (showDeleteDialog && slotsState.canDeleteSlot) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            title = {
                Text(
                    text = stringResource(R.string.custom_theme_slot_delete_title, activeSlot.name),
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.custom_theme_slot_delete_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSlot(activeSlot.id)
                        showDeleteDialog = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_slot_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun RenameCustomThemeSlotDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var draft by rememberSaveable(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        title = {
            Text(text = stringResource(R.string.custom_theme_slot_rename_title))
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { raw ->
                    draft = CustomThemeSlotsState.truncateSingleLine(
                        raw = raw,
                        maxLength = CustomThemeSlotsState.MAX_NAME_LENGTH,
                    )
                },
                singleLine = true,
                label = { Text(text = stringResource(R.string.custom_theme_slot_name_label)) },
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.custom_theme_char_count,
                                draft.length,
                                CustomThemeSlotsState.MAX_NAME_LENGTH,
                            ),
                            style = LatKwatMonoSmall,
                        )
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draft) },
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(text = stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ThemeShareButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = modifier,
    ) {
        Text(
            text = label,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ImportThemeCodeDialog(
    initialCode: String,
    prefilledFromClipboard: Boolean,
    onDismiss: () -> Unit,
    onImport: (String) -> ThemeImportResult,
) {
    var codeInput by rememberSaveable(initialCode) { mutableStateOf(initialCode) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val genericErrorText = stringResource(R.string.custom_theme_import_error_generic)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        title = {
            Text(text = stringResource(R.string.custom_theme_import_dialog_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (prefilledFromClipboard) {
                    Text(
                        text = stringResource(R.string.custom_theme_import_clipboard_detected),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { next ->
                        codeInput = next
                        errorMessage = null
                    },
                    label = { Text(text = stringResource(R.string.custom_theme_import_code_label)) },
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(text = msg) } },
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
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
                onClick = {
                    val trimmed = codeInput.trim()
                    val previewValidation = ThemeShareCodec.decodeShareCode(trimmed)
                    if (previewValidation is ThemeImportResult.Error) {
                        errorMessage = previewValidation.detail.ifBlank { genericErrorText }
                    } else {
                        val applyResult = onImport(trimmed)
                        if (applyResult is ThemeImportResult.Error) {
                            errorMessage = applyResult.detail.ifBlank { genericErrorText }
                        }
                    }
                },
                enabled = codeInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(text = stringResource(R.string.action_apply))
            }
        },
    )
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

/** Miniature live IME surface previewing [KeyboardTheme], height, spacing, corner radius, borders, 3D depth, and backdrop. */
@Composable
fun KeyboardThemePreview(
    theme: KeyboardTheme,
    keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL,
    keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT,
    keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL,
    showKeyBorders: Boolean = true,
    keyDepthEnabled: Boolean = false,
    bottomPaddingDp: Int = 0,
    isFrosted: Boolean = false,
    previewBackdropTone: PreviewBackdropTone = PreviewBackdropTone.DARK,
    backdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default,
    backgroundImageBitmap: ImageBitmap? = null,
    spacebarLabel: String = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
    modifier: Modifier = Modifier,
) {
    val fontScale = KeyFontSize.toScale(keyFontSizePercent)
    val keyHeight = when (keyboardHeightPreset) {
        KeyboardHeightPreset.COMPACT -> 24.dp
        KeyboardHeightPreset.NORMAL -> 28.dp
        KeyboardHeightPreset.TALL -> 32.dp
    }
    val keyGap = when (keySpacingPreset) {
        KeySpacingPreset.TIGHT -> 2.dp
        KeySpacingPreset.NORMAL -> 3.dp
        KeySpacingPreset.SPACIOUS -> 5.dp
    }
    val extraBottomPreviewPadding = (bottomPaddingDp.coerceIn(0, 48) * 0.45f).dp
    val borderStroke = if (showKeyBorders) BorderStroke(1.dp, Color(theme.keyBorder)) else null
    val cornerRadiusDp = theme.keyCornerRadiusDp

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

                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top candidate strip reflecting theme.candidateStripBackground
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(theme.candidateStripBackground))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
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

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 8.dp,
                                top = 6.dp,
                                end = 8.dp,
                                bottom = 8.dp + extraBottomPreviewPadding,
                            ),
                        verticalArrangement = Arrangement.spacedBy(keyGap + 1.dp),
                    ) {
                        // Row 1: regular character keys + pressed sample showing keyPressHighlight + press shift
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(keyGap),
                        ) {
                            val row1 = listOf("q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5")
                            row1.forEachIndexed { idx, (label, hint) ->
                                val isPressedSample = idx == 2
                                val keyFill = if (isPressedSample) theme.keyPressedFill else theme.keyFill
                                PreviewKey(
                                    label = label,
                                    hint = hint,
                                    fill = Color(keyFill),
                                    bevelColor = Color(KeyboardTheme.deriveKeyBevelColor(theme.keyFill)),
                                    textColor = Color(theme.keyText),
                                    hintColor = Color(theme.hintText),
                                    fontScale = fontScale,
                                    keyHeight = keyHeight,
                                    cornerRadiusDp = cornerRadiusDp,
                                    borderStroke = borderStroke,
                                    keyDepthEnabled = keyDepthEnabled,
                                    isPressedSample = isPressedSample,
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
                                bevelColor = Color(KeyboardTheme.deriveKeyBevelColor(theme.modifierKeyFill)),
                                textColor = Color(theme.keyText),
                                hintColor = Color(theme.hintText),
                                fontScale = fontScale,
                                keyHeight = keyHeight,
                                cornerRadiusDp = cornerRadiusDp,
                                borderStroke = borderStroke,
                                keyDepthEnabled = keyDepthEnabled,
                                modifier = Modifier.weight(1.25f),
                            )
                            listOf("a" to "@", "s" to "#", "d" to "$").forEach { (label, hint) ->
                                PreviewKey(
                                    label = label,
                                    hint = hint,
                                    fill = Color(theme.keyFill),
                                    bevelColor = Color(KeyboardTheme.deriveKeyBevelColor(theme.keyFill)),
                                    textColor = Color(theme.keyText),
                                    hintColor = Color(theme.hintText),
                                    fontScale = fontScale,
                                    keyHeight = keyHeight,
                                    cornerRadiusDp = cornerRadiusDp,
                                    borderStroke = borderStroke,
                                    keyDepthEnabled = keyDepthEnabled,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            PreviewKey(
                                label = "⌫",
                                hint = null,
                                fill = Color(theme.modifierKeyFill),
                                bevelColor = Color(KeyboardTheme.deriveKeyBevelColor(theme.modifierKeyFill)),
                                textColor = Color(theme.keyText),
                                hintColor = Color(theme.hintText),
                                fontScale = fontScale,
                                keyHeight = keyHeight,
                                cornerRadiusDp = cornerRadiusDp,
                                borderStroke = borderStroke,
                                keyDepthEnabled = keyDepthEnabled,
                                modifier = Modifier.weight(1.25f),
                            )
                        }

                        // Row 3: bottom row with modifier, spacebar, and action accent enter key
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(keyGap),
                        ) {
                            PreviewKey(
                                label = "123",
                                hint = null,
                                fill = Color(theme.modifierKeyFill),
                                bevelColor = Color(KeyboardTheme.deriveKeyBevelColor(theme.modifierKeyFill)),
                                textColor = Color(theme.keyText),
                                hintColor = Color(theme.hintText),
                                fontScale = fontScale,
                                keyHeight = keyHeight,
                                cornerRadiusDp = cornerRadiusDp,
                                borderStroke = borderStroke,
                                keyDepthEnabled = keyDepthEnabled,
                                modifier = Modifier.weight(1.4f),
                            )
                            PreviewKey(
                                label = spacebarLabel.ifBlank { SymbolKeymaps.SPACEBAR_BRAND_LABEL },
                                hint = null,
                                fill = Color(theme.keyFill),
                                bevelColor = Color(KeyboardTheme.deriveKeyBevelColor(theme.keyFill)),
                                textColor = Color(theme.keyText),
                                hintColor = Color(theme.hintText),
                                fontScale = fontScale,
                                keyHeight = keyHeight,
                                cornerRadiusDp = cornerRadiusDp,
                                borderStroke = borderStroke,
                                keyDepthEnabled = keyDepthEnabled,
                                modifier = Modifier.weight(3.2f),
                            )
                            PreviewKey(
                                label = "↵",
                                hint = null,
                                fill = Color(theme.enterKeyFill),
                                bevelColor = Color(KeyboardTheme.deriveKeyBevelColor(theme.enterKeyFill)),
                                textColor = Color(theme.keyText),
                                hintColor = Color(theme.hintText),
                                fontScale = fontScale,
                                keyHeight = keyHeight,
                                cornerRadiusDp = cornerRadiusDp,
                                borderStroke = borderStroke,
                                keyDepthEnabled = keyDepthEnabled,
                                modifier = Modifier.weight(1.4f),
                            )
                        }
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
    bevelColor: Color,
    textColor: Color,
    hintColor: Color,
    fontScale: Float,
    keyHeight: androidx.compose.ui.unit.Dp,
    cornerRadiusDp: Float,
    borderStroke: BorderStroke?,
    keyDepthEnabled: Boolean = false,
    isPressedSample: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val labelDp = (if (label.length >= 2) 9.5f else 11.5f) * fontScale
    val hintDp = 7f * fontScale
    val labelSize = with(density) { labelDp.dp.toSp() }
    val labelLineHeight = with(density) { (labelDp + 2f).dp.toSp() }
    val hintSize = with(density) { hintDp.dp.toSp() }
    val hintLineHeight = with(density) { (hintDp + 1f).dp.toSp() }
    val shape = RoundedCornerShape(cornerRadiusDp.dp)

    val faceContent: @Composable (Modifier) -> Unit = { faceMod ->
        Box(
            modifier = faceMod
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
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    if (keyDepthEnabled) {
        val cornerPx = with(density) { cornerRadiusDp.dp.toPx() }
        val ledgePx = with(density) { 2.dp.toPx() }
        val pressShiftPx = with(density) { 1.5.dp.toPx() }
        Box(
            modifier = modifier
                .height(keyHeight)
                .drawBehind {
                    val shift = if (isPressedSample) pressShiftPx else 0f
                    val faceRight = (size.width - ledgePx + shift).coerceAtLeast(shift)
                    val faceBottom = (size.height - ledgePx + shift).coerceAtLeast(shift)
                    val bevelCorner = CornerRadius(cornerPx, cornerPx)
                    val bevelTopLeft = Offset(ledgePx, ledgePx)
                    val bevelSize = Size(
                        width = (size.width - ledgePx).coerceAtLeast(0f),
                        height = (size.height - ledgePx).coerceAtLeast(0f),
                    )
                    if (fill.alpha < 1f) {
                        val facePath = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = shift,
                                    top = shift,
                                    right = faceRight,
                                    bottom = faceBottom,
                                    cornerRadius = bevelCorner,
                                ),
                            )
                        }
                        clipPath(facePath, clipOp = ClipOp.Difference) {
                            drawRoundRect(
                                color = bevelColor,
                                topLeft = bevelTopLeft,
                                size = bevelSize,
                                cornerRadius = bevelCorner,
                            )
                        }
                    } else {
                        drawRoundRect(
                            color = bevelColor,
                            topLeft = bevelTopLeft,
                            size = bevelSize,
                            cornerRadius = bevelCorner,
                        )
                    }
                },
        ) {
            val faceModifier = if (isPressedSample) {
                Modifier
                    .matchParentSize()
                    .padding(start = 1.5.dp, top = 1.5.dp, end = 0.5.dp, bottom = 0.5.dp)
            } else {
                Modifier
                    .matchParentSize()
                    .padding(end = 2.dp, bottom = 2.dp)
            }
            faceContent(faceModifier)
        }
    } else {
        faceContent(modifier.height(keyHeight))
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
