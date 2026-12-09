package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.khetantechnologies.urjaadmin.ui.matches.LocalAdminPlatform
import com.khetantechnologies.urjaadmin.ui.matches.LocalMatchAnnouncements
import com.khetantechnologies.urjaadmin.auth.AdminServices
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.ui.auth.AuthGate
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme

/**
 * Shared root for Android, iOS and Desktop. Each shell builds [AdminServices] with its platform
 * sign-in and secure store. [desktop] is `true` for the Desktop app: sign-in finishes in the system
 * browser, and navigation follows window width instead of device orientation. [platform] is
 * recorded in the audit log with every admin write; it defaults to Desktop when [desktop] is set
 * and to Android otherwise, so the iOS entry point passes [AdminPlatform.IOS].
 */
@Composable
fun App(
    services: AdminServices,
    desktop: Boolean = false,
    platform: AdminPlatform = if (desktop) AdminPlatform.DESKTOP else AdminPlatform.ANDROID,
    /** "Use my current location" for venues; Android and iOS pass one, Desktop none (#12). */
    location: CurrentLocationSource? = null,
) {
    UrjaAdminTheme {
        AuthGate(
            auth = services.auth,
            desktop = desktop,
            matches = services.matches,
            matchUpdates = services.matchUpdates,
            roles = services.roles,
            catalog = services.catalog,
            scorers = services.scorers,
            checkInSites = services.checkInSites,
            fixtureWrites = services.fixtureWrites,
            scoringDefinitions = services.scoringDefinitions,
            platform = platform,
            location = location,
        )
    }
}
