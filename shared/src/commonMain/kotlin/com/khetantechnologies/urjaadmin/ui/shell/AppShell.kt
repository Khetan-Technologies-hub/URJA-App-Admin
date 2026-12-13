package com.khetantechnologies.urjaadmin.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardStore
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.ui.leaderboard.LeaderboardScreen
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.navigation.Section
import com.khetantechnologies.urjaadmin.navigation.bottomBarSections
import com.khetantechnologies.urjaadmin.navigation.scheduleFromMatches
import com.khetantechnologies.urjaadmin.navigation.visibleSections
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.roles.RolesStore
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesStore
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinitionsStore
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementStore
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.ui.content.ContentScreen
import com.khetantechnologies.urjaadmin.ui.schedule.ScheduleScreen
import com.khetantechnologies.urjaadmin.ui.auth.AccountMenu
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.matches.MatchesScreen
import com.khetantechnologies.urjaadmin.ui.screens.ComponentGallery
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.widthClassFor

/**
 * Adaptive frame around every screen. [navLayoutFor] picks the navigation: on phones and tablets a
 * bottom bar in portrait and a rail in landscape; on [desktop] windows a bottom bar, rail or sidebar
 * by width. Sections come from [visibleSections] for the current role.
 *
 * The role comes from the signed-in account's claims ([UserSession.role]). [stale] means the role
 * was read from a cached token while offline. With [fixtures], the Matches section shows the
 * server fixture list (ticket #6); without it (previews, snapshot tests) it shows a placeholder.
 * With [matchUpdates], tapping a fixture opens its match actions (ticket #7). With [roles], the
 * Content section's Roles page shows admin accounts and the audit log (ticket #18). With
 * [catalog], the Content section manages sports, events, colleges, teams and venues (ticket #12).
 */
@Composable
fun AppShell(
    session: UserSession,
    stale: Boolean = false,
    onSignOut: () -> Unit = {},
    desktop: Boolean = false,
    fixtures: FixturesStore? = null,
    matchUpdates: MatchUpdateRepository? = null,
    roles: RolesStore? = null,
    catalog: CatalogStore? = null,
    coordinators: CoordinatorsStore? = null,
    fixtureEdits: FixtureEditStore? = null,
    checkInSites: CheckInSitesStore? = null,
    definitions: ScoringDefinitionsStore? = null,
    announcements: MatchAnnouncementStore? = null,
    location: CurrentLocationSource? = null,
    /** The Leaderboard section (ticket #10). */
    leaderboards: LeaderboardStore? = null,
    /** Desktop's CSV file chooser for the Schedule import (#41); `null` where import isn't offered. */
    pickCsv: (suspend () -> String?)? = null,
) {
    val role = session.role
    val sections = visibleSections(role)
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = sections.firstOrNull { it.name == selectedName } ?: sections.firstOrNull()
    var showGallery by rememberSaveable { mutableStateOf(false) }
    val select: (Section) -> Unit = {
        selectedName = it.name
        showGallery = false
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthClass = widthClassFor(maxWidth, UrjaTheme.sizes)
        val navLayout = navLayoutFor(maxWidth, maxHeight, desktop, UrjaTheme.sizes)
        CompositionLocalProvider(LocalWindowWidthClass provides widthClass) {
            Scaffold(
                containerColor = UrjaTheme.colors.background,
                contentColor = UrjaTheme.colors.textPrimary,
                bottomBar = {
                    if (navLayout == NavLayout.BOTTOM_BAR && sections.isNotEmpty()) {
                        // Schedule isn't a bottom-bar item; it's opened from Matches, which stays lit while it's open.
                        BottomBar(bottomBarSections(role), (if (selected == Section.SCHEDULE) Section.MATCHES else selected).takeUnless { showGallery }, select)
                    }
                },
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    if (sections.isNotEmpty()) {
                        when (navLayout) {
                            NavLayout.SIDEBAR -> Sidebar(sections, selected.takeUnless { showGallery }, select)
                            NavLayout.RAIL -> {
                                Rail(sections, selected.takeUnless { showGallery }, select)
                                VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
                            }
                            NavLayout.BOTTOM_BAR -> Unit
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        val title = when {
                            showGallery -> LocalizationRegistry.t(Strings.gallery_title)
                            selected != null -> LocalizationRegistry.t(selected.titleKey)
                            else -> LocalizationRegistry.t(Strings.app_name)
                        }
                        TopBar(
                            title = title,
                            session = session,
                            stale = stale,
                            onSignOut = onSignOut,
                            showBack = showGallery,
                            onBack = { showGallery = false },
                            onOpenGallery = { showGallery = true },
                        )
                        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
                        if (stale) {
                            NoticeBanner(
                                LocalizationRegistry.t(Strings.account_role_stale),
                                Modifier.padding(UrjaTheme.spacing.sm),
                            )
                        }
                        val compact = navLayout == NavLayout.BOTTOM_BAR
                        if (compact && !showGallery && selected == Section.MATCHES && scheduleFromMatches(role)) {
                            UrjaButton(
                                LocalizationRegistry.t(Strings.section_schedule),
                                { select(Section.SCHEDULE) },
                                Modifier.padding(horizontal = UrjaTheme.spacing.sm, vertical = UrjaTheme.spacing.xs),
                                variant = UrjaButtonVariant.TEXT,
                                icon = Section.SCHEDULE.icon(),
                            )
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when {
                                showGallery -> ComponentGallery()
                                selected == null -> EmptyState(
                                    title = LocalizationRegistry.t(Strings.access_denied_title),
                                    message = LocalizationRegistry.t(Strings.access_denied_body),
                                    icon = Icons.Default.Lock,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                                selected == Section.MATCHES && fixtures != null ->
                                    MatchesScreen(fixtures, session, desktop, matchUpdates, definitions, announcements)
                                selected == Section.SCHEDULE && fixtures != null && catalog != null && fixtureEdits != null ->
                                    ScheduleScreen(fixtures, catalog, fixtureEdits, desktop, session, pickCsv)
                                selected == Section.CONTENT ->
                                    ContentScreen(session, desktop, roles, catalog, location, coordinators, checkInSites)
                                selected == Section.LEADERBOARD && leaderboards != null ->
                                    LeaderboardScreen(leaderboards)
                                else -> EmptyState(
                                    message = LocalizationRegistry.t(
                                        Strings.section_placeholder,
                                        LocalizationRegistry.t(selected.titleKey),
                                    ),
                                    icon = selected.icon(),
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    session: UserSession,
    stale: Boolean,
    onSignOut: () -> Unit,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenGallery: () -> Unit,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.sm else spacing.lg
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = UrjaTheme.sizes.touchTarget)
            .padding(horizontal = gutter, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        if (showBack) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, LocalizationRegistry.t(Strings.action_back), tint = colors.textPrimary)
            }
        }
        Text(
            title,
            style = UrjaTheme.type.headline,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = spacing.sm).semantics { heading() },
        )
        if (!showBack) {
            IconButton(onClick = onOpenGallery) {
                Icon(Icons.Default.Build, LocalizationRegistry.t(Strings.gallery_open), tint = colors.textSecondary)
            }
        }
        AccountMenu(session, stale, onSignOut)
    }
}
