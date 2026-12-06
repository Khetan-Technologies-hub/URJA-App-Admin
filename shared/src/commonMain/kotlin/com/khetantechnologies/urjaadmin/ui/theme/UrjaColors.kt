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
    val eraAadi: Color,
    val eraVirasat: Color,
    val eraUdaan: Color,
    val eraVijay: Color,
    val scrim: Color,
) {
    /** The four era accents, in fest order, for the decorative era stripe. */
    val eraStripe: List<Color> get() = listOf(eraAadi, eraVirasat, eraUdaan, eraVijay)
}

val LightUrjaColors = UrjaColors(
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF1F5F9),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF475569),
    textDisabled = Color(0xFF64748B),
    divider = Color(0xFFCBD5E1),
    outline = Color(0xFF64748B),
    primary = Color(0xFF0F4C81),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0ECF7),
    danger = Color(0xFFB42318),
    onDanger = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFFFEF3F2),
    dangerInk = Color(0xFF912018),
    warningContainer = Color(0xFFFFFAEB),
    warningInk = Color(0xFF7A2E0E),
    warningBorder = Color(0xFFB54708),
    successContainer = Color(0xFFECFDF3),
    successInk = Color(0xFF05603A),
    live = Color(0xFF7B1E2B),
    onLive = Color(0xFFFFFFFF),
    completedContainer = Color(0xFFE2E8F0),
    completedInk = Color(0xFF334155),
    navBackground = Color(0xFF0F172A),
    navContent = Color(0xFFE2E8F0),
    navContentMuted = Color(0xFF94A3B8),
    navSelected = Color(0xFF1E3A5F),
    onNavSelected = Color(0xFFFFFFFF),
    eraAadi = Color(0xFF8A3A18),
    eraVirasat = Color(0xFF7B1E2B),
    eraUdaan = Color(0xFF0F4C81),
    eraVijay = Color(0xFF2E4A6B),
    scrim = Color(0x660F172A),
)
