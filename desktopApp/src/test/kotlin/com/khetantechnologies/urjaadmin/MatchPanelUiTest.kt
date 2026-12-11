package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.auth.AuthRepository
import com.khetantechnologies.urjaadmin.auth.FirebaseRestAuth
import com.khetantechnologies.urjaadmin.auth.GoogleCredential
import com.khetantechnologies.urjaadmin.auth.GoogleIdTokenSource
import com.khetantechnologies.urjaadmin.auth.SecureTokenStore
import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.matches.CallableMatchRepository
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.matches.MatchUpdateError
import com.khetantechnologies.urjaadmin.matches.MatchUpdateException
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.matches.MatchesScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Clicks through the real Matches screen and match panel (ticket #7): open an upcoming match,
 * start it through the confirmation dialog, see the server confirmation, try invalid scores,
 * double-click Post score, and see a failure keep the last confirmed score.
 *
 * [againstFakeServer] always runs. [againstEmulator] runs the same clicks against the real
 * `publishMatchUpdate` when the `URJA_*_EMULATOR` variables are set (see
 * `MatchUpdateEmulatorTest` in `sharedLogic` for the commands).
 */
@OptIn(ExperimentalTestApi::class)
class MatchPanelUiTest {
    private val session = UserSession("u1", "scorer@example.com", "Scorer", AdminRole.SCORER, assignedSportIds = listOf("cricket"))

    /** Counts what the panel actually sends, whatever server is behind it. */
    private class Counting(
        private val inner: MatchUpdateRepository,
        /** Holds each score update this long first, so a second click lands while it is in flight. */
        @Volatile var scoreDelayMs: Long = 0,
    ) : MatchUpdateRepository {
        val starts = AtomicInteger()
        val scores = AtomicInteger()
        val finals = AtomicInteger()
        override suspend fun startMatch(matchId: String) {
            starts.incrementAndGet()
            inner.startMatch(matchId)
        }
        override suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String) {
            scores.incrementAndGet()
            if (scoreDelayMs > 0) kotlinx.coroutines.delay(scoreDelayMs)
            inner.publishLiveScore(matchId, scoreA, scoreB)
        }
        override suspend fun publishFinalResult(matchId: String, scoreA: String, scoreB: String, officialWinner: String, officialBonusAnswers: Map<String, String>) {
            finals.incrementAndGet()
            inner.publishFinalResult(matchId, scoreA, scoreB, officialWinner, officialBonusAnswers)
        }
    }

    /** An in-memory `publishMatchUpdate` with the server's transition and score rules. */
    private class FakeServer(start: AdminMatch) : MatchRepository, MatchUpdateRepository {
        @Volatile var match = start
        @Volatile var offline = false
        /** When set, a score update waits for it, so a second click lands while one is in flight. */
        @Volatile var gate: CompletableDeferred<Unit>? = null

        override suspend fun getMatches(): List<AdminMatch> = listOf(match)

        override suspend fun startMatch(matchId: String) {
            if (offline) throw MatchUpdateException(MatchUpdateError.OFFLINE)
            if (match.status != MatchStatus.UPCOMING) {
                throw MatchUpdateException(MatchUpdateError.INVALID_TRANSITION, "Cannot transition match from ${match.status} to LIVE.")
            }
            match = match.copy(status = MatchStatus.LIVE)
        }

        override suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String) {
            gate?.await()
            if (offline) throw MatchUpdateException(MatchUpdateError.OFFLINE)
            match = match.copy(scoreA = scoreA, scoreB = scoreB)
        }

        override suspend fun publishFinalResult(matchId: String, scoreA: String, scoreB: String, officialWinner: String, officialBonusAnswers: Map<String, String>) {
            if (match.status != MatchStatus.LIVE) {
                throw MatchUpdateException(MatchUpdateError.INVALID_TRANSITION, "Cannot transition match from ${match.status} to COMPLETED.")
            }
            match = match.copy(
                status = MatchStatus.COMPLETED, scoreA = scoreA, scoreB = scoreB, officialWinner = officialWinner,
                officialBonusAnswers = officialBonusAnswers,
                bonusQuestions = match.bonusQuestions.map { it.copy(officialAnswer = officialBonusAnswers[it.id]) },
            )
        }
    }

    private fun sampleMatch(id: String) = AdminMatch(
        id = id, sport = "Cricket", stage = "League", dayNumber = 1, dayLabel = "Day 1 · 12 Feb",
        startTimeLabel = "10:00 AM IST", venueName = "Main ground", teamA = "North Campus", teamAShort = "NCC",
        teamB = "River Valley", teamBShort = "RVC", scoreA = "0", scoreB = "0",
        // Scorers see only their sports' fixtures (#20); this scorer is assigned cricket.
        sportId = "cricket",
    )

    @Test
    fun againstFakeServer() {
        val server = FakeServer(sampleMatch("m1"))
        val updates = Counting(server)
        runComposeUiTest {
            show(FixturesStore(server), updates)
            startAndScore(updates)

            // A double click while the first request is in flight sends one update.
            val gate = CompletableDeferred<Unit>()
            server.gate = gate
            enterScores("170/4", "3")
            onNodeWithText("Post score").performClick()
            waitUntil(timeoutMillis = 5_000) { updates.scores.get() == 2 }
            onNodeWithText("Post score").performClick()
            gate.complete(Unit)
            server.gate = null
            waitForText("Server confirmed 170/4 – 3")
            assertEquals(2, updates.scores.get())

            // A failure keeps the last confirmed score, labelled stale, and shows the reason.
            server.offline = true
            enterScores("171/4", "3")
            onNodeWithText("Post score").performClick()
            waitForText("Last confirmed 170/4 – 3")
            onNodeWithText("Couldn't reach the server", substring = true).assertExists()
            assertEquals("170/4", server.match.scoreA)
        }
    }

    /** Ticket #8: finalise with winner and every answer, confirm, then see the result read only. */
    @Test
    fun finaliseAgainstFakeServer() {
        val server = FakeServer(
            sampleMatch("m8").copy(
                bonusQuestions = listOf(
                    com.khetantechnologies.urjaadmin.model.AdminBonusQuestion(
                        id = "q_top", prompt = "Top scorer", pointsReward = 200, options = listOf("Asha", "Ravi"),
                    ),
                ),
            ),
        )
        val updates = Counting(server)
        runComposeUiTest {
            show(FixturesStore(server), updates)
            startAndScore(updates)
            finalise(updates, answers = listOf("Ravi"))
            assertEquals(MatchStatus.COMPLETED, server.match.status)
            assertEquals("River Valley", server.match.officialWinner)
            assertEquals(mapOf("q_top" to "Ravi"), server.match.officialBonusAnswers)
            onNodeWithText("Top scorer: Ravi", substring = true).assertExists()
        }
    }

    @Test
    fun againstEmulator() = runBlocking {
        val auth = System.getenv("URJA_AUTH_EMULATOR")?.trimEnd('/')
        val firestore = System.getenv("URJA_FIRESTORE_EMULATOR")?.trimEnd('/')
        val functions = System.getenv("URJA_FUNCTIONS_EMULATOR")?.trimEnd('/')
        if (auth == null || firestore == null || functions == null) {
            println("MatchPanelUiTest.againstEmulator skipped: set URJA_AUTH_EMULATOR, URJA_FIRESTORE_EMULATOR and URJA_FUNCTIONS_EMULATOR")
            return@runBlocking
        }
        val projectId = System.getenv("URJA_FIREBASE_PROJECT_ID") ?: "demo-urja-admin"
        val http = HttpClient(io.ktor.client.engine.cio.CIO)
        try {
            val config = FirebaseFunctionsConfig(projectId, "us-central1", functions, "emulator-api-key", auth)
            val suffix = System.currentTimeMillis()
            val matchId = "t7ui-$suffix"
            seed(http, firestore, projectId, sampleMatch(matchId))
            val tokens = organizerSession(http, config, auth, projectId, "ui-$suffix")
            val repository = CallableMatchRepository(FirebaseCallableClient(http, config, tokens))
            // Show only the seeded match, so the clicks land on it.
            val fixtures = FixturesStore(object : MatchRepository {
                override suspend fun getMatches() = repository.getMatches().filter { it.id == matchId }
            })
            val updates = Counting(repository)
            runComposeUiTest {
                show(fixtures, updates)
                startAndScore(updates)
                // Double click while the update is in flight: one more request, not two.
                updates.scoreDelayMs = 1_500
                enterScores("165/4", "3")
                onNodeWithText("Post score").performClick()
                waitUntil(timeoutMillis = 5_000) { updates.scores.get() == 2 }
                onNodeWithText("Post score").performClick()
                waitForText("Server confirmed 165/4 – 3")
                assertEquals(2, updates.scores.get(), "a double click sent a second update")
                // #8: the seeded match has no bonus questions, so the winner alone completes it.
                finalise(updates, answers = emptyList())
            }
            val stored = repository.getMatches().first { it.id == matchId }
            assertEquals(MatchStatus.COMPLETED, stored.status)
            assertEquals("River Valley", stored.officialWinner)
            assertEquals("166/4" to "3", stored.scoreA to stored.scoreB)
        } finally {
            http.close()
        }
    }

    private fun ComposeUiTest.show(fixtures: FixturesStore, updates: MatchUpdateRepository) {
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.EXPANDED) {
                    MatchesScreen(fixtures, session, desktop = true, updates = updates)
                }
            }
        }
    }

    /** Opens the match, starts it through the dialog, checks validation and posts 164/4 – 3. */
    private fun ComposeUiTest.startAndScore(updates: Counting) {
        waitForText("North Campus")
        onAllNodesWithText("North Campus").onLast().performClick()

        onNodeWithText("Start match").performClick()
        waitForText("Start NCC vs RVC?")
        onNodeWithText("lock predictions", substring = true).assertExists()
        onAllNodesWithText("Start match").onLast().performClick()
        waitForText("Started · server confirmed at", substring = true)
        assertEquals(1, updates.starts.get())

        // The LIVE form, with the push warning.
        waitForText("Update live score")
        // Since URJA-App#98 a score update pushes only when asked to, and the app never asks.
        onNodeWithText("Score updates don't send a push", substring = true).assertExists()

        // Invalid scores block Post score with the shared rule's messages.
        enterScores("", "3")
        onNodeWithText("Enter a score.").assertExists()
        onNodeWithText("Post score").assertIsNotEnabled()
        enterScores("x".repeat(33), "3")
        onNodeWithText("Use 32 characters or fewer.").assertExists()
        onNodeWithText("Post score").assertIsNotEnabled()
        assertEquals(0, updates.scores.get())

        enterScores("164/4", "3")
        onNodeWithText("Post score").assertIsEnabled().performClick()
        waitForText("Server confirmed 164/4 – 3", substring = true)
        assertEquals(1, updates.scores.get())
    }

    /**
     * Opens the final-result form, checks Review stays disabled until the winner (River Valley)
     * and each of [answers] are chosen, confirms, and checks the completed match has no edit action.
     */
    private fun ComposeUiTest.finalise(updates: Counting, answers: List<String>) {
        onNodeWithText("Finalise result…").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitForText("Final result")
        onNodeWithText("Review result").assertIsNotEnabled()
        enterScores("166/4", "3")
        choose("River Valley")
        answers.forEach { answer ->
            onNodeWithText("Review result").assertIsNotEnabled()
            choose(answer)
        }
        onNodeWithText("Review result").assertIsEnabled().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitForText("Finalise NCC vs RVC?")
        onNodeWithText("can't be changed", substring = true).assertExists()
        onNodeWithText("Winner: River Valley", substring = true).assertExists()
        assertEquals(0, updates.finals.get())
        onNodeWithText("Publish final result").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitForText("Result confirmed by the server at", substring = true)
        assertEquals(1, updates.finals.get())
        waitForText("Only an owner can amend the result", substring = true)
        assertEquals(0, onAllNodesWithText("Finalise result…").fetchSemanticsNodes().size)
        assertEquals(0, onAllNodesWithText("Post score").fetchSemanticsNodes().size)
    }

    private fun ComposeUiTest.choose(option: String) {
        onNode(
            hasText(option) and androidx.compose.ui.test.SemanticsMatcher.expectValue(
                androidx.compose.ui.semantics.SemanticsProperties.Role,
                androidx.compose.ui.semantics.Role.RadioButton,
            ),
        ).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }

    private fun ComposeUiTest.enterScores(a: String, b: String) {
        onNode(hasContentDescription("NCC score") and hasSetTextAction()).performTextReplacement(a)
        onNode(hasContentDescription("RVC score") and hasSetTextAction()).performTextReplacement(b)
    }

    private fun ComposeUiTest.waitForText(text: String, substring: Boolean = true) {
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
    }

    private suspend fun seed(http: HttpClient, firestore: String, projectId: String, match: AdminMatch) {
        fun str(value: String) = """{"stringValue":"$value"}"""
        fun int(value: Int) = """{"integerValue":"$value"}"""
        val fields = mapOf(
            "sport" to str(match.sport), "stage" to str(match.stage), "dayNumber" to int(match.dayNumber),
            "dayLabel" to str(match.dayLabel), "startTimeLabel" to str(match.startTimeLabel),
            "countdownLabel" to str(""), "clockOrDetail" to str(""), "venueId" to str("ground"),
            "venueName" to str(match.venueName), "teamA" to str(match.teamA), "teamAShort" to str(match.teamAShort),
            "teamB" to str(match.teamB), "teamBShort" to str(match.teamBShort), "scoreA" to str(match.scoreA),
            "scoreB" to str(match.scoreB), "status" to str("UPCOMING"), "isStreamed" to """{"booleanValue":false}""",
            "streamChannel" to str(""), "streamViewers" to int(0), "sportId" to str(match.sportId.orEmpty()),
            "bonusQuestions" to """{"arrayValue":{}}""", "officialBonusAnswers" to """{"mapValue":{}}""",
        ).entries.joinToString(",") { (key, value) -> "\"$key\":$value" }
        val response = http.patch("$firestore/v1/projects/$projectId/databases/(default)/documents/matches/${match.id}") {
            header("Authorization", "Bearer owner")
            contentType(ContentType.Application.Json)
            setBody("""{"fields":{$fields}}""")
        }
        check(response.status.isSuccess()) { "Seeding the match failed: ${response.bodyAsText()}" }
    }

    /** Signs in a fresh emulator account with `organizer: true` through the app's auth flow. */
    private suspend fun organizerSession(
        http: HttpClient,
        config: FirebaseFunctionsConfig,
        auth: String,
        projectId: String,
        name: String,
    ): AuthRepository {
        val credential = GoogleCredential("""{"sub":"$name","email":"$name@example.com","email_verified":true}""")
        val rest = FirebaseRestAuth(http, config)
        val google = object : GoogleIdTokenSource {
            override suspend fun signIn(): GoogleCredential = credential
            override suspend fun signOut() {}
        }
        val store = object : SecureTokenStore {
            var value: String? = null
            override fun read() = value
            override fun write(value: String) { this.value = value }
            override fun clear() { value = null }
        }
        val first = AuthRepository(rest, google, store)
        first.signIn()
        val uid = first.state.value.let { (it as com.khetantechnologies.urjaadmin.auth.AuthState.AccessDenied).session.userId }
        val response = http.post("$auth/identitytoolkit.googleapis.com/v1/projects/$projectId/accounts:update") {
            header("Authorization", "Bearer owner")
            contentType(ContentType.Application.Json)
            setBody("""{"localId":"$uid","customAttributes":"{\"role\":\"organiser\",\"organizer\":true}"}""")
        }
        check(response.status.isSuccess()) { "Setting claims failed: ${response.bodyAsText()}" }
        first.getIdToken(forceRefresh = true)
        return first
    }
}
