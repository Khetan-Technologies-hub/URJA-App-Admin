package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/** Flat surface with a 1 dp border; clickable when [onClick] is given. */
@Composable
fun UrjaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = UrjaTheme.colors
    val border = BorderStroke(UrjaTheme.sizes.border, colors.divider)
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(UrjaTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm),
            content = content,
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = UrjaTheme.shapes.md,
            color = colors.surface,
            contentColor = colors.textPrimary,
            border = border,
        ) { body() }
    } else {
        Surface(
            modifier = modifier,
            shape = UrjaTheme.shapes.md,
            color = colors.surface,
            contentColor = colors.textPrimary,
            border = border,
        ) { body() }
    }
}
