package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.model.AdminMatch
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject

/** Authoritative fixtures from the server. Never reads or writes Firestore directly. */
interface MatchRepository {
    /** The full fixture list as the server returns it now. */
    @Throws(MatchLoadException::class, CancellationException::class)
    suspend fun getMatches(): List<AdminMatch>
}

/**
 * Loads fixtures through the `getMatches` callable (specification §5.9).
 *
 * Switch to `getAdminMatches` when URJA-App#97 lands: it adds `kickoffAt`, drafts and `scorerUids`,
 * which [parseMatches] already reads when present.
 *
 * [callables] is `null` when the build has no Firebase settings; every load then fails with
 * [MatchLoadError.NOT_CONFIGURED].
 */
class CallableMatchRepository(private val callables: FirebaseCallableClient?) : MatchRepository {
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
            ?: throw MatchLoadException(MatchLoadError.UNKNOWN, "getMatches returned no matches array")
    }

    private companion object {
        const val FUNCTION_NAME = "getMatches"
    }
}
