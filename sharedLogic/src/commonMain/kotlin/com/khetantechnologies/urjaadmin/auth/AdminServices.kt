package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.catalog.CallableCatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.roles.CallableRolesRepository
import com.khetantechnologies.urjaadmin.checkin.CallableCheckInSitesRepository
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesRepository
import com.khetantechnologies.urjaadmin.coordinators.CallableCoordinatorsRepository
import com.khetantechnologies.urjaadmin.fixtures.CallableFixtureRepository
import com.khetantechnologies.urjaadmin.fixtures.FixtureRepository
import com.khetantechnologies.urjaadmin.scoring.CallableScoringDefinitionsRepository
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinitionsRepository
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsRepository
import com.khetantechnologies.urjaadmin.roles.RolesRepository
import com.khetantechnologies.urjaadmin.announcements.CallableMatchAnnouncementRepository
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementRepository
import com.khetantechnologies.urjaadmin.leaderboard.CallableLeaderboardRepository
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardRepository
import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.matches.CallableMatchRepository
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import io.ktor.client.HttpClient

/**
 * Manual composition root shared by the three app shells. Each shell supplies its platform
 * Google sign-in and secure store; everything else is built here once per process.
 *
 * [config] is `null` when the build has no Firebase settings: the app still starts, and sign-in
 * reports [SignInError.NOT_CONFIGURED].
 */
class AdminServices(
    val config: FirebaseFunctionsConfig?,
    google: GoogleIdTokenSource,
    store: SecureTokenStore,
    httpClient: HttpClient,
) {
    /** Uses the platform's default Ktor engine (OkHttp, Darwin or CIO). Also the Swift entry point. */
    constructor(config: FirebaseFunctionsConfig?, google: GoogleIdTokenSource, store: SecureTokenStore) :
        this(config, google, store, HttpClient())

    val auth: AuthRepository = AuthRepository(FirebaseRestAuth(httpClient, config), google, store)

    /** The only way to call admin Functions; `null` until the build is configured. */
    val callables: FirebaseCallableClient? = config?.let {
        FirebaseCallableClient(
            httpClient = httpClient,
            config = it,
            idTokenProvider = auth,
            onPermissionDenied = auth::refreshAfterPermissionDenied,
        )
    }

    init {
        // A scorer assigned before their first sign-in gets access without waiting (#20).
        auth.pendingAccess = CallableAdminProfile(callables)
    }

    private val callableMatches = CallableMatchRepository(callables)

    /** Fixtures from the server (ticket #6); every load fails as not configured without [config]. */
    val matches: MatchRepository = callableMatches

    /** Start match and live scores through `publishMatchUpdate` (ticket #7). */
    val matchUpdates: MatchUpdateRepository = callableMatches

    /** Admin roles and the audit log (ticket #18); owner only on the server. */
    val roles: RolesRepository = CallableRolesRepository(callables)

    /** The fest catalogue (ticket #12); owner or organiser on the server. */
    val catalog: CatalogRepository = CallableCatalogRepository(callables)

    /** Sports coordinators (ticket #40): `listCoordinators` and `assignSportCoordinator`. */
    val coordinators: CoordinatorsRepository = CallableCoordinatorsRepository(callables)

    /** Each sport's check-in site (#13, URJA-App#103). */
    val checkInSites: CheckInSitesRepository = CallableCheckInSitesRepository(callables)

    /** Fixture writes (ticket #11): `upsertFixture` and `importFixtures`. */
    val fixtureWrites: FixtureRepository = CallableFixtureRepository(callables)

    /** Score buttons for the sports the caller may score (ticket #21, `getScoringDefinitions`). */
    val scoringDefinitions: ScoringDefinitionsRepository = CallableScoringDefinitionsRepository(callables)

    /** Server-built match announcements (ticket #9). */
    val announcements: MatchAnnouncementRepository = CallableMatchAnnouncementRepository(callables)
    /** Leaderboards from `getLeaderboards` (ticket #10). */
    val leaderboards: LeaderboardRepository = CallableLeaderboardRepository(callables)
}
