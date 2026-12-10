package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.model.AdminBonusQuestion
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Maps the `getAdminMatches` (or `getMatches`) result (`{ matches: [...] }`) to [AdminMatch]es.
 *
 * Tolerant by design: missing or mistyped fields take their defaults, and entries without an `id`
 * are skipped. The server already validates every document (`readMatch`), so this only guards the
 * app against shape drift. Returns `null` when the result has no `matches` array at all.
 */
fun parseMatches(result: JsonElement): List<AdminMatch>? {
    val array = (result as? JsonObject)?.get("matches") as? JsonArray ?: return null
    return array.mapNotNull { (it as? JsonObject)?.toAdminMatch() }
}

internal fun JsonObject.toAdminMatch(): AdminMatch? {
    val id = string("id")?.takeIf { it.isNotBlank() } ?: return null
    return AdminMatch(
        id = id,
        sport = string("sport").orEmpty(),
        stage = string("stage").orEmpty(),
        dayNumber = int("dayNumber") ?: 0,
        dayLabel = string("dayLabel").orEmpty(),
        startTimeLabel = string("startTimeLabel").orEmpty(),
        countdownLabel = string("countdownLabel").orEmpty(),
        clockOrDetail = string("clockOrDetail").orEmpty(),
        venueId = string("venueId").orEmpty(),
        venueName = string("venueName").orEmpty(),
        teamA = string("teamA").orEmpty(),
        teamAShort = string("teamAShort").orEmpty(),
        teamB = string("teamB").orEmpty(),
        teamBShort = string("teamBShort").orEmpty(),
        scoreA = string("scoreA").orEmpty(),
        scoreB = string("scoreB").orEmpty(),
        status = MatchStatus.fromWire(string("status")),
        isStreamed = (get("isStreamed") as? JsonPrimitive)?.booleanOrNull ?: false,
        streamChannel = string("streamChannel").orEmpty(),
        streamViewers = int("streamViewers") ?: 0,
        bonusQuestions = (get("bonusQuestions") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.toBonusQuestion() }
            .orEmpty(),
        lockedAtLabel = string("lockedAtLabel"),
        officialWinner = string("officialWinner"),
        officialBonusAnswers = (get("officialBonusAnswers") as? JsonObject)
            ?.mapNotNull { (key, value) -> value.asString()?.let { key to it } }
            ?.toMap()
            .orEmpty(),
        kickoffAtMillis = long("kickoffAt")?.takeIf { it > 0 },
        sportId = get("sportId")?.asString()?.takeIf { it.isNotBlank() },
        // `getMatches` returns only published fixtures and no flag; `getAdminMatches` adds drafts.
        published = (get("published") as? JsonPrimitive)?.booleanOrNull ?: true,
        eventId = string("eventId"),
        teamAId = string("teamAId"),
        teamBId = string("teamBId"),
        durationMinutes = int("durationMinutes"),
        isSample = (get("isSample") as? JsonPrimitive)?.booleanOrNull ?: false,
    )
}

private fun JsonObject.toBonusQuestion(): AdminBonusQuestion = AdminBonusQuestion(
    id = string("id").orEmpty(),
    kind = string("kind").orEmpty(),
    prompt = string("prompt").orEmpty(),
    pointsReward = int("pointsReward") ?: 0,
    options = (get("options") as? JsonArray)?.mapNotNull { it.asString() }.orEmpty(),
    officialAnswer = string("officialAnswer"),
)

private fun JsonElement.asString(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.string(key: String): String? = get(key)?.asString()

private fun JsonObject.long(key: String): Long? {
    val primitive = get(key) as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.longOrNull ?: primitive.doubleOrNull?.takeIf { it % 1.0 == 0.0 }?.toLong()
}

private fun JsonObject.int(key: String): Int? =
    long(key)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
