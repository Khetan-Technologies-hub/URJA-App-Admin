package com.khetantechnologies.urjaadmin.ui.components

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * Asks before a consequential action. While [confirming] (request in flight) both buttons are
 * disabled and the dialog cannot be dismissed, so the action cannot be sent twice; the caller
 * closes the dialog only once the server has confirmed or refused.
 */
@Composable
fun ConfirmationDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    confirming: Boolean = false,
) {
    val colors = UrjaTheme.colors
    AlertDialog(
        onDismissRequest = { if (!confirming) onDismiss() },
        modifier = Modifier.widthIn(max = UrjaTheme.sizes.dialogMaxWidth),
        shape = UrjaTheme.shapes.lg,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(title, style = UrjaTheme.type.title) },
        text = { Text(body, style = UrjaTheme.type.body) },
        confirmButton = {
            UrjaButton(
                text = confirmLabel,
                onClick = onConfirm,
                variant = if (destructive) UrjaButtonVariant.DANGER else UrjaButtonVariant.PRIMARY,
                loading = confirming,
            )
        },
        dismissButton = {
            UrjaButton(
                text = LocalizationRegistry.t(Strings.action_cancel),
                onClick = onDismiss,
                variant = UrjaButtonVariant.TEXT,
                enabled = !confirming,
            )
        },
    )
}
