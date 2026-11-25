package org.lineageos.pcfiles.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Sizes in decimal units with one digit ("1.2 kB", "3.4 MB"), in the user's number format. */
object FileSizes {
    private val UNITS = listOf("kB", "MB", "GB", "TB", "PB")
    private const val STEP = 1000.0
    private const val ROUNDS_UP = 999.95

    /** Null below a kilobyte: the app says "N bytes" in the user's language. */
    fun format(bytes: Long, locale: Locale): String? {
        if (bytes < STEP) return null
        var value = bytes / STEP
        var unit = 0
        while (value >= ROUNDS_UP && unit < UNITS.lastIndex) {
            value /= STEP
            unit++
        }
        return String.format(locale, "%.1f %s", value, UNITS[unit])
    }
}

/** A date in a list: the time today and yesterday ("Yesterday" comes from the app), the day otherwise. */
data class DateLabel(val kind: Kind, val text: String) {
    enum class Kind { TODAY, YESTERDAY, THIS_YEAR, OLDER }
}

object DateLabels {
    fun build(millis: Long, now: Long, zone: ZoneId, locale: Locale): DateLabel {
        val date = Instant.ofEpochMilli(millis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        return when {
            date.toLocalDate() == today -> DateLabel(DateLabel.Kind.TODAY, date.format(time))
            date.toLocalDate() == today.minusDays(1) -> DateLabel(DateLabel.Kind.YESTERDAY, date.format(time))
            date.year == today.year ->
                DateLabel(DateLabel.Kind.THIS_YEAR, date.format(DateTimeFormatter.ofPattern("d MMM", locale)))
            else ->
                DateLabel(DateLabel.Kind.OLDER, date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)))
        }
    }

    /** Date and time, for the properties window. */
    fun full(millis: Long, zone: ZoneId, locale: Locale): String =
        Instant.ofEpochMilli(millis).atZone(zone)
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale))
}

object SearchText {
    /** Every word of the query is in the name, ignoring case and accents. */
    fun matches(name: String, query: String): Boolean {
        val words = TextKeys.fold(query).split(' ', '\t').filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val folded = TextKeys.fold(name)
        return words.all { it in folded }
    }
}
