package com.khetantechnologies.urjaadmin.ui.matches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.FinalBlockReason
import com.khetantechnologies.urjaadmin.matches.FinalResultDraft
import com.khetantechnologies.urjaadmin.matches.MatchAction
import com.khetantechnologies.urjaadmin.matches.MatchUpdateState
import com.khetantechnologies.urjaadmin.matches.finalDraftFor
import com.khetantechnologies.urjaadmin.matches.finalDraftFromSaved
import com.khetantechnologies.urjaadmin.matches.toSaved
import com.khetantechnologies.urjaadmin.matches.normaliseScore
import com.khetantechnologies.urjaadmin.matches.unansweredQuestions
import com.khetantechnologies.urjaadmin.matches.validateFinalResult
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme

private val DraftSaver = Saver<FinalResultDraft, ArrayList<String>>(save = { it.toSaved() }, restore = { finalDraftFromSaved(it) })

/**
 * The final-result form for a LIVE match (ticket #8, specification §6.4): final scores, the winner
 * and an official answer for every bonus question. Nothing is preselected. "Review result" stays
 * disabled until [validateFinalResult] passes, and opens a confirmation that lists the result and
 * says it can't be changed.
 */
@Composable
internal fun FinalResultSection(
    match: AdminMatch,
    role: AdminRole?,
    state: MatchUpdateState,
    onFinalise: (FinalResultDraft) -> Unit,
    onCancel: () -> Unit,
    onEdit: () -> Unit,
) {
    // Saveable, so a rotation or process death keeps the scores, winner and answers chosen so far.
    var draft by rememberSaveable(match.id, stateSaver = DraftSaver) { mutableStateOf(finalDraftFor(match)) }
    var confirming by remember(match.id) { mutableStateOf(false) }
    val sending = state.sending == MatchAction.FINALISE
    val blocked = remember(match, role, draft) { validateFinalResult(match, role, draft) }
    val update = { next: FinalResultDraft ->
        draft = next
        onEdit()
    }

    Text(
        LocalizationRegistry.t(Strings.final_title),
        style = UrjaTheme.type.title,
        color = UrjaTheme.colors.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
    SubHeading(LocalizationRegistry.t(Strings.final_scores))
    val helper = LocalizationRegistry.t(Strings.match_score_helper)
    UrjaTextField(
        value = draft.scoreA,
        onValueChange = { update(draft.copy(scoreA = it)) },
        label = LocalizationRegistry.t(Strings.match_score_label, match.teamAShort.ifBlank { match.teamA }),
        helper = helper,
        error = scoreError(blocked, FinalBlockReason.SCORE_A_EMPTY, FinalBlockReason.SCORE_A_TOO_LONG),
        enabled = !state.isSending,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    UrjaTextField(
        value = draft.scoreB,
        onValueChange = { update(draft.copy(scoreB = it)) },
        label = LocalizationRegistry.t(Strings.match_score_label, match.teamBShort.ifBlank { match.teamB }),
        helper = helper,
        error = scoreError(blocked, FinalBlockReason.SCORE_B_EMPTY, FinalBlockReason.SCORE_B_TOO_LONG),
        enabled = !state.isSending,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )

    SubHeading(LocalizationRegistry.t(Strings.final_winner))
    ChoiceGroup(
        options = listOf(match.teamA, match.teamB),
        selected = draft.winner,
        enabled = !state.isSending,
        onSelect = { update(draft.copy(winner = it)) },
    )

    SubHeading(LocalizationRegistry.t(Strings.final_answers))
    if (match.bonusQuestions.isEmpty()) Muted(LocalizationRegistry.t(Strings.final_no_questions))
    match.bonusQuestions.forEach { question ->
        Text(
            LocalizationRegistry.t(Strings.final_question, question.prompt, question.pointsReward.toString()),
            style = UrjaTheme.type.label,
            color = UrjaTheme.colors.textPrimary,
        )
        ChoiceGroup(
            options = question.options,
            selected = draft.answers[question.id],
            enabled = !state.isSending,
            onSelect = { update(draft.copy(answers = draft.answers + (question.id to it))) },
        )
    }

    val remaining = (if (draft.winner == null) 1 else 0) + unansweredQuestions(match, draft).size
    if (remaining > 0) Muted(LocalizationRegistry.t(Strings.final_remaining, remaining.toString()))
    blocked.firstOrNull {
        it == FinalBlockReason.NOT_ALLOWED || it == FinalBlockReason.MATCH_NOT_LIVE ||
            it == FinalBlockReason.WINNER_INVALID || it == FinalBlockReason.ANSWER_INVALID
    }?.let { Muted(LocalizationRegistry.t(it.messageKey)) }

    UrjaButton(
        text = LocalizationRegistry.t(Strings.final_review),
        onClick = { confirming = true },
        icon = Icons.Default.Star,
        enabled = blocked.isEmpty() && !state.isSending,
        loading = sending,
        modifier = Modifier.fillMaxWidth(),
    )
    UrjaButton(
        text = LocalizationRegistry.t(Strings.final_cancel),
        onClick = onCancel,
        variant = UrjaButtonVariant.TEXT,
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        enabled = !state.isSending,
        modifier = Modifier.fillMaxWidth(),
    )

    // Locked while in flight; closes once the server answers, and the panel shows the outcome.
    var wasSending by remember { mutableStateOf(false) }
    LaunchedEffect(sending) {
        if (wasSending && !sending) confirming = false
        wasSending = sending
    }
    if (confirming) {
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.final_confirm_title, matchTitle(match)),
            body = confirmBody(match, draft),
            confirmLabel = LocalizationRegistry.t(Strings.final_confirm_button),
            onConfirm = { onFinalise(draft) },
            onDismiss = { confirming = false },
            // The result can never be changed, so the button carries the warning style.
            destructive = true,
            confirming = sending,
        )
    }
}

