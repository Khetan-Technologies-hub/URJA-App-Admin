package com.khetantechnologies.urjaadmin.fixtures

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.FixtureDay
import com.khetantechnologies.urjaadmin.matches.FixtureQuery
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.matches.fixtureSports
import com.khetantechnologies.urjaadmin.matches.groupFixtures
import com.khetantechnologies.urjaadmin.matches.kickoffTimeLabel
import com.khetantechnologies.urjaadmin.matches.visibleTo
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession

/**
 * What the Schedule section shows [session] (#41): their fixtures (drafts included) grouped by day,
 * and the events, teams and venues the form may pick from. A coordinator sees only their sports;
 * the owner sees everything. The server still refuses anything else.
 */
data class ScheduleView(
    val days: List<FixtureDay>,
    val catalog: CatalogState,
    /** Sports with a fixture, for the owner's filter chips. */
    val sports: List<String>,
    /** Sports the session coordinates, by name; empty for every other role. */
    val coordinatedSports: List<String>,
    /** A coordinator with no sport assigned yet: nothing to schedule. */
    val noSportsAssigned: Boolean = false,
) {
    /** `Cricket · you coordinate this sport`; `null` when the session coordinates nothing. */
    val coordinatedLine: String?
        get() = coordinatedSports.takeIf { it.isNotEmpty() }?.let {
            LocalizationRegistry.t(if (it.size == 1) Strings.schedule_coordinates_one else Strings.schedule_coordinates_many, it.joinToString(", "))
        }
}

fun scheduleView(session: UserSession, matches: List<AdminMatch>, catalog: CatalogState, sport: String? = null): ScheduleView {
    val mine = visibleTo(matches, session)
    val narrowed = catalog.visibleTo(session)
    val sports = fixtureSports(mine)
    return ScheduleView(
        days = groupFixtures(mine, FixtureQuery(sport = sport?.takeIf { it in sports })),
        catalog = narrowed,
        sports = sports,
        coordinatedSports = if (session.role == AdminRole.COORDINATOR) narrowed.of(CatalogKind.SPORTS).map { it.name } else emptyList(),
        noSportsAssigned = session.role == AdminRole.COORDINATOR && session.assignedSportIds.isEmpty(),
    )
}

/** `Day 2 · Wed 11 Dec` from the day's first kick-off; the server's day label when no kick-off is known. */
fun FixtureDay.heading(): String {
    val kickoff = matches.firstNotNullOfOrNull { it.kickoffAtMillis } ?: return label
    return if (dayNumber < 1) label else LocalizationRegistry.t(Strings.schedule_day_heading, dayNumber, IstTime.formatWeekdayDate(kickoff))
}

/** Kick-off for a list row, in IST without the zone suffix (`04:30 PM`); the server's label when no kick-off is known. */
fun scheduleTimeLabel(match: AdminMatch): String = kickoffTimeLabel(match).removeSuffix(" IST")

/** `TIET vs PEC` for a list row. */
fun scheduleCardTitle(match: AdminMatch): String = "${match.teamA} ${LocalizationRegistry.t(Strings.fixtures_versus)} ${match.teamB}"

/** `Semi-final 1 · Main Ground · draft` for a list row; blank parts are left out. */
fun scheduleCardSubtitle(match: AdminMatch): String =
    (listOf(match.stage, match.venueName) + if (match.published) emptyList() else listOf(LocalizationRegistry.t(Strings.schedule_draft_suffix)))
        .filter { it.isNotBlank() }.joinToString(LocalizationRegistry.t(Strings.list_separator))

/** The loaded fixture [id], looked up among every loaded fixture (not a filtered list); `null` until it's loaded or if it's gone. */
fun findScheduleMatch(matches: List<AdminMatch>, id: String): AdminMatch? = matches.firstOrNull { it.id == id }
