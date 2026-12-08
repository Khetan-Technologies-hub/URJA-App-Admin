package com.khetantechnologies.urjaadmin.auth

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Drives the loopback flow with a simulated browser and a local stand-in for Google's token endpoint. */
class LoopbackGoogleSignInTest {
    private val tokenServer = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private var tokenForm: Map<String, String> = emptyMap()
    private var tokenStatus = 200
    private var tokenBody = """{"id_token":"google-id-token","access_token":"access"}"""

    init {
        tokenServer.createContext("/token") { exchange ->
            tokenForm = parse(exchange.requestBody.readBytes().decodeToString())
            val bytes = tokenBody.toByteArray()
            exchange.sendResponseHeaders(tokenStatus, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        tokenServer.start()
    }

    @AfterTest
    fun stop() = tokenServer.stop(0)

    private fun signIn(browser: (URI) -> Unit) = LoopbackGoogleSignIn(
        clientId = "client-id",
        clientSecret = "client-secret",
        openBrowser = browser,
        authEndpoint = "https://accounts.example.test/auth",
        tokenEndpoint = "http://127.0.0.1:${tokenServer.address.port}/token",
    )

    /** Acts as the browser: Google redirects back to the app's loopback listener. */
    private fun redirect(authUrl: URI, extra: (Map<String, String>) -> String) {
        val params = parse(authUrl.rawQuery)
        thread {
            val target = URI("${params.getValue("redirect_uri")}/?${extra(params)}")
            HttpClient.newHttpClient().send(HttpRequest.newBuilder(target).build(), HttpResponse.BodyHandlers.discarding())
        }
    }

    @Test
    fun exchangesCodeWithPkceAndReturnsIdToken() = runBlocking {
        var authParams: Map<String, String> = emptyMap()
        val credential = signIn { uri ->
            authParams = parse(uri.rawQuery)
            redirect(uri) { "code=auth-code&state=${it.getValue("state")}" }
        }.signIn()

        assertEquals(GoogleCredential("google-id-token", "access"), credential)
        assertTrue(authParams.getValue("redirect_uri").startsWith("http://127.0.0.1:"))
        assertEquals("S256", authParams["code_challenge_method"])
        assertEquals("openid email profile", authParams["scope"])
        assertEquals("auth-code", tokenForm["code"])
        assertEquals("authorization_code", tokenForm["grant_type"])
        assertEquals(authParams["redirect_uri"], tokenForm["redirect_uri"])
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(tokenForm.getValue("code_verifier").toByteArray()),
        )
        assertEquals(authParams["code_challenge"], challenge, "verifier must match the PKCE challenge")
    }

    @Test
    fun deniedConsentIsCancelled() = runBlocking {
        val failure = assertFailsWith<AuthFailure> {
            signIn { uri -> redirect(uri) { "error=access_denied&state=${it.getValue("state")}" } }.signIn()
        }
        assertEquals(SignInError.CANCELLED, failure.reason)
    }

    @Test
    fun wrongStateIsIgnoredAndInvalidClientIsNotConfigured() = runBlocking {
        tokenStatus = 401
        tokenBody = """{"error":"invalid_client"}"""
        val failure = assertFailsWith<AuthFailure> {
            signIn { uri ->
                redirect(uri) { "code=forged&state=wrong" }
                redirect(uri) { "code=auth-code&state=${it.getValue("state")}" }
            }.signIn()
        }
        assertEquals(SignInError.NOT_CONFIGURED, failure.reason)
        assertEquals("auth-code", tokenForm["code"], "a redirect with the wrong state must be ignored")
    }

    @Test
    fun missingClientIdIsNotConfigured() = runBlocking {
        val failure = assertFailsWith<AuthFailure> {
            LoopbackGoogleSignIn("", "", openBrowser = { error("must not open") }).signIn()
        }
        assertEquals(SignInError.NOT_CONFIGURED, failure.reason)
    }

    private fun parse(query: String?): Map<String, String> = query.orEmpty().split('&').filter { '=' in it }.associate {
        val (key, value) = it.split('=', limit = 2)
        URLDecoder.decode(key, Charsets.UTF_8) to URLDecoder.decode(value, Charsets.UTF_8)
    }
}
