package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.fixtures.FixtureRepository
import com.khetantechnologies.urjaadmin.fixtures.ImportResult
import com.khetantechnologies.urjaadmin.fixtures.ImportRow
import com.khetantechnologies.urjaadmin.fixtures.UpsertFixtureResult
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.ui.content.FixturesAdminScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** Fixtures (ticket #11): create one through the form, then import CSV through a dry run. */
@OptIn(ExperimentalTestApi::class)
class FixturesAdminUiTest {
    private class Catalog : CatalogRepository {
        private fun record(id: String, json: String) = CatalogRecord(id, Json.parseToJsonElement(json).jsonObject)
        override suspend fun listCatalog() = CatalogKind.entries.filter { !it.isContent }.associateWith { kind ->
            when (kind) {
                CatalogKind.EVENTS -> listOf(record("ev_cricket", """{"name":"Cricket Cup","venueId":"v_ground"}"""))
                CatalogKind.TEAMS -> listOf(
                    record("team_tiet", """{"name":"TIET Patiala","shortName":"TIET","eventId":"ev_cricket"}"""),
                    record("team_pec", """{"name":"PEC Chandigarh","shortName":"PEC","eventId":"ev_cricket"}"""),
                )
                CatalogKind.VENUES -> listOf(record("v_ground", """{"name":"Main Ground"}"""))
                else -> emptyList()
            }
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, false)
    }

    private class Server : MatchRepository, FixtureRepository {
        val upserts = mutableListOf<Map<String, JsonElement>>()
        val imports = mutableListOf<Boolean>()
        override suspend fun getMatches() = emptyList<AdminMatch>()
        override suspend fun upsert(id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertFixtureResult {
            upserts += fields
            return UpsertFixtureResult(id, created = true, changed = true)
        }
        override suspend fun import(rows: List<Map<String, JsonElement>>, dryRun: Boolean, platform: AdminPlatform): ImportResult {
            imports += dryRun
            return ImportResult(dryRun, true, !dryRun, rows.map { ImportRow((it["id"] as JsonPrimitive).content, "create", null, null, null) })
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.click(text: String) {
        val matcher = hasText(text) and hasClickAction()
        // Scroll only when the node isn't composed yet (buttons outside the scrolling form are).
        if (onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) onNode(hasScrollAction()).performScrollToNode(matcher)
        onNode(matcher).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    /** The form's text fields in order: id, day, date, time, length, stage (labels sit above them). */
    private fun androidx.compose.ui.test.ComposeUiTest.type(index: Int, value: String) {
        onAllNodes(hasSetTextAction())[index].performTextReplacement(value)
    }

    @Test
    fun createAFixtureThenImportAfterADryRun() = runComposeUiTest {
        val server = Server()
        val fixtures = FixturesStore(server)
        val catalog = CatalogStore(Catalog(), AdminPlatform.DESKTOP)
        val edits = FixtureEditStore(server, AdminPlatform.DESKTOP, onChanged = { fixtures.refresh() })
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    FixturesAdminScreen(fixtures, catalog, edits, desktop = true)
                }
            }
        }
        waitForIdle()
        click("New fixture")
        type(0, "m_semi1")
        click("Cricket Cup")
        // Team A's chips come first, Team B's second.
        onAllNodes(hasText("TIET Patiala") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        // Team B's chips come second; pick PEC there.
        onNode(hasScrollAction()).performScrollToNode(hasText("Team B", substring = true))
        onAllNodes(hasText("PEC Chandigarh") and hasClickAction())[1].performSemanticsAction(SemanticsActions.OnClick)
        type(2, "2027-02-18")
        type(3, "19:30")
        type(5, "Semi-final 1")
        click("Save fixture")
        onNodeWithText("Created m_semi1", substring = true).assertExists()
        val sent = server.upserts.single()
        assertEquals(JsonPrimitive("2027-02-18T19:30:00+05:30"), sent["kickoffAt"])
        assertEquals(JsonPrimitive("v_ground"), sent["venueId"], "the event's venue is pre-filled")

        click("Back to list")
        // A new form doesn't carry the last fixture's "Created" notice.
        click("New fixture")
        onNodeWithText("Created m_semi1", substring = true).assertDoesNotExist()
        click("Back to list")
        click("Import CSV")
        onNode(hasSetTextAction()).performTextReplacement(
            "id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage\nm_final,ev_cricket,team_tiet,team_pec,v_ground,2,2027-02-19,18:00,Final",
        )
        click("Check with the server")
        onNodeWithText("Every row is valid", substring = true).assertExists()
        assertEquals(listOf(true), server.imports)
        click("Import 1 fixtures")
        onNodeWithText("Imported 1 fixtures.").assertExists()
        assertEquals(listOf(true, false), server.imports)
    }
}
