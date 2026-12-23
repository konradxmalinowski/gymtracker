package com.konradmalinowski.gymtracker.domain

import java.util.Locale

data class Equipment(val slug: String, private val en: String, private val pl: String, val atHome: Boolean) {
    val label get() = tr(en, pl)
}

val EQUIPMENT = listOf(
    Equipment("body only", "Body only", "Bez sprzętu", true),
    Equipment("barbell", "Barbell", "Sztanga", false),
    Equipment("dumbbell", "Dumbbell", "Hantle", true),
    Equipment("machine", "Machine", "Maszyna", false),
    Equipment("cable", "Cable", "Wyciąg", false),
    Equipment("kettlebells", "Kettlebell", "Kettlebell", true),
    Equipment("bands", "Resistance band", "Guma oporowa", true),
    Equipment("medicine ball", "Medicine ball", "Piłka lekarska", true),
    Equipment("exercise ball", "Exercise ball", "Piłka gimnastyczna", true),
    Equipment("e-z curl bar", "EZ curl bar", "Sztanga łamana", false),
    Equipment("foam roll", "Foam roller", "Roller", true),
    Equipment("other", "Other", "Inne", false),
)

data class Muscle(val slug: String, private val en: String, private val pl: String, val bodyPart: String) {
    val label get() = tr(en, pl)
}

val MUSCLES = listOf(
    Muscle("chest", "Chest", "Klatka piersiowa", "upper"),
    Muscle("shoulders", "Shoulders", "Barki", "shoulders"),
    Muscle("traps", "Traps", "Czworoboczne", "back"),
    Muscle("lats", "Lats", "Najszerszy grzbietu", "back"),
    Muscle("middle back", "Middle back", "Środek pleców", "back"),
    Muscle("lower back", "Lower back", "Dolne plecy", "back"),
    Muscle("biceps", "Biceps", "Biceps", "arms"),
    Muscle("triceps", "Triceps", "Triceps", "arms"),
    Muscle("forearms", "Forearms", "Przedramiona", "arms"),
    Muscle("abdominals", "Abs", "Brzuch", "core"),
    Muscle("neck", "Neck", "Szyja", "upper"),
    Muscle("quadriceps", "Quads", "Czworogłowe uda", "legs"),
    Muscle("hamstrings", "Hamstrings", "Dwugłowe uda", "legs"),
    Muscle("glutes", "Glutes", "Pośladki", "legs"),
    Muscle("calves", "Calves", "Łydki", "legs"),
    Muscle("adductors", "Adductors", "Przywodziciele", "legs"),
    Muscle("abductors", "Abductors", "Odwodziciele", "legs"),
)

val BODY_PARTS
    get() = linkedMapOf(
        "upper" to tr("Chest", "Klatka"),
        "back" to tr("Back", "Plecy"),
        "shoulders" to tr("Shoulders", "Barki"),
        "arms" to tr("Arms", "Ręce"),
        "legs" to tr("Legs", "Nogi"),
        "core" to tr("Core", "Brzuch"),
    )

private val CATEGORY_PL = linkedMapOf(
    "strength" to "Siłowe", "stretching" to "Rozciąganie", "plyometrics" to "Plyometria", "powerlifting" to "Trójbój siłowy",
    "olympic weightlifting" to "Dwubój olimpijski", "strongman" to "Strongman", "cardio" to "Cardio",
)
private val LEVEL_PL = linkedMapOf("beginner" to "Początkujący", "intermediate" to "Średni", "expert" to "Zaawansowany")

val CATEGORIES = CATEGORY_PL.keys.toList()
val LEVELS = LEVEL_PL.keys.toList()

fun categoryLabel(key: String) = tr(key.sentenceCase(), CATEGORY_PL[key] ?: key.sentenceCase())
fun mechanicLabel(key: String) = if (key == "isolation") tr("Isolation", "Izolowane") else tr("Compound", "Wielostawowe")
fun levelLabel(key: String) = tr(key.sentenceCase(), LEVEL_PL[key] ?: key.sentenceCase())

private val equipmentBySlug = EQUIPMENT.associateBy { it.slug }
private val muscleBySlug = MUSCLES.associateBy { it.slug }

fun equipmentLabel(slug: String?) = slug?.let { equipmentBySlug[it]?.label ?: it.sentenceCase() }
fun muscleLabel(slug: String) = muscleBySlug[slug]?.label ?: slug.sentenceCase()
fun bodyPartOf(muscle: String) = muscleBySlug[muscle]?.bodyPart
fun bodyPartLabel(key: String?) = key?.let { BODY_PARTS[it] ?: it.sentenceCase() } ?: tr("Other", "Inne")
fun isHomeFriendly(slug: String?) = slug == null || equipmentBySlug[slug]?.atHome == true

fun String.sentenceCase() = replaceFirstChar { it.uppercase(APP_LOCALE) }

private val combiningMarks = Regex("\\p{M}+")

/** Lowercase without accents, so "lawka" finds "Ławka". */
fun String.fold(): String =
    java.text.Normalizer.normalize(lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(combiningMarks, "").replace('ł', 'l').trim()
