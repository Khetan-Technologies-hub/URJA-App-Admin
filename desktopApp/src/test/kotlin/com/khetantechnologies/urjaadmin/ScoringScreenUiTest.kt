package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinition
import com.khetantechnologies.urjaadmin.scoring.ScoringPresets
import com.khetantechnologies.urjaadmin.ui.content.ScoringScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Scoring setup (ticket #19): copy the cricket preset onto a sport, try it in the preview, save. */
@OptIn(ExperimentalTestApi::class)
class ScoringScreenUiTest {
    private class FakeServer : CatalogRepository {
        var cricket = JsonObject(mapOf("id" to JsonPrimitive("cricket"), "name" to JsonPrimitive("Cricket")))
        val sent = mutableListOf<Map<String, JsonElement>>()
        override suspend fun listCatalog() = CatalogKind.entries.associateWith { kind ->
            if (kind == CatalogKind.SPORTS) listOf(CatalogRecord("cricket", cricket)) else emptyList()
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertResult {
            sent += fields
            cricket = JsonObject(cricket + fields)
            return UpsertResult(id, created = false, changed = true)
        }
    }

    /** Clicks the first (or, with [last], the last) node showing exactly [text] that can be clicked. */
    private fun androidx.compose.ui.test.ComposeUiTest.click(text: String, last: Boolean = false) {
        val matcher = hasText(text) and hasClickAction()
        onNode(hasScrollAction()).performScrollToNode(matcher)
        val nodes = onAllNodes(matcher)
        (if (last) nodes.onLast() else nodes.onFirst()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    @Test
    fun copyAPresetTryItAndSave() = runComposeUiTest {
        val server = FakeServer()
        val store = CatalogStore(server, AdminPlatform.DESKTOP)
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) { ScoringScreen(store) }
            }
        }
        waitForIdle()
        onNodeWithText("Not set up").assertExists()
        onNodeWithText("Cricket").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()

        click("cricket") // the preset chip
        // The preview's buttons come after the editor's fields of the same text.
        click("6", last = true)
        click("Wicket", last = true)
        onNode(hasText("6/1 (0.2)")).assertExists()
        click("Undo")
        onNode(hasText("6/0 (0.1)")).assertExists()

        click("Save scoring")
        onNodeWithText("Saved Cricket's scoring", substring = true).assertExists()
        assertEquals(ScoringPresets.all.getValue("cricket"), ScoringDefinition.fromJson(server.sent.single()["scoring"]))
    }
}
