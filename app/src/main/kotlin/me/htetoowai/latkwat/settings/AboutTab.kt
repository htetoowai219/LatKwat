package me.htetoowai.latkwat.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.net.URLEncoder
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.R

/** Categories available inside the Send Feedback dialog. */
enum class FeedbackCategory(val displayName: String) {
    BUG_REPORT("Bug Report"),
    FEATURE_REQUEST("Feature Request"),
    TYPING_AND_LAYOUT("Typing & Layout"),
    GENERAL_FEEDBACK("General Feedback"),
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

    fun formatAuthorCreditPrefix(prefix: String): String = "${prefix.trimEnd()} "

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

/** Send Feedback Material 3 dialog with 4 category chips, message field, and version metadata row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SendFeedbackDialog(
    onDismiss: () -> Unit,
    onSend: (FeedbackCategory, String) -> Unit,
) {
    var selectedCategory by rememberSaveable { mutableStateOf(FeedbackCategory.BUG_REPORT) }
    var message by rememberSaveable { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.feedback_dialog_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.feedback_dialog_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // Category Chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.feedback_category_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FeedbackCategory.entries.forEach { category ->
                            val labelRes = when (category) {
                                FeedbackCategory.BUG_REPORT -> R.string.feedback_category_bug
                                FeedbackCategory.FEATURE_REQUEST -> R.string.feedback_category_feature
                                FeedbackCategory.TYPING_AND_LAYOUT -> R.string.feedback_category_typing_layout
                                FeedbackCategory.GENERAL_FEEDBACK -> R.string.feedback_category_general
                            }
                            val selected = selectedCategory == category
                            Surface(
                                onClick = { selectedCategory = category },
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                contentColor = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                // Message Input
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.feedback_message_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.feedback_message_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        minLines = 4,
                        maxLines = 6,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Version Metadata Row
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.feedback_version_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.feedback_version_value, BuildConfig.VERSION_NAME),
                            style = LatKwatMonoSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // Dialog Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Button(
                        onClick = { onSend(selectedCategory, message) },
                        enabled = FeedbackPayloadBuilder.isMessageValid(message),
                        shape = CircleShape,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.feedback_action_send),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/** Open-Source Licenses dialog listing bundled third-party dependencies. */
@Composable
fun OpenSourceLicensesDialog(
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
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
