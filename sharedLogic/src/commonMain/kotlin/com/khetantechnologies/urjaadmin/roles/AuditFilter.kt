package com.khetantechnologies.urjaadmin.roles

import com.khetantechnologies.urjaadmin.i18n.Strings
import com.khetantechnologies.urjaadmin.matches.IstTime

/** Date ranges for the audit log, on the IST calendar (specification §5.20, §12). */
enum class AuditDateRange(val labelKey: String, val days: Int?) {
    ALL(Strings.audit_date_all, null),
    TODAY(Strings.audit_date_today, 1),
    LAST_7_DAYS(Strings.audit_date_week, 7),
    LAST_30_DAYS(Strings.audit_date_month, 30),
}

/**
 * Filters for the audit log. [person] matches the actor's email (as stored, unredacted) or uid,
 * ignoring case; [action] is a callable name such as `setAdminRole`, or `null` for all.
 */
data class AuditFilter(
    val person: String = "",
    val action: String? = null,
    val dateRange: AuditDateRange = AuditDateRange.ALL,
) {
    val isActive: Boolean get() = person.isNotBlank() || action != null || dateRange != AuditDateRange.ALL
}

/**
 * The [entries] that match [filter], keeping their newest-first order. The server pages the log
 * without filters, so this applies to the pages loaded so far; load more to search further back.
 */
fun filterAudit(entries: List<AuditEntry>, filter: AuditFilter, nowMillis: Long): List<AuditEntry> {
    val person = filter.person.trim().lowercase()
    val firstDay = filter.dateRange.days?.let { IstTime.dayIndex(nowMillis) - (it - 1) }
    return entries.filter { entry ->
        (person.isEmpty() ||
            entry.actorEmail?.lowercase()?.contains(person) == true ||
            entry.actorUid.lowercase().contains(person)) &&
            (filter.action == null || entry.action == filter.action) &&
            (firstDay == null || IstTime.dayIndex(entry.atMillis) >= firstDay)
    }
}

/** The distinct actions in [entries], sorted, for the action filter. */
fun auditActions(entries: List<AuditEntry>): List<String> =
    entries.map { it.action }.filter { it.isNotBlank() }.distinct().sorted()
