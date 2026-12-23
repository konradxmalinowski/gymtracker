package com.konradmalinowski.gymtracker.ui.workout

import com.konradmalinowski.gymtracker.domain.AppLanguage
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.parseClock
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber

/** What the fields of one set currently show. */
internal data class Draft(val weight: String, val reps: String, val time: String, val distance: String)

internal fun draftOf(v: SetValues, unit: WeightUnit) = Draft(
    weight = v.weightKg?.let(unit::number).orEmpty(),
    reps = v.reps?.toString().orEmpty(),
    time = v.durationSeconds?.let(::formatClock).orEmpty(),
    distance = v.distanceM?.let { trimNumber(it / 1000) }.orEmpty(),
)

/** Untouched fields keep the stored value, so showing 100 kg as 220.5 lb never rewrites it. */
internal fun Draft.applyTo(v: SetValues, unit: WeightUnit): SetValues {
    val shown = draftOf(v, unit)
    return v.copy(
        weightKg = if (weight == shown.weight) v.weightKg else parseDecimal(weight)?.let(unit::toKg),
        reps = if (reps == shown.reps) v.reps else reps.toIntOrNull(),
        durationSeconds = if (time == shown.time) v.durationSeconds else parseClock(time),
        distanceM = if (distance == shown.distance) v.distanceM else parseDecimal(distance)?.let { it * 1000 },
    )
}

/** Digits fill in from the right, like a microwave timer: 130 becomes 1:30. */
internal fun clockFromDigits(input: String): String {
    val digits = input.filter { it.isDigit() }.trimStart('0').take(5)
    if (digits.isEmpty()) return ""
    val seconds = digits.takeLast(2).padStart(2, '0')
    val minutes = digits.dropLast(2)
    return if (minutes.length > 2) "${minutes.dropLast(2)}:${minutes.takeLast(2)}:$seconds" else "${minutes.ifEmpty { "0" }}:$seconds"
}

/** Timing makes sense for holds. Runs and rides are read off the machine. */
internal val TrackingType.hasStopwatch get() = hasDuration && !hasDistance

/** Whether the values are enough to call the set done. */
internal fun SetValues.loggable(tracking: TrackingType) = (!tracking.hasReps || (reps ?: 0) > 0) &&
    (!tracking.hasDuration || tracking.hasDistance || (durationSeconds ?: 0) > 0) &&
    (!tracking.hasDistance || (distanceM ?: 0.0) > 0 || (durationSeconds ?: 0) > 0)

internal fun String.decimalOnly(): String {
    val text = filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').take(7)
    val dot = text.indexOf('.')
    val clean = if (dot < 0) text else text.take(dot + 1) + text.drop(dot + 1).replace(".", "")
    return if (AppLanguage.polish) clean.replace('.', ',') else clean
}

internal fun SetType.shortLabel() = when (this) {
    SetType.NORMAL -> null
    SetType.WARMUP -> tr("Warm-up", "Rozgrz.")
    SetType.DROP -> tr("Drop", "Drop")
    SetType.FAILURE -> tr("Failure", "Upadek")
    SetType.ASSISTED -> tr("Assist", "Asek.")
    SetType.PARTIAL -> tr("Partial", "Część.")
}

internal fun shortSet(v: SetValues, tracking: TrackingType, unit: WeightUnit) =
    if (tracking == TrackingType.WEIGHT_REPS && v.weightKg != null) "${unit.number(v.weightKg)} × ${v.reps ?: 0}" else describeSet(v, tracking, unit)
