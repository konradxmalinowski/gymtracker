package com.konradmalinowski.gymtracker.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private val dayMonth get() = DateTimeFormatter.ofPattern("d MMM", APP_LOCALE)
private val dayMonthYear get() = DateTimeFormatter.ofPattern("d MMM yyyy", APP_LOCALE)
private val weekdayDayMonth get() = DateTimeFormatter.ofPattern("EEEE, d MMMM", APP_LOCALE)
private val monthYear get() = DateTimeFormatter.ofPattern("LLLL yyyy", APP_LOCALE)
val hourMinute: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private val WEEKDAYS_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val WEEKDAYS_PL = listOf("Pon", "Wt", "Śr", "Czw", "Pt", "Sob", "Nd")
val WEEKDAY_SHORT get() = if (AppLanguage.polish) WEEKDAYS_PL else WEEKDAYS_EN

/** Two letters each, for seven buttons in one row. */
val WEEKDAY_TINY get() = if (AppLanguage.polish) listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd") else WEEKDAYS_EN.map { it.take(2) }

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
fun Long.clockTime(zone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(this).atZone(zone).format(hourMinute)
fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun LocalDate.short(today: LocalDate = LocalDate.now()): String = format(if (year == today.year) dayMonth else dayMonthYear)
fun LocalDate.long(): String = format(weekdayDayMonth).sentenceCase()
fun LocalDate.monthAndYear(): String = format(monthYear).sentenceCase()

fun LocalDate.relative(today: LocalDate = LocalDate.now()): String = when (val days = ChronoUnit.DAYS.between(this, today)) {
    0L -> tr("Today", "Dzisiaj")
    1L -> tr("Yesterday", "Wczoraj")
    -1L -> tr("Tomorrow", "Jutro")
    in 2L..6L -> tr("$days days ago", "$days dni temu")
    else -> short(today)
}

/** Goal and reminder weekdays are a bitmask with bit 0 = Monday. */
const val ALL_WEEKDAYS = 0b1111111
fun Int.hasDay(day: DayOfWeek) = this and (1 shl (day.value - 1)) != 0
fun Int.toggleDay(index: Int) = this xor (1 shl index)

fun Int.weekdaysLabel(): String = when (this and ALL_WEEKDAYS) {
    ALL_WEEKDAYS -> tr("Every day", "Codziennie")
    0b0011111 -> tr("Weekdays", "Dni robocze")
    0b1100000 -> tr("Weekends", "Weekendy")
    0 -> tr("No days", "Brak dni")
    else -> WEEKDAY_SHORT.filterIndexed { i, _ -> this and (1 shl i) != 0 }.joinToString(", ")
}

/** Consecutive trained days ending today, or yesterday when today is still open. */
fun currentStreak(trained: Set<LocalDate>, today: LocalDate): Int {
    var day = if (today in trained) today else today.minusDays(1)
    var streak = 0
    while (day in trained) {
        streak++
        day = day.minusDays(1)
    }
    return streak
}

/** Levels 1 to 4 split the non-zero values at their quartiles, so one huge day does not flatten the rest. */
fun heatLevels(values: Map<LocalDate, Double>): Map<LocalDate, Int> {
    val sorted = values.values.filter { it > 0 }.sorted()
    if (sorted.isEmpty()) return emptyMap()
    fun quantile(q: Double): Double {
        val position = (sorted.size - 1) * q
        val low = position.toInt()
        val high = minOf(low + 1, sorted.lastIndex)
        return sorted[low] + (sorted[high] - sorted[low]) * (position - low)
    }
    val (q1, q2, q3) = listOf(.25, .5, .75).map(::quantile)
    return values.filterValues { it > 0 }.mapValues { (_, v) ->
        when {
            v <= q1 -> 1
            v <= q2 -> 2
            v <= q3 -> 3
            else -> 4
        }
    }
}
