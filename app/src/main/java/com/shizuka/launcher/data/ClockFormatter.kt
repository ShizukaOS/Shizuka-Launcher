package com.shizuka.launcher.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Formats the desktop clock/date widget; pure Kotlin so it is testable on the JVM. */
object ClockFormatter {

    fun time(
        epochMs: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val format = SimpleDateFormat("HH:mm", locale)
        format.timeZone = timeZone
        return format.format(Date(epochMs))
    }

    fun date(
        epochMs: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val format = SimpleDateFormat("EEE, d MMM", locale)
        format.timeZone = timeZone
        return format.format(Date(epochMs)).uppercase(locale)
    }
}
