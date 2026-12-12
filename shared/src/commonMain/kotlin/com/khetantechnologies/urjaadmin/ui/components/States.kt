package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/** Nothing to show yet, with an optional next step. */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector = Icons.Default.Info,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    Column(
        modifier = modifier.fillMaxWidth().padding(spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(UrjaTheme.sizes.iconLarge + UrjaTheme.spacing.xl).background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.primaryInk, modifier = Modifier.size(UrjaTheme.sizes.icon))
        }
        if (title != null) {
            Text(
                title,
                style = UrjaTheme.type.title,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            message,
            style = UrjaTheme.type.body,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = UrjaTheme.sizes.dialogMaxWidth),
        )
        action?.invoke()
    }
}

/** Data or a callable result is on its way. */
@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String = LocalizationRegistry.t(Strings.loading),
) {
    val spacing = UrjaTheme.spacing
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(spacing.xl)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
    ) {
        CircularProgressIndicator(color = UrjaTheme.colors.primary)
        Text(message, style = UrjaTheme.type.body, color = UrjaTheme.colors.textSecondary)
    }
}
