package com.khetantechnologies.urjaadmin.scoring

import com.khetantechnologies.urjaadmin.matches.MatchUpdateError
import com.khetantechnologies.urjaadmin.matches.MatchUpdateException
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The scorer portal's queue, Undo and resume (ticket #21). */
class ScorerBoardTest {
    private val cricket = TestScoring.cricket
    private val live = AdminMatch(id = "m1", sport = "Cricket", teamA = "A", teamB = "B", scoreA = "0/0 (0.0)", scoreB = "0/0 (0.0)", status = MatchStatus.LIVE)

    private class Server : MatchUpdateRepository {
        val sent = mutableListOf<Pair<String, String>>()
        var gate: CompletableDeferred<Unit>? = null
        var failNext = false
        var starts = 0
        override suspend fun startMatch(matchId: String) {
            starts++
        }
        override suspend fun publishFinalResult(matchId: String, scoreA: String, scoreB: String, officialWinner: String, officialBonusAnswers: Map<String, String>) =
            error("not used by this test")
        override suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String) {
            gate?.await()
            if (failNext) {
                failNext = false
                throw MatchUpdateException(MatchUpdateError.OFFLINE)
            }
            sent += scoreA to scoreB
        }
    }

    @Test
    fun scoresParseBackIntoCounters() {
        assertEquals(mapOf("runs" to 164, "wickets" to 4, "balls" to 110), ScoringEngine.parse(cricket.scoreTemplate, "164/4 (18.2)"))
        assertNull(ScoringEngine.parse(cricket.scoreTemplate, "164 for 4"))
        assertNull(ScoringEngine.parse(cricket.scoreTemplate, "164/4 (18.7)"))
        assertEquals(mapOf("wins" to 2, "draws" to 1), ScoringEngine.parse("{wins}W {draws}D", "2W 1D"))
        listOf(TestScoring.cricket, TestScoring.basketball, TestScoring.chess).forEach { preset ->
            var board = ScoringEngine.start(preset)
            preset.buttons.take(3).forEach { board = ScoringEngine.press(board, Side.A, it.id) }
            assertEquals(board.a, ScoringEngine.parse(preset.scoreTemplate, board.scoreA))
        }
    }

    @Test
    fun eachTapSendsOneUpdateInOrder() = runTest {
        val server = Server()
        val store = ScorerBoardStore(live, cricket, server, nowMillis = { 7L })
        store.tap(Side.A, "four")
        store.tap(Side.A, "six")
        store.tap(Side.B, "wicket")
        assertEquals(listOf("4/0 (0.1)" to "0/0 (0.0)", "10/0 (0.2)" to "0/0 (0.0)", "10/0 (0.2)" to "0/1 (0.1)"), server.sent)
        val state = store.state.value
        assertEquals(ConfirmedScore("10/0 (0.2)", "0/1 (0.1)", 7L), state.confirmed)
        assertTrue(state.pending.isEmpty())
    }

    @Test
    fun tapsDuringARequestQueueAndUndoDropsAnUnsentTap() = runTest {
        val server = Server()
        val gate = CompletableDeferred<Unit>()
        server.gate = gate
        val store = ScorerBoardStore(live, cricket, server)
        launch { store.tap(Side.A, "four") }
        runCurrent()
        assertTrue(store.state.value.sending)
        store.tap(Side.A, "six")
        store.tap(Side.A, "one")
        assertEquals(3, store.state.value.pending.size)
        store.undo() // "one" was never sent: dropped.
        assertEquals(2, store.state.value.pending.size)
        assertEquals("10/0 (0.2)", store.state.value.board.scoreA)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("4/0 (0.1)", "10/0 (0.2)"), server.sent.map { it.first })
    }

    @Test
    fun undoOfASentTapSendsACorrection() = runTest {
        val server = Server()
        val store = ScorerBoardStore(live, cricket, server)
        store.tap(Side.A, "six")
        store.undo()
        assertEquals(listOf("6/0 (0.1)", "0/0 (0.0)"), server.sent.map { it.first })
        assertEquals("0/0 (0.0)", store.state.value.confirmed?.scoreA)
    }

    @Test
    fun aFailureStopsTheQueueKeepsTheConfirmedScoreAndRetryNeverDoubleCounts() = runTest {
        val server = Server()
        val store = ScorerBoardStore(live, cricket, server)
        store.tap(Side.A, "four")
        server.failNext = true
        store.tap(Side.A, "six")
        store.tap(Side.A, "one")
        var state = store.state.value
        assertEquals(MatchUpdateError.OFFLINE, state.error)
        assertTrue(state.stale)
        assertEquals("4/0 (0.1)", state.confirmed?.scoreA)
        assertEquals(2, state.pending.size)
        store.retry()
        state = store.state.value
        assertNull(state.error)
        assertEquals(listOf("4/0 (0.1)", "10/0 (0.2)", "11/0 (0.3)"), server.sent.map { it.first })
        assertEquals("11/0 (0.3)", state.confirmed?.scoreA)
    }

    @Test
    fun aLiveMatchResumesFromItsScoreOrAsksBeforeCountingFromZero() = runTest {
        val server = Server()
        val resumed = ScorerBoardStore(live.copy(scoreA = "100/2 (10.0)"), cricket, server)
        assertFalse(resumed.state.value.needsZeroConfirm)
        resumed.tap(Side.A, "four")
        assertEquals("104/2 (10.1)", server.sent.single().first)

        val unreadable = ScorerBoardStore(live.copy(scoreA = "164 for 4"), cricket, server)
        assertTrue(unreadable.state.value.needsZeroConfirm)
        assertEquals(TapBlock.CONFIRM_ZERO, unreadable.tap(Side.A, "four"))
        unreadable.startFromZero()
        assertNull(unreadable.tap(Side.A, "four"))
        assertEquals("4/0 (0.1)", server.sent.last().first)
    }

    @Test
    fun anUpcomingMatchStartsThenScores() = runTest {
        val server = Server()
        val store = ScorerBoardStore(live.copy(status = MatchStatus.UPCOMING, scoreA = "—", scoreB = "—"), cricket, server)
        assertEquals(TapBlock.NOT_LIVE, store.tap(Side.A, "four"))
        store.startMatch()
        assertEquals(1, server.starts)
        assertEquals(MatchStatus.LIVE, store.state.value.status)
        store.tap(Side.A, "four")
        assertEquals("4/0 (0.1)" to "0/0 (0.0)", server.sent.single())
    }

    @Test
    fun definitionsMatchBySportIdOnlyNeverByName() {
        val sports = listOf(SportScoring("cricket", "Cricket", cricket), SportScoring("football", "Football", null))
        assertEquals("cricket", scoringFor(live.copy(sportId = "cricket"), sports)?.id)
        assertEquals("football", scoringFor(live.copy(sportId = "football"), sports)?.id)
        // Same name as a sport, but no sportId: not guessed.
        assertNull(scoringFor(live.copy(sport = "Cricket", sportId = null), sports))
        assertNull(scoringFor(live.copy(sportId = "chess"), sports))
    }

    @Test
    fun undoAfterAFailedSendQueuesACorrectionNotADrop() = runTest {
        // The failed "six" may have reached the server, so undoing it must send the old score.
        val server = Server()
        val store = ScorerBoardStore(live, cricket, server)
        server.failNext = true
        store.tap(Side.A, "six")
        assertTrue(store.state.value.stale)
        assertTrue(store.state.value.pending.single().attempted)

        store.undo()
        assertEquals(2, store.state.value.pending.size, "a correction is queued behind the failed tap")
        store.retry()
        assertEquals(listOf("6/0 (0.1)", "0/0 (0.0)"), server.sent.map { it.first })
        assertEquals("0/0 (0.0)", store.state.value.confirmed?.scoreA)
        assertTrue(store.state.value.pending.isEmpty())
    }

    @Test
    fun aLiveMatchShowsItsServerScoreAsConfirmedBeforeAnyTap() {
        val store = ScorerBoardStore(live.copy(scoreA = "100/2 (10.0)"), cricket, Server(), loadedAtMillis = 42L)
        assertEquals(ConfirmedScore("100/2 (10.0)", "0/0 (0.0)", 42L), store.state.value.confirmed)
        val upcoming = ScorerBoardStore(live.copy(status = MatchStatus.UPCOMING), cricket, Server(), loadedAtMillis = 42L)
        assertNull(upcoming.state.value.confirmed)
    }

    @Test
    fun aFailedDefinitionsLoadCanBeRetried() = runTest {
        var calls = 0
        val store = ScoringDefinitionsStore {
            calls++
            if (calls == 1) throw com.khetantechnologies.urjaadmin.data.AdminCallException(com.khetantechnologies.urjaadmin.data.AdminCallError.OFFLINE)
            listOf(SportScoring("cricket", "Cricket", cricket))
        }
        store.load()
        assertEquals(DefinitionsState.Failed(com.khetantechnologies.urjaadmin.data.AdminCallError.OFFLINE), store.state.value)
        store.load()
        assertEquals("cricket", (store.state.value as DefinitionsState.Loaded).sports.single().id)
        store.load() // Loaded: no further call.
        assertEquals(2, calls)
    }
}
