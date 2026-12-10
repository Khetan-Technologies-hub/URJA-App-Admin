package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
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
import com.khetantechnologies.urjaadmin.ui.content.CatalogScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Fact check (ticket #14): a second organiser checks a legend another organiser wrote. */
@OptIn(ExperimentalTestApi::class)
class FactCheckUiTest {
    private class Server : CatalogRepository {
        var checkedBy: String? = null
        val checks = mutableListOf<Pair<String, Int>>()
        override suspend fun listCatalog() = CatalogKind.entries.filter { !it.isContent }.associateWith { emptyList<CatalogRecord>() }
        override suspend fun listContent(): Map<CatalogKind, List<CatalogRecord>> {
            val data = mutableMapOf<String, JsonElement>(
                "name" to JsonPrimitive("Dhyan Chand"), "sport" to JsonPrimitive("Hockey"), "headline" to JsonPrimitive("The Wizard"),
                "contentEditedBy" to JsonPrimitive("u-editor"), "published" to JsonPrimitive(false), "contentVersion" to JsonPrimitive(3),
            )
            checkedBy?.let { data["factCheckedBy"] = JsonPrimitive(it) }
            return CatalogKind.entries.filter { it.isContent }.associateWith { kind ->
                if (kind == CatalogKind.LEGENDS) listOf(CatalogRecord("leg_dc", JsonObject(data))) else emptyList()
            }
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, true)
        override suspend fun factCheck(kind: CatalogKind, id: String, contentVersion: Int, platform: AdminPlatform): String {
            checks += id to contentVersion
            checkedBy = "u-checker"
            return "u-checker"
        }
    }

    @Test
    fun aSecondPersonMarksALegendFactChecked() = runComposeUiTest {
        val server = Server()
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CatalogScreen(CatalogKind.LEGENDS, CatalogStore(server, AdminPlatform.DESKTOP), desktop = true, location = null, userId = "u-checker")
                }
            }
        }
        waitForIdle()
        onNodeWithText("Dhyan Chand").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("Not fact-checked yet", substring = true).assertExists()
        onNode(hasScrollAction()).performScrollToNode(hasText("Mark as fact-checked"))
        onNode(hasText("Mark as fact-checked") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("Marked leg_dc as fact-checked", substring = true).assertExists()
        onNodeWithText("Fact-checked. It can be published.").assertExists()
        assertEquals(listOf("leg_dc" to 3), server.checks)
    }

    @Test
    fun theCheckWaitsWhileTheFormHasUnsavedEdits() = runComposeUiTest {
        val server = Server()
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CatalogScreen(CatalogKind.LEGENDS, CatalogStore(server, AdminPlatform.DESKTOP), desktop = true, location = null, userId = "u-checker")
                }
            }
        }
        waitForIdle()
        onNodeWithText("Dhyan Chand").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNode(hasSetTextAction() and hasText("The Wizard")).performTextReplacement("The Wizard of Hockey")
        waitForIdle()
        onNode(hasScrollAction()).performScrollToNode(hasText("Mark as fact-checked"))
        onNodeWithText("Save or discard your changes first", substring = true).assertExists()
        onNode(hasText("Mark as fact-checked") and hasClickAction()).assertIsNotEnabled()
        assertEquals(emptyList(), server.checks)
    }
}
