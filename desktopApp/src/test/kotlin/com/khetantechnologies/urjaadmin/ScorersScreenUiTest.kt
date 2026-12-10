package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.scorers.Scorer
import com.khetantechnologies.urjaadmin.scorers.ScorerChange
import com.khetantechnologies.urjaadmin.scorers.ScorersRepository
import com.khetantechnologies.urjaadmin.scorers.ScorersStore
import com.khetantechnologies.urjaadmin.ui.content.ScorersScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Scorers per sport (ticket #20): an owner assigns an email that hasn't signed in, then removes it. */
@OptIn(ExperimentalTestApi::class)
class ScorersScreenUiTest {
    private class Sports : CatalogRepository {
        override suspend fun listCatalog() = CatalogKind.entries.associateWith { kind ->
            if (kind == CatalogKind.SPORTS) listOf(CatalogRecord("cricket", JsonObject(mapOf("name" to JsonPrimitive("Cricket"))))) else emptyList()
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, false)
    }

    private class Server : ScorersRepository {
        val pending = mutableMapOf<String, MutableSet<String>>()
        val calls = mutableListOf<Triple<String, String, Boolean>>()
        override suspend fun listScorers() = pending.map { (email, sports) -> Scorer(null, email, null, sports.toList(), null, pending = true) }
        override suspend fun assign(sportId: String, email: String, assign: Boolean, platform: AdminPlatform): ScorerChange {
            calls += Triple(sportId, email, assign)
            val sports = pending.getOrPut(email) { mutableSetOf() }
            if (assign) sports += sportId else sports -= sportId
            if (sports.isEmpty()) pending -= email
            return ScorerChange(email, null, sports.toList(), pending = sports.isNotEmpty(), changed = true)
        }
    }

    @Test
    fun assignAPendingScorerThenRemoveIt() = runComposeUiTest {
        val server = Server()
        val owner = UserSession("u-owner", "owner@x.test", role = AdminRole.OWNER)
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    ScorersScreen(ScorersStore(server, AdminPlatform.DESKTOP), CatalogStore(Sports(), AdminPlatform.DESKTOP), owner)
                }
            }
        }
        waitForIdle()
        onNodeWithText("Cricket").assertExists()
        onNode(hasSetTextAction()).performTextReplacement("Later@X.test")
        onNode(hasText("Assign") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("later@x.test will organise Cricket after their first sign-in", substring = true).assertExists()
        onNodeWithText("Pending · hasn't signed in yet").assertExists()

        onNode(hasText("Remove") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithText("Remove later@x.test from Cricket?").assertExists()
        onAllNodesWithText("Remove").onLast().performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("later@x.test no longer organises Cricket", substring = true).assertExists()
        assertEquals(listOf(Triple("cricket", "later@x.test", true), Triple("cricket", "later@x.test", false)), server.calls)
        onAllNodesWithText("No organisers yet.").onFirst().assertExists()
    }
}
