package me.htetoowai.latkwat.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.ThemeMode

private data class TypingStyleOption(
    val style: BurmeseTypingStyle,
    val titleRes: Int,
    val descriptionRes: Int,
)

private val TypingStyleOptions = listOf(
    TypingStyleOption(
        style = BurmeseTypingStyle.BAGAN,
        titleRes = R.string.typing_style_bagan_title,
        descriptionRes = R.string.typing_style_bagan_desc,
    ),
    TypingStyleOption(
        style = BurmeseTypingStyle.THIN_BONE_GYI,
        titleRes = R.string.typing_style_thin_bone_gyi_title,
        descriptionRes = R.string.typing_style_thin_bone_gyi_desc,
    ),
    TypingStyleOption(
        style = BurmeseTypingStyle.UNICODE,
        titleRes = R.string.typing_style_unicode_title,
        descriptionRes = R.string.typing_style_unicode_desc,
    ),
)

private val ThemeModeOptions = listOf(
    ThemeMode.SYSTEM to R.string.theme_system,
    ThemeMode.DARK to R.string.theme_dark,
    ThemeMode.LIGHT to R.string.theme_light,
    ThemeMode.CUSTOM to R.string.theme_custom,
)

private val KeyboardHeightOptions = listOf(
    KeyboardHeightPreset.COMPACT to R.string.keyboard_height_compact,
    KeyboardHeightPreset.NORMAL to R.string.keyboard_height_normal,
    KeyboardHeightPreset.TALL to R.string.keyboard_height_tall,
)

/** Keyboard settings tab: IME setup card, Burmese style, feedback toggles, and appearance/custom theme. */
@Composable
fun KeyboardTab(
    uiState: SettingsUiState,
    imeStatus: ImeStatus,
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
    onTypingStyleSelected: (BurmeseTypingStyle) -> Unit,
    onDoubleTapChanged: (Boolean) -> Unit,
    onNumberBarChanged: (Boolean) -> Unit,
    onHapticChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
    onUpdateCustomColor: (CustomThemeColorSlot, Int) -> Unit,
    onResetCustomTheme: () -> Unit,
) {
    SetupStatusCard(
        imeStatus = imeStatus,
        onEnableIme = onEnableIme,
        onSelectIme = onSelectIme,
    )

    BurmeseSection(
        typingStyle = uiState.burmeseTypingStyle,
        doubleTapEnabled = uiState.doubleTapEnabled,
        onTypingStyleSelected = onTypingStyleSelected,
        onDoubleTapChanged = onDoubleTapChanged,
    )

    KeyboardFeedbackSection(
        numberBarVisible = uiState.numberBarVisible,
        hapticEnabled = uiState.hapticEnabled,
        soundEnabled = uiState.soundEnabled,
        onNumberBarChanged = onNumberBarChanged,
        onHapticChanged = onHapticChanged,
        onSoundChanged = onSoundChanged,
    )

    AppearanceSection(
        themeMode = uiState.themeMode,
        keyboardHeightPreset = uiState.keyboardHeightPreset,
        customThemeColors = uiState.customThemeColors,
        onThemeModeSelected = onThemeModeSelected,
        onKeyboardHeightSelected = onKeyboardHeightSelected,
        onUpdateCustomColor = onUpdateCustomColor,
        onResetCustomTheme = onResetCustomTheme,
    )
}

@Composable
private fun SetupStatusCard(
    imeStatus: ImeStatus,
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
) {
    SettingsCard {
        if (imeStatus.isReady) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.setup_active_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                TextButton(
                    onClick = onSelectIme,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(text = stringResource(R.string.setup_switch_action))
                }
            }
        } else {
            Column {
                Text(
                    text = stringResource(R.string.setup_card_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 6.dp),
                )

                SetupStepRow(
                    title = stringResource(R.string.setup_step_1_title),
                    description = stringResource(R.string.setup_step_1_desc),
                    isComplete = imeStatus.isEnabled,
                    completeLabel = stringResource(R.string.setup_step_1_done),
                    actionLabel = stringResource(R.string.setup_step_1_action),
                    actionEnabled = !imeStatus.isEnabled,
                    onAction = onEnableIme,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SetupStepRow(
                    title = stringResource(R.string.setup_step_2_title),
                    description = stringResource(R.string.setup_step_2_desc),
                    isComplete = false,
                    completeLabel = "",
                    actionLabel = stringResource(R.string.setup_step_2_action),
                    actionEnabled = imeStatus.isEnabled,
                    onAction = onSelectIme,
                )
            }
        }
    }
}

