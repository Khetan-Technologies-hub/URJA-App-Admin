package com.khetantechnologies.urjaadmin.ui.content

import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.coordinators.AssignOutcome
import com.khetantechnologies.urjaadmin.coordinators.ConfirmedAssignment
import com.khetantechnologies.urjaadmin.coordinators.Coordinator
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsState
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsStore
import com.khetantechnologies.urjaadmin.coordinators.assignerOf
import com.khetantechnologies.urjaadmin.coordinators.coordinatorsOf
import com.khetantechnologies.urjaadmin.coordinators.matchesSearch
import com.khetantechnologies.urjaadmin.coordinators.validateAssignment
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.roles.normaliseEmail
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
 * Sports coordinators (ticket #40, owner only): each sport with its coordinators (email, pending,
 * assigned when and by whom), assign by email and Remove behind a confirmation. Every change goes
 * through `assignSportCoordinator` and shows only after the server confirms. Sport cards flow into
 * columns on wide windows.
 */
@Composable
fun CoordinatorsScreen(
    store: CoordinatorsStore,
    catalog: CatalogStore,
    session: UserSession,
    /** Admin UID → email, to name who assigned a coordinator; owners pass it from the roles list. */
    adminEmails: Map<String, String> = emptyMap(),
) {
    val state by store.state.collectAsState()
    val catalogState by catalog.state.collectAsState()
    val scope = rememberCoroutineScope()
    val owner = session.role == AdminRole.OWNER
    var query by rememberSaveable { mutableStateOf("") }
    // The sport whose "Add coordinator" field was opened, and the removal waiting for confirmation.
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var removingSport by rememberSaveable { mutableStateOf<String?>(null) }
    var removingEmail by rememberSaveable { mutableStateOf<String?>(null) }
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.lg

    val sports = catalogState.of(CatalogKind.SPORTS)
    val visible = sports.filter { matchesSearch(it.name, coordinatorsOf(state.coordinators, it.id), query) }
    if (!owner) {
        EmptyState(LocalizationRegistry.t(Strings.content_owner_only), modifier = Modifier.fillMaxSize())
        return
    }
    val send: (CatalogRecord, String, Boolean, () -> Unit) -> Unit = { sport, email, assigned, onConfirmed ->
        scope.launch {
            val outcome = try {
                store.setAssigned(session.role, sport.id, email, assigned)
            } finally {
                removingSport = null
                removingEmail = null
            }
            // Clear the typed email only once the server confirmed it; after a refusal it stays.
            if (assigned && outcome is AssignOutcome.Confirmed) onConfirmed()
        }
    }

    LaunchedEffect(store) { if (!store.state.value.loaded) store.refresh() }
    LaunchedEffect(catalog) { if (!catalog.state.value.loaded) catalog.refresh() }

    // Outside the grid, so a confirmed change or a refusal stays visible however far the list is scrolled.
    Column(Modifier.fillMaxSize()) {
    Box(Modifier.padding(horizontal = gutter).padding(top = spacing.sm)) { Outcome(state, sports) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(UrjaTheme.sizes.fixtureCardMinWidth),
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = gutter, vertical = spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(LocalizationRegistry.t(Strings.coordinators_body), style = UrjaTheme.type.body, color = UrjaTheme.colors.textSecondary)
                NoticeBanner(LocalizationRegistry.t(Strings.coordinators_refresh_note))
                val error = state.loadError
                when {
                    (!state.loaded && state.loading) || (!catalogState.loaded && catalogState.loading) -> LoadingState(Modifier.fillMaxWidth())
                    !state.loaded && error != null -> ErrorBanner(LocalizationRegistry.t(error.loadMessageKey), onRetry = { scope.launch { store.refresh() } })
                    state.stale && error != null -> StaleBanner(IstTime.formatTime(state.updatedMillis ?: 0), onRetry = { scope.launch { store.refresh() } })
                }
                if (catalogState.loaded && sports.isEmpty()) EmptyState(LocalizationRegistry.t(Strings.coordinators_no_sports))
                if (sports.isNotEmpty()) {
                    UrjaTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = LocalizationRegistry.t(Strings.coordinators_find),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (sports.isNotEmpty() && visible.isEmpty()) EmptyState(LocalizationRegistry.t(Strings.coordinators_find_none))
            }
        }
        items(visible, key = { it.id }) { sport ->
            SportCoordinators(
                sport = sport,
                coordinators = coordinatorsOf(state.coordinators, sport.id),
                sending = state.isSending,
                sendingHere = state.sending?.first == sport.id,
                openField = adding == sport.id,
                onOpenField = { adding = sport.id },
                onAdd = { email, onConfirmed ->
                    send(sport, email, true) {
                        onConfirmed()
                        adding = null
                    }
                },
                onRemove = { email ->
                    removingSport = sport.id
                    removingEmail = email
                },
                actorRole = session.role,
                selfUid = session.userId,
                adminEmails = adminEmails,
            )
        }
    }

    }

    val removeSport = sports.firstOrNull { it.id == removingSport }
    val removeEmail = removingEmail
    if (removeSport != null && removeEmail != null) {
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.coordinators_confirm_remove_title, removeEmail, removeSport.name),
            body = LocalizationRegistry.t(Strings.coordinators_confirm_remove_body, removeEmail, removeSport.name),
            confirmLabel = LocalizationRegistry.t(Strings.coordinators_remove),
            onConfirm = { send(removeSport, removeEmail, false) {} },
            onDismiss = {
                removingSport = null
                removingEmail = null
            },
            destructive = true,
            confirming = state.isSending,
        )
    }
}

