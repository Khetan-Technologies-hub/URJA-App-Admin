package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * A single-choice filter or option chip in URJA colours, with a 48 dp touch target and a check mark
 * when selected (so selection never relies on colour alone).
 */
@Composable
fun UrjaFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = UrjaTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, style = UrjaTheme.type.label, maxLines = 1) },
        modifier = modifier.heightIn(min = UrjaTheme.sizes.touchTarget),
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(UrjaTheme.sizes.iconSmall)) }
        } else {
            null
        },
        shape = UrjaTheme.shapes.md,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            labelColor = colors.textSecondary,
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.primary,
            selectedLeadingIconColor = colors.primary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = colors.outline,
            selectedBorderColor = colors.primary,
            borderWidth = UrjaTheme.sizes.border,
            selectedBorderWidth = UrjaTheme.sizes.border,
        ),
    )
}
