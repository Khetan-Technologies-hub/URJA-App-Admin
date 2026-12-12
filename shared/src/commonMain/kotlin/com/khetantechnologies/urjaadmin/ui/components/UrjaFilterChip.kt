package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.layout.height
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
 * A single-choice filter or option chip: ink pill when selected, with a 48 dp touch target and a check mark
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
        // 40 dp pill as drawn; Material still pads the touch target out to 48 dp.
        modifier = modifier.height(UrjaTheme.sizes.chip),
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(UrjaTheme.sizes.iconSmall)) }
        } else {
            null
        },
        shape = UrjaTheme.shapes.pill,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            labelColor = colors.textPrimary,
            selectedContainerColor = colors.textPrimary,
            selectedLabelColor = colors.background,
            selectedLeadingIconColor = colors.background,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = colors.divider,
            selectedBorderColor = colors.textPrimary,
            borderWidth = UrjaTheme.sizes.border,
            selectedBorderWidth = UrjaTheme.sizes.border,
        ),
    )
}
