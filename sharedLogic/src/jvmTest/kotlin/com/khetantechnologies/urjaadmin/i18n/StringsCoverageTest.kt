package com.khetantechnologies.urjaadmin.i18n

import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertTrue

class StringsCoverageTest {
    @Test
    fun everyDeclaredKeyHasEnglishText() {
        val keys = Strings::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java }
            .map { it.get(null) as String }
        assertTrue(keys.isNotEmpty())
        val missing = keys.filter { it !in EnglishStrings.strings }
        assertTrue(missing.isEmpty(), "Keys without English text: $missing")
    }
}
