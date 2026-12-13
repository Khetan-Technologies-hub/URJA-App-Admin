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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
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
    /** The open item of a list: a thicker border in the accent colour. */
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = UrjaTheme.colors
    val container = if (inverse) colors.inverseSurface else colors.surface
    val ink = if (inverse) colors.onInverse else colors.textPrimary
    val border = if (selected) BorderStroke(UrjaTheme.sizes.selectedBorder, colors.primary)
    else BorderStroke(UrjaTheme.sizes.border, if (inverse) colors.inverseDivider else colors.divider)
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
            modifier = modifier.fillMaxWidth().semantics { this.selected = selected },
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

/** A placeholder card with a dashed outline: nothing here yet. */
@Composable
fun UrjaDashedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val line = UrjaTheme.colors.outline
    val stroke = UrjaTheme.sizes.border
    val dash = UrjaTheme.sizes.dashOn
    val gap = UrjaTheme.sizes.dashOff
    val shape = UrjaTheme.shapes.lg
    Column(
        modifier = modifier.fillMaxWidth().drawBehind {
            drawRoundRect(
                color = line,
                cornerRadius = CornerRadius(shape.topStart.toPx(size, this)),
                style = Stroke(width = stroke.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx()))),
            )
        }.padding(UrjaTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        content = content,
    )
}
