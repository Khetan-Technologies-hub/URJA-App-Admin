package com.khetantechnologies.urjaadmin.model

import com.khetantechnologies.urjaadmin.i18n.Strings

/**
 * Admin roles from the specification §4.2, carried in the Firebase `role` custom claim.
 *
 * The app only uses a role to decide which sections to show. The callable Functions are the
 * real authorization boundary: hiding a section is not access control.
 */
enum class AdminRole(val claimValue: String, val labelKey: String) {
    OWNER("owner", Strings.role_owner),
    ORGANISER("organiser", Strings.role_organiser),
    COORDINATOR("coordinator", Strings.role_coordinator),
    SCORER("scorer", Strings.role_scorer),
    DESK("desk", Strings.role_desk),
    VIEWER("viewer", Strings.role_viewer),
    ;

    companion object {
        /** Maps a `role` claim to a role; unknown or missing claims mean no admin role. */
        fun fromClaim(claim: String?): AdminRole? = entries.firstOrNull { it.claimValue == claim }
    }
}
