package com.khetantechnologies.urjaadmin.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 4 dp spacing scale from `docs/design-system.md`. */
@Immutable
data class UrjaSpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
)

/** Component sizes and layout breakpoints. */
@Immutable
data class UrjaSizes(
    /** Minimum size of anything a finger or pointer can activate. */
    val touchTarget: Dp = 48.dp,
    /** Height of a form field (Material's outlined text field minimum). */
    val fieldHeight: Dp = 56.dp,
    val tableRowCompact: Dp = 48.dp,
    val tableRowExpanded: Dp = 40.dp,
    val tableColumnMinWidth: Dp = 96.dp,
    val icon: Dp = 24.dp,
    val iconSmall: Dp = 16.dp,
    val iconLarge: Dp = 48.dp,
    val spinnerInline: Dp = 18.dp,
    val spinnerStroke: Dp = 2.dp,
    val border: Dp = 1.dp,
    /** Dash and gap of a dashed outline, e.g. a pending avatar. */
    val dashOn: Dp = 6.dp,
    val dashOff: Dp = 4.dp,
    /** Filter chip height; the touch target is still 48 dp. */
    val chip: Dp = 40.dp,
    val statusChip: Dp = 28.dp,
    val noElevation: Dp = 0.dp,
    /** Score pad button heights: phone pad, and desktop pad with a key hint. */
    val padHeight: Dp = 64.dp,
    val padHeightTall: Dp = 72.dp,
    /** Width at which the scoreboard shows both teams side by side. */
    val scoreboardSideBySideMin: Dp = 720.dp,
    val focusRing: Dp = 2.dp,
    val railWidth: Dp = 88.dp,
    val eraStripeHeight: Dp = 4.dp,
    val navIndicatorWidth: Dp = 3.dp,
    val liveDot: Dp = 8.dp,
    val formMaxWidth: Dp = 720.dp,
    val dialogMaxWidth: Dp = 480.dp,
    val authCardMaxWidth: Dp = 400.dp,
    /** Narrowest fixture card; wider windows fit more columns instead of stretching one. */
    val fixtureCardMinWidth: Dp = 320.dp,
    /** Match actions side pane on wide Desktop windows (ticket #7). */
    val matchPanelWidth: Dp = 400.dp,
    /** Schedule list pane beside the match form on wide windows (ticket #41). */
    val schedulePaneWidth: Dp = 400.dp,
    /** Border of the selected card in a list. */
    val selectedBorder: Dp = 2.dp,
    val mediumBreakpoint: Dp = 600.dp,
    val expandedBreakpoint: Dp = 1024.dp,
)

@Immutable
data class UrjaShapes(
    val sm: RoundedCornerShape = RoundedCornerShape(8.dp),
    val md: RoundedCornerShape = RoundedCornerShape(12.dp),
    val lg: RoundedCornerShape = RoundedCornerShape(16.dp),
    val pill: RoundedCornerShape = RoundedCornerShape(percent = 50),
)
