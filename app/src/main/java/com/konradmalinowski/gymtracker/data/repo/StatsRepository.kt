package com.konradmalinowski.gymtracker.data.repo

import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.SessionTotal
import com.konradmalinowski.gymtracker.domain.APP_LOCALE
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

enum class StatsRange(private val en: String, private val pl: String, val days: Long?) {
    MONTH("4 weeks", "4 tygodnie", 28),
    QUARTER("3 months", "3 miesiące", 90),
    YEAR("1 year", "Rok", 365),
    ALL("All time", "Wszystko", null);

    val label get() = tr(en, pl)

    fun start(today: LocalDate): LocalDate? = days?.let { today.minusDays(it - 1) }
}

data class Bucket(val label: String, val start: LocalDate, val sessions: List<SessionTotal>) {
    val volumeKg get() = sessions.sumOf { it.volumeKg ?: 0.0 }
    val averageMinutes get() = sessions.mapNotNull { it.duration }.filter { it > 0 }.average().takeIf { !it.isNaN() }?.div(60) ?: 0.0
}

/** Weekly buckets up to a year, monthly beyond. Empty buckets stay in, so gaps in training are visible. */
fun bucketSessions(sessions: List<SessionTotal>, range: StatsRange, today: LocalDate): List<Bucket> {
    val from = range.start(today) ?: sessions.minOfOrNull { LocalDate.parse(it.date) } ?: return emptyList()
    val monthly = range == StatsRange.ALL && from < today.minusYears(1)
    val first = if (monthly) from.withDayOfMonth(1) else from.monday()
    val grouped = sessions.groupBy { LocalDate.parse(it.date).let { d -> if (monthly) d.withDayOfMonth(1) else d.monday() } }
    val monthLabel = DateTimeFormatter.ofPattern("MMM yy", APP_LOCALE)
    return generateSequence(first) { if (monthly) it.plusMonths(1) else it.plusWeeks(1) }.takeWhile { it <= today }
        .map { Bucket(if (monthly) it.format(monthLabel) else it.short(today), it, grouped[it].orEmpty()) }.toList()
}

@Singleton
class StatsRepository @Inject constructor(private val db: GymDatabase) {
    fun sessions(from: LocalDate?) = db.stats().observeSessions(from?.toString().orEmpty())
    fun bodyParts(from: LocalDate?) = db.stats().observeBodyParts(from?.toString().orEmpty())
}
