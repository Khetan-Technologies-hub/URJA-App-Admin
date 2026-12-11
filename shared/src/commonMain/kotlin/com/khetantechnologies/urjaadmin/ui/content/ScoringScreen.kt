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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.scoring.CounterDisplay
import com.khetantechnologies.urjaadmin.scoring.EffectText
import com.khetantechnologies.urjaadmin.scoring.ScoringBlockReason
import com.khetantechnologies.urjaadmin.scoring.ScoringButton
import com.khetantechnologies.urjaadmin.scoring.ScoringCounter
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinition
import com.khetantechnologies.urjaadmin.scoring.ScoringEngine
import com.khetantechnologies.urjaadmin.scoring.ScoringPresets
import com.khetantechnologies.urjaadmin.scoring.ScoringProblem
import com.khetantechnologies.urjaadmin.scoring.ScoringRules
import com.khetantechnologies.urjaadmin.scoring.Side
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaFilterChip
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import com.khetantechnologies.urjaadmin.scoring.ScoringPaths
import com.khetantechnologies.urjaadmin.scoring.ScoringStartSource
import com.khetantechnologies.urjaadmin.scoring.ScoringStarts
import kotlinx.coroutines.launch

/**
 * Sports and their score buttons (ticket #19). The list shows each sport's scoring status; the
 * editor sets counters, buttons and the score text, with a preview board to try them. It's
 * checked with the shared [ScoringRules] (the server's rules) and saved only through `upsertSport`.
 */
@Composable
fun ScoringScreen(store: CatalogStore) {
    val state by store.state.collectAsState()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(store) { if (!store.state.value.loaded) store.refresh() }
    val sport = editing?.let { state.find(CatalogKind.SPORTS, it) }
    if (sport != null) {
        androidx.compose.runtime.key(sport.id) {
            ScoringEditor(store, state, sport, onClose = {
                store.dismissSaveResult()
                editing = null
            })
        }
        return
    }
    SportList(state, onOpen = {
        store.dismissSaveResult()
        editing = it
    })
}

@Composable
private fun gutter() = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) UrjaTheme.spacing.md else UrjaTheme.spacing.lg

@Composable
private fun SportList(state: CatalogState, onOpen: (String) -> Unit) {
    val spacing = UrjaTheme.spacing
    val error = state.loadError
    when {
        !state.loaded && state.loading -> return LoadingState(Modifier.fillMaxSize())
        !state.loaded && error != null -> return ErrorBanner(LocalizationRegistry.t(error.loadMessageKey), Modifier.padding(spacing.lg))
        state.loaded && state.of(CatalogKind.SPORTS).isEmpty() -> return EmptyState(LocalizationRegistry.t(Strings.catalog_empty), Modifier.fillMaxSize())
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = gutter(), vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        items(state.of(CatalogKind.SPORTS), key = { it.id }) { sport ->
            val definition = sport.scoring
            UrjaCard(onClick = { onOpen(sport.id) }) {
                Text(sport.name, style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary)
                Text(
                    if (definition == null) LocalizationRegistry.t(Strings.scoring_not_set_up)
                    else LocalizationRegistry.t(Strings.scoring_buttons_count, definition.buttons.size) + " · " + definition.scoreTemplate,
                    style = UrjaTheme.type.bodySmall,
                    color = if (definition == null) UrjaTheme.colors.warningInk else UrjaTheme.colors.textSecondary,
                )
            }
        }
    }
}

/** An editable counter: text fields plus display type and the main flag. */
private data class CounterRow(val key: String, val label: String, val display: CounterDisplay, val main: Boolean)

/** An editable button; effects are text such as `runs+6, balls+1`. */
private data class ButtonRow(val id: String, val label: String, val shortcut: String, val effects: String)

private fun rowsOf(d: ScoringDefinition): Triple<List<CounterRow>, List<ButtonRow>, String> {
    return Triple(
        d.counters.map { CounterRow(it.key, it.label, it.display, it.main) },
        d.buttons.map { ButtonRow(it.id, it.label, it.shortcut.orEmpty(), EffectText.format(it.effects)) },
        d.scoreTemplate,
    )
}

