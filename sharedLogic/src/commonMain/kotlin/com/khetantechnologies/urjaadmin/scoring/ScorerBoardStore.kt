package com.khetantechnologies.urjaadmin.scoring

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.arrayOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.stringOrNull
import com.khetantechnologies.urjaadmin.data.unexpectedAnswer
import com.khetantechnologies.urjaadmin.matches.MatchUpdateError
import com.khetantechnologies.urjaadmin.matches.MatchUpdateException
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** A sport the caller may score, with its definition (`null` when not set up). */
data class SportScoring(val id: String, val name: String, val definition: ScoringDefinition?)

/** `getScoringDefinitions` (URJA-App#114): the caller's scorable sports with their scoring. */
fun interface ScoringDefinitionsRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun scoringDefinitions(): List<SportScoring>
}

class CallableScoringDefinitionsRepository(private val callables: FirebaseCallableClient?) : ScoringDefinitionsRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun scoringDefinitions(): List<SportScoring> {
        val answer = callables.callAdmin(NAME, JsonObject(emptyMap())) as? JsonObject
        val sports = answer?.arrayOrNull("sports") ?: throw unexpectedAnswer(NAME)
        return sports.map { element ->
            val obj = element as? JsonObject ?: throw unexpectedAnswer(NAME)
            val id = obj.stringOrNull("id") ?: throw unexpectedAnswer(NAME)
            SportScoring(id, obj.stringOrNull("name") ?: id, ScoringDefinition.fromJson(obj["scoring"]))
        }
    }

    private companion object {
        const val NAME = "getScoringDefinitions"
    }
}

/**
 * The definition for [match], by its `sportId` (`getAdminMatches`, URJA-App#97). `null` when the
 * fixture has no sport set or that sport isn't the caller's: never guessed from the sport's name,
 * as two sports can share one ("Athletics").
 */
fun scoringFor(match: AdminMatch, sports: List<SportScoring>): SportScoring? =
    match.sportId?.let { id -> sports.firstOrNull { it.id == id } }

/**
 * One score waiting to be sent: the board's text after one tap or undo. [attempted] is set once
 * it has been sent: a failed send may still have reached the server, so it can't be dropped.
 */
data class PendingScore(val seq: Int, val scoreA: String, val scoreB: String, val attempted: Boolean = false)

/** The last score the server confirmed, and when this device got the answer. */
data class ConfirmedScore(val scoreA: String, val scoreB: String, val atMillis: Long)

data class ScorerBoardState(
    /** The board as the scorer sees it: confirmed plus every pending tap. */
    val board: Scoreboard,
    val status: MatchStatus,
    val confirmed: ConfirmedScore?,
    /** Scores not yet confirmed, oldest first; the first is in flight while [sending]. */
    val pending: List<PendingScore> = emptyList(),
    val sending: Boolean = false,
    val starting: Boolean = false,
    /** The last send failed: [pending] waits for Retry, and [confirmed] is stale. */
    val error: MatchUpdateError? = null,
    val serverMessage: String? = null,
    /**
     * True when the live score couldn't be read with the sport's template, so counting would
     * start from 0 and overwrite it. Taps wait until the scorer confirms ([ScorerBoardStore.startFromZero]).
     */
    val needsZeroConfirm: Boolean = false,
) {
    val stale: Boolean get() = error != null
    val canTap: Boolean get() = status == MatchStatus.LIVE && !needsZeroConfirm && !starting
}

/** Why a tap did nothing. */
enum class TapBlock { NOT_LIVE, CONFIRM_ZERO, UNKNOWN_BUTTON }

/**
 * The scorer portal for one match (ticket #21).
 *
 * - A tap applies the shared [ScoringEngine] at once and queues the resulting scores. The queue is
 *   sent in order, one request at a time; taps made meanwhile wait and show as pending.
 * - Every request carries absolute scores, so a retry after a failure can't double-count. After
 *   a failure the queue stops, the last confirmed score is shown as stale, and [retry] resumes.
 * - Undo removes the newest tap. If that tap was never sent, it's simply dropped; once sent (even
 *   if the send failed, as it may have reached the server), a correcting update is queued.
 */
