package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.data.parseIsoMillis
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings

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

    /** Days since 1 Jan 1970 on the IST calendar; two instants on the same IST date share it. */
    fun dayIndex(epochMillis: Long): Long = (epochMillis + IST_OFFSET_MS).floorDiv(DAY_MS)

    /** `09 Dec 2026` on the IST calendar. */
    fun formatDate(epochMillis: Long): String {
        val (year, month, day) = civilDate(dayIndex(epochMillis))
        return "${day.pad()} ${MONTHS[month - 1]} $year"
    }

    /** `2027-02-18`: the IST calendar date, for date fields (#11). */
    fun isoDate(epochMillis: Long): String {
        val (year, month, day) = civilDate(dayIndex(epochMillis))
        return "$year-${month.pad()}-${day.pad()}"
    }

    /** `19:30`: the IST clock time, for time fields (#11). */
    fun clock24(epochMillis: Long): String {
        val minutes = minutesOfDay(epochMillis)
        return "${(minutes / 60).pad()}:${(minutes % 60).pad()}"
    }

    /** `2027-02-18` for [epochDay] (days since 1 Jan 1970), the form's date as a picker gives it. */
    fun isoDateOfDay(epochDay: Long): String = isoDate(epochDay * DAY_MS)

    /** Days since 1 Jan 1970 of a `YYYY-MM-DD` date; `null` if it isn't a real date. */
    fun dayOfIsoDate(date: String): Long? = parseEntry("$date 00:00")?.let(::dayIndex)

    /** `2027-02-18T19:30:00+05:30` for an IST [date] and 24-hour [time]; `null` if either is invalid. */
    fun isoAt(date: String, time: String): String? = parseEntry("${date.trim()} ${time.trim()}")?.let(::isoAtIst)

    /** `HH:mm` for [hour] and [minute]. */
    fun clock24Of(hour: Int, minute: Int): String = "${hour.pad()}:${minute.pad()}"

    /** `Wed 11 Dec`: weekday and day on the IST calendar. */
    fun formatWeekdayDate(epochMillis: Long): String {
        val day = dayIndex(epochMillis)
        val (_, month, dayOfMonth) = civilDate(day)
        // 1 Jan 1970 was a Thursday.
        return "${WEEKDAYS[(day + 4).mod(7L).toInt()]} ${dayOfMonth.pad()} ${MONTHS[month - 1]}"
    }

    /** `Wed 11 Dec · 04:30 PM` for an IST [date] and [time], as the form shows a kick-off; `null` if invalid. */
    fun kickoffLabel(date: String, time: String): String? {
        val millis = parseEntry("${date.trim()} ${time.trim()}") ?: return null
        return formatWeekdayDate(millis) + LocalizationRegistry.t(Strings.list_separator) + formatTime(millis).removeSuffix(" IST")
    }

    /** `09 Dec 2026, 07:30 PM IST`. */
    fun formatDateTime(epochMillis: Long): String = "${formatDate(epochMillis)}, ${formatTime(epochMillis)}"

    /** `2027-02-19 09:00`: a date and time typed or shown in a form, always IST. */
    fun formatEntry(epochMillis: Long): String {
        val (year, month, day) = civilDate(dayIndex(epochMillis))
        val minuteOfDay = minutesOfDay(epochMillis)
        return "$year-${month.pad()}-${day.pad()} ${(minuteOfDay / 60).pad()}:${(minuteOfDay % 60).pad()}"
    }

    /** Epoch milliseconds of a form entry such as `2027-02-19 09:00`, read as IST; `null` if invalid. */
    fun parseEntry(text: String): Long? {
        val match = ENTRY.matchEntire(text.trim()) ?: return null
        val (date, time) = match.destructured
        return parseIsoMillis("${date}T$time:00+05:30")
    }

    /** `2027-02-19T09:00:00+05:30`: the ISO-8601 form of [epochMillis] at IST, as the server accepts it. */
    fun isoAtIst(epochMillis: Long): String {
        val seconds = (epochMillis + IST_OFFSET_MS).floorDiv(1_000L).mod(60L).toInt()
        return formatEntry(epochMillis).replace(' ', 'T') + ":${seconds.pad()}+05:30"
    }

    /** Year, month (1–12) and day of an epoch day (Howard Hinnant's civil-from-days). */
    private fun civilDate(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719_468
        val era = z.floorDiv(146_097)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val day = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val month = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val year = (yoe + era * 400 + if (month <= 2) 1 else 0).toInt()
        return Triple(year, month, day)
    }

    private const val DAY_MS = 24 * 60 * MINUTE_MS
    private val WEEKDAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private val LABEL = Regex("""^(\d{1,2}):(\d{2})\s*([AaPp][Mm])""")
    private val ENTRY = Regex("""^(\d{4}-\d{2}-\d{2})[ T](\d{2}:\d{2})$""")

    private fun Int.pad(): String = toString().padStart(2, '0')
}
