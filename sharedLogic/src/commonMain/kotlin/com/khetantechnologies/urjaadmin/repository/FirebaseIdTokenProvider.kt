package com.khetantechnologies.urjaadmin.repository

class FirebaseAuthException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

interface FirebaseIdTokenProvider {
    @Throws(FirebaseAuthException::class)
    suspend fun getIdToken(forceRefresh: Boolean): String?
}
