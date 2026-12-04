package com.khetantechnologies.urjaadmin.i18n

/**
 * Shared string keys - never hard-code user-facing text in platform layers.
 * Platforms render via their localization helper (strings(key) in Compose, loc.t(key) in Swift).
 * Parameterized strings use {0}-style placeholders resolved by the platform helper.
 */
object Strings {
    // App labels
    val app_name = "app_name"
    val app_version = "app_version"

    // Action buttons
    val confirm = "confirm"
    val cancel = "cancel"
    val save = "save"
    val reset = "reset"

    // Status labels
    val status_pending = "status_pending"
    val status_synced = "status_synced"
    val status_failed = "status_failed"

    // Error messages (keys - platforms provide localized strings)
    val error_unexpected = "error_unexpected"
    val error_offline = "error_offline"
    val error_validation = "error_validation"
    val error_not_found = "error_not_found"

    // Page titles
    val page_dashboard = "page_dashboard"
    val page_settings = "page_settings"
    val page_users = "page_users"
    val page_logs = "page_logs"

    // Common UI
    val loading = "loading"
    val no_data = "no_data"
    val error = "error"
    val success = "success"
}