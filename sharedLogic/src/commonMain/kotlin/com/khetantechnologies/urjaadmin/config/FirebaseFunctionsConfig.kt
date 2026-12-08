package com.khetantechnologies.urjaadmin.config

/**
 * Firebase settings for this build. Values come from each platform's local, uncommitted
 * configuration (`local.properties` or `GoogleService-Info.plist`), never from source.
 */
data class FirebaseFunctionsConfig(
    val projectId: String,
    val region: String,
    val emulatorBaseUrl: String? = null,
    /** Firebase Web API key, used by the Auth REST API. */
    val apiKey: String? = null,
    /** Auth emulator origin, for example `http://127.0.0.1:9099`. */
    val authEmulatorUrl: String? = null,
) {
    init {
        require(projectId.isNotBlank()) { "Firebase project ID must not be blank" }
        require(region.isNotBlank()) { "Firebase Functions region must not be blank" }
    }

    fun endpoint(functionName: String): String {
        require(functionName.matches(Regex("[A-Za-z0-9_-]+"))) {
            "Invalid Firebase callable function name"
        }

        return emulatorBaseUrl
            ?.trimEnd('/')
            ?.let { "$it/$projectId/$region/$functionName" }
            ?: "https://$region-$projectId.cloudfunctions.net/$functionName"
    }

    /** `accounts:signInWithIdp` and friends. */
    fun identityToolkitUrl(method: String): String =
        "${authBase("identitytoolkit.googleapis.com")}/v1/$method"

    /** Secure-token refresh endpoint. */
    fun secureTokenUrl(): String = "${authBase("securetoken.googleapis.com")}/v1/token"

    private fun authBase(host: String): String =
        authEmulatorUrl?.trimEnd('/')?.let { "$it/$host" } ?: "https://$host"

    companion object {
        /** Builds a config from platform settings, or `null` when a required value is missing. */
        fun fromSettings(
            projectId: String?,
            region: String?,
            apiKey: String?,
            emulatorBaseUrl: String? = null,
            authEmulatorUrl: String? = null,
        ): FirebaseFunctionsConfig? {
            if (projectId.isNullOrBlank() || region.isNullOrBlank()) return null
            return FirebaseFunctionsConfig(
                projectId = projectId,
                region = region,
                emulatorBaseUrl = emulatorBaseUrl?.takeIf { it.isNotBlank() },
                apiKey = apiKey?.takeIf { it.isNotBlank() },
                authEmulatorUrl = authEmulatorUrl?.takeIf { it.isNotBlank() },
            )
        }
    }
}
