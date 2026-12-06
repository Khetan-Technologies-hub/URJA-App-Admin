package com.khetantechnologies.urjaadmin.config

data class FirebaseFunctionsConfig(
    val projectId: String,
    val region: String,
    val emulatorBaseUrl: String? = null,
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
}
