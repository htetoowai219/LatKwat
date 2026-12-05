package me.htetoowai.latkwat.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.handwriting.formatModelSizeMb
import me.htetoowai.latkwat.languages.LanguagePackItem
import me.htetoowai.latkwat.languages.LanguagePackStatus
import me.htetoowai.latkwat.prefs.ImePreferences

private const val JAPANESE_PACK_ID = "ja"
private const val DEFAULT_KANJI_PACK_ESTIMATED_MB = 12

/**
 * Contextual sub-screen for configuring Japanese support:
 * opt-in activation, selectable Japanese Layout (Romaji QWERTY vs 12-Key Flick),
 * and offline Mozc Kanji dictionary download/delete management.
 */
@Composable
fun JapaneseSettingsScreen(
    japaneseEnabled: Boolean,
    japaneseLayoutId: String,
    kanjiPackItem: LanguagePackItem?,
    onJapaneseEnabledChanged: (Boolean) -> Unit,
    onJapaneseLayoutSelected: (String) -> Unit,
    onDownloadKanjiPack: () -> Unit,
    onDeleteKanjiPack: () -> Unit,
    scrollState: ScrollState,
) {
    val activeLayout = ImePreferences.normalizeJapaneseLayoutId(japaneseLayoutId)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SettingsCard(
            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            SwitchSettingRow(
                title = stringResource(R.string.japanese_enable_title),
                description = stringResource(R.string.japanese_enable_desc),
                checked = japaneseEnabled,
                onCheckedChange = onJapaneseEnabledChanged,
            )
        }

        SettingsSection(title = stringResource(R.string.japanese_layout_label)) {
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                JapaneseLayoutOptionCard(
                    title = stringResource(R.string.japanese_style_romaji_title),
                    description = stringResource(R.string.japanese_style_romaji_desc),
                    selected = activeLayout == ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID,
                    onClick = { onJapaneseLayoutSelected(ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID) },
                )
                JapaneseLayoutOptionCard(
                    title = stringResource(R.string.japanese_style_flick_title),
                    description = stringResource(R.string.japanese_style_flick_desc),
                    selected = activeLayout == ImePreferences.FLICK_JAPANESE_LAYOUT_ID,
                    onClick = { onJapaneseLayoutSelected(ImePreferences.FLICK_JAPANESE_LAYOUT_ID) },
                )
            }
        }

        SettingsSection(title = stringResource(R.string.section_kanji_dictionary)) {
            KanjiDictionaryCard(
                kanjiPackItem = kanjiPackItem,
                onDownload = onDownloadKanjiPack,
                onDelete = onDeleteKanjiPack,
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun JapaneseLayoutOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SettingsCard(
        borderColor = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        containerColor = if (selected) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.RadioButton,
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.outline,
                ),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun KanjiDictionaryCard(
    kanjiPackItem: LanguagePackItem?,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val estimatedMb = kanjiPackItem?.manifest?.estimatedSizeMb ?: DEFAULT_KANJI_PACK_ESTIMATED_MB
    val status = kanjiPackItem?.status ?: LanguagePackStatus.Available
    val statusText = when (status) {
        is LanguagePackStatus.Downloading -> {
            val pct = status.progressPercent
            if (pct != null) {
                stringResource(R.string.kanji_pack_downloading_pct, pct)
            } else {
                stringResource(R.string.kanji_pack_downloading)
            }
        }

        is LanguagePackStatus.Installed -> {
            val sizeBytes = status.sizeBytes
            if (sizeBytes != null && sizeBytes > 0L) {
                stringResource(R.string.kanji_pack_installed_size, formatModelSizeMb(sizeBytes))
            } else {
                stringResource(R.string.kanji_pack_installed_fallback, estimatedMb)
            }
        }

        is LanguagePackStatus.Error -> status.message.ifBlank {
            stringResource(R.string.kanji_pack_error)
        }

        LanguagePackStatus.Available,
        LanguagePackStatus.Bundled,
        LanguagePackStatus.ComingSoon,
        -> stringResource(R.string.kanji_pack_meta, estimatedMb)
    }

    SettingsCard(
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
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
                        text = stringResource(R.string.kanji_pack_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = statusText,
                        style = LatKwatMonoSmall,
                        color = if (status is LanguagePackStatus.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                when (status) {
                    is LanguagePackStatus.Downloading -> Unit

                    is LanguagePackStatus.Installed -> {
                        TextButton(
                            onClick = onDelete,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.language_action_delete),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    is LanguagePackStatus.Error -> {
                        TextButton(
                            onClick = onDownload,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.kanji_pack_action_retry),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    LanguagePackStatus.Available,
                    LanguagePackStatus.Bundled,
                    LanguagePackStatus.ComingSoon,
                    -> {
                        TextButton(
                            onClick = onDownload,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.language_action_download),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            if (status is LanguagePackStatus.Downloading) {
                val pct = status.progressPercent
                if (pct != null) {
                    LinearProgressIndicator(
                        progress = { (pct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    )
                }
            }
        }
    }
}

internal fun findJapaneseKanjiPack(languagePacks: List<LanguagePackItem>): LanguagePackItem? =
    languagePacks.firstOrNull { it.manifest.id == JAPANESE_PACK_ID }
