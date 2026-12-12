package com.khetantechnologies.urjaadmin.coordinators

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.arrayOrNull
import com.khetantechnologies.urjaadmin.data.booleanOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.parseIsoMillis
import com.khetantechnologies.urjaadmin.data.stringOrNull
import com.khetantechnologies.urjaadmin.data.unexpectedAnswer
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.roles.emailBlock
import com.khetantechnologies.urjaadmin.roles.normaliseEmail
import com.khetantechnologies.urjaadmin.roles.RoleChangeBlockReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** One coordinator, or a pending assignment for an email that hasn't signed in (#40, URJA-App#156). */
data class Coordinator(
    val uid: String?,
    val email: String,
    val role: AdminRole?,
    val sportIds: List<String>,
    val assignedAtMillis: Long?,
    val pending: Boolean,
    /** UID of the owner who last changed this coordinator's sports. */
    val assignedBy: String? = null,
)

/**
 * Who assigned [coordinator], for display: [you] when it was the signed-in account, else that admin's
 * email from [adminEmails] (UID → email; owners have it from the roles list), else `null`.
 */
fun assignerOf(coordinator: Coordinator, selfUid: String, adminEmails: Map<String, String>, you: String): String? {
    val uid = coordinator.assignedBy ?: return null
    return if (uid == selfUid) you else adminEmails[uid]
}

/** The server's answer to `assignSportCoordinator`. */
data class CoordinatorChange(val email: String, val role: AdminRole?, val sportIds: List<String>, val pending: Boolean, val changed: Boolean)

/** `listCoordinators` (owner/organiser) and `assignSportCoordinator` (owner). */
interface CoordinatorsRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun listCoordinators(): List<Coordinator>

    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun assign(sportId: String, email: String, assign: Boolean, platform: AdminPlatform): CoordinatorChange
}

class CallableCoordinatorsRepository(private val callables: FirebaseCallableClient?) : CoordinatorsRepository {
    private fun JsonObject.sportIds() = arrayOrNull("sportIds")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun listCoordinators(): List<Coordinator> {
        val answer = callables.callAdmin(LIST, JsonObject(emptyMap())) as? JsonObject
        val list = answer?.arrayOrNull("coordinators") ?: throw unexpectedAnswer(LIST)
        return list.map { element ->
            val obj = element as? JsonObject ?: throw unexpectedAnswer(LIST)
            Coordinator(
                uid = obj.stringOrNull("uid"),
                email = obj.stringOrNull("email") ?: throw unexpectedAnswer(LIST),
                role = AdminRole.fromClaim(obj.stringOrNull("role")),
                sportIds = obj.sportIds(),
                assignedAtMillis = parseIsoMillis(obj.stringOrNull("assignedAt")),
                pending = obj.booleanOrNull("pending") == true,
                assignedBy = obj.stringOrNull("assignedBy"),
            )
        }
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun assign(sportId: String, email: String, assign: Boolean, platform: AdminPlatform): CoordinatorChange {
        val data = buildJsonObject {
            put("sportId", sportId)
            put("email", email)
            put("assign", assign)
            put("platform", platform.wireValue)
        }
        val answer = callables.callAdmin(ASSIGN, data) as? JsonObject ?: throw unexpectedAnswer(ASSIGN)
        val sportIds = answer.sportIds()
        val changed = answer.booleanOrNull("changed") ?: throw unexpectedAnswer(ASSIGN)
        // The answer must reflect what was asked: the sport added, or gone.
        if (answer.arrayOrNull("sportIds") == null || (sportId in sportIds) != assign) throw unexpectedAnswer(ASSIGN)
        return CoordinatorChange(
            email = answer.stringOrNull("email") ?: email,
            role = AdminRole.fromClaim(answer.stringOrNull("role")),
            sportIds = sportIds,
            pending = answer.booleanOrNull("pending") == true,
            changed = changed,
        )
    }

    private companion object {
        const val LIST = "listCoordinators"
        const val ASSIGN = "assignSportCoordinator"
    }
}

/** Why an assignment can't be sent; the screen and the store share it. */
enum class AssignBlockReason(val messageKey: String) {
    NOT_OWNER(RoleChangeBlockReason.NOT_OWNER.messageKey),
    EMAIL_EMPTY(RoleChangeBlockReason.EMAIL_EMPTY.messageKey),
    EMAIL_INVALID(RoleChangeBlockReason.EMAIL_INVALID.messageKey),
}

/** Only owners assign (the backend's decision for URJA-App#114); the server checks again. */
fun validateAssignment(actorRole: AdminRole?, email: String): List<AssignBlockReason> = buildList {
    if (actorRole != AdminRole.OWNER) add(AssignBlockReason.NOT_OWNER)
    when (emailBlock(email)) {
        RoleChangeBlockReason.EMAIL_EMPTY -> add(AssignBlockReason.EMAIL_EMPTY)
        RoleChangeBlockReason.EMAIL_INVALID -> add(AssignBlockReason.EMAIL_INVALID)
        else -> Unit
    }
}

/** The coordinators of [sportId], sorted by email. */
fun coordinatorsOf(coordinators: List<Coordinator>, sportId: String): List<Coordinator> =
    coordinators.filter { sportId in it.sportIds }.sortedBy { it.email }

/** Whether a sport card passes the search box: [query] is part of the sport's name or a coordinator's email. */
fun matchesSearch(sportName: String, coordinators: List<Coordinator>, query: String): Boolean {
    val needle = query.trim()
    return needle.isEmpty() || sportName.contains(needle, ignoreCase = true) || coordinators.any { it.email.contains(needle, ignoreCase = true) }
}

data class ConfirmedAssignment(val sportId: String, val change: CoordinatorChange, val assigned: Boolean, val atMillis: Long)

data class CoordinatorsState(
    val coordinators: List<Coordinator> = emptyList(),
    val updatedMillis: Long? = null,
    val loading: Boolean = false,
    val loadError: AdminCallError? = null,
    /** `sportId to email` while a change is in flight. */
    val sending: Pair<String, String>? = null,
    val lastConfirmed: ConfirmedAssignment? = null,
    val changeError: AdminCallError? = null,
    val changeServerMessage: String? = null,
) {
    val loaded: Boolean get() = updatedMillis != null
    val stale: Boolean get() = loaded && loadError != null
    val isSending: Boolean get() = sending != null
}

sealed interface AssignOutcome {
    data class Confirmed(val assignment: ConfirmedAssignment) : AssignOutcome
    data class Blocked(val reasons: List<AssignBlockReason>) : AssignOutcome
    data class Failed(val error: AdminCallError) : AssignOutcome
    data object Ignored : AssignOutcome
}

/**
 * Coordinator assignment use case (ticket #20): one change at a time, success only from the server's
 * answer, then a reload of the list. A failed load keeps the last list, marked stale.
 */
class CoordinatorsStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: CoordinatorsRepository,
    private val platform: AdminPlatform,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val loadLock = Mutex()
    private val changeLock = Mutex()
    private val _state = MutableStateFlow(CoordinatorsState())
    val state: StateFlow<CoordinatorsState> = _state.asStateFlow()

