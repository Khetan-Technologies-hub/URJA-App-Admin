package com.khetantechnologies.urjaadmin.checkin

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogState
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.data.FirebaseCallableClient
import com.khetantechnologies.urjaadmin.data.arrayOrNull
import com.khetantechnologies.urjaadmin.data.booleanOrNull
import com.khetantechnologies.urjaadmin.data.callAdmin
import com.khetantechnologies.urjaadmin.data.doubleOrNull
import com.khetantechnologies.urjaadmin.data.longOrNull
import com.khetantechnologies.urjaadmin.data.parseIsoMillis
import com.khetantechnologies.urjaadmin.data.stringOrNull
import com.khetantechnologies.urjaadmin.data.unexpectedAnswer
import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.location.formatCoordinate
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Check-in sites (ticket #13, specification §5.8, §5.18): where, how close and how long fans must
 * stay to earn check-in points for a sport, in the `checkInSites/{sportId}` format from
 * URJA-App#85. Saved through `upsertCheckInSite` (URJA-App#103).
 */
data class CheckInSite(
    val sportId: String,
    val lat: Double,
    val lng: Double,
    val radiusMeters: Int,
    val minStayMinutes: Int,
    val isSample: Boolean = false,
    /** Whether the server would open check-in with it (a sample site isn't in production). */
    val active: Boolean = true,
    val updatedAtMillis: Long? = null,
)

/** The #85 ranges; the server refuses anything else. */
object CheckInRanges {
    const val MIN_RADIUS = 25
    const val MAX_RADIUS = 2000
    const val MAX_MIN_STAY = 480

    /** What a new site's form starts with; nothing is saved until Save. */
    const val DEFAULT_RADIUS = 150
    const val DEFAULT_MIN_STAY = 20
}

/** Why a site can't be saved. The screen shows the same rule the store enforces. */
enum class SiteBlockReason(val messageKey: String) {
    NOT_ALLOWED(Strings.checkin_block_not_allowed),
    LAT_INVALID(Strings.checkin_block_lat),
    LNG_INVALID(Strings.checkin_block_lng),
    RADIUS_INVALID(Strings.checkin_block_radius),
    STAY_INVALID(Strings.checkin_block_stay),
}

/** What the organiser typed. Numbers are parsed by [validateSite]. */
data class SiteDraft(val lat: String = "", val lng: String = "", val radiusMeters: String = "", val minStayMinutes: String = "") {
    companion object {
        /** The form for a sport with no site yet. */
        val NEW = SiteDraft(radiusMeters = CheckInRanges.DEFAULT_RADIUS.toString(), minStayMinutes = CheckInRanges.DEFAULT_MIN_STAY.toString())
    }
}

fun CheckInSite.toDraft(): SiteDraft =
    SiteDraft(formatCoordinate(lat), formatCoordinate(lng), radiusMeters.toString(), minStayMinutes.toString())

/** Who may save sites; the server checks again. */
fun AdminRole?.canEditCheckInSites(): Boolean = this == AdminRole.OWNER || this == AdminRole.ORGANISER

private fun String.decimal(): Double? = trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() }
private fun String.whole(): Int? = trim().takeIf { Regex("""^\d+$""").matches(it) }?.toIntOrNull()

/** Every reason [draft] can't be saved; empty when it can. */
fun validateSite(role: AdminRole?, draft: SiteDraft): List<SiteBlockReason> = buildList {
    if (!role.canEditCheckInSites()) add(SiteBlockReason.NOT_ALLOWED)
    if (draft.lat.decimal()?.takeIf { it in -90.0..90.0 } == null) add(SiteBlockReason.LAT_INVALID)
    if (draft.lng.decimal()?.takeIf { it in -180.0..180.0 } == null) add(SiteBlockReason.LNG_INVALID)
    if (draft.radiusMeters.whole()?.takeIf { it in CheckInRanges.MIN_RADIUS..CheckInRanges.MAX_RADIUS } == null) add(SiteBlockReason.RADIUS_INVALID)
    if (draft.minStayMinutes.whole()?.takeIf { it in 0..CheckInRanges.MAX_MIN_STAY } == null) add(SiteBlockReason.STAY_INVALID)
}

