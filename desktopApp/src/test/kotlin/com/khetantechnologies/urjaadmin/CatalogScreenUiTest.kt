package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.content.CatalogScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Clicks through the catalogue screen (ticket #12) against an in-memory `listCatalog` and
 * `upsertSport`: create a sport, see it confirmed and listed as a draft, then publish it, and see
 * a sample record marked.
 */
@OptIn(ExperimentalTestApi::class)
class CatalogScreenUiTest {
    private class FakeServer : CatalogRepository {
        val sports = linkedMapOf(
            "kabaddi" to JsonObject(
                mapOf(
                    "id" to JsonPrimitive("kabaddi"), "name" to JsonPrimitive("Kabaddi"), "category" to JsonPrimitive("TRADITIONAL"),
                    "eraLink" to JsonPrimitive("AADI"), "iconKey" to JsonPrimitive("kabaddi"), "published" to JsonPrimitive(true),
                    "isSample" to JsonPrimitive(true), "sortOrder" to JsonPrimitive(0),
                ),
            ),
        )
        val sent = mutableListOf<Pair<String, Map<String, JsonElement>>>()

        override suspend fun listCatalog(): Map<CatalogKind, List<CatalogRecord>> =
            CatalogKind.entries.associateWith { kind ->
                if (kind == CatalogKind.SPORTS) sports.map { (id, data) -> CatalogRecord(id, data) } else emptyList()
            }

        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertResult {
            sent += id to fields
            val created = id !in sports
            sports[id] = JsonObject((sports[id] ?: JsonObject(mapOf("id" to JsonPrimitive(id)))) + fields)
            return UpsertResult(id, created, changed = fields.isNotEmpty())
        }
    }

    @Test
    fun createASportThenPublishIt() = runComposeUiTest {
        val server = FakeServer()
        val store = CatalogStore(server, AdminPlatform.DESKTOP)
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CatalogScreen(CatalogKind.SPORTS, store, desktop = true, location = null)
                }
            }
        }
        waitForIdle()
        onNodeWithText("Kabaddi").assertExists()
        onNodeWithText("Sample").assertExists()

        onNodeWithText("New").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        val fields = onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("football") // ID
        fields[1].performTextReplacement("Football") // Name
        onNodeWithText("MODERN").performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithText("UDAAN").performSemanticsAction(SemanticsActions.OnClick)
        fields[2].performTextReplacement("football") // Icon key
        onNode(hasScrollAction()).performScrollToNode(hasText("Save"))
        onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()

        onNodeWithText("Created football", substring = true).assertExists()
        val (id, created) = server.sent.single()
        assertEquals("football", id)
        assertEquals(JsonPrimitive("Football"), created["name"])
        assertEquals(JsonPrimitive(false), created["published"])

        // The editor now edits football: turn on Published and save. Only that field is sent.
        onNode(hasScrollAction()).performScrollToNode(hasText("Published"))
        onAllNodesWithText("Published").onFirst().performSemanticsAction(SemanticsActions.OnClick)
        onNode(hasScrollAction()).performScrollToNode(hasText("Save"))
        onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("Saved football", substring = true).assertExists()
        assertEquals(mapOf<String, JsonElement>("published" to JsonPrimitive(true)), server.sent.last().second)
    }

    private class EventsServer : CatalogRepository {
        private fun event(id: String, name: String, sport: String) = CatalogRecord(
            id, JsonObject(mapOf("id" to JsonPrimitive(id), "name" to JsonPrimitive(name), "sportId" to JsonPrimitive(sport))),
        )
        override suspend fun listCatalog(): Map<CatalogKind, List<CatalogRecord>> = CatalogKind.entries.associateWith { kind ->
            if (kind == CatalogKind.EVENTS) listOf(event("e-kabaddi", "Kabaddi Cup", "kabaddi"), event("e-chess", "Chess Open", "chess")) else emptyList()
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) =
            UpsertResult(id, created = false, changed = true)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.coordinatorOpenedOn(recordId: String) {
        val store = CatalogStore(EventsServer(), AdminPlatform.DESKTOP)
        val coordinator = UserSession("u1", role = AdminRole.COORDINATOR, assignedSportIds = listOf("chess"))
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CatalogScreen(CatalogKind.EVENTS, store, desktop = true, location = null, session = coordinator, openRecordId = recordId)
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun aCoordinatorIsNotOpenedOntoARecordOutsideTheirScope() = runComposeUiTest {
        coordinatorOpenedOn("e-kabaddi")
        onNodeWithText("Chess Open").assertExists() // the catalogue loaded
        onNodeWithText("Kabaddi Cup").assertDoesNotExist()
        onNodeWithText("Save").assertDoesNotExist()
    }

    @Test
    fun aCoordinatorIsOpenedOntoARecordInTheirScope() = runComposeUiTest {
        coordinatorOpenedOn("e-chess")
        onNode(hasScrollAction()).performScrollToNode(hasText("Save"))
        onNodeWithText("Save").assertExists()
    }
}
