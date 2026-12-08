package com.khetantechnologies.urjaadmin.catalog

import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.booleanOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.stringOrNull
import com.khetantechnologies.urjaadmin.data.unexpectedAnswer
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.scoring.ScoringBlockReason
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinition
import com.khetantechnologies.urjaadmin.scoring.ScoringProblem
import com.khetantechnologies.urjaadmin.scoring.ScoringRules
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
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The server's answer to an `upsert*` call. [changed] is false when nothing differed. */
data class UpsertResult(val id: String, val created: Boolean, val changed: Boolean)

/** The catalogue callables (backend URJA-App#96): owner or organiser only on the server. */
interface CatalogRepository {
    /** Every record of every kind, drafts included, ordered by `sortOrder` then ID. */
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun listCatalog(): Map<CatalogKind, List<CatalogRecord>>

    /** Creates or edits one record. [fields] holds only what to send besides `id` and `platform`. */
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertResult

    /** Fest settings and content (#14, `listContent`). Defaults to none for fakes that don't need it. */
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun listContent(): Map<CatalogKind, List<CatalogRecord>> = emptyMap()

    /**
     * Records the caller as fact-checker of [contentVersion], the version they read
     * (`factCheckContent`); returns the checker's uid. The server refuses a version that has
     * changed since (`STALE`) and the last content editor (`SAME_PERSON`).
     */
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun factCheck(kind: CatalogKind, id: String, contentVersion: Int, platform: AdminPlatform): String =
        throw AdminCallException(AdminCallError.NOT_CONFIGURED)
}

