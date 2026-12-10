package com.khetantechnologies.urjaadmin.roles

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** A role change the server confirmed, and when this device received the answer. */
data class ConfirmedRoleChange(
    val email: String,
    val role: AdminRole?,
    val changed: Boolean,
    val confirmedAtMillis: Long,
)

data class RolesState(
    val users: List<AdminUser> = emptyList(),
    val usersUpdatedMillis: Long? = null,
    val loadingUsers: Boolean = false,
    val usersError: AdminCallError? = null,

    val audit: List<AuditEntry> = emptyList(),
    val auditUpdatedMillis: Long? = null,
    val auditNextPageToken: String? = null,
    val loadingAudit: Boolean = false,
    val auditError: AdminCallError? = null,

    /** The email whose change is in flight; `null` when nothing is being sent. */
    val sendingFor: String? = null,
    val lastConfirmed: ConfirmedRoleChange? = null,
    val changeError: AdminCallError? = null,
    val changeServerMessage: String? = null,
) {
    val usersLoaded: Boolean get() = usersUpdatedMillis != null
    val usersStale: Boolean get() = usersLoaded && usersError != null
    val auditLoaded: Boolean get() = auditUpdatedMillis != null
    val auditStale: Boolean get() = auditLoaded && auditError != null
    val hasMoreAudit: Boolean get() = auditNextPageToken != null
    val isSending: Boolean get() = sendingFor != null
}

/** What happened to one [RolesStore.setRole] call. */
sealed interface RoleChangeOutcome {
    data class Confirmed(val change: ConfirmedRoleChange) : RoleChangeOutcome
    data class Blocked(val reasons: List<RoleChangeBlockReason>) : RoleChangeOutcome
    data class Failed(val error: AdminCallError) : RoleChangeOutcome
    /** Another change was already in flight; nothing was sent. */
    data object Ignored : RoleChangeOutcome
}

/**
 * The roles and audit-log use case for one signed-in owner (ticket #18).
 *
 * - Lists are replaced only by a server-confirmed load. A failed load keeps the last list and
 *   marks it stale (§6.10).
 * - One role change at a time; it validates first with [validateRoleChange] and reports success
 *   only after `setAdminRole` confirms. A confirmed change reloads the admin list and the first
 *   page of the audit log, where the change now appears.
 */
class RolesStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: RolesRepository,
    private val platform: AdminPlatform,
    private val pageSize: Int = AUDIT_PAGE_SIZE,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val usersLock = Mutex()
    private val auditLock = Mutex()
    private val changeLock = Mutex()
    private val _state = MutableStateFlow(RolesState())
    val state: StateFlow<RolesState> = _state.asStateFlow()

    /** Reloads the admin list. Dropped if a load is already running. */
    @Throws(CancellationException::class)
    suspend fun refreshUsers() {
        if (!usersLock.tryLock()) return
        try {
            loadUsers()
        } finally {
            usersLock.unlock()
        }
    }

    /** Call with [usersLock] held. */
    private suspend fun loadUsers() {
        _state.update { it.copy(loadingUsers = true) }
        val users = try {
            repository.listAdminUsers()
        } catch (cancellation: CancellationException) {
            _state.update { it.copy(loadingUsers = false) }
            throw cancellation
        } catch (failure: Exception) {
            _state.update { it.copy(loadingUsers = false, usersError = failure.reason()) }
            return
        }
        _state.update { it.copy(users = users, usersUpdatedMillis = nowMillis(), loadingUsers = false, usersError = null) }
    }

    /** Loads the newest page, replacing what was loaded. */
    @Throws(CancellationException::class)
    suspend fun refreshAudit() = loadAudit(reset = true)

    /** Appends the next page, if there is one. */
    @Throws(CancellationException::class)
    suspend fun loadMoreAudit() {
        if (_state.value.auditNextPageToken == null) return
        loadAudit(reset = false)
    }

    private suspend fun loadAudit(reset: Boolean) {
        if (!auditLock.tryLock()) return
        try {
            loadAuditPage(reset)
        } finally {
            auditLock.unlock()
        }
    }

    /** Call with [auditLock] held. */
    private suspend fun loadAuditPage(reset: Boolean) {
        val token = if (reset) null else _state.value.auditNextPageToken
        _state.update { it.copy(loadingAudit = true) }
        val page = try {
            repository.getAuditLog(pageSize, token)
        } catch (cancellation: CancellationException) {
            _state.update { it.copy(loadingAudit = false) }
            throw cancellation
        } catch (failure: Exception) {
            _state.update { it.copy(loadingAudit = false, auditError = failure.reason()) }
            return
        }
        _state.update { current ->
            val merged = if (reset) page.entries else (current.audit + page.entries).distinctBy { it.id }
            current.copy(
                audit = merged,
                auditNextPageToken = page.nextPageToken,
                auditUpdatedMillis = nowMillis(),
                loadingAudit = false,
                auditError = null,
            )
        }
    }

    /**
     * Grants [role] to [email], or revokes when [role] is `null`. [actorRole] and [actorEmail] are
     * the signed-in account's; the server checks them again.
     */
    @Throws(CancellationException::class)
    suspend fun setRole(
        actorRole: AdminRole?,
        actorEmail: String?,
        email: String,
        role: AdminRole?,
        reason: String,
    ): RoleChangeOutcome {
        val blocked = validateRoleChange(actorRole, actorEmail, email, role, reason)
        if (blocked.isNotEmpty()) return RoleChangeOutcome.Blocked(blocked)
        if (!changeLock.tryLock()) return RoleChangeOutcome.Ignored
        val target = normaliseEmail(email)
        val outcome = try {
            _state.update { it.copy(sendingFor = target, changeError = null, changeServerMessage = null) }
            val result = try {
                repository.setAdminRole(target, role, platform, reason)
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(sendingFor = null) }
                throw cancellation
            } catch (failure: Exception) {
                val error = failure.reason()
                _state.update {
                    it.copy(
                        sendingFor = null,
                        changeError = error,
                        changeServerMessage = (failure as? AdminCallException)?.serverMessage,
                    )
                }
                return RoleChangeOutcome.Failed(error)
            }
            val confirmed = ConfirmedRoleChange(target, result.role, result.changed, nowMillis())
            _state.update { it.copy(sendingFor = null, lastConfirmed = confirmed) }
            RoleChangeOutcome.Confirmed(confirmed)
        } finally {
            changeLock.unlock()
        }
        // Not refreshUsers()/refreshAudit(): those drop out when a load is already running, and that
        // load may have started before the change. Wait for it, then reload so the change is shown.
        usersLock.withLock { loadUsers() }
        auditLock.withLock { loadAuditPage(reset = true) }
        return outcome
    }

    fun dismissChangeError() {
        _state.update { it.copy(changeError = null, changeServerMessage = null) }
    }

    private fun Exception.reason(): AdminCallError = (this as? AdminCallException)?.reason ?: AdminCallError.UNKNOWN

    companion object {
        const val AUDIT_PAGE_SIZE = 50
    }
}
