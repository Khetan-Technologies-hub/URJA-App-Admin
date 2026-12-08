package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The shared start-match and live-score use case against a mock `publishMatchUpdate`. */
class MatchUpdateTest {
    private val upcoming = AdminMatch(id = "m1", teamA = "A", teamB = "B", scoreA = "0", scoreB = "0")
    private val live = upcoming.copy(status = MatchStatus.LIVE)
    private val ok = HttpStatusCode.OK to """{"result":{"matchId":"m1","status":"LIVE"}}"""

    /** Request bodies sent to the server, in order. */
    private val sent = mutableListOf<JsonObject>()

    private fun repository(
        vararg responses: Pair<HttpStatusCode, String?>,
        gate: CompletableDeferred<Unit>? = null,
    ): CallableMatchRepository {
        var call = 0
        val engine = MockEngine { request ->
            assertTrue(request.url.toString().endsWith("/publishMatchUpdate"))
            val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
            sent += body.getValue("data").jsonObject
            gate?.await()
            val (status, text) = responses[minOf(call++, responses.lastIndex)]
            if (text == null) throw IllegalStateException("network down")
            respond(text, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = FirebaseCallableClient(
            httpClient = HttpClient(engine),
            config = FirebaseFunctionsConfig("project-id", "asia-south1"),
            idTokenProvider = object : FirebaseIdTokenProvider {
                override suspend fun getIdToken(forceRefresh: Boolean): String = "token"
            },
        )
        return CallableMatchRepository(client)
    }

    private fun error(status: String, message: String) =
        HttpStatusCode.BadRequest to """{"error":{"status":"$status","message":"$message"}}"""

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

    @Test
    fun startSendsOnlyMatchIdAndLiveStatusAndConfirms() = runTest {
        var refreshed = 0
        val store = MatchUpdateStore(repository(ok), onConfirmed = { refreshed++ }, nowMillis = { 42L })

        val outcome = store.startMatch(upcoming, AdminRole.SCORER)

        assertEquals(1, sent.size)
        assertEquals(setOf("matchId", "status"), sent[0].keys)
        assertEquals("LIVE", sent[0].string("status"))
        val confirmed = assertIs<MatchUpdateOutcome.Confirmed>(outcome).update
        assertEquals(MatchAction.START, confirmed.action)
        assertEquals(MatchStatus.LIVE, confirmed.status)
        assertEquals(42L, confirmed.confirmedAtMillis)
        assertEquals(confirmed, store.state.value.lastConfirmed)
        assertEquals(1, refreshed)
    }

    @Test
    fun scoreUpdateSendsBothTrimmedScoresAndShowsWhatTheServerAccepted() = runTest {
        val store = MatchUpdateStore(repository(ok), nowMillis = { 7L })

        val outcome = store.publishScore(live, AdminRole.ORGANISER, " 164/4 ", "3")

        assertEquals("164/4", sent.single().string("scoreA"))
        assertEquals("3", sent.single().string("scoreB"))
        assertEquals("LIVE", sent.single().string("status"))
        val confirmed = assertIs<MatchUpdateOutcome.Confirmed>(outcome).update
        assertEquals("164/4" to "3", confirmed.scoreA to confirmed.scoreB)
        assertFalse(store.state.value.isSending)
        assertNull(store.state.value.error)
    }

    @Test
    fun invalidScoresAreBlockedByTheSharedRuleAndNothingIsSent() = runTest {
        val store = MatchUpdateStore(repository(ok))

        val outcome = store.publishScore(live, AdminRole.OWNER, "", "x".repeat(SCORE_MAX_LENGTH + 1))

        assertEquals(
            listOf(ScoreBlockReason.SCORE_A_EMPTY, ScoreBlockReason.SCORE_B_TOO_LONG),
            assertIs<MatchUpdateOutcome.ScoreBlocked>(outcome).reasons,
        )
        assertTrue(sent.isEmpty())
    }

    @Test
    fun startIsBlockedForALiveMatchWithoutCallingTheServer() = runTest {
        val store = MatchUpdateStore(repository(ok))
        val outcome = store.startMatch(live, AdminRole.OWNER)
        assertEquals(StartBlockReason.MATCH_NOT_UPCOMING, assertIs<MatchUpdateOutcome.StartBlocked>(outcome).reason)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun invalidTransitionShowsTheServerMessage() = runTest {
        val store = MatchUpdateStore(repository(error("FAILED_PRECONDITION", "Cannot transition match from LIVE to LIVE.")))

        val outcome = store.startMatch(upcoming, AdminRole.OWNER)

        val failed = assertIs<MatchUpdateOutcome.Failed>(outcome)
        assertEquals(MatchUpdateError.INVALID_TRANSITION, failed.error)
        assertEquals("Cannot transition match from LIVE to LIVE.", failed.serverMessage)
        assertEquals(MatchUpdateError.INVALID_TRANSITION, store.state.value.error)
        assertNull(store.state.value.lastConfirmed)
    }

    @Test
    fun callableErrorsMapToTypedReasons() = runTest {
        val cases = mapOf(
            "INVALID_ARGUMENT" to MatchUpdateError.INVALID_SCORE,
            "PERMISSION_DENIED" to MatchUpdateError.NO_PERMISSION,
            "UNAUTHENTICATED" to MatchUpdateError.NOT_SIGNED_IN,
            "NOT_FOUND" to MatchUpdateError.NOT_FOUND,
            "DATA_LOSS" to MatchUpdateError.DATA_PROBLEM,
            "INTERNAL" to MatchUpdateError.UNKNOWN,
        )
        cases.forEach { (status, expected) ->
            val outcome = MatchUpdateStore(repository(error(status, "nope"))).publishScore(live, AdminRole.OWNER, "1", "0")
            assertEquals(expected, assertIs<MatchUpdateOutcome.Failed>(outcome).error, status)
        }
    }

    @Test
    fun aFailureKeepsTheLastConfirmedScoreAndMarksItStale() = runTest {
        val store = MatchUpdateStore(repository(ok, HttpStatusCode.OK to null))
        store.publishScore(live, AdminRole.SCORER, "1", "0")

        val outcome = store.publishScore(live, AdminRole.SCORER, "2", "0")

        assertEquals(MatchUpdateError.OFFLINE, assertIs<MatchUpdateOutcome.Failed>(outcome).error)
        val state = store.state.value
        assertEquals("1", state.lastConfirmed?.scoreA)
        assertTrue(state.isStale)
        assertFalse(state.isSending)
    }

    @Test
    fun anUnexpectedAnswerIsNeverShownAsSuccess() = runTest {
        val store = MatchUpdateStore(repository(HttpStatusCode.OK to """{"result":{"matchId":"other","status":"LIVE"}}"""))
        val outcome = store.publishScore(live, AdminRole.OWNER, "1", "0")
        assertEquals(MatchUpdateError.UNKNOWN, assertIs<MatchUpdateOutcome.Failed>(outcome).error)
        assertNull(store.state.value.lastConfirmed)
    }

    @Test
    fun aDoubleTapSendsOneUpdate() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = MatchUpdateStore(repository(ok, gate = gate))

        val first = async { store.publishScore(live, AdminRole.SCORER, "1", "0") }
        runCurrent()
        assertEquals(MatchAction.SCORE, store.state.value.sending)
        val second = store.publishScore(live, AdminRole.SCORER, "1", "0")
        gate.complete(Unit)

        assertEquals(MatchUpdateOutcome.Ignored, second)
        assertIs<MatchUpdateOutcome.Confirmed>(first.await())
        assertEquals(1, sent.size)
    }

    @Test
    fun aFailedRefreshAfterConfirmationStillReportsTheConfirmedUpdate() = runTest {
        val store = MatchUpdateStore(repository(ok), onConfirmed = { error("refresh failed") })
        assertIs<MatchUpdateOutcome.Confirmed>(store.startMatch(upcoming, AdminRole.OWNER))
        assertNull(store.state.value.error)
    }

    @Test
    fun unconfiguredBuildReportsNotConfigured() = runTest {
        val outcome = MatchUpdateStore(CallableMatchRepository(null)).startMatch(upcoming, AdminRole.OWNER)
        assertEquals(MatchUpdateError.NOT_CONFIGURED, assertIs<MatchUpdateOutcome.Failed>(outcome).error)
    }
}
