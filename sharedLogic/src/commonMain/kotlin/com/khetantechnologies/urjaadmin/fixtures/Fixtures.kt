package com.khetantechnologies.urjaadmin.fixtures

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.arrayOrNull
import com.khetantechnologies.urjaadmin.data.booleanOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.objectOrNull
import com.khetantechnologies.urjaadmin.data.stringOrNull
import com.khetantechnologies.urjaadmin.data.unexpectedAnswer
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** A bonus question as edited: options are one per line. */
data class BonusDraft(
    val id: String = "",
    val kind: String = "WINNING_MARGIN",
    val prompt: String = "",
    val reward: String = "150",
    val options: String = "",
)

/**
 * A fixture as the form edits it (ticket #11, spec §5.9). Kickoff is entered in IST as
 * `YYYY-MM-DD` and `HH:mm`; the server derives every label.
 */
data class FixtureDraft(
    val id: String = "m_",
    val eventId: String = "",
    val teamAId: String = "",
    val teamBId: String = "",
    val venueId: String = "",
    val dayNumber: String = "1",
    val date: String = "",
    val time: String = "",
    val durationMinutes: String = "120",
    val stage: String = "",
    val isStreamed: Boolean = false,
    val streamChannel: String = "",
    val published: Boolean = false,
    val bonusQuestions: List<BonusDraft> = emptyList(),
) {
    /** `2027-02-18T19:30:00+05:30` (IST, built by [IstTime]), or `null` when the date or time can't be read. */
    val kickoffIso: String?
        get() = if (DATE.matches(date.trim()) && TIME.matches(time.trim())) IstTime.isoAt(date, time) else null

    /** The kick-off as the form shows it (`Wed 11 Dec · 04:30 PM`), or `null` until both parts are valid. */
    val kickoffLabel: String? get() = IstTime.kickoffParts(date, time)?.let { (day, clock) -> day + LocalizationRegistry.t(Strings.list_separator) + clock }

    /** The kick-off for the form field: the full label, or the day alone while the time is still to pick; `null` when empty. */
    val kickoffDisplay: String?
        get() = kickoffLabel ?: dateDay?.let { IstTime.formatWeekdayDate(it * PICKER_DAY_MS) }
            ?.let { LocalizationRegistry.t(Strings.schedule_time_missing, it) }

    /** The IST day picked (days since 1 Jan 1970), for a date picker; `null` when [date] isn't a real date. */
    val dateDay: Long? get() = IstTime.dayOfIsoDate(date.trim())

    /** Hour (0-23) and minute of [time], for a time picker; `null` when [time] isn't `HH:mm`. */
    val hour: Int? get() = time.trim().takeIf { TIME.matches(it) }?.substring(0, 2)?.toInt()
    val minute: Int? get() = time.trim().takeIf { TIME.matches(it) }?.substring(3, 5)?.toInt()

    /** Picks the IST day from a date picker's epoch day; the form never formats a date itself. */
    fun withDay(epochDay: Long) = copy(date = IstTime.isoDateOfDay(epochDay))

    /** The date picker's selection for [date]: UTC midnight of the same calendar day, whatever the device zone. */
    val pickerMillis: Long? get() = dateDay?.times(PICKER_DAY_MS)

    /** Picks the day from a date picker's UTC-midnight selection (see [pickerMillis]). */
    fun withPickedMillis(utcMillis: Long) = withDay(utcMillis.floorDiv(PICKER_DAY_MS))

    /** Where a time picker starts: the kick-off set, else 09:00. */
    val pickerHour: Int get() = hour ?: 9
    val pickerMinute: Int get() = minute ?: 0

    /** Picks the IST clock time from a time picker. */
    fun withTime(hour: Int, minute: Int) = copy(time = IstTime.clock24Of(hour, minute))

    /** The form as text, so it survives rotation and process death ([decode] reads it back). */
    fun encode(): String = buildJsonObject {
        put("id", id); put("eventId", eventId); put("teamAId", teamAId); put("teamBId", teamBId)
        put("venueId", venueId); put("dayNumber", dayNumber); put("date", date); put("time", time)
        put("durationMinutes", durationMinutes); put("stage", stage); put("isStreamed", isStreamed)
        put("streamChannel", streamChannel); put("published", published)
        put("bonusQuestions", JsonArray(bonusQuestions.map { q ->
            buildJsonObject { put("id", q.id); put("kind", q.kind); put("prompt", q.prompt); put("reward", q.reward); put("options", q.options) }
        }))
    }.toString()

    companion object {
        /** Reads [encode]'s text; `null` when it isn't a saved form. */
        fun decode(text: String): FixtureDraft? {
            val o = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
            fun t(obj: JsonObject, key: String) = obj.stringOrNull(key).orEmpty()
            fun b(key: String) = o.booleanOrNull(key) ?: false
            return FixtureDraft(
                id = t(o, "id"), eventId = t(o, "eventId"), teamAId = t(o, "teamAId"), teamBId = t(o, "teamBId"),
                venueId = t(o, "venueId"), dayNumber = t(o, "dayNumber"), date = t(o, "date"), time = t(o, "time"),
                durationMinutes = t(o, "durationMinutes"), stage = t(o, "stage"), isStreamed = b("isStreamed"),
                streamChannel = t(o, "streamChannel"), published = b("published"),
                bonusQuestions = o.arrayOrNull("bonusQuestions").orEmpty().mapNotNull { it as? JsonObject }.map { q ->
                    BonusDraft(t(q, "id"), t(q, "kind"), t(q, "prompt"), t(q, "reward"), t(q, "options"))
                },
            )
        }

        private const val PICKER_DAY_MS = 86_400_000L
        internal val DATE = Regex("""^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$""")
        internal val TIME = Regex("""^([01]\d|2[0-3]):[0-5]\d$""")

        /** The form for an existing fixture. Kickoff is shown in IST whatever the device's zone. */
        fun from(match: AdminMatch): FixtureDraft {
            val kickoff = match.kickoffAtMillis
            return FixtureDraft(
                id = match.id,
                eventId = match.eventId.orEmpty(),
                teamAId = match.teamAId.orEmpty(),
                teamBId = match.teamBId.orEmpty(),
                venueId = match.venueId,
                dayNumber = match.dayNumber.toString(),
                date = kickoff?.let(IstTime::isoDate).orEmpty(),
                time = kickoff?.let(IstTime::clock24).orEmpty(),
                durationMinutes = (match.durationMinutes ?: 120).toString(),
                stage = match.stage,
                isStreamed = match.isStreamed,
                streamChannel = match.streamChannel,
                published = match.published,
                bonusQuestions = match.bonusQuestions.map { BonusDraft(it.id, it.kind, it.prompt, it.pointsReward.toString(), it.options.joinToString("\n")) },
            )
        }
    }
}

