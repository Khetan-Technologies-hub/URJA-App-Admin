package com.khetantechnologies.urjaadmin.repository

import kotlinx.coroutines.CancellationException

class FirebaseAuthException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

interface FirebaseIdTokenProvider {
    @Throws(FirebaseAuthException::class, CancellationException::class)
    suspend fun getIdToken(forceRefresh: Boolean): String?
}
