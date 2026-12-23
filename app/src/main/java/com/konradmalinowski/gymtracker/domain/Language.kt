package com.konradmalinowski.gymtracker.domain

import java.util.Locale

/** The language every text in the app is read in. Set once per process start and again when the choice changes. */
object AppLanguage {
    @Volatile
    var polish = false
}

val APP_LOCALE: Locale get() = if (AppLanguage.polish) Locale.forLanguageTag("pl-PL") else Locale.ENGLISH

/** Both languages side by side at the place the text is used, so neither can be forgotten. */
fun tr(en: String, pl: String): String = if (AppLanguage.polish) pl else en

/** Polish needs three forms: 1 seria, 2 serie, 5 serii. */
enum class Noun(private val one: String, private val many: String, private val pl1: String, private val pl2: String, private val pl5: String) {
    WORKOUT("workout", "workouts", "trening", "treningi", "treningów"),
    SET("set", "sets", "seria", "serie", "serii"),
    REP("rep", "reps", "powtórzenie", "powtórzenia", "powtórzeń"),
    EXERCISE("exercise", "exercises", "ćwiczenie", "ćwiczenia", "ćwiczeń"),
    DAY("day", "days", "dzień", "dni", "dni"),
    TRAINING_DAY("training day", "training days", "dzień treningowy", "dni treningowe", "dni treningowych"),
    PERFECT_DAY("perfect day", "perfect days", "dzień idealny", "dni idealne", "dni idealnych"),
    NIGHT("night", "nights", "noc", "noce", "nocy"),
    HOUR("hour", "hours", "godzina", "godziny", "godzin"),
    WEEK("week", "weeks", "tydzień", "tygodnie", "tygodni"),
    RECORD("record", "records", "rekord", "rekordy", "rekordów"),
    PHOTO("photo", "photos", "zdjęcie", "zdjęcia", "zdjęć"),
    FILTER("filter", "filters", "filtr", "filtry", "filtrów"),
    ROW("row", "rows", "wiersz", "wiersze", "wierszy");

    fun of(count: Int): String = when {
        !AppLanguage.polish -> if (count == 1) one else many
        count == 1 -> pl1
        count % 10 in 2..4 && count % 100 !in 12..14 -> pl2
        else -> pl5
    }
}

fun count(n: Int, noun: Noun) = "$n ${noun.of(n)}"
