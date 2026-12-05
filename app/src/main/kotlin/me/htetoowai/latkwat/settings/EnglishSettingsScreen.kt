package me.htetoowai.latkwat.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.R

/** Dedicated sub-screen for English typing preferences (`Double-Space Period`, `Auto-Capitalize`). */
@Composable
fun EnglishSettingsScreen(
    doubleSpacePeriodEnabled: Boolean,
    autoCapitalizeEnabled: Boolean,
    onDoubleSpacePeriodChanged: (Boolean) -> Unit,
    onAutoCapitalizeChanged: (Boolean) -> Unit,
    scrollState: ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SettingsSection(title = stringResource(R.string.section_typing_feedback)) {
            SettingsCard(
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                SwitchSettingRow(
                    title = stringResource(R.string.double_space_period_title),
                    description = stringResource(R.string.double_space_period_desc),
                    checked = doubleSpacePeriodEnabled,
                    onCheckedChange = onDoubleSpacePeriodChanged,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                SwitchSettingRow(
                    title = stringResource(R.string.auto_capitalize_title),
                    description = stringResource(R.string.auto_capitalize_desc),
                    checked = autoCapitalizeEnabled,
                    onCheckedChange = onAutoCapitalizeChanged,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}
