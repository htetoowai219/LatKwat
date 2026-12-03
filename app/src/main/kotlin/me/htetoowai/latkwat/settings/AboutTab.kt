package me.htetoowai.latkwat.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.net.URLEncoder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.R

/** Categories available inside the Send Feedback dialog. */
enum class FeedbackCategory(val displayName: String) {
    GENERAL_FEEDBACK("General Feedback"),
    BUG_REPORT("Bug Report"),
    FEATURE_REQUEST("Feature Request"),
}

/** Structured `mailto:` payload created from the Send Feedback dialog inputs. */
data class FeedbackEmailPayload(
    val recipientUri: String,
    val subject: String,
    val body: String,
)

/** Builds standardized `mailto:` subject and body payloads with device context. */
object FeedbackPayloadBuilder {
    const val RECIPIENT_URI = "mailto:contact@htetoowai.me"
    const val PORTFOLIO_URL = "https://www.htetoowai.me/"
    const val GITHUB_URL = "https://github.com/htetoowai219/LatKwat"

    fun isMessageValid(message: String): Boolean = message.isNotBlank()

    fun buildMailtoUriString(payload: FeedbackEmailPayload): String =
        "${payload.recipientUri}?subject=${encodeQueryParam(payload.subject)}&body=${encodeQueryParam(payload.body)}"

    private fun encodeQueryParam(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    fun build(
        category: FeedbackCategory,
        message: String,
        versionName: String,
        versionCode: Int,
        androidRelease: String,
        apiLevel: Int,
        manufacturer: String,
        model: String,
    ): FeedbackEmailPayload {
        val trimmedMessage = message.trim()
        val subject = "[LatKwat v$versionName] ${category.displayName}"
        val body = buildString {
            append(trimmedMessage)
            append("\n\n---\n")
            append("App: LatKwat v").append(versionName).append(" (").append(versionCode).append(")\n")
            append("Android: ").append(androidRelease).append(" (API ").append(apiLevel).append(")\n")
            append("Device: ").append(manufacturer).append(' ').append(model)
        }
        return FeedbackEmailPayload(
            recipientUri = RECIPIENT_URI,
            subject = subject,
            body = body,
        )
    }
}

private data class OpenSourceDependencyNotice(
    val name: String,
    val license: String,
    val summary: String,
)

private val OpenSourceNotices = listOf(
    OpenSourceDependencyNotice(
        name = "Kotlin & Kotlinx Coroutines",
        license = "Apache License 2.0",
        summary = "Copyright JetBrains s.r.o. and Kotlin contributors.",
    ),
    OpenSourceDependencyNotice(
        name = "AndroidX (Core KTX, Activity Compose, Jetpack Compose, Material 3, DataStore)",
        license = "Apache License 2.0",
        summary = "Copyright The Android Open Source Project.",
    ),
    OpenSourceDependencyNotice(
        name = "Google ML Kit Digital Ink Recognition",
        license = "Android Software Development Kit License / Google APIs Terms of Service",
        summary = "Copyright Google LLC. Used strictly on user opt-in for offline handwriting recognition.",
    ),
    OpenSourceDependencyNotice(
        name = "JUnit 4",
        license = "Eclipse Public License 1.0",
        summary = "Copyright JUnit contributors. Used in unit test suites.",
    ),
)

/** About tab displaying app version, author flavour with clickable portfolio, GitHub, feedback, and licenses. */
@Composable
fun AboutTab(
    onOpenUrl: (String) -> Unit,
    onSendFeedback: (FeedbackCategory, String) -> Unit,
) {
    var showFeedbackDialog by rememberSaveable { mutableStateOf(false) }
    var showLicensesDialog by rememberSaveable { mutableStateOf(false) }

    val authorPrefix = stringResource(R.string.about_author_prefix)
    val portfolioLabel = stringResource(R.string.about_portfolio_link_label)
    val linkColor = MaterialTheme.colorScheme.primary
    val authorAnnotated = remember(authorPrefix, portfolioLabel, linkColor) {
        buildAnnotatedString {
            append(authorPrefix)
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
            append(".")
        }
    }

    SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.about_version_label, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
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

    SettingsCard {
        AboutActionRow(
            title = stringResource(R.string.about_github_title),
            subtitle = stringResource(R.string.about_github_subtitle),
            leadingIconRes = R.drawable.ic_github,
            onClick = { onOpenUrl(FeedbackPayloadBuilder.GITHUB_URL) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AboutActionRow(
            title = stringResource(R.string.about_feedback_title),
            subtitle = stringResource(R.string.about_feedback_subtitle),
            leadingIconRes = null,
            onClick = { showFeedbackDialog = true },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AboutActionRow(
            title = stringResource(R.string.about_licenses_title),
            subtitle = stringResource(R.string.about_licenses_subtitle),
            leadingIconRes = null,
            onClick = { showLicensesDialog = true },
        )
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
private fun AboutActionRow(
    title: String,
    subtitle: String,
    leadingIconRes: Int?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadingIconRes != null) {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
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
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SendFeedbackDialog(
    onDismiss: () -> Unit,
    onSend: (FeedbackCategory, String) -> Unit,
) {
    var selectedCategory by rememberSaveable { mutableStateOf(FeedbackCategory.GENERAL_FEEDBACK) }
    var message by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.feedback_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.feedback_category_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(modifier = Modifier.selectableGroup()) {
                    FeedbackCategory.entries.forEach { category ->
                        val label = when (category) {
                            FeedbackCategory.GENERAL_FEEDBACK -> stringResource(R.string.feedback_category_general)
                            FeedbackCategory.BUG_REPORT -> stringResource(R.string.feedback_category_bug)
                            FeedbackCategory.FEATURE_REQUEST -> stringResource(R.string.feedback_category_feature)
                        }
                        val selected = selectedCategory == category
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    onClick = { selectedCategory = category },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(text = stringResource(R.string.feedback_message_label)) },
                    placeholder = { Text(text = stringResource(R.string.feedback_message_placeholder)) },
                    minLines = 4,
                    maxLines = 6,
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
                onClick = { onSend(selectedCategory, message) },
                enabled = FeedbackPayloadBuilder.isMessageValid(message),
            ) {
                Text(text = stringResource(R.string.feedback_action_send))
            }
        },
    )
}

@Composable
private fun OpenSourceLicensesDialog(
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.about_licenses_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OpenSourceNotices.forEachIndexed { index, notice ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = notice.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = notice.license,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = notice.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close))
            }
        },
    )
}
