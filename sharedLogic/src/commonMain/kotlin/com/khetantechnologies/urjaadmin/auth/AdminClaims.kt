package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlin.io.encoding.Base64

/**
 * The claims URJA Admin reads from a Firebase ID token (specification §4.1–4.2).
 *
 * The app decodes the token only to decide what to show. It never verifies the signature: the
 * callable Functions verify every token and remain the authorization boundary.
 */
data class AdminClaims(
    val userId: String,
    val email: String? = null,
    val displayName: String? = null,
    /** The existing boolean `organizer` claim that `publishMatchUpdate` checks today. */
    val organizer: Boolean = false,
    /** The proposed `role` claim (backend ticket URJA-App#95); may be absent or unknown. */
    val roleClaim: String? = null,
    /** The `sportIds` claim: sports a coordinator coordinates or a match organiser is assigned to (URJA-App#156, #40). */
    val sportIds: List<String> = emptyList(),
)

/**
 * Decides the admin role for a set of claims:
 * - a known `role` claim wins;
 * - otherwise `organizer: true` means [AdminRole.ORGANISER] (Product Owner decision for #5,
 *   until every admin account carries a `role` claim);
 * - otherwise there is no admin role, and the app shows access denied.
 */
fun resolveAdminRole(claims: AdminClaims): AdminRole? =
    AdminRole.fromClaim(claims.roleClaim)
        ?: if (claims.organizer) AdminRole.ORGANISER else null

fun AdminClaims.toUserSession(): UserSession = UserSession(
    userId = userId,
    email = email,
    displayName = displayName,
    role = resolveAdminRole(this),
    assignedSportIds = sportIds,
)

/** Reads [AdminClaims] from the payload of a Firebase ID token. */
object IdTokenClaims {
    private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    /** Returns `null` if [idToken] is not a well-formed JWT with a subject. */
    fun decode(idToken: String): AdminClaims? {
        val parts = idToken.split('.')
        if (parts.size != 3) return null
        val payload = try {
            val bytes = base64.decode(parts[1])
            authJson.parseToJsonElement(bytes.decodeToString()) as? JsonObject
        } catch (exception: IllegalArgumentException) {
            null
        } ?: return null

        val userId = payload.string("user_id") ?: payload.string("sub") ?: return null
        return AdminClaims(
            userId = userId,
            email = payload.string("email"),
            displayName = payload.string("name"),
            organizer = (payload["organizer"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
            roleClaim = payload.string("role"),
            sportIds = (payload["sportIds"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }
                .orEmpty(),
        )
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}
