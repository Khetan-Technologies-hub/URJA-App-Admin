package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * Text input with a visible label above it (never placeholder-only) and helper or error text
 * below. Errors use an icon plus text, not colour alone.
 */
@Composable
fun UrjaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(label, style = UrjaTheme.type.label, color = colors.textSecondary)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UrjaTheme.sizes.touchTarget)
                .semantics {
                    contentDescription = label
                    if (error != null) error(error)
                },
            enabled = enabled,
            singleLine = singleLine,
            isError = error != null,
            textStyle = UrjaTheme.type.body,
            shape = UrjaTheme.shapes.md,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                disabledTextColor = colors.textDisabled,
                errorTextColor = colors.textPrimary,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                disabledContainerColor = colors.surfaceAlt,
                errorContainerColor = colors.surface,
                cursorColor = colors.primary,
                errorCursorColor = colors.danger,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outline,
                disabledBorderColor = colors.divider,
                errorBorderColor = colors.danger,
            ),
        )
        when {
            error != null -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = colors.dangerInk,
                    modifier = Modifier.size(UrjaTheme.sizes.iconSmall),
                )
                Text(error, style = UrjaTheme.type.caption, color = colors.dangerInk)
            }
            helper != null -> Text(helper, style = UrjaTheme.type.caption, color = colors.textMuted)
        }
    }
}
