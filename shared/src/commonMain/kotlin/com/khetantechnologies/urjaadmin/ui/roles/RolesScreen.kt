package com.khetantechnologies.urjaadmin.ui.roles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.roles.AdminUser
import com.khetantechnologies.urjaadmin.roles.AuditDateRange
import com.khetantechnologies.urjaadmin.roles.AuditEntry
import com.khetantechnologies.urjaadmin.roles.AuditFilter
import com.khetantechnologies.urjaadmin.roles.ConfirmedRoleChange
import com.khetantechnologies.urjaadmin.roles.RoleChangeBlockReason
import com.khetantechnologies.urjaadmin.roles.RoleChangeOutcome
import com.khetantechnologies.urjaadmin.roles.RolesState
import com.khetantechnologies.urjaadmin.roles.RolesStore
import com.khetantechnologies.urjaadmin.roles.auditActions
import com.khetantechnologies.urjaadmin.roles.changes
import com.khetantechnologies.urjaadmin.roles.emailBlock
import com.khetantechnologies.urjaadmin.roles.grantableRoles
import com.khetantechnologies.urjaadmin.roles.filterAudit
import com.khetantechnologies.urjaadmin.roles.normaliseEmail
import com.khetantechnologies.urjaadmin.roles.validateRoleChange
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StaleBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaFilterChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Roles section (ticket #18, specification §4.2, §4.3, §5.20), owner only: admin accounts with a
 * grant/change/revoke form, and the audit log with person, action and date filters.
 *
 * Every change goes through `setAdminRole` and is shown as saved only after the server confirms.
 * The screen says that a change applies when the person's sign-in next refreshes.
 */
@Composable
fun RolesScreen(store: RolesStore, session: UserSession, desktop: Boolean) {
    val state by store.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(RolesTab.ADMINS) }

    if (session.role != AdminRole.OWNER) {
        EmptyState(
            message = LocalizationRegistry.t(Strings.roles_owner_only),
            icon = Icons.Default.Lock,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    LaunchedEffect(store) {
        if (!store.state.value.usersLoaded) store.refreshUsers()
    }
    LaunchedEffect(store, tab) {
        if (tab == RolesTab.AUDIT && !store.state.value.auditLoaded) store.refreshAudit()
    }

    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(
            selectedTabIndex = tab.ordinal,
            containerColor = UrjaTheme.colors.surface,
            contentColor = UrjaTheme.colors.primary,
        ) {
            RolesTab.entries.forEach { entry ->
                Tab(
                    selected = tab == entry,
                    onClick = { tab = entry },
                    text = { Text(LocalizationRegistry.t(entry.titleKey), style = UrjaTheme.type.label) },
                    selectedContentColor = UrjaTheme.colors.primary,
                    unselectedContentColor = UrjaTheme.colors.textSecondary,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                RolesTab.ADMINS -> AdminsTab(store, state, session)
                RolesTab.AUDIT -> AuditTab(store, state)
            }
        }
    }
}

private enum class RolesTab(val titleKey: String) {
    ADMINS(Strings.roles_tab_admins),
    AUDIT(Strings.roles_tab_audit),
}

@Composable
private fun gutter() = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) UrjaTheme.spacing.md else UrjaTheme.spacing.xl

/** A centred column no wider than a form, so Desktop windows don't stretch the content. */
@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth()) { content() }
    }
}

// ---- Admins -------------------------------------------------------------------------------

