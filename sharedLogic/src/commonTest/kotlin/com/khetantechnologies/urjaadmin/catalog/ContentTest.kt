package com.khetantechnologies.urjaadmin.catalog

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.navigation.ContentPage
import com.khetantechnologies.urjaadmin.navigation.visibleContentPages
import com.khetantechnologies.urjaadmin.model.AdminRole
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fest settings and editorial content (ticket #14). */
class ContentTest {
    private val known = CatalogKind.entries.associateWith { emptySet<String>() } + (CatalogKind.SPORTS to setOf("kabaddi"))

    private fun reasons(kind: CatalogKind, raw: Map<String, String>, id: String? = null) =
        CatalogForm.validate(kind, CatalogForm.defaults(kind) + raw, known, id).associate { it.field to it.reason }

    private val fest = mapOf(
        "editionLabel" to "11TH EDITION • TIET",
        "hostInstitution" to "TIET Patiala",
        "festStartAt" to "2027-02-18T18:00:00+05:30",
        "festEndAt" to "2027-02-22T23:59:59+05:30",
        "days" to "1 | 2027-02-18 | AADI\n2 | 2027-02-19 | virasat",
    )

    @Test
    fun everyContentKindHasAnOrganiserPage() {
        CatalogKind.entries.filter { it.isContent }.forEach { kind ->
            assertTrue(kind.factChecked, "$kind is fact-checked")
            assertTrue(kind.page in visibleContentPages(AdminRole.ORGANISER), "$kind page visible")
            assertEquals(kind, CatalogKind.forPage(kind.page))
        }
        assertTrue(ContentPage.FEST_SETTINGS !in visibleContentPages(AdminRole.SCORER))
    }

    @Test
    fun festSettingsCheckDaysWindowAndVersion() {
        assertEquals(emptyMap(), reasons(CatalogKind.FEST_CONFIG, fest, id = "current"))
        assertEquals(FieldBlockReason.NOT_AN_ALLOWED_ID, reasons(CatalogKind.FEST_CONFIG, fest, id = "next")["id"])
        assertEquals(FieldBlockReason.ENDS_BEFORE_START, reasons(CatalogKind.FEST_CONFIG, fest + ("festEndAt" to "2027-02-17T00:00:00+05:30"))["festEndAt"])
        assertEquals(FieldBlockReason.BAD_DAY, reasons(CatalogKind.FEST_CONFIG, fest + ("days" to "2 | 2027-02-18 | AADI"))["days"])
        assertEquals(FieldBlockReason.BAD_DAY, reasons(CatalogKind.FEST_CONFIG, fest + ("days" to "1 | 18 Feb | AADI"))["days"])
        assertEquals(FieldBlockReason.BAD_DAY, reasons(CatalogKind.FEST_CONFIG, fest + ("days" to "1 | 2027-02-18 | MODERN"))["days"])
        assertEquals(FieldBlockReason.PATTERN, reasons(CatalogKind.FEST_CONFIG, fest + ("minAppVersion.ios" to "v1"))["minAppVersion.ios"])
    }

    @Test
    fun festSettingsPayloadFoldsVersionsAndDays() {
        val payload = CatalogForm.payload(CatalogKind.FEST_CONFIG, CatalogForm.defaults(CatalogKind.FEST_CONFIG) + fest + ("minAppVersion.android" to "1.4.0"), null)
        assertEquals(JsonObject(mapOf("android" to JsonPrimitive("1.4.0"))), payload["minAppVersion"])
        val days = payload["days"] as JsonArray
        assertEquals("""{"dayNumber":2,"date":"2027-02-19","era":"VIRASAT"}""", days[1].toString())
        // Round trip through a stored record.
        val record = CatalogRecord("current", JsonObject(payload))
        val raw = CatalogForm.toRaw(CatalogKind.FEST_CONFIG, record)
        assertEquals("1 | 2027-02-18 | AADI\n2 | 2027-02-19 | VIRASAT", raw["days"])
        assertEquals("1.4.0", raw["minAppVersion.android"])
        // Clearing both versions sends null.
        val cleared = CatalogForm.payload(CatalogKind.FEST_CONFIG, raw + ("minAppVersion.android" to ""), raw)
        assertEquals(mapOf<String, JsonElement>("minAppVersion" to JsonNull), cleared)
    }

    @Test
    fun eraCardsAndHeritageFollowTheServerRules() {
        val era = mapOf("heroTitle" to "Opening\nCeremony", "primaryCta" to "TICKET")
        assertEquals(emptyMap(), reasons(CatalogKind.ERA_CONTENT, era, id = "aadi"))
        assertEquals(FieldBlockReason.NOT_AN_ALLOWED_ID, reasons(CatalogKind.ERA_CONTENT, era, id = "modern")["id"])
        assertEquals(FieldBlockReason.HERO_TEXT_WITH_MATCH, reasons(CatalogKind.ERA_CONTENT, era + ("heroMatchId" to "m1") + ("heroVenueText" to "Ground"))["heroVenueText"])
        assertEquals(FieldBlockReason.BAD_KEY_MOMENT, reasons(CatalogKind.ERA_CONTENT, era + ("keyMoments" to "A label that is far too long | torch"))["keyMoments"])
        val keyMoments = CatalogForm.payload(CatalogKind.ERA_CONTENT, CatalogForm.defaults(CatalogKind.ERA_CONTENT) + era + ("keyMoments" to "Torch relay | torch"), null)["keyMoments"]
        assertEquals("""[{"label":"Torch relay","iconKey":"torch"}]""", keyMoments.toString())

        val heritage = mapOf("era" to "AADI", "name" to "Kabaddi", "summary" to "S", "urjaFormatAndRules" to "Two halves", "iconKey" to "kabaddi")
        assertEquals(emptyMap(), reasons(CatalogKind.HERITAGE_SPORTS, heritage + ("linkedSportId" to "kabaddi"), id = "her_kabaddi"))
        assertEquals(FieldBlockReason.NOT_A_CHOICE, reasons(CatalogKind.HERITAGE_SPORTS, heritage + ("era" to "UDAAN"))["era"])
        assertEquals(FieldBlockReason.UNKNOWN_LINK, reasons(CatalogKind.HERITAGE_SPORTS, heritage + ("linkedSportId" to "polo"))["linkedSportId"])
        assertEquals(FieldBlockReason.REQUIRED, reasons(CatalogKind.HERITAGE_SPORTS, heritage - "urjaFormatAndRules")["urjaFormatAndRules"])
    }

    private class FakeServer(var failFactCheck: AdminCallException? = null, var contentFails: Boolean = false) : CatalogRepository {
        val legend = JsonObject(mapOf("name" to JsonPrimitive("Dhyan Chand"), "contentEditedBy" to JsonPrimitive("u-editor")))
        var checkedBy: String? = null
        override suspend fun listCatalog() = CatalogKind.entries.filter { !it.isContent }.associateWith { emptyList<CatalogRecord>() }
        override suspend fun listContent(): Map<CatalogKind, List<CatalogRecord>> {
            if (contentFails) throw AdminCallException(AdminCallError.NOT_FOUND)
            val data = checkedBy?.let { JsonObject(legend + ("factCheckedBy" to JsonPrimitive(it))) } ?: legend
            return CatalogKind.entries.filter { it.isContent }.associateWith { kind ->
                if (kind == CatalogKind.LEGENDS) listOf(CatalogRecord("leg_dc", data)) else emptyList()
            }
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, true)
        override suspend fun factCheck(kind: CatalogKind, id: String, platform: AdminPlatform): String {
            failFactCheck?.let { throw it }
            checkedBy = "u-checker"
            return "u-checker"
        }
    }

    @Test
    fun aFactCheckIsConfirmedByTheServerAndReloads() = runTest {
        val server = FakeServer()
        val store = CatalogStore(server, AdminPlatform.DESKTOP)
        store.refresh()
        val legend = store.state.value.find(CatalogKind.LEGENDS, "leg_dc")!!
        assertEquals("u-editor", legend.contentEditedBy)
        assertEquals(null, legend.factCheckedBy)

        val outcome = store.factCheck(CatalogKind.LEGENDS, "leg_dc")
        assertTrue(assertIs<SaveOutcome.Saved>(outcome).save.factCheck)
        assertEquals("u-checker", store.state.value.find(CatalogKind.LEGENDS, "leg_dc")!!.factCheckedBy)
    }

    @Test
    fun theServersFactCheckRefusalKeepsItsReason() = runTest {
        val server = FakeServer(failFactCheck = AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "Someone else must", serverReason = "SAME_PERSON"))
        val store = CatalogStore(server, AdminPlatform.DESKTOP)
        store.refresh()
        assertEquals(SaveOutcome.Failed(AdminCallError.NOT_ALLOWED_NOW), store.factCheck(CatalogKind.LEGENDS, "leg_dc"))
        assertEquals("SAME_PERSON", store.state.value.saveServerReason)
    }

    @Test
    fun theCatalogueStillLoadsWhenContentIsUnavailable() = runTest {
        val store = CatalogStore(FakeServer(contentFails = true), AdminPlatform.DESKTOP)
        store.refresh()
        val state = store.state.value
        assertTrue(state.loaded)
        assertEquals(null, state.loadError)
        assertEquals(AdminCallError.NOT_FOUND, state.contentLoadError)
    }
}
