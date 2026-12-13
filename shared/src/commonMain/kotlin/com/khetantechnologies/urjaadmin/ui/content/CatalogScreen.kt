package com.khetantechnologies.urjaadmin.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.catalog.CatalogField
import com.khetantechnologies.urjaadmin.catalog.CatalogForm
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.ConfirmedSave
import com.khetantechnologies.urjaadmin.catalog.FieldBlockReason
import com.khetantechnologies.urjaadmin.catalog.FieldProblem
import com.khetantechnologies.urjaadmin.catalog.FieldType
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.fixtures.FixtureBlockReason
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.location.PointFromLocation
import com.khetantechnologies.urjaadmin.location.pointForForm
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.matches.mayEdit
import com.khetantechnologies.urjaadmin.matches.visibleTo
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StaleBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaFilterChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * List and editor for one catalogue kind (ticket #12, spec §5.6–5.8). Wide windows show the list
 * and the editor side by side; elsewhere the editor replaces the list. Every field follows the
 * shared [CatalogForm] rules; a save shows as done only after the server confirms it.
 */
@Composable
fun CatalogScreen(
    kind: CatalogKind,
    store: CatalogStore,
    desktop: Boolean,
    location: CurrentLocationSource?,
    /** The signed-in uid, to tell whether this person may fact-check (#14). */
    userId: String? = null,
    /** Narrows a coordinator to their own sports (#40); `null` shows the catalogue as loaded. */
    session: UserSession? = null,
    /** A record to open on arrival, e.g. from the sample-content check (#14). */
    openRecordId: String? = null,
) {
    val loaded by store.state.collectAsState()
    val state = session?.let { loaded.visibleTo(it) } ?: loaded
    val scope = rememberCoroutineScope()
    // `null` = list only; "" = a new record; otherwise the ID being edited.
    var editing by rememberSaveable(kind, openRecordId) { mutableStateOf(openRecordId) }
    // A coordinator is never shown a record outside their sports (#43); re-checked once the catalogue loads.
    val shownEditing = editing?.takeIf { it.isEmpty() || session == null || !loaded.loaded || loaded.mayEdit(session, kind, it) }
    var search by rememberSaveable(kind) { mutableStateOf("") }

    LaunchedEffect(store) { if (!store.state.value.loaded) store.refresh() }

    val wide = UrjaTheme.widthClass == WindowWidthClass.EXPANDED
    val openEditor: (String) -> Unit = {
        store.dismissSaveResult()
        editing = it
    }
    val list: @Composable (Modifier) -> Unit = { modifier ->
        RecordList(
            kind = kind,
            state = state,
            search = search,
            onSearch = { search = it },
            selectedId = shownEditing,
            onOpen = openEditor,
            onNew = { openEditor("") },
            onRefresh = { scope.launch { store.refresh() } },
            modifier = modifier,
        )
    }
    val editor: @Composable (String, Modifier) -> Unit = { id, modifier ->
        // Keyed by record, so switching records starts from that record's stored values.
        androidx.compose.runtime.key(kind, id) {
            RecordEditor(
                kind = kind,
                store = store,
                state = state,
                recordId = id.ifEmpty { null },
                location = location,
                userId = userId,
                onClose = { editing = null },
                onCreated = { editing = it },
                modifier = modifier,
            )
        }
    }
    val current = shownEditing
    when {
        current == null -> list(Modifier.fillMaxSize())
        wide -> Row(Modifier.fillMaxSize()) {
            list(Modifier.weight(1f).fillMaxHeight())
            VerticalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
            editor(current, Modifier.weight(1.2f).fillMaxHeight().background(UrjaTheme.colors.surface))
        }
        else -> editor(current, Modifier.fillMaxSize())
    }
}

@Composable
private fun gutter() = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) UrjaTheme.spacing.md else UrjaTheme.spacing.lg

