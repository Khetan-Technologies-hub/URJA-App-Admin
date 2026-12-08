package com.khetantechnologies.urjaadmin.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.auth.SignInError
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.shell.EraStripe
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

/**
 * The only way into the app: one "Continue with Google" action, no password field.
 *
 * @param signingIn the Google prompt or token exchange is in flight; the button shows a spinner.
 * @param browserFlow Desktop: sign-in finishes in the system browser, so explain that and offer Cancel.
 */
@Composable
fun SignInScreen(
    signingIn: Boolean,
    error: SignInError?,
    browserFlow: Boolean,
    onSignIn: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthCardLayout(modifier) {
        Text(
            LocalizationRegistry.t(Strings.app_name),
            style = UrjaTheme.type.headline,
            color = UrjaTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            LocalizationRegistry.t(Strings.sign_in_body),
            style = UrjaTheme.type.body,
            color = UrjaTheme.colors.textSecondary,
        )
        if (error != null && !signingIn) {
            if (error.isQuiet) {
                Text(
                    LocalizationRegistry.t(error.messageKey),
                    style = UrjaTheme.type.bodySmall,
                    color = UrjaTheme.colors.textMuted,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else {
                ErrorBanner(LocalizationRegistry.t(error.messageKey))
            }
        }
        UrjaButton(
            text = LocalizationRegistry.t(Strings.sign_in_google),
            onClick = onSignIn,
            loading = signingIn,
            icon = Icons.Default.AccountCircle,
            modifier = Modifier.fillMaxWidth(),
        )
        if (browserFlow) {
            Text(
                LocalizationRegistry.t(if (signingIn) Strings.sign_in_waiting_browser else Strings.sign_in_browser_hint),
                style = UrjaTheme.type.caption,
                color = UrjaTheme.colors.textMuted,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (signingIn) {
                UrjaButton(
                    text = LocalizationRegistry.t(Strings.action_cancel),
                    onClick = onCancel,
                    variant = UrjaButtonVariant.TEXT,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

/** Centred card on the page background with the era stripe on top; scrolls at large text sizes. */
@Composable
internal fun AuthCardLayout(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val spacing = UrjaTheme.spacing
    Box(
        modifier
            .fillMaxSize()
            .background(UrjaTheme.colors.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        UrjaCard(Modifier.widthIn(max = UrjaTheme.sizes.authCardMaxWidth).fillMaxWidth()) {
            EraStripe(Modifier.fillMaxWidth())
            Column(
                modifier = Modifier.padding(top = spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.lg),
                content = content,
            )
        }
    }
}
