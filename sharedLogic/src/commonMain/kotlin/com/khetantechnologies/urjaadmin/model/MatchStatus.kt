package com.khetantechnologies.urjaadmin.model

import com.khetantechnologies.urjaadmin.i18n.Strings

/** Match lifecycle from the specification §5.9: only `UPCOMING → LIVE → COMPLETED`. */
enum class MatchStatus(val labelKey: String) {
    UPCOMING(Strings.status_upcoming),
    LIVE(Strings.status_live),
    COMPLETED(Strings.status_completed),
}
