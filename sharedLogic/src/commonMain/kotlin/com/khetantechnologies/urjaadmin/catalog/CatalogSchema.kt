package com.khetantechnologies.urjaadmin.catalog

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.navigation.ContentPage

/**
 * The five catalogue collections (specification §5.6–5.8, backend URJA-App#96). Each has one
 * `upsert*` callable; `listCatalog` returns them all, drafts included.
 */
enum class CatalogKind(
    val collection: String,
    val upsertFunction: String,
    /** Suggested ID prefix for new records (README "Fest catalogue"). Sports use a plain slug. */
    val idPrefix: String,
    val page: ContentPage,
) {
    SPORTS("sports", "upsertSport", "", ContentPage.SPORTS),
    EVENTS("events", "upsertEvent", "ev_", ContentPage.EVENTS),
    COLLEGES("colleges", "upsertCollege", "col_", ContentPage.COLLEGES),
    TEAMS("teams", "upsertTeam", "team_", ContentPage.TEAMS),
    VENUES("venues", "upsertVenue", "v_", ContentPage.VENUES),
    ;

    /** The editable fields, in form order. Common flags come last. */
    val fields: List<CatalogField> get() = CatalogSchema.fieldsFor(this)

    companion object {
        fun forPage(page: ContentPage): CatalogKind? = entries.firstOrNull { it.page == page }
    }
}

/** How a field is entered and checked. Each mirrors a parser in the backend's `catalog.ts`. */
enum class FieldType {
    /** Trimmed text with a length range and an optional pattern. */
    TEXT,
    /** Like [TEXT], shown as several lines. */
    LONG_TEXT,
    WHOLE_NUMBER,
    DECIMAL,
    BOOLEAN,
    /** One of [CatalogField.choices]. */
    CHOICE,
    /** The ID of a record in [CatalogField.link]. */
    LINK,
    /** Comma-separated text items. */
    TEXT_LIST,
    /** Comma-separated IDs of records in [CatalogField.link]. */
    LINK_LIST,
    /** An https link. */
    URL,
    /** A date and time in IST, typed as `2027-02-19 09:00`; sent as ISO-8601 with `+05:30`. */
    INSTANT,
    /** One player per line: `name | jersey number | role`, the last two optional. */
    PLAYERS,
}

/**
 * One editable field. [key] is the field's path in the callable payload; `eligibility.gender`
 * and `eligibility.collegeIds` are sent inside the `eligibility` object.
 */
data class CatalogField(
    val key: String,
    val labelKey: String,
    val type: FieldType,
    val required: Boolean = false,
    /** Text length, list size or numeric range, depending on [type]. */
    val min: Double? = null,
    val max: Double? = null,
    val pattern: Regex? = null,
    val patternHintKey: String? = null,
    val choices: List<String> = emptyList(),
    val link: CatalogKind? = null,
    /** Optional fields the server accepts `null` for, to clear them. */
    val nullable: Boolean = false,
    val helperKey: String? = null,
    /** For lists: lowercase each item before checking (email domains). */
    val lowercase: Boolean = false,
    /** For lists: items must not repeat. */
    val unique: Boolean = false,
    /** For text lists: the longest item. [min] is then the shortest item and [max] the item count. */
    val itemMaxLength: Int? = null,
)

object CatalogSchema {
    val CATEGORIES = listOf("TRADITIONAL", "MODERN")
    val ERAS = listOf("AADI", "VIRASAT", "UDAAN", "VIJAY")
    val GENDERS = listOf("MEN", "WOMEN", "MIXED")

    private val SHORT_NAME = Regex("^[A-Z0-9]+$")
    private val ICON_KEY = Regex("^[a-z0-9_-]+$")
    private val DOMAIN = Regex("""^(?=.{3,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$""")

    private fun text(key: String, label: String, min: Int, max: Int, required: Boolean = false, pattern: Regex? = null, hint: String? = null, helper: String? = null) =
        CatalogField(key, label, FieldType.TEXT, required, min.toDouble(), max.toDouble(), pattern, hint, helperKey = helper)

    /** Fields every catalogue document carries (spec §5, common fields). */
    val COMMON: List<CatalogField> = listOf(
        CatalogField("published", Strings.catalog_field_published, FieldType.BOOLEAN, helperKey = Strings.catalog_help_published),
        CatalogField("isSample", Strings.catalog_field_is_sample, FieldType.BOOLEAN, helperKey = Strings.catalog_help_is_sample),
        CatalogField("sortOrder", Strings.catalog_field_sort_order, FieldType.WHOLE_NUMBER, required = true, min = -100_000.0, max = 100_000.0, helperKey = Strings.catalog_help_sort_order),
    )

