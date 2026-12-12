package com.khetantechnologies.urjaadmin.ui.matches

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import com.khetantechnologies.urjaadmin.scoring.ScoringButton
import com.khetantechnologies.urjaadmin.ui.components.StateLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.scoring.DefinitionsState
import com.khetantechnologies.urjaadmin.scoring.ScorerBoardState
import com.khetantechnologies.urjaadmin.scoring.ScorerBoardStore
import com.khetantechnologies.urjaadmin.scoring.Side
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StatusChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The scorer portal's scoreboard for one match (ticket #21), built from the sport's scoring
 * definition (#19). Each team has the sport's buttons; on Desktop each button's key scores for
 * team A and Shift+key for team B. Taps show at once as pending, and the server-confirmed score
 * and its time are shown apart from them. Requests run in [scope] (the fixture screen's), so
 * closing the panel never cancels an update the server may already be applying.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScoreboardPanel(
    match: AdminMatch,
    store: ScorerBoardStore,
    scope: CoroutineScope,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Pointer-and-keyboard device: shows key hints. Touch devices never do. */
    desktop: Boolean = false,
) {
    val state by store.state.collectAsState()
    val spacing = UrjaTheme.spacing
    val focus = remember { FocusRequester() }
    var confirmStart by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    // Saved so a rotation keeps the team being scored for; keyed by match so it resets for the next one.
    var phoneSide by rememberSaveable(match.id) { mutableStateOf(Side.A) }
    val definition = state.board.definition
    val tap: (Side, String) -> Unit = { side, id -> scope.launch { store.tap(side, id) } }
    // Never while a request is in flight; with scores waiting to send, ask first.
    val requestClose: () -> Unit = {
        when {
            state.sending -> Unit
            state.pending.isNotEmpty() -> confirmClose = true
            else -> onClose()
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(
        modifier
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || !state.canTap) return@onPreviewKeyEvent false
                // The physical key, not the typed character: Shift+6 types "^" on most keyboards,
                // but it must still mean the "6" button for the second team.
                val key = shortcutOf(event.key) ?: return@onPreviewKeyEvent false
                val button = definition.buttons.firstOrNull { it.shortcut == key } ?: return@onPreviewKeyEvent false
                tap(if (event.isShiftPressed) Side.B else Side.A, button.id)
                true
            }
            .verticalScroll(rememberScrollState())
            .padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            StatusChip(state.status)
            Text(
                listOf(match.sport, match.stage).filter { it.isNotBlank() }.joinToString(" · "),
                style = UrjaTheme.type.bodySmall,
                color = UrjaTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = requestClose) {
                Icon(Icons.Default.Close, LocalizationRegistry.t(Strings.match_panel_close), tint = UrjaTheme.colors.textSecondary)
            }
        }

        Confirmed(state)
        state.error?.let { error ->
            ErrorBanner(
                LocalizationRegistry.t(error.messageKey) +
                    (state.serverMessage?.takeIf { error.showsServerMessage }?.let { "\n" + LocalizationRegistry.t(Strings.match_error_server_said, it) } ?: ""),
                onRetry = { scope.launch { store.retry() } },
            )
        }

        when {
            state.status == MatchStatus.UPCOMING -> {
                Text(LocalizationRegistry.t(Strings.match_start_hint), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
                UrjaButton(
                    LocalizationRegistry.t(Strings.match_start),
                    { confirmStart = true },
                    loading = state.starting,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            state.status == MatchStatus.COMPLETED -> Text(LocalizationRegistry.t(Strings.match_completed_readonly), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
            else -> {
                NoticeBanner(LocalizationRegistry.t(Strings.match_push_warning))
                if (state.needsZeroConfirm) {
                    NoticeBanner(LocalizationRegistry.t(Strings.portal_unreadable_score, match.scoreA, match.scoreB))
                    UrjaButton(LocalizationRegistry.t(Strings.portal_start_from_zero), { store.startFromZero() }, variant = UrjaButtonVariant.SECONDARY)
                }
                val nameA = match.teamA.ifBlank { match.teamAShort }
                val nameB = match.teamB.ifBlank { match.teamBShort }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth >= UrjaTheme.sizes.scoreboardSideBySideMin) {
                        // Desktop board: both teams' pads side by side, with key hints.
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
                            TeamBoard(nameA, state.board.scoreA, Side.A, state, tap, desktop, Modifier.weight(1f))
                            TeamBoard(nameB, state.board.scoreB, Side.B, state, tap, desktop, Modifier.weight(1f))
                        }
                    } else {
                        PhoneBoard(nameA, nameB, phoneSide, { phoneSide = it }, state, tap)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    UrjaButton(
                        LocalizationRegistry.t(Strings.portal_undo),
                        { scope.launch { store.undo() } },
                        variant = UrjaButtonVariant.SECONDARY,
                        enabled = state.board.canUndo && state.canTap,
                    )
                    if (state.pending.isNotEmpty()) {
                        StateLine(
                            LocalizationRegistry.t(Strings.portal_pending, state.pending.size),
                            Icons.Default.Refresh,
                            UrjaTheme.colors.primary,
                        )
                    }
                }
                if (desktop) {
                    Text(LocalizationRegistry.t(Strings.portal_shortcuts_hint), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textMuted)
                }
            }
        }
    }

    if (confirmStart) {
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.match_start_confirm_title, "${match.teamAShort.ifBlank { match.teamA }} ${LocalizationRegistry.t(Strings.fixtures_versus)} ${match.teamBShort.ifBlank { match.teamB }}"),
            body = LocalizationRegistry.t(Strings.match_start_confirm_body),
            confirmLabel = LocalizationRegistry.t(Strings.match_start),
            onConfirm = {
                scope.launch {
                    try {
                        store.startMatch()
                    } finally {
                        confirmStart = false
                    }
                }
            },
            onDismiss = { confirmStart = false },
            destructive = false,
            confirming = state.starting,
        )
    }

    if (confirmClose) {
        val shown = state.confirmed
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.portal_close_unsent_title, state.pending.size),
            body = LocalizationRegistry.t(
                Strings.portal_close_unsent_body,
                shown?.scoreA ?: match.scoreA,
                shown?.scoreB ?: match.scoreB,
            ),
            confirmLabel = LocalizationRegistry.t(Strings.portal_close_anyway),
            onConfirm = {
                confirmClose = false
                onClose()
            },
            onDismiss = { confirmClose = false },
            destructive = true,
            confirming = false,
        )
    }
}

