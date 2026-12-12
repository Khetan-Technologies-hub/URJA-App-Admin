package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FixtureFilterTest {
    private fun match(
        id: String,
        day: Int = 1,
        status: MatchStatus = MatchStatus.UPCOMING,
        time: String = "10:00 AM IST",
        sport: String = "Football",
        teamA: String = "Alpha",
        teamB: String = "Beta",
        dayLabel: String = "Day $day · 1$day Feb",
        sportId: String? = null,
        kickoff: Long? = null,
    ) = AdminMatch(
        id = id, dayNumber = day, status = status, startTimeLabel = time, sport = sport,
        teamA = teamA, teamB = teamB, teamAShort = teamA.take(3).uppercase(), teamBShort = teamB.take(3).uppercase(),
        dayLabel = dayLabel, sportId = sportId, kickoffAtMillis = kickoff,
    )

    @Test
    fun groupsByDayAscendingWithUnscheduledLast() {
        val days = groupFixtures(listOf(match("a", day = 2), match("b", day = 0), match("c", day = 1)))
        assertEquals(listOf(1, 2, 0), days.map { it.dayNumber })
        assertEquals("Day 1 · 11 Feb", days[0].label)
        assertEquals("Unscheduled", days[2].label)
    }

    @Test
    fun fallsBackToDayNumberWhenLabelMissing() {
        assertEquals("Day 3", groupFixtures(listOf(match("a", day = 3, dayLabel = ""))).single().label)
    }

    @Test
    fun liveFirstThenUpcomingThenCompletedEachByTime() {
        val day = groupFixtures(
            listOf(
                match("done", status = MatchStatus.COMPLETED, time = "08:00 AM IST"),
                match("late", time = "01:00 PM IST"),
                match("early", time = "11:00 AM IST"),
                match("live", status = MatchStatus.LIVE, time = "09:00 AM IST"),
                match("noon", time = "12:00 PM IST"),
            ),
        ).single()
        assertEquals(listOf("live", "early", "noon", "late", "done"), day.matches.map { it.id })
    }

    @Test
    fun kickoffAtWinsOverTheLabelAndTiesBreakById() {
        // 04:30 UTC = 10:00 AM IST; 03:30 UTC = 09:00 AM IST.
        val day = groupFixtures(
            listOf(
                match("b", time = "08:00 AM IST", kickoff = 1_739_507_400_000 + 3_600_000),
                match("a", time = "11:00 AM IST", kickoff = 1_739_507_400_000),
                match("c", time = "garbled"),
                match("d", time = "garbled"),
            ),
        ).single()
        assertEquals(listOf("a", "b", "c", "d"), day.matches.map { it.id })
    }

    @Test
    fun searchMatchesTeamsShortNamesAndSportIgnoringCase() {
        val all = listOf(
            match("1", teamA = "Kirori Mal", teamB = "Hansraj"),
            match("2", sport = "Kabaddi", teamA = "Ramjas", teamB = "Hindu"),
            match("3", teamA = "Stephens", teamB = "Miranda"),
        )
        fun ids(search: String) = groupFixtures(all, FixtureQuery(search = search)).flatMap { it.matches }.map { it.id }
        assertEquals(listOf("1"), ids("  hansRAJ "))
        assertEquals(listOf("2"), ids("kabaddi"))
        assertEquals(listOf("3"), ids("MIR"))
        assertEquals(listOf("1", "2", "3"), ids(""))
        assertTrue(ids("nobody").isEmpty())
    }

    @Test
    fun sportFilterCombinesWithSearch() {
        val all = listOf(
            match("1", sport = "Football", teamA = "Alpha"),
            match("2", sport = "Cricket", teamA = "Alpha"),
            match("3", sport = "Cricket", teamA = "Gamma"),
        )
        val ids = groupFixtures(all, FixtureQuery(search = "alpha", sport = "cricket")).flatMap { it.matches }.map { it.id }
        assertEquals(listOf("2"), ids)
    }

    @Test
    fun sportsAreDistinctAndSorted() {
        val sports = fixtureSports(listOf(match("1", sport = "kabaddi"), match("2", sport = "Football"), match("3", sport = "Football"), match("4", sport = " ")))
        assertEquals(listOf("Football", "kabaddi"), sports)
    }

    private fun session(role: AdminRole?, vararg sports: String) = UserSession("u1", role = role, assignedSportIds = sports.toList())

    @Test
    fun scorersSeeOnlyTheirSportsAndNeverAFixtureWithoutOne() {
        val all = listOf(match("mine", sportId = "cricket"), match("other", sportId = "football"), match("unset"))
        // "unset" has no sport: the server refuses scorers' updates to it (NO_SPORT), so it's hidden.
        assertEquals(listOf("mine"), visibleTo(all, session(AdminRole.SCORER, "cricket")).map { it.id })
        assertEquals(emptyList(), visibleTo(all, session(AdminRole.SCORER)).map { it.id })
    }

    @Test
    fun coordinatorsSeeAndScoreOnlyTheirSportsNeverOneWithoutASport() {
        val all = listOf(match("mine", sportId = "cricket"), match("other", sportId = "football"), match("unset"))
        assertEquals(listOf("mine"), visibleTo(all, session(AdminRole.COORDINATOR, "cricket")).map { it.id })
        assertEquals(emptyList(), visibleTo(all, session(AdminRole.COORDINATOR)).map { it.id })
        assertEquals(setOf("cricket", "chess"), sportsScorableBy(session(AdminRole.COORDINATOR, "cricket", "chess")))
    }

    @Test
    fun everyOtherRoleSeesEveryFixture() {
        val all = listOf(match("mine", sportId = "cricket"), match("other", sportId = "football"), match("unset"))
        assertEquals(all, visibleTo(all, session(AdminRole.OWNER)))
        assertEquals(all, visibleTo(all, session(AdminRole.ORGANISER)))
        // Viewers read fixtures (Matches section) though they score nothing.
        assertEquals(all, visibleTo(all, session(AdminRole.VIEWER)))
    }

    @Test
    fun sportsScorableByFollowsTheRole() {
        assertEquals(null, sportsScorableBy(session(AdminRole.OWNER)))
        assertEquals(null, sportsScorableBy(session(AdminRole.ORGANISER)))
        assertEquals(setOf("cricket", "chess"), sportsScorableBy(session(AdminRole.SCORER, "cricket", "chess")))
        assertEquals(emptySet(), sportsScorableBy(session(AdminRole.DESK, "cricket")))
        assertEquals(emptySet(), sportsScorableBy(session(AdminRole.VIEWER)))
        assertEquals(emptySet(), sportsScorableBy(session(null)))
    }

    @Test
    fun kickoffLabelIsAlwaysIst() {
        assertEquals("10:00 AM IST", kickoffTimeLabel(match("a", kickoff = 1_739_507_400_000)))
        assertEquals("04:30 PM IST", kickoffTimeLabel(match("a", time = "04:30 PM IST")))
    }

    private fun record(id: String, vararg fields: Pair<String, String>) =
        CatalogRecord(id, JsonObject(fields.associate { it.first to JsonPrimitive(it.second) }))

    private val catalog = CatalogState(
        records = mapOf(
            CatalogKind.SPORTS to listOf(record("cricket"), record("chess")),
            CatalogKind.EVENTS to listOf(record("e-cricket", "sportId" to "cricket"), record("e-chess", "sportId" to "chess")),
            CatalogKind.TEAMS to listOf(record("t-cricket", "eventId" to "e-cricket"), record("t-chess", "eventId" to "e-chess")),
            CatalogKind.VENUES to listOf(record("main")),
        ),
    )

    private fun ids(state: CatalogState, kind: CatalogKind) = state.of(kind).map { it.id }

    @Test
    fun ownerAndOrganiserSeeTheWholeCatalogue() {
        listOf(AdminRole.OWNER, AdminRole.ORGANISER).forEach { role ->
            assertEquals(catalog, catalog.visibleTo(UserSession(role = role)))
        }
    }

    @Test
    fun coordinatorSeesOnlyEventsAndTeamsOfTheirSports() {
        val seen = catalog.visibleTo(UserSession(role = AdminRole.COORDINATOR, assignedSportIds = listOf("chess")))
        assertEquals(listOf("chess"), ids(seen, CatalogKind.SPORTS))
        assertEquals(listOf("e-chess"), ids(seen, CatalogKind.EVENTS))
        assertEquals(listOf("t-chess"), ids(seen, CatalogKind.TEAMS))
        assertEquals(listOf("main"), ids(seen, CatalogKind.VENUES))
    }

    @Test
    fun coordinatorWithNoSportsSeesNoSportEventsOrTeams() {
        val seen = catalog.visibleTo(UserSession(role = AdminRole.COORDINATOR))
        listOf(CatalogKind.SPORTS, CatalogKind.EVENTS, CatalogKind.TEAMS).forEach { assertEquals(emptyList(), ids(seen, it)) }
    }

    private fun mayEdit(session: UserSession, kind: CatalogKind, id: String) = catalog.mayEdit(session, kind, id)

    @Test
    fun ownerMayEditAnyRecord() {
        val owner = UserSession(role = AdminRole.OWNER)
        assertTrue(mayEdit(owner, CatalogKind.SPORTS, "cricket"))
        assertTrue(mayEdit(owner, CatalogKind.EVENTS, "e-chess"))
        assertTrue(mayEdit(owner, CatalogKind.VENUES, "main"))
    }

    @Test
    fun coordinatorMayEditOnlyEventsAndTeamsOfTheirSports() {
        val chess = UserSession(role = AdminRole.COORDINATOR, assignedSportIds = listOf("chess"))
        assertTrue(mayEdit(chess, CatalogKind.EVENTS, "e-chess"))
        assertTrue(mayEdit(chess, CatalogKind.TEAMS, "t-chess"))
        assertFalse(mayEdit(chess, CatalogKind.EVENTS, "e-cricket"))
        assertFalse(mayEdit(chess, CatalogKind.TEAMS, "t-cricket"))
        assertFalse(mayEdit(chess, CatalogKind.EVENTS, "unknown"))
        listOf(CatalogKind.SPORTS to "chess", CatalogKind.VENUES to "main", CatalogKind.COLLEGES to "x")
            .forEach { (kind, id) -> assertFalse(mayEdit(chess, kind, id)) }
    }
}
