package com.khetantechnologies.urjaadmin.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Round-trips a session through the real OS credential store under a throwaway test entry. */
class OsCredentialTokenStoreTest {
    @Test
    fun writesReadsAndClears() {
        val store = OsCredentialTokenStore(service = "URJA Admin test", account = "test-${System.nanoTime()}")
        try {
            val session = """{"v":1,"refreshToken":"${"r".repeat(400)}","uid":"u","organizer":true}"""
            store.write(session)
            assertEquals(session, store.read())
            store.write("second")
            assertEquals("second", store.read())
        } finally {
            store.clear()
        }
        assertNull(store.read())
        store.clear() // clearing an empty entry is harmless
    }
}
