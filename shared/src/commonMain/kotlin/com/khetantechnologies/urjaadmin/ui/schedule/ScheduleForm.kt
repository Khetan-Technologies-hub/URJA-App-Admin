package com.khetantechnologies.urjaadmin.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.fixtures.BonusDraft
import com.khetantechnologies.urjaadmin.fixtures.FixtureDraft
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditState
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.fixtures.FixtureProblem
import com.khetantechnologies.urjaadmin.fixtures.FixtureRules
import com.khetantechnologies.urjaadmin.fixtures.bannerError
import com.khetantechnologies.urjaadmin.fixtures.fieldError
import com.khetantechnologies.urjaadmin.fixtures.isEditable
import com.khetantechnologies.urjaadmin.fixtures.mergedIntoExisting
import com.khetantechnologies.urjaadmin.fixtures.questionError
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.ui.components.DraftChip
import com.khetantechnologies.urjaadmin.ui.components.DropdownOption
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaDropdownField
import com.khetantechnologies.urjaadmin.ui.components.UrjaFilterChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val DraftSaver = Saver<FixtureDraft, String>(save = { it.encode() }, restore = { FixtureDraft.decode(it) })

/**
 * The match form of the Schedule section (#41): event, stage, teams, venue and an IST kick-off in
 * a grid (one column on narrow windows), then streaming and bonus questions. [catalogView] is what
 * this account may pick from; every rule is the shared [FixtureRules]. A save is confirmed only by
 * the server: a refusal is shown on the field it names, or in a banner when it names none.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleForm(
    match: AdminMatch?,
    catalogView: CatalogState,
    catalogState: CatalogState,
    allMatches: List<AdminMatch>,
    store: FixtureEditStore,
    wide: Boolean,
    /** A coordinator's form lists only their sports' events; say so. */
    scopedToSports: Boolean,
    onSaved: (String) -> Unit,
    onClose: () -> Unit,
    onRetryCatalog: () -> Unit,
    scope: CoroutineScope,
) {
    val state by store.state.collectAsState()
    val spacing = UrjaTheme.spacing
    val colors = UrjaTheme.colors
    val original = remember(match?.id) { match?.let(FixtureDraft::from) }
    var draft by rememberSaveable(match?.id, stateSaver = DraftSaver) { mutableStateOf(original ?: FixtureDraft(dayNumber = "")) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val isNew = original == null
    val editable = match?.isEditable() ?: true
    val existingIds = remember(allMatches) { allMatches.map { it.id }.toSet() }
    val toSend = FixtureRules.withId(draft, existingIds, isNew)
    val problems = remember(toSend, catalogView, existingIds) { FixtureRules.validate(toSend, catalogView, existingIds, isNew) }
    // Editing a field forgets the server's refusal of it.
    fun change(field: String, next: FixtureDraft) {
        draft = next
        store.clearFieldError(field)
    }
    fun required(key: String) = LocalizationRegistry.t(Strings.form_required_mark, LocalizationRegistry.t(key))
    fun fieldError(field: String): String? = state.fieldError(field)
        ?: problems.firstOrNull { FixtureRules.formField(it.field) == field }?.takeIf { tried }?.let { LocalizationRegistry.t(it.reason.messageKey) }
    val enabled = editable && !state.saving
    val twoColumns = UrjaTheme.widthClass != WindowWidthClass.COMPACT
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.xl

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = gutter, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                if (!wide) {
                    IconButton(onClick = onClose, enabled = !state.saving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, LocalizationRegistry.t(Strings.action_back), tint = colors.textPrimary)
                    }
                }
                Text(
                    original?.stage?.takeIf { it.isNotBlank() } ?: LocalizationRegistry.t(Strings.schedule_form_new_title),
                    style = UrjaTheme.type.title,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (!draft.published) DraftChip()
            }
            Outcome(state, original?.stage?.takeIf { it.isNotBlank() } ?: draft.stage.trim())
            state.bannerError(draft.bonusQuestions.size)?.let { ErrorBanner(it) }
            if (!editable) NoticeBanner(LocalizationRegistry.t(Strings.fixture_not_editable, match?.status?.name))
            if (!isNew) NoticeBanner(LocalizationRegistry.t(Strings.fixture_locked_note))
            if (catalogState.loaded && catalogView.of(CatalogKind.EVENTS).isEmpty()) NoticeBanner(LocalizationRegistry.t(Strings.schedule_no_events))
            when {
                catalogState.loading && !catalogState.loaded -> LoadingState(Modifier.fillMaxWidth())
                !catalogState.loaded && catalogState.loadError != null ->
                    ErrorBanner(LocalizationRegistry.t(catalogState.loadError!!.loadMessageKey), onRetry = onRetryCatalog)
            }

            val events = catalogView.of(CatalogKind.EVENTS).map { DropdownOption(it.id, it.name) }
            val teams = catalogView.of(CatalogKind.TEAMS).filter { draft.eventId.isNotBlank() && it.text("eventId") == draft.eventId }.map { DropdownOption(it.id, it.name) }
            val venues = catalogView.of(CatalogKind.VENUES).map { DropdownOption(it.id, it.name) }
            val pick = LocalizationRegistry.t(Strings.schedule_select)
            val teamHelp = when {
                draft.eventId.isBlank() -> LocalizationRegistry.t(Strings.schedule_event_first)
                teams.isEmpty() && catalogState.loaded -> LocalizationRegistry.t(Strings.schedule_no_teams)
                else -> null
            }

            FieldPair(
                twoColumns,
                {
                    UrjaDropdownField(
                        required(Strings.fixture_field_event), draft.eventId, events,
                        onSelect = { id ->
                            change("eventId", draft.copy(
                                eventId = id,
                                venueId = draft.venueId.ifBlank { catalogView.find(CatalogKind.EVENTS, id)?.text("venueId").orEmpty() },
                                // A team of another event can't stay.
                                teamAId = draft.teamAId.takeIf { t -> catalogView.find(CatalogKind.TEAMS, t)?.text("eventId") == id }.orEmpty(),
                                teamBId = draft.teamBId.takeIf { t -> catalogView.find(CatalogKind.TEAMS, t)?.text("eventId") == id }.orEmpty(),
                            ))
                        },
                        placeholder = pick, helper = if (scopedToSports) LocalizationRegistry.t(Strings.schedule_help_event) else null, error = fieldError("eventId"), enabled = enabled,
                    )
                },
                { TextField(draft.stage, { change("stage", draft.copy(stage = it)) }, Strings.fixture_field_stage, fieldError("stage"), enabled) },
            )
            FieldPair(
                twoColumns,
                { UrjaDropdownField(required(Strings.fixture_field_team_a), draft.teamAId, teams, { change("teamAId", draft.copy(teamAId = it)) }, pick, helper = teamHelp, error = fieldError("teamAId"), enabled = enabled) },
                { UrjaDropdownField(required(Strings.fixture_field_team_b), draft.teamBId, teams, { change("teamBId", draft.copy(teamBId = it)) }, pick, helper = teamHelp, error = fieldError("teamBId"), enabled = enabled) },
            )
            FieldPair(
                twoColumns,
                { UrjaDropdownField(required(Strings.fixture_field_venue), draft.venueId, venues, { change("venueId", draft.copy(venueId = it)) }, pick, error = fieldError("venueId"), enabled = enabled) },
                {
                    KickoffField(draft, fieldError("kickoff"), enabled) { picked ->
                        // A new match on a day that already has fixtures takes that fest day.
                        change("kickoff", if (isNew) picked.copy(dayNumber = FixtureRules.dayNumberOn(picked.date, allMatches) ?: picked.dayNumber) else picked)
                    }
                },
            )
            FieldPair(
                twoColumns,
                { TextField(draft.dayNumber, { change("dayNumber", draft.copy(dayNumber = it)) }, Strings.fixture_field_day, fieldError("dayNumber"), enabled, keyboard = KeyboardType.Number) },
                { TextField(draft.durationMinutes, { change("durationMinutes", draft.copy(durationMinutes = it)) }, Strings.fixture_field_duration, fieldError("durationMinutes"), enabled, Strings.fixture_help_duration, KeyboardType.Number) },
            )

            Text(LocalizationRegistry.t(Strings.schedule_more_options), style = UrjaTheme.type.eyebrow, color = colors.primaryInk, modifier = Modifier.padding(top = spacing.sm).semantics { heading() })
            Toggle(Strings.fixture_field_streamed, draft.isStreamed, enabled) { draft = draft.copy(isStreamed = it) }
            if (draft.isStreamed) TextField(draft.streamChannel, { change("streamChannel", draft.copy(streamChannel = it)) }, Strings.fixture_field_channel, fieldError("streamChannel"), enabled, required = false)
            Questions(draft, catalogView, problems, tried, enabled, state) { change("bonusQuestions", it) }

            if (tried && problems.isNotEmpty()) ErrorBanner(LocalizationRegistry.t(Strings.fixture_fix))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.heightIn(min = UrjaTheme.sizes.touchTarget).toggleable(draft.published, enabled = enabled, role = Role.Checkbox) { draft = draft.copy(published = it) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(draft.published, onCheckedChange = null, enabled = enabled, colors = CheckboxDefaults.colors(checkedColor = colors.primary, checkmarkColor = colors.onPrimary, uncheckedColor = colors.outline))
                    Text(LocalizationRegistry.t(Strings.schedule_publish), style = UrjaTheme.type.label, color = colors.textPrimary, modifier = Modifier.padding(start = spacing.sm))
                }
                UrjaButton(LocalizationRegistry.t(Strings.action_cancel), onClose, variant = UrjaButtonVariant.SECONDARY, enabled = !state.saving)
                UrjaButton(
                    LocalizationRegistry.t(Strings.schedule_save),
                    onClick = {
                        tried = true
                        if (problems.isEmpty()) scope.launch {
                            // Only a save the server confirmed moves on; a refused or skipped one stays here.
                            val saved = store.save(toSend, original, catalogView, existingIds).saved
                            if (saved != null) onSaved(saved.id)
                        }
                    },
                    enabled = enabled,
                    loading = state.saving,
                )
            }
        }
    }
}

