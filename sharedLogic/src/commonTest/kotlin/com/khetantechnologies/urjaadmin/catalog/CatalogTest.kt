package com.khetantechnologies.urjaadmin.catalog

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.repository.FirebaseIdTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The catalogue (ticket #12): shared rules, payloads, the callables and the use case. */
class CatalogTest {
    private val known = mapOf(
        CatalogKind.SPORTS to setOf("cricket"),
        CatalogKind.VENUES to setOf("v_ground"),
        CatalogKind.EVENTS to setOf("ev_cricket"),
        CatalogKind.COLLEGES to setOf("col_tiet", "col_pec"),
        CatalogKind.TEAMS to emptySet(),
    )

    private fun reasons(kind: CatalogKind, raw: Map<String, String>, id: String? = null) =
        CatalogForm.validate(kind, CatalogForm.defaults(kind) + raw, known, id).associate { it.field to it.reason }

    private val sport = mapOf("name" to "Cricket", "category" to "MODERN", "eraLink" to "UDAAN", "iconKey" to "cricket")
    private val event = mapOf(
        "name" to "Cricket Cup", "sportId" to "cricket", "category" to "MODERN", "eraLink" to "UDAAN",
        "minTeamSize" to "11", "maxTeamSize" to "15", "venueId" to "v_ground", "maxSlots" to "8",
    )
    private val venue = mapOf("name" to "Main Ground", "lat" to "30.3564", "lng" to "76.3647", "addressText" to "TIET campus", "capacity" to "5000")

    // ---- Rules ----

    @Test
    fun aCompleteRecordOfEachKindIsValid() {
        assertEquals(emptyMap(), reasons(CatalogKind.SPORTS, sport, id = "football"))
        assertEquals(emptyMap(), reasons(CatalogKind.EVENTS, event))
        assertEquals(emptyMap(), reasons(CatalogKind.VENUES, venue))
        assertEquals(emptyMap(), reasons(CatalogKind.COLLEGES, mapOf("name" to "TIET Patiala", "shortName" to "TIET", "city" to "Patiala", "emailDomains" to "Thapar.edu, tiet.ac.in")))
        assertEquals(
            emptyMap(),
            reasons(CatalogKind.TEAMS, mapOf("eventId" to "ev_cricket", "collegeId" to "col_tiet", "name" to "TIET XI", "shortName" to "TIET", "players" to "Kabir Sharma | 7 | Captain\nRavi\nArjun | | Keeper")),
        )
    }

    @Test
    fun requiredLengthPatternAndRangeMirrorTheServer() {
        assertEquals(FieldBlockReason.REQUIRED, reasons(CatalogKind.SPORTS, sport - "name")["name"])
        assertEquals(FieldBlockReason.LENGTH, reasons(CatalogKind.SPORTS, sport + ("name" to "C"))["name"])
        assertEquals(FieldBlockReason.PATTERN, reasons(CatalogKind.SPORTS, sport + ("iconKey" to "Cricket Bat"))["iconKey"])
        assertEquals(FieldBlockReason.NOT_A_CHOICE, reasons(CatalogKind.SPORTS, sport + ("eraLink" to "MODERN"))["eraLink"])
        assertEquals(FieldBlockReason.OUT_OF_RANGE, reasons(CatalogKind.VENUES, venue + ("lat" to "91"))["lat"])
        assertEquals(FieldBlockReason.NOT_A_NUMBER, reasons(CatalogKind.VENUES, venue + ("lng" to "east"))["lng"])
        assertEquals(FieldBlockReason.NOT_A_WHOLE_NUMBER, reasons(CatalogKind.VENUES, venue + ("capacity" to "12.5"))["capacity"])
        assertEquals(FieldBlockReason.NOT_HTTPS, reasons(CatalogKind.VENUES, venue + ("mapsUrl" to "http://maps.example"))["mapsUrl"])
        assertEquals(FieldBlockReason.PATTERN, reasons(CatalogKind.COLLEGES, mapOf("name" to "TIET", "shortName" to "tiet", "city" to "Patiala"))["shortName"])
        assertEquals(FieldBlockReason.PATTERN, reasons(CatalogKind.COLLEGES, mapOf("name" to "TIET", "shortName" to "TIET", "city" to "Patiala", "emailDomains" to "not a domain"))["emailDomains"])
        assertEquals(FieldBlockReason.REPEATED_ITEM, reasons(CatalogKind.COLLEGES, mapOf("name" to "TIET", "shortName" to "TIET", "city" to "Patiala", "emailDomains" to "a.edu, A.edu"))["emailDomains"])
    }

    @Test
    fun crossFieldLinksIdsAndPlayersAreChecked() {
        assertEquals(FieldBlockReason.MIN_OVER_MAX, reasons(CatalogKind.EVENTS, event + ("minTeamSize" to "16"))["maxTeamSize"])
        assertEquals(FieldBlockReason.UNKNOWN_LINK, reasons(CatalogKind.EVENTS, event + ("venueId" to "v_missing"))["venueId"])
        assertEquals(FieldBlockReason.UNKNOWN_LINK, reasons(CatalogKind.EVENTS, event + ("eligibility.collegeIds" to "col_tiet, col_nope"))["eligibility.collegeIds"])
        assertEquals(FieldBlockReason.BAD_INSTANT, reasons(CatalogKind.EVENTS, event + ("registrationOpensAt" to "2027-02-19"))["registrationOpensAt"])
        assertEquals(FieldBlockReason.BAD_INSTANT, reasons(CatalogKind.EVENTS, event + ("registrationOpensAt" to "2027-02-30 09:00"))["registrationOpensAt"])
        // IST entries: closing at 08:59 IST is before opening at 09:00 IST.
        assertEquals(
            FieldBlockReason.CLOSES_BEFORE_OPENS,
            reasons(CatalogKind.EVENTS, event + ("registrationOpensAt" to "2027-02-19 09:00") + ("registrationClosesAt" to "2027-02-19 08:59"))["registrationClosesAt"],
        )
        assertEquals(
            FieldBlockReason.CLOSES_BEFORE_OPENS,
            reasons(CatalogKind.EVENTS, event + ("registrationOpensAt" to "2027-02-19T09:00:00+05:30") + ("registrationClosesAt" to "2027-02-19T03:00:00Z"))["registrationClosesAt"],
        )
        assertEquals(FieldBlockReason.DUPLICATE_ID, reasons(CatalogKind.SPORTS, sport, id = "cricket")["id"])
        assertEquals(FieldBlockReason.BAD_ID, reasons(CatalogKind.SPORTS, sport, id = "Cricket!")["id"])
        val teamBase = mapOf("eventId" to "ev_cricket", "collegeId" to "col_tiet", "name" to "TIET XI", "shortName" to "TIET")
        assertEquals(FieldBlockReason.BAD_PLAYER, reasons(CatalogKind.TEAMS, teamBase + ("players" to "Kabir | 1000"))["players"])
        assertEquals(FieldBlockReason.TOO_MANY_ITEMS, reasons(CatalogKind.TEAMS, teamBase + ("players" to (1..51).joinToString("\n") { "P$it" }))["players"])
    }

    // ---- Payloads ----

    @Test
    fun aNewRecordSendsItsValuesAndLeavesEmptyOptionalsToServerDefaults() {
        val payload = CatalogForm.payload(CatalogKind.EVENTS, CatalogForm.defaults(CatalogKind.EVENTS) + event + ("eligibility.gender" to "WOMEN"), null)
        assertEquals(JsonPrimitive(11L), payload["minTeamSize"])
        assertEquals(JsonPrimitive(false), payload["published"])
        assertEquals(JsonObject(mapOf("gender" to JsonPrimitive("WOMEN"))), payload["eligibility"])
        assertTrue("registrationOpensAt" !in payload)
        assertTrue("eligibility.gender" !in payload)
    }

    @Test
    fun anEditSendsOnlyChangedFieldsAndClearsWithNull() {
        val record = CatalogRecord(
            "v_ground",
            Json.parseToJsonElement(
                """{"id":"v_ground","name":"Main Ground","lat":30.3564,"lng":76.3647,"addressText":"TIET","capacity":5000,
                   "campusZone":"","mapsUrl":"https://maps.example/x","sportsHosted":["Cricket"],"photoUrl":null,
                   "published":true,"isSample":true,"sortOrder":0,"coordinatesLabel":"30.3564° N, 76.3647° E"}""",
            ).jsonObject,
        )
        val original = CatalogForm.toRaw(CatalogKind.VENUES, record)
        assertEquals("Cricket", original["sportsHosted"])
        assertEquals("true", original["isSample"])
        assertEquals(emptyMap(), CatalogForm.payload(CatalogKind.VENUES, original, original))

        val edited = original + ("published" to "false") + ("mapsUrl" to "") + ("sportsHosted" to "Cricket, Football")
        assertEquals(
            mapOf(
                "mapsUrl" to JsonNull,
                "sportsHosted" to JsonArray(listOf(JsonPrimitive("Cricket"), JsonPrimitive("Football"))),
                "published" to JsonPrimitive(false),
            ),
            CatalogForm.payload(CatalogKind.VENUES, edited, original),
        )
    }

    @Test
    fun registrationTimesAreShownAndSentInIst() {
        // The server returns UTC; 03:30Z is 09:00 IST.
        val record = CatalogRecord(
            "ev_cup",
            Json.parseToJsonElement("""{"registrationOpensAt":"2027-02-19T03:30:00.000Z","registrationClosesAt":null}""").jsonObject,
        )
        val original = CatalogForm.toRaw(CatalogKind.EVENTS, record)
        assertEquals("2027-02-19 09:00", original["registrationOpensAt"])
        assertEquals("", original["registrationClosesAt"])
        assertTrue("registrationOpensAt" !in CatalogForm.payload(CatalogKind.EVENTS, original, original))

        // 00:15 IST is the previous day in UTC; the form and payload keep the IST date.
        val edited = original + ("registrationClosesAt" to "2027-02-20 00:15")
        assertEquals(
            mapOf("registrationClosesAt" to JsonPrimitive("2027-02-20T00:15:00+05:30")),
            CatalogForm.payload(CatalogKind.EVENTS, edited, original),
        )
        // A full ISO value with a zone is still accepted and normalised to IST.
        assertEquals(
            JsonPrimitive("2027-02-19T09:00:00+05:30"),
            CatalogForm.payload(CatalogKind.EVENTS, original + ("registrationOpensAt" to "2027-02-19T03:30:00Z"), null)["registrationOpensAt"],
        )
    }

    @Test
    fun playersRoundTripThroughTheForm() {
        val raw = CatalogForm.defaults(CatalogKind.TEAMS) + mapOf("players" to "Kabir Sharma | 7 | Captain\nRavi")
        val players = CatalogForm.payload(CatalogKind.TEAMS, raw, null)["players"] as JsonArray
        assertEquals("""[{"name":"Kabir Sharma","jerseyNo":7,"role":"Captain"},{"name":"Ravi"}]""", players.toString())
        val record = CatalogRecord("team_x", JsonObject(mapOf("players" to players)))
        assertEquals("Kabir Sharma | 7 | Captain\nRavi", CatalogForm.toRaw(CatalogKind.TEAMS, record)["players"])
    }

    // ---- Callables and store ----

    private val sent = mutableListOf<Pair<String, JsonObject>>()

    private fun repository(responses: Map<String, List<Pair<HttpStatusCode, String>>>): CallableCatalogRepository {
        val calls = mutableMapOf<String, Int>()
        val engine = MockEngine { request ->
            val name = request.url.encodedPath.substringAfterLast('/')
            sent += name to Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("data").jsonObject
            val list = responses.getValue(name)
            val index = calls.getOrElse(name) { 0 }.also { calls[name] = it + 1 }
            val (status, text) = list[minOf(index, list.lastIndex)]
            respond(text, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return CallableCatalogRepository(
            FirebaseCallableClient(
                HttpClient(engine),
                FirebaseFunctionsConfig("project-id", "asia-south1"),
                object : FirebaseIdTokenProvider {
                    override suspend fun getIdToken(forceRefresh: Boolean) = "token"
                },
            ),
        )
    }

    private val listing = HttpStatusCode.OK to """{"result":{
        "sports":[{"id":"cricket","name":"Cricket","category":"MODERN","eraLink":"UDAAN","iconKey":"cricket","published":true,"isSample":true,"sortOrder":0}],
        "events":[],"colleges":[],"teams":[],"venues":[]}}"""

    @Test
    fun listParsesEveryKindAndUpsertSendsIdPlatformAndFields() = runTest {
        val repo = repository(
            mapOf(
                "listCatalog" to listOf(listing),
                "upsertSport" to listOf(HttpStatusCode.OK to """{"result":{"id":"football","created":true,"changed":true}}"""),
            ),
        )
        val all = repo.listCatalog()
        assertEquals(CatalogKind.entries.filter { !it.isContent }.toSet(), all.keys)
        val cricket = all.getValue(CatalogKind.SPORTS).single()
        assertTrue(cricket.isSample && cricket.published)

        val result = repo.upsert(CatalogKind.SPORTS, "football", mapOf("name" to JsonPrimitive("Football")), AdminPlatform.DESKTOP)
        assertEquals(UpsertResult("football", created = true, changed = true), result)
        val body = sent.last().second
        assertEquals("football", body.getValue("id").jsonPrimitive.content)
        assertEquals("desktop", body.getValue("platform").jsonPrimitive.content)
        assertEquals("Football", body.getValue("name").jsonPrimitive.content)
    }

    @Test
    fun anAnswerForAnotherIdIsNotASuccess() = runTest {
        val repo = repository(mapOf("upsertVenue" to listOf(HttpStatusCode.OK to """{"result":{"id":"v_other","created":false,"changed":true}}""")))
        val failure = assertFailsWith<AdminCallException> { repo.upsert(CatalogKind.VENUES, "v_ground", emptyMap(), AdminPlatform.ANDROID) }
        assertEquals(AdminCallError.DATA_PROBLEM, failure.reason)
    }

    @Test
    fun storeSavesThenReloadsAndKeepsTheServersFieldOnRefusal() = runTest {
        val repo = repository(
            mapOf(
                "listCatalog" to listOf(listing),
                "upsertSport" to listOf(
                    HttpStatusCode.OK to """{"result":{"id":"football","created":true,"changed":true}}""",
                    HttpStatusCode.BadRequest to """{"error":{"status":"INVALID_ARGUMENT","message":"name must be 2 to 60 characters.","details":{"field":"name"}}}""",
                ),
            ),
        )
        val store = CatalogStore(repo, AdminPlatform.IOS, nowMillis = { 9L })
        store.refresh()
        val raw = CatalogForm.defaults(CatalogKind.SPORTS) + sport + ("name" to "Football")
        val saved = store.save(CatalogKind.SPORTS, "football", raw, original = null)
        assertEquals(SaveOutcome.Saved(ConfirmedSave(CatalogKind.SPORTS, "football", true, true, 9L, requestedNew = true)), saved)
        assertTrue(!(saved as SaveOutcome.Saved).save.mergedIntoExisting)
        assertEquals(listOf("listCatalog", "upsertSport", "listCatalog"), sent.map { it.first }.filter { it != "listContent" })
        assertEquals("ios", sent.first { it.first == "upsertSport" }.second.getValue("platform").jsonPrimitive.content)

        val refused = store.save(CatalogKind.SPORTS, "cricket", raw, original = CatalogForm.defaults(CatalogKind.SPORTS) + sport)
        assertEquals(SaveOutcome.Failed(AdminCallError.INVALID_INPUT), refused)
        assertEquals("name", store.state.value.saveServerField)
        assertEquals("name must be 2 to 60 characters.", store.state.value.saveServerMessage)
    }

    @Test
    fun aCoordinatorRefusalForAnotherSportKeepsItsReason() = runTest {
        val repo = repository(
            mapOf(
                "listCatalog" to listOf(listing),
                "upsertSport" to listOf(
                    HttpStatusCode.Forbidden to """{"error":{"status":"PERMISSION_DENIED","message":"no","details":{"reason":"SPORT_NOT_COORDINATED"}}}""",
                ),
            ),
        )
        val store = CatalogStore(repo, AdminPlatform.ANDROID)
        store.refresh()
        val raw = CatalogForm.defaults(CatalogKind.SPORTS) + sport
        assertIs<SaveOutcome.Failed>(store.save(CatalogKind.SPORTS, "cricket", raw + ("name" to "Cricket 2"), original = raw))
        assertEquals("SPORT_NOT_COORDINATED", store.state.value.saveServerReason)
    }

    @Test
    fun aNewRecordThatAlreadyExistedOnTheServerIsFlagged() = runTest {
        // Someone else created "football" after this list loaded; the upsert merged into theirs.
        val repo = repository(
            mapOf(
                "listCatalog" to listOf(listing),
                "upsertSport" to listOf(
                    HttpStatusCode.OK to """{"result":{"id":"football","created":false,"changed":true}}""",
                    HttpStatusCode.OK to """{"result":{"id":"cricket","created":false,"changed":true}}""",
                ),
            ),
        )
        val store = CatalogStore(repo, AdminPlatform.ANDROID)
        store.refresh()
        val outcome = store.save(CatalogKind.SPORTS, "football", CatalogForm.defaults(CatalogKind.SPORTS) + sport + ("name" to "Football"), original = null)
        assertIs<SaveOutcome.Saved>(outcome)
        assertTrue(outcome.save.mergedIntoExisting)
        assertTrue(store.state.value.lastSaved!!.mergedIntoExisting)

        // An edit that changes an existing record is not flagged.
        val edit = store.save(CatalogKind.SPORTS, "cricket", CatalogForm.defaults(CatalogKind.SPORTS) + sport + ("name" to "Cricket T20"), original = CatalogForm.defaults(CatalogKind.SPORTS) + sport)
        assertIs<SaveOutcome.Saved>(edit)
        assertTrue(!edit.save.mergedIntoExisting)
    }

    @Test
    fun storeBlocksAnInvalidFormAndADuplicateIdWithoutCalling() = runTest {
        val repo = repository(mapOf("listCatalog" to listOf(listing)))
        val store = CatalogStore(repo, AdminPlatform.ANDROID)
        store.refresh()
        val outcome = store.save(CatalogKind.SPORTS, "cricket", CatalogForm.defaults(CatalogKind.SPORTS) + sport, original = null)
        assertIs<SaveOutcome.Blocked>(outcome)
        assertEquals(FieldBlockReason.DUPLICATE_ID, outcome.problems.single().reason)
        assertEquals(listOf("listCatalog"), sent.map { it.first }.filter { it != "listContent" })
        assertNull(store.state.value.lastSaved)
    }
}