@Composable
private fun SetupStepRow(
    title: String,
    description: String,
    isComplete: Boolean,
    completeLabel: String,
    actionLabel: String,
    actionEnabled: Boolean,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (isComplete) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = completeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            Button(
                onClick = onAction,
                enabled = actionEnabled,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(text = actionLabel)
            }
        }
    }
}

@Composable
private fun BurmeseSection(
    typingStyle: BurmeseTypingStyle,
    doubleTapEnabled: Boolean,
    onTypingStyleSelected: (BurmeseTypingStyle) -> Unit,
    onDoubleTapChanged: (Boolean) -> Unit,
) {
    SettingsSection(title = stringResource(R.string.section_burmese)) {
        SettingsCard {
            Column(modifier = Modifier.selectableGroup()) {
                Text(
                    text = stringResource(R.string.typing_style_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 4.dp),
                )

                TypingStyleOptions.forEach { option ->
                    val selected = typingStyle == option.style
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                onClick = { onTypingStyleSelected(option.style) },
                                role = Role.RadioButton,
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(option.titleRes),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(option.descriptionRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SwitchSettingRow(
                title = stringResource(R.string.double_tap_title),
                description = stringResource(R.string.double_tap_desc),
                checked = doubleTapEnabled,
                onCheckedChange = onDoubleTapChanged,
            )
        }
    }
}

@Composable
private fun KeyboardFeedbackSection(
    numberBarVisible: Boolean,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    onNumberBarChanged: (Boolean) -> Unit,
    onHapticChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
) {
    SettingsSection(title = stringResource(R.string.section_keyboard_feedback)) {
        SettingsCard {
            SwitchSettingRow(
                title = stringResource(R.string.number_bar_title),
                description = stringResource(R.string.number_bar_desc),
                checked = numberBarVisible,
                onCheckedChange = onNumberBarChanged,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchSettingRow(
                title = stringResource(R.string.haptic_title),
                description = stringResource(R.string.haptic_desc),
                checked = hapticEnabled,
                onCheckedChange = onHapticChanged,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchSettingRow(
                title = stringResource(R.string.sound_title),
                description = stringResource(R.string.sound_desc),
                checked = soundEnabled,
                onCheckedChange = onSoundChanged,
            )
        }
    }
}

@Composable
private fun AppearanceSection(
    themeMode: ThemeMode,
    keyboardHeightPreset: KeyboardHeightPreset,
    customThemeColors: CustomThemeColors,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
    onUpdateCustomColor: (CustomThemeColorSlot, Int) -> Unit,
    onResetCustomTheme: () -> Unit,
) {
    SettingsSection(title = stringResource(R.string.section_appearance)) {
        SettingsCard {
            SegmentedOptionGroup(
                label = stringResource(R.string.keyboard_height_label),
                options = KeyboardHeightOptions,
                selectedOption = keyboardHeightPreset,
                onOptionSelected = onKeyboardHeightSelected,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SegmentedOptionGroup(
                label = stringResource(R.string.theme_label),
                options = ThemeModeOptions,
                selectedOption = themeMode,
                onOptionSelected = onThemeModeSelected,
            )
            AnimatedVisibility(visible = themeMode == ThemeMode.CUSTOM) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CustomThemeEditor(
                        colors = customThemeColors,
                        onUpdateColor = onUpdateCustomColor,
                        onResetCustomTheme = onResetCustomTheme,
                    )
                }
            }
        }
    }
}