/** Letter and digit keys by physical key, as a button's one-character shortcut. */
private val SHORTCUT_KEYS: Map<Key, String> = buildMap {
    listOf(
        Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
        Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
    ).forEachIndexed { index, key -> put(key, ('a' + index).toString()) }
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        .forEachIndexed { index, key -> put(key, index.toString()) }
    listOf(
        Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4,
        Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9,
    ).forEachIndexed { index, key -> put(key, index.toString()) }
}

/** The shortcut a physical [key] stands for, whatever Shift does to the typed character. */
internal fun shortcutOf(key: Key): String? = SHORTCUT_KEYS[key]

/**
 * Shown instead of any score form while the sport's buttons are loading or failed to load (#21):
 * falling back to free-text scores here would hide the problem on match day.
 */
@Composable
internal fun ButtonsUnavailable(
    match: AdminMatch,
    state: DefinitionsState?,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = UrjaTheme.spacing
    Column(modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            StatusChip(match.status)
            Text(
                listOf(match.sport, match.stage).filter { it.isNotBlank() }.joinToString(" · "),
                style = UrjaTheme.type.bodySmall,
                color = UrjaTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, LocalizationRegistry.t(Strings.match_panel_close), tint = UrjaTheme.colors.textSecondary)
            }
        }
        if (state is DefinitionsState.Failed) {
            ErrorBanner(
                LocalizationRegistry.t(Strings.portal_buttons_failed, LocalizationRegistry.t(state.error.messageKey)),
                onRetry = onRetry,
            )
        } else {
            LoadingState(Modifier.fillMaxWidth())
            Text(LocalizationRegistry.t(Strings.portal_buttons_loading), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
        }
    }
}

