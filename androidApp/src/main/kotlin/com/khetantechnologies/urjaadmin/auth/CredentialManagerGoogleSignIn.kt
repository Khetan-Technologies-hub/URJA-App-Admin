package com.khetantechnologies.urjaadmin.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Android Google sign-in through Credential Manager. [webClientId] is the Firebase project's Web
 * OAuth client ID, so the returned Google ID token is accepted by `signInWithIdp`.
 */
class CredentialManagerGoogleSignIn(
    private val appContext: Context,
    private val currentActivity: () -> Activity?,
    private val webClientId: String,
) : GoogleIdTokenSource {

    @Throws(AuthFailure::class, CancellationException::class)
    override suspend fun signIn(): GoogleCredential {
        if (webClientId.isBlank()) throw AuthFailure(SignInError.NOT_CONFIGURED, "Google Web client ID is missing")
        val activity = currentActivity() ?: throw AuthFailure(SignInError.FAILED, "No activity to show sign-in")
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(
                GetGoogleIdOption.Builder()
                    .setServerClientId(webClientId)
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(false)
                    .build(),
            )
            .build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (exception: GetCredentialCancellationException) {
            throw AuthFailure(SignInError.CANCELLED, cause = exception)
        } catch (exception: NoCredentialException) {
            throw AuthFailure(SignInError.NO_GOOGLE_ACCOUNT, cause = exception)
        } catch (exception: GetCredentialInterruptedException) {
            throw AuthFailure(SignInError.OFFLINE, cause = exception)
        } catch (exception: GetCredentialException) {
            val text = "${exception.type} ${exception.message}".lowercase()
            val reason = if (NETWORK_HINTS.any { it in text }) SignInError.OFFLINE else SignInError.FAILED
            throw AuthFailure(reason, exception.type, exception)
        }
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw AuthFailure(SignInError.FAILED, "Unexpected credential type")
        }
        return try {
            GoogleCredential(idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } catch (exception: GoogleIdTokenParsingException) {
            throw AuthFailure(SignInError.FAILED, cause = exception)
        }
    }

    @Throws(CancellationException::class)
    override suspend fun signOut() {
        try {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (exception: ClearCredentialException) {
            // Best effort: the Firebase session is already cleared.
        }
    }

    private companion object {
        val NETWORK_HINTS = listOf("network", "timeout", "unable to resolve", "ioexception", "offline")
    }
}
