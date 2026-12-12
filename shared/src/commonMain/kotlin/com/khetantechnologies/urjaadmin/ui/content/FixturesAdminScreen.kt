package com.khetantechnologies.urjaadmin.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.fixtures.BonusDraft
import com.khetantechnologies.urjaadmin.fixtures.FixtureBlockReason
import com.khetantechnologies.urjaadmin.fixtures.FixtureDraft
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditState
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureProblem
import com.khetantechnologies.urjaadmin.fixtures.FixtureRules
import com.khetantechnologies.urjaadmin.fixtures.isEditable
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.matches.kickoffTimeLabel
import com.khetantechnologies.urjaadmin.matches.visibleTo
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StatusChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaFilterChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch

/** Where the Fixtures page is, as text so it survives rotation and process death. */
private sealed interface FixturesView {
    data object List : FixturesView
    data class Edit(val id: String?) : FixturesView
    data object Import : FixturesView

    fun encode(): String = when (this) {
        List -> "list"
        Import -> "import"
        is Edit -> if (id == null) "new" else "edit:$id"
    }

    companion object {
        fun decode(text: String): FixturesView = when {
            text == "import" -> Import
            text == "new" -> Edit(null)
            text.startsWith("edit:") -> Edit(text.removePrefix("edit:"))
            else -> List
        }
    }
}

private val DraftSaver = Saver<FixtureDraft, String>(save = { it.encode() }, restore = { FixtureDraft.decode(it) })

/**
 * Content → Fixtures (ticket #11): every fixture including drafts, a form to create or edit an
 * upcoming one, and CSV import with a server dry run that must be confirmed before anything is
 * written. Every rule comes from the shared [FixtureRules]; clashes and locks come from the server.
 */
@Composable
fun FixturesAdminScreen(
    fixtures: FixturesStore,
    catalog: CatalogStore,
    edit: FixtureEditStore,
    desktop: Boolean,
    /** Narrows a coordinator to their own sports (#40); `null` shows everything loaded. */
    session: UserSession? = null,
) {
    val fixturesState by fixtures.state.collectAsState()
    val loadedCatalog by catalog.state.collectAsState()
    val catalogState = session?.let { loadedCatalog.visibleTo(it) } ?: loadedCatalog
    val shownMatches = session?.let { visibleTo(fixturesState.matches, it) } ?: fixturesState.matches
    val scope = rememberCoroutineScope()
    var viewText by rememberSaveable { mutableStateOf(FixturesView.List.encode()) }
    val view = FixturesView.decode(viewText)
    fun open(next: FixturesView) {
        // A form opened from the list never shows another fixture's save or refusal.
        if (next is FixturesView.Edit) edit.clearOutcome()
        viewText = next.encode()
    }
    LaunchedEffect(fixtures) { if (!fixtures.state.value.hasLoaded) fixtures.refresh() }
    LaunchedEffect(catalog) { if (!catalog.state.value.loaded) catalog.refresh() }

    when (val current = view) {
        FixturesView.List -> FixtureList(shownMatches, fixturesState.isInitialLoading, desktop, onNew = { open(FixturesView.Edit(null)) }, onImport = { open(FixturesView.Import) }, onOpen = { open(FixturesView.Edit(it)) })
        is FixturesView.Edit -> androidx.compose.runtime.key(current.id) {
            FixtureForm(
                match = current.id?.let { id -> shownMatches.firstOrNull { it.id == id } },
                catalog = catalogState,
                existingIds = fixturesState.matches.map { it.id }.toSet(),
                store = edit,
                // Straight to the saved fixture, keeping the "Saved" notice.
                onSaved = { id -> viewText = FixturesView.Edit(id).encode() },
                onClose = { open(FixturesView.List) },
                scope = scope,
            )
        }
        FixturesView.Import -> ImportPanel(edit, desktop, onClose = {
            edit.clearImport()
            open(FixturesView.List)
        })
    }
}

