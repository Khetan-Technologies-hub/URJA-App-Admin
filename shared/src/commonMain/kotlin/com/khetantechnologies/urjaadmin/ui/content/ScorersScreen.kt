package com.khetantechnologies.urjaadmin.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.roles.normaliseEmail
import com.khetantechnologies.urjaadmin.scorers.AssignOutcome
import com.khetantechnologies.urjaadmin.scorers.ConfirmedAssignment
import com.khetantechnologies.urjaadmin.scorers.assignerOf
import com.khetantechnologies.urjaadmin.scorers.Scorer
import com.khetantechnologies.urjaadmin.scorers.ScorersState
import com.khetantechnologies.urjaadmin.scorers.ScorersStore
import com.khetantechnologies.urjaadmin.scorers.scorersOf
import com.khetantechnologies.urjaadmin.scorers.validateAssignment
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StaleBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch

/**
 * Scorers per sport (ticket #20): each sport with its scorer emails, an add field and Remove (owner
 * only), plus pending emails that haven't signed in yet. Organisers see the list read-only. Every
 * change goes through `assignSportScorer` and shows only after the server confirms.
 */
@Composable
fun ScorersScreen(
    store: ScorersStore,
    catalog: CatalogStore,
    session: UserSession,
    /** Admin UID → email, to name who assigned a scorer; owners pass it from the roles list. */
    adminEmails: Map<String, String> = emptyMap(),
) {
    val state by store.state.collectAsState()
    val catalogState by catalog.state.collectAsState()
    val scope = rememberCoroutineScope()
    val owner = session.role == AdminRole.OWNER
    val drafts = remember { mutableStateMapOf<String, String>() }
    var removing by remember { mutableStateOf<Pair<CatalogRecord, String>?>(null) }
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.lg

    LaunchedEffect(store) { if (!store.state.value.loaded) store.refresh() }
    LaunchedEffect(catalog) { if (!catalog.state.value.loaded) catalog.refresh() }

    val sports = catalogState.of(CatalogKind.SPORTS)
    val send: (CatalogRecord, String, Boolean) -> Unit = { sport, email, assigned ->
        scope.launch {
            val outcome = try {
                store.setAssigned(session.role, sport.id, email, assigned)
            } finally {
                removing = null
            }
            // Clear the typed email only once the server confirmed it; after a refusal it stays.
            if (assigned && outcome is AssignOutcome.Confirmed) drafts[sport.id] = ""
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = gutter, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    NoticeBanner(LocalizationRegistry.t(if (owner) Strings.scorers_refresh_note else Strings.scorers_owner_only))
                    Outcome(state, sports)
                    val error = state.loadError
                    when {
                        (!state.loaded && state.loading) || (!catalogState.loaded && catalogState.loading) -> LoadingState(Modifier.fillMaxWidth())
                        !state.loaded && error != null -> ErrorBanner(LocalizationRegistry.t(error.loadMessageKey), onRetry = { scope.launch { store.refresh() } })
                        state.stale && error != null -> StaleBanner(IstTime.formatTime(state.updatedMillis ?: 0), onRetry = { scope.launch { store.refresh() } })
                    }
                    if (catalogState.loaded && sports.isEmpty()) EmptyState(LocalizationRegistry.t(Strings.scorers_no_sports))
                    Text(LocalizationRegistry.t(Strings.scorers_by_sport), style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                }
            }
            items(sports, key = { it.id }) { sport ->
                SportScorers(
                    sport = sport,
                    scorers = scorersOf(state.scorers, sport.id),
                    owner = owner,
                    draft = drafts[sport.id].orEmpty(),
                    onDraft = { drafts[sport.id] = it },
                    sending = state.isSending,
                    sendingHere = state.sending?.first == sport.id,
                    onAdd = { email -> send(sport, email, true) },
                    onRemove = { email -> removing = sport to email },
                    actorRole = session.role,
                    selfUid = session.userId,
                    adminEmails = adminEmails,
                )
            }
        }
    }

    removing?.let { (sport, email) ->
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.scorers_confirm_remove_title, email, sport.name),
            body = LocalizationRegistry.t(Strings.scorers_confirm_remove_body, email, sport.name),
            confirmLabel = LocalizationRegistry.t(Strings.scorers_remove),
            onConfirm = { send(sport, email, false) },
            onDismiss = { removing = null },
            destructive = true,
            confirming = state.isSending,
        )
    }
}

