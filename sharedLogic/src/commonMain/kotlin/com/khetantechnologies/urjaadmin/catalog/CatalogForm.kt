package com.khetantechnologies.urjaadmin.catalog

import com.khetantechnologies.urjaadmin.data.parseIsoMillis
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** One catalogue record as `listCatalog` returns it. [data] holds every stored field. */
data class CatalogRecord(val id: String, val data: JsonObject) {
    private fun string(key: String) = (data[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun bool(key: String) = (data[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

    val name: String get() = string("name")?.takeIf { it.isNotBlank() } ?: id
    val published: Boolean get() = bool("published") == true
    val isSample: Boolean get() = bool("isSample") == true
    fun text(key: String): String? = string(key)

    /** Who last changed the content, and who fact-checked it (uids; URJA-App#106). */
    val contentEditedBy: String? get() = string("contentEditedBy")
    val factCheckedBy: String? get() = string("factCheckedBy")

    /** The content version `listContent` returned; a fact check is for this version (URJA-App#106). */
    val contentVersion: Int? get() = (data["contentVersion"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.toInt()

    /** A sport's scoring definition (#19), or `null` when it isn't set up. */
    val scoring: com.khetantechnologies.urjaadmin.scoring.ScoringDefinition?
        get() = com.khetantechnologies.urjaadmin.scoring.ScoringDefinition.fromJson(data["scoring"])
}

/** Why a field's value can't be sent. Each reason has one message; [args] fill it in. */
enum class FieldBlockReason(val messageKey: String) {
    REQUIRED(Strings.catalog_block_required),
    LENGTH(Strings.catalog_block_length),
    PATTERN(Strings.catalog_block_pattern),
    NOT_A_WHOLE_NUMBER(Strings.catalog_block_whole_number),
    NOT_A_NUMBER(Strings.catalog_block_number),
    OUT_OF_RANGE(Strings.catalog_block_range),
    NOT_A_CHOICE(Strings.catalog_block_choice),
    UNKNOWN_LINK(Strings.catalog_block_unknown_link),
    TOO_MANY_ITEMS(Strings.catalog_block_too_many),
    REPEATED_ITEM(Strings.catalog_block_repeated),
    NOT_HTTPS(Strings.catalog_block_https),
    BAD_INSTANT(Strings.catalog_block_instant),
    BAD_PLAYER(Strings.catalog_block_player),
    MIN_OVER_MAX(Strings.catalog_block_min_over_max),
    CLOSES_BEFORE_OPENS(Strings.catalog_block_closes_before_opens),
    BAD_ID(Strings.catalog_block_id),
    DUPLICATE_ID(Strings.catalog_block_duplicate_id),
    /** Only certain IDs exist for this collection, e.g. `current` or the four eras (#14). */
    NOT_AN_ALLOWED_ID(Strings.content_block_fixed_id),
    BAD_DAY(Strings.content_block_day),
    BAD_KEY_MOMENT(Strings.content_block_key_moment),
    ENDS_BEFORE_START(Strings.content_block_end_before_start),
    HERO_TEXT_WITH_MATCH(Strings.content_block_hero_text_with_match),
    /** A fest day isn't the calendar day after the one before it. */
    DAYS_NOT_CONSECUTIVE(Strings.content_block_days_gap),
    /** A fest day falls outside the fest's start and end dates (IST). */
    DAY_OUTSIDE_FEST(Strings.content_block_day_outside),
    /** A past edition's year must equal its ID. */
    YEAR_NOT_ID(Strings.content_block_year_id),
}

/** One parsed fest-day line. */
data class DayLine(val dayNumber: Int, val date: String, val era: String)

/** A problem with one field. [field] is the field key, or `id` for the record ID. */
data class FieldProblem(val field: String, val reason: FieldBlockReason, val args: List<String> = emptyList())

/** One parsed player line. */
data class PlayerLine(val name: String, val jerseyNo: Int?, val role: String?)

/**
 * The shared form rules for the catalogue (ticket #12). They mirror the server's parsers in
 * `catalog.ts`, so the form can explain a refusal before sending; the server stays authoritative.
 *
 * Every field is edited as text ("raw"). Booleans are `"true"`/`"false"`; lists are
 * comma-separated; players are one per line, `name | jersey | role`.
 */
object CatalogForm {
    /** The text a new record's form starts with. */
    fun defaults(kind: CatalogKind): Map<String, String> = kind.fields.associate { field ->
        field.key to when (field.key) {
            "predictionsEnabled", "checkInEnabled" -> "true"
            "published", "isSample", "registrationOpen" -> "false"
            "sortOrder" -> "0"
            else -> ""
        }
    }

    /** A stored record as form text. */
    fun toRaw(kind: CatalogKind, record: CatalogRecord): Map<String, String> = kind.fields.associate { field ->
        field.key to rawOf(field, valueAt(record.data, field.key))
    }

    private fun valueAt(data: JsonObject, key: String): JsonElement? {
        val parts = key.split('.')
        var current: JsonElement? = data
        for (part in parts) current = (current as? JsonObject)?.get(part)
        return current
    }

    private fun rawOf(field: CatalogField, value: JsonElement?): String {
        if (value == null || value is JsonNull) return when (field.type) {
            FieldType.BOOLEAN -> "false"
            else -> ""
        }
        return when (field.type) {
            FieldType.TEXT_LIST, FieldType.LINK_LIST ->
                (value as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.joinToString(", ").orEmpty()
            FieldType.PLAYERS -> (value as? JsonArray)?.mapNotNull { player ->
                val obj = player as? JsonObject ?: return@mapNotNull null
                val name = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val jersey = (obj["jerseyNo"] as? JsonPrimitive)?.longOrNull
                val role = (obj["role"] as? JsonPrimitive)?.contentOrNull
                listOfNotNull(name, jersey?.toString() ?: if (role != null) "" else null, role).joinToString(" | ")
            }?.joinToString("\n").orEmpty()
            FieldType.DAYS -> (value as? JsonArray)?.mapNotNull { day ->
                val obj = day as? JsonObject ?: return@mapNotNull null
                listOf("dayNumber", "date", "era").joinToString(" | ") { (obj[it] as? JsonPrimitive)?.contentOrNull.orEmpty() }
            }?.joinToString("\n").orEmpty()
            FieldType.KEY_MOMENTS -> (value as? JsonArray)?.mapNotNull { moment ->
                val obj = moment as? JsonObject ?: return@mapNotNull null
                listOf("label", "iconKey").joinToString(" | ") { (obj[it] as? JsonPrimitive)?.contentOrNull.orEmpty() }
            }?.joinToString("\n").orEmpty()
            FieldType.WHOLE_NUMBER -> (value as? JsonPrimitive)?.let { it.longOrNull?.toString() ?: it.contentOrNull }.orEmpty()
            FieldType.DECIMAL -> (value as? JsonPrimitive)?.contentOrNull.orEmpty()
            // Stored as UTC; shown and edited in IST (spec §3.6, §12).
            FieldType.INSTANT -> (value as? JsonPrimitive)?.contentOrNull?.let { text -> parseIsoMillis(text)?.let(IstTime::formatEntry) ?: text }.orEmpty()
            else -> (value as? JsonPrimitive)?.contentOrNull.orEmpty()
        }
    }

    /**
     * Epoch milliseconds of a date-time field's text: `2027-02-19 09:00` read as IST, or a full
     * ISO-8601 value with a zone. `null` when it is neither.
     */
    fun instantMillis(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return IstTime.parseEntry(value)
            ?: value.takeIf { CatalogSchema.INSTANT_PATTERN.matches(it) }?.let(::parseIsoMillis)
    }

    /** Comma-separated items, trimmed, empty ones dropped. */
    fun items(raw: String, lowercase: Boolean = false): List<String> =
        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { if (lowercase) it.lowercase() else it }

    private val DATE = Regex("""^\d{4}-\d{2}-\d{2}$""")

    /** Fest-day lines (`1 | 2027-02-18 | AADI`); `null` for a line that can't be read. */
    fun days(raw: String): List<DayLine?> = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        val parts = line.split('|').map { it.trim() }
        if (parts.size != 3) return@map null
        val number = parts[0].toIntOrNull()?.takeIf { it in 1..30 } ?: return@map null
        val era = parts[2].uppercase().takeIf { it in CatalogSchema.ERAS } ?: return@map null
        if (!DATE.matches(parts[1]) || dayIndexOf(parts[1]) == null) return@map null
        DayLine(number, parts[1], era)
    }

    /** The IST calendar day of a `YYYY-MM-DD` date, or `null` when it isn't a real date. */
    fun dayIndexOf(date: String): Long? {
        val millis = IstTime.parseEntry("$date 00:00") ?: return null
        // Rejects dates the parser rolls over, such as 2027-02-30.
        return if (IstTime.formatEntry(millis).startsWith(date)) IstTime.dayIndex(millis) else null
    }

    /** Key-moment lines (`Torch relay | torch`); `null` for a line that can't be read. */
    fun keyMoments(raw: String): List<Pair<String, String>?> = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        val parts = line.split('|').map { it.trim() }
        if (parts.size != 2 || parts[0].length !in 1..16 || !Regex("^[a-z0-9_-]{1,40}$").matches(parts[1])) return@map null
        parts[0] to parts[1]
    }

    /** Player lines; `null` for a line that can't be read. */
    fun players(raw: String): List<PlayerLine?> = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        val parts = line.split('|').map { it.trim() }
        if (parts.size > 3) return@map null
        val name = parts[0]
        val jerseyText = parts.getOrNull(1).orEmpty()
        val jersey = if (jerseyText.isEmpty()) null else jerseyText.toIntOrNull() ?: return@map null
        val role = parts.getOrNull(2)?.takeIf { it.isNotEmpty() }
        if (name.length !in 1..60 || (jersey != null && jersey !in 0..999) || (role != null && role.length !in 1..30)) return@map null
        PlayerLine(name, jersey, role)
    }

    /**
     * Every problem with the form, empty when it can be sent. [known] lists the IDs of each kind,
     * so a link to a record that doesn't exist is caught before the server refuses it. For a new
     * record, [id] must be a valid, unused ID. [existingId] is the ID of the record being edited,
     * for rules that compare a field with the ID.
     */
    fun validate(
        kind: CatalogKind,
        raw: Map<String, String>,
        known: Map<CatalogKind, Set<String>>,
        id: String? = null,
        existingId: String? = null,
    ): List<FieldProblem> = buildList {
        if (id != null) {
            val allowed = kind.fixedIds
            if (allowed != null && id !in allowed) add(FieldProblem("id", FieldBlockReason.NOT_AN_ALLOWED_ID, listOf(allowed.joinToString(", "))))
            else if (!CatalogSchema.ID_PATTERN.matches(id)) add(FieldProblem("id", FieldBlockReason.BAD_ID))
            else if (id in known[kind].orEmpty()) add(FieldProblem("id", FieldBlockReason.DUPLICATE_ID))
        }
        kind.fields.forEach { field -> fieldProblem(field, raw[field.key].orEmpty(), known)?.let(::add) }
        // Cross-field rules from the server.
        if (kind == CatalogKind.FEST_CONFIG) {
            val start = instantMillis(raw["festStartAt"])
            val end = instantMillis(raw["festEndAt"])
            if (start != null && end != null && end <= start) add(FieldProblem("festEndAt", FieldBlockReason.ENDS_BEFORE_START))
            // Each day is the calendar day after the one before, inside the fest window (IST).
            val days = days(raw["days"].orEmpty())
            if (none { it.field == "days" } && days.isNotEmpty() && days.all { it != null }) {
                val dayIndexes = days.map { dayIndexOf(it!!.date)!! }
                val gap = (1 until dayIndexes.size).firstOrNull { dayIndexes[it] != dayIndexes[it - 1] + 1 }
                val outside = if (start != null && end != null && end > start) {
                    dayIndexes.indexOfFirst { it < IstTime.dayIndex(start) || it > IstTime.dayIndex(end) }.takeIf { it >= 0 }
                } else {
                    null
                }
                when {
                    gap != null -> add(FieldProblem("days", FieldBlockReason.DAYS_NOT_CONSECUTIVE, listOf((gap + 1).toString())))
                    outside != null -> add(FieldProblem("days", FieldBlockReason.DAY_OUTSIDE_FEST, listOf((outside + 1).toString())))
                }
            }
        }
        if (kind == CatalogKind.PAST_EDITIONS) {
            val recordId = (id ?: existingId)?.trim()
            val year = raw["year"]?.trim()
            if (!recordId.isNullOrEmpty() && !year.isNullOrEmpty() && none { it.field == "year" } && year != recordId) {
                add(FieldProblem("year", FieldBlockReason.YEAR_NOT_ID, listOf(recordId)))
            }
        }
        if (kind == CatalogKind.ERA_CONTENT && !raw["heroMatchId"].isNullOrBlank()) {
            listOf("heroVenueText", "heroKickoffText").filter { !raw[it].isNullOrBlank() }.forEach {
                add(FieldProblem(it, FieldBlockReason.HERO_TEXT_WITH_MATCH))
            }
        }
        if (kind == CatalogKind.EVENTS) {
            val min = raw["minTeamSize"]?.trim()?.toIntOrNull()
            val max = raw["maxTeamSize"]?.trim()?.toIntOrNull()
            if (min != null && max != null && min > max && none { it.field == "maxTeamSize" }) {
                add(FieldProblem("maxTeamSize", FieldBlockReason.MIN_OVER_MAX))
            }
            val opens = instantMillis(raw["registrationOpensAt"])
            val closes = instantMillis(raw["registrationClosesAt"])
            if (opens != null && closes != null && closes <= opens) {
                add(FieldProblem("registrationClosesAt", FieldBlockReason.CLOSES_BEFORE_OPENS))
            }
        }
    }

    /** The problem with one field's text, or `null`. */
    fun fieldProblem(field: CatalogField, raw: String, known: Map<CatalogKind, Set<String>>): FieldProblem? {
        val value = raw.trim()
        fun problem(reason: FieldBlockReason, vararg args: Any?) = FieldProblem(field.key, reason, args.map { it.toString() })
        if (value.isEmpty()) return if (field.required) problem(FieldBlockReason.REQUIRED) else null
        val min = field.min
        val max = field.max
        return when (field.type) {
            FieldType.TEXT, FieldType.LONG_TEXT -> when {
                min != null && max != null && value.length !in min.toInt()..max.toInt() -> problem(FieldBlockReason.LENGTH, min.toInt(), max.toInt())
                field.pattern != null && !field.pattern.matches(value) -> FieldProblem(field.key, FieldBlockReason.PATTERN, listOfNotNull(field.patternHintKey))
                else -> null
            }
            FieldType.WHOLE_NUMBER -> {
                val number = value.toLongOrNull() ?: return problem(FieldBlockReason.NOT_A_WHOLE_NUMBER)
                if (min != null && max != null && (number < min || number > max)) problem(FieldBlockReason.OUT_OF_RANGE, min.toLong(), max.toLong()) else null
            }
            FieldType.DECIMAL -> {
                val number = value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return problem(FieldBlockReason.NOT_A_NUMBER)
                if (min != null && max != null && (number < min || number > max)) problem(FieldBlockReason.OUT_OF_RANGE, min.toLong(), max.toLong()) else null
            }
            FieldType.BOOLEAN -> null
            FieldType.CHOICE -> if (value in field.choices) null else problem(FieldBlockReason.NOT_A_CHOICE)
            FieldType.LINK -> when {
                !CatalogSchema.ID_PATTERN.matches(value) -> problem(FieldBlockReason.BAD_ID)
                field.link != null && value !in known[field.link].orEmpty() -> problem(FieldBlockReason.UNKNOWN_LINK, value)
                else -> null
            }
            FieldType.TEXT_LIST, FieldType.LINK_LIST -> {
                val list = items(value, field.lowercase)
                when {
                    max != null && list.size > max -> problem(FieldBlockReason.TOO_MANY_ITEMS, max.toInt())
                    field.unique && list.toSet().size != list.size -> problem(FieldBlockReason.REPEATED_ITEM)
                    field.type == FieldType.LINK_LIST -> list.firstOrNull { it !in known[field.link].orEmpty() }
                        ?.let { problem(FieldBlockReason.UNKNOWN_LINK, it) }
                    else -> {
                        val shortest = min?.toInt() ?: 1
                        val longest = field.itemMaxLength ?: Int.MAX_VALUE
                        val bad = list.firstOrNull { it.length !in shortest..longest || (field.pattern != null && !field.pattern.matches(it)) }
                        when {
                            bad == null -> null
                            field.pattern != null -> FieldProblem(field.key, FieldBlockReason.PATTERN, listOfNotNull(field.patternHintKey))
                            else -> problem(FieldBlockReason.LENGTH, shortest, longest)
                        }
                    }
                }
            }
            FieldType.URL -> if (value.length <= 500 && Regex("^https://[^\\s/$.?#][^\\s]*$", RegexOption.IGNORE_CASE).matches(value)) null else problem(FieldBlockReason.NOT_HTTPS)
            FieldType.INSTANT -> if (instantMillis(value) != null) null else problem(FieldBlockReason.BAD_INSTANT)
            FieldType.DAYS -> {
                val lines = days(value)
                when {
                    max != null && lines.size > max -> problem(FieldBlockReason.TOO_MANY_ITEMS, max.toInt())
                    lines.any { it == null } -> problem(FieldBlockReason.BAD_DAY, lines.indexOfFirst { it == null } + 1)
                    lines.filterNotNull().mapIndexed { i, d -> d.dayNumber == i + 1 }.contains(false) -> problem(FieldBlockReason.BAD_DAY, 1)
                    else -> null
                }
            }
            FieldType.KEY_MOMENTS -> {
                val lines = keyMoments(value)
                when {
                    max != null && lines.size > max -> problem(FieldBlockReason.TOO_MANY_ITEMS, max.toInt())
                    lines.any { it == null } -> problem(FieldBlockReason.BAD_KEY_MOMENT, lines.indexOfFirst { it == null } + 1)
                    else -> null
                }
            }
            FieldType.PLAYERS -> {
                val lines = players(value)
                when {
                    max != null && lines.size > max -> problem(FieldBlockReason.TOO_MANY_ITEMS, max.toInt())
                    lines.any { it == null } -> problem(FieldBlockReason.BAD_PLAYER, lines.indexOfFirst { it == null } + 1)
                    else -> null
                }
            }
        }
    }

    /** The value sent for one field's text. Empty optional fields are `null` (cleared). */
    private fun valueOf(field: CatalogField, raw: String): JsonElement {
        val value = raw.trim()
        if (value.isEmpty()) return when (field.type) {
            FieldType.BOOLEAN -> JsonPrimitive(false)
            FieldType.TEXT, FieldType.LONG_TEXT -> if (field.nullable) JsonNull else JsonPrimitive("")
            FieldType.TEXT_LIST, FieldType.LINK_LIST, FieldType.PLAYERS, FieldType.DAYS, FieldType.KEY_MOMENTS -> JsonArray(emptyList())
            else -> JsonNull
        }
        return when (field.type) {
            FieldType.TEXT, FieldType.LONG_TEXT, FieldType.CHOICE, FieldType.LINK, FieldType.URL -> JsonPrimitive(value)
            FieldType.INSTANT -> instantMillis(value)?.let { JsonPrimitive(IstTime.isoAtIst(it)) } ?: JsonPrimitive(value)
            FieldType.WHOLE_NUMBER -> JsonPrimitive(value.toLong())
            FieldType.DECIMAL -> JsonPrimitive(value.toDouble())
            FieldType.BOOLEAN -> JsonPrimitive(value == "true")
            FieldType.TEXT_LIST, FieldType.LINK_LIST -> JsonArray(items(value, field.lowercase).map(::JsonPrimitive))
            FieldType.DAYS -> JsonArray(days(value).filterNotNull().map { day ->
                buildJsonObject {
                    put("dayNumber", JsonPrimitive(day.dayNumber))
                    put("date", JsonPrimitive(day.date))
                    put("era", JsonPrimitive(day.era))
                }
            })
            FieldType.KEY_MOMENTS -> JsonArray(keyMoments(value).filterNotNull().map { (label, icon) ->
                buildJsonObject {
                    put("label", JsonPrimitive(label))
                    put("iconKey", JsonPrimitive(icon))
                }
            })
            FieldType.PLAYERS -> JsonArray(players(value).filterNotNull().map { player ->
                buildJsonObject {
                    put("name", JsonPrimitive(player.name))
                    player.jerseyNo?.let { put("jerseyNo", JsonPrimitive(it)) }
                    player.role?.let { put("role", JsonPrimitive(it)) }
                }
            })
        }
    }

    /**
     * All field values for [raw]. Dotted fields (`eligibility.gender`, `minAppVersion.ios`) are folded
     * into one object per prefix, which is `null` when all its parts are empty.
     */
    private fun values(kind: CatalogKind, raw: Map<String, String>): Map<String, JsonElement> {
        val result = linkedMapOf<String, JsonElement>()
        val nested = linkedMapOf<String, LinkedHashMap<String, JsonElement>>()
        kind.fields.forEach { field ->
            val value = valueOf(field, raw[field.key].orEmpty())
            val dot = field.key.indexOf('.')
            if (dot > 0) {
                val parts = nested.getOrPut(field.key.substring(0, dot)) { linkedMapOf() }
                if (value !is JsonNull && !(value is JsonArray && value.isEmpty()) && !(value is JsonPrimitive && value.isString && value.content.isEmpty())) {
                    parts[field.key.substring(dot + 1)] = value
                }
            } else {
                result[field.key] = value
            }
        }
        nested.forEach { (key, parts) -> result[key] = if (parts.isEmpty()) JsonNull else JsonObject(parts) }
        return result
    }

    /**
     * What to send. A new record sends every field that has a value (empty optional fields take
     * the server's defaults). An edit sends only the fields that changed since [original]; an
     * edit that changes nothing sends nothing beyond `id`.
     */
    fun payload(kind: CatalogKind, raw: Map<String, String>, original: Map<String, String>?): Map<String, JsonElement> {
        val now = values(kind, raw)
        if (original == null) return now.filterValues { it !is JsonNull && !(it is JsonArray && it.isEmpty()) }
        val before = values(kind, original)
        return now.filter { (key, value) -> before[key] != value }
    }
}