@Composable
private fun SportCoordinators(
    sport: CatalogRecord,
    coordinators: List<Coordinator>,
    sending: Boolean,
    sendingHere: Boolean,
    openField: Boolean,
    onOpenField: () -> Unit,
    onAdd: (String, () -> Unit) -> Unit,
    onRemove: (String) -> Unit,
    actorRole: AdminRole?,
    selfUid: String,
    adminEmails: Map<String, String>,
) {
    val spacing = UrjaTheme.spacing
    var draft by rememberSaveable(sport.id) { mutableStateOf("") }
    UrjaCard(era = UrjaTheme.colors.accentGold) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(
                sport.name,
                style = UrjaTheme.type.subtitle,
                color = UrjaTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            coordinators.forEach { coordinator ->
                CoordinatorRow(coordinator, sport.name, selfUid, adminEmails, enabled = !sending, onRemove = { onRemove(coordinator.email) })
            }
            val fieldShown = coordinators.isNotEmpty() || openField || draft.isNotBlank()
            if (!fieldShown) {
                NoticeBanner(LocalizationRegistry.t(Strings.coordinators_none_notice, sport.name))
                UrjaButton(
                    LocalizationRegistry.t(Strings.coordinators_add_open),
                    onClick = onOpenField,
                    variant = UrjaButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                val blocked = validateAssignment(actorRole, draft)
                val already = coordinators.any { it.email == normaliseEmail(draft) }
                val canSend = blocked.isEmpty() && !already && !sending
                val submit = { if (canSend) onAdd(draft) { draft = "" } }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    UrjaTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = LocalizationRegistry.t(Strings.coordinators_add_label),
                        helper = LocalizationRegistry.t(Strings.coordinators_pending_hint),
                        error = blocked.firstOrNull { draft.isNotBlank() }?.let { LocalizationRegistry.t(it.messageKey) },
                        enabled = !sending,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.None,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.weight(1f),
                    )
                    UrjaButton(
                        LocalizationRegistry.t(Strings.coordinators_add),
                        onClick = submit,
                        enabled = canSend,
                        loading = sendingHere,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoordinatorRow(
    coordinator: Coordinator,
    sportName: String,
    selfUid: String,
    adminEmails: Map<String, String>,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
    val spacing = UrjaTheme.spacing
    val colors = UrjaTheme.colors
    val date = coordinator.assignedAtMillis?.let(IstTime::formatDateTime)
    val by = assignerOf(coordinator, selfUid, adminEmails, LocalizationRegistry.t(Strings.coordinators_by_you))
    val detail = when {
        coordinator.pending && date != null -> LocalizationRegistry.t(Strings.coordinators_pending_since, date)
        coordinator.pending -> LocalizationRegistry.t(Strings.coordinators_pending)
        date != null && by != null -> LocalizationRegistry.t(Strings.coordinators_assigned_by, date, by)
        date != null -> LocalizationRegistry.t(Strings.coordinators_assigned_on, date)
        else -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        val avatar = Modifier.size(UrjaTheme.sizes.chip).clearAndSetSemantics {}
        val stroke = UrjaTheme.sizes.border
        val dashOn = UrjaTheme.sizes.dashOn
        val dashOff = UrjaTheme.sizes.dashOff
        val line = colors.warningBorder
        Box(
            if (coordinator.pending) avatar.drawBehind {
                drawCircle(color = line, style = Stroke(width = stroke.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashOn.toPx(), dashOff.toPx()))))
            } else avatar.background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                coordinator.email.firstOrNull()?.uppercase().orEmpty(),
                style = UrjaTheme.type.label,
                color = if (coordinator.pending) colors.warningInk else colors.primaryInk,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(coordinator.email, style = UrjaTheme.type.body, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Text(it, style = UrjaTheme.type.caption, color = if (coordinator.pending) colors.warningInk else colors.textMuted)
            }
        }
        IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(UrjaTheme.sizes.touchTarget)) {
            Icon(
                Icons.Default.Close,
                contentDescription = LocalizationRegistry.t(Strings.coordinators_remove_for, coordinator.email, sportName),
                tint = colors.dangerInk,
                modifier = Modifier.size(UrjaTheme.sizes.icon),
            )
        }
    }
}

@Composable
private fun Outcome(state: CoordinatorsState, sports: List<CatalogRecord>) {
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
        !change.changed -> LocalizationRegistry.t(Strings.coordinators_saved_unchanged, change.email, time)
        !confirmed.assigned -> LocalizationRegistry.t(Strings.coordinators_saved_removed, change.email, sport, time)
        change.pending -> LocalizationRegistry.t(Strings.coordinators_saved_pending, change.email, sport, time)
        else -> LocalizationRegistry.t(Strings.coordinators_saved_assigned, change.email, sport, time)
    }
}
