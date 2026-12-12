package com.khetantechnologies.urjaadmin.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry.t
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.components.DataTable
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.StaleBanner
import com.khetantechnologies.urjaadmin.ui.components.StatusChip
import com.khetantechnologies.urjaadmin.ui.components.TableColumn
import com.khetantechnologies.urjaadmin.ui.components.TableText
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass

private data class SampleRow(val matchKey: String, val venueKey: String, val timeKey: String, val status: MatchStatus)

private val sampleRows = listOf(
    SampleRow(Strings.sample_row1_match, Strings.sample_row1_venue, Strings.sample_row1_time, MatchStatus.LIVE),
    SampleRow(Strings.sample_row2_match, Strings.sample_row2_venue, Strings.sample_row2_time, MatchStatus.UPCOMING),
    SampleRow(Strings.sample_row3_match, Strings.sample_row3_venue, Strings.sample_row3_time, MatchStatus.COMPLETED),
)

/** Sample screen showing every design-system component, for review on all three platforms. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComponentGallery(modifier: Modifier = Modifier) {
    val spacing = UrjaTheme.spacing
    val sizes = UrjaTheme.sizes
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.lg else spacing.xl
    var validScore by rememberSaveable { mutableStateOf("42") }
    var invalidScore by rememberSaveable { mutableStateOf("-3") }
    var dialogOpen by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(gutter),
        verticalArrangement = Arrangement.spacedBy(spacing.xl),
    ) {
        GallerySection(t(Strings.gallery_buttons)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                UrjaButton(t(Strings.sample_button_primary), onClick = {}, icon = Icons.Default.PlayArrow)
                UrjaButton(t(Strings.sample_button_secondary), onClick = {}, variant = UrjaButtonVariant.SECONDARY)
                UrjaButton(t(Strings.sample_button_danger), onClick = {}, variant = UrjaButtonVariant.DANGER)
                UrjaButton(t(Strings.sample_button_text), onClick = {}, variant = UrjaButtonVariant.TEXT)
                UrjaButton(t(Strings.sample_button_busy), onClick = {}, loading = true)
                UrjaButton(t(Strings.sample_button_primary), onClick = {}, enabled = false)
            }
        }

        GallerySection(t(Strings.gallery_inputs)) {
            Column(Modifier.widthIn(max = sizes.formMaxWidth), verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
                UrjaTextField(
                    value = validScore,
                    onValueChange = { validScore = it },
                    label = t(Strings.sample_field_label),
                    helper = t(Strings.sample_field_helper),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                UrjaTextField(
                    value = invalidScore,
                    onValueChange = { invalidScore = it },
                    label = t(Strings.sample_field_label),
                    error = t(Strings.sample_field_error),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }

        GallerySection(t(Strings.gallery_chips)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                MatchStatus.entries.forEach { StatusChip(it) }
            }
        }

        GallerySection(t(Strings.gallery_cards)) {
            UrjaCard(Modifier.widthIn(max = sizes.formMaxWidth).fillMaxWidth(), onClick = {}, era = UrjaTheme.colors.eraUdaan) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(
                        t(Strings.sample_card_title),
                        style = UrjaTheme.type.subtitle,
                        color = UrjaTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    StatusChip(MatchStatus.LIVE)
                }
                Text(t(Strings.sample_card_meta), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textMuted)
                Text(t(Strings.sample_card_score), style = UrjaTheme.type.score, color = UrjaTheme.colors.textPrimary)
            }
        }

        GallerySection(t(Strings.gallery_table)) {
            DataTable(
                columns = listOf(
                    TableColumn(t(Strings.table_match), minWidth = sizes.tableColumnMinWidth * 2, weight = 2f) { row: SampleRow -> TableText(t(row.matchKey)) },
                    TableColumn(t(Strings.table_venue), minWidth = sizes.tableColumnMinWidth) { row: SampleRow -> TableText(t(row.venueKey)) },
                    TableColumn(t(Strings.table_time), minWidth = sizes.tableColumnMinWidth, weight = 0.7f) { row: SampleRow -> TableText(t(row.timeKey), monospace = true) },
                    TableColumn(t(Strings.table_status), minWidth = sizes.tableColumnMinWidth * 1.25f) { row: SampleRow -> StatusChip(row.status) },
                ),
                rows = sampleRows,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        GallerySection(t(Strings.gallery_dialog)) {
            UrjaButton(t(Strings.sample_dialog_open), onClick = { dialogOpen = true }, variant = UrjaButtonVariant.SECONDARY)
            if (dialogOpen) {
                ConfirmationDialog(
                    title = t(Strings.sample_dialog_title),
                    body = t(Strings.sample_dialog_body),
                    confirmLabel = t(Strings.sample_button_danger),
                    onConfirm = { dialogOpen = false },
                    onDismiss = { dialogOpen = false },
                )
            }
        }

        GallerySection(t(Strings.gallery_banners)) {
            ErrorBanner(t(Strings.error_offline), onRetry = {})
            StaleBanner(t(Strings.sample_last_updated), onRetry = {})
        }

        GallerySection(t(Strings.gallery_states)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
                UrjaCard(Modifier.widthIn(max = sizes.dialogMaxWidth)) { EmptyState(t(Strings.no_data)) }
                UrjaCard(Modifier.widthIn(max = sizes.dialogMaxWidth)) { LoadingState() }
            }
        }
    }
}

@Composable
private fun GallerySection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.md)) {
        Text(
            title,
            style = UrjaTheme.type.title,
            color = UrjaTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}
