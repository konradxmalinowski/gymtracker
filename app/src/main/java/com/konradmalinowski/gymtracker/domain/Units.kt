package com.konradmalinowski.gymtracker.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val LB_PER_KG = 2.20462262185
private const val CM_PER_IN = 2.54

enum class WeightUnit(val key: String, val label: String, val step: Double) {
    KG("kg", "kg", 2.5),
    LB("lb", "lb", 5.0);

    fun fromKg(kg: Double) = if (this == KG) kg else kg * LB_PER_KG
    fun toKg(value: Double) = if (this == KG) value else value / LB_PER_KG

    /** Rounded for display to what plates can actually make: 0.25 kg or 0.5 lb. */
    fun display(kg: Double): Double {
        val grain = if (this == KG) 4.0 else 2.0
        return (fromKg(kg) * grain).roundToLong() / grain
    }

    fun number(kg: Double) = trimNumber(display(kg))
    fun format(kg: Double) = "${number(kg)} $label"
    fun volume(kg: Double) = "${groupedNumber(fromKg(kg).roundToLong())} $label"

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: KG
    }
}

enum class LengthUnit(val key: String, val label: String) {
    CM("cm", "cm"),
    IN("in", "in");

    fun fromCm(cm: Double) = if (this == CM) cm else cm / CM_PER_IN
    fun toCm(value: Double) = if (this == CM) value else value * CM_PER_IN

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: CM
    }
}

fun trimNumber(value: Double, decimals: Int = 2): String {
    val text = String.format(Locale.US, "%.${decimals}f", value)
    val trimmed = if ('.' in text) text.trimEnd('0').trimEnd('.') else text
    return if (trimmed == "-0") "0" else if (AppLanguage.polish) trimmed.replace('.', ',') else trimmed
}

fun groupedNumber(value: Long): String =
    String.format(Locale.US, "%,d", value).let { if (AppLanguage.polish) it.replace(',', '\u00A0') else it }

fun parseDecimal(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

fun formatClock(totalSeconds: Int): String {
    val s = abs(totalSeconds)
    return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}

fun formatDuration(totalSeconds: Int): String {
    val minutes = (totalSeconds / 60.0).roundToInt()
    return when {
        totalSeconds < 60 -> "$totalSeconds s"
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

/** Accepts "90" (seconds), "1:30" and "1:02:30". */
fun parseClock(text: String): Int? {
    val parts = text.trim().split(':').map { it.toIntOrNull() ?: return null }
    if (parts.isEmpty() || parts.size > 3 || parts.any { it < 0 }) return null
    return parts.fold(0) { total, part -> total * 60 + part }
}

fun formatDistance(meters: Double): String =
    if (meters >= 1000) "${trimNumber(meters / 1000)} km" else "${trimNumber(meters, 0)} m"

/** One readable line for a set, e.g. "82.5 kg x 8" or "1:30". */
fun describeSet(v: SetValues, tracking: TrackingType, unit: WeightUnit): String {
    val weight = v.weightKg?.takeIf { it > 0 }
    val time = v.durationSeconds?.takeIf { it > 0 }?.let(::formatClock)
    return when {
        tracking.hasDistance && (v.distanceM != null || time != null) -> listOfNotNull(v.distanceM?.let(::formatDistance), time).joinToString(tr(" in ", " w "))
        time != null -> if (weight != null) tr("${unit.format(weight)} for $time", "${unit.format(weight)} przez $time") else time
        weight != null && tracking.isBodyweight -> "+${unit.format(weight)} × ${v.reps ?: 0}"
        weight != null -> "${unit.format(weight)} × ${v.reps ?: 0}"
        else -> tr("${v.reps ?: 0} reps", "${v.reps ?: 0} powt.")
    }.ifEmpty { tr("No values", "Brak danych") }
}
