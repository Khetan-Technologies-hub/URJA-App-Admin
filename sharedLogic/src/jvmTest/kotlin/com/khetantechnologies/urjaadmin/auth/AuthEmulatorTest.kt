package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.navigation.Section
import com.khetantechnologies.urjaadmin.navigation.visibleSections
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.header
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Runs the real sign-in, restore and sign-out flow against the Firebase Auth emulator with an
 * organizer and a non-organizer account. Opt-in: set `URJA_AUTH_EMULATOR`, for example
 * `http://127.0.0.1:9099`, and start the emulator with a `demo-` project:
 *
 * ```
 * firebase emulators:start --only auth --project demo-urja-admin
 * ```
 */
class AuthEmulatorTest {
    private val emulator = System.getenv("URJA_AUTH_EMULATOR")?.trimEnd('/')
    private val projectId = System.getenv("URJA_FIREBASE_PROJECT_ID") ?: "demo-urja-admin"

    @Test
    fun organizerReachesMatchesAndOthersAreDenied() = runBlocking {
        if (emulator == null) {
            println("AuthEmulatorTest skipped: set URJA_AUTH_EMULATOR to run it")
            return@runBlocking
        }
        val http = HttpClient(CIO)
        try {
            val config = FirebaseFunctionsConfig(
                projectId = projectId,
                region = "asia-south1",
                apiKey = "emulator-api-key",
                authEmulatorUrl = emulator,
            )
            val rest = FirebaseRestAuth(http, config)
            val suffix = System.currentTimeMillis()

            // Organizer account: create it, grant `organizer: true`, then sign in through the app flow.
            val organizer = fakeGoogleAccount("organizer-$suffix")
            val organizerUid = assertNotNull(IdTokenClaims.decode(rest.signInWithGoogle(organizer).idToken)).userId
            setCustomClaims(http, organizerUid, """{"organizer":true}""")

            val store = FakeTokenStore()
            val auth = AuthRepository(rest, FakeGoogle { organizer }, store)
            auth.signIn()
            val signedIn = assertIs<AuthState.SignedIn>(auth.state.value)
            assertEquals(AdminRole.ORGANISER, signedIn.session.role)
            assertTrue(Section.MATCHES in visibleSections(signedIn.session.role))
            assertNotNull(auth.getIdToken(forceRefresh = false))

            // Session restore from the stored refresh token.
            val restored = AuthRepository(rest, FakeGoogle(), FakeTokenStore(store.value))
            restored.restore()
            assertEquals(AdminRole.ORGANISER, assertIs<AuthState.SignedIn>(restored.state.value).session.role)

            // A role granted later is picked up by "Check again" / a forced refresh.
            setCustomClaims(http, organizerUid, """{"organizer":true,"role":"scorer"}""")
            restored.getIdToken(forceRefresh = true)
            assertEquals(AdminRole.SCORER, assertIs<AuthState.SignedIn>(restored.state.value).session.role)

            // Sign out clears everything.
            auth.signOut()
            assertEquals(AuthState.SignedOut(), auth.state.value)
            assertNull(store.value)

            // Account with no claim at all.
            val athlete = fakeGoogleAccount("athlete-$suffix")
            val denied = AuthRepository(rest, FakeGoogle { athlete }, FakeTokenStore())
            denied.signIn()
            assertIs<AuthState.AccessDenied>(denied.state.value)
        } finally {
            http.close()
        }
    }

    /** The Auth emulator accepts an unsigned JSON object as a Google ID token. */
    private fun fakeGoogleAccount(name: String) = GoogleCredential(
        idToken = buildJsonObject {
            put("sub", name)
            put("email", "$name@example.com")
            put("email_verified", true)
            put("name", name)
        }.toString(),
    )

    private suspend fun setCustomClaims(http: HttpClient, uid: String, claims: String) {
        val response = http.post("$emulator/identitytoolkit.googleapis.com/v1/projects/$projectId/accounts:update") {
            header("Authorization", "Bearer owner")
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { put("localId", uid); put("customAttributes", claims) }.toString())
        }
        check(response.status.isSuccess()) { "Setting claims failed: ${response.bodyAsText()}" }
    }
}
