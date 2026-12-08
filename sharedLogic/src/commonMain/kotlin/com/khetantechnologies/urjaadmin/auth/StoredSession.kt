package com.khetantechnologies.urjaadmin.auth

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * What survives an app restart, kept in [SecureTokenStore]. It holds the refresh token and the
 * last known claims, not the ID token: a session is always refreshed on restore, and the record
 * stays small enough for every platform credential store.
 */
internal data class StoredSession(
    val refreshToken: String,
    val claims: AdminClaims,
) {
    fun encode(): String = buildJsonObject {
        put("v", 1)
        put("refreshToken", refreshToken)
        put("uid", claims.userId)
        claims.email?.let { put("email", it) }
        claims.displayName?.let { put("name", it) }
        put("organizer", claims.organizer)
        claims.roleClaim?.let { put("role", it) }
    }.toString()

    companion object {
        /** Returns `null` for anything that is not a readable session record. */
        fun decode(value: String): StoredSession? {
            val json = try {
                authJson.parseToJsonElement(value) as? JsonObject
            } catch (exception: IllegalArgumentException) {
                null
            } ?: return null
            fun string(key: String) = (json[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            val refreshToken = string("refreshToken")?.takeIf { it.isNotBlank() } ?: return null
            val userId = string("uid")?.takeIf { it.isNotBlank() } ?: return null
            return StoredSession(
                refreshToken = refreshToken,
                claims = AdminClaims(
                    userId = userId,
                    email = string("email"),
                    displayName = string("name"),
                    organizer = (json["organizer"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
                    roleClaim = string("role"),
                ),
            )
        }
    }
}
