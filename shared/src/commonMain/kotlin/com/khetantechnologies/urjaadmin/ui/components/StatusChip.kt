package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/** Match status as a pill: LIVE filled red with a dot, UPCOMING, FINAL. Always text, never colour alone. */
@Composable
fun StatusChip(status: MatchStatus, modifier: Modifier = Modifier) {
    val colors = UrjaTheme.colors
    val (container, content) = when (status) {
        MatchStatus.UPCOMING -> colors.primaryContainer to colors.primaryInk
        MatchStatus.LIVE -> colors.live to colors.onLive
        MatchStatus.COMPLETED -> colors.completedContainer to colors.completedInk
    }
    Pill(LocalizationRegistry.t(status.labelKey), container, content, modifier, dot = status == MatchStatus.LIVE)
}

/** Unpublished fixture: a dashed outline instead of a fill, so it reads as "not yet real". */
@Composable
fun DraftChip(modifier: Modifier = Modifier) {
    val colors = UrjaTheme.colors
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
    val stroke = UrjaTheme.sizes.border
    val line = colors.outline
    Pill(
        LocalizationRegistry.t(Strings.matches_draft),
        Color.Transparent,
        colors.textMuted,
        modifier.drawBehind {
            drawRoundRect(
                color = line,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                style = Stroke(width = stroke.toPx(), pathEffect = dash),
            )
        },
        dot = false,
    )
}

@Composable
private fun Pill(text: String, container: Color, content: Color, modifier: Modifier, dot: Boolean) {
    val spacing = UrjaTheme.spacing
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .heightIn(min = UrjaTheme.sizes.statusChip)
            .background(container, UrjaTheme.shapes.pill)
            // Vertical padding only shows at large font scales; at 1x the minimum height sets the size.
            .padding(horizontal = spacing.md, vertical = spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs + spacing.xxs),
    ) {
        if (dot) Box(Modifier.size(UrjaTheme.sizes.liveDot).background(content, CircleShape))
        Text(text.uppercase(), style = UrjaTheme.type.caption.copy(letterSpacing = 0.06.em), color = content, maxLines = 1, overflow = TextOverflow.Clip)
    }
}