/** The draft as a site, or `null` when [validateSite] blocks it. */
fun SiteDraft.toSite(sportId: String): CheckInSite? {
    val lat = lat.decimal()?.takeIf { it in -90.0..90.0 } ?: return null
    val lng = lng.decimal()?.takeIf { it in -180.0..180.0 } ?: return null
    val radius = radiusMeters.whole()?.takeIf { it in CheckInRanges.MIN_RADIUS..CheckInRanges.MAX_RADIUS } ?: return null
    val stay = minStayMinutes.whole()?.takeIf { it in 0..CheckInRanges.MAX_MIN_STAY } ?: return null
    return CheckInSite(sportId, lat, lng, radius, stay)
}

/** A venue the organiser can copy coordinates from. */
data class VenueOption(val id: String, val name: String, val lat: Double, val lng: Double)

private fun CatalogRecord.number(key: String): Double? = data.doubleOrNull(key)

/** Venues with coordinates, by name. */
fun venueOptions(catalog: CatalogState): List<VenueOption> =
    catalog.of(CatalogKind.VENUES).mapNotNull { venue ->
        val lat = venue.number("lat") ?: return@mapNotNull null
        val lng = venue.number("lng") ?: return@mapNotNull null
        VenueOption(venue.id, venue.name, lat, lng)
    }.sortedBy { it.name }

/**
 * The venues a sport's events use. More than one means a single site can't cover every match:
 * the screen warns, because a check-in site is per sport (URJA-App#85).
 */
fun venuesForSport(catalog: CatalogState, sportId: String): List<VenueOption> {
    val ids = catalog.of(CatalogKind.EVENTS).filter { it.text("sportId") == sportId }.mapNotNull { it.text("venueId") }.toSet()
    return venueOptions(catalog).filter { it.id in ids }
}

/** A map link that shows the site's centre; the radius is stated next to it. */
fun mapLink(lat: Double, lng: Double): String = "https://www.google.com/maps/search/?api=1&query=$lat,$lng"

/** `listCheckInSites` and `upsertCheckInSite` (URJA-App#103). */
interface CheckInSitesRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun list(): List<CheckInSite>

    @Throws(AdminCallException::class, CancellationException::class)
    suspend fun save(site: CheckInSite, platform: AdminPlatform): CheckInSite
}

class CallableCheckInSitesRepository(private val callables: FirebaseCallableClient?) : CheckInSitesRepository {
    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun list(): List<CheckInSite> {
        val answer = callables.callAdmin(LIST, JsonObject(emptyMap())) as? JsonObject
        val sites = answer?.arrayOrNull("sites") ?: throw unexpectedAnswer(LIST)
        return sites.mapNotNull { element ->
            val obj = element as? JsonObject ?: throw unexpectedAnswer(LIST)
            CheckInSite(
                sportId = obj.stringOrNull("sportId") ?: throw unexpectedAnswer(LIST),
                lat = obj.doubleOrNull("lat") ?: return@mapNotNull null,
                lng = obj.doubleOrNull("lng") ?: return@mapNotNull null,
                radiusMeters = obj.longOrNull("radiusMeters")?.toInt() ?: return@mapNotNull null,
                minStayMinutes = obj.longOrNull("minStayMinutes")?.toInt() ?: return@mapNotNull null,
                isSample = obj.booleanOrNull("isSample") == true,
                active = obj.booleanOrNull("active") != false,
                updatedAtMillis = parseIsoMillis(obj.stringOrNull("updatedAt")),
            )
        }
    }

