package com.warpik.astrozamykator

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Date helpers for the history filter.
 *
 * Material3's DateRangePicker works with UTC-midnight millis for a calendar day, while event
 * timestamps are real instants. These functions convert between the two in the phone's time zone,
 * so "Dec 7" in the picker means the whole local day of Dec 7.
 */
object DateRangeUtils {

    /** Start (00:00:00.000 local) of the day the picker returned. */
    fun pickerDayToLocalStart(pickerUtcMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        pickerDay(pickerUtcMillis).atStartOfDay(zone).toInstant().toEpochMilli()

    /** End (23:59:59.999 local) of the day the picker returned. */
    fun pickerDayToLocalEnd(pickerUtcMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        pickerDay(pickerUtcMillis).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

    /** Converts a local timestamp back to the picker's UTC-midnight value for the same day. */
    fun localToPickerDay(localMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(localMillis).atZone(zone).toLocalDate()
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Start of the day [days] - 1 days before today, so "last 7 days" includes today. */
    fun startOfLastDays(days: Int, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .minusDays((days - 1).toLong())
            .atStartOfDay(zone).toInstant().toEpochMilli()

    /** Texts around the dates; the app passes translated strings from strings.xml. */
    data class RangeLabels(
        val between: (String, String) -> String = { a, b -> "$a – $b" },
        val from: (String) -> String = { "From $it" },
        val until: (String) -> String = { "Until $it" },
        val any: String = "Any date"
    )

    /** Human-readable range, e.g. "Dec 1 – Dec 7", "From Dec 1", "Until Dec 7" or "Any date". */
    fun formatRange(
        start: Long?,
        end: Long?,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
        labels: RangeLabels = RangeLabels()
    ): String {
        val formatter = DateTimeFormatter.ofPattern("MMM d", locale)
        fun fmt(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).format(formatter)
        return when {
            start != null && end != null -> labels.between(fmt(start), fmt(end))
            start != null -> labels.from(fmt(start))
            end != null -> labels.until(fmt(end))
            else -> labels.any
        }
    }

    private fun pickerDay(pickerUtcMillis: Long): LocalDate =
        Instant.ofEpochMilli(pickerUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
}
