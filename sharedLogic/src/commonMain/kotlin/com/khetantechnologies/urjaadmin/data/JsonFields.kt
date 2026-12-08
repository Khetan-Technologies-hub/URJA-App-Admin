package com.khetantechnologies.urjaadmin.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Small readers for callable answers. Each returns `null` for a missing or mistyped field. */
fun JsonObject.stringOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

fun JsonObject.booleanOrNull(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

fun JsonObject.longOrNull(key: String): Long? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

fun JsonObject.doubleOrNull(key: String): Double? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray

/** Epoch milliseconds of an ISO-8601 timestamp string, as the admin callables return them. */
@OptIn(ExperimentalTime::class)
fun parseIsoMillis(value: String?): Long? = value?.let {
    try {
        Instant.parse(it).toEpochMilliseconds()
    } catch (exception: IllegalArgumentException) {
        null
    }
}

/** Short, human-readable text for a JSON value, for audit before/after lines. */
fun JsonElement?.displayText(): String = when (this) {
    null, JsonNull -> "—"
    is JsonPrimitive -> contentOrNull ?: "—"
    is JsonArray -> joinToString(prefix = "[", postfix = "]") { it.displayText() }
    is JsonObject -> entries.joinToString(prefix = "{", postfix = "}") { (key, value) -> "$key: ${value.displayText()}" }
}