/** [ButtonsUnavailable] as a bottom sheet on phones and narrow windows. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ButtonsUnavailableSheet(match: AdminMatch, state: DefinitionsState?, onRetry: () -> Unit, onClose: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = UrjaTheme.colors.surface,
        scrimColor = UrjaTheme.colors.scrim,
    ) {
        ButtonsUnavailable(match, state, onRetry, onClose, Modifier.fillMaxWidth())
    }
}

/** The last server-confirmed score and when it arrived, or that it's stale after a failure. */
@Composable
private fun Confirmed(state: ScorerBoardState) {
    val confirmed = state.confirmed ?: return
    val time = IstTime.formatTime(confirmed.atMillis)
    if (state.stale) {
        NoticeBanner(LocalizationRegistry.t(Strings.match_score_stale, confirmed.scoreA, confirmed.scoreB, time))
        return
    }
    StateLine(
        LocalizationRegistry.t(Strings.match_score_confirmed, confirmed.scoreA, confirmed.scoreB, time),
        Icons.Default.Check,
        UrjaTheme.colors.successInk,
    )
}

/** Presentation only: the cricket preset's wicket button gets the red "out" style and a full-width row. */
private const val OUT_BUTTON_ID = "wicket"

private enum class PadStyle { NORMAL, HOT, OUT }

/** A "hot" button adds 4 or more to the main counter (boundaries); everything else is normal. */
private fun ScorerBoardState.padStyle(button: ScoringButton): PadStyle {
    val main = board.definition.counters.firstOrNull { it.main }?.key
    return when {
        button.id == OUT_BUTTON_ID -> PadStyle.OUT
        button.effects.any { it.counter == main && it.delta >= HOT_DELTA } -> PadStyle.HOT
        else -> PadStyle.NORMAL
    }
}

private const val HOT_DELTA = 4

/** One score button: mono label, optional key hint underneath. Calls straight through to [onClick]. */
@Composable
private fun PadButton(label: String, hint: String?, style: PadStyle, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UrjaTheme.colors
    val container = when {
        !enabled -> colors.surfaceAlt
        style == PadStyle.HOT -> colors.primary
        style == PadStyle.OUT -> colors.dangerContainer
        else -> colors.surface
    }
    val ink = when {
        !enabled -> colors.textDisabled
        style == PadStyle.HOT -> colors.onPrimary
        style == PadStyle.OUT -> colors.dangerInk
        else -> colors.textPrimary
    }
    val line = when {
        style == PadStyle.OUT && enabled -> colors.danger
        style == PadStyle.HOT && enabled -> colors.primary
        else -> colors.divider
    }
    Column(
        modifier
            .heightIn(min = if (hint != null) UrjaTheme.sizes.padHeightTall else UrjaTheme.sizes.padHeight)
            .clip(UrjaTheme.shapes.md)
            .background(container)
            .border(UrjaTheme.sizes.border, line, UrjaTheme.shapes.md)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(horizontal = UrjaTheme.spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            style = if (label.length > 2) UrjaTheme.type.padLong else UrjaTheme.type.pad,
            color = ink,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (hint != null) Text(hint, style = UrjaTheme.type.padHint, color = ink.copy(alpha = 0.7f), maxLines = 1)
    }
}

/** The sport's buttons in [columns] columns; "out" buttons go last, full width, when [outFullWidth]. */
@Composable
private fun PadGrid(
    state: ScorerBoardState,
    side: Side,
    columns: Int,
    outFullWidth: Boolean,
    showHints: Boolean,
    tap: (Side, String) -> Unit,
) {
    val spacing = UrjaTheme.spacing
    val buttons = state.board.definition.buttons
    val (full, grid) = if (outFullWidth) buttons.partition { state.padStyle(it) == PadStyle.OUT } else emptyList<ScoringButton>() to buttons
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        grid.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                row.forEach { button ->
                    val hint = button.shortcut?.takeIf { showHints }?.let { if (side == Side.B) "⇧${it.uppercase()}" else it.uppercase() }
                    PadButton(button.label, hint, state.padStyle(button), state.canTap, { tap(side, button.id) }, Modifier.weight(1f))
                }
                // Keep the last row's cells the same width as the rest.
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        full.forEach { button ->
            PadButton(button.label, null, PadStyle.OUT, state.canTap, { tap(side, button.id) }, Modifier.fillMaxWidth())
        }
    }
}

