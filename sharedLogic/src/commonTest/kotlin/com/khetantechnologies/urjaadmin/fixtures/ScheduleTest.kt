package com.khetantechnologies.urjaadmin.fixtures

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession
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

/** The Schedule section's rules (ticket #41): IST kick-off, field errors, import gating, who sees what. */
class ScheduleTest {
    private fun record(id: String, json: String) = CatalogRecord(id, Json.parseToJsonElement(json).jsonObject)

    private val catalog = CatalogState(
        records = mapOf(
            CatalogKind.SPORTS to listOf(record("s_cricket", """{"name":"Cricket"}"""), record("s_chess", """{"name":"Chess"}""")),
            CatalogKind.EVENTS to listOf(
                record("ev_cricket", """{"name":"Cricket Cup","sportId":"s_cricket","venueId":"v_ground"}"""),
                record("ev_chess", """{"name":"Chess Open","sportId":"s_chess"}"""),
            ),
            CatalogKind.TEAMS to listOf(
                record("team_tiet", """{"name":"TIET","eventId":"ev_cricket"}"""),
                record("team_pec", """{"name":"PEC","eventId":"ev_cricket"}"""),
                record("team_gm", """{"name":"Grandmasters","eventId":"ev_chess"}"""),
            ),
            CatalogKind.VENUES to listOf(record("v_ground", """{"name":"Main Ground"}""")),
        ),
        updatedMillis = 1,
    )

    // 2027-02-18 19:30 IST, a Thursday; and 2027-02-19 09:00 IST.
    private val thursdayEvening = 1_802_959_200_000L
    private val fridayMorning = 1_803_007_800_000L

    private fun match(id: String, sportId: String?, sport: String, day: Int, kickoff: Long?, published: Boolean = true) = AdminMatch(
        id = id, sportId = sportId, sport = sport, dayNumber = day, kickoffAtMillis = kickoff, published = published,
        teamA = "A-$id", teamB = "B-$id", stage = "Stage $id", status = MatchStatus.UPCOMING,
    )

    private val matches = listOf(
        match("c1", "s_cricket", "Cricket", 1, thursdayEvening),
        match("c2", "s_cricket", "Cricket", 2, fridayMorning, published = false),
        match("h1", "s_chess", "Chess", 1, thursdayEvening),
    )

    @Test
    fun kickoffIsBuiltInIstAndRoundTripsWhateverTheDeviceZone() {
        val draft = FixtureDraft.from(match("m", "s_cricket", "Cricket", 1, thursdayEvening))
        assertEquals("2027-02-18", draft.date)
        assertEquals("19:30", draft.time)
        assertEquals("2027-02-18T19:30:00+05:30", draft.kickoffIso)
        // The same instant comes back, so no device offset was applied anywhere.
        assertEquals(thursdayEvening, IstTime.parseEntry("${draft.date} ${draft.time}"))
        assertEquals("Thu 18 Feb · 07:30 PM", draft.kickoffLabel)
        // The IST day just after midnight UTC-5:30 earlier still reads as the IST day.
        val lateNight = FixtureDraft.from(match("m", null, "", 1, 1_739_557_740_000L)) // 2025-02-14 23:59 IST
        assertEquals("2025-02-14" to "23:59", lateNight.date to lateNight.time)
    }

    @Test
    fun theDateAndTimePickersSetIstValuesWithoutFormattingInTheUi() {
        val draft = FixtureDraft()
        assertNull(draft.kickoffIso)
        assertNull(draft.pickerMillis)
        // A date picker gives UTC midnight of the chosen calendar day.
        val picked = draft.withPickedMillis(1_802_908_800_000L).withTime(7 + 12, 5)
        assertEquals("2027-02-18", picked.date)
        assertEquals("19:05", picked.time)
        assertEquals(1_802_908_800_000L, picked.pickerMillis)
        assertEquals(19, picked.hour)
        assertEquals(5, picked.minute)
        assertEquals(9, FixtureDraft().pickerHour)
        assertEquals("2027-02-18T19:05:00+05:30", picked.kickoffIso)
        assertEquals("2027-02-30", picked.copy(date = "2027-02-30").date)
        assertNull(picked.copy(date = "2027-02-30").kickoffIso, "an impossible date has no kick-off")
    }

    @Test
    fun anImpossibleDateIsABlockingReason() {
        val bad = FixtureDraft(id = "m_x", eventId = "ev_cricket", teamAId = "team_tiet", teamBId = "team_pec", venueId = "v_ground", date = "2027-02-30", time = "19:30", stage = "S")
        assertEquals(FixtureBlockReason.BAD_DATE, FixtureRules.validate(bad, catalog, emptySet(), true).first { it.field == "date" }.reason)
    }

