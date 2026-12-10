package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.checkin.CheckInSite
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.location.LocationResult
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesRepository
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesStore
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.content.CheckInSitesScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Check-in sites (ticket #13): copy a venue's point, fix an out-of-range radius, save. */
@OptIn(ExperimentalTestApi::class)
class CheckInSitesUiTest {
    private fun record(id: String, vararg fields: Pair<String, Any>) =
        CatalogRecord(id, JsonObject(fields.associate { (key, value) -> key to (if (value is Number) JsonPrimitive(value) else JsonPrimitive(value.toString())) }))

    private inner class Catalogue(private val withChess: Boolean = false, var offline: Boolean = false) : CatalogRepository {
        override suspend fun listCatalog() = if (offline) throw AdminCallException(AdminCallError.OFFLINE, "offline") else mapOf(
            CatalogKind.SPORTS to listOf(record("hockey", "name" to "Hockey")) + if (withChess) listOf(record("chess", "name" to "Chess")) else emptyList(),
            CatalogKind.VENUES to listOf(record("v_turf", "name" to "Turf", "lat" to 30.35, "lng" to 76.36), record("v_main", "name" to "Main", "lat" to 30.4, "lng" to 76.4)),
            CatalogKind.EVENTS to listOf(record("e1", "sportId" to "hockey", "venueId" to "v_turf"), record("e2", "sportId" to "hockey", "venueId" to "v_main")),
        )
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, false)
    }

    private class Server : CheckInSitesRepository {
        val saved = mutableListOf<CheckInSite>()
        var offline = false
        override suspend fun list() = saved.toList()
        override suspend fun save(site: CheckInSite, platform: AdminPlatform): CheckInSite {
            if (offline) throw AdminCallException(AdminCallError.OFFLINE, "offline")
            return site.also { saved += it }
        }
    }

    @Test
    fun copyAVenueFixTheRadiusAndSave() = runComposeUiTest {
        val server = Server()
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CheckInSitesScreen(
                        CheckInSitesStore(server, AdminPlatform.DESKTOP),
                        CatalogStore(Catalogue(), AdminPlatform.DESKTOP),
                        UserSession("u1", "org@x.test", role = AdminRole.ORGANISER),
                        location = null,
                    )
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Hockey").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Not set", substring = true).assertExists()
        onNodeWithText("plays at 2 venues", substring = true).assertExists()

        onNode(hasText("Copy from Turf") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        val fields = onAllNodes(hasSetTextAction())
        fields[2].performTextReplacement("5000")
        onNodeWithText("Radius must be a whole number", substring = true).assertExists()
        onNode(hasText("Save site") and hasClickAction()).assertIsNotEnabled()
        assertEquals(0, server.saved.size)

        fields[2].performTextReplacement("120")
        onNode(hasText("Save site") and hasClickAction()).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Server confirmed", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf(CheckInSite("hockey", 30.35, 76.36, 120, 20)), server.saved)
        onNodeWithText("Check-in opens within 120 m", substring = true).assertExists()
        onNodeWithText("Each sport has one check-in site", substring = true).assertExists()

        // Editing hides the confirmation: it stands for the saved values only.
        fields[2].performTextReplacement("130")
        onNodeWithText("Server confirmed", substring = true).assertDoesNotExist()
        fields[2].performTextReplacement("120")
        onNodeWithText("Server confirmed", substring = true).assertExists()
    }

    @Test
    fun aFailedSaveKeepsTheTypedValuesAndShowsItsErrorOnlyOnItsSport() = runComposeUiTest {
        val server = Server()
        val store = CheckInSitesStore(server, AdminPlatform.DESKTOP)
        val catalog = CatalogStore(Catalogue(withChess = true), AdminPlatform.DESKTOP)
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CheckInSitesScreen(store, catalog, UserSession("u1", "org@x.test", role = AdminRole.ORGANISER), location = null)
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Hockey").fetchSemanticsNodes().isNotEmpty() }
        // Hockey's card comes first: its Copy button and fields are the first ones.
        onAllNodes(hasText("Copy from Turf") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        onAllNodes(hasText("Save site") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Server confirmed", substring = true).fetchSemanticsNodes().isNotEmpty() }

        server.offline = true
        onAllNodes(hasSetTextAction())[2].performTextReplacement("300")
        onAllNodes(hasText("Save site") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Couldn't reach the server", substring = true).fetchSemanticsNodes().isNotEmpty() }

        onAllNodes(hasSetTextAction())[2].assert(hasText("300"))
        onNodeWithText("Server confirmed", substring = true).assertDoesNotExist()
        assertEquals(1, onAllNodesWithText("Couldn't reach the server", substring = true).fetchSemanticsNodes().size, "only Hockey shows the error")
        assertEquals(1, server.saved.size, "only the first save reached the server")

        // The error says to refresh: the button reloads the server's sites and clears it.
        onNode(hasText("Refresh sites") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Couldn't reach the server", substring = true).fetchSemanticsNodes().isEmpty() }
        onAllNodes(hasSetTextAction())[2].assert(hasText("300"))
        onNodeWithText("Server confirmed", substring = true).assertDoesNotExist()
    }

    @Test
    fun myLocationFillsOnlyAPreciseFixAndKeepsItsDecimals() = runComposeUiTest {
        val fixes = ArrayDeque(listOf(
            LocationResult.Found(30.36, 76.37, 1800.0),
            LocationResult.Found(30.35594451234, 76.37138719876, 8.4),
        ))
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CheckInSitesScreen(
                        CheckInSitesStore(Server(), AdminPlatform.ANDROID),
                        CatalogStore(Catalogue(), AdminPlatform.ANDROID),
                        UserSession("u1", "org@x.test", role = AdminRole.ORGANISER),
                        location = CurrentLocationSource { fixes.removeFirst() },
                    )
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Hockey").fetchSemanticsNodes().isNotEmpty() }
        val fields = onAllNodes(hasSetTextAction())

        // A rough fix (approximate location) is refused and fills nothing.
        onNode(hasText("Use my current location") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("only accurate to about 1800 m", substring = true).fetchSemanticsNodes().isNotEmpty() }
        fields[0].assert(hasText(""))

        // A precise fix fills the point, to seven decimal places.
        onNode(hasText("Use my current location") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("accurate to about 9 m", substring = true).fetchSemanticsNodes().isNotEmpty() }
        fields[0].assert(hasText("30.3559445"))
        fields[1].assert(hasText("76.3713872"))
    }

    @Test
    fun retryReloadsTheSportsAfterTheCatalogueFailedToLoad() = runComposeUiTest {
        val catalogue = Catalogue(offline = true)
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CheckInSitesScreen(
                        CheckInSitesStore(Server(), AdminPlatform.ANDROID),
                        CatalogStore(catalogue, AdminPlatform.ANDROID),
                        UserSession("u1", "org@x.test", role = AdminRole.ORGANISER),
                        location = null,
                    )
                }
            }
        }
        // The sites loaded, but the sports didn't: the page says so instead of showing nothing.
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Couldn't load check-in sites", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText("Hockey").assertCountEquals(0)

        catalogue.offline = false
        onNode(hasText("Retry") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Hockey").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Couldn't load check-in sites", substring = true).assertDoesNotExist()
    }

    @Test
    fun aTypedOrCopiedPointClearsTheLastLocationNote() = runComposeUiTest {
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.MEDIUM) {
                    CheckInSitesScreen(
                        CheckInSitesStore(Server(), AdminPlatform.ANDROID),
                        CatalogStore(Catalogue(), AdminPlatform.ANDROID),
                        UserSession("u1", "org@x.test", role = AdminRole.ORGANISER),
                        location = CurrentLocationSource { LocationResult.Found(30.36, 76.37, 100.0) },
                    )
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Hockey").fetchSemanticsNodes().isNotEmpty() }
        val tooRough = "only accurate to about 100 m"

        onNode(hasText("Use my current location") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(tooRough, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasSetTextAction())[0].performTextReplacement("30.3559445")
        onNodeWithText(tooRough, substring = true).assertDoesNotExist()

        onNode(hasText("Use my current location") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(tooRough, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Copy from Turf") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithText(tooRough, substring = true).assertDoesNotExist()
    }
}
