package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.repository.FirebaseAuthException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A scripted Firebase Auth REST backend. */
private class FakeFirebase {
    var claims: JsonObjectBuilder.() -> Unit = {}
    var refreshError: String? = null
    var offline = false
    val requests = mutableListOf<HttpRequestData>()
    val signIns get() = requests.count { "signInWithIdp" in it.url.encodedPath }
    val refreshes get() = requests.count { it.url.encodedPath.endsWith("/v1/token") }

    fun client() = HttpClient(MockEngine { request -> handle(request) })

    private fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
        requests += request
        if (offline) throw IllegalStateException("network down")
        val token = fakeIdToken("uid-1") {
            put("email", "a@example.com")
            claims()
        }
        return when {
            "signInWithIdp" in request.url.encodedPath -> json(
                """{"idToken":"$token","refreshToken":"r1","expiresIn":"3600","localId":"uid-1"}""",
            )
            else -> refreshError?.let {
                json("""{"error":{"code":400,"message":"$it"}}""", HttpStatusCode.BadRequest)
            } ?: json("""{"id_token":"$token","refresh_token":"r2","expires_in":"3600","user_id":"uid-1"}""")
        }
    }

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
}

class AuthRepositoryTest {
    private val config = FirebaseFunctionsConfig("proj", "asia-south1", apiKey = "test-key")
    private var now = 1_000_000L

    private fun repo(
        firebase: FakeFirebase,
        store: FakeTokenStore = FakeTokenStore(),
        google: FakeGoogle = FakeGoogle(),
        config: FirebaseFunctionsConfig? = this.config,
    ) = AuthRepository(FirebaseRestAuth(firebase.client(), config), google, store) { now }

    @Test
    fun organizerSignInReachesSectionsAndForcesRefresh() = runTest {
        val firebase = FakeFirebase().apply { claims = { put("organizer", true) } }
        val store = FakeTokenStore()
        val auth = repo(firebase, store)

        auth.signIn()

        val state = assertIs<AuthState.SignedIn>(auth.state.value)
        assertEquals(AdminRole.ORGANISER, state.session.role)
        assertEquals("a@example.com", state.session.email)
        assertEquals(1, firebase.signIns)
        assertEquals(1, firebase.refreshes, "sign-in must force one token refresh")
        assertEquals("r2", StoredSession.decode(store.value!!)?.refreshToken)
    }

    @Test
    fun accountWithoutClaimsIsAccessDenied() = runTest {
        val auth = repo(FakeFirebase())
        auth.signIn()
        val state = assertIs<AuthState.AccessDenied>(auth.state.value)
        assertNull(state.session.role)
    }

    @Test
    fun checkAgainPicksUpANewlyGrantedRole() = runTest {
        val firebase = FakeFirebase()
        val auth = repo(firebase)
        auth.signIn()
        assertIs<AuthState.AccessDenied>(auth.state.value)

        firebase.claims = { put("organizer", true); put("role", "scorer") }
        auth.checkAccessAgain()

        assertEquals(AdminRole.SCORER, assertIs<AuthState.SignedIn>(auth.state.value).session.role)
    }

