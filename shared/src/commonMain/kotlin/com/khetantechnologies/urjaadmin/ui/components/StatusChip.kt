package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/** Match status as icon + text on a tinted container. Status is never shown by colour alone. */
@Composable
fun StatusChip(status: MatchStatus, modifier: Modifier = Modifier) {
    val colors = UrjaTheme.colors
    val sizes = UrjaTheme.sizes
    val spacing = UrjaTheme.spacing
    val (container, content) = when (status) {
        MatchStatus.UPCOMING -> colors.primaryContainer to colors.primary
        MatchStatus.LIVE -> colors.live to colors.onLive
        MatchStatus.COMPLETED -> colors.completedContainer to colors.completedInk
    }
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .background(container, UrjaTheme.shapes.sm)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        when (status) {
            MatchStatus.LIVE -> Box(Modifier.size(sizes.liveDot).background(content, CircleShape))
            MatchStatus.UPCOMING -> Icon(Icons.Default.DateRange, null, tint = content, modifier = Modifier.size(sizes.iconSmall))
            MatchStatus.COMPLETED -> Icon(Icons.Default.CheckCircle, null, tint = content, modifier = Modifier.size(sizes.iconSmall))
        }
        Text(LocalizationRegistry.t(status.labelKey), style = UrjaTheme.type.label, color = content)
    }
}