@Composable
private fun AdminsTab(store: RolesStore, state: RolesState, session: UserSession) {
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    var email by rememberSaveable { mutableStateOf("") }
    var roleName by rememberSaveable { mutableStateOf(grantableRoles.first { it != AdminRole.OWNER }.name) }
    var reason by rememberSaveable { mutableStateOf("") }
    var touched by rememberSaveable { mutableStateOf(false) }
    var confirmGrant by rememberSaveable { mutableStateOf(false) }
    var revokeEmail by rememberSaveable { mutableStateOf<String?>(null) }
    // True from Confirm until the dialog closes, including the reload after a confirmed change.
    var submitting by remember { mutableStateOf(false) }
    val busy = state.isSending || submitting
    val role = AdminRole.valueOf(roleName)
    val blocked = validateRoleChange(session.role, session.email, email, role, reason)
    // Dialogs stay open and locked while the request is in flight, and close once the server has
    // answered (confirmed or refused) and the lists have reloaded; the outcome is then shown above
    // the form. The form's reason belongs to the grant: a revoke from the list sends none, so it
    // can't be recorded in the audit log against the wrong change.
    val send: (String, AdminRole?, String) -> Unit = { target, newRole, changeReason ->
        if (!submitting) {
            submitting = true
            scope.launch {
                try {
                    val outcome = store.setRole(session.role, session.email, target, newRole, changeReason)
                    if (outcome is RoleChangeOutcome.Confirmed) reason = ""
                } finally {
                    submitting = false
                    confirmGrant = false
                    revokeEmail = null
                }
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = gutter(), vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item {
            Centered {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    NoticeBanner(LocalizationRegistry.t(Strings.roles_refresh_note))
                    ChangeOutcome(state)
                    GrantForm(
                        email = email,
                        onEmail = {
                            email = it
                            touched = true
                            if (state.changeError != null) store.dismissChangeError()
                        },
                        role = role,
                        onRole = { roleName = it.name },
                        reason = reason,
                        onReason = { reason = it },
                        touched = touched,
                        blocked = blocked,
                        sending = busy,
                        onSubmit = {
                            touched = true
                            if (blocked.isEmpty() && !busy) confirmGrant = true
                        },
                    )
                }
            }
        }
        item {
            Centered {
                ListHeader(
                    title = LocalizationRegistry.t(Strings.roles_list_title),
                    updatedMillis = state.usersUpdatedMillis,
                    refreshing = state.loadingUsers,
                    onRefresh = { scope.launch { store.refreshUsers() } },
                )
            }
        }
        item {
            Centered {
                LoadStatus(
                    loaded = state.usersLoaded,
                    loading = state.loadingUsers,
                    stale = state.usersStale,
                    error = state.usersError,
                    updatedMillis = state.usersUpdatedMillis,
                    empty = state.users.isEmpty(),
                    emptyMessage = LocalizationRegistry.t(Strings.roles_list_empty),
                    onRetry = { scope.launch { store.refreshUsers() } },
                )
            }
        }
        items(state.users, key = { it.uid }) { user ->
            Centered {
                AdminUserCard(
                    user = user,
                    isYou = session.email?.let { normaliseEmail(it) == normaliseEmail(user.email) } == true,
                    sending = state.sendingFor == normaliseEmail(user.email),
                    actionsEnabled = !busy,
                    onChange = {
                        email = user.email
                        user.role?.let { roleName = it.name }
                        touched = true
                    },
                    onRevoke = { revokeEmail = user.email },
                )
            }
        }
    }

    if (confirmGrant) {
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.roles_confirm_grant_title, normaliseEmail(email), roleLabel(role)),
            body = LocalizationRegistry.t(Strings.roles_confirm_grant_body),
            confirmLabel = LocalizationRegistry.t(Strings.roles_grant_submit),
            onConfirm = { send(email, role, reason) },
            onDismiss = { confirmGrant = false },
            destructive = false,
            confirming = busy,
        )
    }
    revokeEmail?.let { target ->
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.roles_confirm_revoke_title, target),
            body = LocalizationRegistry.t(Strings.roles_confirm_revoke_body),
            confirmLabel = LocalizationRegistry.t(Strings.roles_revoke),
            onConfirm = { send(target, null, "") },
            onDismiss = { revokeEmail = null },
            destructive = true,
            confirming = busy,
        )
    }
}

/** The last confirmed change, or why the last attempt failed. Announced politely to screen readers. */
@Composable
private fun ChangeOutcome(state: RolesState) {
    val error = state.changeError
    if (error != null) {
        ErrorBanner(errorText(error, state.changeServerMessage))
        return
    }
    val confirmed = state.lastConfirmed ?: return
    val colors = UrjaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.successInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
        Text(confirmedText(confirmed), style = UrjaTheme.type.label, color = colors.successInk)
    }
}

