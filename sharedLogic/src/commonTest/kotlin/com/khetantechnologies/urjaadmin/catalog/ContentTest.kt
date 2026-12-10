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

    private fun reasons(kind: CatalogKind, raw: Map<String, String>, id: String? = null, existingId: String? = null) =
        CatalogForm.validate(kind, CatalogForm.defaults(kind) + raw, known, id, existingId).associate { it.field to it.reason }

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
        // The form's own IST entry format works as well as ISO.
        assertEquals(emptyMap(), reasons(CatalogKind.FEST_CONFIG, fest + ("festStartAt" to "2027-02-18 18:00") + ("festEndAt" to "2027-02-22 23:59"), id = "current"))
    }

    @Test
    fun festDaysAreRealConsecutiveDatesInsideTheWindow() {
        // Not a real date.
        assertEquals(FieldBlockReason.BAD_DAY, reasons(CatalogKind.FEST_CONFIG, fest + ("days" to "1 | 2027-02-30 | AADI"))["days"])
        // A gap between days.
        val gap = CatalogForm.validate(CatalogKind.FEST_CONFIG, CatalogForm.defaults(CatalogKind.FEST_CONFIG) + fest + ("days" to "1 | 2027-02-18 | AADI\n2 | 2027-02-20 | VIRASAT"), known)
        assertEquals(listOf(FieldProblem("days", FieldBlockReason.DAYS_NOT_CONSECUTIVE, listOf("2"))), gap)
        // Before the fest starts, and after it ends (IST dates).
        assertEquals(FieldBlockReason.DAY_OUTSIDE_FEST, reasons(CatalogKind.FEST_CONFIG, fest + ("days" to "1 | 2027-02-17 | AADI"))["days"])
        assertEquals(FieldBlockReason.DAY_OUTSIDE_FEST, reasons(CatalogKind.FEST_CONFIG, fest + ("days" to "1 | 2027-02-22 | AADI\n2 | 2027-02-23 | VIRASAT"))["days"])
        // The last day of the window counts, across a month end too.
        assertEquals(emptyMap(), reasons(CatalogKind.FEST_CONFIG, fest + ("days" to "1 | 2027-02-21 | UDAAN\n2 | 2027-02-22 | VIJAY")))
        val monthEnd = fest + ("festStartAt" to "2027-02-27 09:00") + ("festEndAt" to "2027-03-02 22:00") + ("days" to "1 | 2027-02-27 | AADI\n2 | 2027-02-28 | VIRASAT\n3 | 2027-03-01 | UDAAN")
        assertEquals(emptyMap(), reasons(CatalogKind.FEST_CONFIG, monthEnd))
    }

    @Test
    fun aPastEditionsYearEqualsItsId() {
        val edition = mapOf("year" to "2026")
        assertEquals(emptyMap(), reasons(CatalogKind.PAST_EDITIONS, edition, id = "2026"))
        assertEquals(FieldBlockReason.YEAR_NOT_ID, reasons(CatalogKind.PAST_EDITIONS, edition, id = "2025")["year"])
        // Editing an existing edition checks against its ID too.
        assertEquals(FieldBlockReason.YEAR_NOT_ID, reasons(CatalogKind.PAST_EDITIONS, edition, existingId = "2024")["year"])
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
        // Only the field that conflicts is marked.
        val kickoffOnly = reasons(CatalogKind.ERA_CONTENT, era + ("heroMatchId" to "m1") + ("heroKickoffText" to "6 PM"))
        assertEquals(mapOf("heroKickoffText" to FieldBlockReason.HERO_TEXT_WITH_MATCH), kickoffOnly)
        assertEquals(FieldBlockReason.BAD_KEY_MOMENT, reasons(CatalogKind.ERA_CONTENT, era + ("keyMoments" to "A label that is far too long | torch"))["keyMoments"])
        val keyMoments = CatalogForm.payload(CatalogKind.ERA_CONTENT, CatalogForm.defaults(CatalogKind.ERA_CONTENT) + era + ("keyMoments" to "Torch relay | torch"), null)["keyMoments"]
        assertEquals("""[{"label":"Torch relay","iconKey":"torch"}]""", keyMoments.toString())

        val heritage = mapOf("era" to "AADI", "name" to "Kabaddi", "summary" to "S", "urjaFormatAndRules" to "Two halves", "iconKey" to "kabaddi")
        assertEquals(emptyMap(), reasons(CatalogKind.HERITAGE_SPORTS, heritage + ("linkedSportId" to "kabaddi"), id = "her_kabaddi"))
        assertEquals(FieldBlockReason.NOT_A_CHOICE, reasons(CatalogKind.HERITAGE_SPORTS, heritage + ("era" to "UDAAN"))["era"])
        assertEquals(FieldBlockReason.UNKNOWN_LINK, reasons(CatalogKind.HERITAGE_SPORTS, heritage + ("linkedSportId" to "polo"))["linkedSportId"])
        assertEquals(FieldBlockReason.REQUIRED, reasons(CatalogKind.HERITAGE_SPORTS, heritage - "urjaFormatAndRules")["urjaFormatAndRules"])
    }

    /** Like URJA-App#142: a fact check names the `contentVersion` read, and a changed one is `STALE`. */
    private class FakeServer(var failFactCheck: AdminCallException? = null, var contentFails: Boolean = false) : CatalogRepository {
        var headline = "The Wizard"
        var version = 1
        var checkedBy: String? = null
        val checkedVersions = mutableListOf<Int>()
        fun editedByAnotherOrganiser() {
            headline = "The Wizard of Hockey"
            version += 1
            checkedBy = null
        }
        override suspend fun listCatalog() = CatalogKind.entries.filter { !it.isContent }.associateWith { emptyList<CatalogRecord>() }
        override suspend fun listContent(): Map<CatalogKind, List<CatalogRecord>> {
            if (contentFails) throw AdminCallException(AdminCallError.NOT_FOUND)
            val fields = mutableMapOf<String, JsonElement>(
                "name" to JsonPrimitive("Dhyan Chand"),
                "headline" to JsonPrimitive(headline),
                "contentEditedBy" to JsonPrimitive("u-editor"),
                "contentVersion" to JsonPrimitive(version),
            )
            checkedBy?.let { fields["factCheckedBy"] = JsonPrimitive(it) }
            val data = JsonObject(fields)
            return CatalogKind.entries.filter { it.isContent }.associateWith { kind ->
                if (kind == CatalogKind.LEGENDS) listOf(CatalogRecord("leg_dc", data)) else emptyList()
            }
        }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform) = UpsertResult(id, false, true)
        override suspend fun factCheck(kind: CatalogKind, id: String, contentVersion: Int, platform: AdminPlatform): String {
            failFactCheck?.let { throw it }
            checkedVersions += contentVersion
            if (contentVersion != version) throw AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "This content has changed since you read it.", serverReason = "STALE")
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
        assertEquals(1, legend.contentVersion)

        val outcome = store.factCheck(CatalogKind.LEGENDS, "leg_dc")
        assertTrue(assertIs<SaveOutcome.Saved>(outcome).save.factCheck)
        assertEquals("u-checker", store.state.value.find(CatalogKind.LEGENDS, "leg_dc")!!.factCheckedBy)
        // The check named the version this device had loaded.
        assertEquals(listOf(1), server.checkedVersions)
    }

    @Test
    fun aStaleFactCheckIsRefusedAndTheNewerVersionLoads() = runTest {
        val server = FakeServer()
        val store = CatalogStore(server, AdminPlatform.DESKTOP)
        store.refresh()
        server.editedByAnotherOrganiser()

        assertEquals(SaveOutcome.Failed(AdminCallError.NOT_ALLOWED_NOW), store.factCheck(CatalogKind.LEGENDS, "leg_dc"))
        assertEquals("STALE", store.state.value.saveServerReason)
        // Reloaded after the refusal, so the checker now reads version 2's text.
        val reloaded = store.state.value.find(CatalogKind.LEGENDS, "leg_dc")!!
        assertEquals(2, reloaded.contentVersion)
        assertEquals("The Wizard of Hockey", reloaded.text("headline"))
        assertTrue(assertIs<SaveOutcome.Saved>(store.factCheck(CatalogKind.LEGENDS, "leg_dc")).save.factCheck)
        assertEquals(listOf(1, 2), server.checkedVersions)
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

    @Test
    fun theSampleCheckListsEverySampleRecordAndNeverClearsWhenSomethingFailedToLoad() {
        fun record(id: String, sample: Boolean) = CatalogRecord(id, JsonObject(mapOf("isSample" to JsonPrimitive(sample))))
        val records = mapOf(
            CatalogKind.SPORTS to listOf(record("kabaddi", true), record("chess", false)),
            CatalogKind.LEGENDS to listOf(record("leg_padukone", true), record("leg_dhyanchand", true)),
            CatalogKind.FEST_CONFIG to listOf(record("current", false)),
        )
        val check = CatalogState(records = records, updatedMillis = 1L).sampleCheck()
        assertTrue(check.complete)
        assertEquals(
            listOf(CatalogKind.SPORTS to "kabaddi", CatalogKind.LEGENDS to "leg_dhyanchand", CatalogKind.LEGENDS to "leg_padukone"),
            check.records.map { it.kind to it.record.id },
        )
        assertTrue(!check.clear)

        val none = mapOf(CatalogKind.SPORTS to listOf(record("chess", false)))
        assertTrue(CatalogState(records = none, updatedMillis = 1L).sampleCheck().clear)
        // Not loaded, or content failed: an empty list isn't "clear".
        assertTrue(!CatalogState().sampleCheck().clear)
        assertTrue(!CatalogState(records = none, updatedMillis = 1L, contentLoadError = AdminCallError.NOT_FOUND).sampleCheck().clear)
        assertTrue(!CatalogState(records = none, updatedMillis = 1L, loadError = AdminCallError.OFFLINE).sampleCheck().clear)
    }
}
