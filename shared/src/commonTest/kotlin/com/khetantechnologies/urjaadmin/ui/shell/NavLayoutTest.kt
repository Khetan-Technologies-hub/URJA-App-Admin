package com.khetantechnologies.urjaadmin.ui.shell

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class NavLayoutTest {
    @Test
    fun touchDevicesFollowOrientation() {
        // Phone
        assertEquals(NavLayout.BOTTOM_BAR, navLayoutFor(390.dp, 844.dp, desktop = false))
        assertEquals(NavLayout.RAIL, navLayoutFor(844.dp, 390.dp, desktop = false))
        // Tablet (800 x 1280 dp)
        assertEquals(NavLayout.BOTTOM_BAR, navLayoutFor(800.dp, 1280.dp, desktop = false))
        assertEquals(NavLayout.RAIL, navLayoutFor(1280.dp, 800.dp, desktop = false))
        // Square counts as portrait
        assertEquals(NavLayout.BOTTOM_BAR, navLayoutFor(900.dp, 900.dp, desktop = false))
    }

    @Test
    fun desktopFollowsWidth() {
        assertEquals(NavLayout.BOTTOM_BAR, navLayoutFor(360.dp, 600.dp, desktop = true))
        assertEquals(NavLayout.BOTTOM_BAR, navLayoutFor(500.dp, 300.dp, desktop = true))
        assertEquals(NavLayout.RAIL, navLayoutFor(800.dp, 600.dp, desktop = true))
        assertEquals(NavLayout.SIDEBAR, navLayoutFor(1280.dp, 800.dp, desktop = true))
        assertEquals(NavLayout.SIDEBAR, navLayoutFor(1024.dp, 1400.dp, desktop = true))
    }
}
