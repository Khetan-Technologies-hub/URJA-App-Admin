package com.khetantechnologies.urjaadmin.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.navigation.ContentPage
import com.khetantechnologies.urjaadmin.navigation.visibleContentPages
import com.khetantechnologies.urjaadmin.roles.RolesStore
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesStore
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.roles.RolesScreen
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass

/**
 * The Content section (#12): a list of the pages this role may open, and the open page with a
 * back control. Roles and the audit log (#18) are one of its pages, for owners.
 */
@Composable
fun ContentScreen(
    session: UserSession,
    desktop: Boolean,
    roles: RolesStore?,
    catalog: CatalogStore?,
    location: CurrentLocationSource?,
    coordinators: CoordinatorsStore? = null,
    fixtures: FixturesStore? = null,
    fixtureEdits: FixtureEditStore? = null,
    checkInSites: CheckInSitesStore? = null,
) {
    val pages = visibleContentPages(session.role)
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    val open = pages.firstOrNull { it.name == openName }
    // A record to open straight away, from the sample-content check (#14).
    var openRecord by rememberSaveable { mutableStateOf<String?>(null) }

    if (pages.isEmpty()) {
        EmptyState(message = LocalizationRegistry.t(Strings.content_owner_only), icon = Icons.Default.Lock, modifier = Modifier.fillMaxSize())
        return
    }
    if (open == null) {
        PageList(pages) {
            openRecord = null
            openName = it.name
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader(open) {
            openRecord = null
            openName = null
        }
        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val kind = CatalogKind.forPage(open)
            when {
                open == ContentPage.ROLES && roles != null -> RolesScreen(roles, session, desktop)
                open == ContentPage.SCORING && catalog != null -> ScoringScreen(catalog)
                open == ContentPage.FIXTURES && catalog != null && fixtures != null && fixtureEdits != null ->
                    FixturesAdminScreen(fixtures, catalog, fixtureEdits, desktop, session)
                open == ContentPage.COORDINATORS && catalog != null && coordinators != null -> {
                    // Owners have the admin list (#18), which names who assigned each scorer.
                    val admins = roles?.state?.collectAsState()?.value?.users.orEmpty()
                    LaunchedEffect(roles) { if (roles != null && roles.state.value.usersUpdatedMillis == null) roles.refreshUsers() }
                    CoordinatorsScreen(coordinators, catalog, session, admins.associate { it.uid to it.email })
                }
                open == ContentPage.SAMPLE_CHECK && catalog != null -> SampleCheckScreen(catalog) { recordKind, id ->
                    openRecord = id
                    openName = recordKind.page.name
                }
                open == ContentPage.CHECK_IN_SITES && catalog != null && checkInSites != null ->
                    CheckInSitesScreen(checkInSites, catalog, session, location)
                kind != null && catalog != null -> CatalogScreen(kind, catalog, desktop, location, session.userId, session, openRecordId = openRecord)
                else -> EmptyState(message = LocalizationRegistry.t(Strings.section_placeholder, LocalizationRegistry.t(open.titleKey)))
            }
        }
    }
}

@Composable
private fun PageList(pages: List<ContentPage>, onOpen: (ContentPage) -> Unit) {
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.xl
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth().padding(horizontal = gutter, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            pages.forEach { page ->
                UrjaCard(onClick = { onOpen(page) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                            Text(LocalizationRegistry.t(page.titleKey), style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary)
                            Text(LocalizationRegistry.t(page.bodyKey), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = UrjaTheme.colors.textMuted,
                            modifier = Modifier.size(UrjaTheme.sizes.icon),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageHeader(page: ContentPage, onBack: () -> Unit) {
    val spacing = UrjaTheme.spacing
    Row(
        Modifier.fillMaxWidth().heightIn(min = UrjaTheme.sizes.touchTarget).padding(horizontal = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, LocalizationRegistry.t(Strings.action_back), tint = UrjaTheme.colors.textPrimary)
        }
        Text(
            LocalizationRegistry.t(page.titleKey),
            style = UrjaTheme.type.title,
            color = UrjaTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
    }
}
