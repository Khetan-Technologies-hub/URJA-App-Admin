package com.khetantechnologies.urjaadmin.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Colour tokens from `docs/design-system.md`. Screens read these through [UrjaTheme.colors] and
 * never declare raw colours. `ThemeContrastTest` keeps the text pairs at WCAG AA.
 */
@Immutable
data class UrjaColors(
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textDisabled: Color,
    val divider: Color,
    val outline: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val dangerInk: Color,
    val warningContainer: Color,
    val warningInk: Color,
    val warningBorder: Color,
    val successContainer: Color,
    val successInk: Color,
    val live: Color,
    val onLive: Color,
    val completedContainer: Color,
    val completedInk: Color,
    val navBackground: Color,
    val navContent: Color,
    val navContentMuted: Color,
    val navSelected: Color,
    val onNavSelected: Color,
    /** Gold bar beside the selected sidebar item (3.5:1 on navSelected). */
    val navIndicator: Color,
    val eraAadi: Color,
    val eraVirasat: Color,
    val eraUdaan: Color,
    val eraVijay: Color,
    /** URJA gold. Decorative only (2.6:1 on light surfaces): indicators, never text. */
    val accentGold: Color,
    val scrim: Color,
) {
    /** The four era accents, in fest order, for the decorative era stripe. */
    val eraStripe: List<Color> get() = listOf(eraAadi, eraVirasat, eraUdaan, eraVijay)
}

/** URJA warm paper and gold, tuned for outdoor contrast. */
val LightUrjaColors = UrjaColors(
    background = Color(0xFFF8F5EE),
    surface = Color(0xFFFFFDF8),
    surfaceAlt = Color(0xFFF3EDE0),
    textPrimary = Color(0xFF2B241B),
    textSecondary = Color(0xFF4A3F33),
    textMuted = Color(0xFF5E5245),
    textDisabled = Color(0xFF8C7E6E),
    divider = Color(0xFFE3D8C6),
    outline = Color(0xFF7D6E57),
    primary = Color(0xFF9A4520),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF6E6D2),
    danger = Color(0xFFB42318),
    onDanger = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFFFDF0EE),
    dangerInk = Color(0xFF912018),
    warningContainer = Color(0xFFFFF4E0),
    warningInk = Color(0xFF7A2E0E),
    warningBorder = Color(0xFFB54708),
    successContainer = Color(0xFFEDF6EC),
    successInk = Color(0xFF05603A),
    live = Color(0xFF7B1E2B),
    onLive = Color(0xFFFFFFFF),
    completedContainer = Color(0xFFECE4D2),
    completedInk = Color(0xFF4A3F33),
    navBackground = Color(0xFF3B2A20),
    navContent = Color(0xFFF3EDE0),
    navContentMuted = Color(0xFFC9B8A0),
    navSelected = Color(0xFF7A4A35),
    onNavSelected = Color(0xFFFFFFFF),
    navIndicator = Color(0xFFE8A75A),
    eraAadi = Color(0xFF8A3A18),
    eraVirasat = Color(0xFF7B1E2B),
    eraUdaan = Color(0xFF0F4C81),
    eraVijay = Color(0xFF2E4A6B),
    accentGold = Color(0xFFD79044),
    scrim = Color(0x662B241B),
)
