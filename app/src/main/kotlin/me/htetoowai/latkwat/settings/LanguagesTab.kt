package me.htetoowai.latkwat.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelErrorKind
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.handwriting.formatModelSizeMb
import me.htetoowai.latkwat.languages.LanguagePackItem
import me.htetoowai.latkwat.languages.LanguagePackStatus

/** Languages tab hosting Installed Languages, More Languages catalog, and Handwriting Models. */
@Composable
fun LanguagesTab(
    languagePacks: List<LanguagePackItem>,
    onDownloadLanguagePack: (String) -> Unit,
    onDeleteLanguagePack: (String) -> Unit,
    handwritingModels: Map<HandwritingLanguage, HandwritingModelStatus>,
    onDownloadHandwritingModel: (HandwritingLanguage) -> Unit,
    onDeleteHandwritingModel: (HandwritingLanguage) -> Unit,
) {
    val installedPacks = languagePacks.filter {
        it.status == LanguagePackStatus.Bundled || it.status is LanguagePackStatus.Installed
    }
    val morePacks = languagePacks.filterNot {
        it.status == LanguagePackStatus.Bundled || it.status is LanguagePackStatus.Installed
    }

    SettingsSection(title = stringResource(R.string.section_installed_languages)) {
        SettingsCard {
            installedPacks.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                LanguagePackRow(
                    item = item,
                    onDownload = { onDownloadLanguagePack(item.manifest.id) },
                    onDelete = { onDeleteLanguagePack(item.manifest.id) },
                )
            }
        }
    }

    if (morePacks.isNotEmpty()) {
        SettingsSection(title = stringResource(R.string.section_more_languages)) {
            SettingsCard {
                morePacks.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    LanguagePackRow(
                        item = item,
                        onDownload = { onDownloadLanguagePack(item.manifest.id) },
                        onDelete = { onDeleteLanguagePack(item.manifest.id) },
                    )
                }
            }
        }
    }

    HandwritingModelsSection(
        handwritingModels = handwritingModels,
        onDownload = onDownloadHandwritingModel,
        onDelete = onDeleteHandwritingModel,
    )
}

@Composable
private fun LanguagePackRow(
    item: LanguagePackItem,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val manifest = item.manifest
    val subtitle = if (manifest.nativeName == manifest.displayName) {
        manifest.localeTag
    } else {
        "${manifest.nativeName} · ${manifest.localeTag}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = manifest.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when (val status = item.status) {
                    is LanguagePackStatus.Installed -> {
                        val sizeText = status.sizeBytes?.let { formatModelSizeMb(it) }
                        if (sizeText != null) {
                            Text(
                                text = stringResource(R.string.language_status_installed_size, sizeText),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    LanguagePackStatus.Available -> {
                        Text(
                            text = stringResource(R.string.language_status_available, manifest.estimatedSizeMb),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is LanguagePackStatus.Downloading -> {
                        Text(
                            text = stringResource(R.string.language_status_downloading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is LanguagePackStatus.Error -> {
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    LanguagePackStatus.Bundled,
                    LanguagePackStatus.ComingSoon,
                    -> Unit
                }
            }

            when (item.status) {
                LanguagePackStatus.Bundled -> {
                    StatusBadge(
                        text = stringResource(R.string.language_status_bundled),
                        isPrimary = true,
                    )
                }

                LanguagePackStatus.ComingSoon -> {
                    StatusBadge(
                        text = stringResource(R.string.language_status_coming_soon),
                        isPrimary = false,
                    )
                }

                LanguagePackStatus.Available,
                is LanguagePackStatus.Error,
                -> {
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(text = stringResource(R.string.language_action_download))
                    }
                }

                is LanguagePackStatus.Installed -> {
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.language_action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                is LanguagePackStatus.Downloading -> Unit
            }
        }

        val status = item.status
        if (status is LanguagePackStatus.Downloading) {
            val percent = status.progressPercent
            if (percent != null) {
                LinearProgressIndicator(
                    progress = { (percent.coerceIn(0, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    isPrimary: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isPrimary) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isPrimary) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (isPrimary) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = langName,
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

                    HandwritingModelErrorKind.DOWNLOAD,
                    HandwritingModelErrorKind.OFFLINE,
                    HandwritingModelErrorKind.TIMEOUT,
                    -> {
                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(text = stringResource(R.string.handwriting_action_retry))
                        }
                    }
                }

                HandwritingModelStatus.NotInstalled -> {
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

        if (status is HandwritingModelStatus.Downloading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
    }
}