private fun confirmedText(change: ConfirmedRoleChange): String {
    val time = IstTime.formatTime(change.confirmedAtMillis)
    return when {
        !change.changed -> LocalizationRegistry.t(Strings.roles_confirmed_unchanged, change.email, time)
        change.role == null -> LocalizationRegistry.t(Strings.roles_confirmed_revoked, change.email, time)
        else -> LocalizationRegistry.t(Strings.roles_confirmed_granted, change.email, roleLabel(change.role), time)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrantForm(
    email: String,
    onEmail: (String) -> Unit,
    role: AdminRole,
    onRole: (AdminRole) -> Unit,
    reason: String,
    onReason: (String) -> Unit,
    touched: Boolean,
    blocked: List<RoleChangeBlockReason>,
    sending: Boolean,
    onSubmit: () -> Unit,
) {
    val spacing = UrjaTheme.spacing
    UrjaCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(
                LocalizationRegistry.t(Strings.roles_grant_title),
                style = UrjaTheme.type.title,
                color = UrjaTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            UrjaTextField(
                value = email,
                onValueChange = onEmail,
                label = LocalizationRegistry.t(Strings.roles_email_label),
                helper = LocalizationRegistry.t(Strings.roles_email_helper),
                error = if (touched) emailBlock(email)?.let { LocalizationRegistry.t(it.messageKey) } else null,
                enabled = !sending,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(LocalizationRegistry.t(Strings.roles_role_label), style = UrjaTheme.type.label, color = UrjaTheme.colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                grantableRoles.forEach { option ->
                    UrjaFilterChip(
                        label = roleLabel(option),
                        selected = option == role,
                        onClick = { onRole(option) },
                        enabled = !sending,
                    )
                }
            }
            UrjaTextField(
                value = reason,
                onValueChange = onReason,
                label = LocalizationRegistry.t(Strings.roles_reason_label),
                helper = LocalizationRegistry.t(Strings.roles_reason_helper),
                error = blocked.firstOrNull { it == RoleChangeBlockReason.REASON_TOO_LONG }?.let { LocalizationRegistry.t(it.messageKey) },
                enabled = !sending,
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
            blocked.firstOrNull { it == RoleChangeBlockReason.SELF_DEMOTION || it == RoleChangeBlockReason.NOT_OWNER }
                ?.let { Muted(LocalizationRegistry.t(it.messageKey)) }
            UrjaButton(
                text = LocalizationRegistry.t(Strings.roles_grant_submit),
                onClick = onSubmit,
                enabled = blocked.isEmpty() && !sending,
                loading = sending,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AdminUserCard(
    user: AdminUser,
    isYou: Boolean,
    sending: Boolean,
    actionsEnabled: Boolean,
    onChange: () -> Unit,
    onRevoke: () -> Unit,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    UrjaCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    user.email.ifBlank { user.uid },
                    style = UrjaTheme.type.subtitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isYou) Tag(LocalizationRegistry.t(Strings.roles_you), colors.primaryContainer, colors.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                if (user.active) {
                    Tag(roleLabel(user.role), colors.primaryContainer, colors.primary)
                    Tag(LocalizationRegistry.t(Strings.roles_active), colors.successContainer, colors.successInk)
                } else {
                    Tag(LocalizationRegistry.t(Strings.roles_revoked), colors.completedContainer, colors.completedInk)
                }
            }
            val dateLine = if (user.active) {
                user.grantedAtMillis?.let { LocalizationRegistry.t(Strings.roles_granted_on, IstTime.formatDateTime(it)) }
            } else {
                user.revokedAtMillis?.let { LocalizationRegistry.t(Strings.roles_revoked_on, IstTime.formatDateTime(it)) }
            }
            dateLine?.let { Muted(it) }
            if (!isYou) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    UrjaButton(
                        text = LocalizationRegistry.t(Strings.roles_change),
                        onClick = onChange,
                        variant = UrjaButtonVariant.SECONDARY,
                        enabled = actionsEnabled,
                    )
                    if (user.active) {
                        UrjaButton(
                            text = LocalizationRegistry.t(Strings.roles_revoke),
                            onClick = onRevoke,
                            variant = UrjaButtonVariant.DANGER,
                            enabled = actionsEnabled,
                            loading = sending,
                        )
                    }
                }
            }
        }
    }
}

// ---- Audit log ----------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class, ExperimentalTime::class)
@Composable
private fun AuditTab(store: RolesStore, state: RolesState) {
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    var person by rememberSaveable { mutableStateOf("") }
    var action by rememberSaveable { mutableStateOf<String?>(null) }
    var rangeName by rememberSaveable { mutableStateOf(AuditDateRange.ALL.name) }
    val filter = AuditFilter(person, action, AuditDateRange.valueOf(rangeName))
    val actions = remember(state.audit) { auditActions(state.audit) }
    // Not remembered: "Today" must follow the clock past midnight, not the time the data loaded.
    val visible = filterAudit(state.audit, filter, Clock.System.now().toEpochMilliseconds())

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = gutter(), vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item {
            Centered {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    UrjaTextField(
                        value = person,
                        onValueChange = { person = it },
                        label = LocalizationRegistry.t(Strings.audit_filter_person),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FilterLabel(Strings.audit_filter_action)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        UrjaFilterChip(LocalizationRegistry.t(Strings.audit_action_all), action == null, { action = null })
                        actions.forEach { name -> UrjaFilterChip(name, action == name, { action = name }) }
                    }
                    FilterLabel(Strings.audit_filter_date)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        AuditDateRange.entries.forEach { range ->
                            UrjaFilterChip(LocalizationRegistry.t(range.labelKey), range.name == rangeName, { rangeName = range.name })
                        }
                    }
                    if (filter.isActive && state.auditLoaded) {
                        Muted(LocalizationRegistry.t(Strings.audit_filter_scope, state.audit.size))
                    }
                }
            }
        }
        item {
            Centered {
                ListHeader(
                    title = LocalizationRegistry.t(Strings.roles_tab_audit),
                    updatedMillis = state.auditUpdatedMillis,
                    refreshing = state.loadingAudit,
                    onRefresh = { scope.launch { store.refreshAudit() } },
                )
            }
        }
        item {
            Centered {
                LoadStatus(
                    loaded = state.auditLoaded,
                    loading = state.loadingAudit,
                    stale = state.auditStale,
                    error = state.auditError,
                    updatedMillis = state.auditUpdatedMillis,
                    empty = state.audit.isEmpty(),
                    emptyMessage = LocalizationRegistry.t(Strings.audit_empty),
                    onRetry = { scope.launch { store.refreshAudit() } },
                )
            }
        }
        if (state.audit.isNotEmpty() && visible.isEmpty()) {
            item {
                Centered {
                    EmptyState(
                        message = LocalizationRegistry.t(Strings.audit_no_results),
                        action = {
                            UrjaButton(
                                text = LocalizationRegistry.t(Strings.audit_clear_filters),
                                onClick = {
                                    person = ""
                                    action = null
                                    rangeName = AuditDateRange.ALL.name
                                },
                                variant = UrjaButtonVariant.SECONDARY,
                            )
                        },
                    )
                }
            }
        }
        items(visible, key = { it.id }) { entry -> Centered { AuditEntryCard(entry) } }
        if (state.auditLoaded && state.audit.isNotEmpty()) {
            item {
                Centered {
                    if (state.hasMoreAudit) {
                        UrjaButton(
                            text = LocalizationRegistry.t(Strings.audit_load_more),
                            onClick = { scope.launch { store.loadMoreAudit() } },
                            variant = UrjaButtonVariant.SECONDARY,
                            loading = state.loadingAudit,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Muted(LocalizationRegistry.t(Strings.audit_end))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuditEntryCard(entry: AuditEntry) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    UrjaCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            // Action left and time right on one line; the time wraps below at large font scales.
            FlowRow(horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(spacing.xxs), modifier = Modifier.fillMaxWidth()) {
                Text(entry.action, style = UrjaTheme.type.subtitle, color = colors.textPrimary)
                Text(IstTime.formatDateTime(entry.atMillis), style = UrjaTheme.type.mono, color = colors.textMuted)
            }
            Text(
                LocalizationRegistry.t(
                    Strings.audit_by,
                    entry.actorEmail ?: LocalizationRegistry.t(Strings.audit_unknown_actor),
                    roleLabel(entry.actorRole),
                    entry.platform,
                ),
                style = UrjaTheme.type.bodySmall,
                color = colors.textSecondary,
            )
            Text(LocalizationRegistry.t(Strings.audit_target, entry.target), style = UrjaTheme.type.mono, color = colors.textMuted)
            entry.reason?.let { Muted(LocalizationRegistry.t(Strings.audit_reason, it)) }
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = colors.divider)
            val changes = entry.changes()
            if (changes.isEmpty()) {
                Muted(LocalizationRegistry.t(Strings.audit_no_changes))
            } else {
                changes.forEach { change ->
                    Text(
                        LocalizationRegistry.t(Strings.audit_change, change.field, change.before, change.after),
                        style = UrjaTheme.type.mono,
                        color = colors.textPrimary,
                    )
                }
            }
        }
    }
}

// ---- Shared pieces ------------------------------------------------------------------------

@Composable
private fun ListHeader(title: String, updatedMillis: Long?, refreshing: Boolean, onRefresh: () -> Unit) {
    val colors = UrjaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = UrjaTheme.type.title, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
            updatedMillis?.let {
                Text(LocalizationRegistry.t(Strings.roles_last_updated, IstTime.formatTime(it)), style = UrjaTheme.type.caption, color = colors.textMuted)
            }
        }
        if (refreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(UrjaTheme.sizes.spinnerInline),
                strokeWidth = UrjaTheme.sizes.spinnerStroke,
                color = colors.primary,
            )
        } else {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, LocalizationRegistry.t(Strings.roles_refresh), tint = colors.textSecondary)
            }
        }
    }
}

