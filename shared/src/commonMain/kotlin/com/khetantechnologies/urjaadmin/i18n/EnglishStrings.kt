package com.khetantechnologies.urjaadmin.i18n

/**
 * English string map - the default locale strings.
 * Format: String key -> English translation
 */
object EnglishStrings {
    val strings: Map<String, String> = mapOf(
        Strings.app_name to "URJAAdmin",
        Strings.app_version to "1.0.0",

        Strings.confirm to "Confirm",
        Strings.cancel to "Cancel",
        Strings.save to "Save",
        Strings.reset to "Reset",

        Strings.status_pending to "Pending",
        Strings.status_synced to "Synced",
        Strings.status_failed to "Failed",

        Strings.error_unexpected to "An unexpected error occurred. Please try again.",
        Strings.error_offline to "You appear to be offline. Please check your connection.",
        Strings.error_validation to "Please check your inputs and try again.",
        Strings.error_not_found to "The requested resource was not found.",

        Strings.page_dashboard to "Dashboard",
        Strings.page_settings to "Settings",
        Strings.page_users to "Users",
        Strings.page_logs to "Logs",

        Strings.loading to "Loading...",
        Strings.no_data to "No data available",
        Strings.error to "Error",
        Strings.success to "Success",
    )

    fun get(key: String): String = strings[key] ?: key
}