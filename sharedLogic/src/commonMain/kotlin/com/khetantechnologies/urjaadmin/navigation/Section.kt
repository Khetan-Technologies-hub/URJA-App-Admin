package com.khetantechnologies.urjaadmin.navigation

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminRole

/**
 * Top-level destinations of the admin app, in navigation order.
 *
 * The phone bottom bar fits six items at most; an owner sees all six since Schedule (#41).
 */
enum class Section(val titleKey: String) {
    MATCHES(Strings.section_matches),
    /** The owner's and a coordinator's fixtures: create, edit, publish and import (#41, replaces Content → Fixtures). */
    SCHEDULE(Strings.section_schedule),
    ANNOUNCEMENTS(Strings.section_announcements),
    LEADERBOARD(Strings.section_leaderboard),
    REDEMPTION(Strings.section_redemption),
    /** Catalogue and other reference content, plus roles and the audit log for owners (#12, #18). */
    CONTENT(Strings.section_content),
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
            Section.SCHEDULE,
            Section.ANNOUNCEMENTS,
            Section.LEADERBOARD,
            Section.REDEMPTION,
            Section.CONTENT,
        )
        AdminRole.COORDINATOR -> setOf(Section.MATCHES, Section.SCHEDULE, Section.CONTENT)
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

/** Pages inside the Content section, in the order they're listed. */
enum class ContentPage(val titleKey: String, val bodyKey: String) {
    SPORTS(Strings.catalog_sports, Strings.catalog_sports_body),
    /** Each sport's counters, score buttons and score text (#19). */
    SCORING(Strings.scoring_title, Strings.scoring_body),
    /** Which emails coordinate which sports (#40). Owner only. */
    COORDINATORS(Strings.coordinators_title, Strings.coordinators_body),
    /** Each sport's check-in point, radius and minimum stay (#13). */
    CHECK_IN_SITES(Strings.checkin_title, Strings.checkin_body),
    EVENTS(Strings.catalog_events, Strings.catalog_events_body),
    COLLEGES(Strings.catalog_colleges, Strings.catalog_colleges_body),
    TEAMS(Strings.catalog_teams, Strings.catalog_teams_body),
    VENUES(Strings.catalog_venues, Strings.catalog_venues_body),
    /** Fest settings and editorial content (#14), each fact-checked by a second person. */
    FEST_SETTINGS(Strings.content_fest_title, Strings.content_fest_body),
    ERA_CONTENT(Strings.content_era_title, Strings.content_era_body),
    HERITAGE(Strings.content_heritage_title, Strings.content_heritage_body),
    LEGENDS(Strings.content_legends_title, Strings.content_legends_body),
    PAST_EDITIONS(Strings.content_editions_title, Strings.content_editions_body),
    MILESTONES(Strings.content_milestones_title, Strings.content_milestones_body),
    CHAMPIONS(Strings.content_champions_title, Strings.content_champions_body),
    /** Every record still marked as sample; release is blocked until it is empty (§6.1 step 8, #14). */
    SAMPLE_CHECK(Strings.content_sample_title, Strings.content_sample_body),
    /** Owner only (§4.3): admin roles and the audit log (#18). */
    ROLES(Strings.section_roles, Strings.content_roles_body),
}

private val COORDINATOR_PAGES = listOf(ContentPage.EVENTS, ContentPage.TEAMS)

/**
 * Content pages a role may open. The catalogue is for owners and organisers (the `upsert*` and
 * `listCatalog` callables refuse everyone else); roles, the audit log and sports coordinators are
 * owner only. A coordinator edits events and teams (and schedules fixtures in the Schedule section) for their own sports (#40; the server
 * answers `SPORT_NOT_COORDINATED` for any other, and `listCatalog` accepts coordinators).
 */
fun visibleContentPages(role: AdminRole?): List<ContentPage> = when (role) {
    AdminRole.OWNER -> ContentPage.entries.toList()
    AdminRole.ORGANISER -> ContentPage.entries.filter { it != ContentPage.ROLES && it != ContentPage.COORDINATORS }
    AdminRole.COORDINATOR -> COORDINATOR_PAGES
    else -> emptyList()
}