    @Test
    fun aPendingScorerGetsInOnFirstSignIn() = runTest {
        // The first token has no role; the server applies the pending assignment (#20).
        val firebase = FakeFirebase()
        val auth = repo(firebase)
        var asked = 0
        auth.pendingAccess = PendingAccessCheck {
            asked++
            firebase.claims = { put("organizer", true); put("role", "scorer"); put("sportIds", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("cricket")))) }
            true
        }

        auth.signIn()

        val state = assertIs<AuthState.SignedIn>(auth.state.value)
        assertEquals(AdminRole.SCORER, state.session.role)
        assertEquals(listOf("cricket"), state.session.assignedSportIds)
        assertEquals(1, asked)
        assertEquals(2, firebase.refreshes, "one refresh at sign-in, one after the pending access applied")
    }

    @Test
    fun aPendingCoordinatorGetsInOnFirstSignIn() = runTest {
        val firebase = FakeFirebase()
        val auth = repo(firebase)
        auth.pendingAccess = PendingAccessCheck {
            firebase.claims = { put("role", "coordinator"); put("sportIds", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("chess")))) }
            true
        }

        auth.signIn()

        val state = assertIs<AuthState.SignedIn>(auth.state.value)
        assertEquals(AdminRole.COORDINATOR, state.session.role)
        assertEquals(listOf("chess"), state.session.assignedSportIds)
    }

    @Test
    fun noPendingAccessOrAFailedCheckStaysAccessDeniedNotSignedOut() = runTest {
        val auth = repo(FakeFirebase())
        auth.pendingAccess = PendingAccessCheck { false }
        auth.signIn()
        assertIs<AuthState.AccessDenied>(auth.state.value)

        val failing = repo(FakeFirebase())
        failing.pendingAccess = PendingAccessCheck { throw IllegalStateException("server down") }
        failing.signIn()
        assertIs<AuthState.AccessDenied>(failing.state.value)
    }

    @Test
    fun anAccountWithARoleNeverAsksForPendingAccess() = runTest {
        val auth = repo(FakeFirebase().apply { claims = { put("organizer", true) } })
        auth.pendingAccess = PendingAccessCheck { error("must not be called") }
        auth.signIn()
        assertIs<AuthState.SignedIn>(auth.state.value)
    }

    @Test
    fun checkAgainOfflineKeepsAccessDeniedWithReason() = runTest {
        val firebase = FakeFirebase()
        val auth = repo(firebase)
        auth.signIn()
        firebase.offline = true
        auth.checkAccessAgain()
        val state = assertIs<AuthState.AccessDenied>(auth.state.value)
        assertEquals(SignInError.OFFLINE, state.error)
        assertEquals(false, state.checking)
    }

    @Test
    fun cancelledOrFailedGoogleSignInStaysSignedOut() = runTest {
        val google = FakeGoogle { throw AuthFailure(SignInError.CANCELLED) }
        val firebase = FakeFirebase()
        val auth = repo(firebase, google = google)
        auth.signIn()
        assertEquals(AuthState.SignedOut(SignInError.CANCELLED), auth.state.value)
        assertEquals(0, firebase.signIns)
        assertNull(auth.getIdToken(forceRefresh = false))
    }

    @Test
    fun unexpectedPlatformErrorIsReportedNotThrown() = runTest {
        val google = FakeGoogle { throw IllegalStateException("platform bug") }
        val auth = repo(FakeFirebase(), google = google)
        auth.signIn()
        assertEquals(AuthState.SignedOut(SignInError.FAILED), auth.state.value)
        assertNull(auth.getIdToken(forceRefresh = false))
    }

    @Test
    fun missingConfigIsReportedNotThrown() = runTest {
        val auth = repo(FakeFirebase(), config = null)
        auth.signIn()
        assertEquals(AuthState.SignedOut(SignInError.NOT_CONFIGURED), auth.state.value)
    }

    @Test
    fun restoreWithoutStoredSessionIsSignedOut() = runTest {
        val firebase = FakeFirebase()
        val auth = repo(firebase)
        auth.restore()
        assertEquals(AuthState.SignedOut(), auth.state.value)
        assertTrue(firebase.requests.isEmpty())
    }

    @Test
    fun restoreRefreshesStoredSession() = runTest {
        val firebase = FakeFirebase().apply { claims = { put("role", "owner"); put("organizer", true) } }
        val store = FakeTokenStore(StoredSession("r1", AdminClaims("uid-1")).encode())
        val auth = repo(firebase, store)

        auth.restore()

        val state = assertIs<AuthState.SignedIn>(auth.state.value)
        assertEquals(AdminRole.OWNER, state.session.role)
        assertEquals(false, state.stale)
        assertEquals(1, firebase.refreshes)
    }

    @Test
    fun restoreOfflineShowsLastKnownRoleAsStale() = runTest {
        val firebase = FakeFirebase().apply { offline = true; claims = { put("organizer", true) } }
        val store = FakeTokenStore(StoredSession("r1", AdminClaims("uid-1", organizer = true)).encode())
        val auth = repo(firebase, store)

        auth.restore()

        val state = assertIs<AuthState.SignedIn>(auth.state.value)
        assertTrue(state.stale)
        assertFailsWith<FirebaseAuthException> { auth.getIdToken(forceRefresh = false) }
        assertNotNull(store.value, "an offline restore must keep the stored session")

        firebase.offline = false
        assertNotNull(auth.getIdToken(forceRefresh = false))
        assertEquals(false, assertIs<AuthState.SignedIn>(auth.state.value).stale)
    }

    @Test
    fun restoreWithRevokedSessionSignsOutAndClearsStore() = runTest {
        val firebase = FakeFirebase().apply { refreshError = "INVALID_REFRESH_TOKEN" }
        val store = FakeTokenStore(StoredSession("r1", AdminClaims("uid-1", organizer = true)).encode())
        val auth = repo(firebase, store)

        auth.restore()

        assertEquals(AuthState.SignedOut(SignInError.SESSION_EXPIRED), auth.state.value)
        assertNull(store.value)
    }

    @Test
    fun tokensAreCachedUntilNearExpiryOrForced() = runTest {
        val firebase = FakeFirebase().apply { claims = { put("organizer", true) } }
        val auth = repo(firebase)
        auth.signIn()
        val afterSignIn = firebase.refreshes

        auth.getIdToken(forceRefresh = false)
        assertEquals(afterSignIn, firebase.refreshes)

        auth.getIdToken(forceRefresh = true)
        assertEquals(afterSignIn + 1, firebase.refreshes)

        now += 56 * 60 * 1000L // inside the 5-minute refresh margin of a 1-hour token
        auth.getIdToken(forceRefresh = false)
        assertEquals(afterSignIn + 2, firebase.refreshes)
    }

    @Test
    fun permissionDeniedRefreshDemotesARevokedRole() = runTest {
        val firebase = FakeFirebase().apply { claims = { put("organizer", true) } }
        val auth = repo(firebase)
        auth.signIn()

        firebase.claims = {}
        auth.refreshAfterPermissionDenied()

        assertIs<AuthState.AccessDenied>(auth.state.value)
    }

    @Test
    fun signOutClearsTokensAndSession() = runTest {
        val firebase = FakeFirebase().apply { claims = { put("organizer", true) } }
        val store = FakeTokenStore()
        val google = FakeGoogle()
        val auth = repo(firebase, store, google)
        auth.signIn()

        auth.signOut()

        assertEquals(AuthState.SignedOut(), auth.state.value)
        assertNull(store.value)
        assertEquals(1, google.signOuts)
        assertNull(auth.getIdToken(forceRefresh = true))
    }
}

