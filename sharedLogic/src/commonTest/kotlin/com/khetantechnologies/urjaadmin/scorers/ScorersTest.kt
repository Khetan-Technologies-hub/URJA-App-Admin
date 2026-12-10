package com.khetantechnologies.urjaadmin.scorers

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

/** Scorers per sport (ticket #20). */
class ScorersTest {
    private fun token(payload: String): String {
        val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        return "${b64.encode("{}".encodeToByteArray())}.${b64.encode(payload.encodeToByteArray())}.sig"
    }

    @Test
    fun theSportIdsClaimReachesTheSession() {
        val claims = IdTokenClaims.decode(token("""{"sub":"u1","role":"scorer","organizer":true,"sportIds":["cricket",5,"chess"]}""")) !!
        val session = claims.toUserSession()
        assertEquals(AdminRole.SCORER, session.role)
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
        assertEquals(emptyList(), validateAssignment(AdminRole.OWNER, " Scorer@Example.test "))
        assertEquals(listOf(AssignBlockReason.NOT_OWNER), validateAssignment(AdminRole.ORGANISER, "a@b.co"))
        assertEquals(listOf(AssignBlockReason.EMAIL_EMPTY), validateAssignment(AdminRole.OWNER, " "))
        assertEquals(listOf(AssignBlockReason.EMAIL_INVALID), validateAssignment(AdminRole.OWNER, "nope"))
    }

    private val sent = mutableListOf<Pair<String, JsonObject>>()

    private fun repository(responses: Map<String, List<Pair<HttpStatusCode, String>>>): CallableScorersRepository {
        val calls = mutableMapOf<String, Int>()
        val engine = MockEngine { request ->
            val name = request.url.encodedPath.substringAfterLast('/')
            sent += name to Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("data").jsonObject
            val list = responses.getValue(name)
            val index = calls.getOrElse(name) { 0 }.also { calls[name] = it + 1 }
            val (status, text) = list[minOf(index, list.lastIndex)]
            respond(text, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return CallableScorersRepository(
            FirebaseCallableClient(
                HttpClient(engine),
                FirebaseFunctionsConfig("project-id", "asia-south1"),
                object : FirebaseIdTokenProvider {
                    override suspend fun getIdToken(forceRefresh: Boolean) = "token"
                },
            ),
        )
    }

    private val list = HttpStatusCode.OK to """{"result":{"scorers":[
        {"uid":"u1","email":"a@x.test","role":"scorer","sportIds":["cricket"],"assignedBy":"o","assignedAt":"2026-12-09T04:30:00.000Z","pending":false},
        {"uid":null,"email":"later@x.test","role":null,"sportIds":["cricket","chess"],"assignedBy":"o","assignedAt":null,"pending":true}]}}"""

    @Test
    fun assignSendsSportEmailAndPlatformThenReloads() = runTest {
        val repo = repository(
            mapOf(
                "assignSportScorer" to listOf(HttpStatusCode.OK to """{"result":{"uid":null,"email":"later@x.test","role":null,"sportIds":["cricket"],"pending":true,"changed":true}}"""),
                "listScorers" to listOf(list),
            ),
        )
        val store = ScorersStore(repo, AdminPlatform.ANDROID, nowMillis = { 5L })
        val outcome = store.setAssigned(AdminRole.OWNER, "cricket", " Later@X.test ", assigned = true)
        val confirmed = assertIs<AssignOutcome.Confirmed>(outcome).assignment
        assertTrue(confirmed.change.pending)
        val body = sent.first().second
        assertEquals("cricket", body.getValue("sportId").jsonPrimitive.content)
        assertEquals("later@x.test", body.getValue("email").jsonPrimitive.content)
        assertEquals("true", body.getValue("assign").jsonPrimitive.content)
        assertEquals("android", body.getValue("platform").jsonPrimitive.content)
        assertEquals(listOf("assignSportScorer", "listScorers"), sent.map { it.first })

        val scorers = store.state.value.scorers
        assertEquals(listOf("a@x.test", "later@x.test"), scorersOf(scorers, "cricket").map { it.email })
        assertEquals(listOf("later@x.test"), scorersOf(scorers, "chess").map { it.email })
        assertNull(scorers.last().uid)

        // Who assigned: "you" for the signed-in owner, else the admin's email when known.
        val first = scorers.first()
        assertEquals("o", first.assignedBy)
        assertEquals("you", assignerOf(first, selfUid = "o", adminEmails = emptyMap(), you = "you"))
        assertEquals("owner@x.test", assignerOf(first, selfUid = "me", adminEmails = mapOf("o" to "owner@x.test"), you = "you"))
        assertNull(assignerOf(first, selfUid = "me", adminEmails = emptyMap(), you = "you"))
    }

    @Test
    fun anAnswerThatDoesntReflectTheRequestIsNotASuccess() = runTest {
        val repo = repository(mapOf("assignSportScorer" to listOf(HttpStatusCode.OK to """{"result":{"email":"a@x.test","sportIds":["cricket"],"changed":true}}""")))
        val store = ScorersStore(repo, AdminPlatform.DESKTOP)
        // Asked to remove cricket, but the answer still lists it.
        assertEquals(AssignOutcome.Failed(AdminCallError.DATA_PROBLEM), store.setAssigned(AdminRole.OWNER, "cricket", "a@x.test", assigned = false))
        assertNull(store.state.value.lastConfirmed)
    }

    @Test
    fun aNonOwnerIsBlockedWithoutCallingTheServer() = runTest {
        val store = ScorersStore(repository(emptyMap()), AdminPlatform.DESKTOP)
        assertEquals(AssignOutcome.Blocked(listOf(AssignBlockReason.NOT_OWNER)), store.setAssigned(AdminRole.ORGANISER, "cricket", "a@x.test", true))
        assertTrue(sent.isEmpty())
    }
}