@Composable
private fun RecordList(
    kind: CatalogKind,
    state: CatalogState,
    search: String,
    onSearch: (String) -> Unit,
    selectedId: String?,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier,
) {
    val spacing = UrjaTheme.spacing
    val query = search.trim().lowercase()
    val records = state.of(kind).filter { query.isEmpty() || it.name.lowercase().contains(query) || it.id.contains(query) }
    Column(modifier) {
        Column(Modifier.padding(horizontal = gutter(), vertical = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Column(Modifier.weight(1f)) {
                    state.updatedMillis?.let {
                        Text(LocalizationRegistry.t(Strings.catalog_last_updated, IstTime.formatTime(it)), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textMuted)
                    }
                }
                if (state.loading) {
                    CircularProgressIndicator(Modifier.size(UrjaTheme.sizes.spinnerInline), strokeWidth = UrjaTheme.sizes.spinnerStroke, color = UrjaTheme.colors.primary)
                } else {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, LocalizationRegistry.t(Strings.catalog_refresh), tint = UrjaTheme.colors.textSecondary)
                    }
                }
                UrjaButton(text = LocalizationRegistry.t(Strings.catalog_new), onClick = onNew, icon = Icons.Default.Add, enabled = state.loaded)
            }
            UrjaTextField(value = search, onValueChange = onSearch, label = LocalizationRegistry.t(Strings.catalog_search), modifier = Modifier.fillMaxWidth())
            val error = state.loadError
            when {
                !state.loaded && state.loading -> LoadingState(Modifier.fillMaxWidth().padding(spacing.xl))
                !state.loaded && error != null -> ErrorBanner(LocalizationRegistry.t(error.loadMessageKey), onRetry = onRefresh)
                state.stale && error != null -> {
                    StaleBanner(IstTime.formatTime(state.updatedMillis ?: 0), onRetry = if (state.loading) null else onRefresh)
                    if (error != AdminCallError.OFFLINE) ErrorBanner(LocalizationRegistry.t(error.loadMessageKey))
                }
            }
            if (kind.isContent && state.contentLoadError != null) ErrorBanner(LocalizationRegistry.t(Strings.content_unavailable), onRetry = onRefresh)
        }
        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)
        if (state.loaded && records.isEmpty()) {
            EmptyState(
                message = LocalizationRegistry.t(if (query.isEmpty()) Strings.catalog_empty else Strings.catalog_no_results),
                modifier = Modifier.fillMaxWidth().padding(spacing.xl),
            )
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = gutter(), vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            items(records, key = { it.id }) { record ->
                RecordRow(kind, record, selected = record.id == selectedId, onClick = { onOpen(record.id) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordRow(kind: CatalogKind, record: CatalogRecord, selected: Boolean, onClick: () -> Unit) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    UrjaCard(onClick = onClick, modifier = if (selected) Modifier.background(colors.primaryContainer, UrjaTheme.shapes.lg) else Modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(record.name, style = UrjaTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(summary(kind, record), style = UrjaTheme.type.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Flag(
                    LocalizationRegistry.t(if (record.published) Strings.catalog_published else Strings.catalog_draft),
                    if (record.published) colors.successContainer else colors.completedContainer,
                    if (record.published) colors.successInk else colors.completedInk,
                )
                if (record.isSample) Flag(LocalizationRegistry.t(Strings.catalog_sample), colors.warningContainer, colors.warningInk)
                Text(record.id, style = UrjaTheme.type.mono, color = colors.textMuted)
            }
        }
    }
}

/** One line under the name, from the fields that identify a record of this kind. */
private fun summary(kind: CatalogKind, record: CatalogRecord): String = when (kind) {
    CatalogKind.SPORTS -> listOfNotNull(record.text("category"), record.text("eraLink")).joinToString(" · ")
    CatalogKind.EVENTS -> listOfNotNull(record.text("sportId"), record.text("venueName")).joinToString(" · ")
    CatalogKind.COLLEGES -> listOfNotNull(record.text("shortName"), record.text("city")).joinToString(" · ")
    CatalogKind.TEAMS -> listOfNotNull(record.text("shortName"), record.text("collegeId"), record.text("eventId")).joinToString(" · ")
    CatalogKind.VENUES -> listOfNotNull(record.text("coordinatesLabel"), record.text("campusZone")?.takeIf { it.isNotBlank() }).joinToString(" · ")
    CatalogKind.FEST_CONFIG -> listOfNotNull(record.text("editionLabel"), record.text("hostInstitution")).joinToString(" · ")
    CatalogKind.ERA_CONTENT -> listOfNotNull(record.text("heroTitle")?.replace("\n", " "), record.text("primaryCta")).joinToString(" · ")
    CatalogKind.HERITAGE_SPORTS -> listOfNotNull(record.text("era"), record.text("traditionalTitle")?.takeIf { it.isNotBlank() }).joinToString(" · ")
    CatalogKind.LEGENDS -> listOfNotNull(record.text("sport"), record.text("headline")).joinToString(" · ")
    CatalogKind.PAST_EDITIONS -> listOfNotNull(record.text("tagline")).joinToString(" · ")
    CatalogKind.UDAAN_MILESTONES -> listOfNotNull(record.text("year"), record.text("title")).joinToString(" · ")
    CatalogKind.FUTURE_CHAMPIONS -> listOfNotNull(record.text("discipline"), record.text("badge")?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

@Composable
internal fun Flag(text: String, container: Color, ink: Color) {
    Text(
        text,
        style = UrjaTheme.type.caption,
        color = ink,
        modifier = Modifier.background(container, UrjaTheme.shapes.sm).padding(horizontal = UrjaTheme.spacing.sm, vertical = UrjaTheme.spacing.xxs),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordEditor(
    kind: CatalogKind,
    store: CatalogStore,
    state: CatalogState,
    recordId: String?,
    location: CurrentLocationSource?,
    userId: String?,
    onClose: () -> Unit,
    onCreated: (String) -> Unit,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    val record = recordId?.let { state.find(kind, it) }
    val original = remember(record) { record?.let { CatalogForm.toRaw(kind, it) } }
    // Restarts from the stored values when the record first arrives, e.g. a reload that lands
    // after the editor opened on a just-created record.
    var raw by remember(record?.id) { mutableStateOf(original ?: CatalogForm.defaults(kind)) }
    // A reload that brings a newer version (another editor, or a stale fact check, #14) replaces
    // the form text only while it's unedited, so what's on screen is what a check approves.
    var shownOriginal by remember(record?.id) { mutableStateOf(original) }
    LaunchedEffect(original) {
        if (original != null && original != shownOriginal) {
            if (raw == shownOriginal) raw = original
            shownOriginal = original
        }
    }
    // The form text of the last save sent, so a server refusal marks a field only until it changes.
    var sentRaw by remember { mutableStateOf<Map<String, String>?>(null) }
    // Collections with fixed IDs (fest settings, era cards) start on the first unused one.
    var newId by rememberSaveable {
        mutableStateOf(kind.fixedIds?.firstOrNull { id -> state.find(kind, id) == null } ?: kind.fixedIds?.firstOrNull() ?: kind.idPrefix)
    }
    var tried by rememberSaveable { mutableStateOf(false) }
    val isNew = recordId == null
    val problems = remember(raw, newId, state.records) {
        CatalogForm.validate(kind, raw, state.knownIds, newId.trim().takeIf { isNew }, existingId = recordId.takeIf { !isNew })
    }
    val saving = state.isSaving
    val title = LocalizationRegistry.t(
        if (isNew) Strings.catalog_new_title else Strings.catalog_edit_title,
        LocalizationRegistry.t(kind.page.titleKey),
    )
    val save: () -> Unit = {
        tried = true
        if (problems.isEmpty() && !saving) {
            val id = if (isNew) newId.trim() else recordId.orEmpty()
            sentRaw = raw
            scope.launch {
                val outcome = store.save(kind, id, raw, original)
                if (isNew && outcome is com.khetantechnologies.urjaadmin.catalog.SaveOutcome.Saved) onCreated(id)
            }
        }
    }
    val update: (String, String) -> Unit = { key, value -> raw = raw + (key to value) }

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = gutter(), vertical = spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary, modifier = Modifier.weight(1f).semantics { heading() })
            UrjaButton(text = LocalizationRegistry.t(Strings.catalog_back), onClick = onClose, variant = UrjaButtonVariant.TEXT, enabled = !saving)
        }
        SaveOutcomeLine(kind, recordId, state)
        if (record?.isSample == true) NoticeBanner(LocalizationRegistry.t(Strings.catalog_sample_note))
        if (!isNew) NoticeBanner(LocalizationRegistry.t(Strings.catalog_unpublish_hint))
        if (kind.factChecked && record != null) {
            FactCheckCard(record, userId, unsaved = raw != original, enabled = !saving, busy = saving) { scope.launch { store.factCheck(kind, record.id) } }
        }

        val fixedIds = kind.fixedIds
        if (isNew && fixedIds != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                fixedIds.filter { state.find(kind, it) == null }.forEach { id ->
                    UrjaFilterChip(id, newId == id, { newId = id }, enabled = !saving)
                }
            }
            problems.firstOrNull { it.field == "id" }?.let { Text(problemText(it), style = UrjaTheme.type.caption, color = UrjaTheme.colors.dangerInk) }
        } else if (isNew) {
            UrjaTextField(
                value = newId,
                onValueChange = { newId = it.lowercase() },
                label = LocalizationRegistry.t(Strings.catalog_id_label),
                helper = LocalizationRegistry.t(Strings.catalog_id_helper, kind.idPrefix.ifEmpty { "cricket" }),
                error = problems.firstOrNull { it.field == "id" }?.takeIf { tried || newId != kind.idPrefix }?.let(::problemText),
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(LocalizationRegistry.t(Strings.catalog_id_fixed, recordId), style = UrjaTheme.type.mono, color = UrjaTheme.colors.textMuted)
        }

        kind.fields.forEach { field ->
            val value = raw[field.key].orEmpty()
            val changed = original != null && original[field.key] != value
            val serverProblem = state.saveServerMessage?.takeIf {
                state.saveError == AdminCallError.INVALID_INPUT &&
                    serverFieldMatches(state.saveServerField, field.key) &&
                    sentRaw?.get(field.key) == value
            }
            val error = serverProblem
                ?: problems.firstOrNull { it.field == field.key }?.takeIf { tried || changed || (isNew && value.isNotEmpty()) }?.let(::problemText)
            FieldInput(kind, field, value, error, enabled = !saving, state = state, onChange = { update(field.key, it) })
            if (kind == CatalogKind.VENUES && field.key == "lng") {
                LocationButton(location, enabled = !saving) { lat, lng ->
                    raw = raw + ("lat" to lat) + ("lng" to lng)
                }
            }
        }

        if (tried && problems.isNotEmpty()) ErrorBanner(LocalizationRegistry.t(Strings.catalog_fix_fields))
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            UrjaButton(
                text = LocalizationRegistry.t(Strings.catalog_save),
                onClick = save,
                enabled = !saving && (problems.isEmpty() || !tried),
                loading = saving,
                modifier = Modifier.weight(1f),
            )
            UrjaButton(text = LocalizationRegistry.t(Strings.catalog_cancel), onClick = onClose, variant = UrjaButtonVariant.SECONDARY, enabled = !saving)
        }
    }
}

/** A server field path such as `players[2].name` or `eligibility.gender` belongs to a form field. */
private fun serverFieldMatches(serverField: String?, key: String): Boolean {
    val path = serverField ?: return false
    return path == key || path.startsWith("$key[") || path.startsWith("$key.") ||
        (key.startsWith("eligibility.") && path.startsWith(key))
}

/** The server's confirmation or refusal of the last save of this record. */
@Composable
private fun SaveOutcomeLine(kind: CatalogKind, recordId: String?, state: CatalogState) {
    val error = state.saveError
    if (error != null) {
        // The fact-check refusals (#14) have their own messages.
        when (state.saveServerReason) {
            "NOT_FACT_CHECKED" -> return ErrorBanner(LocalizationRegistry.t(Strings.factcheck_not_checked))
            "SAME_PERSON" -> return ErrorBanner(LocalizationRegistry.t(Strings.factcheck_same_person))
            "STALE" -> return ErrorBanner(LocalizationRegistry.t(Strings.factcheck_stale))
        }
        FixtureBlockReason.fromServer(state.saveServerReason)?.takeIf { it == FixtureBlockReason.SPORT_NOT_COORDINATED }
            ?.let { return ErrorBanner(LocalizationRegistry.t(it.messageKey)) }
        val message = buildString {
            append(LocalizationRegistry.t(error.messageKey))
            val server = state.saveServerMessage
            if (error.showsServerMessage && !server.isNullOrBlank()) append("\n").append(LocalizationRegistry.t(Strings.call_error_server_said, server))
            state.saveServerField?.let { append("\n").append(LocalizationRegistry.t(Strings.catalog_server_field, it)) }
        }
        ErrorBanner(message)
        return
    }
    val saved = state.lastSaved?.takeIf { it.kind == kind && (recordId == null || it.id == recordId) } ?: return
    if (saved.mergedIntoExisting) {
        NoticeBanner(
            LocalizationRegistry.t(Strings.catalog_saved_existing, saved.id, IstTime.formatTime(saved.atMillis)),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = UrjaTheme.colors.successInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
        Text(savedText(saved), style = UrjaTheme.type.label, color = UrjaTheme.colors.successInk)
    }
}

private fun savedText(saved: ConfirmedSave): String {
    val time = IstTime.formatTime(saved.atMillis)
    if (saved.factCheck) return LocalizationRegistry.t(Strings.factcheck_saved, saved.id, time)
    return LocalizationRegistry.t(
        when {
            saved.created -> Strings.catalog_saved_created
            saved.changed -> Strings.catalog_saved_changed
            else -> Strings.catalog_saved_unchanged
        },
        saved.id,
        time,
    )
}

private fun problemText(problem: FieldProblem): String {
    val args = if (problem.reason == FieldBlockReason.PATTERN) problem.args.map { LocalizationRegistry.t(it) } else problem.args
    return LocalizationRegistry.t(problem.reason.messageKey, *args.toTypedArray())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldInput(
    kind: CatalogKind,
    field: CatalogField,
    value: String,
    error: String?,
    enabled: Boolean,
    state: CatalogState,
    onChange: (String) -> Unit,
) {
    val label = LocalizationRegistry.t(field.labelKey)
    val helper = field.helperKey?.let { LocalizationRegistry.t(it) }
    val spacing = UrjaTheme.spacing
    when (field.type) {
        FieldType.BOOLEAN -> {
            val checked = value == "true"
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = UrjaTheme.sizes.touchTarget)
                    .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { onChange(it.toString()) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = UrjaTheme.type.label, color = UrjaTheme.colors.textPrimary)
                    helper?.let { Text(it, style = UrjaTheme.type.caption, color = UrjaTheme.colors.textSecondary) }
                }
                Switch(
                    checked = checked,
                    onCheckedChange = null,
                    enabled = enabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = UrjaTheme.colors.primary),
                )
            }
        }
        FieldType.CHOICE, FieldType.LINK -> {
            val options: List<Pair<String, String>> = if (field.type == FieldType.CHOICE) {
                field.choices.map { it to it }
            } else {
                state.of(field.link ?: kind).map { it.id to it.name }
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(label + if (field.required) " *" else "", style = UrjaTheme.type.label, color = UrjaTheme.colors.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (!field.required) UrjaFilterChip(LocalizationRegistry.t(Strings.catalog_none), value.isEmpty(), { onChange("") }, enabled = enabled)
                    options.forEach { (id, name) -> UrjaFilterChip(name, value == id, { onChange(id) }, enabled = enabled) }
                }
                helper?.let { Text(it, style = UrjaTheme.type.caption, color = UrjaTheme.colors.textSecondary) }
                error?.let { Text(it, style = UrjaTheme.type.caption, color = UrjaTheme.colors.dangerInk) }
            }
        }
        else -> UrjaTextField(
            value = value,
            onValueChange = onChange,
            label = label + if (field.required) " *" else "",
            helper = helper,
            error = error,
            enabled = enabled,
            singleLine = field.type !in setOf(FieldType.LONG_TEXT, FieldType.PLAYERS, FieldType.DAYS, FieldType.KEY_MOMENTS),
            keyboardOptions = KeyboardOptions(
                keyboardType = when (field.type) {
                    FieldType.WHOLE_NUMBER -> KeyboardType.Number
                    FieldType.DECIMAL -> KeyboardType.Decimal
                    FieldType.URL -> KeyboardType.Uri
                    else -> KeyboardType.Text
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** "Use my current location" for a venue (Android and iOS only; Desktop passes no source). */
@Composable
private fun LocationButton(location: CurrentLocationSource?, enabled: Boolean, onFound: (String, String) -> Unit) {
    val spacing = UrjaTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        if (location != null) {
            val scope = rememberCoroutineScope()
            var busy by remember { mutableStateOf(false) }
            var message by remember { mutableStateOf<String?>(null) }
            UrjaButton(
                text = LocalizationRegistry.t(if (busy) Strings.catalog_locating else Strings.catalog_use_location),
                onClick = {
                    busy = true
                    scope.launch {
                        // A platform failure counts as unavailable; only a precise fix fills the point.
                        val point = try {
                            location.pointForForm()
                        } catch (cancellation: CancellationException) {
                            busy = false
                            throw cancellation
                        }
                        message = when (point) {
                            is PointFromLocation.Use -> {
                                onFound(point.lat, point.lng)
                                point.accuracyMeters?.let { LocalizationRegistry.t(Strings.catalog_location_filled, it) }
                                    ?: LocalizationRegistry.t(Strings.location_filled_unknown)
                            }
                            is PointFromLocation.TooRough -> LocalizationRegistry.t(Strings.location_too_rough, point.accuracyMeters)
                            PointFromLocation.ApproximateOnly -> LocalizationRegistry.t(Strings.location_approximate)
                            PointFromLocation.Denied -> LocalizationRegistry.t(Strings.catalog_location_denied)
                            PointFromLocation.Unavailable -> LocalizationRegistry.t(Strings.catalog_location_unavailable)
                        }
                        busy = false
                    }
                },
                icon = Icons.Default.LocationOn,
                variant = UrjaButtonVariant.SECONDARY,
                enabled = enabled && !busy,
                loading = busy,
            )
            message?.let {
                Text(it, style = UrjaTheme.type.caption, color = UrjaTheme.colors.textSecondary, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        Text(LocalizationRegistry.t(Strings.catalog_map_note), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textMuted)
    }
}

/**
 * The fact-check state of a content record (#14, URJA-App#106): checked or not, and a button for
 * anyone other than the last editor. The server makes the same check.
 */
@Composable
private fun FactCheckCard(record: CatalogRecord, userId: String?, unsaved: Boolean, enabled: Boolean, busy: Boolean, onCheck: () -> Unit) {
    val checked = record.factCheckedBy != null && record.factCheckedBy != record.contentEditedBy
    val isEditor = userId != null && userId == record.contentEditedBy
    UrjaCard {
        Column(verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs)) {
            Text(LocalizationRegistry.t(Strings.factcheck_title), style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
            Text(
                LocalizationRegistry.t(if (checked) Strings.factcheck_done else Strings.factcheck_needed),
                style = UrjaTheme.type.bodySmall,
                color = if (checked) UrjaTheme.colors.successInk else UrjaTheme.colors.warningInk,
            )
            if (!checked) {
                if (isEditor) {
                    Text(LocalizationRegistry.t(Strings.factcheck_self), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textSecondary)
                } else {
                    // A check approves the saved version, so not while this form has other text.
                    if (unsaved) Text(LocalizationRegistry.t(Strings.factcheck_unsaved), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textSecondary)
                    UrjaButton(LocalizationRegistry.t(Strings.factcheck_button), onCheck, variant = UrjaButtonVariant.SECONDARY, enabled = enabled && !unsaved, loading = busy)
                }
            }
        }
    }
}