/** Desktop: one team's score and its pad with key hints. */
@Composable
private fun TeamBoard(
    team: String,
    score: String,
    side: Side,
    state: ScorerBoardState,
    tap: (Side, String) -> Unit,
    showHints: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = UrjaTheme.spacing
    UrjaCard(modifier, era = UrjaTheme.colors.accentGold) {
        Text(
            team,
            style = UrjaTheme.type.title,
            color = UrjaTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Text(score, style = UrjaTheme.type.score, color = UrjaTheme.colors.textPrimary, maxLines = 1)
        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
        PadGrid(state, side, columns = 5, outFullWidth = false, showHints = showHints, tap = tap)
    }
}

/**
 * Phone: both scores at the top (tap a team to score for it), then one 3-column pad in thumb reach
 * with the boundary buttons highlighted and the out button full width.
 */
@Composable
private fun PhoneBoard(
    nameA: String,
    nameB: String,
    side: Side,
    onSide: (Side) -> Unit,
    state: ScorerBoardState,
    tap: (Side, String) -> Unit,
) {
    val spacing = UrjaTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        UrjaCard(Modifier.fillMaxWidth(), era = UrjaTheme.colors.accentGold) {
            TeamScoreRow(nameA, state.board.scoreA, side == Side.A) { onSide(Side.A) }
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            TeamScoreRow(nameB, state.board.scoreB, side == Side.B) { onSide(Side.B) }
        }
        PadGrid(state, side, columns = 3, outFullWidth = true, showHints = false, tap = tap)
    }
}

@Composable
private fun TeamScoreRow(name: String, score: String, selected: Boolean, onClick: () -> Unit) {
    val colors = UrjaTheme.colors
    val bar = UrjaTheme.sizes.eraStripeHeight
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = UrjaTheme.sizes.touchTarget)
            .background(if (selected) colors.surfaceAlt else Color.Transparent)
            .drawBehind {
                if (selected) drawRect(colors.primary, size = Size(bar.toPx(), size.height))
            }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = UrjaTheme.spacing.md, vertical = UrjaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.md),
    ) {
        Text(name, style = UrjaTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(score, style = UrjaTheme.type.scoreCompact, color = colors.textPrimary, maxLines = 1)
    }
}

/** The scoreboard as a bottom sheet on phones and narrow windows; it can't be swiped away mid-send. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ScoreboardSheet(match: AdminMatch, store: ScorerBoardStore, scope: CoroutineScope, onClose: () -> Unit, desktop: Boolean = false) {
    val boardState = store.state.collectAsState().value
    // Swiping away is blocked while a request is in flight or scores wait to send; the close
    // button asks first in that case.
    val busy = boardState.sending || boardState.pending.isNotEmpty()
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden || !busy },
    )
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = { if (!busy) onClose() },
        sheetState = sheetState,
        containerColor = UrjaTheme.colors.surface,
        scrimColor = UrjaTheme.colors.scrim,
    ) {
        ScoreboardPanel(match, store, scope, onClose, Modifier.fillMaxWidth(), desktop)
    }
}
