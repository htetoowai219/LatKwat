package me.htetoowai.latkwat.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.QuickSwitchPair
import me.htetoowai.latkwat.core.SwitchableLanguageOption
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.updater.ManualCheckStatus
import me.htetoowai.latkwat.updater.localizedErrorText

private val HandwritingDelayOptions = listOf(
    HandwritingAutoShiftDelay.FAST to R.string.handwriting_delay_fast,
    HandwritingAutoShiftDelay.NORMAL to R.string.handwriting_delay_normal,
    HandwritingAutoShiftDelay.SLOW to R.string.handwriting_delay_slow,
    HandwritingAutoShiftDelay.OFF to R.string.handwriting_delay_off,
)

/** Settings tab: Typing & Feedback toggles, expandable Handwriting delay presets, and About & Support. */
@Composable
fun SettingsPreferencesTab(
    uiState: SettingsUiState,
    onHapticChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
    onClipboardHistoryChanged: (Boolean) -> Unit = {},
    onQuickSwitchPairChanged: (String, String) -> Unit,
    onHandwritingAutoShiftDelaySelected: (HandwritingAutoShiftDelay) -> Unit,
    onOpenUrl: (String) -> Unit,
    onSendFeedback: (FeedbackCategory, String) -> Unit,
    scrollState: ScrollState,
    manualCheckStatus: ManualCheckStatus = ManualCheckStatus.Idle,
    onCheckForUpdates: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
) {
    var quickSwitchExpanded by rememberSaveable { mutableStateOf(false) }
    var handwritingExpanded by rememberSaveable { mutableStateOf(false) }
    var showFeedbackDialog by rememberSaveable { mutableStateOf(false) }
    var showLicensesDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SettingsSection(title = stringResource(R.string.section_typing_feedback)) {
            SettingsCard(
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                SwitchSettingRow(
                    title = stringResource(R.string.haptic_title),
                    description = stringResource(R.string.haptic_desc),
                    checked = uiState.hapticEnabled,
                    onCheckedChange = onHapticChanged,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SwitchSettingRow(
                    title = stringResource(R.string.sound_title),
                    description = stringResource(R.string.sound_desc),
                    checked = uiState.soundEnabled,
                    onCheckedChange = onSoundChanged,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SwitchSettingRow(
                    title = stringResource(R.string.settings_clipboard_history_title),
                    description = stringResource(
                        if (uiState.clipboardHistoryEnabled) {
                            R.string.settings_clipboard_history_desc
                        } else {
                            R.string.settings_clipboard_history_disabled_desc
                        },
                    ),
                    checked = uiState.clipboardHistoryEnabled,
                    onCheckedChange = onClipboardHistoryChanged,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                QuickSwitchSettingRow(
                    expanded = quickSwitchExpanded,
                    onToggleExpanded = { quickSwitchExpanded = !quickSwitchExpanded },
                    pair = uiState.quickSwitchPair,
                    enabledLanguages = uiState.enabledLanguages,
                    onQuickSwitchPairChanged = onQuickSwitchPairChanged,
                )
            }
        }

        SettingsSection(title = stringResource(R.string.section_handwriting)) {
            ExpandableHandwritingDelayCard(
                expanded = handwritingExpanded,
                onToggleExpanded = { handwritingExpanded = !handwritingExpanded },
                autoShiftDelay = uiState.handwritingAutoShiftDelay,
                onAutoShiftDelaySelected = onHandwritingAutoShiftDelaySelected,
            )
        }

        SettingsSection(title = stringResource(R.string.section_about_support)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AboutHeaderCard(
                    onOpenUrl = onOpenUrl,
                    onOpenWhatsNew = onOpenWhatsNew,
                )

                SettingsCard(
                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    CheckForUpdatesRow(
                        status = manualCheckStatus,
                        onClick = onCheckForUpdates,
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    SettingsActionRow(
                        title = stringResource(R.string.about_feedback_title),
                        leadingIconRes = R.drawable.ic_feedback,
                        trailingIconRes = null,
                        onClick = { showFeedbackDialog = true },
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    SettingsActionRow(
                        title = stringResource(R.string.about_github_title),
                        leadingIconRes = R.drawable.ic_code,
                        trailingIconRes = R.drawable.ic_open_in_new,
                        onClick = { onOpenUrl(FeedbackPayloadBuilder.GITHUB_URL) },
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    SettingsActionRow(
                        title = stringResource(R.string.about_licenses_title),
                        leadingIconRes = R.drawable.ic_description,
                        trailingIconRes = null,
                        onClick = { showLicensesDialog = true },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }

    if (showFeedbackDialog) {
        SendFeedbackDialog(
            onDismiss = { showFeedbackDialog = false },
            onSend = { category, message ->
                showFeedbackDialog = false
                onSendFeedback(category, message)
            },
        )
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(
            onDismiss = { showLicensesDialog = false },
        )
    }
}

@Composable
private fun ExpandableHandwritingDelayCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    autoShiftDelay: HandwritingAutoShiftDelay,
    onAutoShiftDelaySelected: (HandwritingAutoShiftDelay) -> Unit,
) {
    val currentLabelRes = HandwritingDelayOptions.first { it.first == autoShiftDelay }.second
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "delayChevron",
    )

    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpanded)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.handwriting_auto_shift_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.handwriting_auto_shift_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(currentLabelRes),
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronRotation),
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HandwritingDelayOptions.chunked(2).forEach { rowOptions ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowOptions.forEach { (option, labelRes) ->
                                OptionChipSurface(
                                    label = stringResource(labelRes),
                                    selected = autoShiftDelay == option,
                                    onClick = { onAutoShiftDelaySelected(option) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSwitchSettingRow(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    pair: QuickSwitchPair,
    enabledLanguages: List<SwitchableLanguageOption>,
    onQuickSwitchPairChanged: (String, String) -> Unit,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "quick_switch_chevron",
    )
    val firstTitle = enabledLanguages.firstOrNull { it.engineId == pair.firstEngineId }?.displayName
        ?: pair.firstEngineId
    val secondTitle = enabledLanguages.firstOrNull { it.engineId == pair.secondEngineId }?.displayName
        ?: pair.secondEngineId
    var selectionState by remember(pair, expanded) {
        mutableStateOf(QuickSwitchSelectionState.fromPair(pair))
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpanded)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.quick_switch_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.quick_switch_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "$firstTitle ↔ $secondTitle",
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronRotation),
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    enabledLanguages.chunked(2).forEach { rowLanguages ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowLanguages.forEach { option ->
                                OptionChipSurface(
                                    label = option.displayName,
                                    selected = selectionState.isSelected(option.engineId),
                                    showCheckWhenSelected = true,
                                    onClick = {
                                        val result = selectionState.toggle(option.engineId)
                                        selectionState = result.state
                                        result.committedPair?.let { committed ->
                                            onQuickSwitchPairChanged(
                                                committed.firstEngineId,
                                                committed.secondEngineId,
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowLanguages.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    val hintRes = when {
                        selectionState.blockedThirdAttempt -> R.string.quick_switch_deselect_first_hint
                        selectionState.selectedIds.size < 2 -> R.string.quick_switch_select_two_hint
                        else -> null
                    }
                    if (hintRes != null) {
                        Text(
                            text = stringResource(hintRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionChipSurface(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCheckWhenSelected: Boolean = false,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected && showCheckWhenSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun AboutHeaderCard(
    onOpenUrl: (String) -> Unit,
    onOpenWhatsNew: () -> Unit,
) {
    val authorPrefix = stringResource(R.string.about_author_prefix)
    val portfolioLabel = stringResource(R.string.about_portfolio_link_label)
    val versionBadgeCd = stringResource(R.string.about_version_whats_new_cd, BuildConfig.VERSION_NAME)
    val linkColor = MaterialTheme.colorScheme.primary
    val authorAnnotated = remember(authorPrefix, portfolioLabel, linkColor) {
        buildAnnotatedString {
            append(FeedbackPayloadBuilder.formatAuthorCreditPrefix(authorPrefix))
            withLink(
                LinkAnnotation.Clickable(
                    tag = "portfolio",
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ),
                    linkInteractionListener = {
                        onOpenUrl(FeedbackPayloadBuilder.PORTFOLIO_URL)
                    },
                ),
            ) {
                append(portfolioLabel)
            }
        }
    }

    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    modifier = Modifier
                        .semantics { contentDescription = versionBadgeCd }
                        .clickable(onClick = onOpenWhatsNew),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    ),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        text = stringResource(R.string.about_version_label, BuildConfig.VERSION_NAME),
                        style = LatKwatMonoSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.about_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = authorAnnotated,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    leadingIconRes: Int,
    trailingIconRes: Int?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (trailingIconRes != null) {
            Icon(
                painter = painterResource(trailingIconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CheckForUpdatesRow(
    status: ManualCheckStatus,
    onClick: () -> Unit,
) {
    val isChecking = status is ManualCheckStatus.Checking
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isChecking, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_system_update),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.about_check_updates_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                when (status) {
                    ManualCheckStatus.Idle -> Unit
                    ManualCheckStatus.Checking -> {
                        Text(
                            text = stringResource(R.string.about_check_updates_checking),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ManualCheckStatus.UpToDate -> {
                        Text(
                            text = stringResource(
                                R.string.about_check_updates_up_to_date,
                                BuildConfig.VERSION_NAME,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is ManualCheckStatus.UpdateFound -> {
                        Text(
                            text = stringResource(
                                R.string.about_check_updates_available,
                                status.tagName,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is ManualCheckStatus.Error -> {
                        Text(
                            text = localizedErrorText(status.kind),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        if (isChecking) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
