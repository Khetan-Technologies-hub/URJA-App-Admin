package com.khetantechnologies.urjaadmin.auth

/** A Google credential from the platform sign-in UI. */
data class GoogleCredential(
    val idToken: String,
    val accessToken: String? = null,
)

/**
 * Platform Google sign-in, supplied by each app shell: Credential Manager on Android, the
 * GoogleSignIn SDK on iOS, the system-browser loopback flow on Desktop.
 */
interface GoogleIdTokenSource {
    /** Shows the platform sign-in UI. Throws [AuthFailure] with a typed reason on failure. */
    @Throws(AuthFailure::class, kotlin.coroutines.cancellation.CancellationException::class)
    suspend fun signIn(): GoogleCredential

    /** Forgets the platform's remembered Google account, if it keeps one. Best effort. */
    @Throws(kotlin.coroutines.cancellation.CancellationException::class)
    suspend fun signOut()
}

/**
 * Secure storage for one serialized session: Android Keystore-backed storage, the iOS Keychain,
 * or the Desktop OS credential store. Never a plain file.
 */
interface SecureTokenStore {
    fun read(): String?
    fun write(value: String)
    fun clear()
}
