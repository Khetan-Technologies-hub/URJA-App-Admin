package com.khetantechnologies.urjaadmin.ui.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.fixtures.CsvFileTooLargeException
import com.khetantechnologies.urjaadmin.fixtures.FixtureBlockReason
import com.khetantechnologies.urjaadmin.fixtures.FixtureEditStore
import com.khetantechnologies.urjaadmin.fixtures.canCommitImport
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.ui.components.ConfirmationDialog
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * CSV import (#41): choose a file (Desktop) or paste, check it with the server (a dry run, nothing
 * written), read the diff, then confirm to commit exactly those rows. Without a valid dry run of the
 * rows now shown, nothing can be committed.
 */
@Composable
internal fun ScheduleImport(store: FixtureEditStore, pickCsv: (suspend () -> String?)?, wide: Boolean, onClose: () -> Unit) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    var csv by rememberSaveable { mutableStateOf("") }
    var confirmCount by rememberSaveable { mutableStateOf<Int?>(null) }
    var fileError by rememberSaveable { mutableStateOf<String?>(null) }
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.xl
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = gutter, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                if (!wide) {
                    IconButton(onClick = onClose, enabled = !state.importing) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, LocalizationRegistry.t(Strings.action_back), tint = UrjaTheme.colors.textPrimary)
                    }
                }
                Text(LocalizationRegistry.t(Strings.import_title), style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary, modifier = Modifier.weight(1f).semantics { heading() })
            }
            Text(LocalizationRegistry.t(Strings.import_hint), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
            if (pickCsv != null) {
                UrjaButton(
                    LocalizationRegistry.t(Strings.schedule_import_file),
                    {
                        scope.launch {
                            fileError = null
                            try {
                                pickCsv()?.let {
                                    csv = it
                                    store.clearImport()
                                }
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (failure: CsvFileTooLargeException) {
                                fileError = Strings.schedule_import_file_too_large
                            } catch (failure: Exception) {
                                fileError = Strings.schedule_import_file_failed
                            }
                        }
                    },
                    variant = UrjaButtonVariant.SECONDARY,
                    enabled = !state.importing,
                )
            }
            fileError?.let { ErrorBanner(LocalizationRegistry.t(it)) }
            UrjaTextField(csv, { csv = it; store.clearImport() }, LocalizationRegistry.t(Strings.import_csv_label), Modifier.fillMaxWidth(), singleLine = false, enabled = !state.importing)
            UrjaButton(
                LocalizationRegistry.t(Strings.import_check),
                { scope.launch { store.dryRun(csv) } },
                variant = UrjaButtonVariant.SECONDARY,
                enabled = csv.isNotBlank() && !state.importing,
                loading = state.importing && state.dryRun == null,
            )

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
                UrjaButton(
                    LocalizationRegistry.t(Strings.import_commit, result.rows.size),
                    { confirmCount = result.rows.size },
                    enabled = state.canCommitImport,
                    modifier = Modifier.fillMaxWidth(),
                )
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
            UrjaButton(LocalizationRegistry.t(Strings.action_cancel), onClose, variant = UrjaButtonVariant.TEXT, enabled = !state.importing)
        }
    }
    confirmCount?.let { count ->
        ConfirmationDialog(
            title = LocalizationRegistry.t(Strings.schedule_import_confirm_title, count),
            body = LocalizationRegistry.t(Strings.schedule_import_confirm_body),
            confirmLabel = LocalizationRegistry.t(Strings.action_confirm),
            destructive = false,
            confirming = state.importing,
            onDismiss = { confirmCount = null },
            onConfirm = { scope.launch { store.commitImport(); confirmCount = null } },
        )
    }
}
