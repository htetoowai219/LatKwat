package me.htetoowai.latkwat.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelErrorKind
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.handwriting.formatModelSizeMb
import me.htetoowai.latkwat.languages.LanguagePackItem
import me.htetoowai.latkwat.languages.LanguagePackStatus
import me.htetoowai.latkwat.prefs.ImePreferences

/** Languages tab: IME status banner, Active Languages cards, and Handwriting Models management. */
@Composable
fun LanguagesTab(
    imeStatus: ImeStatus,
    burmeseTypingStyle: BurmeseTypingStyle,
    japaneseEnabled: Boolean,
    japaneseLayoutId: String = ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID,
    koreanEnabled: Boolean = false,
    languagePacks: List<LanguagePackItem>,
    handwritingModels: Map<HandwritingLanguage, HandwritingModelStatus>,
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
    onOpenEnglishSettings: () -> Unit,
    onOpenBurmeseSettings: () -> Unit,
    onOpenJapaneseSettings: () -> Unit,
    onOpenKoreanSettings: () -> Unit = {},
    onDownloadLanguagePack: (String) -> Unit,
    onDeleteLanguagePack: (String) -> Unit,
    onDownloadHandwritingModel: (HandwritingLanguage) -> Unit,
    onDeleteHandwritingModel: (HandwritingLanguage) -> Unit,
    scrollState: ScrollState,
) {
    var showJapanesePrerequisiteDialog by rememberSaveable { mutableStateOf(false) }
    var showKoreanPrerequisiteDialog by rememberSaveable { mutableStateOf(false) }
    val comingSoonPacks = languagePacks.filter { it.manifest.isComingSoon }
    val extraPacks = languagePacks.filter {
        it.manifest.id !in setOf("en", "my", "ja", "ko") && !it.manifest.isComingSoon
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        ImeStatusBanner(
            imeStatus = imeStatus,
            onEnableIme = onEnableIme,
            onSelectIme = onSelectIme,
        )

        SettingsSection(title = stringResource(R.string.section_active_languages)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EnglishLanguageCard(
                    onClick = onOpenEnglishSettings,
                )

                BurmeseLanguageCard(
                    typingStyle = burmeseTypingStyle,
                    onClick = onOpenBurmeseSettings,
                )

                JapaneseLanguageCard(
                    japaneseEnabled = japaneseEnabled,
                    japaneseLayoutId = japaneseLayoutId,
                    onClick = onOpenJapaneseSettings,
                )

                KoreanLanguageCard(
                    koreanEnabled = koreanEnabled,
                    onClick = onOpenKoreanSettings,
                )

                extraPacks.forEach { item ->
                    ExtraLanguagePackCard(
                        item = item,
                        onDownload = { onDownloadLanguagePack(item.manifest.id) },
                        onDelete = { onDeleteLanguagePack(item.manifest.id) },
                    )
                }

                comingSoonPacks.forEach { item ->
                    ComingSoonLanguageCard(item = item)
                }
            }
        }

        HandwritingModelsSection(
            handwritingModels = handwritingModels,
            onDownload = { language ->
                when {
                    language == HandwritingLanguage.JAPANESE && !japaneseEnabled -> {
                        showJapanesePrerequisiteDialog = true
                    }
                    language == HandwritingLanguage.KOREAN && !koreanEnabled -> {
                        showKoreanPrerequisiteDialog = true
                    }
                    else -> onDownloadHandwritingModel(language)
                }
            },
            onDelete = onDeleteHandwritingModel,
        )

        Spacer(modifier = Modifier.height(4.dp))
    }

    if (showJapanesePrerequisiteDialog) {
        AlertDialog(
            onDismissRequest = { showJapanesePrerequisiteDialog = false },
            title = { Text(text = stringResource(R.string.handwriting_ja_prereq_title)) },
            text = { Text(text = stringResource(R.string.handwriting_ja_prereq_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showJapanesePrerequisiteDialog = false
                        onOpenJapaneseSettings()
                    },
                ) {
                    Text(text = stringResource(R.string.handwriting_ja_prereq_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showJapanesePrerequisiteDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showKoreanPrerequisiteDialog) {
        AlertDialog(
            onDismissRequest = { showKoreanPrerequisiteDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            title = { Text(text = stringResource(R.string.handwriting_ko_prereq_title)) },
            text = { Text(text = stringResource(R.string.handwriting_ko_prereq_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showKoreanPrerequisiteDialog = false
                        onOpenKoreanSettings()
                    },
                ) {
                    Text(text = stringResource(R.string.handwriting_ko_prereq_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showKoreanPrerequisiteDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ImeStatusBanner(
    imeStatus: ImeStatus,
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
) {
    if (imeStatus.isReady) {
        SettingsCard(
            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.setup_active_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                TextButton(
                    onClick = onSelectIme,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.setup_switch_action),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    } else {
        val statusLabelRes = if (imeStatus.isEnabled) {
            R.string.setup_inactive_select_title
        } else {
            R.string.setup_inactive_enable_title
        }
        val actionLabelRes = if (imeStatus.isEnabled) {
            R.string.setup_select_action
        } else {
            R.string.setup_enable_action
        }
        val onAction = if (imeStatus.isEnabled) onSelectIme else onEnableIme

        SettingsCard(
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tab_keyboard),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(statusLabelRes),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Button(
                    onClick = onAction,
                    shape = CircleShape,
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(actionLabelRes),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun EnglishLanguageCard(
    onClick: () -> Unit,
) {
    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.lang_english_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.lang_english_meta),
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActivePillBadge()
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BurmeseLanguageCard(
    typingStyle: BurmeseTypingStyle,
    onClick: () -> Unit,
) {
    val styleLabelRes = when (typingStyle) {
        BurmeseTypingStyle.BAGAN -> R.string.typing_style_bagan_title
        BurmeseTypingStyle.THIN_BONE_GYI -> R.string.typing_style_thin_bone_gyi_title
        BurmeseTypingStyle.UNICODE -> R.string.typing_style_unicode_title
    }
    val styleName = stringResource(styleLabelRes)

    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.lang_burmese_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.lang_burmese_meta_fmt, styleName),
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActivePillBadge()
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun JapaneseLanguageCard(
    japaneseEnabled: Boolean,
    japaneseLayoutId: String,
    onClick: () -> Unit,
) {
    val layoutLabelRes = if (japaneseLayoutId == ImePreferences.FLICK_JAPANESE_LAYOUT_ID) {
        R.string.japanese_style_flick_title
    } else {
        R.string.japanese_style_romaji_title
    }
    val layoutName = stringResource(layoutLabelRes)

    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.lang_japanese_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.lang_japanese_meta_fmt, layoutName),
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (japaneseEnabled) {
                    ActivePillBadge()
                } else {
                    OffPillBadge()
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun KoreanLanguageCard(
    koreanEnabled: Boolean,
    onClick: () -> Unit,
) {
    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.lang_korean_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.lang_korean_meta_2bulsik),
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (koreanEnabled) {
                    ActivePillBadge()
                } else {
                    OffPillBadge()
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OffPillBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Text(
            text = stringResource(R.string.lang_badge_off),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ComingSoonPillBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Text(
            text = stringResource(R.string.lang_coming_soon_badge),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ComingSoonLanguageCard(item: LanguagePackItem) {
    val manifest = item.manifest
    val subtitle = when (manifest.id) {
        "zh" -> stringResource(R.string.lang_chinese_meta)
        else -> "${manifest.nativeName} · ${manifest.localeTag}"
    }
    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = manifest.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ComingSoonPillBadge()
        }
    }
}

@Composable
private fun ExtraLanguagePackCard(
    item: LanguagePackItem,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val manifest = item.manifest
    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = manifest.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${manifest.nativeName} · ${manifest.localeTag}",
                    style = LatKwatMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (item.status) {
                is LanguagePackStatus.Installed -> TextButton(onClick = onDelete) {
                    Text(
                        text = stringResource(R.string.language_action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                LanguagePackStatus.Available,
                is LanguagePackStatus.Error,
                -> TextButton(onClick = onDownload) {
                    Text(text = stringResource(R.string.language_action_download))
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun ActivePillBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Text(
            text = stringResource(R.string.lang_badge_active),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun HandwritingModelsSection(
    handwritingModels: Map<HandwritingLanguage, HandwritingModelStatus>,
    onDownload: (HandwritingLanguage) -> Unit,
    onDelete: (HandwritingLanguage) -> Unit,
) {
    SettingsSection(title = stringResource(R.string.section_handwriting_models)) {
        SettingsCard(
            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            HandwritingLanguage.entries.forEachIndexed { index, language ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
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
    val langName = stringResource(language.displayNameRes)
    val statusText = when (status) {
        HandwritingModelStatus.Unknown -> stringResource(R.string.handwriting_status_checking)
        HandwritingModelStatus.NotInstalled -> stringResource(R.string.handwriting_status_not_installed)
        is HandwritingModelStatus.Downloading -> stringResource(
            R.string.handwriting_downloading_progress,
            langName,
            status.elapsedSeconds,
        )
        is HandwritingModelStatus.Installed -> {
            val sizeBytes = status.sizeBytes
            if (sizeBytes != null && sizeBytes > 0L) {
                stringResource(R.string.handwriting_status_installed_size, formatModelSizeMb(sizeBytes))
            } else {
                stringResource(R.string.handwriting_status_installed_fallback)
            }
        }
        is HandwritingModelStatus.Error -> when (status.kind) {
            HandwritingModelErrorKind.OFFLINE -> stringResource(R.string.handwriting_status_offline)
            HandwritingModelErrorKind.TIMEOUT -> stringResource(R.string.handwriting_status_timeout)
            HandwritingModelErrorKind.DELETE -> stringResource(R.string.handwriting_status_delete_error)
            HandwritingModelErrorKind.CHECK -> stringResource(R.string.handwriting_status_check_error)
            HandwritingModelErrorKind.DOWNLOAD -> stringResource(R.string.handwriting_status_error)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = langName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = statusText,
                    style = LatKwatMonoSmall,
                    color = if (status is HandwritingModelStatus.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (status is HandwritingModelStatus.Downloading && status.isSlowConnection) {
                    Text(
                        text = stringResource(R.string.handwriting_downloading_slow),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            when (status) {
                HandwritingModelStatus.Unknown,
                is HandwritingModelStatus.Downloading,
                -> Unit

                is HandwritingModelStatus.Installed -> {
                    TextButton(
                        onClick = onDelete,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.handwriting_action_delete),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                is HandwritingModelStatus.Error -> when (status.kind) {
                    HandwritingModelErrorKind.DELETE -> {
                        TextButton(
                            onClick = onDelete,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.handwriting_action_delete),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    HandwritingModelErrorKind.CHECK -> {
                        TextButton(
                            onClick = onDownload,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.handwriting_action_download),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    HandwritingModelErrorKind.DOWNLOAD,
                    HandwritingModelErrorKind.OFFLINE,
                    HandwritingModelErrorKind.TIMEOUT,
                    -> {
                        TextButton(
                            onClick = onDownload,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.handwriting_action_retry),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                HandwritingModelStatus.NotInstalled -> {
                    TextButton(
                        onClick = onDownload,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.handwriting_action_download),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        if (status is HandwritingModelStatus.Downloading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            )
        }
    }
}
