package com.rafi.movementplan.domain.date

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Local calendar dates in the device zone. Stored as ISO-8601 `YYYY-MM-DD`.
 * Weeks start on Monday. Sunday belongs to the previous Monday.
 */
object Dates {
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.US)
    private val MONTH_DAY = DateTimeFormatter.ofPattern("d MMM", Locale.US)
    private val EYEBROW = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.US)
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val ENTRY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)

    fun localDate(instant: Instant, zone: ZoneId): LocalDate = instant.atZone(zone).toLocalDate()

    fun today(zone: ZoneId = ZoneId.systemDefault(), instant: Instant = Instant.now()): LocalDate =
        localDate(instant, zone)

    fun weekStart(date: LocalDate): LocalDate {
        val daysFromMonday = (date.dayOfWeek.value + 6) % 7
        return date.minusDays(daysFromMonday.toLong())
    }

    fun iso(date: LocalDate): String = date.toString()

    fun parse(iso: String): LocalDate = LocalDate.parse(iso)

    fun addDays(iso: String, days: Long): String = parse(iso).plusDays(days).toString()

    fun programWeek(anchorMonday: LocalDate?, today: LocalDate): Int {
        if (anchorMonday == null) return 1
        val weeks = ChronoUnit.WEEKS.between(weekStart(anchorMonday), weekStart(today))
        return (weeks + 1).toInt().coerceIn(1, 12)
    }

    fun eyebrow(date: LocalDate): String = date.format(EYEBROW)

    fun monthDay(date: LocalDate): String = date.format(MONTH_DAY)

    fun entryDate(date: LocalDate): String = date.format(ENTRY)

    fun weekdayLetter(date: LocalDate): String = date.format(WEEKDAY).take(1)

    fun clock(instant: Instant, zone: ZoneId): String = instant.atZone(zone).format(CLOCK)

    fun dayNumber(date: LocalDate): String = date.dayOfMonth.toString()

    private val BACKUP = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.US)

    fun backupStamp(instant: Instant, zone: ZoneId): String = instant.atZone(zone).format(BACKUP)
}
