package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import com.khetantechnologies.urjaadmin.auth.AdminServices
import com.khetantechnologies.urjaadmin.ui.auth.AuthGate
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme

/**
 * Shared root for Android, iOS and Desktop. Each shell builds [AdminServices] with its platform
 * sign-in and secure store. [desktop] is `true` for the Desktop app: sign-in finishes in the system
 * browser, and navigation follows window width instead of device orientation.
 */
@Composable
fun App(services: AdminServices, desktop: Boolean = false) {
    UrjaAdminTheme {
        AuthGate(services.auth, desktop, services.matches, services.matchUpdates)
    }
}
