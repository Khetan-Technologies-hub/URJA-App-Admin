package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import io.ktor.client.HttpClient

/**
 * Manual composition root shared by the three app shells. Each shell supplies its platform
 * Google sign-in and secure store; everything else is built here once per process.
 *
 * [config] is `null` when the build has no Firebase settings: the app still starts, and sign-in
 * reports [SignInError.NOT_CONFIGURED].
 */
class AdminServices(
    val config: FirebaseFunctionsConfig?,
    google: GoogleIdTokenSource,
    store: SecureTokenStore,
    httpClient: HttpClient,
) {
    /** Uses the platform's default Ktor engine (OkHttp, Darwin or CIO). Also the Swift entry point. */
    constructor(config: FirebaseFunctionsConfig?, google: GoogleIdTokenSource, store: SecureTokenStore) :
        this(config, google, store, HttpClient())

    val auth: AuthRepository = AuthRepository(FirebaseRestAuth(httpClient, config), google, store)

    /** The only way to call admin Functions; `null` until the build is configured. */
    val callables: FirebaseCallableClient? = config?.let {
        FirebaseCallableClient(
            httpClient = httpClient,
            config = it,
            idTokenProvider = auth,
            onPermissionDenied = auth::refreshAfterPermissionDenied,
        )
    }
}
