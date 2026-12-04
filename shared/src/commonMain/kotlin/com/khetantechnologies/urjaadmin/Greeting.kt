package com.khetantechnologies.urjaadmin

import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry

class Greeting {
    private val platform = getPlatform()

    fun greet(): String {
        return LocalizationRegistry.t(com.khetantechnologies.urjaadmin.i18n.Strings.loading)
    }
}