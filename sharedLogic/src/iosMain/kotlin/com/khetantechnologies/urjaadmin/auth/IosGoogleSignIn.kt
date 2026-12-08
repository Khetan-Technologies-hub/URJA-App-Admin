package com.khetantechnologies.urjaadmin.auth

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Result callback the Swift Google sign-in bridge calls exactly once. */
interface IosGoogleSignInCallback {
    fun onSuccess(idToken: String, accessToken: String?)
    fun onFailure(error: SignInError)
}

/**
 * Implemented in Swift (`GoogleSignInBridge.swift`) on top of the GoogleSignIn SDK, which has no
 * Kotlin binding. Keeps the Kotlin side free of `expect`/`actual`.
 */
interface IosGoogleSignInBridge {
    fun signIn(callback: IosGoogleSignInCallback)
    fun signOut()
}

/** Adapts the callback-style Swift bridge to [GoogleIdTokenSource]. */
class BridgedGoogleIdTokenSource(private val bridge: IosGoogleSignInBridge) : GoogleIdTokenSource {
    @Throws(AuthFailure::class, kotlin.coroutines.cancellation.CancellationException::class)
    override suspend fun signIn(): GoogleCredential = suspendCancellableCoroutine { continuation ->
        bridge.signIn(object : IosGoogleSignInCallback {
            override fun onSuccess(idToken: String, accessToken: String?) {
                if (continuation.isActive) continuation.resume(GoogleCredential(idToken, accessToken))
            }

            override fun onFailure(error: SignInError) {
                if (continuation.isActive) continuation.resumeWithException(AuthFailure(error))
            }
        })
    }

    @Throws(kotlin.coroutines.cancellation.CancellationException::class)
    override suspend fun signOut() {
        bridge.signOut()
    }
}