    fun fieldsFor(kind: CatalogKind): List<CatalogField> = when (kind) {
        CatalogKind.SPORTS -> listOf(
            text("name", Strings.catalog_field_name, 2, 60, required = true),
            CatalogField("category", Strings.catalog_field_category, FieldType.CHOICE, required = true, choices = CATEGORIES),
            CatalogField("eraLink", Strings.catalog_field_era, FieldType.CHOICE, required = true, choices = ERAS),
            text("iconKey", Strings.catalog_field_icon_key, 1, 40, required = true, pattern = ICON_KEY, hint = Strings.catalog_hint_icon_key),
            CatalogField("predictionsEnabled", Strings.catalog_field_predictions_enabled, FieldType.BOOLEAN),
            CatalogField("checkInEnabled", Strings.catalog_field_check_in_enabled, FieldType.BOOLEAN),
        )
        CatalogKind.EVENTS -> listOf(
            text("name", Strings.catalog_field_name, 3, 60, required = true),
            CatalogField("sportId", Strings.catalog_field_sport, FieldType.LINK, required = true, link = CatalogKind.SPORTS),
            CatalogField("category", Strings.catalog_field_category, FieldType.CHOICE, required = true, choices = CATEGORIES),
            CatalogField("eraLink", Strings.catalog_field_era, FieldType.CHOICE, required = true, choices = ERAS),
            CatalogField("minTeamSize", Strings.catalog_field_min_team, FieldType.WHOLE_NUMBER, required = true, min = 1.0, max = 50.0),
            CatalogField("maxTeamSize", Strings.catalog_field_max_team, FieldType.WHOLE_NUMBER, required = true, min = 1.0, max = 50.0),
            CatalogField("venueId", Strings.catalog_field_venue, FieldType.LINK, required = true, link = CatalogKind.VENUES),
            CatalogField("maxSlots", Strings.catalog_field_max_slots, FieldType.WHOLE_NUMBER, required = true, min = 1.0, max = 10_000.0),
            CatalogField("rulesSummary", Strings.catalog_field_rules, FieldType.LONG_TEXT, min = 0.0, max = 300.0),
            text("scheduleLabel", Strings.catalog_field_schedule_label, 0, 60),
            text("prizePool", Strings.catalog_field_prize_pool, 0, 60),
            CatalogField("registrationOpen", Strings.catalog_field_registration_open, FieldType.BOOLEAN),
            CatalogField("registrationOpensAt", Strings.catalog_field_opens_at, FieldType.INSTANT, nullable = true, helperKey = Strings.catalog_help_instant),
            CatalogField("registrationClosesAt", Strings.catalog_field_closes_at, FieldType.INSTANT, nullable = true, helperKey = Strings.catalog_help_instant),
            CatalogField("eligibility.gender", Strings.catalog_field_eligibility_gender, FieldType.CHOICE, choices = GENDERS, nullable = true),
            CatalogField("eligibility.collegeIds", Strings.catalog_field_eligibility_colleges, FieldType.LINK_LIST, link = CatalogKind.COLLEGES, max = 200.0, unique = true, helperKey = Strings.catalog_help_id_list),
        )
        CatalogKind.COLLEGES -> listOf(
            text("name", Strings.catalog_field_name, 3, 80, required = true, helper = Strings.catalog_help_college_name),
            text("shortName", Strings.catalog_field_short_name, 2, 6, required = true, pattern = SHORT_NAME, hint = Strings.catalog_hint_short_name),
            text("city", Strings.catalog_field_city, 2, 60, required = true),
            CatalogField("emailDomains", Strings.catalog_field_email_domains, FieldType.TEXT_LIST, min = 3.0, max = 10.0, pattern = DOMAIN, patternHintKey = Strings.catalog_hint_domain, lowercase = true, unique = true, helperKey = Strings.catalog_help_list, itemMaxLength = 253),
            CatalogField("logoUrl", Strings.catalog_field_logo_url, FieldType.URL, nullable = true),
        )
        CatalogKind.TEAMS -> listOf(
            CatalogField("eventId", Strings.catalog_field_event, FieldType.LINK, required = true, link = CatalogKind.EVENTS),
            CatalogField("collegeId", Strings.catalog_field_college, FieldType.LINK, required = true, link = CatalogKind.COLLEGES),
            text("name", Strings.catalog_field_name, 2, 60, required = true),
            text("shortName", Strings.catalog_field_short_name, 2, 6, required = true, pattern = SHORT_NAME, hint = Strings.catalog_hint_short_name),
            CatalogField("players", Strings.catalog_field_players, FieldType.PLAYERS, max = 50.0, helperKey = Strings.catalog_help_players),
        )
        CatalogKind.VENUES -> listOf(
            text("name", Strings.catalog_field_name, 3, 60, required = true),
            CatalogField("lat", Strings.catalog_field_lat, FieldType.DECIMAL, required = true, min = -90.0, max = 90.0),
            CatalogField("lng", Strings.catalog_field_lng, FieldType.DECIMAL, required = true, min = -180.0, max = 180.0),
            CatalogField("addressText", Strings.catalog_field_address, FieldType.LONG_TEXT, required = true, min = 3.0, max = 200.0),
            CatalogField("capacity", Strings.catalog_field_capacity, FieldType.WHOLE_NUMBER, required = true, min = 0.0, max = 1_000_000.0),
            text("campusZone", Strings.catalog_field_campus_zone, 0, 60),
            CatalogField("mapsUrl", Strings.catalog_field_maps_url, FieldType.URL, nullable = true),
            CatalogField("sportsHosted", Strings.catalog_field_sports_hosted, FieldType.TEXT_LIST, min = 1.0, max = 20.0, unique = true, helperKey = Strings.catalog_help_list, itemMaxLength = 60),
            CatalogField("photoUrl", Strings.catalog_field_photo_url, FieldType.URL, nullable = true),
        )
    } + COMMON

    /** Record IDs: 1–128 of lowercase letters, digits, `_` or `-`; never changed once created. */
    val ID_PATTERN = Regex("^[a-z0-9_-]{1,128}$")

    /** `2027-02-19T09:00:00+05:30` or `…Z`, the format the server accepts. */
    val INSTANT_PATTERN = Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d{1,3})?)?(Z|[+-]\d{2}:\d{2})$""")
}
