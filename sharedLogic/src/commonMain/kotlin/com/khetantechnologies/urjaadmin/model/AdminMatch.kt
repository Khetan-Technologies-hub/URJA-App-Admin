package com.khetantechnologies.urjaadmin.model

/**
 * A fixture as the admin app sees it, mapped from `getMatches` (specification §5.9).
 *
 * Every field has a default so a missing or mistyped field never stops the list from showing.
 * Fields that only `getAdminMatches` will return (URJA-App#97) are nullable and `null` until then.
 */
data class AdminMatch(
    val id: String = "",
    val sport: String = "",
    val stage: String = "",
    val dayNumber: Int = 0,
    /** Server label, format `Day N · DD Mon`. */
    val dayLabel: String = "",
    /** Server label, format `hh:mm AM/PM IST`. */
    val startTimeLabel: String = "",
    val countdownLabel: String = "",
    val clockOrDetail: String = "",
    val venueId: String = "",
    val venueName: String = "",
    val teamA: String = "",
    val teamAShort: String = "",
    val teamB: String = "",
    val teamBShort: String = "",
    val scoreA: String = "",
    val scoreB: String = "",
    val status: MatchStatus = MatchStatus.UPCOMING,
    val isStreamed: Boolean = false,
    val streamChannel: String = "",
    val streamViewers: Int = 0,
    val bonusQuestions: List<AdminBonusQuestion> = emptyList(),
    val lockedAtLabel: String? = null,
    /** Hidden by the server until the match is `COMPLETED`. */
    val officialWinner: String? = null,
    val officialBonusAnswers: Map<String, String> = emptyMap(),
    /** Kickoff in epoch milliseconds, when the server returns it; otherwise use [startTimeLabel]. */
    val kickoffAtMillis: Long? = null,
    /**
     * The sport's stable ID (URJA-App#85). Scorers are assigned per sport (#20); `null` while the
     * fixture has no sport set.
     */
    val sportId: String? = null,
    /** `false` for a draft fixture, which the Users app doesn't show (`getAdminMatches`). */
    val published: Boolean = true,
    /** Catalogue links (`getAdminMatches`); `null` for fixtures made before #97. */
    val eventId: String? = null,
    val teamAId: String? = null,
    val teamBId: String? = null,
    val durationMinutes: Int? = null,
    val isSample: Boolean = false,
)

/** A prediction bonus question on a match (specification §5.11). */
data class AdminBonusQuestion(
    val id: String = "",
    val kind: String = "",
    val prompt: String = "",
    val pointsReward: Int = 0,
    val options: List<String> = emptyList(),
    /** Hidden by the server until the match is `COMPLETED`. */
    val officialAnswer: String? = null,
)