class CallableCatalogRepository(private val callables: FirebaseCallableClient?) : CatalogRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun listCatalog(): Map<CatalogKind, List<CatalogRecord>> {
        val answer = callables.callAdmin(LIST, JsonObject(emptyMap())) as? JsonObject ?: throw unexpectedAnswer(LIST)
        return CatalogKind.entries.filter { !it.isContent }.associateWith { kind ->
            val list = answer[kind.collection] as? JsonArray ?: throw unexpectedAnswer(LIST)
            list.map { element ->
                val obj = element as? JsonObject ?: throw unexpectedAnswer(LIST)
                CatalogRecord(obj.stringOrNull("id") ?: throw unexpectedAnswer(LIST), obj)
            }
        }
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertResult {
        val data = JsonObject(fields + mapOf("id" to JsonPrimitive(id), "platform" to JsonPrimitive(platform.wireValue)))
        val answer = callables.callAdmin(kind.upsertFunction, data) as? JsonObject ?: throw unexpectedAnswer(kind.upsertFunction)
        val confirmedId = answer.stringOrNull("id")
        val created = answer.booleanOrNull("created")
        val changed = answer.booleanOrNull("changed")
        if (confirmedId != id || created == null || changed == null) throw unexpectedAnswer(kind.upsertFunction)
        return UpsertResult(confirmedId, created, changed)
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun listContent(): Map<CatalogKind, List<CatalogRecord>> {
        val answer = callables.callAdmin(LIST_CONTENT, JsonObject(emptyMap())) as? JsonObject ?: throw unexpectedAnswer(LIST_CONTENT)
        return CatalogKind.entries.filter { it.isContent }.associateWith { kind ->
            val list = answer[kind.collection] as? JsonArray ?: throw unexpectedAnswer(LIST_CONTENT)
            list.map { element ->
                val obj = element as? JsonObject ?: throw unexpectedAnswer(LIST_CONTENT)
                CatalogRecord(obj.stringOrNull("id") ?: throw unexpectedAnswer(LIST_CONTENT), obj)
            }
        }
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun factCheck(kind: CatalogKind, id: String, contentVersion: Int, platform: AdminPlatform): String {
        val data = JsonObject(
            mapOf(
                "collection" to JsonPrimitive(kind.collection),
                "id" to JsonPrimitive(id),
                "contentVersion" to JsonPrimitive(contentVersion),
                "platform" to JsonPrimitive(platform.wireValue),
            ),
        )
        val answer = callables.callAdmin(FACT_CHECK, data) as? JsonObject ?: throw unexpectedAnswer(FACT_CHECK)
        if (answer.stringOrNull("id") != id) throw unexpectedAnswer(FACT_CHECK)
        return answer.stringOrNull("factCheckedBy") ?: throw unexpectedAnswer(FACT_CHECK)
    }

    private companion object {
        const val LIST = "listCatalog"
        const val LIST_CONTENT = "listContent"
        const val FACT_CHECK = "factCheckContent"
    }
}

/**
 * A save the server confirmed, and when this device received the answer. [requestedNew] is true
 * when the form was for a new record; [factCheck] when it was a fact check (#14), not an edit.
 */
data class ConfirmedSave(
    val kind: CatalogKind,
    val id: String,
    val created: Boolean,
    val changed: Boolean,
    val atMillis: Long,
    val requestedNew: Boolean = false,
    val factCheck: Boolean = false,
) {
    /**
     * The form was for a new record, but a record with this ID already existed (created by someone
     * else since the list loaded), so the server's upsert merged these values into it. The write
     * happened and can't be undone; it must be shown as a warning, not as "Created".
     */
    val mergedIntoExisting: Boolean get() = requestedNew && !created
}

data class CatalogState(
    val records: Map<CatalogKind, List<CatalogRecord>> = emptyMap(),
    val updatedMillis: Long? = null,
    val loading: Boolean = false,
    val loadError: AdminCallError? = null,
    /** `listContent` failed while the catalogue loaded (e.g. the #106 backend isn't deployed). */
    val contentLoadError: AdminCallError? = null,
    /** The record being saved; `null` when nothing is in flight. */
    val saving: Pair<CatalogKind, String>? = null,
    val lastSaved: ConfirmedSave? = null,
    val saveError: AdminCallError? = null,
    val saveServerMessage: String? = null,
    /** The field the server named in an `invalid-argument` refusal, e.g. `players[2].name`. */
    val saveServerField: String? = null,
    /** The server's `details.reason`, e.g. `SPORT_LIVE` (#19). */
    val saveServerReason: String? = null,
) {
    val loaded: Boolean get() = updatedMillis != null
    val stale: Boolean get() = loaded && loadError != null
    val isSaving: Boolean get() = saving != null
    fun of(kind: CatalogKind): List<CatalogRecord> = records[kind].orEmpty()
    fun find(kind: CatalogKind, id: String): CatalogRecord? = of(kind).firstOrNull { it.id == id }
    /** Known IDs of every kind, for link checks. */
    val knownIds: Map<CatalogKind, Set<String>> get() = records.mapValues { (_, list) -> list.map { it.id }.toSet() }
}

/** What one [CatalogStore.saveScoring] did. */
sealed interface ScoringSaveOutcome {
    data class Saved(val save: ConfirmedSave) : ScoringSaveOutcome
    data class Blocked(val problems: List<ScoringProblem>) : ScoringSaveOutcome
    /** [reason] is the server's scoring reason when it gave one, such as [ScoringBlockReason.SPORT_LIVE]. */
    data class Failed(val error: AdminCallError, val reason: ScoringBlockReason?) : ScoringSaveOutcome
    data object Ignored : ScoringSaveOutcome
}

/** What one [CatalogStore.save] did. */
sealed interface SaveOutcome {
    data class Saved(val save: ConfirmedSave) : SaveOutcome
    data class Blocked(val problems: List<FieldProblem>) : SaveOutcome
    data class Failed(val error: AdminCallError) : SaveOutcome
    /** Another save was in flight; nothing was sent. */
    data object Ignored : SaveOutcome
}

/**
 * The catalogue use case (ticket #12). One save at a time; it validates with [CatalogForm] first
 * and reports success only after the server confirms, then reloads the catalogue. A failed load
 * keeps the last list, marked stale (§6.10).
 */
class CatalogStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: CatalogRepository,
    private val platform: AdminPlatform,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val loadLock = Mutex()
    private val saveLock = Mutex()
    private val _state = MutableStateFlow(CatalogState())
    val state: StateFlow<CatalogState> = _state.asStateFlow()

    @Throws(CancellationException::class)
    suspend fun refresh() {
        if (!loadLock.tryLock()) return
        try {
            _state.update { it.copy(loading = true) }
            val records = try {
                repository.listCatalog()
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(loading = false) }
                throw cancellation
            } catch (failure: Exception) {
                _state.update { it.copy(loading = false, loadError = failure.reason()) }
                return
            }
            // Content is listed separately, so the catalogue still works if it fails.
            var contentError: AdminCallError? = null
            val content = try {
                repository.listContent()
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(loading = false) }
                throw cancellation
            } catch (failure: Exception) {
                contentError = failure.reason()
                _state.value.records.filterKeys { it.isContent }
            }
            _state.update {
                it.copy(records = records + content, updatedMillis = nowMillis(), loading = false, loadError = null, contentLoadError = contentError)
            }
        } finally {
            loadLock.unlock()
        }
    }

    /**
     * Saves [raw] as record [id] of [kind]. [original] is the record's form text before editing,
     * or `null` for a new record (then [id] must be new and valid).
     */
    @Throws(CancellationException::class)
    suspend fun save(kind: CatalogKind, id: String, raw: Map<String, String>, original: Map<String, String>?): SaveOutcome {
        val known = _state.value.knownIds
        val problems = CatalogForm.validate(kind, raw, known, id.takeIf { original == null }, existingId = id.takeIf { original != null })
        if (problems.isNotEmpty()) return SaveOutcome.Blocked(problems)
        return when (val sent = send(kind, id, CatalogForm.payload(kind, raw, original), requestedNew = original == null)) {
            is Sent.Confirmed -> SaveOutcome.Saved(sent.save)
            is Sent.Refused -> SaveOutcome.Failed(sent.error)
            Sent.Busy -> SaveOutcome.Ignored
        }
    }

    fun dismissSaveResult() {
        _state.update { it.copy(saveError = null, saveServerMessage = null, saveServerField = null, saveServerReason = null, lastSaved = null) }
    }

    /**
     * Saves a sport's scoring definition (ticket #19). It's validated with [ScoringRules] first and
     * sent alone (`{ id, scoring }`), so no other sport field changes. Success only from the server.
     */
    @Throws(CancellationException::class)
    suspend fun saveScoring(sportId: String, definition: ScoringDefinition): ScoringSaveOutcome {
        val problems = ScoringRules.validate(definition)
        if (problems.isNotEmpty()) return ScoringSaveOutcome.Blocked(problems)
        return when (val sent = send(CatalogKind.SPORTS, sportId, mapOf("scoring" to definition.toJson()), requestedNew = false)) {
            is Sent.Confirmed -> ScoringSaveOutcome.Saved(sent.save)
            is Sent.Refused -> ScoringSaveOutcome.Failed(sent.error, ScoringBlockReason.fromServer(sent.serverReason))
            Sent.Busy -> ScoringSaveOutcome.Ignored
        }
    }

    /**
     * Marks [id] of [kind] fact-checked by the signed-in account (#14), for the `contentVersion` this
     * device last loaded, so a checker never approves text they haven't seen. The server refuses a
     * version that changed since (`STALE`) and the last content editor (`SAME_PERSON`). Reloads
     * either way, so the record shows its checker or its newer version.
     */
    @Throws(CancellationException::class)
    suspend fun factCheck(kind: CatalogKind, id: String): SaveOutcome {
        val version = _state.value.find(kind, id)?.contentVersion
            ?: return SaveOutcome.Failed(AdminCallError.UNKNOWN)
        val sent = write(kind, id, refreshOnFailure = true) {
            repository.factCheck(kind, id, version, platform)
            ConfirmedSave(kind, id, created = false, changed = true, atMillis = nowMillis(), factCheck = true)
        }
        return when (sent) {
            is Sent.Confirmed -> SaveOutcome.Saved(sent.save)
            is Sent.Refused -> SaveOutcome.Failed(sent.error)
            Sent.Busy -> SaveOutcome.Ignored
        }
    }

    /** What one [send] did. */
    private sealed interface Sent {
        data class Confirmed(val save: ConfirmedSave) : Sent
        data class Refused(val error: AdminCallError, val serverReason: String?) : Sent
        /** Another save was in flight; nothing was sent. */
        data object Busy : Sent
    }

    /**
     * The write path for [save] and [saveScoring]: one save at a time, the server's refusal kept
     * in state, success only from the server's answer, then a reload of the catalogue.
     */
    private suspend fun send(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, requestedNew: Boolean): Sent =
        write(kind, id) {
            val result = repository.upsert(kind, id, fields, platform)
            ConfirmedSave(kind, result.id, result.created, result.changed, nowMillis(), requestedNew)
        }

    /**
     * Runs one server write ([call] returns what the server confirmed). [refreshOnFailure] also
     * reloads after a refusal, e.g. a stale fact check, so the newer version is on screen.
     */
    private suspend fun write(kind: CatalogKind, id: String, refreshOnFailure: Boolean = false, call: suspend () -> ConfirmedSave): Sent {
        if (!saveLock.tryLock()) return Sent.Busy
        val sent: Sent = try {
            _state.update { it.copy(saving = kind to id, saveError = null, saveServerMessage = null, saveServerField = null, saveServerReason = null) }
            try {
                val confirmed = call()
                _state.update { it.copy(saving = null, lastSaved = confirmed) }
                Sent.Confirmed(confirmed)
            } catch (cancellation: CancellationException) {
                _state.update { it.copy(saving = null) }
                throw cancellation
            } catch (failure: Exception) {
                val refusal = failure as? AdminCallException
                val error = failure.reason()
                _state.update {
                    it.copy(
                        saving = null,
                        saveError = error,
                        saveServerMessage = refusal?.serverMessage,
                        saveServerField = refusal?.field,
                        saveServerReason = refusal?.serverReason,
                    )
                }
                Sent.Refused(error, refusal?.serverReason)
            }
        } finally {
            saveLock.unlock()
        }
        if (sent is Sent.Confirmed || refreshOnFailure) refresh()
        return sent
    }

    private fun Exception.reason(): AdminCallError = (this as? AdminCallException)?.reason ?: AdminCallError.UNKNOWN
}
