package com.khetantechnologies.urjaadmin.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.fixtures.findScheduleMatch
import com.khetantechnologies.urjaadmin.fixtures.heading
import com.khetantechnologies.urjaadmin.fixtures.scheduleCardSubtitle
import com.khetantechnologies.urjaadmin.fixtures.scheduleCardTitle
import com.khetantechnologies.urjaadmin.fixtures.scheduleTimeLabel
import com.khetantechnologies.urjaadmin.fixtures.scheduleView
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StaleBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaDashedCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaFilterChip
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch

/** What the Schedule section has open, as text so it survives rotation, resize and process death. */
private sealed interface ScheduleTarget {
    data object None : ScheduleTarget
    data class Edit(val id: String?) : ScheduleTarget
    data object Import : ScheduleTarget

    fun encode(): String = when (this) {
        None -> ""
        Import -> "import"
        is Edit -> if (id == null) "new" else "edit:$id"
    }

    companion object {
        fun decode(text: String): ScheduleTarget = when {
            text == "import" -> Import
            text == "new" -> Edit(null)
            text.startsWith("edit:") -> Edit(text.removePrefix("edit:"))
            else -> None
        }
    }
}

/**
 * The Schedule section (ticket #41, replaces Content → Fixtures): the fixtures of the signed-in
 * owner or coordinator grouped by day, drafts included, with the match form beside the list on wide
 * windows and on its own screen on narrow ones. Every rule comes from the shared `FixtureRules`;
 * clashes and refusals come from the server and are shown on the field they name.
 *
 * [pickCsv] opens the platform's file chooser and returns the file's text, or `null` when cancelled;
 * only Desktop passes one. Without it (phones: a documented deferral) the list is view and edit only.
 */
