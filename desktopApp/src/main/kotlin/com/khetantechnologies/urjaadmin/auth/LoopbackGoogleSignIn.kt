package com.khetantechnologies.urjaadmin.auth

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.awt.Desktop
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.minutes

/**
 * Desktop Google sign-in (specification §4.4): the OAuth 2.0 authorization-code flow for
 * installed apps, with PKCE, in the system browser, and a one-shot redirect listener on
 * `127.0.0.1`. Returns Google's ID token for Firebase `signInWithIdp`.
 *
 * [clientId] and [clientSecret] belong to a Google "Desktop app" OAuth client. Google treats a
 * Desktop client secret as non-confidential; it is still kept out of the repository.
 */
class LoopbackGoogleSignIn(
    private val clientId: String,
    private val clientSecret: String,
    private val openBrowser: (URI) -> Unit = ::openInSystemBrowser,
    private val http: HttpClient = HttpClient.newHttpClient(),
    private val authEndpoint: String = AUTH_ENDPOINT,
    private val tokenEndpoint: String = TOKEN_ENDPOINT,
) : GoogleIdTokenSource {

    @Throws(AuthFailure::class, CancellationException::class)
    override suspend fun signIn(): GoogleCredential {
        if (clientId.isBlank()) throw AuthFailure(SignInError.NOT_CONFIGURED, "Desktop OAuth client ID is missing")
        val verifier = randomUrlSafe(64)
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = randomUrlSafe(24)
        val result = CompletableDeferred<Map<String, String>>()

        val server = try {
            HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        } catch (exception: IOException) {
            throw AuthFailure(SignInError.FAILED, "Unable to start the sign-in listener", exception)
        }
        server.createContext("/") { exchange ->
            val params = parseQuery(exchange.requestURI.rawQuery)
            val accepted = params["state"] == state
            val page = if (accepted && params["code"] != null) COMPLETE_PAGE else CLOSED_PAGE
            val bytes = page.toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
            if (accepted) result.complete(params)
        }
        server.start()
        try {
            val redirectUri = "http://127.0.0.1:${server.address.port}"
            val authUrl = authEndpoint + "?" + formEncode(
                "client_id" to clientId,
                "redirect_uri" to redirectUri,
                "response_type" to "code",
                "scope" to "openid email profile",
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
                "state" to state,
                "prompt" to "select_account",
            )
            try {
                openBrowser(URI(authUrl))
            } catch (exception: Exception) {
                throw AuthFailure(SignInError.FAILED, "Unable to open the system browser", exception)
            }

            val params = try {
                withTimeout(SIGN_IN_TIMEOUT) { result.await() }
            } catch (timeout: TimeoutCancellationException) {
                throw AuthFailure(SignInError.CANCELLED, "Browser sign-in timed out", timeout)
            }
            params["error"]?.let { error ->
                val reason = if (error == "access_denied") SignInError.CANCELLED else SignInError.FAILED
                throw AuthFailure(reason, error)
            }
            val code = params["code"] ?: throw AuthFailure(SignInError.FAILED, "No authorization code")
            return exchangeCode(code, verifier, redirectUri)
        } finally {
            server.stop(0)
        }
    }

    @Throws(CancellationException::class)
    override suspend fun signOut() {
        // The browser keeps its own Google session; nothing is remembered by the app itself.
    }

    private suspend fun exchangeCode(code: String, verifier: String, redirectUri: String): GoogleCredential {
        val form = formEncode(
            "code" to code,
            "client_id" to clientId,
            "client_secret" to clientSecret,
            "redirect_uri" to redirectUri,
            "grant_type" to "authorization_code",
            "code_verifier" to verifier,
        )
        val request = HttpRequest.newBuilder(URI(tokenEndpoint))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        val response = try {
            withContext(Dispatchers.IO) { http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            throw AuthFailure(SignInError.OFFLINE, "Google token exchange failed", exception)
        }
        val body = try {
            json.parseToJsonElement(response.body()) as? JsonObject
        } catch (exception: Exception) {
            null
        } ?: throw AuthFailure(SignInError.FAILED, "Invalid Google token response")
        fun field(key: String) = (body[key] as? JsonPrimitive)?.contentOrNull
        if (response.statusCode() !in 200..299) {
            val error = field("error") ?: "HTTP_${response.statusCode()}"
            val reason = if (error == "invalid_client" || error == "unauthorized_client") {
                SignInError.NOT_CONFIGURED
            } else {
                SignInError.FAILED
            }
            throw AuthFailure(reason, error)
        }
        val idToken = field("id_token") ?: throw AuthFailure(SignInError.FAILED, "Google returned no ID token")
        return GoogleCredential(idToken = idToken, accessToken = field("access_token"))
    }

    private companion object {
        const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        val SIGN_IN_TIMEOUT = 5.minutes
        val json = Json { ignoreUnknownKeys = true }
        val random = SecureRandom()

        // Static pages: no user data is echoed back into the browser.
        const val COMPLETE_PAGE = "<!doctype html><meta charset=utf-8><title>URJA Admin</title>" +
            "<body style=\"font-family:system-ui,sans-serif;background:#F8F5EE;color:#2B241B;padding:48px\">" +
            "<h1>Signed in</h1><p>You can close this tab and return to URJA Admin.</p></body>"
        const val CLOSED_PAGE = "<!doctype html><meta charset=utf-8><title>URJA Admin</title>" +
            "<body style=\"font-family:system-ui,sans-serif;background:#F8F5EE;color:#2B241B;padding:48px\">" +
            "<h1>Sign-in not completed</h1><p>Return to URJA Admin to try again.</p></body>"

        fun randomUrlSafe(bytes: Int): String = base64Url(ByteArray(bytes).also(random::nextBytes))

        fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        fun formEncode(vararg pairs: Pair<String, String>): String = pairs.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, Charsets.UTF_8)}=${URLEncoder.encode(value, Charsets.UTF_8)}"
        }

        fun parseQuery(query: String?): Map<String, String> = query.orEmpty()
            .split('&')
            .filter { '=' in it }
            .associate {
                val (key, value) = it.split('=', limit = 2)
                URLDecoder.decode(key, Charsets.UTF_8) to URLDecoder.decode(value, Charsets.UTF_8)
            }
    }
}

/** Opens [uri] in the user's default browser, with OS fallbacks where AWT Desktop is missing. */
fun openInSystemBrowser(uri: URI) {
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(uri)
        return
    }
    val os = System.getProperty("os.name").lowercase()
    val command = when {
        "win" in os -> listOf("rundll32", "url.dll,FileProtocolHandler", uri.toString())
        "mac" in os -> listOf("open", uri.toString())
        else -> listOf("xdg-open", uri.toString())
    }
    ProcessBuilder(command).start()
}
