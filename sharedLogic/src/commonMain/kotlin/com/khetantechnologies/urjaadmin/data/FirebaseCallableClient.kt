package com.khetantechnologies.urjaadmin.data

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.repository.FirebaseIdTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class FirebaseCallableException(
    val status: String,
    message: String,
    val details: JsonElement? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

class FirebaseCallableClient(
    private val httpClient: HttpClient,
    private val config: FirebaseFunctionsConfig,
    private val idTokenProvider: FirebaseIdTokenProvider,
    private val json: Json = Json { ignoreUnknownKeys = true },
    /**
     * Called after a PERMISSION_DENIED answer, before the error is thrown. The app passes
     * `AuthRepository::refreshAfterPermissionDenied` so a changed role is picked up (§4.3).
     * The request itself is never retried: a consequential action must not be sent twice.
     */
    private val onPermissionDenied: suspend () -> Unit = {},
) {
    @Throws(FirebaseCallableException::class, CancellationException::class)
    suspend fun call(functionName: String, data: JsonObject): JsonElement {
        val endpoint = try {
            config.endpoint(functionName)
        } catch (exception: IllegalArgumentException) {
            throw FirebaseCallableException(
                status = "INVALID_ARGUMENT",
                message = exception.message ?: "Invalid callable configuration",
                cause = exception,
            )
        }

        val token = try {
            idTokenProvider.getIdToken(forceRefresh = false)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            throw FirebaseCallableException(
                status = "UNAUTHENTICATED",
                message = "Unable to obtain Firebase ID token",
                cause = exception,
            )
        } ?: throw FirebaseCallableException(
            status = "UNAUTHENTICATED",
            message = "A signed-in Firebase user is required",
        )

        val response = try {
            httpClient.post(endpoint) {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(buildJsonObject { put("data", data) }))
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            throw FirebaseCallableException(
                status = "UNAVAILABLE",
                message = "Firebase callable request failed",
                cause = exception,
            )
        }

        val responseBody = try {
            response.bodyAsText()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            throw FirebaseCallableException(
                status = "INTERNAL",
                message = "Unable to read Firebase callable response",
                cause = exception,
            )
        }
        val envelope = try {
            json.parseToJsonElement(responseBody).jsonObject
        } catch (exception: Exception) {
            throw FirebaseCallableException(
                status = if (response.status.isSuccess()) {
                    "INTERNAL"
                } else {
                    "HTTP_${response.status.value}"
                },
                message = if (response.status.isSuccess()) {
                    "Invalid Firebase callable response"
                } else {
                    "Firebase callable returned HTTP ${response.status.value}"
                },
                cause = exception,
            )
        }

        val error = envelope["error"]?.let { errorElement ->
            try {
                errorElement.jsonObject
            } catch (exception: Exception) {
                throw FirebaseCallableException(
                    status = "INTERNAL",
                    message = "Invalid Firebase callable error response",
                    cause = exception,
                )
            }
        }
        if (error != null) {
            val status = (error["status"] as? JsonPrimitive)?.contentOrNull ?: "INTERNAL"
            if (status == PERMISSION_DENIED) notifyPermissionDenied()
            throw FirebaseCallableException(
                status = status,
                message = (error["message"] as? JsonPrimitive)?.contentOrNull
                    ?: "Firebase callable failed",
                details = error["details"],
            )
        }

        if (!response.status.isSuccess()) {
            if (response.status.value == HTTP_FORBIDDEN) notifyPermissionDenied()
            throw FirebaseCallableException(
                status = "HTTP_${response.status.value}",
                message = "Firebase callable returned HTTP ${response.status.value}",
            )
        }

        return envelope["result"]
            ?: envelope["data"]
            ?: throw FirebaseCallableException(
                status = "INTERNAL",
                message = "Firebase callable response did not contain a result",
            )
    }

    private suspend fun notifyPermissionDenied() {
        try {
            onPermissionDenied()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            // The permission error is what the caller reports.
        }
    }

    private companion object {
        const val PERMISSION_DENIED = "PERMISSION_DENIED"
        const val HTTP_FORBIDDEN = 403
    }
}
