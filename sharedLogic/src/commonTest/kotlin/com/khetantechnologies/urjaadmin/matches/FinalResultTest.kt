package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.model.AdminBonusQuestion
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The final-result rule (#8), which mirrors the server's `validateFinalResult`, and the use case. */
class FinalResultTest {
    private val questions = listOf(
        AdminBonusQuestion(id = "q_margin", prompt = "Winning margin", pointsReward = 150, options = listOf("1 goal", "2+ goals")),
        AdminBonusQuestion(id = "q_top", prompt = "Top scorer", pointsReward = 200, options = listOf("Asha", "Ravi")),
    )
    private val live = AdminMatch(
        id = "m1", teamA = "North Campus", teamAShort = "NCC", teamB = "River Valley", teamBShort = "RVC",
        scoreA = "2", scoreB = "1", status = MatchStatus.LIVE, bonusQuestions = questions,
    )
    private val complete = FinalResultDraft("2", "1", "North Campus", mapOf("q_margin" to "1 goal", "q_top" to "Asha"))

    private val sent = mutableListOf<JsonObject>()

    private fun repository(status: HttpStatusCode, body: String): CallableMatchRepository {
        val engine = MockEngine { request ->
            sent += Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("data").jsonObject
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return CallableMatchRepository(
            FirebaseCallableClient(
                httpClient = HttpClient(engine),
                config = FirebaseFunctionsConfig("project-id", "asia-south1"),
                idTokenProvider = object : FirebaseIdTokenProvider {
                    override suspend fun getIdToken(forceRefresh: Boolean): String = "token"
                },
            ),
        )
    }

    private val completed = HttpStatusCode.OK to """{"result":{"matchId":"m1","status":"COMPLETED"}}"""

    @Test
    fun aNewDraftPreselectsNothing() {
        val draft = finalDraftFor(live)
        assertEquals("2" to "1", draft.scoreA to draft.scoreB)
        assertNull(draft.winner)
        assertTrue(draft.answers.isEmpty())
        assertEquals(
            listOf(FinalBlockReason.WINNER_MISSING, FinalBlockReason.ANSWER_MISSING),
            validateFinalResult(live, AdminRole.ORGANISER, draft),
        )
        assertEquals(listOf("q_margin", "q_top"), unansweredQuestions(live, draft))
    }

    @Test
    fun theRuleMatchesTheServer() {
        assertTrue(validateFinalResult(live, AdminRole.SCORER, complete).isEmpty())
        // Winner must be a match team, by its full name.
        assertEquals(listOf(FinalBlockReason.WINNER_INVALID), validateFinalResult(live, AdminRole.OWNER, complete.copy(winner = "NCC")))
        // Every question needs exactly one answer from its options.
        assertEquals(
            listOf(FinalBlockReason.ANSWER_MISSING),
            validateFinalResult(live, AdminRole.OWNER, complete.copy(answers = mapOf("q_margin" to "1 goal"))),
        )
        assertEquals(
            listOf(FinalBlockReason.ANSWER_INVALID),
            validateFinalResult(live, AdminRole.OWNER, complete.copy(answers = complete.answers + ("q_top" to "Someone"))),
        )
        assertEquals(
            listOf(FinalBlockReason.ANSWER_INVALID),
            validateFinalResult(live, AdminRole.OWNER, complete.copy(answers = complete.answers + ("q_other" to "x"))),
        )
        // A match without questions needs only the winner.
        assertTrue(validateFinalResult(live.copy(bonusQuestions = emptyList()), AdminRole.OWNER, complete.copy(answers = emptyMap())).isEmpty())
        // Scores follow the live score rule; state and role are checked too.
        assertEquals(
            listOf(FinalBlockReason.SCORE_A_EMPTY, FinalBlockReason.SCORE_B_TOO_LONG),
            validateFinalResult(live, AdminRole.OWNER, complete.copy(scoreA = " ", scoreB = "x".repeat(SCORE_MAX_LENGTH + 1))),
        )
        assertEquals(listOf(FinalBlockReason.MATCH_NOT_LIVE), validateFinalResult(live.copy(status = MatchStatus.UPCOMING), AdminRole.OWNER, complete))
        assertEquals(listOf(FinalBlockReason.MATCH_NOT_LIVE), validateFinalResult(live.copy(status = MatchStatus.COMPLETED), AdminRole.OWNER, complete))
        assertEquals(listOf(FinalBlockReason.NOT_ALLOWED), validateFinalResult(live, AdminRole.VIEWER, complete))
    }

    @Test
    fun finaliseSendsTheResultAndShowsTheCompletedMatchFromTheConfirmation() = runTest {
        val (status, body) = completed
        val store = MatchUpdateStore(repository(status, body), nowMillis = { 9L })

        val outcome = store.finaliseMatch(live, AdminRole.ORGANISER, complete.copy(scoreA = " 2 "))

        val data = sent.single()
        assertEquals(setOf("matchId", "status", "scoreA", "scoreB", "officialWinner", "officialBonusAnswers"), data.keys)
        assertEquals("COMPLETED", data.getValue("status").jsonPrimitive.content)
        assertEquals("2", data.getValue("scoreA").jsonPrimitive.content)
        assertEquals("North Campus", data.getValue("officialWinner").jsonPrimitive.content)
        assertEquals("Asha", data.getValue("officialBonusAnswers").jsonObject.getValue("q_top").jsonPrimitive.content)
        val confirmed = assertIs<MatchUpdateOutcome.Confirmed>(outcome).update
        assertEquals(MatchAction.FINALISE, confirmed.action)

        val shown = withConfirmed(live, confirmed, fixturesUpdatedMillis = 1L)
        assertEquals(MatchStatus.COMPLETED, shown.status)
        assertEquals("North Campus", shown.officialWinner)
        assertEquals("1 goal", shown.bonusQuestions.first { it.id == "q_margin" }.officialAnswer)
    }

    @Test
    fun anIncompleteResultIsNeverSent() = runTest {
        val (status, body) = completed
        val store = MatchUpdateStore(repository(status, body))
        val outcome = store.finaliseMatch(live, AdminRole.OWNER, complete.copy(winner = null))
        assertEquals(listOf(FinalBlockReason.WINNER_MISSING), assertIs<MatchUpdateOutcome.FinalBlocked>(outcome).reasons)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun aRefusalShowsTheServerReasonAndChangesNothing() = runTest {
        val store = MatchUpdateStore(
            repository(HttpStatusCode.BadRequest, """{"error":{"status":"FAILED_PRECONDITION","message":"Cannot transition match from COMPLETED to COMPLETED."}}"""),
        )
        val outcome = store.finaliseMatch(live, AdminRole.OWNER, complete)
        assertEquals(MatchUpdateError.INVALID_TRANSITION, assertIs<MatchUpdateOutcome.Failed>(outcome).error)
        assertEquals("Cannot transition match from COMPLETED to COMPLETED.", store.state.value.serverMessage)
        assertNull(store.state.value.lastConfirmed)
    }

    @Test
    fun anAnswerOtherThanCompletedIsNotASuccess() = runTest {
        val store = MatchUpdateStore(repository(HttpStatusCode.OK, """{"result":{"matchId":"m1","status":"LIVE"}}"""))
        val outcome = store.finaliseMatch(live, AdminRole.OWNER, complete)
        assertEquals(MatchUpdateError.UNKNOWN, assertIs<MatchUpdateOutcome.Failed>(outcome).error)
    }

    @Test
    fun aDraftSurvivesBeingSavedAsText() {
        val empty = FinalResultDraft(scoreA = "164/4", scoreB = "3")
        assertEquals(empty, finalDraftFromSaved(empty.toSaved()), "no winner stays no winner")
        val full = FinalResultDraft("166/4", "3", "River Valley", mapOf("q_top" to "Ravi", "q_margin" to "1-20 runs"))
        assertEquals(full, finalDraftFromSaved(full.toSaved()))
        assertEquals(null, finalDraftFromSaved(listOf("only", "two")))
        assertEquals(null, finalDraftFromSaved(listOf("a", "b", "c", "dangling")))
    }
}
