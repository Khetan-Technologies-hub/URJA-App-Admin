package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.booleanOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.stringOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject

/**
 * Asks the server for this account's admin access when its token has none (#20, #40). A coordinator
 * assigned before their first sign-in is pending; the backend applies that assignment on sign-up
 * in a trigger, which can finish after the first token was issued. `getMyAdminProfile` applies it
 * at once (URJA-App#114).
 */
fun interface PendingAccessCheck {
    /** `true` when the server says the account now has a role, so a fresh token will carry it. */
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun hasAccessNow(): Boolean
}

/** [PendingAccessCheck] through the `getMyAdminProfile` callable (any signed-in account). */
class CallableAdminProfile(private val callables: FirebaseCallableClient?) : PendingAccessCheck {
    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun hasAccessNow(): Boolean {
        val answer = callables.callAdmin(FUNCTION, JsonObject(emptyMap())) as? JsonObject ?: return false
        return answer.booleanOrNull("applied") == true || answer.stringOrNull("role") != null
    }

    private companion object {
        const val FUNCTION = "getMyAdminProfile"
    }
}
