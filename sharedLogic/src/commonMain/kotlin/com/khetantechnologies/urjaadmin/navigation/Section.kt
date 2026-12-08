package com.khetantechnologies.urjaadmin.navigation

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminRole

/**
 * Top-level destinations of the admin app, in navigation order.
 *
 * Keep this list at five or fewer so the phone bottom bar stays usable.
 */
enum class Section(val titleKey: String) {
    MATCHES(Strings.section_matches),
    ANNOUNCEMENTS(Strings.section_announcements),
    LEADERBOARD(Strings.section_leaderboard),
    REDEMPTION(Strings.section_redemption),
    ROLES(Strings.section_roles),
}

/**
 * Sections a role may see (specification §4.2). `null` means the account has no admin role and
 * sees the access-denied state instead of any section.
 */
fun visibleSections(role: AdminRole?): List<Section> {
    val allowed: Set<Section> = when (role) {
        AdminRole.OWNER -> Section.entries.toSet()
        AdminRole.ORGANISER -> setOf(
            Section.MATCHES,
            Section.ANNOUNCEMENTS,
            Section.LEADERBOARD,
            Section.REDEMPTION,
        )
        AdminRole.SCORER -> setOf(Section.MATCHES)
        AdminRole.DESK -> setOf(Section.REDEMPTION)
        AdminRole.VIEWER -> setOf(Section.MATCHES, Section.LEADERBOARD)
        null -> emptySet()
    }
    return Section.entries.filter { it in allowed }
}

/** Whether [role] may open [section]. The callable Functions still enforce every action. */
fun canAccess(role: AdminRole?, section: Section): Boolean = section in visibleSections(role)

/** Whether [role] may use the app at all; `false` means the access-denied screen. */
fun hasAdminAccess(role: AdminRole?): Boolean = visibleSections(role).isNotEmpty()
