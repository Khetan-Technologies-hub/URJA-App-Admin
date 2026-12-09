package com.khetantechnologies.urjaadmin.announcements

import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.FirebaseCallableException
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Match announcements (ticket #9; specification §5.14, §6.8). The server builds the
 * copy from trusted match and venue data (`previewMatchAnnouncement`); the app shows it read-only
 * and sends exactly that copy (`saveAnnouncement` then `sendAnnouncement`). Pushes are sent only
 * by the server, to devices with match notifications on.
 */
data class MatchAnnouncementPreview(val matchId: String, val title: String, val body: String)

/** The server's answer to `sendAnnouncement`. */
data class AnnouncementSendResult(
    val id: String,
    val status: String,
    val delivered: Int,
    val failed: Int,
    /** True when it had already been sent: nothing was pushed again. */
    val alreadySent: Boolean,
)

/** Why an announcement step failed. Reasons with [showsServerMessage] add the server's text. */
enum class AnnouncementError(val messageKey: String, val showsServerMessage: Boolean = false) {
    /** The match's venue isn't published with a location (`NO_VENUE_LOCATION`). */
    NO_VENUE_LOCATION(Strings.announce_error_no_venue),
    /** The match has no kickoff time (`NO_KICKOFF`). */
    NO_KICKOFF(Strings.announce_error_no_kickoff),
    NO_PERMISSION(Strings.announce_error_no_permission),
    NOT_SIGNED_IN(Strings.match_error_not_signed_in),
    OFFLINE(Strings.announce_error_offline),
    NOT_FOUND(Strings.announce_error_not_found),
    /** The server doesn't have the announcement callables yet (URJA-App#108 not deployed). */
    NOT_AVAILABLE(Strings.announce_error_not_available),
    REFUSED(Strings.announce_error_refused, showsServerMessage = true),
    NOT_CONFIGURED(Strings.match_error_not_configured),
    UNKNOWN(Strings.announce_error_unknown),
    ;

    companion object {
        fun from(exception: FirebaseCallableException): AnnouncementError {
            val reason = ((exception.details as? JsonObject)?.get("reason") as? JsonPrimitive)?.contentOrNull
            return when {
                reason == "NO_VENUE_LOCATION" -> NO_VENUE_LOCATION
                reason == "NO_KICKOFF" -> NO_KICKOFF
                exception.status == "PERMISSION_DENIED" || exception.status == "HTTP_403" -> NO_PERMISSION
                exception.status == "UNAUTHENTICATED" || exception.status == "HTTP_401" -> NOT_SIGNED_IN
                exception.status in setOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "HTTP_503", "HTTP_504") -> OFFLINE
                // A callable that isn't deployed answers a bare HTTP 404; a missing match is NOT_FOUND.
                exception.status == "HTTP_404" -> NOT_AVAILABLE
                exception.status == "NOT_FOUND" -> NOT_FOUND
                exception.status == "INVALID_ARGUMENT" || exception.status == "FAILED_PRECONDITION" -> REFUSED
                else -> UNKNOWN
            }
        }
    }
}

class AnnouncementException(val reason: AnnouncementError, val serverMessage: String? = null, cause: Throwable? = null) :
    Exception(serverMessage ?: reason.name, cause)

/** The announcement callables. Nothing here sends a push itself. */
interface MatchAnnouncementRepository {
    @Throws(AnnouncementException::class, CancellationException::class)
    suspend fun preview(matchId: String): MatchAnnouncementPreview

    /** Saves the preview's copy, unchanged, as a MATCH draft; returns its id. */
    @Throws(AnnouncementException::class, CancellationException::class)
    suspend fun saveDraft(preview: MatchAnnouncementPreview, platform: String): String

    @Throws(AnnouncementException::class, CancellationException::class)
    suspend fun send(id: String, platform: String): AnnouncementSendResult
}

class CallableMatchAnnouncementRepository(private val callables: FirebaseCallableClient?) : MatchAnnouncementRepository {
    private suspend fun call(name: String, data: JsonObject): JsonObject {
        val client = callables ?: throw AnnouncementException(AnnouncementError.NOT_CONFIGURED)
        val result = try {
            client.call(name, data)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: FirebaseCallableException) {
            throw AnnouncementException(AnnouncementError.from(exception), exception.message, exception)
        }
        return result as? JsonObject ?: throw AnnouncementException(AnnouncementError.UNKNOWN, "$name returned no object")
    }

    private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

    @Throws(AnnouncementException::class, CancellationException::class)
    override suspend fun preview(matchId: String): MatchAnnouncementPreview {
        val answer = call("previewMatchAnnouncement", buildJsonObject { put("matchId", matchId) })
        val title = answer.text("title")
        val body = answer.text("body")
        if (answer.text("matchId") != matchId || title.isNullOrBlank() || body.isNullOrBlank()) {
            throw AnnouncementException(AnnouncementError.UNKNOWN, "previewMatchAnnouncement returned an unexpected answer")
        }
        return MatchAnnouncementPreview(matchId, title, body)
    }

