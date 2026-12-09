package com.khetantechnologies.urjaadmin.ui.matches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.filled.Send as SendMirrored
import androidx.compose.runtime.staticCompositionLocalOf
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementRepository
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementStore
import com.khetantechnologies.urjaadmin.announcements.canAnnounce
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.ConfirmedUpdate
import com.khetantechnologies.urjaadmin.matches.FinalResultDraft
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.matches.MatchAction
import com.khetantechnologies.urjaadmin.matches.MatchUpdateState
import com.khetantechnologies.urjaadmin.matches.MatchUpdateStore
import com.khetantechnologies.urjaadmin.matches.withConfirmed
import com.khetantechnologies.urjaadmin.matches.ScoreBlockReason
import com.khetantechnologies.urjaadmin.matches.canUpdateMatches
import com.khetantechnologies.urjaadmin.matches.kickoffTimeLabel
import com.khetantechnologies.urjaadmin.matches.scoreFieldBlock
import com.khetantechnologies.urjaadmin.matches.validateScoreUpdate
import com.khetantechnologies.urjaadmin.matches.validateStart
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StatusChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Match actions for one fixture (ticket #7, specification §6.3 and §6.10). Shown in a bottom sheet
 * on phones and narrow windows and in a side pane on wide Desktop windows.
 *
 * [match] is the fixture with any confirmed update already applied ([withConfirmed]). Every
 * enabled/disabled decision comes from the shared rules, the same ones [onStart] and
 * [onPublishScore] enforce. Success is shown only from [state.lastConfirmed].
 */
@Composable
fun MatchPanel(
    match: AdminMatch,
    role: AdminRole?,
    state: MatchUpdateState,
    onStart: () -> Unit,
    onPublishScore: (scoreA: String, scoreB: String) -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onFinalise: (FinalResultDraft) -> Unit = {},
    /** Opens the announcement flow (#9); `null` hides the action. */
    onAnnounce: (() -> Unit)? = null,
) {
    val spacing = UrjaTheme.spacing
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        PanelHeader(match, onClose)
        CurrentScore(match)
        ConfirmationLine(state)
        state.error?.let { error ->
            val message = buildString {
                append(LocalizationRegistry.t(error.messageKey))
                val server = state.serverMessage
                if (error.showsServerMessage && !server.isNullOrBlank()) {
                    append("\n")
                    append(LocalizationRegistry.t(Strings.match_error_server_said, server))
                }
            }
            ErrorBanner(message)
        }
        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
        when {
            !role.canUpdateMatches() -> Muted(LocalizationRegistry.t(Strings.match_block_not_allowed))
            match.status == MatchStatus.UPCOMING -> StartSection(match, role, state, onStart)
            match.status == MatchStatus.LIVE -> {
                var finalising by rememberSaveable(match.id) { mutableStateOf(false) }
                if (finalising) {
                    FinalResultSection(match, role, state, onFinalise, onCancel = { finalising = false }, onEdit = onEdit)
                } else {
                    ScoreSection(match, role, state, onPublishScore, onEdit)
                    HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
                    Muted(LocalizationRegistry.t(Strings.final_open_hint))
                    UrjaButton(
                        text = LocalizationRegistry.t(Strings.final_open),
                        onClick = {
                            onEdit()
                            finalising = true
                        },
                        variant = UrjaButtonVariant.SECONDARY,
                        icon = Icons.Default.Star,
                        enabled = !state.isSending,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            else -> {
                // A completed match offers no edit action (#8).
                CompletedResult(match)
                Muted(LocalizationRegistry.t(Strings.match_completed_readonly))
            }
        }
        if (onAnnounce != null && canAnnounce(match, role)) {
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            Muted(LocalizationRegistry.t(Strings.announce_hint))
            UrjaButton(
                text = LocalizationRegistry.t(Strings.announce_open),
                onClick = onAnnounce,
                variant = UrjaButtonVariant.SECONDARY,
                icon = Icons.AutoMirrored.Filled.SendMirrored,
                enabled = !state.isSending,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PanelHeader(match: AdminMatch, onClose: () -> Unit) {
    val colors = UrjaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
        StatusChip(match.status)
        Text(
            listOf(match.sport, match.stage).filter { it.isNotBlank() }.joinToString(" · "),
            style = UrjaTheme.type.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose, modifier = Modifier.size(UrjaTheme.sizes.touchTarget)) {
            Icon(
                Icons.Default.Close,
                contentDescription = LocalizationRegistry.t(Strings.match_panel_close),
                tint = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun CurrentScore(match: AdminMatch) {
    val colors = UrjaTheme.colors
    val showScores = match.status != MatchStatus.UPCOMING
    Column(
        verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            LocalizationRegistry.t(Strings.match_current_score),
            style = UrjaTheme.type.caption,
            color = colors.textMuted,
            modifier = Modifier.semantics { heading() },
        )
        ScoreLine(match.teamA.ifBlank { match.teamAShort }, match.scoreA.takeIf { showScores })
        ScoreLine(match.teamB.ifBlank { match.teamBShort }, match.scoreB.takeIf { showScores })
        if (!showScores) Muted(LocalizationRegistry.t(Strings.match_no_score_yet))
        Text(kickoffTimeLabel(match), style = UrjaTheme.type.mono, color = colors.textMuted)
    }
}

@Composable
private fun ScoreLine(team: String, score: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
        Text(
            team,
            style = UrjaTheme.type.subtitle,
            color = UrjaTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (score != null) Text(score, style = UrjaTheme.type.score, color = UrjaTheme.colors.textPrimary)
    }
}

/**
 * The last update the server confirmed, with when this device received the confirmation. After a
 * later failure it stays, reworded as stale, so the last good values are never lost (§6.10).
 */
@Composable
private fun ConfirmationLine(state: MatchUpdateState) {
    val confirmed = state.lastConfirmed ?: return
    val time = IstTime.formatTime(confirmed.confirmedAtMillis)
    if (state.isStale) {
        NoticeBanner(staleText(confirmed, time))
        return
    }
    val colors = UrjaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.successInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
        Text(
            when (confirmed.action) {
                MatchAction.START -> LocalizationRegistry.t(Strings.match_started_at, time)
                MatchAction.SCORE -> LocalizationRegistry.t(Strings.match_score_confirmed, confirmed.scoreA, confirmed.scoreB, time)
                MatchAction.FINALISE -> LocalizationRegistry.t(Strings.final_confirmed, time)
            },
            style = UrjaTheme.type.label,
            color = colors.successInk,
        )
    }
}

private fun staleText(confirmed: ConfirmedUpdate, time: String): String = when (confirmed.action) {
    MatchAction.START -> LocalizationRegistry.t(Strings.match_started_at, time)
    MatchAction.SCORE -> LocalizationRegistry.t(Strings.match_score_stale, confirmed.scoreA, confirmed.scoreB, time)
    MatchAction.FINALISE -> LocalizationRegistry.t(Strings.final_confirmed, time)
}

@Composable
private fun StartSection(match: AdminMatch, role: AdminRole?, state: MatchUpdateState, onStart: () -> Unit) {
    var confirming by rememberSaveable(match.id) { mutableStateOf(false) }
    val sending = state.sending == MatchAction.START
    val blocked = validateStart(match, role)
    Muted(LocalizationRegistry.t(Strings.match_start_hint))
    UrjaButton(
        text = LocalizationRegistry.t(Strings.match_start),
        onClick = { confirming = true },
        icon = Icons.Default.PlayArrow,
        enabled = blocked == null && !state.isSending,
        loading = sending,
        modifier = Modifier.fillMaxWidth(),
    )
    blocked?.let { Muted(LocalizationRegistry.t(it.messageKey)) }
    // The dialog stays locked while the request is in flight and closes once the server answers;
    // the outcome (confirmed or refused) is then shown in the panel.
    var wasSending by remember { mutableStateOf(false) }
    LaunchedEffect(sending) {
        if (wasSending && !sending) confirming = false
        wasSending = sending
    }
    if (confirming) {
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.match_start_confirm_title, matchTitle(match)),
            body = LocalizationRegistry.t(Strings.match_start_confirm_body),
            confirmLabel = LocalizationRegistry.t(Strings.match_start),
            onConfirm = onStart,
            onDismiss = { confirming = false },
            destructive = false,
            confirming = sending,
        )
    }
}

@Composable
private fun ScoreSection(
    match: AdminMatch,
    role: AdminRole?,
    state: MatchUpdateState,
    onPublishScore: (String, String) -> Unit,
    onEdit: () -> Unit,
) {
    var scoreA by rememberSaveable(match.id) { mutableStateOf(match.scoreA) }
    var scoreB by rememberSaveable(match.id) { mutableStateOf(match.scoreB) }
    var touched by rememberSaveable(match.id) { mutableStateOf(false) }
    val blocked = remember(match, role, scoreA, scoreB) { validateScoreUpdate(match, role, scoreA, scoreB) }
    val canSubmit = blocked.isEmpty() && !state.isSending
    val submit = {
        touched = true
        if (canSubmit) onPublishScore(scoreA, scoreB)
    }
    val helper = LocalizationRegistry.t(Strings.match_score_helper)

    Text(
        LocalizationRegistry.t(Strings.match_score_title),
        style = UrjaTheme.type.title,
        color = UrjaTheme.colors.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
    NoticeBanner(LocalizationRegistry.t(Strings.match_push_warning))
    UrjaTextField(
        value = scoreA,
        onValueChange = {
            scoreA = it
            touched = true
            onEdit()
        },
        label = LocalizationRegistry.t(Strings.match_score_label, match.teamAShort.ifBlank { match.teamA }),
        helper = helper,
        error = fieldError(scoreA, teamA = true, touched),
        enabled = !state.isSending,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    UrjaTextField(
        value = scoreB,
        onValueChange = {
            scoreB = it
            touched = true
            onEdit()
        },
        label = LocalizationRegistry.t(Strings.match_score_label, match.teamBShort.ifBlank { match.teamB }),
        helper = helper,
        error = fieldError(scoreB, teamA = false, touched),
        enabled = !state.isSending,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { submit() }, onDone = { submit() }),
        modifier = Modifier.fillMaxWidth(),
    )
    UrjaButton(
        text = LocalizationRegistry.t(Strings.match_score_submit),
        onClick = submit,
        icon = Icons.Default.Send,
        enabled = canSubmit,
        loading = state.sending == MatchAction.SCORE,
        modifier = Modifier.fillMaxWidth(),
    )
    blocked.firstOrNull { it == ScoreBlockReason.NOT_ALLOWED || it == ScoreBlockReason.MATCH_NOT_LIVE }
        ?.let { Muted(LocalizationRegistry.t(it.messageKey)) }
}

/** The shared rule's message for one field, once the user has edited or tried to submit. */
private fun fieldError(value: String, teamA: Boolean, touched: Boolean): String? =
    if (!touched) null else scoreFieldBlock(value, teamA)?.let { LocalizationRegistry.t(it.messageKey) }

@Composable
internal fun Muted(text: String) {
    Text(text, style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
}

internal fun matchTitle(match: AdminMatch): String {
    val a = match.teamAShort.ifBlank { match.teamA }
    val b = match.teamBShort.ifBlank { match.teamB }
    return "$a ${LocalizationRegistry.t(Strings.fixtures_versus)} $b"
}

/**
 * Connects [MatchPanel] to [updates]. Requests are launched in [scope], the fixture screen's
 * scope, so closing the panel does not cancel a request the server may already be applying.
 */
@Composable
internal fun MatchPanelHost(
    match: AdminMatch,
    session: UserSession,
    updates: MatchUpdateStore,
    fixturesUpdatedMillis: Long?,
    onClose: () -> Unit,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val state by updates.state.collectAsState()
    val current = withConfirmed(match, state.lastConfirmed, fixturesUpdatedMillis)
    val announcementRepository = LocalMatchAnnouncements.current
    val platform = LocalAdminPlatform.current
    val announcements = remember(match.id, announcementRepository) {
        announcementRepository?.let { MatchAnnouncementStore(it, platform) }
    }
    var announcing by remember(match.id) { mutableStateOf(false) }
    if (announcing && announcements != null) {
        val announcementState by announcements.state.collectAsState()
        AnnouncementDialog(
            match = current,
            state = announcementState,
            onSend = { scope.launch { announcements.send() } },
            onRetryPreview = { scope.launch { announcements.loadPreview(current) } },
            onClose = {
                announcing = false
                announcements.reset()
            },
        )
    }
    MatchPanel(
        match = current,
        role = session.role,
        state = state,
        onStart = { scope.launch { updates.startMatch(current, session.role) } },
        onPublishScore = { a, b -> scope.launch { updates.publishScore(current, session.role, a, b) } },
        onEdit = { if (state.error != null) updates.dismissError() },
        onFinalise = { draft -> scope.launch { updates.finaliseMatch(current, session.role, draft) } },
        onAnnounce = announcements?.let { store ->
            {
                announcing = true
                scope.launch { store.loadPreview(current) }
            }
        },
        // Stays open while a request is in flight, so its outcome is always seen.
        onClose = { if (!state.isSending) onClose() },
        modifier = modifier,
    )
}

/**
 * The panel as a bottom sheet for phones and narrow windows. While a request is in flight the
 * sheet cannot be swiped away, so its outcome is always seen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MatchSheet(
    match: AdminMatch,
    session: UserSession,
    updates: MatchUpdateStore,
    fixturesUpdatedMillis: Long?,
    scope: CoroutineScope,
    onClose: () -> Unit,
) {
    val sending by rememberUpdatedState(updates.state.collectAsState().value.isSending)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !sending },
    )
    ModalBottomSheet(
        onDismissRequest = { if (!sending) onClose() },
        sheetState = sheetState,
        containerColor = UrjaTheme.colors.surface,
        scrimColor = UrjaTheme.colors.scrim,
    ) {
        MatchPanelHost(
            match = match,
            session = session,
            updates = updates,
            fixturesUpdatedMillis = fixturesUpdatedMillis,
            onClose = { if (!sending) onClose() },
            modifier = Modifier.fillMaxWidth().imePadding(),
            scope = scope,
        )
    }
}

/** The announcement callables (#9); `null` hides the action (tests, previews). */
val LocalMatchAnnouncements = staticCompositionLocalOf<MatchAnnouncementRepository?> { null }

/** "android", "ios" or "desktop", sent with audited callables. */
val LocalAdminPlatform = staticCompositionLocalOf { "android" }