/** Two fields side by side, or stacked when [twoColumns] is off. */
@Composable
private fun FieldPair(twoColumns: Boolean, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    if (twoColumns) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.md)) {
            Box(Modifier.weight(1f)) { left() }
            Box(Modifier.weight(1f)) { right() }
        }
    } else {
        left()
        right()
    }
}

/**
 * The kick-off as `Wed 11 Dec · 04:30 PM`: tap to pick the date, then the time. Both are IST
 * whatever the device's zone; the picker's UTC-day value is converted by the draft, not here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KickoffField(draft: FixtureDraft, error: String?, enabled: Boolean, onChange: (FixtureDraft) -> Unit) {
    val colors = UrjaTheme.colors
    val spacing = UrjaTheme.spacing
    var step by rememberSaveable { mutableStateOf(0) }
    val label = LocalizationRegistry.t(Strings.schedule_field_kickoff)
    val shown = draft.kickoffDisplay
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(LocalizationRegistry.t(Strings.form_required_mark, label), style = UrjaTheme.type.label, color = colors.textSecondary)
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = UrjaTheme.sizes.fieldHeight).semantics {
                contentDescription = label + (shown?.let { ", $it" } ?: "")
                if (error != null) error(error)
            }.clickable(enabled = enabled, role = Role.Button) { step = 1 },
            shape = UrjaTheme.shapes.md,
            color = if (enabled) colors.surface else colors.surfaceAlt,
            border = BorderStroke(UrjaTheme.sizes.border, if (error != null) colors.danger else if (enabled) colors.outline else colors.divider),
        ) {
            Row(Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    shown ?: LocalizationRegistry.t(Strings.schedule_kickoff_empty),
                    style = UrjaTheme.type.mono,
                    color = if (!enabled) colors.textDisabled else if (shown == null) colors.textMuted else colors.textPrimary,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Default.DateRange, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(UrjaTheme.sizes.icon))
            }
        }
        if (error != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = colors.dangerInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
                Text(error, style = UrjaTheme.type.caption, color = colors.dangerInk)
            }
        } else {
            Text(LocalizationRegistry.t(Strings.schedule_help_kickoff), style = UrjaTheme.type.caption, color = colors.textMuted)
        }
    }
    if (step == 1) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = draft.pickerMillis)
        DatePickerDialog(
            onDismissRequest = { step = 0 },
            confirmButton = {
                UrjaButton(LocalizationRegistry.t(Strings.schedule_ok), {
                    picker.selectedDateMillis?.let { onChange(draft.withPickedMillis(it)) }
                    step = 2
                }, variant = UrjaButtonVariant.TEXT, enabled = picker.selectedDateMillis != null)
            },
            dismissButton = { UrjaButton(LocalizationRegistry.t(Strings.action_cancel), { step = 0 }, variant = UrjaButtonVariant.TEXT) },
        ) { DatePicker(picker) }
    }
    if (step == 2) {
        val picker = rememberTimePickerState(initialHour = draft.pickerHour, initialMinute = draft.pickerMinute, is24Hour = false)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text(LocalizationRegistry.t(Strings.schedule_pick_time), style = UrjaTheme.type.title) },
            text = { TimePicker(picker) },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            shape = UrjaTheme.shapes.lg,
            confirmButton = { UrjaButton(LocalizationRegistry.t(Strings.schedule_ok), { onChange(draft.withTime(picker.hour, picker.minute)); step = 0 }) },
            dismissButton = { UrjaButton(LocalizationRegistry.t(Strings.action_cancel), { step = 0 }, variant = UrjaButtonVariant.TEXT) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Questions(draft: FixtureDraft, catalog: CatalogState, problems: List<FixtureProblem>, tried: Boolean, enabled: Boolean, state: FixtureEditState, onChange: (FixtureDraft) -> Unit) {
    val spacing = UrjaTheme.spacing
    fun update(index: Int, question: BonusDraft) = onChange(draft.copy(bonusQuestions = draft.bonusQuestions.mapIndexed { i, q -> if (i == index) question else q }))
    fun error(field: String) = state.questionError(field)
        ?: problems.firstOrNull { it.field == field }?.takeIf { tried }?.let { LocalizationRegistry.t(it.reason.messageKey) }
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
                    TextField(question.id, { update(index, question.copy(id = it.lowercase())) }, Strings.fixture_question_id, error("$path.id"), enabled, modifier = Modifier.weight(1f))
                    TextField(question.reward, { update(index, question.copy(reward = it)) }, Strings.fixture_question_reward, error("$path.reward"), enabled, keyboard = KeyboardType.Number, modifier = Modifier.weight(0.6f))
                }
                TextField(question.prompt, { update(index, question.copy(prompt = it)) }, Strings.fixture_question_prompt, error("$path.prompt"), enabled)
                UrjaTextField(question.options, { update(index, question.copy(options = it)) }, LocalizationRegistry.t(Strings.fixture_question_options), Modifier.fillMaxWidth(), error = error("$path.options"), enabled = enabled, singleLine = false)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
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
private fun TextField(value: String, onChange: (String) -> Unit, labelKey: String, error: String?, enabled: Boolean, helperKey: String? = null, keyboard: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier.fillMaxWidth(), required: Boolean = true) {
    UrjaTextField(value, onChange, if (required) LocalizationRegistry.t(Strings.form_required_mark, LocalizationRegistry.t(labelKey)) else LocalizationRegistry.t(labelKey), modifier, helper = helperKey?.let { LocalizationRegistry.t(it) }, error = error, enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}

@Composable
private fun Toggle(labelKey: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = UrjaTheme.sizes.touchTarget).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(LocalizationRegistry.t(labelKey), style = UrjaTheme.type.label, color = UrjaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = UrjaTheme.colors.primary))
    }
}

/** The server-confirmed save, announced politely; a refusal is shown by the form, never here. */
@Composable
private fun Outcome(state: FixtureEditState, name: String) {
    if (state.error != null) return
    val saved = state.lastSaved ?: return
    if (state.mergedIntoExisting) {
        NoticeBanner(LocalizationRegistry.t(Strings.schedule_saved_existing, name), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        return
    }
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
                name,
                time,
            ),
            style = UrjaTheme.type.label,
            color = UrjaTheme.colors.successInk,
        )
    }
}
