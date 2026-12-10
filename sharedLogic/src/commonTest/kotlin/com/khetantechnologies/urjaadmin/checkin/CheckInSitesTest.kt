package com.khetantechnologies.urjaadmin.checkin

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Check-in sites (#13): the shared #85 range rule, venue helpers and the store. */
class CheckInSitesTest {
    private val valid = SiteDraft("30.3564", "76.3647", "150", "20")

    @Test
    fun theRuleBlocksEverythingOutsideTheRanges() {
        assertTrue(validateSite(AdminRole.ORGANISER, valid).isEmpty())
        assertTrue(validateSite(AdminRole.OWNER, SiteDraft("-90", "180", "25", "0")).isEmpty())
        assertTrue(validateSite(AdminRole.OWNER, SiteDraft("90", "-180", "2000", "480")).isEmpty())
        assertEquals(listOf(SiteBlockReason.LAT_INVALID), validateSite(AdminRole.OWNER, valid.copy(lat = "90.1")))
        assertEquals(listOf(SiteBlockReason.LNG_INVALID), validateSite(AdminRole.OWNER, valid.copy(lng = "abc")))
        assertEquals(listOf(SiteBlockReason.RADIUS_INVALID), validateSite(AdminRole.OWNER, valid.copy(radiusMeters = "24")))
        assertEquals(listOf(SiteBlockReason.RADIUS_INVALID), validateSite(AdminRole.OWNER, valid.copy(radiusMeters = "2001")))
        assertEquals(listOf(SiteBlockReason.RADIUS_INVALID), validateSite(AdminRole.OWNER, valid.copy(radiusMeters = "100.5")))
        assertEquals(listOf(SiteBlockReason.STAY_INVALID), validateSite(AdminRole.OWNER, valid.copy(minStayMinutes = "481")))
        assertEquals(listOf(SiteBlockReason.STAY_INVALID), validateSite(AdminRole.OWNER, valid.copy(minStayMinutes = "-1")))
        assertEquals(listOf(SiteBlockReason.NOT_ALLOWED), validateSite(AdminRole.SCORER, valid))
        assertEquals(CheckInSite("hockey", 30.3564, 76.3647, 150, 20), valid.toSite("hockey"))
        assertNull(valid.copy(radiusMeters = "").toSite("hockey"))
    }

    @Test
    fun venuesComeFromTheCatalogueAndASportOnSeveralVenuesIsFlagged() {
        fun venue(id: String, name: String, lat: Double?) = CatalogRecord(id, buildJsonObject {
            put("name", name)
            if (lat != null) { put("lat", lat); put("lng", 76.0) }
        })
        fun event(id: String, sport: String, venue: String) = CatalogRecord(id, buildJsonObject {
            put("sportId", JsonPrimitive(sport)); put("venueId", JsonPrimitive(venue))
        })
        val catalog = CatalogState(
            records = mapOf(
                CatalogKind.VENUES to listOf(venue("v_turf", "Turf", 30.1), venue("v_main", "Main", 30.2), venue("v_none", "No coords", null)),
                CatalogKind.EVENTS to listOf(event("e1", "hockey", "v_turf"), event("e2", "hockey", "v_main"), event("e3", "chess", "v_main")),
            ),
        )
        assertEquals(listOf("Main", "Turf"), venueOptions(catalog).map { it.name })
        assertEquals(2, venuesForSport(catalog, "hockey").size)
        assertEquals(listOf("v_main"), venuesForSport(catalog, "chess").map { it.id })
        assertTrue(mapLink(30.1, 76.0).contains("query=30.1,76.0"))
    }

    private class FakeRepo(var fail: Boolean = false) : CheckInSitesRepository {
        val saved = mutableListOf<CheckInSite>()
        override suspend fun list() = listOf(CheckInSite("cricket", 30.0, 76.0, 100, 0, isSample = true, active = false))
        override suspend fun save(site: CheckInSite, platform: AdminPlatform): CheckInSite {
            if (fail) throw AdminCallException(AdminCallError.INVALID_INPUT, "radiusMeters must be…", field = "radiusMeters")
            saved += site
            return site
        }
    }

    @Test
    fun theStoreSendsOnlyValidSitesAndShowsWhatTheServerConfirmed() = runTest {
        val repo = FakeRepo()
        val store = CheckInSitesStore(repo, AdminPlatform.DESKTOP, nowMillis = { 7L })
        store.refresh()
        assertEquals(true, store.state.value.sites.getValue("cricket").isSample)

        assertIs<SiteSaveOutcome.Blocked>(store.save(AdminRole.ORGANISER, "hockey", valid.copy(radiusMeters = "5")))
        assertTrue(repo.saved.isEmpty())

        assertIs<SiteSaveOutcome.Saved>(store.save(AdminRole.ORGANISER, "hockey", valid))
        assertEquals(150, store.state.value.sites.getValue("hockey").radiusMeters)
        assertEquals("hockey" to 7L, store.state.value.lastSaved)

        repo.fail = true
        assertIs<SiteSaveOutcome.Failed>(store.save(AdminRole.ORGANISER, "hockey", valid.copy(radiusMeters = "300")))
        assertEquals(150, store.state.value.sites.getValue("hockey").radiusMeters, "a refused save changes nothing")
        assertEquals(AdminCallError.INVALID_INPUT, store.state.value.saveError)
        assertEquals("hockey", store.state.value.saveErrorSportId, "the error belongs to the sport that failed")
        assertNull(store.state.value.lastSaved, "an earlier confirmation doesn't stand for a failed save")

        // Refreshing shows what the server holds and settles the failed save's error.
        store.refresh()
        assertNull(store.state.value.saveError)
        assertNull(store.state.value.saveErrorSportId)

        repo.fail = false
        assertIs<SiteSaveOutcome.Saved>(store.save(AdminRole.ORGANISER, "cricket", valid))
        assertNull(store.state.value.saveError)
        assertNull(store.state.value.saveErrorSportId)
    }

    @Test
    fun aNewSiteStartsFromTheSharedDefaults() {
        assertEquals(SiteDraft(radiusMeters = "150", minStayMinutes = "20"), SiteDraft.NEW)
        assertTrue(validateSite(AdminRole.ORGANISER, SiteDraft.NEW.copy(lat = "30.35", lng = "76.36")).isEmpty())
    }
}
