package me.htetoowai.latkwat.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.BurmeseTypingStyle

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

/** Sub-screen configuring Burmese Typing Style radio cards and Double-Tap Shortcuts. */
@Composable
fun BurmeseSettingsScreen(
    typingStyle: BurmeseTypingStyle,
    doubleTapEnabled: Boolean,
    onTypingStyleSelected: (BurmeseTypingStyle) -> Unit,
    onDoubleTapChanged: (Boolean) -> Unit,
    scrollState: ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SettingsSection(title = stringResource(R.string.typing_style_label)) {
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TypingStyleOptions.forEach { option ->
                    val selected = typingStyle == option.style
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
                                    onClick = { onTypingStyleSelected(option.style) },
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
                                    text = stringResource(option.titleRes),
                                    style = MaterialTheme.typography.titleMedium,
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
            }
        }

        SettingsSection(title = stringResource(R.string.section_shortcuts)) {
            SettingsCard(
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                SwitchSettingRow(
                    title = stringResource(R.string.double_tap_title),
                    description = stringResource(R.string.double_tap_desc),
                    checked = doubleTapEnabled,
                    onCheckedChange = onDoubleTapChanged,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}
