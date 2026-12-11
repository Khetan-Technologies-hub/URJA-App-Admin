package com.khetantechnologies.urjaadmin.announcements

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.booleanOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.longOrNull
import com.khetantechnologies.urjaadmin.data.stringOrNull
import com.khetantechnologies.urjaadmin.model.AdminPlatform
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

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
    /** The server doesn't have the announcement callables (URJA-App#108 not deployed). */
    NOT_AVAILABLE(Strings.announce_error_not_available),
    REFUSED(Strings.announce_error_refused, showsServerMessage = true),
    NOT_CONFIGURED(Strings.match_error_not_configured),
    UNKNOWN(Strings.announce_error_unknown),
    ;

    companion object {
        /** Maps a failed admin call; only the announcement reason codes and "not deployed" are special. */
        fun from(failure: AdminCallException): AnnouncementError = when {
            failure.serverReason == "NO_VENUE_LOCATION" -> NO_VENUE_LOCATION
            failure.serverReason == "NO_KICKOFF" -> NO_KICKOFF
            // A callable that isn't deployed answers a bare HTTP 404; a missing match is NOT_FOUND.
            (failure.cause as? FirebaseCallableException)?.status == "HTTP_404" -> NOT_AVAILABLE
            else -> when (failure.reason) {
                AdminCallError.NOT_SIGNED_IN -> NOT_SIGNED_IN
                AdminCallError.NO_PERMISSION -> NO_PERMISSION
                AdminCallError.OFFLINE -> OFFLINE
                AdminCallError.NOT_FOUND -> NOT_FOUND
                AdminCallError.INVALID_INPUT, AdminCallError.NOT_ALLOWED_NOW -> REFUSED
                AdminCallError.NOT_CONFIGURED -> NOT_CONFIGURED
                AdminCallError.DATA_PROBLEM, AdminCallError.UNKNOWN -> UNKNOWN
            }
        }
    }
}

class AnnouncementException(
    val reason: AnnouncementError,
    val serverMessage: String? = null,
    cause: Throwable? = null,
    /** The server's `details.reason`, e.g. `SENT` when a draft was already sent. */
    val serverReason: String? = null,
) : Exception(serverMessage ?: reason.name, cause)

/** The announcement callables. Nothing here sends a push itself. */
interface MatchAnnouncementRepository {
    @Throws(AnnouncementException::class, CancellationException::class)
    suspend fun preview(matchId: String): MatchAnnouncementPreview

    /**
     * Saves the preview's copy, unchanged, as a MATCH draft and returns its id. With [id] it updates
     * that draft; the server refuses with reason `SENT` or `SENDING` once it went out.
     */
    @Throws(AnnouncementException::class, CancellationException::class)
    suspend fun saveDraft(preview: MatchAnnouncementPreview, platform: AdminPlatform, id: String? = null): String

    @Throws(AnnouncementException::class, CancellationException::class)
    suspend fun send(id: String, platform: AdminPlatform): AnnouncementSendResult
}

class CallableMatchAnnouncementRepository(private val callables: FirebaseCallableClient?) : MatchAnnouncementRepository {
    private suspend fun call(name: String, data: JsonObject): JsonObject {
        val answer = try {
            callables.callAdmin(name, data)
        } catch (failure: AdminCallException) {
            throw AnnouncementException(AnnouncementError.from(failure), failure.serverMessage, failure, failure.serverReason)
        }
        return answer as? JsonObject ?: throw AnnouncementException(AnnouncementError.UNKNOWN, "$name returned no object")
    }

    @Throws(AnnouncementException::class, CancellationException::class)
    override suspend fun preview(matchId: String): MatchAnnouncementPreview {
        val answer = call("previewMatchAnnouncement", buildJsonObject { put("matchId", matchId) })
        val title = answer.stringOrNull("title")
        val body = answer.stringOrNull("body")
        if (answer.stringOrNull("matchId") != matchId || title.isNullOrBlank() || body.isNullOrBlank()) {
            throw AnnouncementException(AnnouncementError.UNKNOWN, "previewMatchAnnouncement returned an unexpected answer")
        }
        return MatchAnnouncementPreview(matchId, title, body)
    }

    @Throws(AnnouncementException::class, CancellationException::class)
    override suspend fun saveDraft(preview: MatchAnnouncementPreview, platform: AdminPlatform, id: String?): String {
        val answer = call("saveAnnouncement", buildJsonObject {
            if (id != null) put("id", id)
            put("platform", platform.wireValue)
            put("kind", "MATCH")
            put("matchId", preview.matchId)
            put("title", preview.title)
            put("body", preview.body)
            put("audience", buildJsonObject { put("all", true) })
            put("push", true)
        })
        return answer.stringOrNull("id")?.takeIf { answer.stringOrNull("status") == "DRAFT" && (id == null || it == id) }
            ?: throw AnnouncementException(AnnouncementError.UNKNOWN, "saveAnnouncement returned an unexpected answer")
    }

