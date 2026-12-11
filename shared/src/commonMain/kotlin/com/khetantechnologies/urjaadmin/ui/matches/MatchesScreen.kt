package com.khetantechnologies.urjaadmin.ui.matches

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.FixtureDay
import com.khetantechnologies.urjaadmin.matches.FixtureQuery
import com.khetantechnologies.urjaadmin.matches.FixturesState
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementStore
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.matches.MatchLoadError
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.matches.MatchUpdateStore
import com.khetantechnologies.urjaadmin.matches.fixtureSports
import com.khetantechnologies.urjaadmin.matches.groupFixtures
import com.khetantechnologies.urjaadmin.matches.kickoffTimeLabel
import com.khetantechnologies.urjaadmin.matches.visibleTo
import com.khetantechnologies.urjaadmin.scoring.DefinitionsState
import com.khetantechnologies.urjaadmin.scoring.ScorerBoardStore
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinitionsStore
import com.khetantechnologies.urjaadmin.scoring.scoringFor
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.StaleBanner
import com.khetantechnologies.urjaadmin.ui.components.StatusChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch

/**
 * The fixture list (ticket #6, specification §5.9 and §6.10): server fixtures grouped by day,
 * LIVE first, with search, a sport filter and refresh. A failed refresh keeps the last list on
 * screen under a stale banner. Touch devices also get pull-to-refresh; Desktop uses the button.
 */
@Composable
fun MatchesScreen(
    store: FixturesStore,
    session: UserSession,
    desktop: Boolean,
    updates: MatchUpdateRepository? = null,
    /** Score buttons per sport (#21); with them, a match of a set-up sport opens the scoreboard. */
    definitions: ScoringDefinitionsStore? = null,
    /** Match announcements (#9); `null` hides the action. */
    announcements: MatchAnnouncementStore? = null,
) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    val refresh: () -> Unit = { scope.launch { store.refresh() } }
    var search by rememberSaveable { mutableStateOf("") }
    var sport by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(store) {
        if (!store.state.value.hasLoaded) store.refresh()
    }

    val visible = remember(state.matches, session) { visibleTo(state.matches, session) }
    val sports = remember(visible) { fixtureSports(visible) }
    val selectedSport = sport?.takeIf { it in sports }
    val days = remember(visible, search, selectedSport) { groupFixtures(visible, FixtureQuery(search, selectedSport)) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = selectedId?.let { id -> visible.firstOrNull { it.id == id } }
    // One update store per opened match; requests run in this screen's scope, so closing the
    // panel never cancels an update the server may already be applying.
    val updateStore = remember(selected?.id, updates) {
        if (selected != null && updates != null) MatchUpdateStore(updates, onConfirmed = { store.refresh() }) else null
    }
    // Score buttons (#21). Opening a match retries a load that failed, so a network drop at the
    // ground doesn't leave the scorer without buttons for the rest of the session.
    LaunchedEffect(definitions, selected?.id) {
        if (definitions != null && definitions.state.value !is DefinitionsState.Loaded) definitions.load()
    }
    val definitionsState = definitions?.state?.collectAsState()?.value
    // The scorer portal for a match whose sport has score buttons; #7's panel only when the sport
    // has none. While the buttons are loading or failed to load, neither: never a silent fallback.
    val scoring = (definitionsState as? DefinitionsState.Loaded)?.let { loaded ->
        selected?.let { scoringFor(it, loaded.sports)?.definition }
    }
    val definitionsPending = definitions != null && definitionsState !is DefinitionsState.Loaded
    val boardStore = remember(selected?.id, scoring, updates) {
        if (selected != null && scoring != null && updates != null) {
            ScorerBoardStore(
                selected,
                scoring,
                updates,
                loadedAtMillis = state.lastUpdatedMillis,
                onConfirmed = { scope.launch { store.refresh() } },
            )
        } else {
            null
        }
    }
    val retryDefinitions: () -> Unit = { scope.launch { definitions?.load() } }
    val openMatch: ((String) -> Unit)? = if (updates != null) { id -> selectedId = id } else null
    val wide = UrjaTheme.widthClass == WindowWidthClass.EXPANDED

    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            FixturesToolbar(
                search = search,
                onSearch = { search = it },
                sports = sports,
                selectedSport = selectedSport,
                onSport = { sport = it },
                state = state,
                onRefresh = refresh,
            )
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            StaleNotice(state, onRefresh = refresh)
            val body: @Composable () -> Unit = {
                FixturesBody(
                    state = state,
                    days = days,
                    filtered = search.isNotBlank() || selectedSport != null,
                    onClearFilters = {
                        search = ""
                        sport = null
                    },
                    onRefresh = refresh,
                    onOpen = openMatch,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (desktop) body() else PullToRefresh(state.refreshing && state.hasLoaded, refresh, body)
            }
        }
        if (wide && selected != null && boardStore != null) {
            VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            ScoreboardPanel(
                match = selected,
                store = boardStore,
                scope = scope,
                onClose = { selectedId = null },
                modifier = Modifier.width(UrjaTheme.sizes.matchPanelWidth).fillMaxHeight().background(UrjaTheme.colors.surface),
            )
        } else if (wide && selected != null && updates != null && definitionsPending) {
            VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            ButtonsUnavailable(
                match = selected,
                state = definitionsState,
                onRetry = retryDefinitions,
                onClose = { selectedId = null },
                modifier = Modifier.width(UrjaTheme.sizes.matchPanelWidth).fillMaxHeight().background(UrjaTheme.colors.surface),
            )
        } else if (wide && selected != null && updateStore != null) {
            VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            MatchPanelHost(
                match = selected,
                session = session,
                updates = updateStore,
                fixturesUpdatedMillis = state.lastUpdatedMillis,
                onClose = { selectedId = null },
                scope = scope,
                announcements = announcements,
                modifier = Modifier.width(UrjaTheme.sizes.matchPanelWidth).fillMaxHeight().background(UrjaTheme.colors.surface),
            )
        }
    }
    if (!wide && selected != null && boardStore != null) {
        ScoreboardSheet(selected, boardStore, scope, onClose = { selectedId = null })
    } else if (!wide && selected != null && updates != null && definitionsPending) {
        ButtonsUnavailableSheet(selected, definitionsState, onRetry = retryDefinitions, onClose = { selectedId = null })
    } else if (!wide && selected != null && updateStore != null) {
        MatchSheet(selected, session, updateStore, state.lastUpdatedMillis, scope, announcements, onClose = { selectedId = null })
    }
}

