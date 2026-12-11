package com.khetantechnologies.urjaadmin.leaderboard

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.unexpectedAnswer
import com.khetantechnologies.urjaadmin.i18n.Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Leaderboards (ticket #10, specification §5.19): the server's precomputed boards from
 * `getLeaderboards` (URJA-App#101). Ranked by **leaderboard points** (prediction points); the
 * spendable wallet balance is never read, shown or used for ranking.
 */
data class IndividualRow(
    /** The server's rank. Athletes with equal points share a rank (1, 1, 3). */
    val rank: Int,
    val displayName: String,
    /** The college's name, or empty when the server sent none (a college id is never shown). */
    val college: String,
    val leaderboardPoints: Int,
)

data class CollegeRow(val rank: Int, val college: String, val leaderboardPoints: Int, val members: Int)

data class Leaderboards(
    val individual: List<IndividualRow>,
    val colleges: List<CollegeRow>,
    /** When the server last rebuilt the boards, if it said. */
    val updatedAtMillis: Long?,
) {
    /**
     * Everyone at the top rank: one athlete, or several tied on the same points. Empty before
     * any prediction has been graded.
     */
    val leaders: List<IndividualRow>
        get() {
            val top = individual.firstOrNull()?.rank ?: return emptyList()
            return individual.filter { it.rank == top }
        }
}

/** The message for a failed `getLeaderboards`, worded for a load. */
fun leaderboardErrorKey(error: AdminCallException): String =
    if ((error.cause as? FirebaseCallableException)?.status == "HTTP_404") {
        // The callable isn't deployed on this server (URJA-App#101).
        Strings.leaderboard_error_not_available
    } else {
        error.reason.loadMessageKey
    }

interface LeaderboardRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun getLeaderboards(): Leaderboards
}

private fun JsonObject.int(key: String): Int? = (get(key) as? JsonPrimitive)?.intOrNull
private fun JsonObject.text(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }

/**
 * Reads a `getLeaderboards` answer. Only `totalPoints` (leaderboard points) is read; any other
 * points field, such as a wallet balance, is ignored. Returns `null` when the shape is wrong.
 */
@OptIn(ExperimentalTime::class)
fun parseLeaderboards(result: Any?): Leaderboards? {
    val answer = result as? JsonObject ?: return null
    val individual = (answer["individual"] as? JsonArray ?: return null).mapNotNull { element ->
        val row = element as? JsonObject ?: return@mapNotNull null
        IndividualRow(
            rank = row.int("rank") ?: return@mapNotNull null,
            displayName = row.text("displayName") ?: return@mapNotNull null,
            college = row.text("college").orEmpty(),
            leaderboardPoints = row.int("totalPoints") ?: return@mapNotNull null,
        )
    }.sortedBy { it.rank }
    val colleges = (answer["colleges"] as? JsonArray ?: return null).mapNotNull { element ->
        val row = element as? JsonObject ?: return@mapNotNull null
        CollegeRow(
            rank = row.int("rank") ?: return@mapNotNull null,
            college = row.text("college") ?: return@mapNotNull null,
            leaderboardPoints = row.int("totalPoints") ?: return@mapNotNull null,
            members = row.int("members") ?: 0,
        )
    }.sortedBy { it.rank }
    val updatedAt = answer.text("updatedAt")?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
    return Leaderboards(individual, colleges, updatedAt)
}

class CallableLeaderboardRepository(private val callables: FirebaseCallableClient?) : LeaderboardRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun getLeaderboards(): Leaderboards =
        parseLeaderboards(callables.callAdmin("getLeaderboards", JsonObject(emptyMap())))
            ?: throw unexpectedAnswer("getLeaderboards")
}

/** How many rows of each board the screen shows (the server keeps the top 100 athletes). */
const val LEADERBOARD_TOP_N = 10

data class LeaderboardState(
    val boards: Leaderboards? = null,
    /** When this device last received the boards. */
    val receivedAtMillis: Long? = null,
    val loading: Boolean = false,
    val error: AdminCallError? = null,
    /** The message for [error], worded for a load. */
    val errorKey: String? = null,
) {
    /** A failed refresh after a good load: show the last boards, labelled stale. */
    val stale: Boolean get() = boards != null && error != null
}

/**
 * Loads the boards on demand; a failure keeps the last ones (stale), never invented values.
 * One store per signed-in session, so switching sections doesn't throw the boards away.
 */
class LeaderboardStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: LeaderboardRepository,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val lock = Mutex()
    private val _state = MutableStateFlow(LeaderboardState())
    val state: StateFlow<LeaderboardState> = _state.asStateFlow()

    /** Loads the boards the first time the section opens; later visits keep what was loaded. */
    @Throws(CancellationException::class)
    suspend fun loadIfNeeded() {
        if (_state.value.boards == null) refresh()
    }

    @Throws(CancellationException::class)
    suspend fun refresh() {
        if (!lock.tryLock()) return
        try {
            _state.update { it.copy(loading = true) }
            try {
                val boards = repository.getLeaderboards()
                _state.value = LeaderboardState(boards = boards, receivedAtMillis = nowMillis())
            } catch (failure: AdminCallException) {
                _state.update { it.copy(loading = false, error = failure.reason, errorKey = leaderboardErrorKey(failure)) }
            }
        } finally {
            lock.unlock()
        }
    }
}
