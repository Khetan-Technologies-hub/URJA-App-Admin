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
    /** `2027-02-18T19:30:00+05:30`, or `null` when the date or time can't be read. */
    val kickoffIso: String?
        get() = if (DATE.matches(date.trim()) && TIME.matches(time.trim())) "${date.trim()}T${time.trim()}:00+05:30" else null

    companion object {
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
    ;

    companion object {
        fun fromServer(code: String?): FixtureBlockReason? =
            listOf(VENUE_CLASH, TEAM_CLASH, NOT_UPCOMING, HAS_PREDICTIONS).firstOrNull { it.name == code }
    }
}

data class FixtureProblem(val field: String, val reason: FixtureBlockReason)

/** The shared fixture rules (ticket #11). They mirror `upsertFixture` (URJA-App#97). */
object FixtureRules {
    private val MATCH_ID = Regex("^[A-Za-z0-9_-]{1,128}$")
    private val QUESTION_ID = Regex("^[a-z0-9_]{1,40}$")
    const val MAX_QUESTIONS = 5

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
        if (!FixtureDraft.DATE.matches(draft.date.trim())) add("date", FixtureBlockReason.BAD_DATE)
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
        // A fixture made before #97 has no stored duration; the form's default isn't a change.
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
data class CsvRow(val line: Int, val fields: Map<String, JsonElement>?, val error: String?)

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
        val lines = text.lines().withIndex().filter { it.value.isNotBlank() }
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
                draft.kickoffIso == null -> "date/time"
                draft.dayNumber.toIntOrNull() == null -> "dayNumber"
                draft.durationMinutes.toIntOrNull() == null -> "durationMinutes"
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
    /** The CSV rows read on the device, and the dry run the server gave for exactly them. */
    val importRows: List<CsvRow> = emptyList(),
    val dryRun: ImportResult? = null,
    val importing: Boolean = false,
    val committed: ImportResult? = null,
)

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

    @Throws(CancellationException::class)
    suspend fun save(draft: FixtureDraft, original: FixtureDraft?, catalog: CatalogState, existingIds: Set<String>): List<FixtureProblem> {
        val problems = FixtureRules.validate(draft, catalog, existingIds, isNew = original == null)
        if (problems.isNotEmpty() || !lock.tryLock()) return problems
        try {
            _state.update { it.copy(saving = true, error = null, serverMessage = null, serverReason = null, serverField = null) }
            val result = try {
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
                return emptyList()
            }
            _state.update { it.copy(saving = false, lastSaved = result, savedAtMillis = nowMillis()) }
        } finally {
            lock.unlock()
        }
        onChanged()
        return emptyList()
    }

    /** Reads [csv] and asks the server for a dry run. Nothing is written. */
    @Throws(CancellationException::class)
    suspend fun dryRun(csv: String): Boolean {
        val rows = FixtureCsv.parse(csv) ?: run {
            _state.update { it.copy(importRows = emptyList(), dryRun = null, error = AdminCallError.INVALID_INPUT, serverMessage = null) }
            return false
        }
        _state.update { it.copy(importRows = rows, dryRun = null, committed = null, error = null, serverMessage = null) }
        if (rows.isEmpty() || rows.any { it.fields == null }) return false
        return runImport(rows, dryRun = true)
    }

    /** Commits the rows of the last dry run, only if that dry run was valid. */
    @Throws(CancellationException::class)
    suspend fun commitImport(): Boolean {
        val state = _state.value
        val checked = state.dryRun?.takeIf { it.valid } ?: return false
        if (checked.rows.size != state.importRows.size) return false
        return runImport(state.importRows, dryRun = false)
    }

    fun clearImport() {
        _state.update { it.copy(importRows = emptyList(), dryRun = null, committed = null) }
    }

    private suspend fun runImport(rows: List<CsvRow>, dryRun: Boolean): Boolean {
        if (!lock.tryLock()) return false
        try {
            _state.update { it.copy(importing = true, error = null, serverMessage = null) }
            val result = try {
                repository.import(rows.mapNotNull { it.fields }, dryRun, platform)
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(importing = false) }
                throw cancellation
            } catch (failure: Exception) {
                val call = failure as? AdminCallException
                _state.update { it.copy(importing = false, error = call?.reason ?: AdminCallError.UNKNOWN, serverMessage = call?.serverMessage) }
                return false
            }
            _state.update {
                if (dryRun) it.copy(importing = false, dryRun = result) else it.copy(importing = false, committed = result, dryRun = null)
            }
            if (!dryRun && result.committed) onChanged()
            return if (dryRun) result.valid else result.committed
        } finally {
            lock.unlock()
        }
    }
}

/** Only an upcoming fixture can be edited (the server refuses others with `NOT_UPCOMING`). */
fun AdminMatch.isEditable(): Boolean = status == MatchStatus.UPCOMING
