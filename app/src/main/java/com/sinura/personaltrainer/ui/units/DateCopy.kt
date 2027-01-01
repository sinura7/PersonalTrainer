package com.sinura.personaltrainer.ui.units

import com.sinura.personaltrainer.domain.ClockCopy
import com.sinura.personaltrainer.domain.ClockFormat
import com.sinura.personaltrainer.domain.HistoryPeriodRange
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * One stamp grammar for History, session detail, the composer, and backup.
 *
 * Display Hours (Regular / Military) used to relabel four quiet-hours chips
 * and nothing else. These formatters read [ClockFormat] so a 24-hour choice
 * is visible on every timestamp the owned surfaces print. Patterns are
 * English day-month, not month-first American stamps: the APK ships `en` only
 * (J3), and a US locale was printing American stamps for everyone.
 *
 * Lives here, not in `domain/`: the domain seam policy bans `java.time`
 * and `Locale` on the shared-target seam (ADR-003, ADR-011).
 */
object DateCopy {
    private val LOCALE: Locale = Locale.ENGLISH
    private val MONTH_YEAR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM yyyy", LOCALE)
    private val MONTH_YEAR_SHORT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM yyyy", LOCALE)
    private val WEEKDAY_LONG: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE d MMMM", LOCALE)
    private val WEEKDAY_FULL_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", LOCALE)
    private val WEEKDAY_SHORT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE d MMM yyyy", LOCALE)
    private val WEEKDAY_DAY: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE d", LOCALE)
    private val DAY_MONTH_YEAR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy", LOCALE)
    private val CIVIL_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMMM yyyy", LOCALE)
    private val FOCUS_TITLE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, MMM d", LOCALE)

    fun dateTime(
        millis: Long,
        clock: ClockFormat,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val local = Instant.ofEpochMilli(millis).atZone(zoneId)
        val date = DAY_MONTH_YEAR.format(local.toLocalDate())
        val time = ClockCopy.format(local.hour, local.minute, clock)
        return "$date, $time"
    }

    fun monthYear(month: YearMonth): String = MONTH_YEAR.format(month)

    fun monthYearShort(month: YearMonth): String = MONTH_YEAR_SHORT.format(month)

    fun monthYearShort(day: LocalDate): String = MONTH_YEAR_SHORT.format(day)

    fun weekdayLong(day: LocalDate): String = WEEKDAY_LONG.format(day)

    fun weekdayFullDate(day: LocalDate): String = WEEKDAY_FULL_DATE.format(day)

    /** Today header: Saturday, Aug 22. */
    fun focusTitle(day: LocalDate): String = FOCUS_TITLE.format(day)

    fun weekdayShort(day: LocalDate): String = WEEKDAY_SHORT.format(day)

    /** Plan week rows: weekday plus day of month, once. [weekdayShort] already carries the day. */
    fun weekdayDay(day: LocalDate): String = WEEKDAY_DAY.format(day)

    /** Uses the available attributed date, without inventing a captured clock time. */
    fun civilDate(epochDay: Long): String = CIVIL_DATE.format(LocalDate.ofEpochDay(epochDay))

    fun periodRange(range: HistoryPeriodRange): String = if (range.startEpochDay == range.endEpochDay) {
        civilDate(range.startEpochDay)
    } else {
        "${civilDate(range.startEpochDay)} – ${civilDate(range.endEpochDay)}"
    }

    fun gymLastHere(lastAtMs: Long?, zone: ZoneId = ZoneId.systemDefault()): String {
        if (lastAtMs == null) return "Not trained here yet"
        val day = Instant.ofEpochMilli(lastAtMs).atZone(zone).toLocalDate()
        return "Last here ${WEEKDAY_SHORT.format(day)}"
    }
}
