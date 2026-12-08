package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.UserSession
import kotlinx.serialization.json.Json

internal val authJson = Json { ignoreUnknownKeys = true }

/** Why signing in or keeping a session failed. Each reason has one user-facing message. */
enum class SignInError(val messageKey: String) {
    /** The user closed the Google prompt. Shown quietly, not as an error. */
    CANCELLED(Strings.sign_in_error_cancelled),
    OFFLINE(Strings.sign_in_error_offline),
    NO_GOOGLE_ACCOUNT(Strings.sign_in_error_no_account),
    /** Firebase or OAuth settings are missing from this build. */
    NOT_CONFIGURED(Strings.sign_in_error_not_configured),
    /** The stored session can no longer be refreshed; the user must sign in again. */
    SESSION_EXPIRED(Strings.sign_in_error_session_expired),
    ACCOUNT_DISABLED(Strings.sign_in_error_account_disabled),
    FAILED(Strings.sign_in_error_failed),
    ;

    val isQuiet: Boolean get() = this == CANCELLED
}

/** Thrown by the auth layer with a typed [reason]. */
class AuthFailure(
    val reason: SignInError,
    message: String = reason.name,
    cause: Throwable? = null,
) : Exception(message, cause)

/** What the app shows at its root. */
sealed interface AuthState {
    /** Reading a stored session at launch. */
    data object Restoring : AuthState

    data class SignedOut(val error: SignInError? = null) : AuthState

    data object SigningIn : AuthState

    /** Signed in with an admin role. [stale] is set when the role comes from a cached token. */
    data class SignedIn(val session: UserSession, val stale: Boolean = false) : AuthState

    /** Signed in, but the account has no admin role. The app never calls admin operations. */
    data class AccessDenied(
        val session: UserSession,
        val checking: Boolean = false,
        val error: SignInError? = null,
    ) : AuthState
}
