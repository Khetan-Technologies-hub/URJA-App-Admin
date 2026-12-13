package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureRepository
import com.khetantechnologies.urjaadmin.fixtures.ImportResult
import com.khetantechnologies.urjaadmin.fixtures.ImportRow
import com.khetantechnologies.urjaadmin.fixtures.UpsertFixtureResult
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.schedule.ScheduleScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Schedule section (ticket #41): what a coordinator may pick, drafts by day, and gated import. */
@OptIn(ExperimentalTestApi::class)
class ScheduleUiTest {
    private class Catalog : CatalogRepository {
        private fun record(id: String, json: String) = CatalogRecord(id, Json.parseToJsonElement(json).jsonObject)
        override suspend fun listCatalog() = CatalogKind.entries.filter { !it.isContent }.associateWith { kind ->
            when (kind) {
                CatalogKind.SPORTS -> listOf(record("s_cricket", """{"name":"Cricket"}"""), record("s_chess", """{"name":"Chess"}"""))
                CatalogKind.EVENTS -> listOf(
                    record("ev_cricket", """{"name":"Cricket Cup","sportId":"s_cricket","venueId":"v_ground"}"""),
                    record("ev_chess", """{"name":"Chess Open","sportId":"s_chess"}"""),
                    record("ev_empty", """{"name":"Empty Event","sportId":"s_cricket"}"""),
                )
                CatalogKind.TEAMS -> listOf(
                    record("team_tiet", """{"name":"TIET Patiala","shortName":"TIET","eventId":"ev_cricket"}"""),
                    record("team_pec", """{"name":"PEC Chandigarh","shortName":"PEC","eventId":"ev_cricket"}"""),
                    record("team_gm", """{"name":"Grandmasters","shortName":"GM","eventId":"ev_chess"}"""),
                )
                CatalogKind.VENUES -> listOf(record("v_ground", """{"name":"Main Ground"}"""))
                else -> emptyList()
            }
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, false)
    }

    private class Server : MatchRepository, FixtureRepository {
        val imports = mutableListOf<Boolean>()
        val upserts = mutableListOf<String>()
        override suspend fun getMatches() = listOf(
            AdminMatch(
                "c_draft", sportId = "s_cricket", sport = "Cricket", stage = "Semi-final 1", dayNumber = 1, venueName = "Main Ground",
                teamA = "TIET Patiala", teamB = "PEC Chandigarh", kickoffAtMillis = 1_802_959_200_000L, published = false, status = MatchStatus.UPCOMING,
            ),
            AdminMatch(
                "h_final", sportId = "s_chess", sport = "Chess", stage = "Chess Final", dayNumber = 1, venueName = "Hall",
                teamA = "Grandmasters", teamB = "Rooks", kickoffAtMillis = 1_802_959_200_000L, status = MatchStatus.UPCOMING,
            ),
        )
        override suspend fun upsert(id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertFixtureResult {
            upserts += id
            return UpsertFixtureResult(id, created = true, changed = true)
        }
        override suspend fun import(rows: List<Map<String, JsonElement>>, dryRun: Boolean, platform: AdminPlatform): ImportResult {
            imports += dryRun
            return ImportResult(dryRun, true, !dryRun, rows.map { ImportRow((it["id"] as JsonPrimitive).content, "create", null, null, null) })
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.show(session: UserSession, server: Server, pickCsv: (suspend () -> String?)? = null) {
        val fixtures = FixturesStore(server)
        val catalog = CatalogStore(Catalog(), AdminPlatform.DESKTOP)
        val edits = FixtureEditStore(server, AdminPlatform.DESKTOP, onChanged = { fixtures.refresh() })
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.EXPANDED) {
                    ScheduleScreen(fixtures, catalog, edits, desktop = true, session = session, pickCsv = pickCsv)
                }
            }
        }
        waitForIdle()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.click(text: String) {
        onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private val coordinator = UserSession("u1", role = AdminRole.COORDINATOR, assignedSportIds = listOf("s_cricket"))
    private val owner = UserSession("o1", role = AdminRole.OWNER)

    @Test
    fun aCoordinatorSeesOnlyTheirSportsDraftsByDayAndPicksOnlyTheirEventsAndTeams() = runComposeUiTest {
        show(coordinator, Server())
        onNodeWithText("Cricket · you coordinate this sport").assertExists()
        onNodeWithText("DAY 1 · THU 18 FEB").assertExists()
        onNodeWithText("Semi-final 1", substring = true).assertExists()
        onNodeWithText("draft", substring = true).assertExists()
        onNodeWithText("Chess Final", substring = true).assertDoesNotExist()

        click("New match")
        // The event dropdown offers the coordinator's event only.
        onNode(androidx.compose.ui.test.hasContentDescription("Event *")).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("Cricket Cup").assertExists()
        onNodeWithText("Chess Open").assertDoesNotExist()
        onNodeWithText("Cricket Cup").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNode(androidx.compose.ui.test.hasContentDescription("Team A *")).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("TIET Patiala").assertExists()
        onNodeWithText("PEC Chandigarh").assertExists()
        onNodeWithText("Grandmasters").assertDoesNotExist()
    }

    @Test
    fun theOwnerSeesEverySportsMatches() = runComposeUiTest {
        show(owner, Server())
        onNodeWithText("Chess Final", substring = true).assertExists()
        onNodeWithText("Semi-final 1", substring = true).assertExists()
    }

    @Test
    fun anImportCannotBeCommittedBeforeAValidDryRunAndNeedsConfirming() = runComposeUiTest {
        val server = Server()
        show(owner, server, pickCsv = { null })
        click("Import CSV")
        onNode(hasSetTextAction()).performTextReplacement(
            "id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage\nm_final,ev_cricket,team_tiet,team_pec,v_ground,2,2027-02-19,18:00,Final",
        )
        waitForIdle()
        // Nothing checked yet: there is no commit button, and nothing was sent.
        onNode(hasText("Import 1 fixtures")).assertDoesNotExist()
        assertEquals(emptyList(), server.imports)
        click("Check with the server")
        onNodeWithText("Every row is valid", substring = true).assertExists()
        assertEquals(listOf(true), server.imports)
        // Editing the CSV forgets the dry run, so the commit is gone again.
        onNode(hasSetTextAction()).performTextReplacement("id,eventId\nx,y")
        waitForIdle()
        onNode(hasText("Import 1 fixtures")).assertDoesNotExist()
        onNode(hasSetTextAction()).performTextReplacement(
            "id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage\nm_final,ev_cricket,team_tiet,team_pec,v_ground,2,2027-02-19,18:00,Final",
        )
        click("Check with the server")
        onNode(hasText("Import 1 fixtures") and isEnabled()).assertExists()
        click("Import 1 fixtures")
        // The confirmation dialog stands between the dry run and the write.
        assertEquals(listOf(true, true), server.imports)
        click("Confirm")
        assertEquals(listOf(true, true, false), server.imports)
        onNodeWithText("Imported 1 fixtures.").assertExists()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.pick(field: String, option: String) {
        onNode(androidx.compose.ui.test.hasContentDescription(field)).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        // The chosen value may already show in another field, so take the menu item, the last match.
        onAllNodesWithText(option).onLast().performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    @Test
    fun anEventWithNoTeamsSaysSo() = runComposeUiTest {
        show(coordinator, Server())
        click("New match")
        pick("Event *", "Empty Event")
        assertEquals(2, onAllNodesWithText("This event has no teams yet", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun theSameTeamTwiceIsRefusedOnTheForm() = runComposeUiTest {
        show(coordinator, Server())
        click("New match")
        pick("Event *", "Cricket Cup")
        pick("Team A *", "TIET Patiala")
        pick("Team B *", "TIET Patiala")
        click("Save match")
        onNodeWithText("Pick two different teams.").assertExists()
    }

    @Test
    fun aSportFilterNeverTurnsAnEditIntoANewMatch() = runComposeUiTest {
        show(owner, Server())
        onNode(hasText("Semi-final 1", substring = true) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNode(hasSetTextAction() and hasText("Semi-final 1")).assertExists()
        // The open match is filtered out of the list; the form must stay on it, not become a blank new match.
        click("Chess")
        onNode(hasSetTextAction() and hasText("Semi-final 1")).assertExists()
    }

    @Test
    fun onCompactWidthsScheduleIsOpenedFromMatchesNotTheBottomBar() = androidx.compose.ui.test.runDesktopComposeUiTest(400, 800) {
        setContent {
            UrjaAdminTheme { com.khetantechnologies.urjaadmin.ui.shell.AppShell(owner, desktop = false) }
        }
        waitForIdle()
        // One "Schedule": Matches' action. A bottom-bar item would make two.
        assertEquals(1, onAllNodes(hasText("Schedule")).fetchSemanticsNodes().size)
        click("Schedule")
        onNodeWithText("Schedule arrives in a later release.").assertExists()
    }

    @Test
    fun aStaleImportDiffIsGoneAfterLeavingAndReturning() = runComposeUiTest {
        show(owner, Server(), pickCsv = { null })
        click("Import CSV")
        onNode(hasSetTextAction()).performTextReplacement(
            "id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage\nm_final,ev_cricket,team_tiet,team_pec,v_ground,2,2027-02-19,18:00,Final",
        )
        click("Check with the server")
        onNodeWithText("Every row is valid", substring = true).assertExists()
        click("Cancel")
        click("Import CSV")
        onNodeWithText("Every row is valid", substring = true).assertDoesNotExist()
        onNode(hasText("Import 1 fixtures")).assertDoesNotExist()
    }

    @Test
    fun aTooLargeCsvFileSaysSo() = runComposeUiTest {
        show(owner, Server(), pickCsv = { throw com.khetantechnologies.urjaadmin.fixtures.CsvFileTooLargeException() })
        click("Import CSV")
        click("Choose CSV file…")
        onNodeWithText("too large", substring = true).assertExists()
    }

    @Test
    fun theDropdownReadsItsChosenValueOrPlaceholder() = runComposeUiTest {
        show(coordinator, Server())
        click("New match")
        val event = androidx.compose.ui.test.hasContentDescription("Event *")
        onNode(event).assert(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Select…"))
        pick("Event *", "Cricket Cup")
        onNode(event).assert(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Cricket Cup"))
    }

    @Test
    fun aNewMatchStartsWithABlankFestDayAndCannotSaveWithoutOne() = runComposeUiTest {
        val server = Server()
        show(coordinator, server)
        click("New match")
        click("Save match")
        onNodeWithText("Enter a day from 1 to 30.").assertExists()
        assertEquals(emptyList(), server.upserts)
    }
}