    @Throws(AnnouncementException::class, CancellationException::class)
    override suspend fun saveDraft(preview: MatchAnnouncementPreview, platform: String): String {
        val answer = call("saveAnnouncement", buildJsonObject {
            put("platform", platform)
            put("kind", "MATCH")
            put("matchId", preview.matchId)
            put("title", preview.title)
            put("body", preview.body)
            put("audience", buildJsonObject { put("all", true) })
            put("push", true)
        })
        return answer.text("id")?.takeIf { answer.text("status") == "DRAFT" }
            ?: throw AnnouncementException(AnnouncementError.UNKNOWN, "saveAnnouncement returned an unexpected answer")
    }

    @Throws(AnnouncementException::class, CancellationException::class)
    override suspend fun send(id: String, platform: String): AnnouncementSendResult {
        val answer = call("sendAnnouncement", buildJsonObject {
            put("id", id)
            put("platform", platform)
        })
        val status = answer.text("status")
        if (answer.text("id") != id || status == null) {
            throw AnnouncementException(AnnouncementError.UNKNOWN, "sendAnnouncement returned an unexpected answer")
        }
        return AnnouncementSendResult(
            id = id,
            status = status,
            delivered = answer["delivered"]?.jsonPrimitive?.intOrNull ?: 0,
            failed = answer["failed"]?.jsonPrimitive?.intOrNull ?: 0,
            alreadySent = answer["alreadySent"]?.jsonPrimitive?.contentOrNull == "true",
        )
    }
}

/** Roles that can announce; the server checks again (owner or organiser). */
fun AdminRole?.canAnnounce(): Boolean = this == AdminRole.OWNER || this == AdminRole.ORGANISER

/** Only matches fans can still go to are announced. */
fun canAnnounce(match: AdminMatch, role: AdminRole?): Boolean =
    role.canAnnounce() && match.status != MatchStatus.COMPLETED

/** Where the announcement flow for one match is. */
sealed interface AnnouncementState {
    data object Idle : AnnouncementState
    data object LoadingPreview : AnnouncementState
    data class Ready(val preview: MatchAnnouncementPreview) : AnnouncementState
    data class Sending(val preview: MatchAnnouncementPreview) : AnnouncementState
    data class Sent(val preview: MatchAnnouncementPreview, val result: AnnouncementSendResult) : AnnouncementState
    /** [preview] is kept when the failure came after it, so Send can be retried. */
    data class Failed(val error: AnnouncementError, val serverMessage: String?, val preview: MatchAnnouncementPreview?) : AnnouncementState
}

/**
 * The announcement use case for one match.
 *
 * - One request at a time: a call made while one is in flight is ignored.
 * - The draft is saved once and its id kept, so a retry after a failed send re-sends the same
 *   announcement, which the server delivers at most once.
 * - Success is shown only from the server's `sendAnnouncement` answer.
 */
class MatchAnnouncementStore(
    private val repository: MatchAnnouncementRepository,
    private val platform: String,
) {
    private val busy = Mutex()
    private var savedId: String? = null
    private val _state = MutableStateFlow<AnnouncementState>(AnnouncementState.Idle)
    val state: StateFlow<AnnouncementState> = _state.asStateFlow()

    @Throws(CancellationException::class)
    suspend fun loadPreview(match: AdminMatch) {
        if (!busy.tryLock()) return
        try {
            savedId = null
            _state.value = AnnouncementState.LoadingPreview
            _state.value = try {
                AnnouncementState.Ready(repository.preview(match.id))
            } catch (failure: AnnouncementException) {
                AnnouncementState.Failed(failure.reason, failure.serverMessage, null)
            }
        } finally {
            busy.unlock()
        }
    }

    /** Sends the previewed copy. Call only after the user confirmed. */
    @Throws(CancellationException::class)
    suspend fun send() {
        val preview = when (val current = _state.value) {
            is AnnouncementState.Ready -> current.preview
            is AnnouncementState.Failed -> current.preview ?: return
            else -> return
        }
        if (!busy.tryLock()) return
        try {
            _state.value = AnnouncementState.Sending(preview)
            _state.value = try {
                val id = savedId ?: repository.saveDraft(preview, platform).also { savedId = it }
                AnnouncementState.Sent(preview, repository.send(id, platform))
            } catch (failure: AnnouncementException) {
                AnnouncementState.Failed(failure.reason, failure.serverMessage, preview)
            }
        } finally {
            busy.unlock()
        }
    }

    fun reset() {
        if (busy.isLocked) return
        savedId = null
        _state.value = AnnouncementState.Idle
    }
}
