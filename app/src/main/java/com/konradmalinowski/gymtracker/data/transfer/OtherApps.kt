package com.konradmalinowski.gymtracker.data.transfer

import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.fold
import com.konradmalinowski.gymtracker.domain.tr
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

enum class CsvSource(val label: String) { GYMTRACKER("GymTracker"), STRONG("Strong"), HEVY("Hevy") }

/** [unitMissing]: the file has weights but never says whether they are kilograms or pounds. */
data class CsvFile(val source: CsvSource, val unitMissing: Boolean, val workouts: List<CsvWorkout>)

private typealias CsvRow = Map<String, String>

/** Reads GymTracker's own table and the exports of Strong and Hevy. [unit] counts only where the file names none. */
fun readCsv(text: String, unit: WeightUnit = WeightUnit.KG, zone: ZoneId = ZoneId.systemDefault()): CsvFile {
    val rows = decodeCsv(text)
    val header = rows.firstOrNull()?.map { it.trim().lowercase() }.orEmpty()
    val source = when {
        header.containsAll(listOf("exercise_title", "start_time")) -> CsvSource.HEVY
        header.containsAll(listOf("date", "exercise name", "set order")) -> CsvSource.STRONG
        else -> return CsvFile(CsvSource.GYMTRACKER, false, groupCsv(text))
    }
    val table = rows.drop(1).map { fields -> header.zip(fields.map(String::trim)).toMap() }
    val weight = Measure.find(header, "weight")
    val distance = Measure.find(header, "distance")
    val named = if (source == CsvSource.HEVY) hevyRows(table) else strongRows(table)
    val unitMissing = named.any { (row, _) -> weight?.unitOf(row) == null && (weight?.valueOf(row) ?: 0.0) != 0.0 }

    val sets = named.mapNotNull { (row, canonical) ->
        val pounds = weight?.unitOf(row)?.startsWith("lb") ?: (unit == WeightUnit.LB)
        val load = weight?.valueOf(row)?.let(Math::abs)?.takeIf { it > 0 }
        val metres = distance?.valueOf(row)?.takeIf { it > 0 }?.let { it * metresIn(distance.unitOf(row) ?: if (pounds) "mi" else "km") }
        val seconds = row.number("seconds", "duration_seconds")?.takeIf { it > 0 }
        val reps = row.number("reps")?.takeIf { it > 0 || (load != null && seconds == null) }
        if (load == null && metres == null && seconds == null && reps == null) return@mapNotNull null
        canonical + listOfNotNull(
            load?.let { (if (pounds) "weight_lb" else "weight_kg") to it.toString() }, metres?.let { "distance_m" to it.toString() },
            seconds?.let { "duration_seconds" to it.toString() }, reps?.let { "reps" to it.toString() }, row.number("rpe")?.let { "rpe" to it.toString() },
        )
    }
    val workouts = sets.groupBy { Triple(it["start"], it["session_title"], it["number"]) }.map { (key, group) ->
        val start = parseMoment(key.first.orEmpty(), zone)
        val end = group.first()["end"]?.let { parseMoment(it, zone) }
        val seconds = end?.let { java.time.Duration.between(start, it).seconds.toInt() } ?: parseLength(group.first()["length"].orEmpty())
        CsvWorkout(
            // The same workout gets the same id every time, so a second import of a longer export adds only what is new.
            sessionId = UUID.nameUUIDFromBytes("${source.name}|$start|${key.second}|${key.third.orEmpty()}".encodeToByteArray()).toString(),
            rows = group.map { it + mapOf("date" to start.toLocalDate().toString(), "time" to start.toLocalTime().toString()) },
            durationSeconds = seconds.takeIf { it in 1..MAX_SECONDS },
        )
    }
    if (workouts.isEmpty()) throw InvalidBackupException(tr("This ${source.label} file has no sets in it.", "W tym pliku ze ${source.label} nie ma żadnych serii."))
    return CsvFile(source, unitMissing, workouts)
}

private const val MAX_SECONDS = 24 * 3600

private fun hevyRows(table: List<CsvRow>): List<Pair<CsvRow, CsvRow>> = table.filter { !it["exercise_title"].isNullOrEmpty() }.map { row ->
    val type = when (row["set_type"]) {
        "warmup" -> SetType.WARMUP
        "dropset" -> SetType.DROP
        "failure" -> SetType.FAILURE
        else -> SetType.NORMAL
    }
    row to canonical(row.getValue("exercise_title"), type, row["title"], row["start_time"]) + mapOf(
        "end" to row["end_time"].orEmpty(), "session_note" to row["description"].orEmpty(), "exercise_note" to row["exercise_notes"].orEmpty(),
        "superset" to row["superset_id"].orEmpty(),
    ).filterValues { it.isNotEmpty() }
}

private fun strongRows(table: List<CsvRow>): List<Pair<CsvRow, CsvRow>> = table.mapNotNull { row ->
    val name = row["exercise name"]?.ifEmpty { null } ?: return@mapNotNull null
    val order = row["set order"].orEmpty()
    val type = when {
        order.equals("W", true) -> SetType.WARMUP
        order.equals("D", true) -> SetType.DROP
        order.equals("F", true) -> SetType.FAILURE
        order.toDoubleOrNull() != null -> SetType.NORMAL
        // "Rest Timer" and "Note" rows sit between the sets.
        else -> return@mapNotNull null
    }
    row to canonical(name, type, row["workout name"], row["date"]) + mapOf(
        "length" to (row["duration (sec)"] ?: row["duration"]).orEmpty(), "session_note" to row["workout notes"].orEmpty(),
        "exercise_note" to row["notes"].orEmpty(), "number" to row["workout #"].orEmpty(),
    ).filterValues { it.isNotEmpty() }
}

