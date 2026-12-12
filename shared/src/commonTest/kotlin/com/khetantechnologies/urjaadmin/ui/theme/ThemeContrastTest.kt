package com.khetantechnologies.urjaadmin.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Keeps the token pairs in docs/design-system.md at WCAG 2.2 AA in both themes (Paper and Floodlight). */
class ThemeContrastTest {
    private val themes = mapOf("Paper" to PaperUrjaColors, "Floodlight" to FloodlightUrjaColors)

    private fun ratio(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** Every text colour on every background it is drawn on. Gold is never in this list: it is never text. */
    private fun textPairs(c: UrjaColors) = mapOf(
        "textPrimary/background" to (c.textPrimary to c.background),
        "textPrimary/surface" to (c.textPrimary to c.surface),
        "textPrimary/surfaceAlt" to (c.textPrimary to c.surfaceAlt),
        "textSecondary/background" to (c.textSecondary to c.background),
        "textSecondary/surface" to (c.textSecondary to c.surface),
        "textMuted/background" to (c.textMuted to c.background),
        "textMuted/surface" to (c.textMuted to c.surface),
        "textMuted/surfaceAlt" to (c.textMuted to c.surfaceAlt),
        "onPrimary/primary" to (c.onPrimary to c.primary),
        "primary/background" to (c.primary to c.background),
        "primary/surface" to (c.primary to c.surface),
        "primary/surfaceAlt" to (c.primary to c.surfaceAlt),
        "primaryInk/primaryContainer" to (c.primaryInk to c.primaryContainer),
        "onDanger/danger" to (c.onDanger to c.danger),
        "dangerInk/dangerContainer" to (c.dangerInk to c.dangerContainer),
        "dangerInk/surface" to (c.dangerInk to c.surface),
        "warningInk/warningContainer" to (c.warningInk to c.warningContainer),
        "successInk/successContainer" to (c.successInk to c.successContainer),
        "successInk/background" to (c.successInk to c.background),
        "successInk/surface" to (c.successInk to c.surface),
        "onLive/live" to (c.onLive to c.live),
        "liveInk/background" to (c.liveInk to c.background),
        "liveInk/surface" to (c.liveInk to c.surface),
        "completedInk/completedContainer" to (c.completedInk to c.completedContainer),
        "navContent/navBackground" to (c.navContent to c.navBackground),
        "navContentMuted/navBackground" to (c.navContentMuted to c.navBackground),
        "primary/navBackground" to (c.primary to c.navBackground),
        "onNavSelected/navSelected" to (c.onNavSelected to c.navSelected),
        "onInverse/inverseSurface" to (c.onInverse to c.inverseSurface),
        "onInverseMuted/inverseSurface" to (c.onInverseMuted to c.inverseSurface),
        "inversePrimary/inverseSurface" to (c.inversePrimary to c.inverseSurface),
        "onInversePrimary/inversePrimary" to (c.onInversePrimary to c.inversePrimary),
    )

    @Test
    fun textPairsMeetAaInBothThemes() {
        val failing = themes.flatMap { (theme, c) ->
            textPairs(c).mapNotNull { (name, pair) -> ratio(pair.first, pair.second).takeIf { it < 4.5 }?.let { "$theme $name=$it" } }
        }
        assertTrue(failing.isEmpty(), "Below 4.5:1: $failing")
    }

    @Test
    fun controlBordersMeetNonTextContrastInBothThemes() {
        themes.forEach { (theme, c) ->
            assertTrue(ratio(c.outline, c.surface) >= 3.0, "$theme outline")
            assertTrue(ratio(c.primary, c.surface) >= 3.0, "$theme focus ring")
            assertTrue(ratio(c.warningBorder, c.warningContainer) >= 3.0, "$theme warning border")
            assertTrue(ratio(c.danger, c.surface) >= 3.0, "$theme error border")
        }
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
