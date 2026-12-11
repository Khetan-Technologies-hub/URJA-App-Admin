package com.khetantechnologies.urjaadmin.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.checkin.CheckInSite
import com.khetantechnologies.urjaadmin.checkin.CheckInSitesStore
import com.khetantechnologies.urjaadmin.checkin.SiteBlockReason
import com.khetantechnologies.urjaadmin.checkin.SiteDraft
import com.khetantechnologies.urjaadmin.checkin.SiteSaveOutcome
import com.khetantechnologies.urjaadmin.checkin.canEditCheckInSites
import com.khetantechnologies.urjaadmin.checkin.mapLink
import com.khetantechnologies.urjaadmin.checkin.toDraft
import com.khetantechnologies.urjaadmin.checkin.toSite
import com.khetantechnologies.urjaadmin.checkin.validateSite
import com.khetantechnologies.urjaadmin.checkin.venueOptions
import com.khetantechnologies.urjaadmin.checkin.venuesForSport
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.location.PointFromLocation
import com.khetantechnologies.urjaadmin.location.formatCoordinate
import com.khetantechnologies.urjaadmin.location.pointForForm
import com.khetantechnologies.urjaadmin.matches.IstTime
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.components.EmptyState
import com.khetantechnologies.urjaadmin.ui.components.ErrorBanner
import com.khetantechnologies.urjaadmin.ui.components.LoadingState
import com.khetantechnologies.urjaadmin.ui.components.NoticeBanner
import com.khetantechnologies.urjaadmin.ui.components.UrjaButton
import com.khetantechnologies.urjaadmin.ui.components.UrjaButtonVariant
import com.khetantechnologies.urjaadmin.ui.components.UrjaCard
import com.khetantechnologies.urjaadmin.ui.components.UrjaTextField
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlinx.coroutines.launch

private fun t(key: String, vararg args: Any?): String = LocalizationRegistry.t(key, *args)

/** Saves each sport's unsaved form as `sportId, lat, lng, radius, stay` groups of text. */
private val DraftsSaver = Saver<SnapshotStateMap<String, SiteDraft>, List<String>>(
    save = { drafts -> drafts.flatMap { (id, d) -> listOf(id, d.lat, d.lng, d.radiusMeters, d.minStayMinutes) } },
    restore = { saved -> mutableStateMapOf<String, SiteDraft>().apply { saved.chunked(5).filter { it.size == 5 }.forEach { (id, lat, lng, radius, stay) -> put(id, SiteDraft(lat, lng, radius, stay)) } } },
)

/**
 * Check-in sites per sport (ticket #13): latitude and longitude (typed, copied from a venue, or
 * "use my current location" on phones), radius and minimum stay. The shared rule blocks values
 * outside the #85 ranges; a save shows only after the server confirms.
 */
