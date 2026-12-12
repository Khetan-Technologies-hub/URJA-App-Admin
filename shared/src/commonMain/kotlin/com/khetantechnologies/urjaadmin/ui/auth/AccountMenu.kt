package com.khetantechnologies.urjaadmin.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.shell.roleLabel
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * Top-bar account control: an initial avatar that opens the signed-in name, email and role, and
 * Sign out behind a confirmation.
 */
@Composable
fun AccountMenu(session: UserSession, stale: Boolean, onSignOut: () -> Unit) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    var open by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val name = session.displayName ?: session.email ?: session.userId
    val menuLabel = LocalizationRegistry.t(Strings.account_menu)

    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = "$menuLabel: $name" },
        ) {
            Box(
                Modifier
                    .size(UrjaTheme.sizes.icon + spacing.sm)
                    .background(colors.primaryContainer, CircleShape)
                    .border(UrjaTheme.sizes.border, colors.accentGold, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name.firstOrNull()?.uppercase() ?: "?",
                    style = UrjaTheme.type.label,
                    color = colors.primaryInk,
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.surface) {
            Column(
                Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm).widthIn(max = UrjaTheme.sizes.dialogMaxWidth),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                session.displayName?.let {
                    Text(it, style = UrjaTheme.type.subtitle, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                session.email?.let {
                    Text(it, style = UrjaTheme.type.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    LocalizationRegistry.t(Strings.account_role, roleLabel(session.role)),
                    style = UrjaTheme.type.label,
                    color = colors.primary,
                )
                if (stale) {
                    Text(LocalizationRegistry.t(Strings.account_role_stale), style = UrjaTheme.type.caption, color = colors.warningInk)
                }
            }
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = colors.divider)
            DropdownMenuItem(
                text = { Text(LocalizationRegistry.t(Strings.sign_out), style = UrjaTheme.type.body, color = colors.textPrimary) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = colors.textSecondary) },
                onClick = {
                    open = false
                    confirmSignOut = true
                },
                modifier = Modifier.padding(vertical = spacing.xxs),
            )
        }
    }

    if (confirmSignOut) {
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.sign_out_confirm_title),
            body = LocalizationRegistry.t(Strings.sign_out_confirm_body),
            confirmLabel = LocalizationRegistry.t(Strings.sign_out),
            onConfirm = {
                confirmSignOut = false
                onSignOut()
            },
            onDismiss = { confirmSignOut = false },
            destructive = false,
        )
    }
}