@Composable
private fun SportScorers(
    sport: CatalogRecord,
    scorers: List<Scorer>,
    owner: Boolean,
    draft: String,
    onDraft: (String) -> Unit,
    sending: Boolean,
    sendingHere: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    actorRole: AdminRole?,
    selfUid: String,
    adminEmails: Map<String, String>,
) {
    val spacing = UrjaTheme.spacing
    UrjaCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(sport.name, style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
            if (scorers.isEmpty()) Text(LocalizationRegistry.t(Strings.scorers_none), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
            scorers.forEach { scorer ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Column(Modifier.weight(1f)) {
                        Text(scorer.email, style = UrjaTheme.type.body, color = UrjaTheme.colors.textPrimary)
                        val date = scorer.assignedAtMillis?.let(IstTime::formatDateTime)
                        val by = assignerOf(scorer, selfUid, adminEmails, LocalizationRegistry.t(Strings.scorers_by_you))
                        val detail = when {
                            scorer.pending && date != null -> LocalizationRegistry.t(Strings.scorers_pending_since, date)
                            scorer.pending -> LocalizationRegistry.t(Strings.scorers_pending)
                            date != null && by != null -> LocalizationRegistry.t(Strings.scorers_assigned_by, date, by)
                            date != null -> LocalizationRegistry.t(Strings.scorers_assigned_on, date)
                            else -> null
                        }
                        detail?.let { Text(it, style = UrjaTheme.type.caption, color = if (scorer.pending) UrjaTheme.colors.warningInk else UrjaTheme.colors.textMuted) }
                    }
                    if (owner) {
                        UrjaButton(LocalizationRegistry.t(Strings.scorers_remove), { onRemove(scorer.email) }, variant = UrjaButtonVariant.TEXT, enabled = !sending)
                    }
                }
            }
            if (owner) {
                val blocked = validateAssignment(actorRole, draft)
                val already = scorers.any { it.email == normaliseEmail(draft) }
                val submit = { if (blocked.isEmpty() && !already && !sending) onAdd(draft) }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    UrjaTextField(
                        value = draft,
                        onValueChange = onDraft,
                        label = LocalizationRegistry.t(Strings.scorers_add_label),
                        helper = LocalizationRegistry.t(Strings.scorers_pending_hint),
                        error = blocked.firstOrNull { draft.isNotBlank() }?.let { LocalizationRegistry.t(it.messageKey) },
                        enabled = !sending,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.weight(1f),
                    )
                    UrjaButton(
                        LocalizationRegistry.t(Strings.scorers_add),
                        onClick = submit,
                        enabled = blocked.isEmpty() && !already && !sending,
                        loading = sendingHere,
                    )
                }
            }
        }
    }
}

@Composable
private fun Outcome(state: ScorersState, sports: List<CatalogRecord>) {
    val error = state.changeError
    if (error != null) {
        val server = state.changeServerMessage
        ErrorBanner(
            LocalizationRegistry.t(error.messageKey) +
                if (error.showsServerMessage && !server.isNullOrBlank()) "\n" + LocalizationRegistry.t(Strings.call_error_server_said, server) else "",
        )
        return
    }
    val confirmed = state.lastConfirmed ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = UrjaTheme.colors.successInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
        Text(outcomeText(confirmed, sports), style = UrjaTheme.type.label, color = UrjaTheme.colors.successInk)
    }
}

private fun outcomeText(confirmed: ConfirmedAssignment, sports: List<CatalogRecord>): String {
    val sport = sports.firstOrNull { it.id == confirmed.sportId }?.name ?: confirmed.sportId
    val time = IstTime.formatTime(confirmed.atMillis)
    val change = confirmed.change
    return when {
        !change.changed -> LocalizationRegistry.t(Strings.scorers_saved_unchanged, change.email, time)
        !confirmed.assigned -> LocalizationRegistry.t(Strings.scorers_saved_removed, change.email, sport, time)
        change.pending -> LocalizationRegistry.t(Strings.scorers_saved_pending, change.email, sport, time)
        else -> LocalizationRegistry.t(Strings.scorers_saved_assigned, change.email, sport, time)
    }
}
