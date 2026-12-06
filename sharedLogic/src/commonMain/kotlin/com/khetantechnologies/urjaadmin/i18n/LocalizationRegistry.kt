package com.khetantechnologies.urjaadmin.i18n

object LocalizationRegistry {
    private val providers = mutableMapOf<String, (String) -> String>(
        "en" to { key -> EnglishStrings.get(key) },
    )

    fun register(locale: String, provider: (String) -> String) {
        providers[locale] = provider
    }

    fun resolve(locale: String, key: String, vararg args: Any?): String {
        val value = providers[locale]?.invoke(key)
            ?: EnglishStrings.get(key)
        return args.foldIndexed(value) { index, result, argument ->
            result.replace("{$index}", argument?.toString() ?: "")
        }
    }

    fun t(key: String, vararg args: Any?): String = resolve("en", key, *args)
}
