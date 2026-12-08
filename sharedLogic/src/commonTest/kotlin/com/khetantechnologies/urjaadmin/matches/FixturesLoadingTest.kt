package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.repository.FirebaseIdTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FixturesLoadingTest {
    private val oneMatch = """{"result":{"matches":[{"id":"m1","sport":"Chess","dayNumber":1,"status":"LIVE"}]}}"""

    /** A repository over a mock server that answers with [responses] in turn. */
    private fun repository(vararg responses: Pair<HttpStatusCode, String?>): CallableMatchRepository {
        var call = 0
        val engine = MockEngine { request ->
            assertTrue(request.url.toString().endsWith("/getAdminMatches"))
            val (status, body) = responses[minOf(call++, responses.lastIndex)]
            if (body == null) throw IllegalStateException("network down")
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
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

    private fun error(status: String, http: HttpStatusCode) =
        http to """{"error":{"status":"$status","message":"nope"}}"""

    @Test
    fun prefersGetAdminMatchesWithDraftsAndCatalogueIds() = runTest {
        val engine = MockEngine { request ->
            assertTrue(request.url.toString().endsWith("/getAdminMatches"))
            respond(
                """{"result":{"matches":[{"id":"m1","status":"UPCOMING","published":false,"sportId":"cricket","eventId":"ev_c","teamAId":"t_a","durationMinutes":90}]}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repo = CallableMatchRepository(
            FirebaseCallableClient(
                HttpClient(engine),
                FirebaseFunctionsConfig("project-id", "asia-south1"),
                object : FirebaseIdTokenProvider {
                    override suspend fun getIdToken(forceRefresh: Boolean): String = "token"
                },
            ),
        )
        val match = repo.getMatches().single()
        assertFalse(match.published)
        assertEquals("cricket", match.sportId)
        assertEquals("ev_c", match.eventId)
        assertEquals(90, match.durationMinutes)
    }

    @Test
    fun loadsFixturesFromTheServer() = runTest {
        val store = FixturesStore(repository(HttpStatusCode.OK to oneMatch), nowMillis = { 42L })
        store.refresh()

        val state = store.state.value
        assertEquals(listOf("m1"), state.matches.map { it.id })
        assertEquals(42L, state.lastUpdatedMillis)
        assertNull(state.error)
        assertFalse(state.isStale)
    }

    @Test
    fun failedRefreshKeepsTheLastListAndMarksItStale() = runTest {
        var now = 100L
        val store = FixturesStore(
            repository(HttpStatusCode.OK to oneMatch, HttpStatusCode.OK to null),
            nowMillis = { now },
        )
        store.refresh()
        now = 200L
        store.refresh()

        val state = store.state.value
        assertEquals(listOf("m1"), state.matches.map { it.id })
        assertEquals(100L, state.lastUpdatedMillis)
        assertEquals(MatchLoadError.OFFLINE, state.error)
        assertTrue(state.isStale)
        assertFalse(state.refreshing)
    }

    @Test
    fun aLaterSuccessClearsTheStaleMark() = runTest {
        val store = FixturesStore(
            repository(HttpStatusCode.OK to null, HttpStatusCode.OK to oneMatch),
            nowMillis = { 7L },
        )
        store.refresh()
        assertEquals(MatchLoadError.OFFLINE, store.state.value.error)
        assertFalse(store.state.value.hasLoaded)

        store.refresh()
        assertNull(store.state.value.error)
        assertEquals(7L, store.state.value.lastUpdatedMillis)
    }

    @Test
    fun serverErrorsMapToTypedReasons() = runTest {
        suspend fun reasonFor(response: Pair<HttpStatusCode, String?>): MatchLoadError =
            assertFailsWith<MatchLoadException> { repository(response).getMatches() }.reason

        assertEquals(MatchLoadError.NOT_SIGNED_IN, reasonFor(error("UNAUTHENTICATED", HttpStatusCode.Unauthorized)))
        assertEquals(MatchLoadError.NO_PERMISSION, reasonFor(error("PERMISSION_DENIED", HttpStatusCode.Forbidden)))
        assertEquals(MatchLoadError.DATA_PROBLEM, reasonFor(error("DATA_LOSS", HttpStatusCode.InternalServerError)))
        assertEquals(MatchLoadError.UNKNOWN, reasonFor(error("INTERNAL", HttpStatusCode.InternalServerError)))
        assertEquals(MatchLoadError.OFFLINE, reasonFor(HttpStatusCode.OK to null))
        assertEquals(MatchLoadError.UNKNOWN, reasonFor(HttpStatusCode.OK to """{"result":{"other":1}}"""))
    }

    @Test
    fun noTokenMeansNotSignedIn() {
        assertEquals(
            MatchLoadError.NOT_SIGNED_IN,
            MatchLoadError.from(FirebaseCallableException("UNAUTHENTICATED", "no user")),
        )
    }

    @Test
    fun unconfiguredBuildReportsNotConfigured() = runTest {
        val store = FixturesStore(CallableMatchRepository(null))
        store.refresh()
        assertEquals(MatchLoadError.NOT_CONFIGURED, store.state.value.error)
    }

    @Test
    fun aSecondRefreshWhileOneIsRunningIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val store = FixturesStore(object : MatchRepository {
            override suspend fun getMatches() = run {
                calls++
                gate.await()
                emptyList<com.khetantechnologies.urjaadmin.model.AdminMatch>()
            }
        })
        val first = launch { store.refresh() }
        runCurrent()
        assertTrue(store.state.value.isInitialLoading)
        store.refresh()
        gate.complete(Unit)
        first.join()

        assertEquals(1, calls)
        assertTrue(store.state.value.hasLoaded)
    }
}
