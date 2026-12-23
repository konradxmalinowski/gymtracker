package com.konradmalinowski.gymtracker.domain

/** One exercise of a ready-made plan, named by its catalog slug. A null [low] means the exercise is timed. */
data class ReadyExercise(val slug: String, val sets: Int, val low: Int?, val high: Int?, val restSeconds: Int)

data class ReadyDay(val name: String, val weekdays: Int, val exercises: List<ReadyExercise>)

data class ReadyPlan(val name: String, val description: String, val days: List<ReadyDay>)

private fun big(slug: String, sets: Int = 3, low: Int = 5, high: Int = 8) = ReadyExercise(slug, sets, low, high, 180)
private fun mid(slug: String, sets: Int = 3, low: Int = 8, high: Int = 12) = ReadyExercise(slug, sets, low, high, 120)
private fun small(slug: String, sets: Int = 3, low: Int = 10, high: Int = 15) = ReadyExercise(slug, sets, low, high, 75)
private fun timed(slug: String, sets: Int = 3) = ReadyExercise(slug, sets, null, null, 60)

/** Monday is 1. */
private fun on(vararg days: Int) = days.fold(0) { mask, day -> mask or (1 shl (day - 1)) }

fun readyPlans(): List<ReadyPlan> = listOf(
    ReadyPlan(
        "Full Body",
        tr("3 days a week, the whole body each time. A good start, or for a busy week.", "3 dni w tygodniu, za każdym razem całe ciało. Dobre na początek albo na zajęte tygodnie."),
        listOf(
            ReadyDay(
                "Full Body A", on(1),
                listOf(big("barbell-squat"), big("barbell-bench-press-medium-grip"), mid("seated-cable-rows"), mid("romanian-deadlift", 2), small("side-lateral-raise", 2), timed("plank")),
            ),
            ReadyDay(
                "Full Body B", on(3),
                listOf(big("barbell-deadlift", 2), mid("dumbbell-shoulder-press"), mid("wide-grip-lat-pulldown"), mid("leg-press"), small("dumbbell-bicep-curl", 2), small("triceps-pushdown", 2)),
            ),
            ReadyDay(
                "Full Body C", on(5),
                listOf(mid("goblet-squat"), mid("incline-dumbbell-press"), mid("one-arm-dumbbell-row"), small("lying-leg-curls"), small("face-pull", 2), small("standing-calf-raises", 2)),
            ),
        ),
    ),
    ReadyPlan(
        "Upper / Lower",
        tr("4 days a week, upper and lower body in turn. Each muscle is trained twice.", "4 dni w tygodniu, na zmianę góra i dół. Każda partia pracuje dwa razy."),
        listOf(
            ReadyDay(
                tr("Upper A", "Góra A"), on(1),
                listOf(big("barbell-bench-press-medium-grip", 4), big("bent-over-barbell-row", 4), mid("dumbbell-shoulder-press"), mid("wide-grip-lat-pulldown"), small("barbell-curl"), small("triceps-pushdown")),
            ),
            ReadyDay(
                tr("Lower A", "Dół A"), on(2),
                listOf(big("barbell-squat", 4), mid("romanian-deadlift"), mid("leg-press"), small("lying-leg-curls"), small("standing-calf-raises", 4), timed("plank")),
            ),
            ReadyDay(
                tr("Upper B", "Góra B"), on(4),
                listOf(big("standing-military-press"), mid("pullups", 3, 5, 10), mid("incline-dumbbell-press"), mid("seated-cable-rows"), small("side-lateral-raise"), small("hammer-curls", 2), small("triceps-pushdown-rope-attachment", 2)),
            ),
            ReadyDay(
                tr("Lower B", "Dół B"), on(5),
                listOf(big("barbell-deadlift"), mid("dumbbell-lunges"), small("leg-extensions"), small("lying-leg-curls"), small("seated-calf-raise", 4), small("hanging-leg-raise", 3, 8, 15)),
            ),
        ),
    ),
    ReadyPlan(
        "Push Pull Legs",
        tr("3 days a week: pressing, pulling and legs. Go round twice for 6 days.", "3 dni w tygodniu: wyciskanie, przyciąganie i nogi. Dwie rundy dają 6 dni."),
        listOf(
            ReadyDay(
                "Push", on(1),
                listOf(big("barbell-bench-press-medium-grip", 4), mid("dumbbell-shoulder-press"), mid("incline-dumbbell-press"), small("side-lateral-raise", 4), small("triceps-pushdown-rope-attachment")),
            ),
            ReadyDay(
                "Pull", on(3),
                listOf(big("bent-over-barbell-row", 4), mid("wide-grip-lat-pulldown"), mid("seated-cable-rows"), small("face-pull"), small("barbell-curl"), small("hammer-curls", 2)),
            ),
            ReadyDay(
                "Legs", on(5),
                listOf(big("barbell-squat", 4), mid("romanian-deadlift"), mid("leg-press"), small("lying-leg-curls"), small("standing-calf-raises", 4), small("cable-crunch")),
            ),
        ),
    ),
)
