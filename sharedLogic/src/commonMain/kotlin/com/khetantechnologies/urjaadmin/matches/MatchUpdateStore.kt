package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The match actions: start and score (#7), finalise (#8). */
enum class MatchAction { START, SCORE, FINALISE }

/**
 * An update the server confirmed. `publishMatchUpdate` answers only `{ matchId, status }`, so the
 * scores are the exact values the server accepted in its transaction, and [confirmedAtMillis] is
 * when this device received the confirmation.
 */
data class ConfirmedUpdate(
    val matchId: String,
    val action: MatchAction,
    val status: MatchStatus,
    val scoreA: String,
    val scoreB: String,
    val confirmedAtMillis: Long,
    /** Set by a confirmed [MatchAction.FINALISE]. */
    val officialWinner: String? = null,
    val officialBonusAnswers: Map<String, String> = emptyMap(),
)

/**
 * Match actions for one match. [sending] is set while a request is in flight; [error] is the
 * latest refusal and is cleared by the next confirmed update.
 */
data class MatchUpdateState(
    val sending: MatchAction? = null,
    val lastConfirmed: ConfirmedUpdate? = null,
    val error: MatchUpdateError? = null,
    val serverMessage: String? = null,
) {
    val isSending: Boolean get() = sending != null

    /** A failure after an earlier confirmed update: show that update, labelled stale (§6.10). */
    val isStale: Boolean get() = lastConfirmed != null && error != null
}

/** What happened to one request. */
sealed interface MatchUpdateOutcome {
    data class Confirmed(val update: ConfirmedUpdate) : MatchUpdateOutcome
    /** Refused by [validateStart]; nothing was sent. */
    data class StartBlocked(val reason: StartBlockReason) : MatchUpdateOutcome
    /** Refused by [validateScoreUpdate]; nothing was sent. */
    data class ScoreBlocked(val reasons: List<ScoreBlockReason>) : MatchUpdateOutcome
    /** Refused by [validateFinalResult]; nothing was sent. */
    data class FinalBlocked(val reasons: List<FinalBlockReason>) : MatchUpdateOutcome
    data class Failed(val error: MatchUpdateError, val serverMessage: String?) : MatchUpdateOutcome
    /** Another request for this match was still in flight; nothing was sent. */
    data object Ignored : MatchUpdateOutcome
}

/**
 * The shared start-match and live-score use case (specification §6.3, §6.10), reused by the
 * scorer portal (#21).
 *
 * - Validates with the same rules the screen shows ([validateStart], [validateScoreUpdate]).
 * - Sends at most one request at a time; a call made while one is in flight is ignored, so a
 *   double tap never sends two updates.
 * - Reports success only after the server confirms it, then calls [onConfirmed] (the app
 *   refreshes the fixture list there).
 */
class MatchUpdateStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: MatchUpdateRepository,
    private val onConfirmed: suspend () -> Unit = {},
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val inFlight = Mutex()
    private val _state = MutableStateFlow(MatchUpdateState())

    val state: StateFlow<MatchUpdateState> = _state.asStateFlow()

    /** Starts [match] (`UPCOMING → LIVE`). */
    @Throws(CancellationException::class)
    suspend fun startMatch(match: AdminMatch, role: AdminRole?): MatchUpdateOutcome {
        validateStart(match, role)?.let { return MatchUpdateOutcome.StartBlocked(it) }
        return send(MatchAction.START) {
            repository.startMatch(match.id)
            ConfirmedUpdate(match.id, MatchAction.START, MatchStatus.LIVE, match.scoreA, match.scoreB, nowMillis())
        }
    }

    /** Replaces both scores of the LIVE [match]. Scores are trimmed before they are checked and sent. */
    @Throws(CancellationException::class)
    suspend fun publishScore(match: AdminMatch, role: AdminRole?, scoreA: String, scoreB: String): MatchUpdateOutcome {
        val blocked = validateScoreUpdate(match, role, scoreA, scoreB)
        if (blocked.isNotEmpty()) return MatchUpdateOutcome.ScoreBlocked(blocked)
        val a = normaliseScore(scoreA)
        val b = normaliseScore(scoreB)
        return send(MatchAction.SCORE) {
            repository.publishLiveScore(match.id, a, b)
            ConfirmedUpdate(match.id, MatchAction.SCORE, MatchStatus.LIVE, a, b, nowMillis())
        }
    }

    /**
     * Publishes the final result of the LIVE [match] (`LIVE → COMPLETED`). It can't be changed
     * afterwards. Scores are trimmed; nothing is sent unless [validateFinalResult] passes.
     */
    @Throws(CancellationException::class)
    suspend fun finaliseMatch(match: AdminMatch, role: AdminRole?, draft: FinalResultDraft): MatchUpdateOutcome {
        val blocked = validateFinalResult(match, role, draft)
        if (blocked.isNotEmpty()) return MatchUpdateOutcome.FinalBlocked(blocked)
        val a = normaliseScore(draft.scoreA)
        val b = normaliseScore(draft.scoreB)
        val winner = draft.winner!!
        return send(MatchAction.FINALISE) {
            repository.publishFinalResult(match.id, a, b, winner, draft.answers)
            ConfirmedUpdate(match.id, MatchAction.FINALISE, MatchStatus.COMPLETED, a, b, nowMillis(), winner, draft.answers)
        }
    }

    /** Clears the last error, e.g. when the user edits the scores again. */
    fun dismissError() {
        _state.update { it.copy(error = null, serverMessage = null) }
    }

    private suspend fun send(action: MatchAction, request: suspend () -> ConfirmedUpdate): MatchUpdateOutcome {
        if (!inFlight.tryLock()) return MatchUpdateOutcome.Ignored
        val outcome = try {
            _state.update { it.copy(sending = action) }
            try {
                val confirmed = request()
                _state.value = MatchUpdateState(lastConfirmed = confirmed)
                MatchUpdateOutcome.Confirmed(confirmed)
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(sending = null) }
                throw cancellation
            } catch (failure: MatchUpdateException) {
                fail(failure.reason, failure.serverMessage)
            } catch (unexpected: Exception) {
                fail(MatchUpdateError.UNKNOWN, null)
            }
        } finally {
            inFlight.unlock()
        }
        // Outside the lock: the next update need not wait for the fixture list.
        if (outcome is MatchUpdateOutcome.Confirmed) refreshAfterConfirm()
        return outcome
    }

    private fun fail(error: MatchUpdateError, serverMessage: String?): MatchUpdateOutcome {
        _state.update { it.copy(sending = null, error = error, serverMessage = serverMessage) }
        return MatchUpdateOutcome.Failed(error, serverMessage)
    }

    /** The update is already confirmed; a failed refresh only leaves the fixture list stale. */
    private suspend fun refreshAfterConfirm() {
        try {
            onConfirmed()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (ignored: Exception) {
            // FixturesStore reports its own refresh failures.
        }
    }
}

/**
 * [match] as the server last confirmed it to this device: a confirmed start or score that the
 * fixture list has not caught up with yet is applied on top. A newer fixture list wins.
 */
fun withConfirmed(match: AdminMatch, confirmed: ConfirmedUpdate?, fixturesUpdatedMillis: Long?): AdminMatch {
    if (confirmed == null || confirmed.matchId != match.id) return match
    if (fixturesUpdatedMillis != null && fixturesUpdatedMillis > confirmed.confirmedAtMillis) return match
    if (match.status == MatchStatus.COMPLETED) return match
    val updated = match.copy(status = confirmed.status, scoreA = confirmed.scoreA, scoreB = confirmed.scoreB)
    if (confirmed.action != MatchAction.FINALISE) return updated
    return updated.copy(
        officialWinner = confirmed.officialWinner,
        officialBonusAnswers = confirmed.officialBonusAnswers,
        bonusQuestions = updated.bonusQuestions.map { it.copy(officialAnswer = confirmed.officialBonusAnswers[it.id]) },
    )
}
