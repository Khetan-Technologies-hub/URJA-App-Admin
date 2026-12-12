package com.khetantechnologies.urjaadmin.roles

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.matches.IstTime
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Roles and audit log (ticket #18) against a mock of the URJA Functions. */
class RolesTest {
    /** Function name and request data, in the order sent. */
    private val sent = mutableListOf<Pair<String, JsonObject>>()

    private fun repository(
        responses: Map<String, List<Pair<HttpStatusCode, String?>>>,
        gate: CompletableDeferred<Unit>? = null,
    ): CallableRolesRepository {
        val calls = mutableMapOf<String, Int>()
        val engine = MockEngine { request ->
            val name = request.url.encodedPath.substringAfterLast('/')
            val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
            sent += name to body.getValue("data").jsonObject
            if (name == "setAdminRole") gate?.await()
            val list = responses.getValue(name)
            val index = calls.getOrElse(name) { 0 }
            calls[name] = index + 1
            val (status, text) = list[minOf(index, list.lastIndex)]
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
        return CallableRolesRepository(client)
    }

    private val ok = HttpStatusCode.OK
    private fun error(status: String, message: String) =
        HttpStatusCode.BadRequest to """{"error":{"status":"$status","message":"$message"}}"""

    private val usersAnswer = ok to """{"result":{"users":[
        {"uid":"u1","email":"owner@example.test","role":"owner","active":true,"grantedBy":"x","grantedAt":"2026-12-08T10:00:00.000Z","revokedBy":null,"revokedAt":null},
        {"uid":"u2","email":"gone@example.test","role":null,"active":false,"grantedBy":"x","grantedAt":"2026-12-01T10:00:00.000Z","revokedBy":"u1","revokedAt":"2026-12-09T04:30:00.000Z"}
    ]}}"""

    private fun auditAnswer(ids: List<String>, next: String?) = ok to buildString {
        append("""{"result":{"entries":[""")
        append(ids.joinToString(",") { id ->
            """{"id":"$id","actorUid":"u1","actorEmail":"owner@example.test","role":"owner","platform":"desktop",
               "action":"setAdminRole","target":"adminUsers/u2","before":{"role":"desk","active":true,"email":"g***@example.test"},
               "after":{"role":null,"active":false,"email":"g***@example.test"},"reason":"left the team","at":"2026-12-09T04:30:00.000Z"}"""
        })
        append("""],"nextPageToken":${next?.let { "\"$it\"" } ?: "null"}}}""")
    }

    private val granted = ok to """{"result":{"uid":"u3","role":"scorer","changed":true}}"""

    @Test
    fun theRolesPageOffersOnlyWhatSetAdminRoleGrants() {
        assertEquals(listOf(AdminRole.OWNER, AdminRole.DESK, AdminRole.VIEWER), grantableRoles)
    }

    @Test
    fun listParsesActiveAndRevokedAccounts() = runTest {
        val users = repository(mapOf("listAdminUsers" to listOf(usersAnswer))).listAdminUsers()
        assertEquals(listOf("u1", "u2"), users.map { it.uid })
        assertEquals(AdminRole.OWNER, users[0].role)
        assertTrue(users[0].active)
        assertNull(users[1].role)
        assertEquals(IstTime.formatDateTime(users[1].revokedAtMillis!!), "09 Dec 2026, 10:00 AM IST")
    }

    @Test
    fun setRoleSendsEmailRolePlatformAndReason() = runTest {
        val repo = repository(mapOf("setAdminRole" to listOf(granted, ok to """{"result":{"uid":"u3","role":null,"changed":true}}""")))
        val result = repo.setAdminRole(" Scorer@Example.test ", AdminRole.SCORER, AdminPlatform.DESKTOP, "  fest day  ")
        assertEquals(RoleChangeResult("u3", AdminRole.SCORER, true), result)
        val (name, data) = sent.single()
        assertEquals("setAdminRole", name)
        assertEquals("Scorer@Example.test", data.getValue("email").jsonPrimitive.content)
        assertEquals("scorer", data.getValue("role").jsonPrimitive.content)
        assertEquals("desktop", data.getValue("platform").jsonPrimitive.content)
        assertEquals("fest day", data.getValue("reason").jsonPrimitive.content)

        repo.setAdminRole("scorer@example.test", null, AdminPlatform.IOS, "")
        val revoke = sent.last().second
        assertEquals(JsonNull, revoke.getValue("role"))
        assertEquals("ios", revoke.getValue("platform").jsonPrimitive.content)
        assertTrue("reason" !in revoke)
    }

    @Test
    fun anAnswerForADifferentRoleIsNeverASuccess() = runTest {
        val repo = repository(mapOf("setAdminRole" to listOf(ok to """{"result":{"uid":"u3","role":"desk","changed":true}}""")))
        val failure = assertFailsWith<AdminCallException> {
            repo.setAdminRole("a@b.co", AdminRole.SCORER, AdminPlatform.ANDROID, "")
        }
        assertEquals(AdminCallError.DATA_PROBLEM, failure.reason)
    }

    @Test
    fun serverRefusalsMapToTypedReasonsWithTheServerMessage() = runTest {
        val repo = repository(
            mapOf(
                "setAdminRole" to listOf(
                    error("NOT_FOUND", "No account uses that email yet."),
                    error("PERMISSION_DENIED", "no"),
                    error("FAILED_PRECONDITION", "You can't remove or lower your own owner role."),
                    HttpStatusCode.OK to null,
                ),
            ),
        )
        val expected = listOf(
            AdminCallError.NOT_FOUND,
            AdminCallError.NO_PERMISSION,
            AdminCallError.NOT_ALLOWED_NOW,
            AdminCallError.OFFLINE,
        )
        expected.forEach { reason ->
            val failure = assertFailsWith<AdminCallException> {
                repo.setAdminRole("a@b.co", AdminRole.VIEWER, AdminPlatform.ANDROID, "")
            }
            assertEquals(reason, failure.reason)
        }
    }

    @Test
    fun auditPagesCarryTheTokenAndDiffOnlyChangedFields() = runTest {
        val repo = repository(mapOf("getAuditLog" to listOf(auditAnswer(listOf("a1"), "a1"), auditAnswer(listOf("a2"), null))))
        val first = repo.getAuditLog(50, null)
        assertEquals("a1", first.nextPageToken)
        assertTrue("pageToken" !in sent.last().second)
        assertEquals(50, sent.last().second.getValue("pageSize").jsonPrimitive.content.toInt())
        val second = repo.getAuditLog(50, "a1")
        assertEquals("a1", sent.last().second.getValue("pageToken").jsonPrimitive.content)
        assertNull(second.nextPageToken)

        val entry = first.entries.single()
        assertEquals("left the team", entry.reason)
        assertEquals(
            listOf(FieldChange("active", "true", "false"), FieldChange("role", "desk", "—")),
            entry.changes(),
        )
    }

    @Test
    fun rulesBlockBadEmailsLongReasonsNonOwnersAndSelfDemotion() {
        assertEquals(listOf(RoleChangeBlockReason.EMAIL_EMPTY), validateRoleChange(AdminRole.OWNER, "me@x.co", "  ", AdminRole.DESK, ""))
        assertEquals(listOf(RoleChangeBlockReason.EMAIL_INVALID), validateRoleChange(AdminRole.OWNER, "me@x.co", "nope", AdminRole.DESK, ""))
        assertEquals(
            listOf(RoleChangeBlockReason.REASON_TOO_LONG),
            validateRoleChange(AdminRole.OWNER, "me@x.co", "a@b.co", AdminRole.DESK, "x".repeat(ROLE_REASON_MAX + 1)),
        )
        assertEquals(listOf(RoleChangeBlockReason.NOT_OWNER), validateRoleChange(AdminRole.ORGANISER, "me@x.co", "a@b.co", AdminRole.DESK, ""))
        assertEquals(listOf(RoleChangeBlockReason.SELF_DEMOTION), validateRoleChange(AdminRole.OWNER, "Me@X.co", " me@x.co", null, ""))
        assertEquals(emptyList(), validateRoleChange(AdminRole.OWNER, "me@x.co", "me@x.co", AdminRole.OWNER, ""))
        assertEquals(emptyList(), validateRoleChange(AdminRole.OWNER, "me@x.co", "a@b.co", null, "x".repeat(ROLE_REASON_MAX)))
    }

    @Test
    fun auditFilterMatchesPersonActionAndIstDate() {
        // Now is 09 Dec 2026 10:00 IST; 10h30m earlier is 23:30 IST on 08 Dec.
        val now = 1_796_790_600_000L // 2026-12-09T04:30:00Z
        fun entry(id: String, email: String?, action: String, at: Long) = AuditEntry(
            id, "uid-$id", email, AdminRole.OWNER, "android", action, "t", null, null, null, at,
        )
        val today = entry("1", "Owner@Example.test", "setAdminRole", now)
        val lateYesterday = entry("2", "org@example.test", "upsertSport", now - (10 * 60 + 30) * 60_000L)
        val lastMonth = entry("3", null, "setAdminRole", now - 40L * 24 * 3_600_000)
        val all = listOf(today, lateYesterday, lastMonth)

        assertEquals(all, filterAudit(all, AuditFilter(), now))
        assertEquals(listOf(today), filterAudit(all, AuditFilter(person = "owner@"), now))
        assertEquals(listOf(lastMonth), filterAudit(all, AuditFilter(person = "uid-3"), now))
        assertEquals(listOf(today, lastMonth), filterAudit(all, AuditFilter(action = "setAdminRole"), now))
        assertEquals(listOf(today), filterAudit(all, AuditFilter(dateRange = AuditDateRange.TODAY), now))
        assertEquals(listOf(today, lateYesterday), filterAudit(all, AuditFilter(dateRange = AuditDateRange.LAST_7_DAYS), now))
        assertEquals(listOf("setAdminRole", "upsertSport"), auditActions(all))
    }

    @Test
    fun storeConfirmsOnlyAfterTheServerThenReloadsBothLists() = runTest {
        val repo = repository(
            mapOf(
                "setAdminRole" to listOf(granted),
                "listAdminUsers" to listOf(usersAnswer),
                "getAuditLog" to listOf(auditAnswer(listOf("a1"), null)),
            ),
        )
        val store = RolesStore(repo, AdminPlatform.ANDROID, nowMillis = { 42L })
        val outcome = store.setRole(AdminRole.OWNER, "owner@example.test", "New@Example.test", AdminRole.SCORER, "")
        assertIs<RoleChangeOutcome.Confirmed>(outcome)
        val state = store.state.value
        assertEquals(ConfirmedRoleChange("new@example.test", AdminRole.SCORER, true, 42L), state.lastConfirmed)
        assertEquals(listOf("setAdminRole", "listAdminUsers", "getAuditLog"), sent.map { it.first })
        assertEquals(2, state.users.size)
        assertEquals(1, state.audit.size)
        assertNull(state.sendingFor)
    }

    @Test
    fun storeBlocksInvalidInputWithoutCallingTheServer() = runTest {
        val store = RolesStore(repository(emptyMap()), AdminPlatform.ANDROID)
        val outcome = store.setRole(AdminRole.OWNER, "me@x.co", "bad", AdminRole.DESK, "")
        assertEquals(RoleChangeOutcome.Blocked(listOf(RoleChangeBlockReason.EMAIL_INVALID)), outcome)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun aSecondChangeWhileOneIsInFlightIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = repository(
            mapOf(
                "setAdminRole" to listOf(granted),
                "listAdminUsers" to listOf(usersAnswer),
                "getAuditLog" to listOf(auditAnswer(emptyList(), null)),
            ),
            gate,
        )
        val store = RolesStore(repo, AdminPlatform.ANDROID)
        val first = async { store.setRole(AdminRole.OWNER, "me@x.co", "a@b.co", AdminRole.SCORER, "") }
        runCurrent()
        assertEquals("a@b.co", store.state.value.sendingFor)
        assertEquals(RoleChangeOutcome.Ignored, store.setRole(AdminRole.OWNER, "me@x.co", "a@b.co", AdminRole.SCORER, ""))
        gate.complete(Unit)
        assertIs<RoleChangeOutcome.Confirmed>(first.await())
        assertEquals(1, sent.count { it.first == "setAdminRole" })
    }

    @Test
    fun aChangeReloadsBothListsEvenWhenLoadsWereAlreadyRunning() = runTest {
        val usersGate = CompletableDeferred<Unit>()
        val auditGate = CompletableDeferred<Unit>()
        // The role on the server; each load reads it when the call starts, as a real server would.
        var serverRole: AdminRole? = null
        var usersCalls = 0
        var auditCalls = 0
        val repo = object : RolesRepository {
            override suspend fun listAdminUsers(): List<AdminUser> {
                val seen = serverRole
                if (usersCalls++ == 0) usersGate.await()
                return listOf(AdminUser("u3", "a@b.co", seen, seen != null))
            }

            override suspend fun setAdminRole(email: String, role: AdminRole?, platform: AdminPlatform, reason: String?): RoleChangeResult {
                serverRole = role
                return RoleChangeResult("u3", role, true)
            }

            override suspend fun getAuditLog(pageSize: Int, pageToken: String?): AuditPage {
                val count = if (serverRole == null) 0 else 1
                if (auditCalls++ == 0) auditGate.await()
                val entries = List(count) {
                    AuditEntry("a1", "u1", "me@x.co", AdminRole.OWNER, "android", "setAdminRole", "adminUsers/u3", null, null, null, 0L)
                }
                return AuditPage(entries, null)
            }
        }
        val store = RolesStore(repo, AdminPlatform.ANDROID)
        // A refresh of each list starts before the change and is still waiting when it is confirmed.
        launch { store.refreshUsers() }
        launch { store.refreshAudit() }
        runCurrent()
        val change = async { store.setRole(AdminRole.OWNER, "me@x.co", "a@b.co", AdminRole.SCORER, "") }
        runCurrent()
        usersGate.complete(Unit)
        auditGate.complete(Unit)

        assertIs<RoleChangeOutcome.Confirmed>(change.await())
        val state = store.state.value
        assertEquals(AdminRole.SCORER, state.users.single().role)
        assertEquals(listOf("a1"), state.audit.map { it.id })
        assertEquals(2, usersCalls)
        assertEquals(2, auditCalls)
    }

    @Test
    fun aFailedRefreshKeepsTheLastListAsStale() = runTest {
        val repo = repository(mapOf("listAdminUsers" to listOf(usersAnswer, error("UNAVAILABLE", "down"))))
        val store = RolesStore(repo, AdminPlatform.ANDROID, nowMillis = { 7L })
        store.refreshUsers()
        store.refreshUsers()
        val state = store.state.value
        assertEquals(2, state.users.size)
        assertEquals(7L, state.usersUpdatedMillis)
        assertEquals(AdminCallError.OFFLINE, state.usersError)
        assertTrue(state.usersStale)
    }

    @Test
    fun aFailedChangeKeepsTheServerMessageAndNoConfirmation() = runTest {
        val repo = repository(mapOf("setAdminRole" to listOf(error("NOT_FOUND", "No account uses that email yet."))))
        val store = RolesStore(repo, AdminPlatform.ANDROID)
        val outcome = store.setRole(AdminRole.OWNER, "me@x.co", "a@b.co", AdminRole.DESK, "")
        assertEquals(RoleChangeOutcome.Failed(AdminCallError.NOT_FOUND), outcome)
        val state = store.state.value
        assertNull(state.lastConfirmed)
        assertEquals("No account uses that email yet.", state.changeServerMessage)
        assertEquals(listOf("setAdminRole"), sent.map { it.first })
    }

    @Test
    fun loadMoreAppendsTheNextPage() = runTest {
        val repo = repository(mapOf("getAuditLog" to listOf(auditAnswer(listOf("a1", "a2"), "a2"), auditAnswer(listOf("a3"), null))))
        val store = RolesStore(repo, AdminPlatform.ANDROID, pageSize = 2)
        store.refreshAudit()
        assertTrue(store.state.value.hasMoreAudit)
        store.loadMoreAudit()
        assertEquals(listOf("a1", "a2", "a3"), store.state.value.audit.map { it.id })
        assertTrue(!store.state.value.hasMoreAudit)
        store.loadMoreAudit()
        assertEquals(2, sent.size)
    }
}
