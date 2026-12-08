package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.i18n.Strings

/**
 * Why `publishMatchUpdate` did not confirm an update (specification §6.10). Reasons that carry
 * [showsServerMessage] are shown with the server's own message, e.g. "Cannot transition match
 * from LIVE to LIVE."
 */
enum class MatchUpdateError(val messageKey: String, val showsServerMessage: Boolean = false) {
    NOT_SIGNED_IN(Strings.match_error_not_signed_in),
    NO_PERMISSION(Strings.match_error_no_permission),
    /** The request may not have reached the server; the last confirmed score is still what fans see. */
    OFFLINE(Strings.match_error_offline),
    /** The match is not in a state that allows this update (`failed-precondition`). */
    INVALID_TRANSITION(Strings.match_error_invalid_transition, showsServerMessage = true),
    /** The server refused the scores (`invalid-argument`). */
    INVALID_SCORE(Strings.match_error_invalid_score, showsServerMessage = true),
    NOT_FOUND(Strings.match_error_not_found),
    /** A stored match is malformed (`data-loss`). */
    DATA_PROBLEM(Strings.match_error_data_problem),
    NOT_CONFIGURED(Strings.match_error_not_configured),
    UNKNOWN(Strings.match_error_unknown),
    ;

    companion object {
        /** Maps a callable failure to the reason the user sees. */
        fun from(exception: FirebaseCallableException): MatchUpdateError = when (exception.status) {
            "UNAUTHENTICATED", "HTTP_401" -> NOT_SIGNED_IN
            "PERMISSION_DENIED", "HTTP_403" -> NO_PERMISSION
            "UNAVAILABLE", "DEADLINE_EXCEEDED", "HTTP_503", "HTTP_504" -> OFFLINE
            "FAILED_PRECONDITION" -> INVALID_TRANSITION
            "INVALID_ARGUMENT" -> INVALID_SCORE
            "NOT_FOUND" -> NOT_FOUND
            "DATA_LOSS" -> DATA_PROBLEM
            else -> UNKNOWN
        }
    }
}

/** Thrown by [MatchUpdateRepository]. [serverMessage] is the server's text, when it sent one. */
class MatchUpdateException(
    val reason: MatchUpdateError,
    val serverMessage: String? = null,
    cause: Throwable? = null,
) : Exception(serverMessage ?: reason.name, cause)
