package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.model.AdminMatch
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Authoritative fixtures from the server. Never reads or writes Firestore directly. */
interface MatchRepository {
    /** The full fixture list as the server returns it now. */
    @Throws(MatchLoadException::class, CancellationException::class)
    suspend fun getMatches(): List<AdminMatch>
}

/**
 * Loads fixtures through the `getAdminMatches` callable (URJA-App#97; any admin role). It returns
 * what `getMatches` does plus drafts, `published` and `sportId`, which per-sport scorer
 * visibility needs (#20).
 *
 * [callables] is `null` when the build has no Firebase settings; every load then fails with
 * [MatchLoadError.NOT_CONFIGURED].
 */
/**
 * Match actions through `publishMatchUpdate` (specification §5.9, §6.3). Each call returns only
 * once the server has confirmed the update; any other outcome throws [MatchUpdateException].
 * Nothing is retried: a consequential update is sent at most once per call.
 */
interface MatchUpdateRepository {
    /** `UPCOMING → LIVE`: locks predictions, opens check-in and pushes "Match is live". */
    @Throws(MatchUpdateException::class, CancellationException::class)
    suspend fun startMatch(matchId: String)

    /** Replaces both scores of a LIVE match. Callers validate with [validateScoreUpdate] first. */
    @Throws(MatchUpdateException::class, CancellationException::class)
    suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String)

    /**
     * `LIVE → COMPLETED` with the final scores, winner and every bonus answer. Callers validate
     * with [validateFinalResult] first. The server never lets the result change afterwards.
     */
    @Throws(MatchUpdateException::class, CancellationException::class)
    suspend fun publishFinalResult(
        matchId: String,
        scoreA: String,
        scoreB: String,
        officialWinner: String,
        officialBonusAnswers: Map<String, String>,
    )
}

class CallableMatchRepository(private val callables: FirebaseCallableClient?) : MatchRepository, MatchUpdateRepository {
    @Throws(MatchLoadException::class, CancellationException::class)
    override suspend fun getMatches(): List<AdminMatch> {
        val client = callables ?: throw MatchLoadException(MatchLoadError.NOT_CONFIGURED)
        val result = try {
            client.call(FUNCTION_NAME, JsonObject(emptyMap()))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: FirebaseCallableException) {
            throw MatchLoadException(MatchLoadError.from(exception), exception.message ?: exception.status, exception)
        }
        return parseMatches(result)
            ?: throw MatchLoadException(MatchLoadError.UNKNOWN, "$FUNCTION_NAME returned no matches array")
    }

    @Throws(MatchUpdateException::class, CancellationException::class)
    override suspend fun startMatch(matchId: String) {
        publishLive(buildJsonObject {
            put("matchId", matchId)
            put("status", LIVE)
        }, matchId)
    }

    @Throws(MatchUpdateException::class, CancellationException::class)
    override suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String) {
        publishLive(buildJsonObject {
            put("matchId", matchId)
            put("status", LIVE)
            put("scoreA", scoreA)
            put("scoreB", scoreB)
        }, matchId)
    }

    @Throws(MatchUpdateException::class, CancellationException::class)
    override suspend fun publishFinalResult(
        matchId: String,
        scoreA: String,
        scoreB: String,
        officialWinner: String,
        officialBonusAnswers: Map<String, String>,
    ) {
        publish(buildJsonObject {
            put("matchId", matchId)
            put("status", COMPLETED)
            put("scoreA", scoreA)
            put("scoreB", scoreB)
            put("officialWinner", officialWinner)
            put("officialBonusAnswers", JsonObject(officialBonusAnswers.mapValues { JsonPrimitive(it.value) }))
        }, matchId, COMPLETED)
    }

    private suspend fun publishLive(data: JsonObject, matchId: String) = publish(data, matchId, LIVE)

    /** Sends one update and accepts it only if the server answers `{ matchId, status: [expected] }`. */
    private suspend fun publish(data: JsonObject, matchId: String, expected: String) {
        val client = callables ?: throw MatchUpdateException(MatchUpdateError.NOT_CONFIGURED)
        val result = try {
            client.call(PUBLISH_FUNCTION, data)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: FirebaseCallableException) {
            throw MatchUpdateException(MatchUpdateError.from(exception), exception.message, exception)
        }
        val answer = result as? JsonObject
        val confirmedId = (answer?.get("matchId") as? JsonPrimitive)?.contentOrNull
        val confirmedStatus = (answer?.get("status") as? JsonPrimitive)?.contentOrNull
        if (confirmedId != matchId || confirmedStatus != expected) {
            throw MatchUpdateException(MatchUpdateError.UNKNOWN, "publishMatchUpdate returned an unexpected answer")
        }
    }

    private companion object {
        const val FUNCTION_NAME = "getAdminMatches"
        const val PUBLISH_FUNCTION = "publishMatchUpdate"
        const val LIVE = "LIVE"
        const val COMPLETED = "COMPLETED"
    }
}
