package com.khetantechnologies.urjaadmin.matches

/**
 * Fest times are always shown in India Standard Time (UTC+05:30, no daylight saving), whatever the
 * device's time zone (specification §5.9, §12).
 */
object IstTime {
    private const val MINUTE_MS = 60_000L
    private const val IST_OFFSET_MS = 330 * MINUTE_MS
    private const val DAY_MINUTES = 24 * 60

    /** `hh:mm AM IST`, the same format as the server's `startTimeLabel`. */
    fun formatTime(epochMillis: Long): String {
        val minuteOfDay = minutesOfDay(epochMillis)
        val hour24 = minuteOfDay / 60
        val minute = minuteOfDay % 60
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        val half = if (hour24 < 12) "AM" else "PM"
        return "${hour12.pad()}:${minute.pad()} $half IST"
    }

    /**
     * Minutes after IST midnight in a `hh:mm AM/PM IST` label, for sorting; `null` if the label
     * does not follow that format.
     */
    fun minutesOfLabel(label: String): Int? {
        val match = LABEL.find(label.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 1..12 || minute !in 0..59) return null
        val pm = match.groupValues[3].equals("PM", ignoreCase = true)
        return (hour % 12 + if (pm) 12 else 0) * 60 + minute
    }

    /** Minutes after IST midnight of [epochMillis]. */
    fun minutesOfDay(epochMillis: Long): Int =
        (epochMillis + IST_OFFSET_MS).floorDiv(MINUTE_MS).mod(DAY_MINUTES.toLong()).toInt()

    private val LABEL = Regex("""^(\d{1,2}):(\d{2})\s*([AaPp][Mm])""")

    private fun Int.pad(): String = toString().padStart(2, '0')
}