/** On an assisted machine the number is the help, not the load, so it must not count as volume or a record. */
private fun canonical(exercise: String, type: SetType, title: String?, start: String?) = mapOf(
    "exercise" to exercise, "session_title" to title.orEmpty(), "start" to start.orEmpty(),
    "set_type" to (if (type == SetType.NORMAL && "assisted" in exercise.lowercase()) SetType.ASSISTED else type).key,
)

/** A column such as "Weight", "Weight (kg)" or "weight_lbs", with its unit in the header or in a column of its own. */
private class Measure(private val column: String, private val unit: String?, private val unitColumn: String) {
    fun unitOf(row: CsvRow) = unit ?: row[unitColumn]?.lowercase()?.ifEmpty { null }
    fun valueOf(row: CsvRow) = row.number(column)

    companion object {
        fun find(header: List<String>, name: String): Measure? {
            val pattern = Regex("""$name(?: \((.+)\)|_(.+))?""")
            return header.firstNotNullOfOrNull { column ->
                pattern.matchEntire(column)?.let { Measure(column, it.groupValues.drop(1).firstOrNull(String::isNotEmpty), "$name unit") }
            }
        }
    }
}

private fun CsvRow.number(vararg columns: String) = columns.firstNotNullOfOrNull { this[it]?.let(::csvNumber) }

private fun metresIn(unit: String) = when (unit) {
    "km", "kilometers", "kilometres" -> 1000.0
    "mi", "mile", "miles" -> 1609.344
    "ft", "feet" -> 0.3048
    "yd", "yards" -> 0.9144
    else -> 1.0
}

private val LENGTH_PART = Regex("""(\d+)\s*([hms])""")

/** "1h 5m" or plain seconds. */
private fun parseLength(text: String): Int = csvNumber(text)?.toInt()
    ?: LENGTH_PART.findAll(text.lowercase()).sumOf { it.groupValues[1].toInt() * when (it.groupValues[2]) { "h" -> 3600; "m" -> 60; else -> 1 } }

private val ISO = Regex("""(\d{4})-(\d\d)-(\d\d)(?:[T ](\d\d):(\d\d)(?::(\d\d))?(?:\.\d+)?)?\s*(Z|[+-]\d\d:?\d\d)?""")
private val DAY_FIRST = Regex("""(\d{1,2})\.? (\p{L}+)\.? (\d{4})(.*)""")
private val MONTH_FIRST = Regex("""(\p{L}+)\.? (\d{1,2}), (\d{4})(.*)""")
private val CLOCK = Regex("""(\d{1,2}):(\d\d)(?::(\d\d))?\s*([ap]m)?""")

/** Hevy writes months in the language of the phone. */
private val MONTHS: Map<String, Int> by lazy {
    buildMap {
        for (language in listOf("en", "pl", "de", "es", "fr", "it", "pt", "nl", "sv", "cs")) for (style in listOf(TextStyle.FULL, TextStyle.FULL_STANDALONE, TextStyle.SHORT, TextStyle.SHORT_STANDALONE)) {
            Month.entries.forEach { putIfAbsent(it.getDisplayName(style, Locale.forLanguageTag(language)).fold().trimEnd('.'), it.value) }
        }
    }
}

private fun monthOf(name: String): Int? = name.fold().let { folded ->
    MONTHS[folded] ?: MONTHS.filterKeys { it.startsWith(folded) }.values.distinct().singleOrNull()
}

internal fun parseMoment(text: String, zone: ZoneId): LocalDateTime = runCatching {
    ISO.matchEntire(text)?.destructured?.let { (year, month, day, hour, minute, second, offset) ->
        fun part(value: String) = value.ifEmpty { "0" }.toInt()
        val local = LocalDateTime.of(part(year), part(month), part(day), if (hour.isEmpty()) 12 else part(hour), part(minute), part(second))
        if (offset.isEmpty()) local else local.atOffset(ZoneOffset.of(offset)).atZoneSameInstant(zone).toLocalDateTime()
    } ?: run {
        val (day, month, year, rest) = DAY_FIRST.matchEntire(text)?.destructured
            ?: MONTH_FIRST.matchEntire(text)!!.destructured.let { (month, day, year, rest) -> DAY_FIRST.matchEntire("$day $month $year$rest")!!.destructured }
        val clock = CLOCK.find(rest.lowercase())?.groupValues
        val hour = clock?.get(1)?.toInt() ?: 12
        val evening = clock?.get(4)
        LocalDateTime.of(
            year.toInt(), monthOf(month)!!, day.toInt(),
            if (evening.isNullOrEmpty()) hour else hour % 12 + if (evening == "pm") 12 else 0, clock?.get(2)?.toInt() ?: 0,
        )
    }
}.getOrElse { throw InvalidBackupException(tr("The date \"$text\" in this file could not be read.", "Nie udało się odczytać daty \"$text\" z tego pliku.")) }
