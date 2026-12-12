package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/** A failed request. Pass [onRetry] when the action can safely be retried. */
@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    val colors = UrjaTheme.colors
    Banner(
        message = message,
        icon = Icons.Default.Warning,
        container = colors.dangerContainer,
        ink = colors.dangerInk,
        border = colors.danger,
        onRetry = onRetry,
        modifier = modifier,
    )
}

/**
 * The data below is the last server-confirmed copy, not live. [lastUpdated] is the
 * already-formatted time of the last successful update.
 */
@Composable
fun StaleBanner(lastUpdated: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    val colors = UrjaTheme.colors
    Banner(
        message = LocalizationRegistry.t(Strings.stale_banner, lastUpdated),
        icon = Icons.Default.Info,
        container = colors.warningContainer,
        ink = colors.warningInk,
        border = colors.warningBorder,
        onRetry = onRetry,
        modifier = modifier,
    )
}

/** A neutral heads-up in the stale (warning) style, for state that is not an error. */
@Composable
fun NoticeBanner(message: String, modifier: Modifier = Modifier) {
    val colors = UrjaTheme.colors
    Banner(
        message = message,
        icon = Icons.Default.Info,
        container = colors.warningContainer,
        ink = colors.warningInk,
        border = colors.warningBorder,
        onRetry = null,
        modifier = modifier,
    )
}

@Composable
private fun Banner(
    message: String,
    icon: ImageVector,
    container: Color,
    ink: Color,
    border: Color,
    onRetry: (() -> Unit)?,
    modifier: Modifier,
) {
    val spacing = UrjaTheme.spacing
    val sizes = UrjaTheme.sizes
    Surface(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = UrjaTheme.shapes.md,
        color = container,
        contentColor = ink,
        border = BorderStroke(sizes.border, border),
    ) {
        Row(
            modifier = Modifier.padding(start = spacing.md, end = spacing.xs).heightIn(min = sizes.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(sizes.icon))
            Text(
                message,
                style = UrjaTheme.type.bodySmall,
                color = ink,
                modifier = Modifier.weight(1f).padding(vertical = spacing.sm),
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = sizes.touchTarget),
                    colors = ButtonDefaults.textButtonColors(contentColor = ink),
                ) {
                    Text(LocalizationRegistry.t(Strings.action_retry), style = UrjaTheme.type.label)
                }
            }
        }
    }
}

/**
 * One line of sync state under a score or list: "Server confirmed" in success green with a check,
 * or "N waiting to send" in primary with a refresh mark. Announced politely when it changes.
 */
@Composable
fun StateLine(text: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
        Text(text, style = UrjaTheme.type.bodySmall, color = color)
    }
}