    @Throws(AdminCallException::class, CancellationException::class)
    override suspend fun save(site: CheckInSite, platform: AdminPlatform): CheckInSite {
        val answer = callables.callAdmin(SAVE, buildJsonObject {
            put("sportId", site.sportId)
            put("lat", site.lat)
            put("lng", site.lng)
            put("radiusMeters", site.radiusMeters)
            put("minStayMinutes", site.minStayMinutes)
            put("platform", platform.wireValue)
        }) as? JsonObject ?: throw unexpectedAnswer(SAVE)
        if (answer.stringOrNull("sportId") != site.sportId) throw unexpectedAnswer(SAVE)
        return CheckInSite(
            sportId = site.sportId,
            lat = answer.doubleOrNull("lat") ?: throw unexpectedAnswer(SAVE),
            lng = answer.doubleOrNull("lng") ?: throw unexpectedAnswer(SAVE),
            radiusMeters = answer.longOrNull("radiusMeters")?.toInt() ?: throw unexpectedAnswer(SAVE),
            minStayMinutes = answer.longOrNull("minStayMinutes")?.toInt() ?: throw unexpectedAnswer(SAVE),
            isSample = answer.booleanOrNull("isSample") == true,
        )
    }

    private companion object {
        const val LIST = "listCheckInSites"
        const val SAVE = "upsertCheckInSite"
    }
}

data class CheckInSitesState(
    val sites: Map<String, CheckInSite> = emptyMap(),
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val loadError: AdminCallError? = null,
    val saving: String? = null,
    /** The sport whose save the server last confirmed, and when. */
    val lastSaved: Pair<String, Long>? = null,
    val saveError: AdminCallError? = null,
    val saveServerMessage: String? = null,
    /** The sport whose save failed with [saveError]; only that sport shows it. */
    val saveErrorSportId: String? = null,
)

sealed interface SiteSaveOutcome {
    data class Saved(val site: CheckInSite) : SiteSaveOutcome
    data class Blocked(val reasons: List<SiteBlockReason>) : SiteSaveOutcome
    data class Failed(val error: AdminCallError) : SiteSaveOutcome
    data object Ignored : SiteSaveOutcome
}

/**
 * Check-in sites for the Content section. One save at a time, validated first; success only from
 * the server's answer; a failed load keeps the last list.
 */
class CheckInSitesStore @OptIn(ExperimentalTime::class) constructor(
    private val repository: CheckInSitesRepository,
    private val platform: AdminPlatform,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val loadLock = Mutex()
    private val saveLock = Mutex()
    private val _state = MutableStateFlow(CheckInSitesState())
    val state: StateFlow<CheckInSitesState> = _state.asStateFlow()

    @Throws(CancellationException::class)
    suspend fun refresh() {
        if (!loadLock.tryLock()) return
        try {
            _state.update { it.copy(loading = true) }
            try {
                val sites = repository.list().associateBy { it.sportId }
                // A fresh list from the server settles any earlier save that may not have gone through.
                _state.update { it.copy(sites = sites, loaded = true, loading = false, loadError = null, saveError = null, saveServerMessage = null, saveErrorSportId = null) }
            } catch (failure: AdminCallException) {
                _state.update { it.copy(loading = false, loadError = failure.reason) }
            }
        } finally {
            loadLock.unlock()
        }
    }

    @Throws(CancellationException::class)
    suspend fun save(role: AdminRole?, sportId: String, draft: SiteDraft): SiteSaveOutcome {
        val blocked = validateSite(role, draft)
        if (blocked.isNotEmpty()) return SiteSaveOutcome.Blocked(blocked)
        // validateSite passed, so the draft reads as a site.
        val site = checkNotNull(draft.toSite(sportId))
        if (!saveLock.tryLock()) return SiteSaveOutcome.Ignored
        try {
            // A new attempt hides the last confirmation, so an old "confirmed" never stands for this one.
            _state.update { it.copy(saving = sportId, lastSaved = null, saveError = null, saveServerMessage = null, saveErrorSportId = null) }
            return try {
                val saved = repository.save(site, platform)
                _state.update {
                    it.copy(sites = it.sites + (sportId to saved), saving = null, lastSaved = sportId to nowMillis())
                }
                SiteSaveOutcome.Saved(saved)
            } catch (failure: AdminCallException) {
                _state.update { it.copy(saving = null, saveError = failure.reason, saveServerMessage = failure.serverMessage, saveErrorSportId = sportId) }
                SiteSaveOutcome.Failed(failure.reason)
            }
        } finally {
            saveLock.unlock()
        }
    }
}
