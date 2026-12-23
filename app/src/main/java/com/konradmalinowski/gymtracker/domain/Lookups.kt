package com.konradmalinowski.gymtracker.domain

data class Equipment(val slug: String, val label: String, val atHome: Boolean)

val EQUIPMENT = listOf(
    Equipment("body only", "Body only", true),
    Equipment("barbell", "Barbell", false),
    Equipment("dumbbell", "Dumbbell", true),
    Equipment("machine", "Machine", false),
    Equipment("cable", "Cable", false),
    Equipment("kettlebells", "Kettlebell", true),
    Equipment("bands", "Resistance band", true),
    Equipment("medicine ball", "Medicine ball", true),
    Equipment("exercise ball", "Exercise ball", true),
    Equipment("e-z curl bar", "EZ curl bar", false),
    Equipment("foam roll", "Foam roller", true),
    Equipment("other", "Other", false),
)

data class Muscle(val slug: String, val label: String, val bodyPart: String)

val MUSCLES = listOf(
    Muscle("chest", "Chest", "upper"),
    Muscle("shoulders", "Shoulders", "shoulders"),
    Muscle("traps", "Traps", "back"),
    Muscle("lats", "Lats", "back"),
    Muscle("middle back", "Middle back", "back"),
    Muscle("lower back", "Lower back", "back"),
    Muscle("biceps", "Biceps", "arms"),
    Muscle("triceps", "Triceps", "arms"),
    Muscle("forearms", "Forearms", "arms"),
    Muscle("abdominals", "Abs", "core"),
    Muscle("neck", "Neck", "upper"),
    Muscle("quadriceps", "Quads", "legs"),
    Muscle("hamstrings", "Hamstrings", "legs"),
    Muscle("glutes", "Glutes", "legs"),
    Muscle("calves", "Calves", "legs"),
    Muscle("adductors", "Adductors", "legs"),
    Muscle("abductors", "Abductors", "legs"),
)

val BODY_PARTS = linkedMapOf(
    "upper" to "Chest",
    "back" to "Back",
    "shoulders" to "Shoulders",
    "arms" to "Arms",
    "legs" to "Legs",
    "core" to "Core",
)

val CATEGORIES = listOf("strength", "stretching", "plyometrics", "powerlifting", "olympic weightlifting", "strongman", "cardio")
val LEVELS = listOf("beginner", "intermediate", "expert")

private val equipmentBySlug = EQUIPMENT.associateBy { it.slug }
private val muscleBySlug = MUSCLES.associateBy { it.slug }

fun equipmentLabel(slug: String?) = slug?.let { equipmentBySlug[it]?.label ?: it.sentenceCase() }
fun muscleLabel(slug: String) = muscleBySlug[slug]?.label ?: slug.sentenceCase()
fun bodyPartOf(muscle: String) = muscleBySlug[muscle]?.bodyPart
fun bodyPartLabel(key: String?) = key?.let { BODY_PARTS[it] ?: it.sentenceCase() } ?: "Other"
fun isHomeFriendly(slug: String?) = slug == null || equipmentBySlug[slug]?.atHome == true

fun String.sentenceCase() = replaceFirstChar { it.uppercase(APP_LOCALE) }

private val combiningMarks = Regex("\\p{M}+")

/** Lowercase without accents, so "lawka" finds "Ławka". */
fun String.fold(): String =
    java.text.Normalizer.normalize(lowercase(APP_LOCALE), java.text.Normalizer.Form.NFD)
        .replace(combiningMarks, "").replace('ł', 'l').trim()
