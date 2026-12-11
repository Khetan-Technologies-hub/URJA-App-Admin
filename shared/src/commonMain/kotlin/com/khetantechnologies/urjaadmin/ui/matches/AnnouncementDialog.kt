package com.khetantechnologies.urjaadmin.ui.matches

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.announcements.AnnouncementState
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementPreview
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * The match announcement flow (ticket #9, specification §6.8): the server's preview, read-only,
 * then **Send announcement**, then an explicit confirmation. Sent counts come only from the
 * server's answer. While a request is in flight the dialog can't be dismissed.
 */
@Composable
internal fun AnnouncementDialog(
    match: AdminMatch,
    state: AnnouncementState,
    onSend: () -> Unit,
    onRetryPreview: () -> Unit,
    onClose: () -> Unit,
) {
    var confirming by remember(match.id) { mutableStateOf(false) }
    val busy = state is AnnouncementState.LoadingPreview || state is AnnouncementState.Sending
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        modifier = Modifier.widthIn(max = UrjaTheme.sizes.dialogMaxWidth),
        containerColor = UrjaTheme.colors.surface,
        title = {
            Text(
                t(Strings.announce_title, matchTitle(match)),
                style = UrjaTheme.type.title,
                color = UrjaTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm),
                modifier = Modifier.verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                when (state) {
                    AnnouncementState.Idle, AnnouncementState.LoadingPreview -> {
                        CircularProgressIndicator(color = UrjaTheme.colors.primary)
                        Muted(t(Strings.announce_loading))
                    }
                    is AnnouncementState.Ready -> {
                        PreviewCard(state.preview)
                        // A repeat is allowed, but never by accident: say it was already announced.
                        state.announcedAtMillis?.let { NoticeBanner(t(Strings.announce_repeat, IstTime.formatTime(it))) }
                    }
                    is AnnouncementState.Sending -> PreviewCard(state.preview)
                    is AnnouncementState.Sent -> {
                        PreviewCard(state.preview)
                        val result = state.result
                        NoticeBanner(
                            if (result.alreadySent) {
                                t(Strings.announce_already_sent, result.delivered.toString())
                            } else {
                                t(Strings.announce_sent, result.delivered.toString(), result.failed.toString())
                            },
                        )
                    }
                    is AnnouncementState.Failed -> {
                        state.preview?.let { PreviewCard(it) }
                        val message = buildString {
                            append(t(state.error.messageKey))
                            val server = state.serverMessage
                            if (state.error.showsServerMessage && !server.isNullOrBlank()) {
                                append("\n")
                                append(t(Strings.match_error_server_said, server))
                            }
                        }
                        ErrorBanner(message)
                    }
                }
                if (confirming && state is AnnouncementState.Ready) {
                    NoticeBanner(t(Strings.announce_confirm_body))
                }
            }
        },
        confirmButton = {
            when {
                state is AnnouncementState.Sent -> UrjaButton(t(Strings.announce_close), onClick = onClose)
                state is AnnouncementState.Failed && state.preview == null ->
                    UrjaButton(t(Strings.announce_retry), onClick = onRetryPreview)
                state is AnnouncementState.Failed ->
                    UrjaButton(t(Strings.announce_retry), onClick = onSend, icon = Icons.AutoMirrored.Filled.Send)
                confirming || state is AnnouncementState.Sending -> UrjaButton(
                    t(Strings.announce_confirm),
                    onClick = onSend,
                    variant = UrjaButtonVariant.DANGER,
                    loading = state is AnnouncementState.Sending,
                    enabled = state is AnnouncementState.Ready,
                )
                else -> UrjaButton(
                    t(Strings.announce_send),
                    onClick = { confirming = true },
                    icon = Icons.AutoMirrored.Filled.Send,
                    enabled = state is AnnouncementState.Ready,
                )
            }
        },
        dismissButton = {
            if (state !is AnnouncementState.Sent) {
                UrjaButton(
                    t(Strings.announce_cancel),
                    onClick = { if (confirming && state is AnnouncementState.Ready) confirming = false else onClose() },
                    variant = UrjaButtonVariant.TEXT,
                    enabled = !busy,
                )
            }
        },
    )
}

/** The server's copy, exactly as fans will see it. Not editable. */
@Composable
private fun PreviewCard(preview: MatchAnnouncementPreview) {
    val colors = UrjaTheme.colors
    val shape = UrjaTheme.shapes.md
    Muted(LocalizationRegistry.t(Strings.announce_preview_label))
    Column(
        verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceAlt, shape)
            .border(UrjaTheme.sizes.border, colors.outline, shape)
            .padding(UrjaTheme.spacing.md)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(preview.title, style = UrjaTheme.type.subtitle, color = colors.textPrimary)
        Text(preview.body, style = UrjaTheme.type.body, color = colors.textPrimary)
    }
    Muted(LocalizationRegistry.t(Strings.announce_preview_note))
    Muted(LocalizationRegistry.t(Strings.announce_audience))
}

private fun t(key: String, vararg args: Any?): String = LocalizationRegistry.t(key, *args)