/** The definition the rows describe, or `null` while a button's effects can't be read. */
private fun definitionOf(counters: List<CounterRow>, buttons: List<ButtonRow>, template: String): ScoringDefinition? {
    val parsed = buttons.map { row ->
        ScoringButton(row.id.trim(), row.label.trim(), row.shortcut.trim().ifEmpty { null }, EffectText.parse(row.effects) ?: return null)
    }
    return ScoringDefinition(counters.map { ScoringCounter(it.key.trim(), it.label.trim(), it.display, it.main) }, parsed, template.trim())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScoringEditor(store: CatalogStore, state: CatalogState, sport: CatalogRecord, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    // Saved definition, else the sport's own preset, else blank: never another sport's preset.
    val start = remember(sport.id) { ScoringStarts.startFor(sport.id, sport.scoring) }
    val initial = remember(sport.id) { rowsOf(start.definition) }
    var counters by remember { mutableStateOf(initial.first) }
    var buttons by remember { mutableStateOf(initial.second) }
    var template by remember { mutableStateOf(initial.third) }
    var tried by remember { mutableStateOf(false) }
    val definition = definitionOf(counters, buttons, template)
    val problems = remember(definition) { definition?.let(ScoringRules::validate).orEmpty() }
    val saving = state.isSaving
    val canSave = definition != null && problems.isEmpty() && !saving

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = gutter(), vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    LocalizationRegistry.t(Strings.scoring_edit_title, sport.name),
                    style = UrjaTheme.type.title,
                    color = UrjaTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                UrjaButton(LocalizationRegistry.t(Strings.catalog_back), onClose, variant = UrjaButtonVariant.TEXT, enabled = !saving)
            }
            Outcome(sport, state)
            if (sport.scoring == null) {
                NoticeBanner(
                    when (start.source) {
                        ScoringStartSource.PRESET -> LocalizationRegistry.t(Strings.scoring_start_preset, start.presetName.orEmpty())
                        else -> LocalizationRegistry.t(Strings.scoring_start_blank)
                    },
                )
            }

            // Presets
            SectionLabel(Strings.scoring_presets, Strings.scoring_preset_hint)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                ScoringPresets.all.forEach { (name, preset) ->
                    UrjaFilterChip(name, selected = false, enabled = !saving, onClick = {
                        val rows = rowsOf(preset)
                        counters = rows.first
                        buttons = rows.second
                        template = rows.third
                    })
                }
            }
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)

            // Counters
            SectionLabel(Strings.scoring_counters, Strings.scoring_counters_hint)
            counters.forEachIndexed { index, row ->
                UrjaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            UrjaTextField(row.key, { v -> counters = counters.replace(index, row.copy(key = v.lowercase())) }, LocalizationRegistry.t(Strings.scoring_counter_key), Modifier.weight(1f), enabled = !saving)
                            UrjaTextField(row.label, { v -> counters = counters.replace(index, row.copy(label = v)) }, LocalizationRegistry.t(Strings.scoring_counter_label), Modifier.weight(1f), enabled = !saving)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            CounterDisplay.entries.forEach { display ->
                                UrjaFilterChip(displayLabel(display), row.display == display, { counters = counters.replace(index, row.copy(display = display)) }, enabled = !saving)
                            }
                            UrjaFilterChip(
                                LocalizationRegistry.t(Strings.scoring_counter_main),
                                row.main,
                                { counters = counters.mapIndexed { i, c -> c.copy(main = i == index) } },
                                enabled = !saving,
                            )
                            UrjaButton(LocalizationRegistry.t(Strings.scoring_remove), { counters = counters.filterIndexed { i, _ -> i != index } }, variant = UrjaButtonVariant.TEXT, enabled = !saving && counters.size > 1)
                        }
                        ProblemsFor(problems, "counters[$index]", tried)
                    }
                }
            }
            if (counters.size < ScoringRules.MAX_COUNTERS) {
                UrjaButton(LocalizationRegistry.t(Strings.scoring_add_counter), { counters = counters + CounterRow("count${counters.size + 1}", "Count", CounterDisplay.NUMBER, counters.isEmpty()) }, variant = UrjaButtonVariant.SECONDARY, enabled = !saving)
            }
            ProblemsFor(problems, "counters", tried, exact = true)
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)

            // Buttons
            SectionLabel(Strings.scoring_buttons, Strings.scoring_buttons_hint)
            buttons.forEachIndexed { index, row ->
                UrjaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            UrjaTextField(row.label, { v -> buttons = buttons.replace(index, row.copy(label = v)) }, LocalizationRegistry.t(Strings.scoring_button_label), Modifier.weight(1.4f), enabled = !saving)
                            UrjaTextField(row.id, { v -> buttons = buttons.replace(index, row.copy(id = v.lowercase())) }, LocalizationRegistry.t(Strings.scoring_button_id), Modifier.weight(1f), enabled = !saving)
                            UrjaTextField(row.shortcut, { v -> buttons = buttons.replace(index, row.copy(shortcut = v.lowercase().take(1))) }, LocalizationRegistry.t(Strings.scoring_button_shortcut), Modifier.weight(0.6f), enabled = !saving)
                        }
                        val unreadable = EffectText.parse(row.effects) == null
                        UrjaTextField(
                            row.effects,
                            { v -> buttons = buttons.replace(index, row.copy(effects = v)) },
                            LocalizationRegistry.t(Strings.scoring_button_effects),
                            Modifier.fillMaxWidth(),
                            error = if (unreadable) LocalizationRegistry.t(Strings.scoring_effects_unreadable) else null,
                            enabled = !saving,
                        )
                        ProblemsFor(problems, "buttons[$index]", tried)
                        UrjaButton(LocalizationRegistry.t(Strings.scoring_remove), { buttons = buttons.filterIndexed { i, _ -> i != index } }, variant = UrjaButtonVariant.TEXT, enabled = !saving && buttons.size > 1)
                    }
                }
            }
            if (buttons.size < ScoringRules.MAX_BUTTONS) {
                val firstKey = counters.firstOrNull { it.main }?.key ?: counters.firstOrNull()?.key ?: "points"
                UrjaButton(
                    LocalizationRegistry.t(Strings.scoring_add_button),
                    { buttons = buttons + ButtonRow("button${buttons.size + 1}", "+1", "", "$firstKey+1") },
                    variant = UrjaButtonVariant.SECONDARY,
                    enabled = !saving,
                )
            }
            ProblemsFor(problems, "buttons", tried, exact = true)
            HorizontalDivider(thickness = UrjaTheme.sizes.border, color = UrjaTheme.colors.divider)

            // Template
            UrjaTextField(
                template,
                { template = it },
                LocalizationRegistry.t(Strings.scoring_template),
                Modifier.fillMaxWidth(),
                helper = LocalizationRegistry.t(Strings.scoring_template_hint),
                enabled = !saving,
            )
            definition?.let {
                val sample = ScoringRules.sampleScore(it)
                Text(LocalizationRegistry.t(Strings.scoring_template_sample, sample, sample.length), style = UrjaTheme.type.mono, color = UrjaTheme.colors.textMuted)
            }
            ProblemsFor(problems, "scoreTemplate", tried = true)

            definition?.takeIf { problems.isEmpty() }?.let { Preview(it) }

            if (tried && !canSave && !saving) ErrorBanner(LocalizationRegistry.t(Strings.scoring_fix))
            UrjaButton(
                LocalizationRegistry.t(Strings.scoring_save),
                onClick = {
                    tried = true
                    if (canSave && definition != null) scope.launch { store.saveScoring(sport.id, definition) }
                },
                enabled = !saving,
                loading = saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun <T> List<T>.replace(index: Int, value: T): List<T> = mapIndexed { i, old -> if (i == index) value else old }

private fun displayLabel(display: CounterDisplay): String = LocalizationRegistry.t(
    when (display) {
        CounterDisplay.NUMBER -> Strings.scoring_display_number
        CounterDisplay.OVERS_FROM_BALLS -> Strings.scoring_display_overs
        CounterDisplay.GAMES -> Strings.scoring_display_games
    },
)

@Composable
private fun SectionLabel(titleKey: String, hintKey: String) {
    Column(verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xxs)) {
        Text(LocalizationRegistry.t(titleKey), style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
        Text(LocalizationRegistry.t(hintKey), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
    }
}

/** The shared rule's problems under [path]: that part itself and, unless [exact], its children. */
@Composable
private fun ProblemsFor(problems: List<ScoringProblem>, path: String, tried: Boolean, exact: Boolean = false) {
    problems.filter { if (exact) it.path == path else it.path == path || it.path.startsWith("$path.") }
        .filter { tried || it.reason != ScoringBlockReason.SCORING_INVALID }
        .map { it.message() }
        .distinct()
        .forEach { Text(it, style = UrjaTheme.type.caption, color = UrjaTheme.colors.dangerInk) }
}

/** The scorer's board for this definition, to try the buttons. Nothing is sent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Preview(definition: ScoringDefinition) {
    val spacing = UrjaTheme.spacing
    var board by remember(definition) { mutableStateOf(ScoringEngine.start(definition)) }
    var side by remember { mutableStateOf(Side.A) }
    UrjaCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            SectionLabel(Strings.scoring_preview, Strings.scoring_preview_hint)
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.lg), modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Column(Modifier.weight(1f)) {
                    Text(LocalizationRegistry.t(Strings.scoring_team_a), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textMuted)
                    Text(board.scoreA, style = UrjaTheme.type.score, color = UrjaTheme.colors.textPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text(LocalizationRegistry.t(Strings.scoring_team_b), style = UrjaTheme.type.caption, color = UrjaTheme.colors.textMuted)
                    Text(board.scoreB, style = UrjaTheme.type.score, color = UrjaTheme.colors.textPrimary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                UrjaFilterChip(LocalizationRegistry.t(Strings.scoring_team_a), side == Side.A, { side = Side.A })
                UrjaFilterChip(LocalizationRegistry.t(Strings.scoring_team_b), side == Side.B, { side = Side.B })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                definition.buttons.forEach { button ->
                    UrjaButton(button.label, { board = ScoringEngine.press(board, side, button.id) }, variant = UrjaButtonVariant.SECONDARY)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                UrjaButton(LocalizationRegistry.t(Strings.scoring_undo), { board = ScoringEngine.undo(board) }, variant = UrjaButtonVariant.TEXT, enabled = board.canUndo)
                UrjaButton(LocalizationRegistry.t(Strings.scoring_reset), { board = ScoringEngine.start(definition) }, variant = UrjaButtonVariant.TEXT, enabled = board.canUndo)
            }
        }
    }
}

/** The server's answer to the last save of this sport's scoring. */
@Composable
private fun Outcome(sport: CatalogRecord, state: CatalogState) {
    val error = state.saveError
    if (error != null) {
        val reason = ScoringBlockReason.fromServer(state.saveServerReason)
        val message = buildString {
            append(LocalizationRegistry.t(reason?.messageKey ?: error.messageKey, ScoringPaths.describe(state.saveServerField.orEmpty())))
            val server = state.saveServerMessage
            if (reason == null && error.showsServerMessage && !server.isNullOrBlank()) {
                append("\n").append(LocalizationRegistry.t(Strings.call_error_server_said, server))
            }
        }
        ErrorBanner(message)
        return
    }
    val saved = state.lastSaved?.takeIf { it.kind == CatalogKind.SPORTS && it.id == sport.id } ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = UrjaTheme.colors.successInk, modifier = Modifier.size(UrjaTheme.sizes.iconSmall))
        Text(
            LocalizationRegistry.t(if (saved.changed) Strings.scoring_saved else Strings.scoring_unchanged, sport.name, IstTime.formatTime(saved.atMillis)),
            style = UrjaTheme.type.label,
            color = UrjaTheme.colors.successInk,
        )
    }
}
