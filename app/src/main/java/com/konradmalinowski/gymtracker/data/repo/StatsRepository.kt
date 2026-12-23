package com.konradmalinowski.gymtracker.data.repo

import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.ProgressRow
import com.konradmalinowski.gymtracker.data.db.SessionTotal
import com.konradmalinowski.gymtracker.domain.APP_LOCALE
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.isPlateau
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.muscleShare
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.map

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

data class Stalled(val exerciseId: String, val name: String, val sessions: Int, val since: LocalDate)

private const val STALLED_RECENT_DAYS = 28L

/** What the best set of a session was worth, comparable between sessions of the same exercise. */
private fun ProgressRow.worth(): Double? {
    val tracking = TrackingType.of(trackingType)
    return when {
        tracking.isBodyweight -> reps?.let { (weightKg ?: 0.0) * 1000 + it }
        tracking.hasReps && tracking.hasWeight -> weightKg?.let { kg -> reps?.let { kg * (1 + it / 30.0) } }
        tracking.hasReps -> reps?.toDouble()
        tracking.hasDistance -> null
        else -> durationSeconds?.toDouble()
    }
}

/** Exercises still being trained whose best set has not improved for at least three sessions, the longest standstill first. */
fun stalledExercises(rows: List<ProgressRow>, today: LocalDate): List<Stalled> =
    rows.groupBy { it.exerciseId }.values.mapNotNull { sets ->
        val sessions = sets.groupBy { it.sessionId }.values.mapNotNull { list -> list.mapNotNull { it.worth() }.maxOrNull()?.let { LocalDate.parse(list.first().date) to it } }
        if (sessions.isEmpty() || sessions.last().first < today.minusDays(STALLED_RECENT_DAYS)) return@mapNotNull null
        val best = sessions.map { it.second }
        if (!isPlateau(best)) return@mapNotNull null
        val at = best.indexOfFirst { it >= best.max() - 1e-6 }
        Stalled(sets.last().exerciseId, sets.last().name, sessions.size - 1 - at, sessions[at].first)
    }.sortedByDescending { it.sessions }

@Singleton
class StatsRepository @Inject constructor(private val db: GymDatabase) {
    fun sessions(from: LocalDate?) = db.stats().observeSessions(from?.toString().orEmpty())
    fun muscleSets(from: LocalDate) = db.stats().observeMuscleSets(from.toString()).map { rows ->
        rows.groupBy { it.muscle }.mapValues { (_, list) -> list.sumOf { it.sets * muscleShare(it.role) } }
    }

    fun stalled(today: LocalDate) = db.stats().observeProgress(today.minusMonths(6).toString()).map { stalledExercises(it, today) }

    fun bodyParts(from: LocalDate?) = db.stats().observeBodyParts(from?.toString().orEmpty())
}
