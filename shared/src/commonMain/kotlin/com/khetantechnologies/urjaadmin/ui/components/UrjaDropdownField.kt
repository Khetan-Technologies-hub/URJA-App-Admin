package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/** One choice of a [UrjaDropdownField]. */
data class DropdownOption(val id: String, val label: String)

/**
 * A pick-one field as an exposed Material 3 dropdown, styled like [UrjaTextField]: label above,
 * helper or error below (error with an icon, never colour alone). Long names ellipsize.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UrjaDropdownField(
    label: String,
    selectedId: String,
    options: List<DropdownOption>,
    onSelect: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    var expanded by remember { mutableStateOf(false) }
    val shown = options.firstOrNull { it.id == selectedId }?.label ?: ""
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(label, style = UrjaTheme.type.label, color = colors.textSecondary)
        ExposedDropdownMenuBox(expanded = expanded && enabled, onExpandedChange = { expanded = it && enabled }) {
            OutlinedTextField(
                value = shown,
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                singleLine = true,
                isError = error != null,
                placeholder = { Text(placeholder, style = UrjaTheme.type.body, color = colors.textMuted) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                textStyle = UrjaTheme.type.body,
                shape = UrjaTheme.shapes.md,
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
                    .fillMaxWidth()
                    .heightIn(min = UrjaTheme.sizes.touchTarget)
                    .semantics {
                        contentDescription = label
                        // The chosen value is read after the label, not hidden by it.
                        stateDescription = shown.ifEmpty { placeholder }
                        if (error != null) error(error)
                    },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    disabledTextColor = colors.textDisabled,
                    errorTextColor = colors.textPrimary,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    disabledContainerColor = colors.surfaceAlt,
                    errorContainerColor = colors.surface,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.outline,
                    disabledBorderColor = colors.divider,
                    errorBorderColor = colors.danger,
                ),
            )
            ExposedDropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false },
                containerColor = colors.surface,
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label, style = UrjaTheme.type.body, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = {
                            onSelect(option.id)
                            expanded = false
                        },
                        modifier = Modifier.heightIn(min = UrjaTheme.sizes.touchTarget),
                    )
                }
            }
        }
        when {
            error != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = colors.dangerInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
                Text(error, style = UrjaTheme.type.caption, color = colors.dangerInk)
            }
            helper != null -> Text(helper, style = UrjaTheme.type.caption, color = colors.textMuted)
        }
    }
}
