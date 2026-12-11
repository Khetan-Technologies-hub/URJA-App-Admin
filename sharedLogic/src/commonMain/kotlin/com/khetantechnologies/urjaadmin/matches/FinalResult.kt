package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus

/**
 * A final result being entered (ticket #8, specification §5.9, §6.4). Nothing is preselected:
 * [winner] is `null` and [answers] is empty until the organiser chooses.
 */
data class FinalResultDraft(
    val scoreA: String = "",
    val scoreB: String = "",
    /** `teamA` or `teamB` of the match, by full name, as the server stores `officialWinner`. */
    val winner: String? = null,
    /** Bonus question id → chosen option. */
    val answers: Map<String, String> = emptyMap(),
)

/**
 * Why a final result can't be sent. [validateFinalResult] mirrors the server's
 * `validateFinalResult` in URJA-App `functions/src/matches.ts`: the winner is one of the match
 * teams and every bonus question has exactly one answer from its options. Scores follow the live
 * score rules.
 */
enum class FinalBlockReason(val messageKey: String) {
    NOT_ALLOWED(Strings.match_block_not_allowed),
    /** Only a LIVE match can be completed; the server allows only `LIVE → COMPLETED`. */
    MATCH_NOT_LIVE(Strings.final_block_not_live),
    SCORE_A_EMPTY(Strings.match_score_error_empty),
    SCORE_A_TOO_LONG(Strings.match_score_error_too_long),
    SCORE_B_EMPTY(Strings.match_score_error_empty),
    SCORE_B_TOO_LONG(Strings.match_score_error_too_long),
    WINNER_MISSING(Strings.final_block_winner_missing),
    /** The chosen winner isn't one of the match's teams (e.g. the fixture changed). */
    WINNER_INVALID(Strings.final_block_winner_invalid),
    ANSWER_MISSING(Strings.final_block_answer_missing),
    /** An answer isn't one of its question's options, or names an unknown question. */
    ANSWER_INVALID(Strings.final_block_answer_invalid),
}

/** Every reason [draft] can't be sent as the final result of [match]; empty when it can. */
fun validateFinalResult(match: AdminMatch, role: AdminRole?, draft: FinalResultDraft): List<FinalBlockReason> =
    buildList {
        if (!role.canUpdateMatches()) add(FinalBlockReason.NOT_ALLOWED)
        if (match.status != MatchStatus.LIVE) add(FinalBlockReason.MATCH_NOT_LIVE)
        when (scoreFieldBlock(draft.scoreA, teamA = true)) {
            ScoreBlockReason.SCORE_A_EMPTY -> add(FinalBlockReason.SCORE_A_EMPTY)
            ScoreBlockReason.SCORE_A_TOO_LONG -> add(FinalBlockReason.SCORE_A_TOO_LONG)
            else -> Unit
        }
        when (scoreFieldBlock(draft.scoreB, teamA = false)) {
            ScoreBlockReason.SCORE_B_EMPTY -> add(FinalBlockReason.SCORE_B_EMPTY)
            ScoreBlockReason.SCORE_B_TOO_LONG -> add(FinalBlockReason.SCORE_B_TOO_LONG)
            else -> Unit
        }
        when (draft.winner) {
            null -> add(FinalBlockReason.WINNER_MISSING)
            match.teamA, match.teamB -> Unit
            else -> add(FinalBlockReason.WINNER_INVALID)
        }
        val questions = match.bonusQuestions.associateBy { it.id }
        val invalid = draft.answers.any { (id, answer) -> questions[id]?.options?.contains(answer) != true }
        if (invalid) add(FinalBlockReason.ANSWER_INVALID)
        if (questions.keys.any { it !in draft.answers }) add(FinalBlockReason.ANSWER_MISSING)
    }

/** The questions of [match] that still need an answer in [draft], in the match's order. */
fun unansweredQuestions(match: AdminMatch, draft: FinalResultDraft): List<String> =
    match.bonusQuestions.filter { it.id !in draft.answers }.map { it.id }

/** Marks "no winner chosen" in [toSaved]; team names never contain it. */
private const val NO_WINNER = "\u0000"

/**
 * The draft as plain text (scores, winner, then question id and answer pairs), so the form keeps
 * every choice through rotation and process death. [finalDraftFromSaved] reads it back.
 */
fun FinalResultDraft.toSaved(): ArrayList<String> =
    arrayListOf(scoreA, scoreB, winner ?: NO_WINNER).apply { answers.forEach { (id, answer) -> add(id); add(answer) } }

/** Reads [toSaved]'s text; `null` when it isn't a saved draft. */
fun finalDraftFromSaved(saved: List<String>): FinalResultDraft? {
    if (saved.size < 3 || (saved.size - 3) % 2 != 0) return null
    val answers = saved.drop(3).chunked(2).associate { (id, answer) -> id to answer }
    return FinalResultDraft(saved[0], saved[1], saved[2].takeIf { it != NO_WINNER }, answers)
}

/** A new draft for [match], with the current live scores filled in and nothing chosen. */
fun finalDraftFor(match: AdminMatch): FinalResultDraft =
    FinalResultDraft(scoreA = match.scoreA, scoreB = match.scoreB)
