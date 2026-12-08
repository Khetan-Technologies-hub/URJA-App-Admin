package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.i18n.Strings

/** Why the fixture list could not be loaded (specification §6.10). Each reason has one message. */
enum class MatchLoadError(val messageKey: String) {
    /** No usable Firebase session; the user must sign in again. */
    NOT_SIGNED_IN(Strings.fixtures_error_not_signed_in),
    /** The server refused this account. */
    NO_PERMISSION(Strings.fixtures_error_no_permission),
    /** The request did not reach the server or timed out. */
    OFFLINE(Strings.fixtures_error_offline),
    /** A stored fixture is malformed, so the server refuses the whole list (`data-loss`). */
    DATA_PROBLEM(Strings.fixtures_error_data_problem),
    /** Firebase settings are missing from this build. */
    NOT_CONFIGURED(Strings.fixtures_error_not_configured),
    UNKNOWN(Strings.fixtures_error_unknown),
    ;

    companion object {
        /** Maps a callable failure to the reason the user sees. */
        fun from(exception: FirebaseCallableException): MatchLoadError = when (exception.status) {
            "UNAUTHENTICATED", "HTTP_401" -> NOT_SIGNED_IN
            "PERMISSION_DENIED", "HTTP_403" -> NO_PERMISSION
            "UNAVAILABLE", "DEADLINE_EXCEEDED", "HTTP_503", "HTTP_504" -> OFFLINE
            "DATA_LOSS" -> DATA_PROBLEM
            else -> UNKNOWN
        }
    }
}

/** Thrown by [MatchRepository] with a typed [reason]. */
class MatchLoadException(
    val reason: MatchLoadError,
    message: String = reason.name,
    cause: Throwable? = null,
) : Exception(message, cause)
