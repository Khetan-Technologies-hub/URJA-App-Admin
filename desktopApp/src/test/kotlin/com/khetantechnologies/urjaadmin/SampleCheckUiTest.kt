package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.ui.content.SampleCheckScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** The sample-content check (ticket #14, spec §6.1 step 8). */
@OptIn(ExperimentalTestApi::class)
class SampleCheckUiTest {
    private class Server(val sampleLegend: Boolean, val contentFails: Boolean = false) : CatalogRepository {
        override suspend fun listCatalog() = CatalogKind.entries.filter { !it.isContent }.associateWith { kind ->
            if (kind == CatalogKind.SPORTS) listOf(record("chess", "Chess", sample = false)) else emptyList()
        }
        override suspend fun listContent(): Map<CatalogKind, List<CatalogRecord>> {
            if (contentFails) throw AdminCallException(AdminCallError.NOT_FOUND)
            return CatalogKind.entries.filter { it.isContent }.associateWith { kind ->
                if (kind == CatalogKind.LEGENDS) listOf(record("leg_dc", "Dhyan Chand", sampleLegend)) else emptyList()
            }
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, true)

        private fun record(id: String, name: String, sample: Boolean) =
            CatalogRecord(id, JsonObject(mapOf("name" to JsonPrimitive(name), "isSample" to JsonPrimitive(sample))))
    }

    private fun show(server: Server, onOpen: (CatalogKind, String) -> Unit = { _, _ -> }): @Composable () -> Unit {
        val store = CatalogStore(server, AdminPlatform.DESKTOP)
        return {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    SampleCheckScreen(store, onOpen)
                }
            }
        }
    }

    @Test
    fun aSampleRecordIsListedAndOpensItsEditor() = runComposeUiTest {
        val opened = mutableListOf<Pair<CatalogKind, String>>()
        setContent(show(Server(sampleLegend = true)) { kind, id -> opened += kind to id })
        waitForIdle()
        onNodeWithText("Still marked as sample: 1", substring = true).assertExists()
        onNodeWithText("Legends · 1").assertExists()
        onNodeWithText("Chess").assertDoesNotExist()
        onNodeWithText("Dhyan Chand").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(CatalogKind.LEGENDS to "leg_dc"), opened)
    }

    @Test
    fun noSampleLeftIsClear() = runComposeUiTest {
        setContent(show(Server(sampleLegend = false)))
        waitForIdle()
        onNodeWithText("No sample content left", substring = true).assertExists()
    }

    @Test
    fun contentThatDidNotLoadIsNeverShownAsClear() = runComposeUiTest {
        setContent(show(Server(sampleLegend = false, contentFails = true)))
        waitForIdle()
        onNodeWithText("may be incomplete", substring = true).assertExists()
        onNodeWithText("No sample content left", substring = true).assertDoesNotExist()
    }
}
