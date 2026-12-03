package me.htetoowai.latkwat.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelErrorKind
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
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
)

private val KeyboardHeightOptions = listOf(
    KeyboardHeightPreset.COMPACT to R.string.keyboard_height_compact,
    KeyboardHeightPreset.BAGAN to R.string.keyboard_height_bagan,
    KeyboardHeightPreset.TALL to R.string.keyboard_height_tall,
)

/** Single-screen LatKwat preferences layout with live IME setup banner and sticky test input bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    imeStatus: ImeStatus,
    testText: String,
    onTestTextChange: (String) -> Unit,
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
    onTypingStyleSelected: (BurmeseTypingStyle) -> Unit,
    onDoubleTapChanged: (Boolean) -> Unit,
    onNumberBarChanged: (Boolean) -> Unit,
    onHapticChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
    handwritingModels: Map<HandwritingLanguage, HandwritingModelStatus> = emptyMap(),
    onDownloadHandwritingModel: (HandwritingLanguage) -> Unit = {},
    onDeleteHandwritingModel: (HandwritingLanguage) -> Unit = {},
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
        ),
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.settings_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            TestInputBar(
                testText = testText,
                onTestTextChange = onTestTextChange,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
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
                onThemeModeSelected = onThemeModeSelected,
                onKeyboardHeightSelected = onKeyboardHeightSelected,
            )

            HandwritingModelsSection(
                handwritingModels = handwritingModels,
                onDownload = onDownloadHandwritingModel,
                onDelete = onDeleteHandwritingModel,
            )

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSection(
    themeMode: ThemeMode,
    keyboardHeightPreset: KeyboardHeightPreset,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
) {
    SettingsSection(title = stringResource(R.string.section_appearance)) {
        SettingsCard {
            SegmentedOptionGroup(
                label = stringResource(R.string.theme_label),
                options = ThemeModeOptions,
                selectedOption = themeMode,
                onOptionSelected = onThemeModeSelected,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SegmentedOptionGroup(
                label = stringResource(R.string.keyboard_height_label),
                options = KeyboardHeightOptions,
                selectedOption = keyboardHeightPreset,
                onOptionSelected = onKeyboardHeightSelected,
            )
        }
    }
}

@Composable
private fun HandwritingModelsSection(
    handwritingModels: Map<HandwritingLanguage, HandwritingModelStatus>,
    onDownload: (HandwritingLanguage) -> Unit,
    onDelete: (HandwritingLanguage) -> Unit,
) {
    SettingsSection(title = stringResource(R.string.section_handwriting_models)) {
        SettingsCard {
            HandwritingLanguage.entries.forEachIndexed { index, language ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                val status = handwritingModels[language] ?: HandwritingModelStatus.Unknown
                HandwritingModelRow(
                    language = language,
                    status = status,
                    onDownload = { onDownload(language) },
                    onDelete = { onDelete(language) },
                )
            }
        }
    }
}

@Composable
private fun HandwritingModelRow(
    language: HandwritingLanguage,
    status: HandwritingModelStatus,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusText = when (status) {
        HandwritingModelStatus.Unknown -> stringResource(R.string.handwriting_status_checking)
        HandwritingModelStatus.NotInstalled -> stringResource(R.string.handwriting_status_not_installed)
        HandwritingModelStatus.Downloading -> stringResource(R.string.handwriting_status_downloading)
        HandwritingModelStatus.Installed -> stringResource(R.string.handwriting_status_installed)
        is HandwritingModelStatus.Error -> when (status.kind) {
            HandwritingModelErrorKind.DELETE -> stringResource(R.string.handwriting_status_delete_error)
            HandwritingModelErrorKind.CHECK -> stringResource(R.string.handwriting_status_check_error)
            HandwritingModelErrorKind.DOWNLOAD -> stringResource(R.string.handwriting_status_error)
        }
    }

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
                text = stringResource(language.displayNameRes),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (status is HandwritingModelStatus.Error) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        when (status) {
            HandwritingModelStatus.Downloading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                )
            }

            HandwritingModelStatus.Installed -> {
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.handwriting_action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            is HandwritingModelStatus.Error -> when (status.kind) {
                HandwritingModelErrorKind.DELETE -> {
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.handwriting_action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                HandwritingModelErrorKind.CHECK -> {
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(text = stringResource(R.string.handwriting_action_download))
                    }
                }

                HandwritingModelErrorKind.DOWNLOAD -> {
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(text = stringResource(R.string.handwriting_action_retry))
                    }
                }
            }

            HandwritingModelStatus.NotInstalled,
            HandwritingModelStatus.Unknown,
            -> {
                Button(
                    onClick = onDownload,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(text = stringResource(R.string.handwriting_action_download))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SegmentedOptionGroup(
    label: String,
    options: List<Pair<T, Int>>,
    selectedOption: T,
    onOptionSelected: (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth(),
        ) {
            options.forEachIndexed { index, (option, labelRes) ->
                val selected = selectedOption == option
                SegmentedButton(
                    selected = selected,
                    onClick = { onOptionSelected(option) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = options.size,
                    ),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurface,
                        activeBorderColor = MaterialTheme.colorScheme.outline,
                        inactiveBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Text(
                        text = stringResource(labelRes),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TestInputBar(
    testText: String,
    onTestTextChange: (String) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(
                value = testText,
                onValueChange = onTestTextChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                minLines = 1,
                maxLines = 3,
                shape = RoundedCornerShape(10.dp),
                placeholder = {
                    Text(
                        text = stringResource(R.string.test_input_placeholder),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = if (testText.isNotEmpty()) {
                    {
                        IconButton(onClick = { onTestTextChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.test_input_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    null
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        content()
    }
}

@Composable
private fun SettingsCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(content = content)
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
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
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}