@Composable
fun ScheduleScreen(
    fixtures: FixturesStore,
    catalog: CatalogStore,
    edit: FixtureEditStore,
    desktop: Boolean,
    session: UserSession,
    pickCsv: (suspend () -> String?)? = null,
) {
    val fixturesState by fixtures.state.collectAsState()
    val catalogState by catalog.state.collectAsState()
    val scope = rememberCoroutineScope()
    var sport by rememberSaveable { mutableStateOf<String?>(null) }
    var targetText by rememberSaveable { mutableStateOf(ScheduleTarget.None.encode()) }
    val target = ScheduleTarget.decode(targetText)
    val view = remember(fixturesState.matches, catalogState, session, sport) { scheduleView(session, fixturesState.matches, catalogState, sport) }
    val wide = UrjaTheme.widthClass == WindowWidthClass.EXPANDED
    fun open(next: ScheduleTarget) {
        // A form opened from the list never shows another fixture's save or refusal.
        if (next is ScheduleTarget.Edit) edit.clearOutcome()
        // An import never carries a stale diff in or out of its panel.
        if (next is ScheduleTarget.Import || target is ScheduleTarget.Import) edit.clearImport()
        targetText = next.encode()
    }
    LaunchedEffect(fixtures) { if (!fixtures.state.value.hasLoaded) fixtures.refresh() }
    LaunchedEffect(catalog) { if (!catalog.state.value.loaded) catalog.refresh() }

    val list: @Composable (Modifier) -> Unit = { modifier ->
        SchedulePane(
            modifier = modifier,
            view = view,
            sport = sport?.takeIf { it in view.sports },
            onSport = { sport = it },
            state = fixturesState,
            selectedId = (target as? ScheduleTarget.Edit)?.id,
            canImport = pickCsv != null,
            desktop = desktop,
            onNew = { open(ScheduleTarget.Edit(null)) },
            onImport = { open(ScheduleTarget.Import) },
            onOpen = { open(ScheduleTarget.Edit(it)) },
            onRefresh = { scope.launch { fixtures.refresh() } },
        )
    }
    val detail: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            when (target) {
                ScheduleTarget.None -> EmptyState(
                    message = LocalizationRegistry.t(Strings.schedule_pick),
                    icon = Icons.Default.DateRange,
                    modifier = Modifier.align(Alignment.Center),
                )
                is ScheduleTarget.Edit -> {
                    // Resolved against every loaded fixture, not the filtered list: a sport filter never turns an edit into a new match.
                    val existing = target.id?.let { findScheduleMatch(fixturesState.matches, it) }
                    if (target.id != null && existing == null) {
                        if (!fixturesState.hasLoaded) LoadingState(Modifier.align(Alignment.Center))
                        else EmptyState(
                            message = LocalizationRegistry.t(Strings.schedule_not_found),
                            icon = Icons.Default.DateRange,
                            modifier = Modifier.align(Alignment.Center),
                            action = { UrjaButton(LocalizationRegistry.t(Strings.action_back), { open(ScheduleTarget.None) }, variant = UrjaButtonVariant.SECONDARY) },
                        )
                    } else androidx.compose.runtime.key(target.id) {
                    ScheduleForm(
                        match = existing,
                        catalogView = view.catalog,
                        catalogState = catalogState,
                        allMatches = fixturesState.matches,
                        store = edit,
                        wide = wide,
                        scopedToSports = session.role == AdminRole.COORDINATOR,
                        // Straight to the saved fixture, keeping the "Saved" notice.
                        onSaved = { id -> targetText = ScheduleTarget.Edit(id).encode() },
                        onClose = { open(ScheduleTarget.None) },
                        onRetryCatalog = { scope.launch { catalog.refresh() } },
                        scope = scope,
                    )
                    }
                }
                ScheduleTarget.Import -> ScheduleImport(edit, pickCsv, wide, onClose = {
                    edit.clearImport()
                    open(ScheduleTarget.None)
                })
            }
        }
    }

    if (wide) {
        Row(Modifier.fillMaxSize()) {
            list(Modifier.width(UrjaTheme.sizes.schedulePaneWidth).fillMaxHeight())
            VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            detail(Modifier.weight(1f).fillMaxHeight().background(UrjaTheme.colors.surface))
        }
    } else if (target == ScheduleTarget.None) {
        list(Modifier.fillMaxSize())
    } else {
        detail(Modifier.fillMaxSize())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchedulePane(
    modifier: Modifier,
    view: com.khetantechnologies.urjaadmin.fixtures.ScheduleView,
    sport: String?,
    onSport: (String?) -> Unit,
    state: com.khetantechnologies.urjaadmin.matches.FixturesState,
    selectedId: String?,
    canImport: Boolean,
    desktop: Boolean,
    onNew: () -> Unit,
    onImport: () -> Unit,
    onOpen: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.lg
    Column(modifier) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                LocalizationRegistry.t(Strings.schedule_title),
                style = UrjaTheme.type.headline,
                color = UrjaTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            UrjaButton(LocalizationRegistry.t(Strings.schedule_new), onNew, icon = Icons.Default.Add)
            if (canImport) UrjaButton(LocalizationRegistry.t(Strings.fixture_import), onImport, variant = UrjaButtonVariant.TEXT)
        }
        val coordinated = view.coordinatedLine
        if (coordinated != null) {
            Row(
                Modifier.padding(horizontal = gutter, vertical = spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                Box(Modifier.size(UrjaTheme.sizes.liveDot).background(UrjaTheme.colors.primary, CircleShape))
                Text(
                    coordinated,
                    style = UrjaTheme.type.bodySmall,
                    color = UrjaTheme.colors.textSecondary,
                )
            }
        } else if (view.sports.size > 1) {
            FlowRow(
                Modifier.padding(horizontal = gutter),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                UrjaFilterChip(LocalizationRegistry.t(Strings.fixtures_filter_all), sport == null, { onSport(null) })
                view.sports.forEach { name -> UrjaFilterChip(name, name == sport, { onSport(name) }) }
            }
        }
        if (!canImport && !desktop) NoticeBanner(LocalizationRegistry.t(Strings.schedule_phone_note), Modifier.padding(horizontal = gutter, vertical = spacing.sm))
        if (view.noSportsAssigned) {
            EmptyState(LocalizationRegistry.t(Strings.schedule_no_sports), Modifier.padding(spacing.lg))
            return@Column
        }
        val updated = state.lastUpdatedMillis
        if (state.isStale && updated != null) {
            StaleBanner(IstTime.formatTime(updated), Modifier.padding(horizontal = gutter, vertical = spacing.sm), onRetry = if (state.refreshing) null else onRefresh)
        }
        when {
            state.isInitialLoading -> LoadingState(Modifier.fillMaxWidth().padding(spacing.xl))
            !state.hasLoaded && state.error != null -> ErrorBanner(
                LocalizationRegistry.t(state.error!!.messageKey),
                Modifier.padding(horizontal = gutter, vertical = spacing.sm),
                onRetry = onRefresh,
            )
            state.hasLoaded -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = gutter, vertical = spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                if (view.days.isEmpty()) {
                    item {
                        UrjaDashedCard {
                            Text(
                                LocalizationRegistry.t(
                                    if (sport != null || view.coordinatedSports.size == 1) Strings.schedule_empty_sport else Strings.schedule_empty_all,
                                    sport ?: view.coordinatedSports.firstOrNull().orEmpty(),
                                ),
                                style = UrjaTheme.type.subtitle,
                                color = UrjaTheme.colors.textPrimary,
                            )
                            Text(LocalizationRegistry.t(Strings.schedule_empty_hint), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
                        }
                    }
                }
                view.days.forEach { day ->
                    item(key = "day-${day.dayNumber}") {
                        Text(
                            day.heading().uppercase(),
                            style = UrjaTheme.type.eyebrow,
                            color = UrjaTheme.colors.primaryInk,
                            modifier = Modifier.padding(top = spacing.sm).semantics { heading() },
                        )
                    }
                    items(day.matches, key = { it.id }) { match -> MatchCard(match, match.id == selectedId) { onOpen(match.id) } }
                }
            }
        }
    }
}

@Composable
private fun MatchCard(match: AdminMatch, selected: Boolean, onClick: () -> Unit) {
    val colors = UrjaTheme.colors
    UrjaCard(onClick = onClick, selected = selected) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xxs)) {
                Text(scheduleCardTitle(match), style = UrjaTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(scheduleCardSubtitle(match), style = UrjaTheme.type.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(scheduleTimeLabel(match), style = UrjaTheme.type.mono, color = colors.textPrimary, maxLines = 1)
        }
    }
}
