package com.khetantechnologies.urjaadmin.roles

import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.data.displayText
import kotlinx.serialization.json.JsonObject

/** One `adminUsers` record as `listAdminUsers` returns it (specification §4.3). */
data class AdminUser(
    val uid: String,
    val email: String,
    /** `null` once revoked, or when the stored role is not one this app knows. */
    val role: AdminRole?,
    val active: Boolean,
    val grantedAtMillis: Long? = null,
    val revokedAtMillis: Long? = null,
)

/** The server's answer to `setAdminRole`. [changed] is false when the account already had [role]. */
data class RoleChangeResult(val uid: String, val role: AdminRole?, val changed: Boolean)

/** One `adminAuditLog` entry (specification §5.20). `before`/`after` are already redacted by the server. */
data class AuditEntry(
    val id: String,
    val actorUid: String,
    val actorEmail: String?,
    val actorRole: AdminRole?,
    val platform: String,
    val action: String,
    val target: String,
    val before: JsonObject?,
    val after: JsonObject?,
    val reason: String?,
    val atMillis: Long,
)

data class AuditPage(val entries: List<AuditEntry>, val nextPageToken: String?)

/** One field that differs between an entry's `before` and `after`, as display text ("—" when absent). */
data class FieldChange(val field: String, val before: String, val after: String)

/** The fields an audit entry changed, in a stable order. Unchanged fields are left out. */
fun AuditEntry.changes(): List<FieldChange> {
    val keys = (before?.keys.orEmpty() + after?.keys.orEmpty()).distinct().sorted()
    return keys.mapNotNull { key ->
        val old = before?.get(key)
        val new = after?.get(key)
        if (old == new) null else FieldChange(key, old.displayText(), new.displayText())
    }
}
