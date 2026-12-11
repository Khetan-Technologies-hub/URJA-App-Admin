package com.khetantechnologies.urjaadmin.data

import com.khetantechnologies.urjaadmin.i18n.EnglishStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A failed load is worded as a load: nothing was being changed, so no message talks of one. */
class AdminCallErrorWordingTest {
    @Test
    fun everyLoadMessageExistsAndNeverMentionsAChange() {
        AdminCallError.entries.forEach { error ->
            val text = EnglishStrings.strings[error.loadMessageKey]
            assertTrue(text != null, "Missing English text for ${error.loadMessageKey}")
            assertFalse(text.contains("change", ignoreCase = true), "$error's load message talks about a change: $text")
            assertFalse(text.contains("be sent", ignoreCase = true), "$error's load message talks about sending: $text")
        }
    }

    @Test
    fun offlineHasItsOwnLoadWordingAndSavesKeepTheirs() {
        assertNotEquals(AdminCallError.OFFLINE.messageKey, AdminCallError.OFFLINE.loadMessageKey)
        assertEquals("Couldn't reach the server. Check your connection, then retry.", EnglishStrings.get(AdminCallError.OFFLINE.loadMessageKey))
        assertTrue(EnglishStrings.get(AdminCallError.OFFLINE.messageKey).contains("change"), "a save still warns it may not have gone through")
        // Errors already worded for both keep one message.
        assertEquals(AdminCallError.NO_PERMISSION.messageKey, AdminCallError.NO_PERMISSION.loadMessageKey)
    }
}