    @Throws(CancellationException::class)
    suspend fun refresh() {
        if (!loadLock.tryLock()) return
        try {
            _state.update { it.copy(loading = true) }
            val coordinators = try {
                repository.listCoordinators()
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(loading = false) }
                throw cancellation
            } catch (failure: Exception) {
                _state.update { it.copy(loading = false, loadError = (failure as? AdminCallException)?.reason ?: AdminCallError.UNKNOWN) }
                return
            }
            _state.update { it.copy(coordinators = coordinators, updatedMillis = nowMillis(), loading = false, loadError = null) }
        } finally {
            loadLock.unlock()
        }
    }

    @Throws(CancellationException::class)
    suspend fun setAssigned(actorRole: AdminRole?, sportId: String, email: String, assigned: Boolean): AssignOutcome {
        val blocked = validateAssignment(actorRole, email)
        if (blocked.isNotEmpty()) return AssignOutcome.Blocked(blocked)
        if (!changeLock.tryLock()) return AssignOutcome.Ignored
        val target = normaliseEmail(email)
        val outcome = try {
            _state.update { it.copy(sending = sportId to target, changeError = null, changeServerMessage = null) }
            val change = try {
                repository.assign(sportId, target, assigned, platform)
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(sending = null) }
                throw cancellation
            } catch (failure: Exception) {
                val call = failure as? AdminCallException
                val error = call?.reason ?: AdminCallError.UNKNOWN
                _state.update { it.copy(sending = null, changeError = error, changeServerMessage = call?.serverMessage) }
                return AssignOutcome.Failed(error)
            }
            val confirmed = ConfirmedAssignment(sportId, change, assigned, nowMillis())
            _state.update { it.copy(sending = null, lastConfirmed = confirmed) }
            AssignOutcome.Confirmed(confirmed)
        } finally {
            changeLock.unlock()
        }
        refresh()
        return outcome
    }
}
