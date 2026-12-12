package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.repository.FirebaseAuthException
import com.khetantechnologies.urjaadmin.repository.FirebaseIdTokenProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Owns the signed-in session on every platform: Google sign-in through [google], Firebase tokens
 * through [restAuth], persistence through [store]. It is the app's [FirebaseIdTokenProvider], so
 * the callable client always gets a fresh token, and [state] tells the UI what to show.
 *
 * Rules from ticket #5 and specification §4.3–4.4:
 * - force a token refresh right after sign-in and after a permission-denied response;
 * - an account without an admin role is [AuthState.AccessDenied];
 * - sign out clears the stored tokens and the in-memory session.
 */
class AuthRepository @OptIn(ExperimentalTime::class) constructor(
    private val restAuth: FirebaseRestAuth,
    private val google: GoogleIdTokenSource,
    private val store: SecureTokenStore,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : FirebaseIdTokenProvider {

    private class Live(
        val idToken: String?,
        val refreshToken: String,
        val expiresAtMillis: Long,
        val claims: AdminClaims,
    )

    private val mutex = Mutex()
    private var live: Live? = null
    private val _state = MutableStateFlow<AuthState>(AuthState.Restoring)

    val state: StateFlow<AuthState> = _state.asStateFlow()

    /**
     * Applies a pending coordinator assignment when a token has no role (#20, #40). Set by [AdminServices]
     * after the callable client exists, as that client takes its tokens from this repository.
     */
    var pendingAccess: PendingAccessCheck? = null

    /** Restores a stored session at launch, refreshing it so the role is current. */
    @Throws(CancellationException::class)
    suspend fun restore() {
        mutex.withLock {
            val stored = readStore()
            if (stored == null) {
                _state.value = AuthState.SignedOut()
                return
            }
            live = Live(null, stored.refreshToken, 0, stored.claims)
            try {
                apply(restAuth.refresh(stored.refreshToken))
            } catch (failure: AuthFailure) {
                when (failure.reason) {
                    // Offline or a transient failure: show the last known role, marked stale.
                    // Admin calls still need a fresh token, so they fail until we are back online.
                    SignInError.OFFLINE, SignInError.FAILED -> publish(stored.claims, stale = true)
                    else -> endSession(failure.reason)
                }
            }
        }
    }

    /** Runs the platform Google sign-in, then exchanges and force-refreshes Firebase tokens. */
    @Throws(CancellationException::class)
    suspend fun signIn() {
        _state.value = AuthState.SigningIn
        try {
            val credential = google.signIn()
            mutex.withLock {
                val tokens = restAuth.signInWithGoogle(credential)
                // Force a refresh so claims granted since the account was created are included.
                apply(restAuth.refresh(tokens.refreshToken))
            }
            claimPendingAccess()
        } catch (cancellation: CancellationException) {
            _state.value = AuthState.SignedOut()
            throw cancellation
        } catch (failure: AuthFailure) {
            mutex.withLock { live = null }
            _state.value = AuthState.SignedOut(failure.reason)
        } catch (unexpected: Exception) {
            // A platform sign-in bug must show "sign-in failed", never crash the app.
            mutex.withLock { live = null }
            _state.value = AuthState.SignedOut(SignInError.FAILED)
        }
    }

    /** "Check again" on the access-denied screen: re-reads the role from a fresh token. */
    @Throws(CancellationException::class)
    suspend fun checkAccessAgain() {
        val denied = _state.value as? AuthState.AccessDenied
        if (denied != null) _state.value = denied.copy(checking = true, error = null)
        try {
            if (!claimPendingAccess()) getIdToken(forceRefresh = true)
        } catch (exception: FirebaseAuthException) {
            val reason = (exception.cause as? AuthFailure)?.reason ?: SignInError.FAILED
            val current = _state.value
            if (current is AuthState.AccessDenied) _state.value = current.copy(checking = false, error = reason)
        }
    }

    /**
     * When the session has no role, asks [pendingAccess] to apply a pending coordinator assignment and,
     * if the server says the account has a role now, refreshes the token so it carries it.
     * Returns whether it refreshed. Failures leave the access-denied screen as it was; "Check
     * again" can retry. Must not hold [mutex]: the callable takes its token from [getIdToken].
     */
    private suspend fun claimPendingAccess(): Boolean {
        if (_state.value !is AuthState.AccessDenied) return false
        val check = pendingAccess ?: return false
        val hasAccess = try {
            check.hasAccessNow()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            false
        }
        if (!hasAccess) return false
        return try {
            getIdToken(forceRefresh = true)
            true
        } catch (exception: FirebaseAuthException) {
            // The sign-in itself succeeded; a failed extra refresh must not undo it.
            false
        }
    }

    /** Call after a callable answers PERMISSION_DENIED: the role may have changed. */
    @Throws(CancellationException::class)
    suspend fun refreshAfterPermissionDenied() {
        try {
            getIdToken(forceRefresh = true)
        } catch (exception: FirebaseAuthException) {
            // The original permission error is what the caller reports.
        }
    }

    /** Clears stored tokens, the in-memory session and the platform's remembered account. */
    @Throws(CancellationException::class)
    suspend fun signOut() {
        mutex.withLock {
            live = null
            clearStore()
        }
        _state.value = AuthState.SignedOut()
        try {
            google.signOut()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            // Best effort: the Firebase session is already gone.
        }
    }

    @Throws(FirebaseAuthException::class, CancellationException::class)
    override suspend fun getIdToken(forceRefresh: Boolean): String? = mutex.withLock {
        val current = live ?: return@withLock null
        val fresh = current.idToken != null && current.expiresAtMillis - nowMillis() > REFRESH_MARGIN_MILLIS
        if (fresh && !forceRefresh) return@withLock current.idToken
        try {
            apply(restAuth.refresh(current.refreshToken))
            live?.idToken
        } catch (failure: AuthFailure) {
            if (failure.reason == SignInError.SESSION_EXPIRED || failure.reason == SignInError.ACCOUNT_DISABLED) {
                endSession(failure.reason)
            }
            throw FirebaseAuthException("Unable to refresh the Firebase session", failure)
        }
    }

    /** Must hold [mutex]. */
    private fun apply(tokens: FirebaseTokens) {
        val claims = IdTokenClaims.decode(tokens.idToken)
            ?: throw AuthFailure(SignInError.FAILED, "Firebase returned an unreadable ID token")
        live = Live(
            idToken = tokens.idToken,
            refreshToken = tokens.refreshToken,
            expiresAtMillis = nowMillis() + tokens.expiresInSeconds * 1000,
            claims = claims,
        )
        writeStore(StoredSession(tokens.refreshToken, claims))
        publish(claims, stale = false)
    }

    private fun publish(claims: AdminClaims, stale: Boolean) {
        val session = claims.toUserSession()
        _state.value = if (session.role != null) {
            AuthState.SignedIn(session, stale)
        } else {
            AuthState.AccessDenied(session)
        }
    }

    /** Must hold [mutex]. */
    private fun endSession(reason: SignInError) {
        live = null
        clearStore()
        _state.value = AuthState.SignedOut(reason)
    }

    private fun readStore(): StoredSession? = try {
        store.read()?.let(StoredSession::decode)
    } catch (exception: Exception) {
        null
    }

    private fun writeStore(session: StoredSession) {
        try {
            store.write(session.encode())
        } catch (exception: Exception) {
            // The session still works for this run; it just won't be restored next launch.
        }
    }

    private fun clearStore() {
        try {
            store.clear()
        } catch (exception: Exception) {
            // Nothing else to do; a later read of a damaged record is ignored.
        }
    }

    private companion object {
        /** Refresh a little before expiry so a call never goes out with an expiring token. */
        const val REFRESH_MARGIN_MILLIS = 5 * 60 * 1000L
    }
}
