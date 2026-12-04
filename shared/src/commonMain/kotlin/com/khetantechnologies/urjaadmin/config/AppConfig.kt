package com.khetantechnologies.urjaadmin.config

/**
 * Shared configuration constants. Base URLs, app metadata.
 * Platforms can override base URLs via their own config files.
 */
object AppConfig {
    // Base URLs (platforms may override)
    const val DEFAULT_BASE_URL = "https://api.urjaadmin.com"
    const val DEFAULT_API_VERSION = "v1"

    // App metadata
    const val APP_NAME = "URJAAdmin"
    const val APP_VERSION = "1.0.0"

    // Network timeouts
    const val CONNECT_TIMEOUT_MS = 30_000L
    const val READ_TIMEOUT_MS = 30_000L
    const val WRITE_TIMEOUT_MS = 30_000L
}