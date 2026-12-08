package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.model.AdminMatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The fixture list and how fresh it is.
 *
 * [lastUpdatedMillis] is when the server last confirmed [matches]; `null` until the first success.
 * [error] is the latest refresh failure, cleared by the next success.
 */
data class FixturesState(
    val matches: List<AdminMatch> = emptyList(),
    val lastUpdatedMillis: Long? = null,
    val refreshing: Boolean = false,
    val error: MatchLoadError? = null,
) {
    val hasLoaded: Boolean get() = lastUpdatedMillis != null

    /** First load still running: nothing to show yet. */
    val isInitialLoading: Boolean get() = !hasLoaded && refreshing

    /** The last refresh failed but an earlier list is still shown (specification §6.10). */
    val isStale: Boolean get() = hasLoaded && error != null
}

/**
 * Holds the fixture list for one signed-in session. A failed refresh never clears a list the
 * server already confirmed; it keeps it and marks it stale. A refresh started while another is
 * running is ignored.
 */
class FixturesStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: MatchRepository,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val inFlight = Mutex()
    private val _state = MutableStateFlow(FixturesState())

    val state: StateFlow<FixturesState> = _state.asStateFlow()

    /** Loads the list from the server, keeping the last confirmed list if it fails. */
    @Throws(CancellationException::class)
    suspend fun refresh() {
        if (!inFlight.tryLock()) return
        try {
            _state.update { it.copy(refreshing = true) }
            val loaded = try {
                repository.getMatches()
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(refreshing = false) }
                throw cancellation
            } catch (failure: MatchLoadException) {
                _state.update { it.copy(refreshing = false, error = failure.reason) }
                return
            } catch (unexpected: Exception) {
                _state.update { it.copy(refreshing = false, error = MatchLoadError.UNKNOWN) }
                return
            }
            _state.value = FixturesState(
                matches = loaded,
                lastUpdatedMillis = nowMillis(),
                refreshing = false,
                error = null,
            )
        } finally {
            inFlight.unlock()
        }
    }
}
