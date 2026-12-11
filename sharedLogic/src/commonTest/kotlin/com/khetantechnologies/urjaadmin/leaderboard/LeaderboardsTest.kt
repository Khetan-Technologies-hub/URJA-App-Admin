package com.khetantechnologies.urjaadmin.leaderboard

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.i18n.Strings
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Leaderboards (#10): only server values, ranked by leaderboard points; failures keep the last boards. */
class LeaderboardsTest {
    private val answer = Json.parseToJsonElement(
        """
        {"individual":[
          {"rank":2,"displayName":"Ravi","college":"PEC","totalPoints":150,"predictionsWon":1,"predictionsGraded":2,"availablePoints":9999},
          {"rank":1,"displayName":"Asha","college":"TIET","totalPoints":550,"predictionsWon":1,"predictionsGraded":1}
        ],
        "colleges":[{"rank":1,"collegeId":"col_tiet","college":"TIET","totalPoints":650,"members":2}],
        "updatedAt":"2027-02-19T11:00:00.000Z",
        "me":null}
        """.trimIndent(),
    )

    @Test
    fun onlyLeaderboardPointsAreReadAndRowsFollowTheServersRanks() {
        val boards = parseLeaderboards(answer)!!
        assertEquals(listOf("Asha", "Ravi"), boards.individual.map { it.displayName })
        assertEquals(listOf("Asha"), boards.leaders.map { it.displayName })
        assertEquals(550, boards.leaders.single().leaderboardPoints)
        assertEquals(150, boards.individual[1].leaderboardPoints, "a wallet field in the answer is ignored")
        assertEquals("TIET" to 650, boards.colleges.single().let { it.college to it.leaderboardPoints })
        assertEquals(1_803_034_800_000L, boards.updatedAtMillis)
        assertNull(parseLeaderboards(Json.parseToJsonElement("""{"individual":[]}""")), "a malformed answer is not shown")
        assertTrue(parseLeaderboards(Json.parseToJsonElement("""{"individual":[],"colleges":[]}"""))!!.leaders.isEmpty())
    }

    @Test
    fun athletesTiedAtTheTopAllLead() {
        val boards = parseLeaderboards(
            Json.parseToJsonElement(
                """{"individual":[{"rank":1,"displayName":"Athlete","college":"TIET","totalPoints":100},
                {"rank":1,"displayName":"Athlete","college":null,"collegeId":"col_pec","totalPoints":100},
                {"rank":3,"displayName":"Ravi","totalPoints":50}],"colleges":[]}""",
            ),
        )!!
        assertEquals(2, boards.leaders.size)
        assertEquals(listOf("TIET", ""), boards.leaders.map { it.college }, "a college id is never shown as a name")
    }

    /** `getLeaderboards` as URJA Users `main` returned it on the emulator, with a tie at the top. */
    @Test
    fun readsTheServersAnswerWithATieAtTheTop() {
        val result = Json.parseToJsonElement(
            """{"individual":[{"rank":1,"displayName":"Athlete","collegeId":"col_tiet","college":"TIET","totalPoints":100,"predictionsWon":1,"predictionsGraded":1},
            {"rank":1,"displayName":"Athlete","collegeId":"col_pec","college":null,"totalPoints":100,"predictionsWon":1,"predictionsGraded":1},
            {"rank":3,"displayName":"Ravi","collegeId":"col_pec","college":"PEC","totalPoints":50,"predictionsWon":1,"predictionsGraded":2}],
            "colleges":[{"rank":1,"collegeId":"col_pec","college":"col_pec","totalPoints":150,"members":2},
            {"rank":2,"collegeId":"col_tiet","college":"TIET","totalPoints":100,"members":1}],
            "updatedAt":"2026-12-11T07:12:14.352Z","me":null}""",
        )
        val boards = parseLeaderboards(result)!!
        assertEquals(listOf(1, 1, 3), boards.individual.map { it.rank })
        assertEquals(2, boards.leaders.size)
        assertEquals(listOf(150, 100), boards.colleges.map { it.leaderboardPoints })
    }

    private class Fake(var failure: AdminCallException? = null) : LeaderboardRepository {
        var calls = 0
        override suspend fun getLeaderboards(): Leaderboards {
            calls++
            failure?.let { throw it }
            return parseLeaderboards(Json.parseToJsonElement("""{"individual":[{"rank":1,"displayName":"Asha","totalPoints":550}],"colleges":[]}"""))!!
        }
    }

    @Test
    fun aFailedRefreshKeepsTheLastBoardsMarkedStale() = runTest {
        val fake = Fake()
        val store = LeaderboardStore(fake, nowMillis = { 5L })
        store.loadIfNeeded()
        assertEquals("Asha", store.state.value.boards?.leaders?.single()?.displayName)
        store.loadIfNeeded()
        assertEquals(1, fake.calls, "opening the section again keeps the loaded boards")
        fake.failure = AdminCallException(AdminCallError.OFFLINE)
        store.refresh()
        assertTrue(store.state.value.stale)
        assertEquals(AdminCallError.OFFLINE, store.state.value.error)
        assertEquals("Asha", store.state.value.boards?.leaders?.single()?.displayName)

        val first = LeaderboardStore(Fake(AdminCallException(AdminCallError.OFFLINE)))
        first.refresh()
        assertNull(first.state.value.boards)
        assertEquals(Strings.call_error_offline_load, first.state.value.errorKey, "worded for a load")
    }

    @Test
    fun aServerWithoutTheCallableSaysLeaderboardsArentAvailable() {
        val missing = AdminCallException(AdminCallError.UNKNOWN, cause = FirebaseCallableException("HTTP_404", "Not Found"))
        assertEquals(Strings.leaderboard_error_not_available, leaderboardErrorKey(missing))
        assertEquals(Strings.call_error_unknown_load, leaderboardErrorKey(AdminCallException(AdminCallError.UNKNOWN)))
    }
}
