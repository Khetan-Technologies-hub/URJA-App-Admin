package com.khetantechnologies.urjaadmin.coordinators

import com.khetantechnologies.urjaadmin.auth.IdTokenClaims
import com.khetantechnologies.urjaadmin.auth.toUserSession
import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.matches.MatchUpdateError
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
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
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sports coordinators (ticket #40). */
class CoordinatorsTest {
    private fun token(payload: String): String {
        val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        return "${b64.encode("{}".encodeToByteArray())}.${b64.encode(payload.encodeToByteArray())}.sig"
    }

    @Test
    fun theSportIdsClaimReachesTheSession() {
        val claims = IdTokenClaims.decode(token("""{"sub":"u1","role":"coordinator","sportIds":["cricket",5,"chess"]}""")) !!
        val session = claims.toUserSession()
        assertEquals(AdminRole.COORDINATOR, session.role)
        assertEquals(listOf("cricket", "chess"), session.assignedSportIds)
        assertEquals(emptyList(), IdTokenClaims.decode(token("""{"sub":"u2","role":"owner"}"""))!!.toUserSession().assignedSportIds)
    }

    @Test
    fun scorerRefusalsHaveTheirOwnReasons() {
        fun error(reason: String?) = MatchUpdateError.from(
            FirebaseCallableException("PERMISSION_DENIED", "no", reason?.let { Json.parseToJsonElement("""{"reason":"$it"}""") }),
        )
        assertEquals(MatchUpdateError.SPORT_NOT_ASSIGNED, error("SPORT_NOT_ASSIGNED"))
        assertEquals(MatchUpdateError.NO_SPORT, error("NO_SPORT"))
        assertEquals(MatchUpdateError.NO_PERMISSION, error(null))
    }

    @Test
    fun onlyOwnersAssignAndEmailsAreChecked() {
        assertEquals(emptyList(), validateAssignment(AdminRole.OWNER, " Coordinator@Example.test "))
        assertEquals(listOf(AssignBlockReason.NOT_OWNER), validateAssignment(AdminRole.ORGANISER, "a@b.co"))
        assertEquals(listOf(AssignBlockReason.EMAIL_EMPTY), validateAssignment(AdminRole.OWNER, " "))
        assertEquals(listOf(AssignBlockReason.EMAIL_INVALID), validateAssignment(AdminRole.OWNER, "nope"))
    }

    private val sent = mutableListOf<Pair<String, JsonObject>>()

    private fun repository(responses: Map<String, List<Pair<HttpStatusCode, String>>>): CallableCoordinatorsRepository {
        val calls = mutableMapOf<String, Int>()
        val engine = MockEngine { request ->
            val name = request.url.encodedPath.substringAfterLast('/')
            sent += name to Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("data").jsonObject
            val list = responses.getValue(name)
            val index = calls.getOrElse(name) { 0 }.also { calls[name] = it + 1 }
            val (status, text) = list[minOf(index, list.lastIndex)]
            respond(text, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return CallableCoordinatorsRepository(
            FirebaseCallableClient(
                HttpClient(engine),
                FirebaseFunctionsConfig("project-id", "asia-south1"),
                object : FirebaseIdTokenProvider {
                    override suspend fun getIdToken(forceRefresh: Boolean) = "token"
                },
            ),
        )
    }

    private val list = HttpStatusCode.OK to """{"result":{"coordinators":[
        {"uid":"u1","email":"a@x.test","role":"coordinator","sportIds":["cricket"],"assignedBy":"o","assignedAt":"2026-12-09T04:30:00.000Z","pending":false},
        {"uid":null,"email":"later@x.test","role":null,"sportIds":["cricket","chess"],"assignedBy":"o","assignedAt":null,"pending":true}]}}"""

    @Test
    fun assignSendsSportEmailAndPlatformThenReloads() = runTest {
        val repo = repository(
            mapOf(
                "assignSportCoordinator" to listOf(HttpStatusCode.OK to """{"result":{"uid":null,"email":"later@x.test","role":null,"sportIds":["cricket"],"pending":true,"changed":true}}"""),
                "listCoordinators" to listOf(list),
            ),
        )
        val store = CoordinatorsStore(repo, AdminPlatform.ANDROID, nowMillis = { 5L })
        val outcome = store.setAssigned(AdminRole.OWNER, "cricket", " Later@X.test ", assigned = true)
        val confirmed = assertIs<AssignOutcome.Confirmed>(outcome).assignment
        assertTrue(confirmed.change.pending)
        val body = sent.first().second
        assertEquals("cricket", body.getValue("sportId").jsonPrimitive.content)
        assertEquals("later@x.test", body.getValue("email").jsonPrimitive.content)
        assertEquals("true", body.getValue("assign").jsonPrimitive.content)
        assertEquals("android", body.getValue("platform").jsonPrimitive.content)
        assertEquals(listOf("assignSportCoordinator", "listCoordinators"), sent.map { it.first })

        val coordinators = store.state.value.coordinators
        assertEquals(listOf("a@x.test", "later@x.test"), coordinatorsOf(coordinators, "cricket").map { it.email })
        assertEquals(listOf("later@x.test"), coordinatorsOf(coordinators, "chess").map { it.email })
        assertNull(coordinators.last().uid)

        // Who assigned: "you" for the signed-in owner, else the admin's email when known.
        val first = coordinators.first()
        assertEquals("o", first.assignedBy)
        assertEquals("you", assignerOf(first, selfUid = "o", adminEmails = emptyMap(), you = "you"))
        assertEquals("owner@x.test", assignerOf(first, selfUid = "me", adminEmails = mapOf("o" to "owner@x.test"), you = "you"))
        assertNull(assignerOf(first, selfUid = "me", adminEmails = emptyMap(), you = "you"))
    }

    @Test
    fun anAnswerThatDoesntReflectTheRequestIsNotASuccess() = runTest {
        val repo = repository(mapOf("assignSportCoordinator" to listOf(HttpStatusCode.OK to """{"result":{"email":"a@x.test","sportIds":["cricket"],"changed":true}}""")))
        val store = CoordinatorsStore(repo, AdminPlatform.DESKTOP)
        // Asked to remove cricket, but the answer still lists it.
        assertEquals(AssignOutcome.Failed(AdminCallError.DATA_PROBLEM), store.setAssigned(AdminRole.OWNER, "cricket", "a@x.test", assigned = false))
        assertNull(store.state.value.lastConfirmed)
    }

    @Test
    fun searchMatchesSportNamesAndEmails() {
        val people = listOf(Coordinator("u1", "Rhea@College.edu", AdminRole.COORDINATOR, listOf("cricket"), null, false))
        assertTrue(matchesSearch("Cricket", people, " "))
        assertTrue(matchesSearch("Cricket", emptyList(), "cric"))
        assertTrue(matchesSearch("Kabaddi", people, "rhea@"))
        assertTrue(!matchesSearch("Kabaddi", people, "chess"))
    }

    @Test
    fun aNonOwnerIsBlockedWithoutCallingTheServer() = runTest {
        val store = CoordinatorsStore(repository(emptyMap()), AdminPlatform.DESKTOP)
        assertEquals(AssignOutcome.Blocked(listOf(AssignBlockReason.NOT_OWNER)), store.setAssigned(AdminRole.ORGANISER, "cricket", "a@x.test", true))
        assertTrue(sent.isEmpty())
    }
}
