package com.khetantechnologies.urjaadmin.ui.leaderboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.leaderboard.LEADERBOARD_TOP_N
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardStore
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.StaleBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch

private fun t(key: String, vararg args: Any?): String = LocalizationRegistry.t(key, *args)

/**
 * The Leaderboard section (ticket #10): the current leader, then the top athletes and colleges by
 * leaderboard points, exactly as the server returned them. Refresh on demand; a failed refresh
 * keeps the last boards, labelled stale.
 */
@Composable
fun LeaderboardScreen(store: LeaderboardStore) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.lg
    LaunchedEffect(store) { store.loadIfNeeded() }
    val refresh = { scope.launch { store.refresh() }; Unit }
    val boards = state.boards

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = gutter, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    NoticeBanner(t(Strings.leaderboard_points_note))
                    val errorKey = state.errorKey
                    when {
                        boards == null && state.loading -> LoadingState(Modifier.fillMaxWidth())
                        boards == null && errorKey != null -> ErrorBanner(t(errorKey), onRetry = refresh)
                        state.stale -> StaleBanner(IstTime.formatTime(state.receivedAtMillis ?: 0), onRetry = refresh)
                    }
                    if (boards != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                boards.updatedAtMillis?.let { t(Strings.leaderboard_updated, IstTime.formatTime(it)) }.orEmpty(),
                                style = UrjaTheme.type.bodySmall,
                                color = UrjaTheme.colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            UrjaButton(t(Strings.leaderboard_refresh), onClick = refresh, variant = UrjaButtonVariant.TEXT, icon = Icons.Default.Refresh, loading = state.loading)
                        }
                    }
                }
            }
            if (boards != null) {
                item {
                    UrjaCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            val leaders = boards.leaders
                            Heading(t(if (leaders.size > 1) Strings.leaderboard_joint_leaders else Strings.leaderboard_leader))
                            if (leaders.isEmpty()) {
                                Text(t(Strings.leaderboard_no_leader), style = UrjaTheme.type.body, color = UrjaTheme.colors.textSecondary)
                            } else {
                                // Athletes tied at the top share the lead; none is picked over the others.
                                leaders.forEach { leader ->
                                    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                                        Text(leader.displayName, style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary)
                                        if (leader.college.isNotBlank()) Text(leader.college, style = UrjaTheme.type.body, color = UrjaTheme.colors.textSecondary)
                                    }
                                }
                                Text("${t(Strings.leaderboard_points)}: ${leaders.first().leaderboardPoints}", style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary)
                            }
                        }
                    }
                }
                // Before any grading both boards are empty; the leader card already says so.
                if (boards.individual.isNotEmpty()) {
                    item { Heading(t(Strings.leaderboard_individual, LEADERBOARD_TOP_N.toString())) }
                    // Keyed by position: tied athletes share a rank and may share a name.
                    itemsIndexed(boards.individual.take(LEADERBOARD_TOP_N), key = { index, _ -> "athlete_$index" }) { _, row ->
                        BoardRow(t(Strings.leaderboard_row, row.rank.toString(), row.displayName), row.college, row.leaderboardPoints)
                    }
                    item { Heading(t(Strings.leaderboard_colleges, LEADERBOARD_TOP_N.toString())) }
                    if (boards.colleges.isEmpty()) item { EmptyState(t(Strings.leaderboard_no_colleges)) }
                    itemsIndexed(boards.colleges.take(LEADERBOARD_TOP_N), key = { index, _ -> "college_$index" }) { _, row ->
                        BoardRow(t(Strings.leaderboard_row, row.rank.toString(), row.college), t(Strings.leaderboard_college_members, row.members.toString()), row.leaderboardPoints)
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
}

@Composable
private fun BoardRow(title: String, subtitle: String, points: Int) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = UrjaTheme.type.subtitle, color = UrjaTheme.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
        }
        Text(t(Strings.leaderboard_row_points, points.toString()), style = UrjaTheme.type.mono, color = UrjaTheme.colors.textPrimary)
    }
}
