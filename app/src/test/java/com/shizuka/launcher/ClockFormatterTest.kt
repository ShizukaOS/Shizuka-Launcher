package com.shizuka.launcher

import com.shizuka.launcher.data.ClockFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class ClockFormatterTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun epochAt(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = Calendar.getInstance(utc).apply {
        clear()
        set(year, month, day, hour, minute, 0)
    }.timeInMillis

    @Test
    fun formatsTimeAndDateInGivenTimeZone() {
        val epoch = epochAt(2026, Calendar.DECEMBER, 31, 9, 5)
        assertEquals("09:05", ClockFormatter.time(epoch, Locale.US, utc))
        assertEquals("THU, 31 DEC", ClockFormatter.date(epoch, Locale.US, utc))

        val msk = TimeZone.getTimeZone("GMT+3")
        assertEquals("12:05", ClockFormatter.time(epoch, Locale.US, msk))
        assertEquals("THU, 31 DEC", ClockFormatter.date(epoch, Locale.US, msk))

        // Crossing midnight changes the formatted date as well.
        val late = epochAt(2026, Calendar.DECEMBER, 31, 23, 30)
        assertEquals("02:30", ClockFormatter.time(late, Locale.US, msk))
        assertEquals("FRI, 1 JAN", ClockFormatter.date(late, Locale.US, msk))
    }

    @Test
    fun formatsRussianLocale() {
        val epoch = epochAt(2026, Calendar.DECEMBER, 31, 9, 5)
        val time = ClockFormatter.time(epoch, Locale("ru"), utc)
        assertEquals("09:05", time)
        val date = ClockFormatter.date(epoch, Locale("ru"), utc)
        assertTrue("unexpected Russian date: $date", date.contains("31") && date.contains("ДЕК"))
    }
}
