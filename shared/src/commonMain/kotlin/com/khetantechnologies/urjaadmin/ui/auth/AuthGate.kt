package com.khetantechnologies.urjaadmin.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.khetantechnologies.urjaadmin.auth.AuthRepository
import com.khetantechnologies.urjaadmin.auth.AuthState
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardRepository
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardStore
import com.khetantechnologies.urjaadmin.navigation.Section
import com.khetantechnologies.urjaadmin.navigation.canAccess
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.roles.RolesRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesRepository
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesStore
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsRepository
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureRepository
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementRepository
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementStore
import com.khetantechnologies.urjaadmin.announcements.canAnnounce
import com.khetantechnologies.urjaadmin.matches.canUpdateMatches
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinitionsRepository
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinitionsStore
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.navigation.visibleContentPages
import com.khetantechnologies.urjaadmin.roles.RolesStore
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.shell.AppShell
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Root of the signed-in experience: restores the session once, then shows sign-in, the
 * access-denied screen or the shell for the current [AuthState]. The shell is keyed by user, so
 * signing out and in as someone else starts from clean per-session UI state.
 */
@Composable
fun AuthGate(
    auth: AuthRepository,
    desktop: Boolean,
    matches: MatchRepository? = null,
    matchUpdates: MatchUpdateRepository? = null,
    roles: RolesRepository? = null,
    catalog: CatalogRepository? = null,
    coordinators: CoordinatorsRepository? = null,
    checkInSites: CheckInSitesRepository? = null,
    fixtureWrites: FixtureRepository? = null,
    announcements: MatchAnnouncementRepository? = null,
    scoringDefinitions: ScoringDefinitionsRepository? = null,
    location: CurrentLocationSource? = null,
    platform: AdminPlatform = if (desktop) AdminPlatform.DESKTOP else AdminPlatform.ANDROID,
    leaderboards: LeaderboardRepository? = null,
    pickCsv: (suspend () -> String?)? = null,
) {
    val state by auth.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var signInJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(auth) {
        if (auth.state.value == AuthState.Restoring) auth.restore()
    }

    val signIn: () -> Unit = {
        if (signInJob?.isActive != true) signInJob = scope.launch { auth.signIn() }
    }
    val signOut: () -> Unit = { scope.launch { auth.signOut() } }

    when (val current = state) {
        AuthState.Restoring -> LoadingState(
            modifier = Modifier.fillMaxSize().background(UrjaTheme.colors.background).safeDrawingPadding(),
            message = LocalizationRegistry.t(Strings.sign_in_restoring),
        )
        AuthState.SigningIn, is AuthState.SignedOut -> SignInScreen(
            signingIn = current == AuthState.SigningIn,
            error = (current as? AuthState.SignedOut)?.error,
            browserFlow = desktop,
            onSignIn = signIn,
            onCancel = { signInJob?.cancel() },
        )
        is AuthState.AccessDenied -> AccessDeniedScreen(
            session = current.session,
            checking = current.checking,
            error = current.error,
            onCheckAgain = { scope.launch { auth.checkAccessAgain() } },
            onSignOut = signOut,
        )
        is AuthState.SignedIn -> key(current.session.userId) {
            // One fixture list per signed-in user, kept while switching sections.
            val fixtures = remember { matches?.let(::FixturesStore) }
            // Roles and audit log only for owners; the server refuses everyone else anyway.
            val rolesStore = remember {
                roles?.takeIf { current.session.role == AdminRole.OWNER }?.let { RolesStore(it, platform) }
            }
            // Sports coordinators are assigned by owners only (#40).
            val coordinatorsStore = remember {
                coordinators?.takeIf { current.session.role == AdminRole.OWNER }?.let { CoordinatorsStore(it, platform) }
            }
            val checkInSitesStore = remember {
                checkInSites?.takeIf { visibleContentPages(current.session.role).isNotEmpty() }?.let { CheckInSitesStore(it, platform) }
            }
            // Score buttons for owners, organisers and match organisers (#21); loaded when Matches opens.
            // Match announcements (#9) for owners and organisers: one store per session, so a draft
            // whose send wasn't confirmed is kept when the dialog closes and can't be sent twice.
            val announcementStore = remember {
                announcements?.takeIf { current.session.role.canAnnounce() }?.let { MatchAnnouncementStore(it, platform) }
            }
            val definitionsStore = remember {
                scoringDefinitions?.takeIf { current.session.role.canUpdateMatches() }?.let(::ScoringDefinitionsStore)
            }
            // The catalogue for owners, organisers and coordinators (#12, #40); the Schedule form picks from it.
            val catalogStore = remember {
                catalog?.takeIf { visibleContentPages(current.session.role).isNotEmpty() }?.let { CatalogStore(it, platform) }
            }
            // Fixture writes for owners and organisers (#11), tagged with this device's platform.
            val fixtureEdits = remember {
                fixtureWrites?.takeIf { canAccess(current.session.role, Section.SCHEDULE) }
                    ?.let { FixtureEditStore(it, platform, onChanged = { fixtures?.refresh() }) }
            }
            // Leaderboards (#10) for the roles that see the section: one store per session, so the
            // boards survive switching sections.
            val leaderboardStore = remember {
                leaderboards?.takeIf { canAccess(current.session.role, Section.LEADERBOARD) }?.let { LeaderboardStore(it) }
            }
            AppShell(
                session = current.session,
                stale = current.stale,
                onSignOut = signOut,
                desktop = desktop,
                fixtures = fixtures,
                matchUpdates = matchUpdates,
                roles = rolesStore,
                catalog = catalogStore,
                coordinators = coordinatorsStore,
                fixtureEdits = fixtureEdits,
                checkInSites = checkInSitesStore,
                definitions = definitionsStore,
                announcements = announcementStore,
                location = location,
                leaderboards = leaderboardStore,
                pickCsv = pickCsv,
            )
        }
    }
}
