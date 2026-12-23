package com.konradmalinowski.gymtracker.domain

enum class RecordType(val key: String, private val en: String, private val pl: String) {
    MAX_WEIGHT("max_weight", "Heaviest set", "Najcięższa seria"),
    ESTIMATED_1RM("estimated_1rm", "Estimated 1RM", "Szacowany 1RM"),
    WEIGHT_AT_REPS("weight_at_reps", "Best weight for reps", "Najlepszy ciężar na powtórzenia"),
    MAX_REPS("max_reps", "Most reps", "Najwięcej powtórzeń"),
    MAX_SET_VOLUME("max_set_volume", "Highest set volume", "Największa objętość serii"),
    MAX_SESSION_VOLUME("max_session_volume", "Highest session volume", "Największa objętość treningu"),
    MAX_DURATION("max_duration", "Longest time", "Najdłuższy czas"),
    MAX_DISTANCE("max_distance", "Longest distance", "Najdłuższy dystans");

    val label get() = tr(en, pl)

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: MAX_WEIGHT
    }
}

val REP_BUCKETS = listOf(1, 2, 3, 5, 8, 10, 12)

data class RecordKey(val type: RecordType, val bucket: Int? = null)

/** Every record a set competes for, with the value it scores. */
fun recordCandidates(type: SetType, v: SetValues, formula: OneRmFormula): Map<RecordKey, Double> {
    if (!type.records) return emptyMap()
    return buildMap {
        val weight = v.weightKg?.takeIf { it > 0 }
        val reps = v.reps?.takeIf { it > 0 }
        val timed = v.durationSeconds != null && v.durationSeconds > 0
        if (weight != null && (reps != null || timed)) put(RecordKey(RecordType.MAX_WEIGHT), weight)
        if (reps != null) put(RecordKey(RecordType.MAX_REPS), reps.toDouble())
        if (weight != null && reps != null) {
            if (reps in REP_BUCKETS) put(RecordKey(RecordType.WEIGHT_AT_REPS, reps), weight)
            put(RecordKey(RecordType.MAX_SET_VOLUME), weight * reps)
            estimateOneRm(type, weight, reps, formula)?.let { put(RecordKey(RecordType.ESTIMATED_1RM), it) }
        }
        if (timed) put(RecordKey(RecordType.MAX_DURATION), v.durationSeconds!!.toDouble())
        v.distanceM?.takeIf { it > 0 }?.let { put(RecordKey(RecordType.MAX_DISTANCE), it) }
    }
}
