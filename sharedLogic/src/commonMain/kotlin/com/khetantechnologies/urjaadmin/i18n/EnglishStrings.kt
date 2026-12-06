package com.khetantechnologies.urjaadmin.i18n

object EnglishStrings {
    val strings: Map<String, String> = mapOf(
        Strings.app_name to "URJA Organiser",
        Strings.page_dashboard to "Dashboard",
        Strings.loading to "Loading...",
        Strings.no_data to "No data available",
        Strings.error_unexpected to "An unexpected error occurred. Please try again.",
        Strings.error_offline to "You appear to be offline. Please check your connection.",
        Strings.error_validation to "Please check your inputs and try again.",
        Strings.error_not_found to "The requested resource was not found.",
    )

    fun get(key: String): String = strings[key] ?: key
}
