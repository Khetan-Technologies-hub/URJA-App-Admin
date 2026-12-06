package com.khetantechnologies.urjaadmin.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Keeps the token pairs in docs/design-system.md at WCAG 2.2 AA. */
class ThemeContrastTest {
    private val c = LightUrjaColors

    private fun ratio(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private val textPairs = mapOf(
        "textPrimary/background" to (c.textPrimary to c.background),
        "textPrimary/surface" to (c.textPrimary to c.surface),
        "textSecondary/surface" to (c.textSecondary to c.surface),
        "textMuted/background" to (c.textMuted to c.background),
        "textMuted/surfaceAlt" to (c.textMuted to c.surfaceAlt),
        "onPrimary/primary" to (c.onPrimary to c.primary),
        "primary/surface" to (c.primary to c.surface),
        "primary/primaryContainer" to (c.primary to c.primaryContainer),
        "onDanger/danger" to (c.onDanger to c.danger),
        "dangerInk/dangerContainer" to (c.dangerInk to c.dangerContainer),
        "warningInk/warningContainer" to (c.warningInk to c.warningContainer),
        "successInk/successContainer" to (c.successInk to c.successContainer),
        "onLive/live" to (c.onLive to c.live),
        "completedInk/completedContainer" to (c.completedInk to c.completedContainer),
        "navContent/navBackground" to (c.navContent to c.navBackground),
        "navContentMuted/navBackground" to (c.navContentMuted to c.navBackground),
        "onNavSelected/navSelected" to (c.onNavSelected to c.navSelected),
    )

    @Test
    fun textPairsMeetAa() {
        val failing = textPairs.mapValues { (_, pair) -> ratio(pair.first, pair.second) }.filterValues { it < 4.5 }
        assertTrue(failing.isEmpty(), "Below 4.5:1: $failing")
    }

    @Test
    fun controlBordersMeetNonTextContrast() {
        assertTrue(ratio(c.outline, c.surface) >= 3.0)
        assertTrue(ratio(c.primary, c.surface) >= 3.0, "focus ring")
        assertTrue(ratio(c.warningBorder, c.warningContainer) >= 3.0)
        assertTrue(ratio(c.navIndicator, c.navSelected) >= 3.0, "gold indicator on selected nav item")
    }

    @Test
    fun touchTargetIsAtLeast48dp() {
        assertTrue(UrjaSizes().touchTarget >= 48.dp)
        assertTrue(UrjaSizes().tableRowCompact >= 48.dp)
    }

    @Test
    fun widthClassesMatchBreakpoints() {
        assertEquals(WindowWidthClass.COMPACT, widthClassFor(599.dp))
        assertEquals(WindowWidthClass.MEDIUM, widthClassFor(600.dp))
        assertEquals(WindowWidthClass.MEDIUM, widthClassFor(1023.dp))
        assertEquals(WindowWidthClass.EXPANDED, widthClassFor(1024.dp))
    }
}