/**
 * Pinned above the list, so it stays visible however far the list is scrolled: the list below is
 * the last server-confirmed copy. Offline needs no second message; other reasons need action.
 */
@Composable
private fun StaleNotice(state: FixturesState, onRefresh: () -> Unit) {
    val error = state.error
    val updated = state.lastUpdatedMillis
    if (!state.isStale || error == null || updated == null) return
    val spacing = UrjaTheme.spacing
    Column(
        Modifier.fillMaxWidth().padding(horizontal = gutter(), vertical = spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        StaleBanner(IstTime.formatTime(updated), onRetry = if (state.refreshing) null else onRefresh)
        if (error != MatchLoadError.OFFLINE) ErrorBanner(LocalizationRegistry.t(error.messageKey))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullToRefresh(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        content()
    }
}

@Composable
private fun FixturesToolbar(
    search: String,
    onSearch: (String) -> Unit,
    sports: List<String>,
    selectedSport: String?,
    onSport: (String?) -> Unit,
    state: FixturesState,
    onRefresh: () -> Unit,
) {
    val spacing = UrjaTheme.spacing
    val gutter = gutter()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            UrjaTextField(
                value = search,
                onValueChange = onSearch,
                label = LocalizationRegistry.t(Strings.fixtures_search_label),
                modifier = Modifier.weight(1f, fill = false).widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth(),
            )
            RefreshButton(state.refreshing, onRefresh)
        }
        LastUpdated(state)
        if (sports.size > 1) {
            SportChips(sports, selectedSport, onSport)
        }
    }
}

@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: () -> Unit) {
    val label = LocalizationRegistry.t(if (refreshing) Strings.fixtures_refreshing else Strings.fixtures_refresh)
    IconButton(
        onClick = onRefresh,
        enabled = !refreshing,
        modifier = Modifier.size(UrjaTheme.sizes.touchTarget).semantics { contentDescription = label },
    ) {
        if (refreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(UrjaTheme.sizes.spinnerInline),
                strokeWidth = UrjaTheme.sizes.spinnerStroke,
                color = UrjaTheme.colors.primary,
            )
        } else {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = UrjaTheme.colors.primary)
        }
    }
}

/** When the server last confirmed the list, kept apart from any match status (§6.10). */
@Composable
private fun LastUpdated(state: FixturesState) {
    val updated = state.lastUpdatedMillis ?: return
    Text(
        LocalizationRegistry.t(Strings.fixtures_last_updated, IstTime.formatTime(updated)),
        style = UrjaTheme.type.caption,
        color = UrjaTheme.colors.textMuted,
    )
}

@Composable
private fun SportChips(sports: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    val spacing = UrjaTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .semantics { contentDescription = LocalizationRegistry.t(Strings.fixtures_sport_filter) },
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        SportChip(LocalizationRegistry.t(Strings.fixtures_filter_all), selected == null) { onSelect(null) }
        sports.forEach { sport ->
            SportChip(sport, selected == sport) { onSelect(if (selected == sport) null else sport) }
        }
    }
}

@Composable
private fun SportChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = UrjaTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = UrjaTheme.type.label, maxLines = 1) },
        modifier = Modifier.heightIn(min = UrjaTheme.sizes.touchTarget),
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(UrjaTheme.sizes.iconSmall)) }
        } else {
            null
        },
        shape = UrjaTheme.shapes.md,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            labelColor = colors.textSecondary,
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.primary,
            selectedLeadingIconColor = colors.primary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outline,
            selectedBorderColor = colors.primary,
            borderWidth = UrjaTheme.sizes.border,
            selectedBorderWidth = UrjaTheme.sizes.border,
        ),
    )
}

