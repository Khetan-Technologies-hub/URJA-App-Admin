package com.khetantechnologies.urjaadmin.roles

import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.arrayOrNull
import com.khetantechnologies.urjaadmin.data.booleanOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.objectOrNull
import com.khetantechnologies.urjaadmin.data.parseIsoMillis
import com.khetantechnologies.urjaadmin.data.stringOrNull
import com.khetantechnologies.urjaadmin.data.unexpectedAnswer
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Admin roles and the audit log (specification §4.3, §5.20). Owner only on the server; every call
 * returns only what the server confirmed and throws [AdminCallException] otherwise.
 */
interface RolesRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun listAdminUsers(): List<AdminUser>

    /** Grants [role] to the account with [email], or revokes its role when [role] is `null`. */
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun setAdminRole(email: String, role: AdminRole?, platform: AdminPlatform, reason: String?): RoleChangeResult

    /** One page of the audit log, newest first. Pass the previous page's token for the next one. */
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun getAuditLog(pageSize: Int, pageToken: String?): AuditPage
}

class CallableRolesRepository(private val callables: FirebaseCallableClient?) : RolesRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun listAdminUsers(): List<AdminUser> {
        val answer = callables.callAdmin(LIST_USERS, JsonObject(emptyMap())) as? JsonObject
        val users = answer?.arrayOrNull("users") ?: throw unexpectedAnswer(LIST_USERS)
        return users.map { element ->
            val user = element as? JsonObject ?: throw unexpectedAnswer(LIST_USERS)
            val uid = user.stringOrNull("uid") ?: throw unexpectedAnswer(LIST_USERS)
            AdminUser(
                uid = uid,
                email = user.stringOrNull("email").orEmpty(),
                role = AdminRole.fromClaim(user.stringOrNull("role")),
                active = user.booleanOrNull("active") == true,
                grantedAtMillis = parseIsoMillis(user.stringOrNull("grantedAt")),
                revokedAtMillis = parseIsoMillis(user.stringOrNull("revokedAt")),
            )
        }
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun setAdminRole(
        email: String,
        role: AdminRole?,
        platform: AdminPlatform,
        reason: String?,
    ): RoleChangeResult {
        val data = buildJsonObject {
            put("email", email.trim())
            if (role == null) put("role", JsonNull) else put("role", role.claimValue)
            put("platform", platform.wireValue)
            reason?.trim()?.takeIf { it.isNotEmpty() }?.let { put("reason", it) }
        }
        val answer = callables.callAdmin(SET_ROLE, data) as? JsonObject ?: throw unexpectedAnswer(SET_ROLE)
        val uid = answer.stringOrNull("uid") ?: throw unexpectedAnswer(SET_ROLE)
        val changed = answer.booleanOrNull("changed") ?: throw unexpectedAnswer(SET_ROLE)
        val confirmedRole = AdminRole.fromClaim(answer.stringOrNull("role"))
        // The server must confirm the role that was asked for; anything else is not a success.
        if (confirmedRole != role) throw unexpectedAnswer(SET_ROLE)
        return RoleChangeResult(uid, confirmedRole, changed)
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun getAuditLog(pageSize: Int, pageToken: String?): AuditPage {
        val data = buildJsonObject {
            put("pageSize", pageSize)
            pageToken?.let { put("pageToken", it) }
        }
        val answer = callables.callAdmin(AUDIT_LOG, data) as? JsonObject
        val entries = answer?.arrayOrNull("entries") ?: throw unexpectedAnswer(AUDIT_LOG)
        return AuditPage(
            entries = entries.map { element ->
                val entry = element as? JsonObject ?: throw unexpectedAnswer(AUDIT_LOG)
                AuditEntry(
                    id = entry.stringOrNull("id") ?: throw unexpectedAnswer(AUDIT_LOG),
                    actorUid = entry.stringOrNull("actorUid").orEmpty(),
                    actorEmail = entry.stringOrNull("actorEmail"),
                    actorRole = AdminRole.fromClaim(entry.stringOrNull("role")),
                    platform = entry.stringOrNull("platform").orEmpty(),
                    action = entry.stringOrNull("action").orEmpty(),
                    target = entry.stringOrNull("target").orEmpty(),
                    before = entry.objectOrNull("before"),
                    after = entry.objectOrNull("after"),
                    reason = entry.stringOrNull("reason"),
                    atMillis = parseIsoMillis(entry.stringOrNull("at")) ?: throw unexpectedAnswer(AUDIT_LOG),
                )
            },
            nextPageToken = answer.stringOrNull("nextPageToken"),
        )
    }

    private companion object {
        const val LIST_USERS = "listAdminUsers"
        const val SET_ROLE = "setAdminRole"
        const val AUDIT_LOG = "getAuditLog"
    }
}
