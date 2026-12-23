package com.konradmalinowski.gymtracker.data.transfer

import com.konradmalinowski.gymtracker.data.db.ExerciseEntity
import com.konradmalinowski.gymtracker.domain.fold
import kotlinx.serialization.json.Json

private val EQUIPMENT = mapOf(
    "barbell" to "barbell", "dumbbell" to "dumbbell", "cable" to "cable", "machine" to "machine", "kettlebell" to "kettlebells",
    "band" to "bands", "bodyweight" to "body only", "weighted" to "body only", "smith machine" to "machine", "plate loaded" to "machine",
)

private val IN_BRACKETS = Regex("""^(.*)\(([^()]*)\)\s*$""")

/** "Bench Press (Barbell)" says barbell. Null when the brackets hold something else. */
fun equipmentIn(name: String): String? = IN_BRACKETS.find(name)?.let { EQUIPMENT[it.groupValues[2].fold()] }

/**
 * Finds the library's own entry for a name used by Strong or Hevy. Two different exercises must never end up as one,
 * so a name that fits several entries finds nothing and stays an exercise of its own.
 */
class ExerciseMatcher(private val all: List<ExerciseEntity>) {
    private val bySlug = all.filter { it.catalogSlug != null }.associateBy { it.catalogSlug }
    private val byName = all.associateBy { it.nameEn.fold() }
    private val names = all.groupBy { words(it.nameEn) }
    private val aliases = all.flatMap { exercise -> aliasesOf(exercise).map { words(it) to exercise } }.groupBy({ it.first }, { it.second })

    fun find(name: String): ExerciseEntity? {
        val folded = name.fold()
        byName[folded]?.let { return it }
        if (folded in SAME_AS) return bySlug[SAME_AS[folded]]
        val base = IN_BRACKETS.find(name)?.groupValues?.get(1)
        val equipment = equipmentIn(name)?.takeIf { "smith" !in folded }
        return listOf(names, aliases).firstNotNullOfOrNull { index ->
            index[words(name)].single() ?: base?.let { index[words(it)]?.filter { found -> found.equipmentSlug == equipment }.single() }
        }
    }

    private fun List<ExerciseEntity>?.single() = this?.distinctBy { it.id }?.singleOrNull()

    private fun aliasesOf(exercise: ExerciseEntity) = runCatching { Json.decodeFromString<List<String>>(exercise.aliases) }.getOrDefault(emptyList())

    internal companion object {
        private val SEPARATORS = Regex("[^a-z0-9]+")
        private val UP = Regex("""\b(pull|push|chin|sit|step) up""")
        private val IGNORED = setOf("", "the", "with", "a", "on", "to")

        /** The words of a name in any order, singular, so "Lunge (Dumbbell)" equals "Dumbbell Lunges". */
        private fun words(name: String): Set<String> = name.fold().replace(SEPARATORS, " ").replace(UP, "$1up").replace("pull down", "pulldown")
            .split(' ').map { word ->
                when {
                    word in setOf("flys", "flyes", "flies", "flye") -> "fly"
                    word == "db" -> "dumbbell"
                    word.length > 3 && word.endsWith('s') && !word.endsWith("ss") -> word.dropLast(1)
                    else -> word
                }
            }.filterTo(sortedSetOf()) { it !in IGNORED }

        /** Names the rules above miss or get wrong. An empty slug keeps the exercise separate. */
        val SAME_AS = mapOf(
            "ab wheel" to "ab-roller",
            "back extension (weighted hyperextension)" to "hyperextensions-back-extensions",
            "band pullaparts" to "band-pull-apart",
            "bent over row" to "bent-over-barbell-row",
            "bent over row (band)" to "resistance-band-bent-over-row",
            "bent over row - underhand (barbell)" to "underhand-barbell-row",
            "boxing" to "boxing-training",
            "butterfly (pec deck)" to "butterfly",
            "cable core pallof press" to "pallof-press",
            "cable fly crossovers" to "cable-crossover",
            "calf extension (machine)" to "calf-press",
            "calf press on leg press" to "calf-press-on-the-leg-press-machine",
            "chest dip (assisted)" to "assisted-chest-dip-machine",
            "chest dip (weighted)" to "dips-chest-version",
            "chest fly (band)" to "resistance-band-chest-fly",
            "chest press (band)" to "resistance-band-chest-press",
            "hammer curl (band)" to "resistance-band-hammer-curl",
            "hip abductor (machine)" to "machine-hip-abduction",
            "hip adductor (machine)" to "machine-hip-adduction",
            "inverted row (bodyweight)" to "inverted-row",
            "knees to elbows" to "",
            "landmine row" to "barbell-landmine-row",
            "landmine squat and press" to "landmine-squat-to-press",
            "lat pulldown (band)" to "resistance-band-lat-pulldown",
            "low cable fly crossovers" to "low-cable-crossover",
            "overhead press (dumbbell)" to "dumbbell-shoulder-press",
            "plate squeeze (svend press)" to "svend-press",
            "rear delt reverse fly (cable)" to "cable-rear-delt-fly",
            "rear delt reverse fly (dumbbell)" to "reverse-flyes",
            "rear delt reverse fly (machine)" to "reverse-machine-flyes",
            "reverse grip lat pulldown (cable)" to "underhand-cable-pulldowns",
            "romanian deadlift (dumbbell)" to "",
            "rowing (machine)" to "rowing-stationary",
            "rowing machine" to "rowing-stationary",
            "seated cable row - bar wide grip" to "wide-grip-seated-cable-row",
            "seated calf raise (plate loaded)" to "seated-calf-raise",
            "seated shoulder press (machine)" to "leverage-shoulder-press",
            "shoulder press (plate loaded)" to "leverage-shoulder-press",
            "shoulder press (machine plates)" to "leverage-shoulder-press",
            "spinning" to "indoor-cycling-spin-bike",
            "stair machine (floors)" to "stairmaster",
            "stair machine (steps)" to "stairmaster",
            "standing calf raise (smith)" to "smith-standing-leg-calf-raise",
            "straight leg deadlift" to "barbell-straight-leg-deadlift",
            "strict military press (barbell)" to "standing-military-press",
            "treadmill" to "running-treadmill",
            "triceps dip (assisted)" to "assisted-triceps-dips-machine",
            "triceps dip (weighted)" to "dips-triceps-version",
            "triceps extension (cable)" to "cable-rope-overhead-triceps-extension",
            "triceps pressdown" to "triceps-pushdown",
            "triceps pushdown (cable - straight bar)" to "triceps-pushdown",
            "triceps rope pushdown" to "triceps-pushdown-rope-attachment",
        )
    }
}
