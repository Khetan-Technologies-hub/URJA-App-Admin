package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus

/** Longest score `publishMatchUpdate` accepts (specification §5.9). */
const val SCORE_MAX_LENGTH = 32

/**
 * Why a score update cannot be sent. The screen and [MatchUpdateStore] use the same rule
 * ([validateScoreUpdate]), so a score the screen allows is never refused by the use case.
 */
enum class ScoreBlockReason(val messageKey: String) {
    SCORE_A_EMPTY(Strings.match_score_error_empty),
    SCORE_A_TOO_LONG(Strings.match_score_error_too_long),
    SCORE_B_EMPTY(Strings.match_score_error_empty),
    SCORE_B_TOO_LONG(Strings.match_score_error_too_long),
    /** Scores can only change while the match is LIVE. */
    MATCH_NOT_LIVE(Strings.match_block_not_live),
    /** The signed-in role cannot change matches. */
    NOT_ALLOWED(Strings.match_block_not_allowed),
}

/** Why a match cannot be started. */
enum class StartBlockReason(val messageKey: String) {
    /** Only an UPCOMING match can start; the server allows only `UPCOMING → LIVE`. */
    MATCH_NOT_UPCOMING(Strings.match_block_not_upcoming),
    NOT_ALLOWED(Strings.match_block_not_allowed),
}

/**
 * Roles shown the match actions. The server still decides: today `publishMatchUpdate` checks
 * only the `organizer` claim (specification §4.1).
 */
fun AdminRole?.canUpdateMatches(): Boolean =
    this == AdminRole.OWNER || this == AdminRole.ORGANISER || this == AdminRole.COORDINATOR || this == AdminRole.SCORER

/** The score as it is sent: surrounding spaces removed. */
fun normaliseScore(raw: String): String = raw.trim()

/** The reason one score field is refused, or `null` when it is valid. */
fun scoreFieldBlock(raw: String, teamA: Boolean): ScoreBlockReason? {
    val score = normaliseScore(raw)
    return when {
        score.isEmpty() -> if (teamA) ScoreBlockReason.SCORE_A_EMPTY else ScoreBlockReason.SCORE_B_EMPTY
        score.length > SCORE_MAX_LENGTH ->
            if (teamA) ScoreBlockReason.SCORE_A_TOO_LONG else ScoreBlockReason.SCORE_B_TOO_LONG
        else -> null
    }
}

/** Every reason this score update cannot be sent; empty when it can. */
fun validateScoreUpdate(match: AdminMatch, role: AdminRole?, scoreA: String, scoreB: String): List<ScoreBlockReason> =
    buildList {
        if (!role.canUpdateMatches()) add(ScoreBlockReason.NOT_ALLOWED)
        if (match.status != MatchStatus.LIVE) add(ScoreBlockReason.MATCH_NOT_LIVE)
        scoreFieldBlock(scoreA, teamA = true)?.let(::add)
        scoreFieldBlock(scoreB, teamA = false)?.let(::add)
    }

/** Why this match cannot be started, or `null` when it can. */
fun validateStart(match: AdminMatch, role: AdminRole?): StartBlockReason? = when {
    !role.canUpdateMatches() -> StartBlockReason.NOT_ALLOWED
    match.status != MatchStatus.UPCOMING -> StartBlockReason.MATCH_NOT_UPCOMING
    else -> null
}
