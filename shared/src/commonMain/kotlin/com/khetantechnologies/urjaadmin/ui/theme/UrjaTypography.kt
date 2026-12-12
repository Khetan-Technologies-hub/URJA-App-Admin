package com.khetantechnologies.urjaadmin.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import org.jetbrains.compose.resources.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import urjaadmin.shared.generated.resources.Res
import urjaadmin.shared.generated.resources.cinzel_bold
import urjaadmin.shared.generated.resources.jakarta_bold
import urjaadmin.shared.generated.resources.jakarta_medium
import urjaadmin.shared.generated.resources.jetbrains_bold
import urjaadmin.shared.generated.resources.jetbrains_semibold

/**
 * Type tokens from `docs/design-system.md`. Sizes are `sp` so they follow the OS font-size
 * setting. Cinzel 700 is for screen titles only ([headline]); Plus Jakarta Sans for all UI;
 * JetBrains Mono for every score, time and ID ([mono], [score]).
 */
@Immutable
data class UrjaTypography(
    /** Screen titles: Cinzel 700. Nothing else uses Cinzel. */
    val headline: TextStyle,
    val title: TextStyle,
    val subtitle: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    /** Section eyebrow: small, bold, tracked, in primary. */
    val eyebrow: TextStyle,
    val score: TextStyle,
    val mono: TextStyle,
    /** Score pad buttons: a digit or short label, a longer label, and the key hint under it. */
    val pad: TextStyle,
    val padLong: TextStyle,
    val padHint: TextStyle,
    /** Score in a phone team row. */
    val scoreCompact: TextStyle,
    /** The "U'27" mark in the navigation rail. */
    val brand: TextStyle,
)

private fun style(family: FontFamily, weight: FontWeight, size: Int, line: Int, tracking: Float = 0f) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp)

/** Built in composition because Compose resources load fonts there. */
@Composable
fun rememberUrjaTypography(): UrjaTypography {
    val cinzel = FontFamily(Font(Res.font.cinzel_bold, FontWeight.Bold))
    val jakarta = FontFamily(
        Font(Res.font.jakarta_medium, FontWeight.Medium),
        Font(Res.font.jakarta_bold, FontWeight.Bold),
    )
    val mono = FontFamily(
        Font(Res.font.jetbrains_semibold, FontWeight.SemiBold),
        Font(Res.font.jetbrains_bold, FontWeight.Bold),
    )
    return remember(cinzel, jakarta, mono) {
        UrjaTypography(
            headline = style(cinzel, FontWeight.Bold, 26, 32, 0.5f),
            title = style(jakarta, FontWeight.Bold, 20, 28),
            subtitle = style(jakarta, FontWeight.Bold, 16, 24),
            body = style(jakarta, FontWeight.Medium, 16, 24),
            bodySmall = style(jakarta, FontWeight.Medium, 14, 20),
            label = style(jakarta, FontWeight.Bold, 14, 20),
            caption = style(jakarta, FontWeight.Medium, 12, 16),
            eyebrow = style(jakarta, FontWeight.Bold, 12, 16, 1.4f),
            score = style(mono, FontWeight.Bold, 34, 40, -0.3f),
            mono = style(mono, FontWeight.SemiBold, 14, 20),
            pad = style(mono, FontWeight.Bold, 24, 28),
            padLong = style(mono, FontWeight.Bold, 14, 18),
            padHint = style(mono, FontWeight.SemiBold, 11, 14),
            scoreCompact = style(mono, FontWeight.Bold, 30, 36, -0.3f),
            brand = style(cinzel, FontWeight.Bold, 18, 24),
        )
    }
}
