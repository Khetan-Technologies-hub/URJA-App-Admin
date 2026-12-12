package com.khetantechnologies.urjaadmin.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.auth.SignInError
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * Signed in, but the account has no admin role (specification §4.2). No navigation is shown and
 * no admin operation is reachable. Showing the email makes a wrong-account sign-in obvious.
 */
@Composable
fun AccessDeniedScreen(
    session: UserSession,
    checking: Boolean,
    error: SignInError?,
    onCheckAgain: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    AuthCardLayout(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(UrjaTheme.sizes.icon))
            Text(
                LocalizationRegistry.t(Strings.access_denied_title),
                style = UrjaTheme.type.title,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(LocalizationRegistry.t(Strings.access_denied_body), style = UrjaTheme.type.body, color = colors.textSecondary)
        val account = session.email ?: session.displayName
        if (account != null) {
            Text(
                LocalizationRegistry.t(Strings.access_denied_signed_in_as, account),
                style = UrjaTheme.type.mono,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (error != null && !checking) {
            ErrorBanner(LocalizationRegistry.t(error.messageKey))
        }
        UrjaButton(
            text = LocalizationRegistry.t(Strings.access_denied_check_again),
            onClick = onCheckAgain,
            loading = checking,
            icon = Icons.Default.Refresh,
            modifier = Modifier.fillMaxWidth(),
        )
        UrjaButton(
            text = LocalizationRegistry.t(Strings.sign_out),
            onClick = onSignOut,
            enabled = !checking,
            variant = UrjaButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
