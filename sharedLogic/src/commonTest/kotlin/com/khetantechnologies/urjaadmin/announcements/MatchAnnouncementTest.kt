package com.khetantechnologies.urjaadmin.announcements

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
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The match announcement use case (#9) against mock announcement callables. */
class MatchAnnouncementTest {
    private val match = AdminMatch(id = "m1", teamA = "North Campus", teamB = "River Valley")
    private val previewJson = """{"result":{"kind":"MATCH","matchId":"m1","title":"Hockey · Final: NCC vs RVC","body":"North Campus vs River Valley — Fri 19 Feb, 4:30 PM IST at Turf."}}"""

    /** (function name, data) of every call, in order. */
    private val calls = mutableListOf<Pair<String, JsonObject>>()

    private fun repository(respond: (String, Int) -> Pair<HttpStatusCode, String>): CallableMatchAnnouncementRepository {
        val engine = MockEngine { request ->
            val name = request.url.toString().substringAfterLast('/')
            calls += name to Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("data").jsonObject
            val (status, body) = respond(name, calls.count { it.first == name })
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return CallableMatchAnnouncementRepository(
            FirebaseCallableClient(
                httpClient = HttpClient(engine),
                config = FirebaseFunctionsConfig("project-id", "asia-south1"),
                idTokenProvider = object : FirebaseIdTokenProvider {
                    override suspend fun getIdToken(forceRefresh: Boolean): String = "token"
                },
            ),
        )
    }

    private fun ok(body: String) = HttpStatusCode.OK to body
    private val saved = ok("""{"result":{"id":"a1","status":"DRAFT"}}""")
    private fun sentJson(already: Boolean = false) = ok("""{"result":{"id":"a1","status":"SENT","delivered":42,"failed":3,"alreadySent":$already}}""")

    @Test
    fun theServersCopyIsSentUnchangedAndCountsComeFromItsAnswer() = runTest {
        val store = MatchAnnouncementStore(repository { name, _ ->
            when (name) {
                "previewMatchAnnouncement" -> ok(previewJson)
                "saveAnnouncement" -> saved
                else -> sentJson()
            }
        }, platform = "desktop")

        store.loadPreview(match)
        val ready = assertIs<AnnouncementState.Ready>(store.state.value)
        assertEquals("Hockey · Final: NCC vs RVC", ready.preview.title)
        store.send()

        assertEquals(listOf("previewMatchAnnouncement", "saveAnnouncement", "sendAnnouncement"), calls.map { it.first })
        val save = calls[1].second
        assertEquals(ready.preview.title, save.getValue("title").jsonPrimitive.content)
        assertEquals(ready.preview.body, save.getValue("body").jsonPrimitive.content)
        assertEquals("MATCH", save.getValue("kind").jsonPrimitive.content)
        assertEquals("desktop", save.getValue("platform").jsonPrimitive.content)
        assertEquals("a1", calls[2].second.getValue("id").jsonPrimitive.content)
        val result = assertIs<AnnouncementState.Sent>(store.state.value).result
        assertEquals(42 to 3, result.delivered to result.failed)
        assertFalse(result.alreadySent)
    }

    @Test
    fun aRetryAfterAFailedSendResendsTheSameAnnouncement() = runTest {
        val store = MatchAnnouncementStore(repository { name, count ->
            when (name) {
                "previewMatchAnnouncement" -> ok(previewJson)
                "saveAnnouncement" -> saved
                else -> if (count == 1) HttpStatusCode.ServiceUnavailable to """{"error":{"status":"UNAVAILABLE","message":"down"}}""" else sentJson(already = true)
            }
        }, platform = "android")

        store.loadPreview(match)
        store.send()
        val failed = assertIs<AnnouncementState.Failed>(store.state.value)
        assertEquals(AnnouncementError.OFFLINE, failed.error)
        store.send()

        assertEquals(1, calls.count { it.first == "saveAnnouncement" }, "the draft is saved once")
        assertEquals(listOf("a1", "a1"), calls.filter { it.first == "sendAnnouncement" }.map { it.second.getValue("id").jsonPrimitive.content })
        assertTrue(assertIs<AnnouncementState.Sent>(store.state.value).result.alreadySent)
    }

    @Test
    fun aVenueWithoutLocationIsRefusedWithItsReason() = runTest {
        val store = MatchAnnouncementStore(repository { _, _ ->
            HttpStatusCode.BadRequest to """{"error":{"status":"FAILED_PRECONDITION","message":"no location","details":{"reason":"NO_VENUE_LOCATION"}}}"""
        }, platform = "ios")
        store.loadPreview(match)
        val failed = assertIs<AnnouncementState.Failed>(store.state.value)
        assertEquals(AnnouncementError.NO_VENUE_LOCATION, failed.error)
        assertEquals(null, failed.preview)
        store.send()
        assertEquals(1, calls.size, "nothing to send without a preview")
    }

    @Test
    fun errorsAndRolesMapClearly() = runTest {
        val store = MatchAnnouncementStore(repository { _, _ -> HttpStatusCode.NotFound to "Not Found" }, platform = "desktop")
        store.loadPreview(match)
        assertEquals(AnnouncementError.NOT_AVAILABLE, assertIs<AnnouncementState.Failed>(store.state.value).error)

        assertTrue(canAnnounce(match, AdminRole.ORGANISER))
        assertTrue(canAnnounce(match.copy(status = MatchStatus.LIVE), AdminRole.OWNER))
        assertFalse(canAnnounce(match, AdminRole.SCORER))
        assertFalse(canAnnounce(match.copy(status = MatchStatus.COMPLETED), AdminRole.OWNER))
    }
}