    @Test
    fun istHelpersRoundTrip() {
        assertEquals("2027-02-18", IstTime.isoDateOfDay(IstTime.dayOfIsoDate("2027-02-18")!!))
        assertNull(IstTime.dayOfIsoDate("2027-13-01"))
        assertEquals("Thu 18 Feb", IstTime.formatWeekdayDate(thursdayEvening))
        assertEquals("Sat 05 Feb", IstTime.formatWeekdayDate(IstTime.parseEntry("2022-02-05 00:30")!!))
        assertNull(IstTime.isoAt("2027-02-18", "25:00"))
    }

    private class Server : FixtureRepository {
        var error: AdminCallException? = null
        var created = true
        override suspend fun upsert(id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertFixtureResult {
            error?.let { throw it }
            return UpsertFixtureResult(id, created = created, changed = true)
        }
        override suspend fun import(rows: List<Map<String, JsonElement>>, dryRun: Boolean, platform: AdminPlatform) =
            ImportResult(dryRun, true, !dryRun, rows.map { ImportRow((it["id"] as JsonPrimitive).content, "create", null, null, null) })
    }

    private val good = FixtureDraft(
        eventId = "ev_cricket", teamAId = "team_tiet", teamBId = "team_pec", venueId = "v_ground",
        dayNumber = "1", date = "2027-02-18", time = "19:30", stage = "Semi-final 1",
    )

