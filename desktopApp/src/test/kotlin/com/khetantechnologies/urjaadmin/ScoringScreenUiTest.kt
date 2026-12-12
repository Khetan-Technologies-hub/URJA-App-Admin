package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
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
import com.khetantechnologies.urjaadmin.scoring.ScoringEffect
import com.khetantechnologies.urjaadmin.scoring.ScoringStarts
import com.khetantechnologies.urjaadmin.ui.content.ScoringScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Scoring setup (ticket #19, presets removed by #43): a sport starts blank; build its buttons and save. */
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

    private fun ComposeUiTest.openCricket(server: FakeServer): CatalogStore {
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
        return store
    }

    @Test
    fun buildButtonsTryItAndSave() = runComposeUiTest {
        val server = FakeServer()
        openCricket(server)

        click("Add button")
        click("Save scoring")
        onNodeWithText("Saved Cricket's scoring", substring = true).assertExists()
        val saved = ScoringDefinition.fromJson(server.sent.single()["scoring"])!!
        assertEquals(ScoringStarts.BLANK.counters, saved.counters)
        assertEquals(listOf("button1"), saved.buttons.map { it.id })
        assertEquals(listOf(ScoringEffect("points", 1)), saved.buttons.single().effects)
    }

    @Test
    fun aBlankSportCannotBeSavedAndOffersNoPresets() = runComposeUiTest {
        val server = FakeServer()
        openCricket(server)

        onNodeWithText("Start from a preset").assertDoesNotExist()
        onNodeWithText("football").assertDoesNotExist()
        click("Save scoring")
        onNodeWithText("Fix the problems listed, then save.", substring = true).assertExists()
        assertEquals(emptyList(), server.sent)
    }
}