@Composable
private fun gutter() = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) UrjaTheme.spacing.md else UrjaTheme.spacing.lg

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixtureList(matches: List<AdminMatch>, loading: Boolean, desktop: Boolean, onNew: () -> Unit, onImport: () -> Unit, onOpen: (String) -> Unit) {
    val spacing = UrjaTheme.spacing
    Column(Modifier.fillMaxSize()) {
        FlowRow(Modifier.padding(horizontal = gutter(), vertical = spacing.sm), horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            UrjaButton(LocalizationRegistry.t(Strings.fixture_new), onNew, icon = Icons.Default.Add)
            UrjaButton(LocalizationRegistry.t(Strings.fixture_import), onImport, variant = UrjaButtonVariant.SECONDARY)
        }
        if (!desktop) NoticeBanner(LocalizationRegistry.t(Strings.import_desktop_note), Modifier.padding(horizontal = gutter()))
        if (loading) LoadingState(Modifier.fillMaxWidth().padding(spacing.xl))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = gutter(), vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            items(matches.sortedWith(compareBy({ it.dayNumber }, { it.kickoffAtMillis ?: Long.MAX_VALUE })), key = { it.id }) { match ->
                UrjaCard(onClick = { onOpen(match.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        StatusChip(match.status)
                        Flag(
                            LocalizationRegistry.t(if (match.published) Strings.fixture_published else Strings.fixture_draft),
                            if (match.published) UrjaTheme.colors.successContainer else UrjaTheme.colors.completedContainer,
                            if (match.published) UrjaTheme.colors.successInk else UrjaTheme.colors.completedInk,
                        )
                        if (match.isSample) Flag(LocalizationRegistry.t(Strings.catalog_sample), UrjaTheme.colors.warningContainer, UrjaTheme.colors.warningInk)
                    }
                    Text("${match.teamA} ${LocalizationRegistry.t(Strings.fixtures_versus)} ${match.teamB}", style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary)
                    Text(
                        listOf(match.sport, match.stage, match.dayLabel, kickoffTimeLabel(match), match.venueName).filter { it.isNotBlank() }.joinToString(LocalizationRegistry.t(Strings.list_separator)),
                        style = UrjaTheme.type.bodySmall,
                        color = UrjaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixtureForm(
    match: AdminMatch?,
    catalog: CatalogState,
    existingIds: Set<String>,
    store: FixtureEditStore,
    onSaved: (String) -> Unit,
    onClose: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val state by store.state.collectAsState()
    val spacing = UrjaTheme.spacing
    val original = remember(match?.id) { match?.let(FixtureDraft::from) }
    var draft by rememberSaveable(match?.id, stateSaver = DraftSaver) { mutableStateOf(original ?: FixtureDraft()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val isNew = original == null
    val editable = match?.isEditable() ?: true
    val problems = remember(draft, catalog, existingIds) { FixtureRules.validate(draft, catalog, existingIds, isNew) }
    fun error(field: String): String? = problems.firstOrNull { it.field == field }?.takeIf { tried }?.let { LocalizationRegistry.t(it.reason.messageKey) }
        ?: state.serverReason?.takeIf { state.serverField == field }?.let { LocalizationRegistry.t(it.messageKey) }
    val enabled = editable && !state.saving

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = gutter(), vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isNew) LocalizationRegistry.t(Strings.fixture_new_title) else LocalizationRegistry.t(Strings.fixture_edit_title, match?.id),
                    style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary, modifier = Modifier.weight(1f).semantics { heading() },
                )
                UrjaButton(LocalizationRegistry.t(Strings.catalog_back), onClose, variant = UrjaButtonVariant.TEXT, enabled = !state.saving)
            }
            Outcome(state)
            if (!editable) NoticeBanner(LocalizationRegistry.t(Strings.fixture_not_editable, match?.status?.name))
            if (!isNew) NoticeBanner(LocalizationRegistry.t(Strings.fixture_locked_note))

            if (isNew) Field(draft.id, { draft = draft.copy(id = it) }, Strings.fixture_field_id, error("id"), enabled, Strings.fixture_help_id)
            LinkChips(Strings.fixture_field_event, catalog, CatalogKind.EVENTS, draft.eventId, error("eventId"), enabled) {
                draft = draft.copy(eventId = it, venueId = draft.venueId.ifBlank { catalog.find(CatalogKind.EVENTS, it)?.text("venueId").orEmpty() })
            }
            val teams = catalog.of(CatalogKind.TEAMS).filter { draft.eventId.isBlank() || it.text("eventId") == draft.eventId }
            LinkChips(Strings.fixture_field_team_a, catalog, CatalogKind.TEAMS, draft.teamAId, error("teamAId"), enabled, teams.map { it.id }) { draft = draft.copy(teamAId = it) }
            LinkChips(Strings.fixture_field_team_b, catalog, CatalogKind.TEAMS, draft.teamBId, error("teamBId"), enabled, teams.map { it.id }) { draft = draft.copy(teamBId = it) }
            LinkChips(Strings.fixture_field_venue, catalog, CatalogKind.VENUES, draft.venueId, error("venueId"), enabled) { draft = draft.copy(venueId = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Field(draft.dayNumber, { draft = draft.copy(dayNumber = it) }, Strings.fixture_field_day, error("dayNumber"), enabled, keyboard = KeyboardType.Number, modifier = Modifier.weight(0.6f))
                Field(draft.date, { draft = draft.copy(date = it) }, Strings.fixture_field_date, error("date"), enabled, Strings.fixture_help_date, modifier = Modifier.weight(1f))
                Field(draft.time, { draft = draft.copy(time = it) }, Strings.fixture_field_time, error("time") ?: error("kickoffAt"), enabled, Strings.fixture_help_time, modifier = Modifier.weight(1f))
            }
            Field(draft.durationMinutes, { draft = draft.copy(durationMinutes = it) }, Strings.fixture_field_duration, error("durationMinutes"), enabled, Strings.fixture_help_duration, KeyboardType.Number)
            Field(draft.stage, { draft = draft.copy(stage = it) }, Strings.fixture_field_stage, error("stage"), enabled)
            Toggle(Strings.fixture_field_streamed, null, draft.isStreamed, enabled) { draft = draft.copy(isStreamed = it) }
            if (draft.isStreamed) Field(draft.streamChannel, { draft = draft.copy(streamChannel = it) }, Strings.fixture_field_channel, error("streamChannel"), enabled)
            Toggle(Strings.fixture_field_published, Strings.fixture_help_published, draft.published, enabled) { draft = draft.copy(published = it) }

            Questions(draft, catalog, problems, tried, enabled) { draft = it }

            if (tried && problems.isNotEmpty()) ErrorBanner(LocalizationRegistry.t(Strings.fixture_fix))
            UrjaButton(
                LocalizationRegistry.t(Strings.fixture_save),
                onClick = {
                    tried = true
                    if (problems.isEmpty()) scope.launch {
                        // Only a save the server confirmed moves on; a refused or skipped one stays here.
                        val saved = store.save(draft, original, catalog, existingIds).saved
                        if (saved != null) onSaved(saved.id)
                    }
                },
                enabled = enabled,
                loading = state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Questions(draft: FixtureDraft, catalog: CatalogState, problems: List<FixtureProblem>, tried: Boolean, enabled: Boolean, onChange: (FixtureDraft) -> Unit) {
    val spacing = UrjaTheme.spacing
    fun update(index: Int, question: BonusDraft) = onChange(draft.copy(bonusQuestions = draft.bonusQuestions.mapIndexed { i, q -> if (i == index) question else q }))
    fun error(field: String) = problems.firstOrNull { it.field == field }?.takeIf { tried }?.let { LocalizationRegistry.t(it.reason.messageKey) }
    Text(LocalizationRegistry.t(Strings.fixture_questions), style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
    Text(LocalizationRegistry.t(Strings.fixture_questions_hint), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
    draft.bonusQuestions.forEachIndexed { index, question ->
        val path = "bonusQuestions[$index]"
        UrjaCard {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    UrjaFilterChip(LocalizationRegistry.t(Strings.fixture_kind_margin), question.kind == "WINNING_MARGIN", { update(index, question.copy(kind = "WINNING_MARGIN")) }, enabled = enabled)
                    UrjaFilterChip(LocalizationRegistry.t(Strings.fixture_kind_top), question.kind == "TOP_PERFORMER", { update(index, question.copy(kind = "TOP_PERFORMER")) }, enabled = enabled)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Field(question.id, { update(index, question.copy(id = it.lowercase())) }, Strings.fixture_question_id, error("$path.id"), enabled, modifier = Modifier.weight(1f))
                    Field(question.reward, { update(index, question.copy(reward = it)) }, Strings.fixture_question_reward, error("$path.reward"), enabled, keyboard = KeyboardType.Number, modifier = Modifier.weight(0.6f))
                }
                Field(question.prompt, { update(index, question.copy(prompt = it)) }, Strings.fixture_question_prompt, error("$path.prompt"), enabled)
                UrjaTextField(question.options, { update(index, question.copy(options = it)) }, LocalizationRegistry.t(Strings.fixture_question_options), Modifier.fillMaxWidth(), error = error("$path.options"), enabled = enabled, singleLine = false)
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (question.kind == "TOP_PERFORMER") {
                        val players = FixtureRules.playerOptions(catalog, draft.teamAId, draft.teamBId)
                        UrjaButton(LocalizationRegistry.t(Strings.fixture_fill_players), { update(index, question.copy(options = players.joinToString("\n"))) }, variant = UrjaButtonVariant.SECONDARY, enabled = enabled && players.size >= 2)
                    }
                    UrjaButton(LocalizationRegistry.t(Strings.fixture_question_remove), { onChange(draft.copy(bonusQuestions = draft.bonusQuestions.filterIndexed { i, _ -> i != index })) }, variant = UrjaButtonVariant.TEXT, enabled = enabled)
                }
            }
        }
    }
    if (draft.bonusQuestions.size < FixtureRules.MAX_QUESTIONS) {
        UrjaButton(LocalizationRegistry.t(Strings.fixture_question_add), { onChange(draft.copy(bonusQuestions = draft.bonusQuestions + BonusDraft(id = "q${draft.bonusQuestions.size + 1}"))) }, variant = UrjaButtonVariant.SECONDARY, enabled = enabled)
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, labelKey: String, error: String?, enabled: Boolean, helperKey: String? = null, keyboard: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier.fillMaxWidth()) {
    UrjaTextField(value, onChange, LocalizationRegistry.t(labelKey), modifier, helper = helperKey?.let { LocalizationRegistry.t(it) }, error = error, enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkChips(labelKey: String, catalog: CatalogState, kind: CatalogKind, value: String, error: String?, enabled: Boolean, only: List<String>? = null, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs)) {
        Text(LocalizationRegistry.t(Strings.form_required_mark, LocalizationRegistry.t(labelKey)), style = UrjaTheme.type.label, color = UrjaTheme.colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
            catalog.of(kind).filter { only == null || it.id in only }.forEach { record ->
                UrjaFilterChip(record.name, record.id == value, { onPick(record.id) }, enabled = enabled)
            }
        }
        error?.let { Text(it, style = UrjaTheme.type.caption, color = UrjaTheme.colors.dangerInk) }
    }
}

@Composable
private fun Toggle(labelKey: String, helperKey: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = UrjaTheme.sizes.touchTarget).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(LocalizationRegistry.t(labelKey), style = UrjaTheme.type.label, color = UrjaTheme.colors.textPrimary)
            helperKey?.let { Text(LocalizationRegistry.t(it), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textSecondary) }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = UrjaTheme.colors.primary))
    }
}

@Composable
private fun Outcome(state: FixtureEditState) {
    val error = state.error
    if (error != null) {
        val text = state.serverReason?.let { LocalizationRegistry.t(it.messageKey) }
            ?: (LocalizationRegistry.t(error.messageKey) + (state.serverMessage?.takeIf { error.showsServerMessage }?.let { "\n" + LocalizationRegistry.t(Strings.call_error_server_said, it) } ?: ""))
        ErrorBanner(text)
        return
    }
    val saved = state.lastSaved ?: return
    val time = state.savedAtMillis?.let(IstTime::formatTime).orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs), modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = UrjaTheme.colors.successInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
        Text(
            LocalizationRegistry.t(
                when {
                    saved.created -> Strings.fixture_saved_created
                    saved.changed -> Strings.fixture_saved_changed
                    else -> Strings.fixture_saved_unchanged
                },
                saved.id,
                time,
            ),
            style = UrjaTheme.type.label,
            color = UrjaTheme.colors.successInk,
        )
    }
}

/** CSV import: paste, check with the server (dry run), then confirm to commit. */
@Composable
private fun ImportPanel(store: FixtureEditStore, desktop: Boolean, onClose: () -> Unit) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    var csv by rememberSaveable { mutableStateOf("") }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = gutter(), vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(LocalizationRegistry.t(Strings.import_title), style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary, modifier = Modifier.weight(1f).semantics { heading() })
                UrjaButton(LocalizationRegistry.t(Strings.catalog_back), onClose, variant = UrjaButtonVariant.TEXT, enabled = !state.importing)
            }
            Text(LocalizationRegistry.t(Strings.import_hint), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
            if (!desktop) NoticeBanner(LocalizationRegistry.t(Strings.import_desktop_note))
            UrjaTextField(csv, { csv = it; store.clearImport() }, LocalizationRegistry.t(Strings.import_csv_label), Modifier.fillMaxWidth(), singleLine = false, enabled = !state.importing)
            UrjaButton(LocalizationRegistry.t(Strings.import_check), { scope.launch { store.dryRun(csv) } }, variant = UrjaButtonVariant.SECONDARY, enabled = csv.isNotBlank() && !state.importing, loading = state.importing && state.dryRun == null)

            if (state.badHeader) ErrorBanner(LocalizationRegistry.t(Strings.import_bad_header))
            state.importRows.forEach { row ->
                val problem = row.error ?: return@forEach
                Text(LocalizationRegistry.t(Strings.import_row_unreadable, row.line, LocalizationRegistry.t(problem.messageKey)), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.dangerInk)
            }
            state.dryRun?.let { result ->
                if (result.valid) NoticeBanner(LocalizationRegistry.t(Strings.import_valid)) else ErrorBanner(LocalizationRegistry.t(Strings.import_invalid))
                result.rows.forEach { row ->
                    val id = row.id ?: "?"
                    val reason = FixtureBlockReason.fromServer(row.errorReason)
                    Text(
                        when {
                            row.errorMessage != null -> LocalizationRegistry.t(Strings.import_row_error, id, reason?.let { LocalizationRegistry.t(it.messageKey) } ?: row.errorMessage)
                            row.action == "create" -> LocalizationRegistry.t(Strings.import_row_create, id)
                            row.action == "update" -> LocalizationRegistry.t(Strings.import_row_update, id)
                            else -> LocalizationRegistry.t(Strings.import_row_unchanged, id)
                        },
                        style = UrjaTheme.type.mono,
                        color = if (row.errorMessage != null) UrjaTheme.colors.dangerInk else UrjaTheme.colors.textPrimary,
                    )
                }
                if (result.valid) {
                    UrjaButton(
                        LocalizationRegistry.t(Strings.import_commit, result.rows.size),
                        { scope.launch { store.commitImport() } },
                        enabled = !state.importing,
                        loading = state.importing,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            state.committed?.takeIf { it.committed }?.let {
                Text(LocalizationRegistry.t(Strings.import_committed, it.rows.size), style = UrjaTheme.type.label, color = UrjaTheme.colors.successInk, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            state.error?.let { error ->
                ErrorBanner(
                    LocalizationRegistry.t(error.messageKey) +
                        (state.serverMessage?.takeIf { error.showsServerMessage }?.let { "\n" + LocalizationRegistry.t(Strings.call_error_server_said, it) } ?: ""),
                )
            }
        }
    }
}