private fun confirmBody(match: AdminMatch, draft: FinalResultDraft): String {
    val answers = match.bonusQuestions.joinToString("\n") { question ->
        LocalizationRegistry.t(Strings.final_confirm_answer, question.prompt, draft.answers[question.id].orEmpty())
    }
    return LocalizationRegistry.t(
        Strings.final_confirm_body,
        normaliseScore(draft.scoreA),
        normaliseScore(draft.scoreB),
        draft.winner.orEmpty(),
        answers,
    )
}

private fun scoreError(blocked: List<FinalBlockReason>, vararg reasons: FinalBlockReason): String? =
    blocked.firstOrNull { it in reasons }?.let { LocalizationRegistry.t(it.messageKey) }

/** One choice from [options], as radio buttons; nothing is selected until the user picks. */
@Composable
private fun ChoiceGroup(options: List<String>, selected: String?, enabled: Boolean, onSelect: (String) -> Unit) {
    val colors = UrjaTheme.colors
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = UrjaTheme.sizes.touchTarget)
                    .selectable(selected = option == selected, enabled = enabled, role = Role.RadioButton) { onSelect(option) },
            ) {
                RadioButton(
                    selected = option == selected,
                    onClick = null,
                    enabled = enabled,
                    colors = RadioButtonDefaults.colors(selectedColor = colors.primary, unselectedColor = colors.textSecondary),
                )
                Text(option, style = UrjaTheme.type.body, color = colors.textPrimary)
            }
        }
    }
}

@Composable
private fun SubHeading(text: String) {
    Text(
        text,
        style = UrjaTheme.type.caption,
        color = UrjaTheme.colors.textMuted,
        modifier = Modifier.semantics { heading() },
    )
}

/** A completed match's official result, read only. */
@Composable
internal fun CompletedResult(match: AdminMatch) {
    val winner = match.officialWinner ?: return
    Column(verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs)) {
        SubHeading(LocalizationRegistry.t(Strings.final_result))
        Text(LocalizationRegistry.t(Strings.final_winner_line, winner), style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary)
        match.bonusQuestions.forEach { question ->
            val answer = question.officialAnswer ?: match.officialBonusAnswers[question.id] ?: return@forEach
            Text(
                LocalizationRegistry.t(Strings.final_confirm_answer, question.prompt, answer),
                style = UrjaTheme.type.bodySmall,
                color = UrjaTheme.colors.textSecondary,
            )
        }
    }
}