    @Test
    fun aRefusedSaveShowsItsReasonOnTheNamedFieldAndNeverSaved() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "Booked", field = "venueId", serverReason = "VENUE_CLASH") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        val draft = FixtureRules.withId(good, emptySet(), isNew = true)
        assertNull(store.save(draft, null, catalog, emptySet()).saved)
        val state = store.state.value
        assertNull(state.lastSaved, "a refusal is never shown as saved")
        assertEquals("The venue is already booked at that time.", state.fieldError("venueId"))
        assertNull(state.fieldError("eventId"))
        assertNull(state.bannerError(), "a named field needs no banner")
    }

    @Test
    fun aServerKickoffRefusalLandsOnTheKickoffField() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "Not upcoming", field = "kickoffAt", serverReason = "NOT_UPCOMING") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        assertNotNull(store.state.value.fieldError("kickoff"))
    }

    @Test
    fun aRefusalNamingNoFieldGoesInTheBannerWithItsTypedReason() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.NO_PERMISSION, "no", serverReason = "SPORT_NOT_COORDINATED") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        assertNull(store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet()).saved)
        val state = store.state.value
        assertEquals(FixtureBlockReason.SPORT_NOT_COORDINATED, state.serverReason)
        assertTrue(state.bannerError()!!.contains("coordinate"))
        assertNull(state.fieldError("eventId"))
        assertNull(state.lastSaved)
    }

    @Test
    fun anUntypedRefusalOnAFieldShowsTheServersText() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.INVALID_INPUT, "stage is too long", field = "stage") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        assertEquals("stage is too long", store.state.value.fieldError("stage"))
    }

    private val csv = "id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage\nm_a,ev_cricket,team_tiet,team_pec,v_ground,1,2027-02-18,19:30,Final"

    @Test
    fun importCannotCommitWithoutOrAfterChangingTheDryRun() = runTest {
        val store = FixtureEditStore(Server(), AdminPlatform.DESKTOP)
        assertFalse(store.state.value.canCommitImport, "nothing checked yet")
        assertFalse(store.commitImport())
        assertTrue(store.dryRun(csv))
        assertTrue(store.state.value.canCommitImport)
        // Editing the CSV forgets the dry run.
        store.clearImport()
        assertFalse(store.state.value.canCommitImport)
        assertFalse(store.commitImport(), "the changed rows were never checked")
        // A different CSV needs its own dry run.
        assertTrue(store.dryRun(csv.replace("m_a", "m_b")))
        assertTrue(store.commitImport())
        assertFalse(store.state.value.canCommitImport, "a commit uses the dry run up")
    }

    @Test
    fun aCoordinatorSeesOnlyTheirSportsFixturesIncludingDraftsGroupedByDay() {
        val coordinator = UserSession(userId = "u1", role = AdminRole.COORDINATOR, assignedSportIds = listOf("s_cricket"))
        val view = scheduleView(coordinator, matches, catalog)
        assertEquals(listOf(1, 2), view.days.map { it.dayNumber })
        assertEquals(listOf("c1"), view.days[0].matches.map { it.id })
        assertEquals(listOf("c2"), view.days[1].matches.map { it.id }, "drafts are listed")
        assertEquals(listOf("ev_cricket"), view.catalog.of(CatalogKind.EVENTS).map { it.id })
        assertEquals(listOf("team_tiet", "team_pec"), view.catalog.of(CatalogKind.TEAMS).map { it.id })
        assertEquals("Cricket · you coordinate this sport", view.coordinatedLine)
        assertEquals("Day 1 · Thu 18 Feb", view.days[0].heading())
    }

    @Test
    fun theOwnerSeesEverySportAndCanFilterOne() {
        val owner = UserSession(userId = "o", role = AdminRole.OWNER)
        val all = scheduleView(owner, matches, catalog)
        assertEquals(3, all.days.sumOf { it.matches.size })
        assertEquals(listOf("Chess", "Cricket"), all.sports)
        assertNull(all.coordinatedLine)
        val chess = scheduleView(owner, matches, catalog, sport = "Chess")
        assertEquals(listOf("h1"), chess.days.flatMap { it.matches }.map { it.id })
        assertEquals(2, all.catalog.of(CatalogKind.EVENTS).size)
    }

    @Test
    fun newMatchesGetAUniqueIdFromTheirStageAndTheFestDayFollowsTheDate() {
        assertEquals("m_ev_cricket_semi_final_1", FixtureRules.newId(good, emptySet()))
        assertEquals("m_ev_cricket_semi_final_1_2", FixtureRules.newId(good, setOf("m_ev_cricket_semi_final_1")))
        assertEquals("m_ev_cricket_match", FixtureRules.newId(good.copy(stage = " ! "), emptySet()))
        // Two sports' "Final" never collide.
        assertTrue(FixtureRules.newId(good.copy(eventId = "ev_chess", stage = "Final"), emptySet()) != FixtureRules.newId(good.copy(stage = "Final"), emptySet()))
        assertEquals("c1", FixtureRules.withId(good, emptySet(), isNew = false).copy(id = "c1").id)
        assertEquals("1", FixtureRules.dayNumberOn("2027-02-18", matches))
        assertEquals("2", FixtureRules.dayNumberOn("2027-02-19", matches))
        assertNull(FixtureRules.dayNumberOn("2027-03-01", matches))
        assertEquals("kickoff", FixtureRules.formField("kickoffAt"))
        assertEquals("kickoff", FixtureRules.formField("time"))
        assertEquals("venueId", FixtureRules.formField("venueId"))
        assertNull(FixtureRules.formField("sportId"))
    }

    @Test
    fun theFormSurvivesBeingSavedAsTextAfterPickingAKickoff() {
        val picked = good.withPickedMillis(1_802_908_800_000L).withTime(21, 0)
        assertEquals(picked, FixtureDraft.decode(picked.encode()))
    }

    @Test
    fun aRefusalNamingAHiddenFieldStillShowsInTheBanner() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.INVALID_INPUT, "id already used", field = "id") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        assertNull(store.state.value.fieldError("id"))
        assertTrue(store.state.value.bannerError()!!.contains("id already used"), "no control shows the id, so the banner does")
        server.error = AdminCallException(AdminCallError.INVALID_INPUT, "bad index", field = "bonusQuestions[7].foo")
        store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        assertNotNull(store.state.value.bannerError())
    }

    @Test
    fun aRefusalOnABonusQuestionShowsUnderThatQuestion() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.INVALID_INPUT, "options must differ", field = "bonusQuestions[0].options") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        val withQuestion = good.copy(bonusQuestions = listOf(BonusDraft("q1", "WINNING_MARGIN", "Margin", "100", "a\nb")))
        store.save(FixtureRules.withId(withQuestion, emptySet(), true), null, catalog, emptySet())
        assertEquals("options must differ", store.state.value.questionError("bonusQuestions[0].options"))
        assertNull(store.state.value.questionError("bonusQuestions[0].prompt"))
        assertNull(store.state.value.bannerError())
        // Editing a question forgets it.
        store.clearFieldError("bonusQuestions")
        assertNull(store.state.value.questionError("bonusQuestions[0].options"))
    }

    @Test
    fun editingAFieldForgetsItsRefusalButNotAnotherFields() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "Booked", field = "venueId", serverReason = "VENUE_CLASH") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        store.clearFieldError("stage")
        assertNotNull(store.state.value.fieldError("venueId"))
        store.clearFieldError("venueId")
        assertNull(store.state.value.fieldError("venueId"))
    }

    @Test
    fun aLeadingByteOrderMarkDoesNotHideTheFirstColumn() {
        val rows = FixtureCsv.parse("\uFEFF" + csv)
        assertEquals(1, rows!!.size)
        assertNotNull(rows[0].fields)
    }

    @Test
    fun aFixtureIsLookedUpAmongAllLoadedMatchesNeverDefaultingToNew() {
        assertEquals("h1", findScheduleMatch(matches, "h1")?.id)
        assertNull(findScheduleMatch(matches, "gone"))
        assertNull(findScheduleMatch(emptyList(), "c1"), "not loaded yet")
    }

    @Test
    fun aCoordinatorOfSeveralSportsSeesAllTheirsAndNoOthers() {
        val coordinator = UserSession(userId = "u", role = AdminRole.COORDINATOR, assignedSportIds = listOf("s_cricket", "s_chess"))
        val view = scheduleView(coordinator, matches, catalog)
        assertEquals(3, view.days.sumOf { it.matches.size })
        assertEquals("Cricket, Chess · you coordinate these sports", view.coordinatedLine)
        val none = scheduleView(UserSession(userId = "u", role = AdminRole.COORDINATOR), matches, catalog)
        assertTrue(none.noSportsAssigned)
        assertTrue(none.days.isEmpty())
    }

    @Test
    fun cardTextAndPartialKickoffAreFormattedInSharedLogic() {
        val draftMatch = match("d", "s_cricket", "Cricket", 1, thursdayEvening, published = false).copy(venueName = "Main Ground", stage = "Final")
        assertEquals("Final · Main Ground · draft", scheduleCardSubtitle(draftMatch))
        assertEquals("A-d vs B-d", scheduleCardTitle(draftMatch))
        assertEquals("07:30 PM", scheduleTimeLabel(draftMatch))
        assertEquals("Thu 18 Feb · pick a time", FixtureDraft(date = "2027-02-18").kickoffDisplay)
        assertNull(FixtureDraft().kickoffDisplay)
    }

    @Test
    fun theSameTeamTwiceIsBlockedOnTeamB() {
        val same = good.copy(id = "m_x", teamBId = good.teamAId)
        assertEquals(FixtureBlockReason.SAME_TEAM, FixtureRules.validate(same, catalog, emptySet(), true).first { it.field == "teamBId" }.reason)
    }

    @Test
    fun aNewFixtureTheServerUpdatedInsteadOfCreatingIsFlagged() = runTest {
        val server = Server().apply { created = false }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        assertTrue(store.state.value.mergedIntoExisting, "an ID collision must not read as a plain save")
        // An ordinary edit of an existing fixture is not a merge, nor is a real create.
        val edit = FixtureEditStore(Server().apply { created = false }, AdminPlatform.DESKTOP)
        edit.save(FixtureRules.withId(good, emptySet(), true), good, catalog, emptySet())
        assertFalse(edit.state.value.mergedIntoExisting)
        val create = FixtureEditStore(Server(), AdminPlatform.DESKTOP)
        create.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        assertFalse(create.state.value.mergedIntoExisting)
    }

    @Test
    fun aQuestionErrorForAQuestionNotOnTheFormGoesInTheBanner() = runTest {
        val server = Server().apply { error = AdminCallException(AdminCallError.INVALID_INPUT, "bad", field = "bonusQuestions[3].options") }
        val store = FixtureEditStore(server, AdminPlatform.DESKTOP)
        store.save(FixtureRules.withId(good, emptySet(), true), null, catalog, emptySet())
        assertNull(store.state.value.bannerError(questionCount = 4), "question 3 exists, so it shows there")
        assertNotNull(store.state.value.bannerError(questionCount = 1), "question 3 isn't on the form")
        assertNotNull(store.state.value.bannerError(questionCount = 0))
    }

    @Test
    fun aNewFormsBlankFestDayBlocksTheSave() {
        val blank = good.copy(dayNumber = "")
        assertEquals(FixtureBlockReason.BAD_DAY, FixtureRules.validate(blank, catalog, emptySet(), true).first { it.field == "dayNumber" }.reason)
        assertEquals("", FixtureDraft(dayNumber = "").dayNumber)
    }

    @Test
    fun aTooLargeFileHasItsOwnException() {
        assertEquals("CSV file too large", CsvFileTooLargeException().message)
        assertTrue(CsvFileTooLargeException() is Exception)
    }
}
