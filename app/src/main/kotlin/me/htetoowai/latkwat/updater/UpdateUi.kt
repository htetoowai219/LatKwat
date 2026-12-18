package me.htetoowai.latkwat.updater

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.settings.LatKwatMonoSmall
import java.util.Locale

/** Dismissible Slate-Blue M3 banner surfaced above root Settings tabs when a newer release exists. */
@Composable
fun UpdateAvailableBanner(
    release: AvailableRelease,
    onUpdateClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_system_update),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.updater_banner_title, release.tagName),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onUpdateClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.updater_banner_action),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onDismissClick,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.updater_banner_dismiss_cd),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Flat M3 dialog presenting version delta, release notes, APK download progress, and install CTA. */
@Composable
fun AppUpdateDialog(
    currentVersionName: String,
    release: AvailableRelease,
    installPhase: UpdateInstallPhase,
    onDownloadAndInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onGrantPermission: () -> Unit,
    onLaunchInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val notesScroll = rememberScrollState()
    val parsedBlocks = remember(release.releaseNotes) {
        ReleaseNotesFormatter.parse(release.releaseNotes)
    }

    Dialog(
        onDismissRequest = {
            if (installPhase !is UpdateInstallPhase.Downloading) {
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            ),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.updater_dialog_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                            ),
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.updater_dialog_version_delta,
                                    ensureVPrefix(currentVersionName),
                                    ensureVPrefix(release.tagName),
                                ),
                                style = LatKwatMonoSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        release.apkSizeBytes?.let { sizeBytes ->
                            Text(
                                text = "· ${formatBytesHuman(sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.updater_dialog_notes_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp, max = 240.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    ),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(notesScroll)
                            .padding(14.dp),
                    ) {
                        if (parsedBlocks.isEmpty()) {
                            Text(
                                text = stringResource(R.string.updater_dialog_notes_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            FormattedReleaseNotesContent(blocks = parsedBlocks)
                        }
                    }
                }

                when (installPhase) {
                    UpdateInstallPhase.Idle -> Unit

                    is UpdateInstallPhase.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val percent = installPhase.percent
                            if (percent != null) {
                                LinearProgressIndicator(
                                    progress = { percent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                )
                            }
                            val statusText = when {
                                installPhase.totalBytes != null && percent != null -> stringResource(
                                    R.string.updater_downloading_bytes_of_total,
                                    formatBytesHuman(installPhase.bytesRead),
                                    formatBytesHuman(installPhase.totalBytes),
                                    percent,
                                )
                                percent != null -> stringResource(
                                    R.string.updater_downloading_progress,
                                    percent,
                                )
                                else -> stringResource(
                                    R.string.updater_downloading_bytes,
                                    formatBytesHuman(installPhase.bytesRead),
                                )
                            }
                            Text(
                                text = statusText,
                                style = LatKwatMonoSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    is UpdateInstallPhase.NeedsInstallPermission -> {
                        Text(
                            text = stringResource(R.string.updater_permission_required),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    is UpdateInstallPhase.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.updater_ready_to_install),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    is UpdateInstallPhase.Error -> {
                        Text(
                            text = localizedErrorText(installPhase.kind),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (installPhase is UpdateInstallPhase.Downloading) {
                        TextButton(onClick = onCancelDownload) {
                            Text(text = stringResource(R.string.updater_dialog_cancel_action))
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text(text = stringResource(R.string.updater_dialog_later_action))
                        }
                        when (installPhase) {
                            UpdateInstallPhase.Idle -> {
                                Button(
                                    onClick = onDownloadAndInstall,
                                    shape = CircleShape,
                                ) {
                                    Text(text = stringResource(R.string.updater_dialog_download_action))
                                }
                            }
                            is UpdateInstallPhase.NeedsInstallPermission -> {
                                Button(
                                    onClick = onGrantPermission,
                                    shape = CircleShape,
                                ) {
                                    Text(text = stringResource(R.string.updater_dialog_grant_permission_action))
                                }
                            }
                            is UpdateInstallPhase.ReadyToInstall -> {
                                Button(
                                    onClick = onLaunchInstall,
                                    shape = CircleShape,
                                ) {
                                    Text(text = stringResource(R.string.updater_dialog_install_action))
                                }
                            }
                            is UpdateInstallPhase.Error -> {
                                Button(
                                    onClick = onDownloadAndInstall,
                                    shape = CircleShape,
                                ) {
                                    Text(text = stringResource(R.string.updater_dialog_retry_action))
                                }
                            }
                            is UpdateInstallPhase.Downloading -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormattedReleaseNotesContent(
    blocks: List<ReleaseNoteBlock>,
) {
    val headingColor = MaterialTheme.colorScheme.onSurface
    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
    val accentColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeColor = MaterialTheme.colorScheme.onSurface

    val annotatedBlocks = remember(blocks, headingColor, codeColor, codeBg) {
        blocks.map { block ->
            val spans = when (block) {
                is ReleaseNoteBlock.Heading -> block.spans
                is ReleaseNoteBlock.Bullet -> block.spans
                is ReleaseNoteBlock.Paragraph -> block.spans
            }
            block to buildAnnotatedReleaseNote(
                spans = spans,
                boldColor = headingColor,
                codeColor = codeColor,
                codeBackground = codeBg,
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        annotatedBlocks.forEachIndexed { index, (block, annotatedText) ->
            when (block) {
                is ReleaseNoteBlock.Heading -> {
                    Text(
                        text = annotatedText,
                        style = MaterialTheme.typography.titleSmall,
                        color = headingColor,
                        modifier = if (index > 0) Modifier.padding(top = 6.dp) else Modifier,
                    )
                }

                is ReleaseNoteBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = accentColor,
                        )
                        Text(
                            text = annotatedText,
                            style = MaterialTheme.typography.bodySmall,
                            color = bodyColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is ReleaseNoteBlock.Paragraph -> {
                    Text(
                        text = annotatedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = bodyColor,
                    )
                }
            }
        }
    }
}

private fun buildAnnotatedReleaseNote(
    spans: List<ReleaseNoteSpan>,
    boldColor: Color,
    codeColor: Color,
    codeBackground: Color,
): AnnotatedString = buildAnnotatedString {
    for (span in spans) {
        when (span) {
            is ReleaseNoteSpan.Plain -> append(span.text)
            is ReleaseNoteSpan.Bold -> {
                withStyle(
                    SpanStyle(
                        fontWeight = FontWeight.SemiBold,
                        color = boldColor,
                    ),
                ) {
                    append(span.text)
                }
            }
            is ReleaseNoteSpan.Code -> {
                withStyle(
                    SpanStyle(
                        fontFamily = LatKwatMonoSmall.fontFamily,
                        fontSize = LatKwatMonoSmall.fontSize,
                        color = codeColor,
                        background = codeBackground,
                    ),
                ) {
                    append(span.text)
                }
            }
        }
    }
}

@Composable
internal fun localizedErrorText(kind: UpdateErrorKind): String = when (kind) {
    UpdateErrorKind.OFFLINE -> stringResource(R.string.updater_error_offline)
    UpdateErrorKind.CHECK_FAILED -> stringResource(R.string.updater_error_check_failed)
    UpdateErrorKind.INVALID_APK -> stringResource(R.string.updater_error_invalid_apk)
    UpdateErrorKind.DOWNLOAD_FAILED -> stringResource(R.string.updater_error_download_failed)
    UpdateErrorKind.INSTALL_LAUNCH_FAILED -> stringResource(R.string.updater_error_install_launch)
}

internal fun formatBytesHuman(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}

private fun ensureVPrefix(rawVersion: String): String {
    val trimmed = rawVersion.trim()
    return if (trimmed.startsWith("v", ignoreCase = true)) {
        "v${trimmed.drop(1)}"
    } else {
        "v$trimmed"
    }
}