/** Loading, first-load failure, stale-after-failure or empty, per §6.10. Nothing when there's a list. */
@Composable
private fun LoadStatus(
    loaded: Boolean,
    loading: Boolean,
    stale: Boolean,
    error: AdminCallError?,
    updatedMillis: Long?,
    empty: Boolean,
    emptyMessage: String,
    onRetry: () -> Unit,
) {
    when {
        !loaded && loading -> LoadingState(Modifier.fillMaxWidth().padding(UrjaTheme.spacing.xl))
        !loaded && error != null -> ErrorBanner(LocalizationRegistry.t(error.loadMessageKey), onRetry = onRetry)
        stale && updatedMillis != null && error != null -> Column(verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
            StaleBanner(IstTime.formatTime(updatedMillis), onRetry = if (loading) null else onRetry)
            if (error != AdminCallError.OFFLINE) ErrorBanner(LocalizationRegistry.t(error.loadMessageKey))
        }
        loaded && empty -> EmptyState(message = emptyMessage)
        else -> Unit
    }
}

@Composable
private fun Tag(text: String, container: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        style = UrjaTheme.type.caption,
        color = ink,
        modifier = Modifier
            .background(container, UrjaTheme.shapes.sm)
            .padding(horizontal = UrjaTheme.spacing.sm, vertical = UrjaTheme.spacing.xxs),
    )
}

@Composable
private fun FilterLabel(key: String) {
    Text(LocalizationRegistry.t(key), style = UrjaTheme.type.label, color = UrjaTheme.colors.textSecondary)
}

@Composable
private fun Muted(text: String) {
    Text(text, style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
}

private fun roleLabel(role: AdminRole?): String = LocalizationRegistry.t(role?.labelKey ?: Strings.role_none)

private fun errorText(error: AdminCallError, serverMessage: String?): String = buildString {
    append(LocalizationRegistry.t(error.messageKey))
    if (error.showsServerMessage && !serverMessage.isNullOrBlank()) {
        append("\n")
        append(LocalizationRegistry.t(Strings.call_error_server_said, serverMessage))
    }
}