/** Why a fixture can't be sent. Server refusals with a `details.reason` map to the same messages. */
enum class FixtureBlockReason(val messageKey: String) {
    REQUIRED(Strings.fixture_block_required),
    BAD_ID(Strings.fixture_block_id),
    DUPLICATE_ID(Strings.fixture_block_duplicate_id),
    SAME_TEAM(Strings.fixture_block_same_team),
    TEAM_NOT_IN_EVENT(Strings.fixture_block_team_not_in_event),
    UNKNOWN_LINK(Strings.fixture_block_unknown_link),
    BAD_DAY(Strings.fixture_block_day),
    BAD_DATE(Strings.fixture_block_date),
    BAD_TIME(Strings.fixture_block_time),
    BAD_DURATION(Strings.fixture_block_duration),
    STAGE_LENGTH(Strings.fixture_block_stage),
    CHANNEL_LENGTH(Strings.fixture_block_channel),
    TOO_MANY_QUESTIONS(Strings.fixture_block_too_many_questions),
    BAD_QUESTION_ID(Strings.fixture_block_question_id),
    DUPLICATE_QUESTION(Strings.fixture_block_duplicate_question),
    BAD_PROMPT(Strings.fixture_block_prompt),
    BAD_REWARD(Strings.fixture_block_reward),
    BAD_OPTIONS(Strings.fixture_block_options),
    // From the server only:
    VENUE_CLASH(Strings.fixture_server_venue_clash),
    TEAM_CLASH(Strings.fixture_server_team_clash),
    NOT_UPCOMING(Strings.fixture_server_not_upcoming),
    HAS_PREDICTIONS(Strings.fixture_server_has_predictions),
    /** A coordinator tried a sport they don't coordinate (#40). */
    SPORT_NOT_COORDINATED(Strings.error_sport_not_coordinated),
    ;

