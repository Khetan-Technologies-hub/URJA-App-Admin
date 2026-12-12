package com.khetantechnologies.urjaadmin.fixtures

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fixtures (ticket #11). */
class FixturesTest {
    private fun record(id: String, json: String) = CatalogRecord(id, Json.parseToJsonElement(json).jsonObject)

    private val catalog = CatalogState(
        records = mapOf(
            CatalogKind.EVENTS to listOf(record("ev_cricket", """{"name":"Cricket Cup","venueId":"v_ground"}""")),
            CatalogKind.TEAMS to listOf(
                record("team_tiet", """{"name":"TIET","shortName":"TIET","eventId":"ev_cricket","players":[{"name":"Kabir"},{"name":"Arjun"}]}"""),
                record("team_pec", """{"name":"PEC","shortName":"PEC","eventId":"ev_cricket","players":[{"name":"Ravi"}]}"""),
                record("team_other", """{"name":"Other","shortName":"OTH","eventId":"ev_chess"}"""),
            ),
            CatalogKind.VENUES to listOf(record("v_ground", """{"name":"Main Ground"}""")),
        ),
        updatedMillis = 1,
    )

    private val good = FixtureDraft(
        id = "m_semi1", eventId = "ev_cricket", teamAId = "team_tiet", teamBId = "team_pec", venueId = "v_ground",
        dayNumber = "1", date = "2027-02-18", time = "19:30", stage = "Semi-final 1",
        bonusQuestions = listOf(BonusDraft("q_margin", "WINNING_MARGIN", "Winning margin", "150", "1–15\n16+")),
    )

    private fun reasons(draft: FixtureDraft, isNew: Boolean = true, existing: Set<String> = emptySet()) =
        FixtureRules.validate(draft, catalog, existing, isNew).associate { it.field to it.reason }

    @Test
    fun sportNotCoordinatedHasItsOwnMessage() {
        val reason = FixtureBlockReason.fromServer("SPORT_NOT_COORDINATED")
        assertEquals(FixtureBlockReason.SPORT_NOT_COORDINATED, reason)
        assertTrue(LocalizationRegistry.t(reason!!.messageKey).contains("coordinate"))
    }

    @Test
    fun aCompleteFixtureIsValidAndKickoffIsSentInIst() {
        assertEquals(emptyMap(), reasons(good))
        assertEquals("2027-02-18T19:30:00+05:30", good.kickoffIso)
        val fields = FixtureRules.fields(good)
        assertEquals(JsonPrimitive("2027-02-18T19:30:00+05:30"), fields["kickoffAt"])
        assertEquals("""[{"id":"q_margin","kind":"WINNING_MARGIN","prompt":"Winning margin","pointsReward":150,"options":["1–15","16+"]}]""", fields["bonusQuestions"].toString())
    }

    @Test
    fun theSharedRulesCatchEachProblem() {
        assertEquals(FixtureBlockReason.DUPLICATE_ID, reasons(good, existing = setOf("m_semi1"))["id"])
        assertEquals(FixtureBlockReason.BAD_ID, reasons(good.copy(id = "m semi"))["id"])
        assertEquals(FixtureBlockReason.SAME_TEAM, reasons(good.copy(teamBId = "team_tiet"))["teamBId"])
        assertEquals(FixtureBlockReason.TEAM_NOT_IN_EVENT, reasons(good.copy(teamBId = "team_other"))["teamBId"])
        assertEquals(FixtureBlockReason.UNKNOWN_LINK, reasons(good.copy(venueId = "v_missing"))["venueId"])
        assertEquals(FixtureBlockReason.REQUIRED, reasons(good.copy(eventId = ""))["eventId"])
        assertEquals(FixtureBlockReason.BAD_DATE, reasons(good.copy(date = "18/02/2027"))["date"])
        assertEquals(FixtureBlockReason.BAD_TIME, reasons(good.copy(time = "7:30 PM"))["time"])
        assertEquals(FixtureBlockReason.BAD_DAY, reasons(good.copy(dayNumber = "0"))["dayNumber"])
        assertEquals(FixtureBlockReason.BAD_DURATION, reasons(good.copy(durationMinutes = "5"))["durationMinutes"])
        assertEquals(FixtureBlockReason.STAGE_LENGTH, reasons(good.copy(stage = " "))["stage"])
        val badQuestion = BonusDraft("Q 1", "TOP_PERFORMER", "", "2000", "only one")
        val questionReasons = reasons(good.copy(bonusQuestions = listOf(badQuestion)))
        assertEquals(FixtureBlockReason.BAD_QUESTION_ID, questionReasons["bonusQuestions[0].id"])
        assertEquals(FixtureBlockReason.BAD_PROMPT, questionReasons["bonusQuestions[0].prompt"])
        assertEquals(FixtureBlockReason.BAD_REWARD, questionReasons["bonusQuestions[0].reward"])
        assertEquals(FixtureBlockReason.BAD_OPTIONS, questionReasons["bonusQuestions[0].options"])
        val twice = good.copy(bonusQuestions = good.bonusQuestions + good.bonusQuestions)
        assertEquals(FixtureBlockReason.DUPLICATE_QUESTION, reasons(twice)["bonusQuestions[1].id"])
        assertEquals(FixtureBlockReason.TOO_MANY_QUESTIONS, reasons(good.copy(bonusQuestions = List(6) { BonusDraft("q$it", prompt = "P", options = "a\nb") }))["bonusQuestions"])
    }

    @Test
    fun anEditSendsOnlyWhatChangedAndShowsKickoffInIst() {
        val match = AdminMatch(
            id = "m_semi1", eventId = "ev_cricket", teamAId = "team_tiet", teamBId = "team_pec", venueId = "v_ground",
            dayNumber = 1, kickoffAtMillis = 1_802_959_200_000L /* 2027-02-18 19:30 IST */, stage = "Semi-final 1",
            status = MatchStatus.UPCOMING, published = false,
        )
        val original = FixtureDraft.from(match)
        assertEquals("2027-02-18", original.date)
        assertEquals("19:30", original.time)
        assertEquals(emptyMap(), FixtureRules.payload(original, original))
        assertEquals(mapOf<String, JsonElement>("published" to JsonPrimitive(true)), FixtureRules.payload(original.copy(published = true), original))
        assertTrue(match.isEditable())
        assertFalse(match.copy(status = MatchStatus.LIVE).isEditable())
    }

    @Test
    fun topPerformerOptionsComeFromBothTeams() {
        assertEquals(listOf("Kabir (TIET)", "Arjun (TIET)", "Ravi (PEC)"), FixtureRules.playerOptions(catalog, "team_tiet", "team_pec"))
    }

    @Test
    fun csvRowsAreReadWithQuotesAndOptionalColumns() {
        val csv = """
            id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage,published
            m_a,ev_cricket,team_tiet,team_pec,v_ground,1,2027-02-18,19:30,"Semi-final, 1",yes
            m_b,ev_cricket,team_tiet,team_pec,v_ground,1,18 Feb,19:30,Final,no
        """.trimIndent()
        val rows = FixtureCsv.parse(csv)!!
        assertEquals(2, rows.size)
        val first = rows[0].fields!!
        assertEquals(JsonPrimitive("Semi-final, 1"), first["stage"])
        assertEquals(JsonPrimitive(true), first["published"])
        assertEquals(JsonPrimitive("m_a"), first["id"])
        assertTrue("bonusQuestions" !in first)
        assertNull(rows[1].fields)
        assertEquals(CsvRowProblem.DATE_TIME, rows[1].error)
        assertNull(FixtureCsv.parse("id,eventId\nm_a,ev"))
        assertEquals(listOf("a", "b \"c\"", ""), FixtureCsv.split("a,\"b \"\"c\"\"\","))
    }

    private class FakeServer(var importValid: Boolean = true) : FixtureRepository {
        val imports = mutableListOf<Boolean>()
        val platforms = mutableListOf<AdminPlatform>()
        var upsertError: AdminCallException? = null
        var importError: AdminCallException? = null
        /** While set, an import waits for it: a request still running. */
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun upsert(id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertFixtureResult {
            platforms += platform
            upsertError?.let { throw it }
            return UpsertFixtureResult(id, created = true, changed = true)
        }
        override suspend fun import(rows: List<Map<String, JsonElement>>, dryRun: Boolean, platform: AdminPlatform): ImportResult {
            imports += dryRun
            platforms += platform
            gate?.await()
            importError?.let { throw it }
            val result = rows.map { row ->
                if (importValid) ImportRow((row["id"] as JsonPrimitive).content, "create", null, null, null)
                else ImportRow((row["id"] as JsonPrimitive).content, null, "clash", "venueId", "VENUE_CLASH")
            }
            return ImportResult(dryRun, importValid, importValid && !dryRun, result)
        }
    }

    private val csv = "id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage\nm_a,ev_cricket,team_tiet,team_pec,v_ground,1,2027-02-18,19:30,Final"

    @Test
    fun anImportIsNeverCommittedWithoutAValidDryRunOfTheSameRows() = runTest {
        val server = FakeServer()
        var changed = 0
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP, onChanged = { changed++ })
        assertFalse(store.commitImport(), "no dry run yet")
        assertTrue(store.dryRun(csv))
        assertEquals(listOf(true), server.imports)
        assertTrue(store.commitImport())
        assertEquals(listOf(true, false), server.imports)
        assertEquals(1, changed)
        assertFalse(store.commitImport(), "the dry run is used up by the commit")

        val invalid = FakeServer(importValid = false)
        val refused = FixtureEditStore(invalid, AdminPlatform.DESKTOP)
        assertFalse(refused.dryRun(csv))
        assertEquals("VENUE_CLASH", refused.state.value.dryRun?.rows?.single()?.errorReason)
        assertFalse(refused.commitImport())
        assertEquals(listOf(true), invalid.imports)
    }

    @Test
    fun aServerClashIsShownWithItsOwnReason() = runTest {
        val server = FakeServer().apply { upsertError = AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "booked", field = "venueId", serverReason = "VENUE_CLASH") }
        val store = FixtureEditStore(server, AdminPlatform.ANDROID)
        store.save(good, null, catalog, emptySet())
        val state = store.state.value
        assertEquals(FixtureBlockReason.VENUE_CLASH, state.serverReason)
        assertEquals("venueId", state.serverField)
        assertNull(state.lastSaved)
    }

    @Test
    fun aSaveReportsOnlyWhatTheServerConfirmedAndANewFormStartsClean() = runTest {
        val server = FakeServer()
        val store = FixtureEditStore(server, AdminPlatform.IOS)
        val saved = store.save(good, null, catalog, emptySet())
        assertEquals("m_semi1", saved.saved?.id)
        assertEquals(listOf(AdminPlatform.IOS), server.platforms, "the device's own platform is sent")
        assertNotNull(store.state.value.lastSaved)

        // A refused save never reports the earlier success.
        server.upsertError = AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "booked", field = "venueId", serverReason = "VENUE_CLASH")
        val refused = store.save(good.copy(id = "m_semi2"), null, catalog, emptySet())
        assertNull(refused.saved)
        assertNull(store.state.value.lastSaved)
        assertEquals(FixtureBlockReason.VENUE_CLASH, store.state.value.serverReason)

        // Opening another form forgets both.
        store.clearOutcome()
        assertNull(store.state.value.error)
        assertNull(store.state.value.serverReason)
        assertNull(store.state.value.serverField)

        // Rule problems come back without calling the server.
        val invalid = store.save(good.copy(stage = ""), null, catalog, emptySet())
        assertTrue(invalid.problems.isNotEmpty())
        assertNull(invalid.saved)
        assertEquals(2, server.platforms.size)
    }

    @Test
    fun aDryRunIsPairedOnlyWithTheRowsItChecked() = runTest {
        val server = FakeServer()
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        val gate = CompletableDeferred<Unit>().also { server.gate = it }
        val first = launch { store.dryRun(csv) }
        runCurrent()
        // A second check while the first runs is refused and changes nothing.
        val other = csv.replace("m_a,", "m_z,")
        assertFalse(store.dryRun(other))
        gate.complete(Unit)
        first.join()
        server.gate = null
        assertEquals("m_a", (store.state.value.dryRunRows!!.single().fields!!["id"] as JsonPrimitive).content)
        assertEquals(store.state.value.importRows, store.state.value.dryRunRows)

        // A new CSV that can't be read drops the old dry run, so nothing can be committed.
        assertFalse(store.dryRun("not,a,header"))
        assertTrue(store.state.value.badHeader)
        assertFalse(store.commitImport())
        assertEquals(listOf(true), server.imports)
    }

    @Test
    fun clearingTheImportForgetsItsError() = runTest {
        val server = FakeServer().apply { importError = AdminCallException(AdminCallError.OFFLINE, "offline") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        assertFalse(store.dryRun(csv))
        assertEquals(AdminCallError.OFFLINE, store.state.value.error)
        assertFalse(store.state.value.badHeader, "a network failure isn't a bad header")
        store.clearImport()
        assertNull(store.state.value.error)
        assertFalse(store.state.value.badHeader)
    }

    @Test
    fun theFormSurvivesBeingSavedAsText() {
        val draft = good.copy(bonusQuestions = listOf(BonusDraft("q1", "TOP_PERFORMER", "Who?", "200", "Kabir\nRavi")), isStreamed = true, streamChannel = "YouTube")
        assertEquals(draft, FixtureDraft.decode(draft.encode()))
        assertNull(FixtureDraft.decode("not json"))
    }
}
