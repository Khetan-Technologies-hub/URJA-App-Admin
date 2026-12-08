package com.khetantechnologies.urjaadmin.matches

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IstTimeTest {
    @Test
    fun formatsEpochInIstRegardlessOfDeviceZone() {
        // 2025-02-14T18:29:00Z = 2025-02-14 11:59 PM IST; one minute later is 12:00 AM IST.
        assertEquals("11:59 PM IST", IstTime.formatTime(1_739_557_740_000))
        assertEquals("12:00 AM IST", IstTime.formatTime(1_739_557_800_000))
        // 2025-02-14T06:30:00Z = 12:00 PM IST.
        assertEquals("12:00 PM IST", IstTime.formatTime(1_739_514_600_000))
    }

    @Test
    fun readsServerTimeLabels() {
        assertEquals(0, IstTime.minutesOfLabel("12:00 AM IST"))
        assertEquals(12 * 60, IstTime.minutesOfLabel("12:00 PM IST"))
        assertEquals(16 * 60 + 30, IstTime.minutesOfLabel("04:30 PM IST"))
        assertEquals(9 * 60 + 5, IstTime.minutesOfLabel("9:05 am"))
        assertNull(IstTime.minutesOfLabel("TBC"))
        assertNull(IstTime.minutesOfLabel("13:00 PM IST"))
    }
}