@Composable
fun CheckInSitesScreen(store: CheckInSitesStore, catalog: CatalogStore, session: UserSession, location: CurrentLocationSource?) {
    val state by store.state.collectAsState()
    val catalogState by catalog.state.collectAsState()
    val scope = rememberCoroutineScope()
    // Unsaved edits per sport; kept through rotation and process death.
    val drafts = rememberSaveable(saver = DraftsSaver) { mutableStateMapOf<String, SiteDraft>() }
    val spacing = UrjaTheme.spacing
    val gutter = if (UrjaTheme.widthClass == WindowWidthClass.COMPACT) spacing.md else spacing.lg

    LaunchedEffect(store) { if (!store.state.value.loaded) store.refresh() }
    LaunchedEffect(catalog) { if (!catalog.state.value.loaded) catalog.refresh() }

    val sports = catalogState.of(CatalogKind.SPORTS)
    val venues = venueOptions(catalogState)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = UrjaTheme.sizes.formMaxWidth).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = gutter, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    NoticeBanner(t(Strings.checkin_page_intro))
                    // The page needs both the sites and the catalogue (its sports and venues); a failure
                    // in either shows here, and Retry reloads both.
                    val error = state.loadError ?: catalogState.loadError
                    when {
                        (!state.loaded && state.loading) || (!catalogState.loaded && catalogState.loading) -> LoadingState(Modifier.fillMaxWidth())
                        error != null -> ErrorBanner(
                            t(Strings.checkin_load_error) + "\n" + t(error.loadMessageKey),
                            onRetry = {
                                scope.launch { store.refresh() }
                                scope.launch { catalog.refresh() }
                            },
                        )
                    }
                    if (catalogState.loaded && sports.isEmpty()) EmptyState(t(Strings.checkin_no_sports))
                }
            }
            items(sports, key = { it.id }) { sport ->
                val site = state.sites[sport.id]
                SportSite(
                    sport = sport,
                    site = site,
                    draft = drafts[sport.id] ?: site?.toDraft() ?: SiteDraft.NEW,
                    onDraft = { drafts[sport.id] = it },
                    venuesOfSport = venuesForSport(catalogState, sport.id).map { it.name },
                    venueChoices = venuesForSport(catalogState, sport.id).ifEmpty { venues }.take(4).map { Triple(it.name, it.lat, it.lng) },
                    role = session.role,
                    saving = state.saving == sport.id,
                    busy = state.saving != null,
                    savedAt = state.lastSaved?.takeIf { it.first == sport.id }?.second,
                    saveError = state.saveError?.takeIf { state.saveErrorSportId == sport.id }?.let {
                        t(it.messageKey) + (state.saveServerMessage?.takeIf { _ -> it.showsServerMessage }?.let { m -> "\n" + t(Strings.match_error_server_said, m) } ?: "")
                    },
                    location = location,
                    refreshing = state.loading,
                    onRefresh = { scope.launch { store.refresh() } },
                    onSave = { draft ->
                        scope.launch {
                            // Only a save the server confirmed replaces the typed values; a failed one keeps them.
                            if (store.save(session.role, sport.id, draft) is SiteSaveOutcome.Saved) drafts.remove(sport.id)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SportSite(
    sport: CatalogRecord,
    site: CheckInSite?,
    draft: SiteDraft,
    onDraft: (SiteDraft) -> Unit,
    venuesOfSport: List<String>,
    venueChoices: List<Triple<String, Double, Double>>,
    role: AdminRole?,
    saving: Boolean,
    busy: Boolean,
    savedAt: Long?,
    saveError: String?,
    location: CurrentLocationSource?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onSave: (SiteDraft) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var locationNote by remember(sport.id) { mutableStateOf<String?>(null) }
    var locating by remember(sport.id) { mutableStateOf(false) }
    var touched by remember(sport.id) { mutableStateOf(false) }
    val canEdit = role.canEditCheckInSites()
    val blocked = validateSite(role, draft)
    fun error(reason: SiteBlockReason) = if (touched && reason in blocked) t(reason.messageKey) else null
    val edit = { next: SiteDraft ->
        touched = true
        onDraft(next)
    }
    // A point typed or copied replaces whatever the location button last said about its fix.
    val setPoint = { next: SiteDraft ->
        locationNote = null
        edit(next)
    }

    UrjaCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.sm)) {
            Text(sport.name, style = UrjaTheme.type.title, color = UrjaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
            when {
                site == null -> Text(t(Strings.checkin_not_set), style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.textSecondary)
                else -> Text(
                    t(Strings.checkin_radius_summary, site.radiusMeters.toString(), site.lat.toString(), site.lng.toString(), site.minStayMinutes.toString()),
                    style = UrjaTheme.type.bodySmall,
                    color = UrjaTheme.colors.textSecondary,
                )
            }
            if (site?.isSample == true) NoticeBanner(t(Strings.checkin_sample))
            if (venuesOfSport.size > 1) NoticeBanner(t(Strings.checkin_multi_venue, venuesOfSport.size.toString(), venuesOfSport.joinToString(", ")))
            if (!canEdit) return@Column

            UrjaTextField(
                value = draft.lat, onValueChange = { setPoint(draft.copy(lat = it)) }, label = t(Strings.checkin_lat),
                error = error(SiteBlockReason.LAT_INVALID), enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            UrjaTextField(
                value = draft.lng, onValueChange = { setPoint(draft.copy(lng = it)) }, label = t(Strings.checkin_lng),
                error = error(SiteBlockReason.LNG_INVALID), enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(UrjaTheme.spacing.xs)) {
                venueChoices.forEach { (name, lat, lng) ->
                    UrjaButton(
                        text = t(Strings.checkin_copy_venue, name),
                        onClick = { setPoint(draft.copy(lat = formatCoordinate(lat), lng = formatCoordinate(lng))) },
                        variant = UrjaButtonVariant.TEXT,
                        icon = Icons.Default.Place,
                        enabled = !busy,
                    )
                }
                if (location != null) {
                    UrjaButton(
                        text = t(Strings.checkin_use_location),
                        onClick = {
                            locating = true
                            scope.launch {
                                // Only a precise fix fills the point (shared rule, LocationPrecision).
                                locationNote = when (val point = try { location.pointForForm() } finally { locating = false }) {
                                    is PointFromLocation.Use -> {
                                        edit(draft.copy(lat = point.lat, lng = point.lng))
                                        point.accuracyMeters?.let { t(Strings.location_filled, it) } ?: t(Strings.location_filled_unknown)
                                    }
                                    is PointFromLocation.TooRough -> t(Strings.location_too_rough, point.accuracyMeters)
                                    PointFromLocation.ApproximateOnly -> t(Strings.location_approximate)
                                    PointFromLocation.Denied -> t(Strings.checkin_location_denied)
                                    PointFromLocation.Unavailable -> t(Strings.checkin_location_unavailable)
                                }
                            }
                        },
                        variant = UrjaButtonVariant.TEXT,
                        icon = Icons.Default.LocationOn,
                        enabled = !busy && !locating,
                        loading = locating,
                    )
                }
            }
            locationNote?.let { Text(it, style = UrjaTheme.type.bodySmall, color = UrjaTheme.colors.warningInk) }
            UrjaTextField(
                value = draft.radiusMeters, onValueChange = { edit(draft.copy(radiusMeters = it)) }, label = t(Strings.checkin_radius),
                helper = t(Strings.checkin_radius_helper), error = error(SiteBlockReason.RADIUS_INVALID), enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            UrjaTextField(
                value = draft.minStayMinutes, onValueChange = { edit(draft.copy(minStayMinutes = it)) }, label = t(Strings.checkin_stay),
                helper = t(Strings.checkin_stay_helper), error = error(SiteBlockReason.STAY_INVALID), enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            draft.toSite(sport.id)?.let { point ->
                // There's no map in the app: the point opens in Maps, and the radius is stated.
                UrjaButton(
                    text = t(Strings.checkin_map),
                    onClick = { runCatching { uriHandler.openUri(mapLink(point.lat, point.lng)) } },
                    variant = UrjaButtonVariant.TEXT,
                )
            }
            saveError?.let {
                ErrorBanner(it)
                // The error asks to refresh before trying again; this reloads what the server holds.
                UrjaButton(text = t(Strings.checkin_refresh), onClick = onRefresh, variant = UrjaButtonVariant.TEXT, loading = refreshing, enabled = !busy && !refreshing)
            }
            // The confirmation stands for the saved values only: hidden once they're edited.
            savedAt?.takeIf { draft == site?.toDraft() }?.let { NoticeBanner(t(Strings.checkin_saved, IstTime.formatTime(it))) }
            UrjaButton(
                text = t(Strings.checkin_save),
                onClick = {
                    touched = true
                    if (blocked.isEmpty()) onSave(draft)
                },
                enabled = blocked.isEmpty() && !busy,
                loading = saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
