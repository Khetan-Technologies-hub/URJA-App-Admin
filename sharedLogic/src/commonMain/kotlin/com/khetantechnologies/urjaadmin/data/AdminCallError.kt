package com.khetantechnologies.urjaadmin.data

import com.khetantechnologies.urjaadmin.i18n.Strings
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Why an admin callable did not confirm a request (specification §6.10). Shared by every admin
 * feature that calls the URJA Functions. Reasons with [showsServerMessage] are shown with the
 * server's own text, which names the field or state that was refused.
 */
/**
 * Why an admin call failed. [messageKey] is worded for a change (a save may or may not have gone
 * through); [loadMessageKey] is worded for a load, where nothing was being changed.
 */
enum class AdminCallError(val messageKey: String, val showsServerMessage: Boolean = false, loadMessageKey: String? = null) {
    NOT_SIGNED_IN(Strings.call_error_not_signed_in),
    NO_PERMISSION(Strings.call_error_no_permission),
    /** The request may not have reached the server. Nothing is assumed to have changed. */
    OFFLINE(Strings.call_error_offline, loadMessageKey = Strings.call_error_offline_load),
    /** `invalid-argument`: the server refused a field. */
    INVALID_INPUT(Strings.call_error_invalid_input, showsServerMessage = true),
    /** `failed-precondition`: the change isn't allowed in the current state. */
    NOT_ALLOWED_NOW(Strings.call_error_not_allowed_now, showsServerMessage = true, loadMessageKey = Strings.call_error_not_allowed_now_load),
    /** `not-found`: the account or document doesn't exist. */
    NOT_FOUND(Strings.call_error_not_found, showsServerMessage = true),
    /** `data-loss`, or an answer this app can't read. */
    DATA_PROBLEM(Strings.call_error_data_problem),
    NOT_CONFIGURED(Strings.call_error_not_configured, loadMessageKey = Strings.call_error_not_configured_load),
    UNKNOWN(Strings.call_error_unknown, loadMessageKey = Strings.call_error_unknown_load),
    ;

    /** The message for a failed load (a list or page that couldn't be fetched). */
    val loadMessageKey: String = loadMessageKey ?: messageKey

    companion object {
        fun from(exception: FirebaseCallableException): AdminCallError = when (exception.status) {
            "UNAUTHENTICATED", "HTTP_401" -> NOT_SIGNED_IN
            "PERMISSION_DENIED", "HTTP_403" -> NO_PERMISSION
            "UNAVAILABLE", "DEADLINE_EXCEEDED", "HTTP_503", "HTTP_504" -> OFFLINE
            "INVALID_ARGUMENT" -> INVALID_INPUT
            "FAILED_PRECONDITION" -> NOT_ALLOWED_NOW
            "NOT_FOUND" -> NOT_FOUND
            "DATA_LOSS" -> DATA_PROBLEM
            else -> UNKNOWN
        }
    }
}

/**
 * Thrown by admin repositories. [serverMessage] is the server's text when it sent one; [field] is
 * `details.field` from an `invalid-argument` answer, such as `maxTeamSize` or `players[2].name`.
 */
class AdminCallException(
    val reason: AdminCallError,
    val serverMessage: String? = null,
    val field: String? = null,
    cause: Throwable? = null,
    /** `details.reason` from the server, a stable code such as `SPORT_LIVE` or `DUPLICATE_COUNTER`. */
    val serverReason: String? = null,
) : Exception(serverMessage ?: reason.name, cause)

/**
 * Calls an admin Function and maps every failure to [AdminCallException]. A `null` client means
 * the build has no Firebase settings.
 */
@Throws(AdminCallException::class, CancellationException::class)
suspend fun FirebaseCallableClient?.callAdmin(functionName: String, data: JsonObject): JsonElement {
    val client = this ?: throw AdminCallException(AdminCallError.NOT_CONFIGURED)
    return try {
        client.call(functionName, data)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (exception: FirebaseCallableException) {
        val details = exception.details as? JsonObject
        val field = (details?.get("field") as? JsonPrimitive)?.contentOrNull
        val serverReason = (details?.get("reason") as? JsonPrimitive)?.contentOrNull
        throw AdminCallException(AdminCallError.from(exception), exception.message, field, exception, serverReason)
    }
}

/** An answer that doesn't have the expected shape is never treated as success. */
fun unexpectedAnswer(functionName: String): AdminCallException =
    AdminCallException(AdminCallError.DATA_PROBLEM, "$functionName returned an unexpected answer")