@Composable
private fun FixturesBody(
    state: FixturesState,
    days: List<FixtureDay>,
    filtered: Boolean,
    onClearFilters: () -> Unit,
    onRefresh: () -> Unit,
    onOpen: ((String) -> Unit)? = null,
) {
    val spacing = UrjaTheme.spacing
    val gutter = gutter()
    val retry = LocalizationRegistry.t(Strings.action_retry)
    val error = state.error
    when {
        state.isInitialLoading -> Centered { LoadingState() }
        !state.hasLoaded && error != null -> Centered {
            EmptyState(
                message = LocalizationRegistry.t(error.messageKey),
                icon = Icons.Default.Warning,
                action = { UrjaButton(retry, onRefresh, icon = Icons.Default.Refresh) },
            )
        }
        !state.hasLoaded -> Centered { LoadingState() }
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(UrjaTheme.sizes.fixtureCardMinWidth),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = gutter, vertical = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            if (days.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    if (filtered) {
                        EmptyState(
                            message = LocalizationRegistry.t(Strings.fixtures_no_results),
                            icon = Icons.Default.Search,
                            action = {
                                UrjaButton(
                                    LocalizationRegistry.t(Strings.fixtures_clear_filters),
                                    onClearFilters,
                                    variant = UrjaButtonVariant.SECONDARY,
                                )
                            },
                        )
                    } else {
                        EmptyState(
                            message = LocalizationRegistry.t(Strings.fixtures_empty),
                            icon = Icons.Default.DateRange,
                        )
                    }
                }
            }
            days.forEach { day ->
                item(key = "day-${day.dayNumber}", span = { GridItemSpan(maxLineSpan) }) {
                    DayHeader(day)
                }
                items(day.matches, key = { it.id }) { match -> FixtureCard(match, onOpen?.let { open -> { open(match.id) } }) }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

/** Day title with its match count; the count wraps with the title at large font sizes. */
@Composable
private fun DayHeader(day: FixtureDay) {
    val count = day.matches.size
    val countText = if (count == 1) {
        LocalizationRegistry.t(Strings.fixtures_day_count_one)
    } else {
        LocalizationRegistry.t(Strings.fixtures_day_count, count)
    }
    val caption = UrjaTheme.type.caption
    Text(
        buildAnnotatedString {
            append(day.label)
            append("  ")
            withStyle(caption.toSpanStyle().copy(color = UrjaTheme.colors.textMuted)) {
                // Non-breaking spaces keep "3 matches" together when the heading wraps.
                append(countText.replace(' ', ' '))
            }
        },
        style = UrjaTheme.type.title,
        color = UrjaTheme.colors.textPrimary,
        modifier = Modifier.fillMaxWidth().padding(top = UrjaTheme.spacing.sm).semantics { heading() },
    )
}

@Composable
private fun FixtureCard(match: AdminMatch, onClick: (() -> Unit)? = null) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    val showScores = match.status != MatchStatus.UPCOMING
    UrjaCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            StatusChip(match.status)
            if (!match.published) {
                Text(
                    LocalizationRegistry.t(Strings.matches_draft),
                    style = UrjaTheme.type.caption,
                    color = colors.completedInk,
                    modifier = Modifier.background(colors.completedContainer, UrjaTheme.shapes.sm)
                        .padding(horizontal = spacing.sm, vertical = spacing.xxs),
                )
            }
            Text(
                listOf(match.sport, match.stage).filter { it.isNotBlank() }.joinToString(" · "),
                style = UrjaTheme.type.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = if (match.status == MatchStatus.LIVE) {
                Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            } else {
                Modifier
            },
        ) {
            TeamRow(match.teamA, match.teamAShort, match.scoreA.takeIf { showScores }, match.officialWinner == match.teamA)
            TeamRow(match.teamB, match.teamBShort, match.scoreB.takeIf { showScores }, match.officialWinner == match.teamB)
        }
        if (match.status == MatchStatus.LIVE && match.clockOrDetail.isNotBlank()) {
            Text(match.clockOrDetail, style = UrjaTheme.type.label, color = colors.live)
        }
        val winner = match.officialWinner
        if (match.status == MatchStatus.COMPLETED && !winner.isNullOrBlank()) {
            Text(
                LocalizationRegistry.t(Strings.fixtures_winner, winner),
                style = UrjaTheme.type.label,
                color = colors.successInk,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(kickoffTimeLabel(match), style = UrjaTheme.type.mono, color = colors.textMuted)
            if (match.venueName.isNotBlank()) {
                Text(
                    match.venueName,
                    style = UrjaTheme.type.bodySmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TeamRow(name: String, short: String, score: String?, winner: Boolean) {
    val colors = UrjaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
        Text(
            name.ifBlank { short },
            style = if (winner) UrjaTheme.type.subtitle else UrjaTheme.type.body.copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (score != null) {
            Text(score, style = UrjaTheme.type.mono.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
        }
    }
}

/** Content gutter from the design system: 16 dp compact, 24 dp wider. */
@Composable
private fun gutter() =
    if (LocalWindowWidthClass.current == WindowWidthClass.COMPACT) UrjaTheme.spacing.lg else UrjaTheme.spacing.xl
