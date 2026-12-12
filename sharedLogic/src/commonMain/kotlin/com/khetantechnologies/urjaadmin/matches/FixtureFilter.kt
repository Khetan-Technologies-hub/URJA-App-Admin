package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession

/** What the user typed in search and which sport chip is selected (`null` = all sports). */
data class FixtureQuery(
    val search: String = "",
    val sport: String? = null,
)

/** One day of fixtures, in display order. */
data class FixtureDay(
    val dayNumber: Int,
    val label: String,
    val matches: List<AdminMatch>,
)

/**
 * Matches [session] may see (#20). A scorer or coordinator sees only matches of their assigned sports
 * ([sportsScorableBy]). A match with no `sportId` is hidden from scorers, as the server refuses
 * their updates to it (`NO_SPORT`). Every other role sees all: viewers read fixtures without
 * scoring them, so "may see" isn't "may score". The server still checks every update.
 */
fun visibleTo(matches: List<AdminMatch>, session: UserSession): List<AdminMatch> {
    if (session.role != AdminRole.SCORER && session.role != AdminRole.COORDINATOR) return matches
    val sports = sportsScorableBy(session).orEmpty()
    return matches.filter { match -> match.sportId != null && match.sportId in sports }
}

/**
 * The catalogue as [session] may see it (#40). `listCatalog` returns every sport to a coordinator,
 * so the app narrows sports, events and teams (by their event's sport) to the assigned sports;
 * venues and colleges stay. Every other role sees it unchanged. The server still checks writes.
 */
fun CatalogState.visibleTo(session: UserSession): CatalogState {
    if (session.role != AdminRole.COORDINATOR) return this
    val sports = session.assignedSportIds.toSet()
    val events = of(CatalogKind.EVENTS).filter { it.text("sportId") in sports }
    val eventIds = events.map { it.id }.toSet()
    return copy(
        records = records + mapOf(
            CatalogKind.SPORTS to of(CatalogKind.SPORTS).filter { it.id in sports },
            CatalogKind.EVENTS to events,
            CatalogKind.TEAMS to of(CatalogKind.TEAMS).filter { it.text("eventId") in eventIds },
        ),
    )
}

/** Whether [session] may edit the [kind] record [recordId] (#43): a coordinator only events and teams of their sports.
 * It only narrows coordinators: every other role gets true, and the server is the real guard. */
fun CatalogState.mayEdit(session: UserSession, kind: CatalogKind, recordId: String): Boolean {
    if (session.role != AdminRole.COORDINATOR) return true
    if (kind != CatalogKind.EVENTS && kind != CatalogKind.TEAMS) return false
    return visibleTo(session).of(kind).any { it.id == recordId }
}

/**
 * Sports [session] may score: `null` means every sport (owner, organiser); a scorer gets their
 * assigned sports; other roles score none. The server's `publishMatchUpdate` is the real check.
 */
fun sportsScorableBy(session: UserSession): Set<String>? = when (session.role) {
    AdminRole.OWNER, AdminRole.ORGANISER -> null
    AdminRole.SCORER, AdminRole.COORDINATOR -> session.assignedSportIds.toSet()
    else -> emptySet()
}

/** Distinct sports for the filter chips, alphabetically. */
fun fixtureSports(matches: List<AdminMatch>): List<String> =
    matches.map { it.sport.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }

/** Whether [match] passes [query]: search is case-insensitive over team names and sport. */
fun matchesQuery(match: AdminMatch, query: FixtureQuery): Boolean {
    if (query.sport != null && !match.sport.trim().equals(query.sport.trim(), ignoreCase = true)) return false
    val needle = query.search.trim()
    if (needle.isEmpty()) return true
    return listOf(match.teamA, match.teamB, match.teamAShort, match.teamBShort, match.sport)
        .any { it.contains(needle, ignoreCase = true) }
}

/**
 * Filters [matches] by [query] and groups them by day (ascending; unscheduled days last).
 * Within a day: LIVE first, then UPCOMING, then COMPLETED, each by kickoff time, then ID.
 */
fun groupFixtures(matches: List<AdminMatch>, query: FixtureQuery = FixtureQuery()): List<FixtureDay> =
    matches
        .filter { matchesQuery(it, query) }
        .groupBy { it.dayNumber.coerceAtLeast(0) }
        .entries
        .sortedWith(compareBy({ it.key < 1 }, { it.key }))
        .map { (day, dayMatches) ->
            FixtureDay(
                dayNumber = day,
                label = dayLabelFor(day, dayMatches),
                matches = dayMatches.sortedWith(fixtureOrder),
            )
        }

/** Display order within a day. */
val fixtureOrder: Comparator<AdminMatch> = compareBy<AdminMatch>(
    { statusRank(it.status) },
    { kickoffMinutes(it) ?: Int.MAX_VALUE },
    { it.id },
)

/** Kickoff time to show, always in IST: from `kickoffAt` when present, else the server label. */
fun kickoffTimeLabel(match: AdminMatch): String =
    match.kickoffAtMillis?.let(IstTime::formatTime) ?: match.startTimeLabel

private fun statusRank(status: MatchStatus): Int = when (status) {
    MatchStatus.LIVE -> 0
    MatchStatus.UPCOMING -> 1
    MatchStatus.COMPLETED -> 2
}

private fun kickoffMinutes(match: AdminMatch): Int? =
    match.kickoffAtMillis?.let(IstTime::minutesOfDay) ?: IstTime.minutesOfLabel(match.startTimeLabel)

private fun dayLabelFor(day: Int, matches: List<AdminMatch>): String {
    if (day < 1) return LocalizationRegistry.t(Strings.fixtures_day_unscheduled)
    return matches.firstNotNullOfOrNull { it.dayLabel.trim().takeIf(String::isNotEmpty) }
        ?: LocalizationRegistry.t(Strings.fixtures_day_number, day)
}
