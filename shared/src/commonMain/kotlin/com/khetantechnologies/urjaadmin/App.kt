package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import com.khetantechnologies.urjaadmin.auth.AdminServices
import com.khetantechnologies.urjaadmin.ui.auth.AuthGate
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme

/**
 * Shared root for Android, iOS and Desktop. Each shell builds [AdminServices] with its platform
 * sign-in and secure store. [browserSignIn] is `true` on Desktop, where sign-in finishes in the
 * system browser.
 */
@Composable
fun App(services: AdminServices, browserSignIn: Boolean = false) {
    UrjaAdminTheme {
        AuthGate(services.auth, browserSignIn)
    }
}
