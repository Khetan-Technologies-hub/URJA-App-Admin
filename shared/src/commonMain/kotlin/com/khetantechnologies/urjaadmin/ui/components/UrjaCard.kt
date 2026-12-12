package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * Flat surface with a 1 dp hairline and no shadow; clickable when [onClick] is given. [era] adds
 * the sport's 4 dp era-colour rule across the top. [inverse] is the dark floodlight card used for
 * what is live; its content must use the `onInverse*` colours.
 * Fills the available width; constrain it with `widthIn` or `weight` in [modifier].
 */
@Composable
fun UrjaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    era: Color? = null,
    inverse: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = UrjaTheme.colors
    val container = if (inverse) colors.inverseSurface else colors.surface
    val ink = if (inverse) colors.onInverse else colors.textPrimary
    val border = BorderStroke(UrjaTheme.sizes.border, if (inverse) colors.inverseDivider else colors.divider)
    val body: @Composable () -> Unit = {
        Column {
            if (era != null) Box(Modifier.fillMaxWidth().height(UrjaTheme.sizes.eraStripeHeight).background(era))
            Column(
                modifier = Modifier.padding(UrjaTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm),
                content = content,
            )
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = UrjaTheme.shapes.lg,
            color = container,
            contentColor = ink,
            border = border,
        ) { body() }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = UrjaTheme.shapes.lg,
            color = container,
            contentColor = ink,
            border = border,
        ) { body() }
    }
}
