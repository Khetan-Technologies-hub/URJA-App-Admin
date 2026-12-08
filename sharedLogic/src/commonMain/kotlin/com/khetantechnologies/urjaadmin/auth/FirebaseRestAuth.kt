package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Firebase tokens for one signed-in user. */
data class FirebaseTokens(
    val idToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
)

/**
 * Firebase Auth over its REST API, so Android, iOS and Desktop share one sign-in and refresh
 * path (specification §4.4): `accounts:signInWithIdp` exchanges a Google ID token, and the
 * secure-token endpoint refreshes. Works against the Auth emulator when
 * [FirebaseFunctionsConfig.authEmulatorUrl] is set.
 */
class FirebaseRestAuth(
    private val httpClient: HttpClient,
    private val config: FirebaseFunctionsConfig?,
) {
    @Throws(AuthFailure::class, CancellationException::class)
    suspend fun signInWithGoogle(credential: GoogleCredential): FirebaseTokens {
        val (config, apiKey) = requireConfig()
        val postBody = buildString {
            append("id_token=").append(credential.idToken.encodeURLParameter())
            credential.accessToken?.let { append("&access_token=").append(it.encodeURLParameter()) }
            append("&providerId=google.com")
        }
        val body = request {
            httpClient.post(config.identityToolkitUrl("accounts:signInWithIdp")) {
                parameter("key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(
                    buildJsonObject {
                        put("postBody", postBody)
                        put("requestUri", "http://localhost")
                        put("returnSecureToken", true)
                        put("returnIdpCredential", true)
                    }.toString(),
                )
            }
        }
        return FirebaseTokens(
            idToken = body.requireString("idToken"),
            refreshToken = body.requireString("refreshToken"),
            expiresInSeconds = body.string("expiresIn")?.toLongOrNull() ?: DEFAULT_EXPIRY_SECONDS,
        )
    }

    @Throws(AuthFailure::class, CancellationException::class)
    suspend fun refresh(refreshToken: String): FirebaseTokens {
        val (config, apiKey) = requireConfig()
        val body = request {
            httpClient.submitForm(
                url = config.secureTokenUrl(),
                formParameters = parameters {
                    append("grant_type", "refresh_token")
                    append("refresh_token", refreshToken)
                },
            ) {
                parameter("key", apiKey)
            }
        }
        return FirebaseTokens(
            idToken = body.requireString("id_token"),
            refreshToken = body.string("refresh_token") ?: refreshToken,
            expiresInSeconds = body.string("expires_in")?.toLongOrNull() ?: DEFAULT_EXPIRY_SECONDS,
        )
    }

    private fun requireConfig(): Pair<FirebaseFunctionsConfig, String> {
        val config = config ?: throw AuthFailure(SignInError.NOT_CONFIGURED, "Firebase settings are missing")
        val apiKey = config.apiKey ?: throw AuthFailure(SignInError.NOT_CONFIGURED, "Firebase API key is missing")
        return config to apiKey
    }

    private suspend fun request(send: suspend () -> HttpResponse): JsonObject {
        val response = try {
            send()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            throw AuthFailure(SignInError.OFFLINE, "Firebase Auth request failed", exception)
        }
        val text = try {
            response.bodyAsText()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            throw AuthFailure(SignInError.OFFLINE, "Unable to read Firebase Auth response", exception)
        }
        val json = try {
            authJson.parseToJsonElement(text).jsonObject
        } catch (exception: Exception) {
            throw AuthFailure(SignInError.FAILED, "Invalid Firebase Auth response (HTTP ${response.status.value})", exception)
        }
        if (!response.status.isSuccess() || "error" in json) {
            val code = (json["error"] as? JsonObject)?.string("message")
                ?: (json["error"] as? JsonPrimitive)?.contentOrNull
                ?: "HTTP_${response.status.value}"
            throw AuthFailure(reasonFor(code), code)
        }
        return json
    }

    companion object {
        private const val DEFAULT_EXPIRY_SECONDS = 3600L

        /** Maps a Firebase Auth REST error code to a typed reason. */
        internal fun reasonFor(code: String): SignInError {
            val key = code.substringBefore(' ').substringBefore(':').uppercase()
            return when (key) {
                "TOKEN_EXPIRED", "INVALID_REFRESH_TOKEN", "USER_NOT_FOUND", "INVALID_GRANT_TYPE",
                "MISSING_REFRESH_TOKEN", "CREDENTIAL_TOO_OLD_LOGIN_AGAIN", "INVALID_ID_TOKEN",
                -> SignInError.SESSION_EXPIRED
                "USER_DISABLED" -> SignInError.ACCOUNT_DISABLED
                "API_KEY_INVALID", "INVALID_API_KEY", "CONFIGURATION_NOT_FOUND", "OPERATION_NOT_ALLOWED",
                "PROJECT_NOT_FOUND",
                -> SignInError.NOT_CONFIGURED
                else -> if ("API KEY" in code.uppercase()) {
                    SignInError.NOT_CONFIGURED
                } else {
                    SignInError.FAILED
                }
            }
        }
    }
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.requireString(key: String): String =
    string(key) ?: throw AuthFailure(SignInError.FAILED, "Firebase Auth response is missing $key")
