package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

enum class UrjaButtonVariant { PRIMARY, SECONDARY, DANGER, TEXT }

/**
 * The only button screens use: 12 dp radius, no shadow. At least [com.khetantechnologies.urjaadmin.ui.theme.UrjaSizes.touchTarget]
 * tall. While [loading] the button is disabled and shows a spinner, so a request in flight can
 * never be submitted twice.
 */
@Composable
fun UrjaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: UrjaButtonVariant = UrjaButtonVariant.PRIMARY,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    val colors = UrjaTheme.colors
    val sizes = UrjaTheme.sizes
    val spacing = UrjaTheme.spacing
    val shape = UrjaTheme.shapes.md
    val isEnabled = enabled && !loading
    val sized = modifier.heightIn(min = sizes.touchTarget)
    val padding = PaddingValues(horizontal = spacing.lg, vertical = spacing.sm)
    val content: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(sizes.spinnerInline),
                    strokeWidth = sizes.spinnerStroke,
                    color = LocalContentColor.current,
                )
            } else if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(sizes.iconSmall))
            }
            Text(text, style = UrjaTheme.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    when (variant) {
        // DANGER is tonal (red ink on a red tint), as in the design system's Remove button.
        UrjaButtonVariant.PRIMARY, UrjaButtonVariant.DANGER -> Button(
            onClick = onClick,
            modifier = sized,
            enabled = isEnabled,
            shape = shape,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (variant == UrjaButtonVariant.DANGER) colors.dangerContainer else colors.primary,
                contentColor = if (variant == UrjaButtonVariant.DANGER) colors.dangerInk else colors.onPrimary,
                disabledContainerColor = colors.surfaceAlt,
                disabledContentColor = colors.textDisabled,
            ),
        ) { content() }

        UrjaButtonVariant.SECONDARY -> OutlinedButton(
            onClick = onClick,
            modifier = sized,
            enabled = isEnabled,
            shape = shape,
            contentPadding = padding,
            border = BorderStroke(sizes.border, if (isEnabled) colors.primary else colors.divider),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = colors.primary,
                disabledContainerColor = colors.surfaceAlt,
                disabledContentColor = colors.textDisabled,
            ),
        ) { content() }

        UrjaButtonVariant.TEXT -> TextButton(
            onClick = onClick,
            modifier = sized,
            enabled = isEnabled,
            shape = shape,
            contentPadding = padding,
            colors = ButtonDefaults.textButtonColors(
                contentColor = colors.primary,
                disabledContentColor = colors.textDisabled,
            ),
        ) { content() }
    }
}