    @Throws(AnnouncementException::class, CancellationException::class)
    override suspend fun send(id: String, platform: AdminPlatform): AnnouncementSendResult {
        val answer = call("sendAnnouncement", buildJsonObject {
            put("id", id)
            put("platform", platform.wireValue)
        })
        val status = answer.stringOrNull("status")
        if (answer.stringOrNull("id") != id || status == null) {
            throw AnnouncementException(AnnouncementError.UNKNOWN, "sendAnnouncement returned an unexpected answer")
        }
        return AnnouncementSendResult(
            id = id,
            status = status,
            delivered = answer.longOrNull("delivered")?.toInt() ?: 0,
            failed = answer.longOrNull("failed")?.toInt() ?: 0,
            alreadySent = answer.booleanOrNull("alreadySent") == true,
        )
    }
}

/** Roles that can announce; the server checks again (owner or organiser). */
fun AdminRole?.canAnnounce(): Boolean = this == AdminRole.OWNER || this == AdminRole.ORGANISER

/** Only matches fans can still go to are announced. */
fun canAnnounce(match: AdminMatch, role: AdminRole?): Boolean =
    role.canAnnounce() && match.status != MatchStatus.COMPLETED

/** Where the announcement flow for the open match is. */
sealed interface AnnouncementState {
    data object Idle : AnnouncementState
    data object LoadingPreview : AnnouncementState
    /** [announcedAtMillis] is set when this match was already announced in this session. */
    data class Ready(val preview: MatchAnnouncementPreview, val announcedAtMillis: Long? = null) : AnnouncementState
    data class Sending(val preview: MatchAnnouncementPreview) : AnnouncementState
    data class Sent(val preview: MatchAnnouncementPreview, val result: AnnouncementSendResult) : AnnouncementState
    /** [preview] is kept when the failure came after it, so Send can be retried. */
    data class Failed(val error: AnnouncementError, val serverMessage: String?, val preview: MatchAnnouncementPreview?) : AnnouncementState
}

/**
 * Match announcements for the signed-in session (one store, built in `AuthGate`).
 *
 * - One request at a time: a call made while one is in flight is ignored.
 * - **A send never goes out twice.** Each match keeps its saved draft id until the server confirms
 *   it sent, including after the dialog is closed and reopened. A retry reuses that id: the copy is
 *   updated if it changed, and if the server says the draft already went out, asking it to send
 *   again only returns the earlier counts (`alreadySent`), because delivery is idempotent per id.
 * - Success is shown only from the server's `sendAnnouncement` answer.
 */
class MatchAnnouncementStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: MatchAnnouncementRepository,
    private val platform: AdminPlatform,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val busy = Mutex()
    /** matchId → the draft saved for it whose send the server hasn't confirmed. */
    private val pending = mutableMapOf<String, Pair<String, MatchAnnouncementPreview>>()
    /** matchId → when the server confirmed an announcement for it, this session. */
    private val announcedAt = mutableMapOf<String, Long>()
    private val _state = MutableStateFlow<AnnouncementState>(AnnouncementState.Idle)
    val state: StateFlow<AnnouncementState> = _state.asStateFlow()

    /** The draft id kept for [matchId] until its send is confirmed (for tests and diagnostics). */
    fun pendingDraftId(matchId: String): String? = pending[matchId]?.first

    @Throws(CancellationException::class)
    suspend fun loadPreview(match: AdminMatch) {
        if (!busy.tryLock()) return
        try {
            _state.value = AnnouncementState.LoadingPreview
            _state.value = try {
                AnnouncementState.Ready(repository.preview(match.id), announcedAt[match.id])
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
                val id = draftFor(preview)
                val result = repository.send(id, platform)
                pending.remove(preview.matchId)
                announcedAt[preview.matchId] = nowMillis()
                AnnouncementState.Sent(preview, result)
            } catch (failure: AnnouncementException) {
                AnnouncementState.Failed(failure.reason, failure.serverMessage, preview)
            }
        } finally {
            busy.unlock()
        }
    }

    /** The draft to send: the one kept for this match (its copy brought up to date), or a new one. */
    private suspend fun draftFor(preview: MatchAnnouncementPreview): String {
        val (id, saved) = pending[preview.matchId] ?: return repository.saveDraft(preview, platform).also {
            pending[preview.matchId] = it to preview
        }
        if (saved == preview) return id
        try {
            repository.saveDraft(preview, platform, id)
            pending[preview.matchId] = id to preview
        } catch (failure: AnnouncementException) {
            // It already went out (or is going out): sending again returns the earlier counts.
            if (failure.serverReason != "SENT" && failure.serverReason != "SENDING") throw failure
        }
        return id
    }

    /** Closes the flow. Draft ids of unconfirmed sends are kept, so reopening can't send twice. */
    fun reset() {
        if (busy.isLocked) return
        _state.value = AnnouncementState.Idle
    }
}