    companion object {
        fun fromServer(code: String?): FixtureBlockReason? =
            listOf(VENUE_CLASH, TEAM_CLASH, NOT_UPCOMING, HAS_PREDICTIONS, SPORT_NOT_COORDINATED).firstOrNull { it.name == code }
    }
}

data class FixtureProblem(val field: String, val reason: FixtureBlockReason)

/** The shared fixture rules (ticket #11). They mirror `upsertFixture` (URJA-App#97). */
object FixtureRules {
    private val MATCH_ID = Regex("^[A-Za-z0-9_-]{1,128}$")
    private val QUESTION_ID = Regex("^[a-z0-9_]{1,40}$")
    const val MAX_QUESTIONS = 5

    /** The form's fields a server `details.field` can belong to; the date and time share one kick-off field. */
    private val FORM_FIELDS = setOf("eventId", "teamAId", "teamBId", "venueId", "kickoff", "stage", "dayNumber", "durationMinutes", "streamChannel")

    /** The form field that shows an error about [path] (a validation or server field), or `null` if no control shows it (then it goes in a banner). */
    fun formField(path: String?): String? {
        val key = when (path) { "date", "time", "kickoffAt" -> "kickoff"; else -> path }
        return key?.takeIf { it in FORM_FIELDS }
    }

    private val QUESTION_FIELD = Regex("""^bonusQuestions\[\d+]\.(id|prompt|reward|options)$""")

    /** Whether [path] is a bonus-question field the form shows an error under (`bonusQuestions[0].options`). */
    fun isQuestionField(path: String?): Boolean = path != null && QUESTION_FIELD.matches(path)

