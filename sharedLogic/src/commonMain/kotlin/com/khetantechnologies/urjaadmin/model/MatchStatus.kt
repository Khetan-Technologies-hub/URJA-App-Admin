package com.khetantechnologies.urjaadmin.model

import com.khetantechnologies.urjaadmin.i18n.Strings

/** Match lifecycle from the specification §5.9: only `UPCOMING → LIVE → COMPLETED`. */
enum class MatchStatus(val labelKey: String) {
    UPCOMING(Strings.status_upcoming),
    LIVE(Strings.status_live),
    COMPLETED(Strings.status_completed),
    ;

    companion object {
        /** Maps the server's `status` string. Unknown or missing values read as [UPCOMING]. */
        fun fromWire(value: String?): MatchStatus = entries.firstOrNull { it.name == value } ?: UPCOMING
    }
}
