package com.khetantechnologies.urjaadmin.roles

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.AdminRole

/** Why a role change can't be sent. The screen and [RolesStore] use the same rule. */
enum class RoleChangeBlockReason(val messageKey: String) {
    NOT_OWNER(Strings.roles_block_not_owner),
    EMAIL_EMPTY(Strings.roles_block_email_empty),
    EMAIL_INVALID(Strings.roles_block_email_invalid),
    REASON_TOO_LONG(Strings.roles_block_reason_too_long),
    /** The server refuses an owner removing or lowering their own role (§4.3). */
    SELF_DEMOTION(Strings.roles_block_self_demotion),
}

const val ROLE_REASON_MAX = 500
private const val EMAIL_MAX = 254
private val EMAIL = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")

/** The email as the server stores it: trimmed and lower-case. */
fun normaliseEmail(email: String): String = email.trim().lowercase()

/** The field-level problem with [email], if any. Mirrors the server's `parseEmail`. */
fun emailBlock(email: String): RoleChangeBlockReason? {
    val value = normaliseEmail(email)
    return when {
        value.isEmpty() -> RoleChangeBlockReason.EMAIL_EMPTY
        value.length > EMAIL_MAX || !EMAIL.matches(value) -> RoleChangeBlockReason.EMAIL_INVALID
        else -> null
    }
}

/**
 * Roles the Roles page offers: what `setAdminRole` grants since URJA-App#156. Coordinators and match
 * organisers are made per sport and per match, and the all-sports organiser role is retired.
 */
val grantableRoles: List<AdminRole> = listOf(AdminRole.OWNER, AdminRole.DESK, AdminRole.VIEWER)

/**
 * Every reason the change can't be sent, empty when it can. [newRole] `null` means revoke.
 * [actorEmail] is the signed-in owner's email, used to stop self-demotion before the server does.
 */
fun validateRoleChange(
    actorRole: AdminRole?,
    actorEmail: String?,
    email: String,
    newRole: AdminRole?,
    reason: String,
): List<RoleChangeBlockReason> = buildList {
    if (actorRole != AdminRole.OWNER) add(RoleChangeBlockReason.NOT_OWNER)
    emailBlock(email)?.let(::add)
    if (reason.length > ROLE_REASON_MAX) add(RoleChangeBlockReason.REASON_TOO_LONG)
    val self = actorEmail != null && normaliseEmail(actorEmail) == normaliseEmail(email)
    if (self && newRole != AdminRole.OWNER) add(RoleChangeBlockReason.SELF_DEMOTION)
}