class FirebaseRestAuthTest {
    @Test
    fun signInPostsGoogleTokenToIdentityToolkit() = runTest {
        val firebase = FakeFirebase()
        val auth = FirebaseRestAuth(firebase.client(), FirebaseFunctionsConfig("p", "r", apiKey = "k"))

        auth.signInWithGoogle(GoogleCredential("g.t+k", accessToken = null))

        val request = firebase.requests.single()
        assertEquals("https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=k", request.url.toString())
        val body = (request.body as TextContent).text
        assertTrue("id_token=g.t%2Bk&providerId=google.com" in body, body)
        assertTrue("\"returnSecureToken\":true" in body, body)
    }

    @Test
    fun refreshUsesSecureTokenFormAndEmulatorUrl() = runTest {
        val firebase = FakeFirebase()
        val config = FirebaseFunctionsConfig("p", "r", apiKey = "k", authEmulatorUrl = "http://127.0.0.1:9099/")
        val tokens = FirebaseRestAuth(firebase.client(), config).refresh("r1")

        assertEquals("r2", tokens.refreshToken)
        val request = firebase.requests.single()
        assertEquals("http://127.0.0.1:9099/securetoken.googleapis.com/v1/token?key=k", request.url.toString())
        val form = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        assertEquals("grant_type=refresh_token&refresh_token=r1", form)
    }

    @Test
    fun mapsErrorCodesToTypedReasons() {
        assertEquals(SignInError.SESSION_EXPIRED, FirebaseRestAuth.reasonFor("TOKEN_EXPIRED"))
        assertEquals(SignInError.SESSION_EXPIRED, FirebaseRestAuth.reasonFor("INVALID_REFRESH_TOKEN"))
        assertEquals(SignInError.ACCOUNT_DISABLED, FirebaseRestAuth.reasonFor("USER_DISABLED"))
        assertEquals(SignInError.NOT_CONFIGURED, FirebaseRestAuth.reasonFor("API key not valid. Please pass a valid API key."))
        assertEquals(SignInError.FAILED, FirebaseRestAuth.reasonFor("INVALID_IDP_RESPONSE : bad token"))
    }

    @Test
    fun missingApiKeyIsNotConfigured() = runTest {
        val auth = FirebaseRestAuth(FakeFirebase().client(), FirebaseFunctionsConfig("p", "r"))
        val failure = assertFailsWith<AuthFailure> { auth.refresh("r1") }
        assertEquals(SignInError.NOT_CONFIGURED, failure.reason)
    }
}
