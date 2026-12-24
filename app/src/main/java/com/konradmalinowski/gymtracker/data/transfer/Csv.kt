package com.konradmalinowski.gymtracker.data.transfer

import com.konradmalinowski.gymtracker.domain.tr

val CSV_HEADER = listOf(
    "date", "time", "session_id", "session_title", "plan", "day", "exercise", "exercise_slug", "exercise_id", "set_number",
    "set_type", "is_warmup", "weight_kg", "weight_lb", "reps", "rpe", "duration_seconds", "distance_m", "volume_kg",
    "estimated_1rm_kg", "is_pr", "set_note", "session_note",
)

private const val BOM = "\uFEFF"

fun encodeCsv(rows: List<List<String>>): String = rows.joinToString("\r\n", prefix = BOM, postfix = "\r\n") { row -> row.joinToString(",", transform = ::csvField) }

/** A leading = + - @ would run as a formula in a spreadsheet, so it is stored as text. */
private fun csvField(value: String): String {
    val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
    return if (safe.any { it in ",\"\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
}

fun decodeCsv(text: String): List<List<String>> {
    val input = text.removePrefix(BOM)
    // Spreadsheets save with a semicolon where the comma is the decimal separator.
    val separator = input.lineSequence().firstOrNull().orEmpty().let { header -> listOf(',', ';', '\t').maxBy { mark -> header.count { it == mark } } }
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    fun endRow() {
        row += field.toString()
        field.clear()
        if (row.size > 1 || row[0].isNotEmpty()) rows += row
        row = mutableListOf()
    }
    while (i < input.length) {
        val c = input[i]
        when {
            quoted && c == '"' && input.getOrNull(i + 1) == '"' -> {
                field.append('"')
                i++
            }
            c == '"' -> quoted = !quoted
            quoted -> field.append(c)
            c == separator -> {
                row += field.toString()
                field.clear()
            }
            c == '\r' || c == '\n' -> {
                if (c == '\r' && input.getOrNull(i + 1) == '\n') i++
                endRow()
            }
            else -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

/** Reads "82.5", "82,5" and "1,082.5". */
internal fun csvNumber(text: String): Double? = (if ('.' in text) text.replace(",", "") else text.replace(',', '.')).toDoubleOrNull()?.takeIf { it.isFinite() }

data class CsvWorkout(val sessionId: String?, val rows: List<Map<String, String>>, val durationSeconds: Int? = null)

/** Rows of one workout share a session id; files edited by hand may only share date and title. */
fun groupCsv(text: String): List<CsvWorkout> {
    val rows = decodeCsv(text)
    val header = rows.firstOrNull()?.map { it.trim().lowercase() }
    if (header == null || !header.containsAll(listOf("date", "exercise"))) {
        throw InvalidBackupException(tr("The CSV needs a header row with at least \"date\" and \"exercise\".", "Plik CSV musi mieć wiersz nagłówka z co najmniej kolumnami \"date\" i \"exercise\"."))
    }
    return rows.drop(1)
        .map { fields -> header.zip(fields).associate { (key, value) -> key to value.removeFormulaGuard().trim() }.withPlainMoment() }
        .filter { !it["date"].isNullOrEmpty() && !it["exercise"].isNullOrEmpty() }
        .groupBy { row -> row["date"] to (row["session_id"].orEmpty().ifEmpty { row["session_title"].orEmpty() }) }
        .values.map { group -> CsvWorkout(group.first()["session_id"]?.ifEmpty { null }, group) }
}

private val DAY_FIRST = Regex("""(\d{1,2})[.-](\d{1,2})[.-](\d{4})(?: .*)?""")
private val SHORT_HOUR = Regex("""\d:\d\d(?::\d\d)?""")

/** A spreadsheet that opens and saves the file rewrites 2026-01-31 as 31.01.2026 and 09:05 as 9:05. */
private fun Map<String, String>.withPlainMoment(): Map<String, String> {
    val date = DAY_FIRST.matchEntire(this["date"].orEmpty())?.destructured?.let { (day, month, year) -> "$year-${month.padStart(2, '0')}-${day.padStart(2, '0')}" }
    val time = this["time"]?.takeIf(SHORT_HOUR::matches)?.let { "0$it" }
    return this + listOfNotNull(date?.let { "date" to it }, time?.let { "time" to it })
}

private fun String.removeFormulaGuard() = if (length > 1 && this[0] == '\'' && this[1] in "=+-@") drop(1) else this
