package com.khetantechnologies.urjaadmin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.checkin.CheckInSite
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
import com.khetantechnologies.urjaadmin.scorers.Scorer
import com.khetantechnologies.urjaadmin.scorers.ScorerChange
import com.khetantechnologies.urjaadmin.scorers.ScorersRepository
import com.khetantechnologies.urjaadmin.scorers.ScorersStore
import com.khetantechnologies.urjaadmin.ui.content.CatalogScreen
import com.khetantechnologies.urjaadmin.ui.content.CheckInSitesScreen
import com.khetantechnologies.urjaadmin.ui.content.SampleCheckScreen
import com.khetantechnologies.urjaadmin.ui.content.ScorersScreen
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
 * Renders the Content pages, Roles (admins and audit log) and the Leaderboard on a Desktop window,
 * in Paper and Floodlight, to `build/layout-snapshots` for review (#39). Fails only if a frame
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
            AdminUser("u-sc", "scorer@example.test", AdminRole.SCORER, true),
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

    private class Scorers : ScorersRepository {
        override suspend fun listScorers() = listOf(Scorer(null, "scorer@example.test", null, listOf("cricket"), null, pending = true))
        override suspend fun assign(sportId: String, email: String, assign: Boolean, platform: AdminPlatform) = ScorerChange(email, null, emptyList(), false, false)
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

    /** Renders [content] in both themes; [then] runs after the first frame settles (e.g. opens a tab). */
    private fun shot(name: String, then: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        for (dark in listOf(false, true)) runDesktopComposeUiTest(1280, 900) {
            setContent {
                UrjaAdminTheme(dark = dark) {
                    CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.EXPANDED) {
                        Box(Modifier.fillMaxSize().background(UrjaTheme.colors.background)) { content() }
                    }
                }
            }
            waitForIdle()
            then()
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(outDir, if (dark) "$name-dark.png" else "$name.png"))
        }
    }

    private fun catalog() = CatalogStore(Catalogue(), AdminPlatform.DESKTOP)

    @Test
    fun catalogPages() {
        for (kind in listOf(CatalogKind.SPORTS, CatalogKind.EVENTS, CatalogKind.COLLEGES, CatalogKind.TEAMS, CatalogKind.VENUES)) {
            shot("content-${kind.collection}") { CatalogScreen(kind, catalog(), desktop = true, location = null, userId = "u-owner") }
        }
    }

    @Test
    fun scoringScorersCheckInAndSamples() {
        shot("content-scoring") { ScoringScreen(catalog()) }
        shot("content-sport-organisers") { ScorersScreen(ScorersStore(Scorers(), AdminPlatform.DESKTOP), catalog(), owner) }
        shot("content-check-in-sites") { CheckInSitesScreen(CheckInSitesStore(Sites(), AdminPlatform.DESKTOP), catalog(), owner, location = null) }
        shot("content-sample-check") { SampleCheckScreen(catalog()) { _, _ -> } }
    }

    @Test
    fun rolesAndAuditLog() {
        shot("roles-admins") { RolesScreen(RolesStore(Roles(), AdminPlatform.DESKTOP), owner, desktop = true) }
        shot("roles-audit-log", then = { onNode(hasText("Audit log") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick) }) {
            RolesScreen(RolesStore(Roles(), AdminPlatform.DESKTOP), owner, desktop = true)
        }
    }

    @Test
    fun leaderboard() {
        shot("leaderboard") { LeaderboardScreen(LeaderboardStore(leaderboard)) }
    }
}
