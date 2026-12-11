package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.auth.AuthRepository
import com.khetantechnologies.urjaadmin.auth.FakeGoogle
import com.khetantechnologies.urjaadmin.auth.FakeTokenStore
import com.khetantechnologies.urjaadmin.auth.FirebaseRestAuth
import com.khetantechnologies.urjaadmin.auth.GoogleCredential
import com.khetantechnologies.urjaadmin.auth.IdTokenClaims
import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Start match and live scores against the real `publishMatchUpdate` in the Functions emulator
 * (ticket #7). Opt-in: from the URJA Users repo run
 *
 * ```
 * firebase emulators:start --only auth,firestore,functions --project demo-urja-admin
 * ```
 *
 * then set `URJA_AUTH_EMULATOR=http://127.0.0.1:9099`,
 * `URJA_FIRESTORE_EMULATOR=http://127.0.0.1:8080` and
 * `URJA_FUNCTIONS_EMULATOR=http://127.0.0.1:5001`.
 */
class MatchUpdateEmulatorTest {
    private val auth = System.getenv("URJA_AUTH_EMULATOR")?.trimEnd('/')
    private val firestore = System.getenv("URJA_FIRESTORE_EMULATOR")?.trimEnd('/')
    private val functions = System.getenv("URJA_FUNCTIONS_EMULATOR")?.trimEnd('/')
    private val projectId = System.getenv("URJA_FIREBASE_PROJECT_ID") ?: "demo-urja-admin"
    private val region = System.getenv("URJA_FUNCTIONS_REGION") ?: "us-central1"

    @Test
    fun startThenScoreAgainstTheEmulator() = runBlocking {
        if (auth == null || firestore == null || functions == null) {
            println("MatchUpdateEmulatorTest skipped: set URJA_AUTH_EMULATOR, URJA_FIRESTORE_EMULATOR and URJA_FUNCTIONS_EMULATOR")
            return@runBlocking
        }
        val http = HttpClient(CIO)
        try {
            val config = FirebaseFunctionsConfig(
                projectId = projectId,
                region = region,
                emulatorBaseUrl = functions,
                apiKey = "emulator-api-key",
                authEmulatorUrl = auth,
            )
            val suffix = System.currentTimeMillis()
            val matchId = "t7-$suffix"
            seedUpcomingMatch(http, matchId)

            // Sign in through the app flow as an organizer.
            val rest = FirebaseRestAuth(http, config)
            val account = GoogleCredential(
                buildJsonObject {
                    put("sub", "scorer-$suffix")
                    put("email", "scorer-$suffix@example.com")
                    put("email_verified", true)
                }.toString(),
            )
            val uid = assertNotNull(IdTokenClaims.decode(rest.signInWithGoogle(account).idToken)).userId
            setCustomClaims(http, uid, """{"role":"organiser","organizer":true}""")
            val session = AuthRepository(rest, FakeGoogle { account }, FakeTokenStore())
            session.signIn()

            val repository = CallableMatchRepository(FirebaseCallableClient(http, config, session))
            suspend fun serverMatch(): AdminMatch = repository.getMatches().first { it.id == matchId }
            var refreshed = 0
            val store = MatchUpdateStore(repository, onConfirmed = { refreshed++ })

            // UPCOMING → LIVE
            val upcoming = serverMatch()
            assertEquals(MatchStatus.UPCOMING, upcoming.status)
            assertIs<MatchUpdateOutcome.Confirmed>(store.startMatch(upcoming, AdminRole.ORGANISER))
            assertEquals(MatchStatus.LIVE, serverMatch().status)

            // A second start, e.g. from a stale screen, is refused with the server's message.
            val again = assertIs<MatchUpdateOutcome.Failed>(store.startMatch(upcoming, AdminRole.ORGANISER))
            assertEquals(MatchUpdateError.INVALID_TRANSITION, again.error)
            assertTrue(again.serverMessage.orEmpty().contains("Cannot transition"), again.serverMessage)

            // LIVE score update, confirmed and visible in getMatches.
            val live = serverMatch()
            val scored = assertIs<MatchUpdateOutcome.Confirmed>(store.publishScore(live, AdminRole.ORGANISER, "164/4", "3"))
            assertEquals("164/4" to "3", scored.update.scoreA to scored.update.scoreB)
            assertEquals("164/4" to "3", serverMatch().let { it.scoreA to it.scoreB })
            assertEquals(2, refreshed)

            // The server enforces the same score rule the shared validation does.
            val tooLong = "x".repeat(SCORE_MAX_LENGTH + 1)
            val refused = assertFailsWith<MatchUpdateException> { repository.publishLiveScore(matchId, tooLong, "3") }
            assertEquals(MatchUpdateError.INVALID_SCORE, refused.reason)
            val blank = assertFailsWith<MatchUpdateException> { repository.publishLiveScore(matchId, " ", "3") }
            assertEquals(MatchUpdateError.INVALID_SCORE, blank.reason)
            repository.publishLiveScore(matchId, "x".repeat(SCORE_MAX_LENGTH), "3")
        } finally {
            http.close()
        }
    }

    /** Writes a complete `matches/{id}` document that `readMatch` accepts (specification §5.9). */
    private suspend fun seedUpcomingMatch(http: HttpClient, matchId: String) {
        fun str(value: String) = """{"stringValue":"$value"}"""
        fun int(value: Int) = """{"integerValue":"$value"}"""
        val fields = mapOf(
            "sport" to str("Cricket"), "stage" to str("League"), "dayNumber" to int(1),
            "dayLabel" to str("Day 1 · 12 Feb"), "startTimeLabel" to str("10:00 AM IST"),
            "countdownLabel" to str(""), "clockOrDetail" to str(""), "venueId" to str("ground"),
            "venueName" to str("Main ground"), "teamA" to str("North Campus"), "teamAShort" to str("NCC"),
            "teamB" to str("River Valley"), "teamBShort" to str("RVC"), "scoreA" to str("0"),
            "scoreB" to str("0"), "status" to str("UPCOMING"), "isStreamed" to """{"booleanValue":false}""",
            "streamChannel" to str(""), "streamViewers" to int(0),
            "bonusQuestions" to """{"arrayValue":{}}""", "officialBonusAnswers" to """{"mapValue":{}}""",
        ).entries.joinToString(",") { (key, value) -> "\"$key\":$value" }
        val response = http.patch("$firestore/v1/projects/$projectId/databases/(default)/documents/matches/$matchId") {
            header("Authorization", "Bearer owner")
            contentType(ContentType.Application.Json)
            setBody("""{"fields":{$fields}}""")
        }
        check(response.status.isSuccess()) { "Seeding the match failed: ${response.bodyAsText()}" }
    }

    private suspend fun setCustomClaims(http: HttpClient, uid: String, claims: String) {
        val response = http.post("$auth/identitytoolkit.googleapis.com/v1/projects/$projectId/accounts:update") {
            header("Authorization", "Bearer owner")
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { put("localId", uid); put("customAttributes", claims) }.toString())
        }
        check(response.status.isSuccess()) { "Setting claims failed: ${response.bodyAsText()}" }
    }
}
