package com.khetantechnologies.urjaadmin.i18n

/**
 * Registry for managing localized strings. Platforms register their own
 * string providers and the registry resolves keys to localized values.
 * Parameterized strings use {0}-style placeholders.
 */
object LocalizationRegistry {

    private val providers = mutableMapOf<String, (String) -> String>()

    /**
     * Register a locale provider. The provider takes a string key and returns
     * the localized value, or null if not found (falls back to English).
     */
    fun register(locale: String, provider: (String) -> String) {
        providers[locale] = provider
    }

    /**
     * Resolve a string key for the given locale, falling back to English.
     */
    fun resolve(locale: String, key: String, vararg args: Any?): String {
        val provider = providers[locale] ?: providers["en"] ?: return EnglishStrings.get(key)
        val value = provider(key) ?: EnglishStrings.get(key)
        return if (args.isEmpty()) value else formatPlaceholders(value, args)
    }

    /**
     * Default English resolution.
     */
    fun t(key: String, vararg args: Any?): String {
        return resolve("en", key, *args)
    }

    private fun formatPlaceholders(template: String, args: Array<out Any?>): String {
        var result = template
        args.forEachIndexed { index, arg ->
            result = result.replace("{$index}", arg?.toString() ?: "")
        }
        return result
    }
}