class ScorerBoardStore @OptIn(ExperimentalTime::class) constructor(
    private val match: AdminMatch,
    definition: ScoringDefinition,
    private val repository: MatchUpdateRepository,
    /** When [match] was read from the server; a live match's score shows as confirmed then. */
    loadedAtMillis: Long? = null,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    /** Called after each confirmed update, e.g. to refresh the fixture list. */
    private val onConfirmed: () -> Unit = {},
) {
    private val sendLock = Mutex()
    private var seq = 0
    private val _state: MutableStateFlow<ScorerBoardState>
    val state: StateFlow<ScorerBoardState>

    init {
        val a = ScoringEngine.parse(definition.scoreTemplate, match.scoreA)
        val b = ScoringEngine.parse(definition.scoreTemplate, match.scoreB)
        val readable = a != null && b != null
        val board = ScoringEngine.start(definition, a.orEmpty(), b.orEmpty())
        _state = MutableStateFlow(
            ScorerBoardState(
                board = board,
                status = match.status,
                // The live score the fixture list read from the server, so the scorer sees what fans
                // see before their first tap (§6.10).
                confirmed = if (match.status == MatchStatus.LIVE) {
                    ConfirmedScore(match.scoreA, match.scoreB, loadedAtMillis ?: nowMillis())
                } else {
                    null
                },
                // An upcoming match has no score to keep; a live one must be readable.
                needsZeroConfirm = match.status == MatchStatus.LIVE && !readable,
            ),
        )
        state = _state.asStateFlow()
    }

    /** The scorer accepted counting from 0 for a live score the template couldn't read. */
    fun startFromZero() {
        _state.update { it.copy(board = ScoringEngine.start(it.board.definition), needsZeroConfirm = false) }
    }

    /** Applies [buttonId] for [side] and queues the new scores; sends them if nothing is in flight. */
    @Throws(CancellationException::class)
    suspend fun tap(side: Side, buttonId: String): TapBlock? {
        val current = _state.value
        when {
            current.status != MatchStatus.LIVE -> return TapBlock.NOT_LIVE
            current.needsZeroConfirm -> return TapBlock.CONFIRM_ZERO
            current.board.definition.buttons.none { it.id == buttonId } -> return TapBlock.UNKNOWN_BUTTON
        }
        _state.update { state ->
            val board = ScoringEngine.press(state.board, side, buttonId)
            state.copy(board = board, pending = state.pending + PendingScore(++seq, board.scoreA, board.scoreB))
        }
        pump()
        return null
    }

    /** Removes the newest tap: drops it if unsent, otherwise queues a correcting update. */
    @Throws(CancellationException::class)
    suspend fun undo() {
        var queued = false
        _state.update { state ->
            if (!state.board.canUndo) return@update state
            val board = ScoringEngine.undo(state.board)
            val last = state.pending.lastOrNull()
            if (last != null && !last.attempted) {
                // The newest tap was never sent: forget it.
                state.copy(board = board, pending = state.pending.dropLast(1))
            } else {
                queued = true
                state.copy(board = board, pending = state.pending + PendingScore(++seq, board.scoreA, board.scoreB))
            }
        }
        if (queued) pump()
    }

    /** Sends the waiting scores again after a failure. */
    @Throws(CancellationException::class)
    suspend fun retry() {
        _state.update { it.copy(error = null, serverMessage = null) }
        pump()
    }

    /** `UPCOMING → LIVE` (#7's start, from the portal). */
    @Throws(CancellationException::class)
    suspend fun startMatch() {
        if (_state.value.status != MatchStatus.UPCOMING || !sendLock.tryLock()) return
        try {
            _state.update { it.copy(starting = true, error = null, serverMessage = null) }
            try {
                repository.startMatch(match.id)
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(starting = false) }
                throw cancellation
            } catch (failure: Exception) {
                fail(failure)
                _state.update { it.copy(starting = false) }
                return
            }
            _state.update {
                it.copy(
                    status = MatchStatus.LIVE,
                    starting = false,
                    board = ScoringEngine.start(it.board.definition),
                    confirmed = ConfirmedScore(match.scoreA, match.scoreB, nowMillis()),
                    needsZeroConfirm = false,
                )
            }
        } finally {
            sendLock.unlock()
        }
        onConfirmed()
    }

    /** Sends queued scores in order until the queue is empty or a send fails. */
    private suspend fun pump() {
        if (!sendLock.tryLock()) return
        try {
            while (true) {
                val next = _state.value.takeIf { it.error == null }?.pending?.firstOrNull() ?: break
                // From here the server may apply it, even if the answer never arrives.
                _state.update { state ->
                    state.copy(sending = true, pending = state.pending.map { if (it.seq == next.seq) it.copy(attempted = true) else it })
                }
                try {
                    repository.publishLiveScore(match.id, next.scoreA, next.scoreB)
                } catch (cancellation: CancellationException) {
                    _state.update { it.copy(sending = false) }
                    throw cancellation
                } catch (failure: Exception) {
                    fail(failure)
                    _state.update { it.copy(sending = false) }
                    break
                }
                _state.update { state ->
                    state.copy(
                        pending = state.pending.filterNot { it.seq == next.seq },
                        confirmed = ConfirmedScore(next.scoreA, next.scoreB, nowMillis()),
                        sending = false,
                    )
                }
                onConfirmed()
            }
        } finally {
            sendLock.unlock()
        }
        // A tap or undo that arrived just as the lock was released is sent too.
        if (_state.value.let { it.error == null && it.pending.isNotEmpty() && !it.sending }) pump()
    }

    private fun fail(failure: Exception) {
        val update = failure as? MatchUpdateException
        _state.update {
            it.copy(
                error = update?.reason ?: (failure as? AdminCallException)?.let { MatchUpdateError.UNKNOWN } ?: MatchUpdateError.UNKNOWN,
                serverMessage = update?.serverMessage,
            )
        }
    }
}

/** The definitions for one session, loaded once (#21). */
class ScoringDefinitionsStore(private val repository: ScoringDefinitionsRepository) {
    private val lock = Mutex()
    private val _state = MutableStateFlow<DefinitionsState>(DefinitionsState.Idle)
    val state: StateFlow<DefinitionsState> = _state.asStateFlow()

    @Throws(CancellationException::class)
    suspend fun load() {
        if (!lock.tryLock()) return
        try {
            if (_state.value is DefinitionsState.Loaded) return
            _state.value = DefinitionsState.Loading
            _state.value = try {
                DefinitionsState.Loaded(repository.scoringDefinitions())
            } catch (cancellation: CancellationException) {
                _state.value = DefinitionsState.Idle
                throw cancellation
            } catch (failure: Exception) {
                DefinitionsState.Failed((failure as? AdminCallException)?.reason ?: AdminCallError.UNKNOWN)
            }
        } finally {
            lock.unlock()
        }
    }
}

sealed interface DefinitionsState {
    data object Idle : DefinitionsState
    data object Loading : DefinitionsState
    data class Loaded(val sports: List<SportScoring>) : DefinitionsState
    data class Failed(val error: AdminCallError) : DefinitionsState
}
