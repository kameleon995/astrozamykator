package com.warpik.astrozamykator

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class DateRangeUtilsTest {

    private val warsaw = ZoneId.of("Europe/Warsaw")

    private fun local(y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0, s: Int = 0, ms: Int = 0): Long =
        LocalDateTime.of(y, mo, d, h, mi, s, ms * 1_000_000).atZone(warsaw).toInstant().toEpochMilli()

    private fun pickerDay(y: Int, mo: Int, d: Int): Long =
        LocalDateTime.of(y, mo, d, 0, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun pickerDay_coversWholeLocalDay() {
        assertEquals(local(2026, 12, 7), DateRangeUtils.pickerDayToLocalStart(pickerDay(2026, 12, 7), warsaw))
        assertEquals(local(2026, 12, 7, 23, 59, 59, 999), DateRangeUtils.pickerDayToLocalEnd(pickerDay(2026, 12, 7), warsaw))
    }

    @Test
    fun lateEveningEvent_mapsToSamePickerDay() {
        // 23:30 local on Dec 7 is already Dec 7 22:30 UTC; it must still be "Dec 7".
        assertEquals(pickerDay(2026, 12, 7), DateRangeUtils.localToPickerDay(local(2026, 12, 7, 23, 30), warsaw))
    }

    @Test
    fun dstChangeDay_endIsMidnightMinusOne() {
        // Mar 29 2026 has 23 hours in Warsaw (clocks go forward).
        assertEquals(local(2026, 3, 29, 23, 59, 59, 999), DateRangeUtils.pickerDayToLocalEnd(pickerDay(2026, 3, 29), warsaw))
    }

    @Test
    fun lastSevenDays_includesToday() {
        val now = local(2026, 12, 7, 19, 30)
        assertEquals(local(2026, 12, 1), DateRangeUtils.startOfLastDays(7, now, warsaw))
    }

    @Test
    fun formatRange_allCases() {
        val start = local(2026, 12, 1)
        val end = local(2026, 12, 7, 23, 59)
        assertEquals("Dec 1 – Dec 7", DateRangeUtils.formatRange(start, end, warsaw, Locale.US))
        assertEquals("From Dec 1", DateRangeUtils.formatRange(start, null, warsaw, Locale.US))
        assertEquals("Until Dec 7", DateRangeUtils.formatRange(null, end, warsaw, Locale.US))
        assertEquals("Any date", DateRangeUtils.formatRange(null, null, warsaw, Locale.US))
    }
}
