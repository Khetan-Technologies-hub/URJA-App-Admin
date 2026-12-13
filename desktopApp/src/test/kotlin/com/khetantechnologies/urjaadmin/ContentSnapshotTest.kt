package com.khetantechnologies.urjaadmin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.checkin.CheckInSite
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureRepository
import com.khetantechnologies.urjaadmin.fixtures.ImportResult
import com.khetantechnologies.urjaadmin.fixtures.UpsertFixtureResult
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.ui.schedule.ScheduleScreen
import kotlinx.coroutines.runBlocking
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesRepository
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesStore
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardRepository
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardStore
import com.khetantechnologies.urjaadmin.leaderboard.parseLeaderboards
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.roles.AdminUser
import com.khetantechnologies.urjaadmin.roles.AuditEntry
import com.khetantechnologies.urjaadmin.roles.AuditPage
import com.khetantechnologies.urjaadmin.roles.RoleChangeResult
import com.khetantechnologies.urjaadmin.roles.RolesRepository
import com.khetantechnologies.urjaadmin.roles.RolesStore
import com.khetantechnologies.urjaadmin.coordinators.Coordinator
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorChange
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsRepository
import com.khetantechnologies.urjaadmin.coordinators.CoordinatorsStore
import com.khetantechnologies.urjaadmin.ui.content.CatalogScreen
import com.khetantechnologies.urjaadmin.ui.content.CheckInSitesScreen
import com.khetantechnologies.urjaadmin.ui.content.SampleCheckScreen
import com.khetantechnologies.urjaadmin.ui.content.CoordinatorsScreen
import com.khetantechnologies.urjaadmin.ui.content.ScoringScreen
import com.khetantechnologies.urjaadmin.ui.leaderboard.LeaderboardScreen
import com.khetantechnologies.urjaadmin.ui.roles.RolesScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * Renders the Content pages, the Schedule section, Roles (admins and audit log) and the Leaderboard on
 * Desktop, tablet and phone, each also at 2x font, in Paper and Floodlight, to `build/layout-snapshots` for review (#39). Fails only if a frame
 * cannot be rendered.
 */
@OptIn(ExperimentalTestApi::class)
class ContentSnapshotTest {
    private val outDir = File("build/layout-snapshots").apply { mkdirs() }
    private val owner = UserSession("u-owner", "asha.rao.owner@example.test", "Asha Rao", AdminRole.OWNER)

    private fun record(id: String, json: String) = CatalogRecord(id, Json.parseToJsonElement(json).jsonObject)

    private inner class Catalogue : CatalogRepository {
        override suspend fun listCatalog() = mapOf(
            CatalogKind.SPORTS to listOf(
                record("kabaddi", """{"name":"Kabaddi","category":"TRADITIONAL","eraLink":"AADI","published":true,"isSample":true,"sortOrder":0}"""),
                record("cricket", """{"name":"Cricket","category":"TEAM","eraLink":"VIJAY","published":true,"sortOrder":1}"""),
                record("chess", """{"name":"Chess","category":"MIND","eraLink":"UDAAN","published":false,"sortOrder":2}"""),
            ),
            CatalogKind.EVENTS to listOf(record("ev_cricket", """{"name":"Cricket Cup","sportId":"cricket","venueId":"v_ground"}""")),
            CatalogKind.COLLEGES to listOf(record("col_tiet", """{"name":"Thapar Institute of Engineering and Technology","shortName":"TIET"}""")),
            CatalogKind.TEAMS to listOf(
                record("team_tiet", """{"name":"TIET Patiala","shortName":"TIET","eventId":"ev_cricket"}"""),
                record("team_pec", """{"name":"PEC Chandigarh","shortName":"PEC","eventId":"ev_cricket"}"""),
            ),
            CatalogKind.VENUES to listOf(record("v_ground", """{"name":"Main Ground","lat":30.35,"lng":76.36}""")),
        )
        override suspend fun listContent(): Map<CatalogKind, List<CatalogRecord>> =
            mapOf(CatalogKind.LEGENDS to listOf(record("leg_dc", """{"name":"Dhyan Chand","isSample":true}""")))
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, false)
    }

    private class Roles : RolesRepository {
        override suspend fun listAdminUsers() = listOf(
            AdminUser("u-owner", "asha.rao.owner@example.test", AdminRole.OWNER, true),
            AdminUser("u-org", "a.very.long.organiser.email.address@college.example.test", AdminRole.ORGANISER, true),
            AdminUser("u-sc", "match.organiser@example.test", AdminRole.SCORER, true),
        )
        override suspend fun setAdminRole(email: String, role: AdminRole?, platform: AdminPlatform, reason: String?) = RoleChangeResult("u", role, false)
        override suspend fun getAuditLog(pageSize: Int, pageToken: String?) = AuditPage(
            listOf(
                AuditEntry("a1", "u-owner", "asha.rao.owner@example.test", AdminRole.OWNER, "desktop", "setAdminRole", "adminUsers/u-org", null, null, "Runs football on day 1", 1_796_790_600_000L),
                AuditEntry("a2", "u-owner", "asha.rao.owner@example.test", AdminRole.OWNER, "android", "upsertSport", "sports/cricket", null, null, null, 1_796_700_000_000L),
            ),
            null,
        )
    }

    private class Coordinators : CoordinatorsRepository {
        override suspend fun listCoordinators() = listOf(Coordinator(null, "coordinator@example.test", null, listOf("cricket"), null, pending = true))
        override suspend fun assign(sportId: String, email: String, assign: Boolean, platform: AdminPlatform) = CoordinatorChange(email, null, emptyList(), false, false)
    }

    private class Sites : CheckInSitesRepository {
        override suspend fun list() = emptyList<CheckInSite>()
        override suspend fun save(site: CheckInSite, platform: AdminPlatform) = site
    }

    private val leaderboard = object : LeaderboardRepository {
        override suspend fun getLeaderboards() = parseLeaderboards(
            Json.parseToJsonElement(
                """{"individual":[{"rank":1,"displayName":"Asha","college":"TIET","totalPoints":550},{"rank":2,"displayName":"Ravi","college":"PEC","totalPoints":150}],
                "colleges":[{"rank":1,"college":"TIET","totalPoints":650,"members":2}]}""",
            ),
        )!!
    }

    /** A window to render in: its file suffix, size, width class, `desktop` flag and font scale. */
    private data class Variant(val suffix: String, val width: Int, val height: Int, val widthClass: WindowWidthClass, val desktop: Boolean, val fontScale: Float = 1f)

    private val variants = listOf(
        Variant("", 1280, 900, WindowWidthClass.EXPANDED, desktop = true),
        Variant("-font2x", 1280, 900, WindowWidthClass.EXPANDED, desktop = true, fontScale = 2f),
        Variant("-tablet", 800, 1280, WindowWidthClass.MEDIUM, desktop = false),
        Variant("-tablet-font2x", 800, 1280, WindowWidthClass.MEDIUM, desktop = false, fontScale = 2f),
        Variant("-phone", 390, 844, WindowWidthClass.COMPACT, desktop = false),
        Variant("-phone-font2x", 390, 844, WindowWidthClass.COMPACT, desktop = false, fontScale = 2f),
    )

    /**
     * Renders [content] in every [variants] window, each in Paper and Floodlight (`-dark`); [then] runs
     * after the first frame settles (e.g. opens a tab). [content] gets the window's `desktop` flag.
     */
    private fun shot(name: String, then: ComposeUiTest.() -> Unit = {}, content: @Composable (desktop: Boolean) -> Unit) {
        for (v in variants) for (dark in listOf(false, true)) {
            runDesktopComposeUiTest(v.width, v.height) {
                setContent {
                    val density = LocalDensity.current
                    UrjaAdminTheme(dark = dark) {
                        CompositionLocalProvider(
                            LocalWindowWidthClass provides v.widthClass,
                            LocalDensity provides Density(density.density, v.fontScale),
                        ) {
                            Box(Modifier.fillMaxSize().background(UrjaTheme.colors.background)) { content(v.desktop) }
                        }
                    }
                }
                waitForIdle()
                then()
                waitForIdle()
                val file = name + v.suffix + (if (dark) "-dark" else "") + ".png"
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(outDir, file))
            }
        }
    }

    private fun catalog() = CatalogStore(Catalogue(), AdminPlatform.DESKTOP)

    @Test
    fun catalogPages() {
        for (kind in listOf(CatalogKind.SPORTS, CatalogKind.EVENTS, CatalogKind.COLLEGES, CatalogKind.TEAMS, CatalogKind.VENUES)) {
            shot("content-${kind.collection}") { desktop -> CatalogScreen(kind, catalog(), desktop, location = null, userId = "u-owner") }
        }
    }

    @Test
    fun scoringCoordinatorsCheckInAndSamples() {
        shot("content-scoring") { ScoringScreen(catalog()) }
        shot("content-sports-coordinators") { CoordinatorsScreen(CoordinatorsStore(Coordinators(), AdminPlatform.DESKTOP), catalog(), owner) }
        shot("content-check-in-sites") { CheckInSitesScreen(CheckInSitesStore(Sites(), AdminPlatform.DESKTOP), catalog(), owner, location = null) }
        shot("content-sample-check") { SampleCheckScreen(catalog()) { _, _ -> } }
    }

    @Test
    fun rolesAndAuditLog() {
        shot("roles-admins") { desktop -> RolesScreen(RolesStore(Roles(), AdminPlatform.DESKTOP), owner, desktop) }
        shot("roles-audit-log", then = { onNode(hasText("Audit log") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick) }) { desktop ->
            RolesScreen(RolesStore(Roles(), AdminPlatform.DESKTOP), owner, desktop)
        }
    }

    private class Fixtures : MatchRepository, FixtureRepository {
        override suspend fun getMatches() = listOf(
            AdminMatch("m1", "Cricket", "Quarter-Final 1", 1, "Day 1 · 12 Feb", "10:00 AM IST", venueName = "Main Ground",
                teamA = "TIET Patiala", teamAShort = "TIET", teamB = "PEC Chandigarh", teamBShort = "PEC", status = MatchStatus.LIVE, scoreA = "104/2 (10.1)", scoreB = "0/0 (0.0)"),
            AdminMatch("m2", "Cricket", "Semi-Final 1", 2, "Day 2 · 13 Feb", "05:30 PM IST", venueName = "Main Ground",
                teamA = "Thapar Institute of Engineering and Technology", teamAShort = "TIET", teamB = "PEC Chandigarh", teamBShort = "PEC"),
        )
        override suspend fun upsert(id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertFixtureResult(id, false, false)
        override suspend fun import(rows: List<Map<String, JsonElement>>, dryRun: Boolean, platform: AdminPlatform) = ImportResult(dryRun, true, false, emptyList())
    }

    @Test
    fun schedule() {
        val open: ComposeUiTest.() -> Unit = { onAllNodes(hasText("PEC Chandigarh", substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick) }
        listOf<Pair<String, ComposeUiTest.() -> Unit>>("schedule" to {}, "schedule-form" to open).forEach { (name, then) ->
            shot(name, then = then) { desktop ->
                val server = Fixtures()
                val fixtures = FixturesStore(server).also { runBlocking { it.refresh() } }
                ScheduleScreen(fixtures, catalog(), FixtureEditStore(server, AdminPlatform.DESKTOP, onChanged = {}), desktop, owner)
            }
        }
    }

    @Test
    fun leaderboard() {
        shot("leaderboard") { LeaderboardScreen(LeaderboardStore(leaderboard)) }
    }
}