    private fun slug(text: String, max: Int) = text.lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '_' }.joinToString("")
        .replace(Regex("_+"), "_").trim('_').take(max)

    /**
     * An ID for a new fixture from its event and stage (`m_ev_cricket_semi_final_1`), unique among
     * [existingIds]. The event is part of it so two sports' "Final" never collide, and a collision
     * with a fixture the coordinator can't see still gets a numbered suffix.
     */
    fun newId(draft: FixtureDraft, existingIds: Set<String>): String {
        val base = listOf("m", slug(draft.eventId, 40), slug(draft.stage, 40).ifEmpty { "match" }).filter { it.isNotEmpty() }.joinToString("_")
        return generateSequence(1) { it + 1 }.map { if (it == 1) base else "${base}_$it" }.first { it !in existingIds }
    }

    /** The draft of a new fixture with its generated ID; an existing fixture keeps its own. */
    fun withId(draft: FixtureDraft, existingIds: Set<String>, isNew: Boolean): FixtureDraft =
        if (isNew) draft.copy(id = newId(draft, existingIds)) else draft

    /** The fest day of other fixtures on the same IST [date], to pre-fill a new one; `null` if none. */
    fun dayNumberOn(date: String, matches: List<AdminMatch>): String? {
        val day = IstTime.dayOfIsoDate(date.trim()) ?: return null
        return matches.firstOrNull { m -> m.kickoffAtMillis?.let(IstTime::dayIndex) == day && m.dayNumber > 0 }?.dayNumber?.toString()
    }

    /** Options as typed: one per line, trimmed, empty lines dropped. */
    fun options(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    fun validate(draft: FixtureDraft, catalog: CatalogState, existingIds: Set<String>, isNew: Boolean): List<FixtureProblem> = buildList {
        fun add(field: String, reason: FixtureBlockReason) = add(FixtureProblem(field, reason))
        if (isNew) {
            if (!MATCH_ID.matches(draft.id.trim())) add("id", FixtureBlockReason.BAD_ID)
            else if (draft.id.trim() in existingIds) add("id", FixtureBlockReason.DUPLICATE_ID)
        }
        val links = listOf(
            Triple("eventId", draft.eventId, CatalogKind.EVENTS),
            Triple("teamAId", draft.teamAId, CatalogKind.TEAMS),
            Triple("teamBId", draft.teamBId, CatalogKind.TEAMS),
            Triple("venueId", draft.venueId, CatalogKind.VENUES),
        )
        links.forEach { (field, value, kind) ->
            when {
                value.isBlank() -> add(field, FixtureBlockReason.REQUIRED)
                catalog.find(kind, value) == null -> add(field, FixtureBlockReason.UNKNOWN_LINK)
            }
        }
        if (draft.teamAId.isNotBlank() && draft.teamAId == draft.teamBId) add("teamBId", FixtureBlockReason.SAME_TEAM)
        listOf("teamAId" to draft.teamAId, "teamBId" to draft.teamBId).forEach { (field, id) ->
            val team = catalog.find(CatalogKind.TEAMS, id)
            if (team != null && draft.eventId.isNotBlank() && team.text("eventId") != draft.eventId) add(field, FixtureBlockReason.TEAM_NOT_IN_EVENT)
        }
        if (draft.dayNumber.trim().toIntOrNull()?.takeIf { it in 1..30 } == null) add("dayNumber", FixtureBlockReason.BAD_DAY)
        if (!FixtureDraft.DATE.matches(draft.date.trim()) || draft.dateDay == null) add("date", FixtureBlockReason.BAD_DATE)
        if (!FixtureDraft.TIME.matches(draft.time.trim())) add("time", FixtureBlockReason.BAD_TIME)
        if (draft.durationMinutes.trim().toIntOrNull()?.takeIf { it in 10..600 } == null) add("durationMinutes", FixtureBlockReason.BAD_DURATION)
        if (draft.stage.trim().length !in 1..60) add("stage", FixtureBlockReason.STAGE_LENGTH)
        if (draft.streamChannel.trim().length > 60) add("streamChannel", FixtureBlockReason.CHANNEL_LENGTH)
        if (draft.bonusQuestions.size > MAX_QUESTIONS) add("bonusQuestions", FixtureBlockReason.TOO_MANY_QUESTIONS)
        val ids = mutableSetOf<String>()
        draft.bonusQuestions.forEachIndexed { index, question ->
            val path = "bonusQuestions[$index]"
            if (!QUESTION_ID.matches(question.id.trim())) add("$path.id", FixtureBlockReason.BAD_QUESTION_ID)
            else if (!ids.add(question.id.trim())) add("$path.id", FixtureBlockReason.DUPLICATE_QUESTION)
            if (question.prompt.trim().length !in 1..60) add("$path.prompt", FixtureBlockReason.BAD_PROMPT)
            if (question.reward.trim().toIntOrNull()?.takeIf { it in 0..1000 } == null) add("$path.reward", FixtureBlockReason.BAD_REWARD)
            val options = options(question.options)
            if (options.size !in 2..6 || options.toSet().size != options.size || options.any { it.length > 40 }) {
                add("$path.options", FixtureBlockReason.BAD_OPTIONS)
            }
        }
    }

    private fun questionsJson(draft: FixtureDraft) = JsonArray(draft.bonusQuestions.map { question ->
        buildJsonObject {
            put("id", question.id.trim())
            put("kind", question.kind)
            put("prompt", question.prompt.trim())
            put("pointsReward", question.reward.trim().toIntOrNull() ?: 0)
            put("options", JsonArray(options(question.options).map(::JsonPrimitive)))
        }
    })

    /** Every field as the callable takes it. */
    fun fields(draft: FixtureDraft): Map<String, JsonElement> = linkedMapOf(
        "eventId" to JsonPrimitive(draft.eventId),
        "teamAId" to JsonPrimitive(draft.teamAId),
        "teamBId" to JsonPrimitive(draft.teamBId),
        "venueId" to JsonPrimitive(draft.venueId),
        "dayNumber" to JsonPrimitive(draft.dayNumber.trim().toIntOrNull() ?: 0),
        "kickoffAt" to JsonPrimitive(draft.kickoffIso.orEmpty()),
        "durationMinutes" to JsonPrimitive(draft.durationMinutes.trim().toIntOrNull() ?: 0),
        "stage" to JsonPrimitive(draft.stage.trim()),
        "isStreamed" to JsonPrimitive(draft.isStreamed),
        "streamChannel" to JsonPrimitive(draft.streamChannel.trim()),
        "published" to JsonPrimitive(draft.published),
        "bonusQuestions" to questionsJson(draft),
    )

    /** What to send: everything for a new fixture, only what changed for an edit. */
    fun payload(draft: FixtureDraft, original: FixtureDraft?): Map<String, JsonElement> {
        val now = fields(draft)
        if (original == null) return now
        val before = fields(original)
        return now.filter { (key, value) -> before[key] != value }
    }

    /** Top-performer options from both teams' players (ticket #11), up to 6. */
    fun playerOptions(catalog: CatalogState, teamAId: String, teamBId: String): List<String> =
        listOf(teamAId, teamBId).flatMap { id ->
            val team = catalog.find(CatalogKind.TEAMS, id) ?: return@flatMap emptyList()
            val short = team.text("shortName").orEmpty()
            (team.data["players"] as? JsonArray).orEmpty().mapNotNull { player ->
                ((player as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull?.let { name ->
                    if (short.isBlank()) name else "$name ($short)"
                }
            }
        }.distinct().map { it.take(40) }.take(6)
}

/** One row of a CSV import as read on the device, before the server checks it. */
/** Why a CSV line couldn't be read on the device; the server checks everything else. */
enum class CsvRowProblem(val messageKey: String) {
    DATE_TIME(Strings.import_row_bad_date_time),
    DAY(Strings.import_row_bad_day),
    DURATION(Strings.import_row_bad_duration),
}

data class CsvRow(val line: Int, val fields: Map<String, JsonElement>?, val error: CsvRowProblem?)

/**
 * Reads fixtures from CSV (ticket #11). The first line is a header naming the columns:
 * `id,eventId,teamAId,teamBId,venueId,dayNumber,date,time,stage` are required;
 * `durationMinutes,isStreamed,streamChannel,published` are optional. Dates and times are IST.
 * Values may be quoted with `"…"`. Bonus questions aren't imported; add them in the form.
 */
object FixtureCsv {
    val REQUIRED = listOf("id", "eventId", "teamAId", "teamBId", "venueId", "dayNumber", "date", "time", "stage")
    val OPTIONAL = listOf("durationMinutes", "isStreamed", "streamChannel", "published")

    /** Splits one CSV line, honouring double quotes (`""` is a quote inside a quoted value). */
    fun split(line: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { current.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { out += current.toString().trim(); current.clear() }
                else -> current.append(c)
            }
            i++
        }
        out += current.toString().trim()
        return out
    }

    /** `null` when the header is missing a required column; otherwise one row per data line. */
    fun parse(text: String): List<CsvRow>? {
        // A spreadsheet's "CSV UTF-8" export starts with a byte-order mark that would hide the first column name.
        val lines = text.removePrefix("\uFEFF").lines().withIndex().filter { it.value.isNotBlank() }
        val header = lines.firstOrNull()?.value?.let(::split) ?: return null
        if (!header.containsAll(REQUIRED)) return null
        return lines.drop(1).map { (index, line) ->
            val cells = split(line)
            val row = header.zip(cells + List((header.size - cells.size).coerceAtLeast(0)) { "" }).toMap()
            fun bool(key: String) = row[key].orEmpty().lowercase().let { it == "true" || it == "yes" || it == "1" }
            val draft = FixtureDraft(
                id = row["id"].orEmpty(),
                eventId = row["eventId"].orEmpty(),
                teamAId = row["teamAId"].orEmpty(),
                teamBId = row["teamBId"].orEmpty(),
                venueId = row["venueId"].orEmpty(),
                dayNumber = row["dayNumber"].orEmpty(),
                date = row["date"].orEmpty(),
                time = row["time"].orEmpty(),
                durationMinutes = row["durationMinutes"]?.takeIf { it.isNotBlank() } ?: "120",
                stage = row["stage"].orEmpty(),
                isStreamed = bool("isStreamed"),
                streamChannel = row["streamChannel"].orEmpty(),
                published = bool("published"),
            )
            val error = when {
                draft.kickoffIso == null -> CsvRowProblem.DATE_TIME
                draft.dayNumber.toIntOrNull() == null -> CsvRowProblem.DAY
                draft.durationMinutes.toIntOrNull() == null -> CsvRowProblem.DURATION
                else -> null
            }
            CsvRow(index + 1, if (error == null) mapOf("id" to JsonPrimitive(draft.id)) + FixtureRules.fields(draft) - "bonusQuestions" else null, error)
        }
    }
}

/** One row of the server's import answer. */
data class ImportRow(val id: String?, val action: String?, val errorMessage: String?, val errorField: String?, val errorReason: String?)

data class ImportResult(val dryRun: Boolean, val valid: Boolean, val committed: Boolean, val rows: List<ImportRow>)

data class UpsertFixtureResult(val id: String, val created: Boolean, val changed: Boolean)

/** `upsertFixture` and `importFixtures` (URJA-App#97). */
interface FixtureRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun upsert(id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertFixtureResult

    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun import(rows: List<Map<String, JsonElement>>, dryRun: Boolean, platform: AdminPlatform): ImportResult
}

class CallableFixtureRepository(private val callables: FirebaseCallableClient?) : FixtureRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun upsert(id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertFixtureResult {
        val data = JsonObject(fields + mapOf("id" to JsonPrimitive(id), "platform" to JsonPrimitive(platform.wireValue)))
        val answer = callables.callAdmin(UPSERT, data) as? JsonObject ?: throw unexpectedAnswer(UPSERT)
        if (answer.stringOrNull("id") != id) throw unexpectedAnswer(UPSERT)
        return UpsertFixtureResult(id, answer.booleanOrNull("created") ?: throw unexpectedAnswer(UPSERT), answer.booleanOrNull("changed") ?: throw unexpectedAnswer(UPSERT))
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun import(rows: List<Map<String, JsonElement>>, dryRun: Boolean, platform: AdminPlatform): ImportResult {
        val data = buildJsonObject {
            put("rows", JsonArray(rows.map(::JsonObject)))
            put("dryRun", dryRun)
            put("platform", platform.wireValue)
        }
        val answer = callables.callAdmin(IMPORT, data) as? JsonObject ?: throw unexpectedAnswer(IMPORT)
        val list = answer.arrayOrNull("rows") ?: throw unexpectedAnswer(IMPORT)
        return ImportResult(
            dryRun = answer.booleanOrNull("dryRun") ?: throw unexpectedAnswer(IMPORT),
            valid = answer.booleanOrNull("valid") ?: throw unexpectedAnswer(IMPORT),
            committed = answer.booleanOrNull("committed") ?: throw unexpectedAnswer(IMPORT),
            rows = list.map { element ->
                val row = element as? JsonObject ?: throw unexpectedAnswer(IMPORT)
                val error = row.objectOrNull("error")
                ImportRow(row.stringOrNull("id"), row.stringOrNull("action"), error?.stringOrNull("message"), error?.stringOrNull("field"), error?.stringOrNull("reason"))
            },
        )
    }

    private companion object {
        const val UPSERT = "upsertFixture"
        const val IMPORT = "importFixtures"
    }
}

data class FixtureEditState(
    val saving: Boolean = false,
    val lastSaved: UpsertFixtureResult? = null,
    val savedAtMillis: Long? = null,
    val error: AdminCallError? = null,
    val serverMessage: String? = null,
    val serverReason: FixtureBlockReason? = null,
    val serverField: String? = null,
    /** The last save was of a new fixture (the form had no existing match). */
    val savedAsNew: Boolean = false,
    /** The CSV rows read on the device. */
    val importRows: List<CsvRow> = emptyList(),
    /** The CSV couldn't be read: no header, or a required column is missing. */
    val badHeader: Boolean = false,
    /** The server's dry run, and the rows it checked; a commit sends exactly [dryRunRows]. */
    val dryRun: ImportResult? = null,
    val dryRunRows: List<CsvRow>? = null,
    val importing: Boolean = false,
    val committed: ImportResult? = null,
)

/**
 * The refusal of the last save as text for [field] (a form field from [FixtureRules.formField]), or
 * `null` when the server named another field or none. A typed reason has its own wording; otherwise
 * the server's own text.
 */
fun FixtureEditState.fieldError(field: String): String? {
    if (error == null || FixtureRules.formField(serverField) != field) return null
    return serverReason?.let { LocalizationRegistry.t(it.messageKey) }
        ?: serverMessage?.takeIf { error.showsServerMessage }
        ?: LocalizationRegistry.t(error.messageKey)
}

/** The refusal of the last save as text for the bonus-question field [path], or `null` when it names another field. */
fun FixtureEditState.questionError(path: String): String? {
    if (error == null || serverField != path) return null
    return serverReason?.let { LocalizationRegistry.t(it.messageKey) }
        ?: serverMessage?.takeIf { error.showsServerMessage }
        ?: LocalizationRegistry.t(error.messageKey)
}

/** The refusal of the last save when it names no form field, so it belongs in a banner; `null` otherwise. */
fun FixtureEditState.bannerError(questionCount: Int = Int.MAX_VALUE): String? {
    val failure = error ?: return null
    val questionIndex = serverField?.takeIf { FixtureRules.isQuestionField(it) }?.substringAfter('[')?.substringBefore(']')?.toIntOrNull()
    // A question path whose question isn't on the form has nowhere to show, so it goes in the banner.
    if (FixtureRules.formField(serverField) != null || (questionIndex != null && questionIndex < questionCount)) return null
    return serverReason?.let { LocalizationRegistry.t(it.messageKey) }
        ?: (LocalizationRegistry.t(failure.messageKey) + (serverMessage?.takeIf { failure.showsServerMessage }?.let { "\n" + LocalizationRegistry.t(Strings.call_error_server_said, it) } ?: ""))
}

/** Whether the CSV rows now read are exactly the rows of a valid server dry run, so an import may be committed. */
val FixtureEditState.canCommitImport: Boolean
    get() = !importing && dryRun?.valid == true && dryRunRows != null && dryRunRows == importRows

/** A new fixture's save that the server answered as an update: an existing fixture had the same ID, so it was changed, not created. */
val FixtureEditState.mergedIntoExisting: Boolean get() = savedAsNew && lastSaved?.created == false

/** A picked CSV file is bigger than an import takes; thrown by a platform file chooser. */
class CsvFileTooLargeException : Exception("CSV file too large")

/** What [FixtureEditStore.save] did: the rules' problems, or the server's confirmed save. */
data class FixtureSaveOutcome(val problems: List<FixtureProblem> = emptyList(), val saved: UpsertFixtureResult? = null)

/**
 * Fixture writes (ticket #11). One request at a time; success only from the server. An import is
 * committed only after a valid dry run of the exact same rows ([commitImport] refuses otherwise),
 * so nothing is written without the organiser seeing the diff.
 */
class FixtureEditStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: FixtureRepository,
    private val platform: AdminPlatform,
    private val onChanged: suspend () -> Unit = {},
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val lock = Mutex()
    private val _state = MutableStateFlow(FixtureEditState())
    val state: StateFlow<FixtureEditState> = _state.asStateFlow()

    /** Forgets a refusal that named [field] (a form field, or `bonusQuestions` for any question) once the user edits it. */
    fun clearFieldError(field: String) {
        val named = _state.value.serverField
        val matches = FixtureRules.formField(named) == field || (field == "bonusQuestions" && named?.startsWith("bonusQuestions[") == true)
        if (!matches || _state.value.saving) return
        _state.update { it.copy(error = null, serverMessage = null, serverReason = null, serverField = null) }
    }

    /** Forgets the last save and its error, so another fixture's form starts clean. */
    fun clearOutcome() {
        if (_state.value.saving) return
        _state.update { it.copy(lastSaved = null, savedAtMillis = null, error = null, serverMessage = null, serverReason = null, serverField = null) }
    }

    /** Saves [draft]. [FixtureSaveOutcome.saved] is set only when the server confirmed this save. */
    @Throws(CancellationException::class)
    suspend fun save(draft: FixtureDraft, original: FixtureDraft?, catalog: CatalogState, existingIds: Set<String>): FixtureSaveOutcome {
        val problems = FixtureRules.validate(draft, catalog, existingIds, isNew = original == null)
        if (problems.isNotEmpty()) return FixtureSaveOutcome(problems)
        if (!lock.tryLock()) return FixtureSaveOutcome()
        val result = try {
            _state.update { it.copy(saving = true, lastSaved = null, savedAtMillis = null, error = null, serverMessage = null, serverReason = null, serverField = null) }
            val saved = try {
                repository.upsert(draft.id.trim(), FixtureRules.payload(draft, original), platform)
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(saving = false) }
                throw cancellation
            } catch (failure: Exception) {
                val call = failure as? AdminCallException
                _state.update {
                    it.copy(
                        saving = false,
                        error = call?.reason ?: AdminCallError.UNKNOWN,
                        serverMessage = call?.serverMessage,
                        serverReason = FixtureBlockReason.fromServer(call?.serverReason),
                        serverField = call?.field,
                    )
                }
                return FixtureSaveOutcome()
            }
            _state.update { it.copy(saving = false, lastSaved = saved, savedAtMillis = nowMillis(), savedAsNew = original == null) }
            saved
        } finally {
            lock.unlock()
        }
        onChanged()
        return FixtureSaveOutcome(saved = result)
    }

    /** Reads [csv] and asks the server for a dry run. Nothing is written. */
    @Throws(CancellationException::class)
    suspend fun dryRun(csv: String): Boolean {
        // While another request runs nothing changes, so a dry run can't be paired with other rows.
        if (!lock.tryLock()) return false
        try {
            val rows = FixtureCsv.parse(csv)
            _state.update {
                it.copy(importRows = rows.orEmpty(), badHeader = rows == null, dryRun = null, dryRunRows = null, committed = null, error = null, serverMessage = null)
            }
            if (rows == null || rows.isEmpty() || rows.any { it.fields == null }) return false
            val result = sendImport(rows, dryRun = true) ?: return false
            _state.update { it.copy(dryRun = result, dryRunRows = rows) }
            return result.valid
        } finally {
            lock.unlock()
        }
    }

    /** Commits the rows of the last dry run, only if that dry run was valid and they're still the rows read. */
    @Throws(CancellationException::class)
    suspend fun commitImport(): Boolean {
        if (!lock.tryLock()) return false
        val committed = try {
            val state = _state.value
            state.dryRun?.takeIf { it.valid } ?: return false
            val rows = state.dryRunRows?.takeIf { it == state.importRows } ?: return false
            val result = sendImport(rows, dryRun = false) ?: return false
            _state.update { it.copy(committed = result, dryRun = null, dryRunRows = null) }
            result.committed
        } finally {
            lock.unlock()
        }
        if (committed) onChanged()
        return committed
    }

    /** Forgets the CSV, its dry run and any import error (e.g. after the text is edited). */
    fun clearImport() {
        if (_state.value.importing) return
        _state.update { it.copy(importRows = emptyList(), badHeader = false, dryRun = null, dryRunRows = null, committed = null, error = null, serverMessage = null) }
    }

    /** Sends [rows]; the caller holds [lock]. `null` when the call failed (the error is in the state). */
    private suspend fun sendImport(rows: List<CsvRow>, dryRun: Boolean): ImportResult? {
        _state.update { it.copy(importing = true, error = null, serverMessage = null) }
        return try {
            val result = repository.import(rows.mapNotNull { it.fields }, dryRun, platform)
            _state.update { it.copy(importing = false) }
            result
        } catch (cancellation: CancellationException) {
            _state.update { it.copy(importing = false) }
            throw cancellation
        } catch (failure: Exception) {
            val call = failure as? AdminCallException
            _state.update { it.copy(importing = false, error = call?.reason ?: AdminCallError.UNKNOWN, serverMessage = call?.serverMessage) }
            null
        }
    }
}

/** Only an upcoming fixture can be edited (the server refuses others with `NOT_UPCOMING`). */
fun AdminMatch.isEditable(): Boolean = status == MatchStatus.UPCOMING
