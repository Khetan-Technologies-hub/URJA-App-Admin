package com.khetantechnologies.urjaadmin.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.sampleCheck
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch

/**
 * The sample-content check (spec §6.1 step 8, ticket #14): every catalogue and fest-content record
 * still marked as sample, grouped by collection. Opening one goes to its editor ([onOpen]).
 * An empty list counts as clear only when every collection loaded.
 */
@Composable
fun SampleCheckScreen(store: CatalogStore, onOpen: (CatalogKind, String) -> Unit) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    val colors = UrjaTheme.colors
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.lg
    val refresh: () -> Unit = { scope.launch { store.refresh() } }

    LaunchedEffect(store) { if (!store.state.value.loaded) store.refresh() }

    val check = state.sampleCheck()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = gutter, vertical = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    state.updatedMillis?.let {
                        Text(LocalizationRegistry.t(Strings.catalog_last_updated, IstTime.formatTime(it)), style = UrjaTheme.type.caption, color = colors.textMuted)
                    }
                }
                if (state.loading) {
                    CircularProgressIndicator(Modifier.size(UrjaTheme.sizes.spinnerInline), strokeWidth = UrjaTheme.sizes.spinnerStroke, color = colors.primary)
                } else {
                    IconButton(onClick = refresh) {
                        Icon(Icons.Default.Refresh, LocalizationRegistry.t(Strings.catalog_refresh), tint = colors.textSecondary)
                    }
                }
            }
            val error = state.loadError
            val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            when {
                !state.loaded && state.loading -> LoadingState(Modifier.fillMaxWidth().padding(spacing.xl))
                !state.loaded && error != null -> ErrorBanner(LocalizationRegistry.t(error.loadMessageKey), onRetry = refresh)
                !check.complete -> ErrorBanner(LocalizationRegistry.t(Strings.sample_incomplete), modifier = live, onRetry = if (state.loading) null else refresh)
                check.clear -> UrjaCard(modifier = live) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.successInk)
                        Text(LocalizationRegistry.t(Strings.sample_clear), style = UrjaTheme.type.body, color = colors.successInk)
                    }
                }
                else -> NoticeBanner(LocalizationRegistry.t(Strings.sample_remaining, check.records.size), modifier = live)
            }
            Text(LocalizationRegistry.t(Strings.sample_scope), style = UrjaTheme.type.caption, color = colors.textSecondary)
            if (check.records.isNotEmpty()) {
                Text(LocalizationRegistry.t(Strings.sample_open_hint), style = UrjaTheme.type.caption, color = colors.textSecondary)
            }
        }
        HorizontalDivider(thickness = UrjaTheme.sizes.border, color = colors.divider)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = gutter, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            check.byKind.forEach { (kind, records) ->
                item(key = "header-${kind.name}") {
                    Text(
                        "${LocalizationRegistry.t(kind.page.titleKey)} · ${records.size}",
                        style = UrjaTheme.type.subtitle,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(top = spacing.sm).semantics { heading() },
                    )
                }
                items(records, key = { "${kind.name}/${it.id}" }) { record ->
                    RecordRow(kind, record, selected = false, onClick = { onOpen(kind, record.id) })
                }
            }
        }
    }
}
