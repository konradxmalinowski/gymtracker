package com.konradmalinowski.gymtracker.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

val APP_LOCALE: Locale = Locale.ENGLISH
private val dayMonth = DateTimeFormatter.ofPattern("d MMM", APP_LOCALE)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", APP_LOCALE)
private val weekdayDayMonth = DateTimeFormatter.ofPattern("EEEE, d MMMM", APP_LOCALE)
val monthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", APP_LOCALE)
val hourMinute: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", APP_LOCALE)

val WEEKDAY_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
fun Long.clockTime(zone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(this).atZone(zone).format(hourMinute)
fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun LocalDate.short(today: LocalDate = LocalDate.now()): String = format(if (year == today.year) dayMonth else dayMonthYear)
fun LocalDate.long(): String = format(weekdayDayMonth)

fun LocalDate.relative(today: LocalDate = LocalDate.now()): String = when (val days = ChronoUnit.DAYS.between(this, today)) {
    0L -> "Today"
    1L -> "Yesterday"
    -1L -> "Tomorrow"
    in 2L..6L -> "$days days ago"
    else -> short(today)
}

/** Goal and reminder weekdays are a bitmask with bit 0 = Monday. */
const val ALL_WEEKDAYS = 0b1111111
fun Int.hasDay(day: DayOfWeek) = this and (1 shl (day.value - 1)) != 0
fun Int.toggleDay(index: Int) = this xor (1 shl index)

fun Int.weekdaysLabel(): String = when (this and ALL_WEEKDAYS) {
    ALL_WEEKDAYS -> "Every day"
    0b0011111 -> "Weekdays"
    0b1100000 -> "Weekends"
    0 -> "No days"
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
