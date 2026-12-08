package com.khetantechnologies.urjaadmin.data

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.repository.FirebaseIdTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FirebaseCallableClientTest {
    @Test
    fun sendsAuthenticatedCallableAndReturnsResult() = runTest {
        var capturedRequest: HttpRequestData? = null
        val httpClient = HttpClient(MockEngine { request ->
            capturedRequest = request
            respond(
                content = """{"result":{"status":"LIVE"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        })
        val client = FirebaseCallableClient(
            httpClient = httpClient,
            config = FirebaseFunctionsConfig("project-id", "us-central1"),
            idTokenProvider = fixedTokenProvider(),
        )

        try {
            val result = client.call(
                functionName = "publishMatchUpdate",
                data = buildJsonObject { put("matchId", "match-1") },
            )

            assertEquals("LIVE", result.jsonObject["status"]?.jsonPrimitive?.content)
            assertEquals(
                "https://us-central1-project-id.cloudfunctions.net/publishMatchUpdate",
                capturedRequest?.url?.toString(),
            )
            assertEquals("Bearer test-token", capturedRequest?.headers?.get(HttpHeaders.Authorization))
            val body = capturedRequest?.body as TextContent
            assertEquals("""{"data":{"matchId":"match-1"}}""", body.text)
        } finally {
            httpClient.close()
        }
    }

    @Test
    fun permissionDeniedRefreshesClaimsWithoutRetrying() = runTest {
        var requests = 0
        var refreshes = 0
        val httpClient = HttpClient(MockEngine {
            requests++
            respond(
                content = """{"error":{"status":"PERMISSION_DENIED","message":"Organizer access required"}}""",
                status = HttpStatusCode.Forbidden,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        })
        val client = FirebaseCallableClient(
            httpClient = httpClient,
            config = FirebaseFunctionsConfig("project-id", "us-central1"),
            idTokenProvider = fixedTokenProvider(),
            onPermissionDenied = { refreshes++ },
        )

        try {
            assertFailsWith<FirebaseCallableException> {
                client.call("publishMatchUpdate", buildJsonObject {})
            }
            assertEquals(1, refreshes)
            assertEquals(1, requests, "a denied request must not be retried")
        } finally {
            httpClient.close()
        }
    }

    @Test
    fun surfacesCallableErrors() = runTest {
        val httpClient = HttpClient(MockEngine {
            respond(
                content = """{"error":{"status":"PERMISSION_DENIED","message":"Organizer access required"}}""",
                status = HttpStatusCode.Forbidden,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        })
        val client = FirebaseCallableClient(
            httpClient = httpClient,
            config = FirebaseFunctionsConfig("project-id", "us-central1"),
            idTokenProvider = fixedTokenProvider(),
        )

        try {
            val exception = assertFailsWith<FirebaseCallableException> {
                client.call("publishMatchUpdate", buildJsonObject {})
            }
            assertEquals("PERMISSION_DENIED", exception.status)
            assertEquals("Organizer access required", exception.message)
        } finally {
            httpClient.close()
        }
    }

    @Test
    fun refusesToCallWithoutAnIdToken() = runTest {
        val httpClient = HttpClient(MockEngine {
            error("Request must not be sent without an ID token")
        })
        val client = FirebaseCallableClient(
            httpClient = httpClient,
            config = FirebaseFunctionsConfig("project-id", "us-central1"),
            idTokenProvider = object : FirebaseIdTokenProvider {
                override suspend fun getIdToken(forceRefresh: Boolean): String? = null
            },
        )

        try {
            val exception = assertFailsWith<FirebaseCallableException> {
                client.call("publishMatchUpdate", buildJsonObject {})
            }
            assertEquals("UNAUTHENTICATED", exception.status)
        } finally {
            httpClient.close()
        }
    }

    private fun fixedTokenProvider() = object : FirebaseIdTokenProvider {
        override suspend fun getIdToken(forceRefresh: Boolean): String = "test-token"
    }
}
