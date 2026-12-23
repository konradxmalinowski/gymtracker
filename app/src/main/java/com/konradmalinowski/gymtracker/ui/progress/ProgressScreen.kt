package com.konradmalinowski.gymtracker.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.konradmalinowski.gymtracker.data.db.RecordRow
import com.konradmalinowski.gymtracker.data.db.SessionTotal
import com.konradmalinowski.gymtracker.data.repo.StatsRange
import com.konradmalinowski.gymtracker.data.repo.bucketSessions
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.domain.BODY_PARTS
import com.konradmalinowski.gymtracker.domain.DEFAULT_MUSCLE_TARGET
import com.konradmalinowski.gymtracker.domain.LengthUnit
import com.konradmalinowski.gymtracker.domain.MUSCLES
import com.konradmalinowski.gymtracker.domain.Metric
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.POSES
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.bodyPartLabel
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.groupedNumber
import com.konradmalinowski.gymtracker.domain.heatLevels
import com.konradmalinowski.gymtracker.domain.percentChange
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.setDelta
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.signedPercent
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.BarChart
import com.konradmalinowski.gymtracker.ui.components.ChartBar
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.ExerciseThumb
import com.konradmalinowski.gymtracker.ui.components.Figure
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Legend
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Panel
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.ShareRow
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.StepperEntry
import com.konradmalinowski.gymtracker.ui.components.Tally
import com.konradmalinowski.gymtracker.ui.components.YearHeatmap
import com.konradmalinowski.gymtracker.ui.components.formatRecord
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.components.type
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

private val TABS get() = listOf(tr("Overview", "Przegląd"), tr("Records", "Rekordy"), tr("Body", "Ciało"))

@Composable
fun ProgressScreen(vm: ProgressViewModel, openExercise: (String) -> Unit, openMetric: (String) -> Unit, openPhotos: () -> Unit, openGoals: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val holder = rememberSaveableStateHolder()
    LifecycleResumeEffect(Unit) {
        vm.refreshDate()
        onPauseOrDispose {}
    }
    Page(tr("Progress", "Postępy")) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding())) {
            Segments(TABS.indices.toList(), tab, { TABS[it] }, Modifier.padding(horizontal = GUTTER, vertical = 8.dp)) { tab = it }
            val inner = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)
            holder.SaveableStateProvider(tab) {
                when (tab) {
                    0 -> OverviewTab(vm, inner, openExercise)
                    1 -> RecordsTab(vm, inner, openExercise)
                    else -> BodyTab(vm, inner, openMetric, openPhotos, openGoals)
                }
            }
        }
    }
}

private enum class Measure(private val en: String, private val pl: String) { VOLUME("Volume", "Objętość"), WORKOUTS("Workouts", "Treningi"), DURATION("Duration", "Czas trwania");

    val label get() = tr(en, pl)
}

private const val SHOWN = 5
private val BODY_ORDER = MUSCLES.sortedBy { BODY_PARTS.keys.indexOf(it.bodyPart) }

@Composable
private fun OverviewTab(vm: ProgressViewModel, padding: PaddingValues, openExercise: (String) -> Unit) {
    val state by vm.training.collectAsStateWithLifecycle()
    val ui = state ?: return Loading()
    val unit = LocalSettings.current.weightUnit
    var measure by rememberSaveable { mutableStateOf(Measure.VOLUME) }
    var editingTargets by rememberSaveable { mutableStateOf(false) }
    val targets = LocalSettings.current.muscleTargets
    LazyColumn(contentPadding = padding) {
        item(key = "range") { Chips(StatsRange.entries, { it == ui.range }, { it.label }, Modifier.padding(horizontal = GUTTER)) { vm.range.value = it } }
        if (ui.sessions.isEmpty()) {
            item(key = "empty") { Empty(tr("No workouts in this period", "Brak treningów w tym okresie"), tr("Finish a workout and your progress, volume and muscle split show up here.", "Zakończ trening, a zobaczysz tu postępy, objętość i podział na partie.")) }
        } else {
            item(key = "figures") { PeriodFigures(ui, unit) }
            item(key = "improved-title") { Section(tr("What improved", "Co się poprawiło")) }
            if (ui.improved.isEmpty()) item(key = "improved-none") { Hint(tr("No best set beaten in this period yet.", "W tym okresie żaden najlepszy wynik nie został jeszcze pobity.")) }
            itemsIndexed(ui.improved.take(SHOWN), key = { _, it -> "improved-${it.exerciseId}" }) { index, row ->
                if (index > 0) Rule(GUTTER)
                Entry(
                    row.name, supporting = tr("was ${describeSet(row.before, row.tracking, unit)}", "było ${describeSet(row.before, row.tracking, unit)}"), onClick = { openExercise(row.exerciseId) },
                    trailing = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(describeSet(row.now, row.tracking, unit), style = Numerals.medium)
                            setDelta(row.now, row.before, row.tracking, unit)?.let { Text(it, style = Numerals.small, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    },
                )
            }
        }
        item(key = "muscles-title") {
            Section(tr("Sets per muscle this week", "Serie na mięsień w tym tygodniu")) { TextButton({ editingTargets = true }) { Text(tr("Targets", "Cele")) } }
        }
        val muscles = BODY_ORDER.map { Triple(it, ui.muscles[it.slug] ?: 0.0, targets[it.slug] ?: DEFAULT_MUSCLE_TARGET) }.filter { it.third > 0 }
        items(muscles.filter { it.second > 0 }, key = { "muscle-${it.first.slug}" }) { (muscle, sets, target) -> MuscleRow(muscle.label, sets, target) }
        item(key = "muscles-rest") {
            val rest = muscles.filter { it.second == 0.0 }
            if (rest.isNotEmpty()) Hint(tr("Not trained yet: ${rest.joinToString(", ") { it.first.label.lowercase() }}.", "Jeszcze bez serii: ${rest.joinToString(", ") { it.first.label.lowercase() }}."))
        }
        if (ui.stalled.isNotEmpty()) {
            item(key = "stalled-title") { Section(tr("Standing still", "Bez postępu")) }
            itemsIndexed(ui.stalled.take(SHOWN), key = { _, it -> "stalled-${it.exerciseId}" }) { index, row ->
                if (index > 0) Rule(GUTTER)
                Entry(row.name, supporting = tr("${count(row.sessions, Noun.WORKOUT)} without beating ${row.since.short()}", "Najlepszy wynik: ${row.since.short()}, potem ${count(row.sessions, Noun.WORKOUT)} bez poprawy"), onClick = { openExercise(row.exerciseId) })
            }
        }
        if (ui.sessions.isNotEmpty()) item(key = "chart") {
            Section(tr("Over time", "W czasie"))
            Segments(Measure.entries, measure, { it.label }, Modifier.padding(horizontal = GUTTER, vertical = 8.dp)) { measure = it }
            PeriodChart(ui, measure, unit)
        }
        if (ui.parts.isNotEmpty()) {
            item(key = "parts-title") { Section(tr("Sets by body part", "Serie na partie ciała")) }
            val total = ui.parts.sumOf { it.sets }.coerceAtLeast(1)
            items(ui.parts.sortedByDescending { it.sets }, key = { "part-${it.bodyPart}" }) {
                ShareRow(it.bodyPart?.let(::bodyPartLabel) ?: tr("Other", "Inna"), "${count(it.sets, Noun.SET)}, ${it.sets * 100 / total}%", it.sets / total.toFloat())
            }
        }
        item(key = "year") {
            val levels = remember(ui.year) {
                // A bodyweight day has no volume but still counts as trained.
                heatLevels(ui.year.groupBy { LocalDate.parse(it.date) }.mapValues { (_, rows) -> rows.sumOf { it.volumeKg ?: 0.0 }.coerceAtLeast(1.0) })
            }
            val series = MaterialTheme.gym.series
            Section(tr("The past year", "Ostatni rok"))
            Hint(if (ui.streak > 0) tr("${count(levels.size, Noun.TRAINING_DAY)}, ${ui.streak} in a row right now", "${count(levels.size, Noun.TRAINING_DAY)}, z rzędu: ${ui.streak}") else count(levels.size, Noun.TRAINING_DAY))
            YearHeatmap(ui.today, tr("${count(levels.size, Noun.TRAINING_DAY)} in the past year", "Ostatni rok: ${count(levels.size, Noun.TRAINING_DAY)}")) { day -> levels[day]?.let { series[it - 1] } }
            Legend(listOf(series[0] to tr("Less volume", "Mniejsza objętość"), series[3] to tr("More volume", "Większa objętość")))
        }
    }
    if (editingTargets) {
        Sheet(tr("Weekly sets per muscle", "Serie w tygodniu na mięsień"), { editingTargets = false }) {
            Hint(tr("A helping muscle counts as half a set. Zero hides the muscle.", "Mięsień pomocniczy liczy się jako pół serii. Zero ukrywa mięsień."))
            MUSCLES.forEach { muscle ->
                val target = targets[muscle.slug] ?: DEFAULT_MUSCLE_TARGET
                StepperEntry(muscle.label, "$target") { vm.setMuscleTarget(muscle.slug, (target + it).coerceIn(0, 40)) }
            }
        }
    }
}

@Composable
private fun PeriodFigures(ui: TrainingUi, unit: WeightUnit) = Column {
    fun change(value: (List<SessionTotal>) -> Double) = ui.before?.let { percentChange(value(ui.sessions), value(it)) }?.let(::signedPercent)
    val volume = { rows: List<SessionTotal> -> rows.sumOf { it.volumeKg ?: 0.0 } }
    val sets = { rows: List<SessionTotal> -> rows.sumOf { it.sets ?: 0 } }
    FlowRow(Modifier.padding(start = GUTTER, end = GUTTER, top = 16.dp), Arrangement.spacedBy(32.dp), Arrangement.spacedBy(12.dp)) {
        Figure("${ui.sessions.size}", if (ui.sessions.size == 1) tr("workout", "trening") else tr("workouts", "treningi"), context = change { it.size.toDouble() })
        Figure(groupedNumber(unit.fromKg(volume(ui.sessions)).toLong()), tr("${unit.label} lifted", "${unit.label} podniesione"), context = change(volume))
        Figure(groupedNumber(sets(ui.sessions).toLong()), tr("sets", "serie"), context = change { sets(it).toDouble() })
    }
    when {
        ui.before != null -> Hint(tr("Compared with the ${ui.range.days} days before.", "W porównaniu z poprzednimi ${ui.range.days} dniami."))
        ui.range.days != null -> Hint(tr("A comparison appears once the log also covers the ${ui.range.days} days before.", "Porównanie pojawi się, gdy dziennik obejmie też poprzednie ${ui.range.days} dni."))
    }
}

@Composable
private fun MuscleRow(label: String, sets: Double, target: Int) = Row(
    Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 8.dp).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Tally(sets.toInt(), target, Modifier.widthIn(max = 128.dp), description = "")
    Text("${trimNumber(sets, 1)} / $target", Modifier.widthIn(min = 56.dp), style = Numerals.body, textAlign = TextAlign.End)
}

@Composable
private fun PeriodChart(ui: TrainingUi, measure: Measure, unit: WeightUnit) {
    val bars = remember(ui.sessions, ui.range, ui.today, measure, unit) {
        bucketSessions(ui.sessions, ui.range, ui.today).map {
            ChartBar(it.label, when (measure) {
                Measure.VOLUME -> unit.fromKg(it.volumeKg)
                Measure.WORKOUTS -> it.sessions.size.toDouble()
                Measure.DURATION -> it.averageMinutes
            })
        }
    }
    // The running week is not over, so it would pull the average down.
    val average = remember(bars) { bars.dropLast(1).map { it.value }.filter { measure != Measure.DURATION || it > 0 }.takeIf { it.size > 1 }?.average() }
    BarChart(
        bars, {
            when (measure) {
                Measure.VOLUME -> "${groupedNumber(it.toLong())} ${unit.label}"
                Measure.WORKOUTS -> count(it.toInt(), Noun.WORKOUT)
                Measure.DURATION -> "${it.roundToInt()} min"
            }
        }, tr("${measure.label} over time", "${measure.label} w czasie"),
        whole = measure != Measure.VOLUME, average = average, axis = { if (measure == Measure.VOLUME) groupedNumber(it.toLong()) else trimNumber(it, if (measure == Measure.WORKOUTS) 1 else 0) },
    )
}

private const val PER_EXERCISE = 3

@Composable
private fun RecordsTab(vm: ProgressViewModel, padding: PaddingValues, openExercise: (String) -> Unit) {
    val rows = vm.records.collectAsStateWithLifecycle().value ?: return Loading()
    var type by rememberSaveable { mutableStateOf<RecordType?>(null) }
    if (rows.isEmpty()) return Empty(tr("No records yet", "Nie masz jeszcze rekordów"), tr("The first time you log an exercise sets the mark. Beat it and it appears here.", "Pierwszy zapis ćwiczenia ustala punkt odniesienia. Pobij go, a pojawi się tutaj."))
    val present = remember(rows) { rows.mapTo(sortedSetOf()) { it.record.type }.toList() }
    val groups = remember(rows, type) { rows.filter { type == null || it.record.type == type }.groupBy { it.record.exerciseId }.values.toList() }
    val latest = remember(rows) { rows.firstOrNull { it.record.previousValue != null } }
    LazyColumn(contentPadding = padding) {
        if (latest != null) item(key = "latest") { LatestRecord(latest) { openExercise(latest.record.exerciseId) } }
        item(key = "types") { Chips(present, { type == it }, { it.label }, Modifier.padding(horizontal = GUTTER, vertical = 8.dp)) { type = if (type == it) null else it } }
        groups.forEachIndexed { index, records ->
            val first = records.first()
            item(key = first.record.exerciseId, contentType = "exercise") {
                if (index > 0) Rule()
                ExerciseRecords(first, records) { openExercise(first.record.exerciseId) }
            }
        }
    }
}

@Composable
private fun LatestRecord(row: RecordRow, onClick: () -> Unit) {
    val unit = LocalSettings.current.weightUnit
    val record = row.record
    Panel(Modifier.padding(vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = GUTTER, vertical = 4.dp)) {
            Text(tr("Latest record, ${record.achievedAt.toLocalDate().relative().lowercase()}", "Ostatni rekord, ${record.achievedAt.toLocalDate().relative().lowercase()}"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatRecord(record.type, record.value, unit), Modifier.padding(top = 4.dp), style = Numerals.large, color = MaterialTheme.gym.record)
            Text(row.exerciseName, style = MaterialTheme.typography.titleMedium)
            Text("${record.title()}, ${tr("was", "było")} ${formatRecord(record.type, record.previousValue ?: 0.0, unit)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ExerciseRecords(head: RecordRow, records: List<RecordRow>, onClick: () -> Unit) {
    val unit = LocalSettings.current.weightUnit
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = GUTTER, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
        ExerciseThumb(head.images, head.exerciseName)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(head.exerciseName, style = MaterialTheme.typography.titleSmall)
            records.take(PER_EXERCISE).forEach { (record) ->
                Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(record.title(), style = MaterialTheme.typography.bodyMedium)
                        val was = record.previousValue?.let { tr("was ${formatRecord(record.type, it, unit)}", "było ${formatRecord(record.type, it, unit)}") }
                        Text(listOfNotNull(record.achievedAt.toLocalDate().relative(), was).joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(formatRecord(record.type, record.value, unit), style = Numerals.medium, color = MaterialTheme.gym.record)
                }
            }
            if (records.size > PER_EXERCISE) Text(tr("${records.size - PER_EXERCISE} more", "Jeszcze ${records.size - PER_EXERCISE}"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BodyTab(vm: ProgressViewModel, padding: PaddingValues, openMetric: (String) -> Unit, openPhotos: () -> Unit, openGoals: () -> Unit) {
    val rows = vm.metrics.collectAsStateWithLifecycle().value ?: return Loading()
    val photos = vm.photos.collectAsStateWithLifecycle().value ?: return Loading()
    val settings = LocalSettings.current
    val latest = remember(rows) { rows.groupBy { it.metric } }
    LazyColumn(contentPadding = padding) {
        item(key = "photos") {
            Section(tr("Progress photos", "Zdjęcia postępów"), divided = false) { TextButton(openPhotos) { Text(if (photos.isEmpty()) tr("Add photos", "Dodaj zdjęcia") else tr("All ${photos.size}", "Wszystkie (${photos.size})")) } }
            if (photos.isEmpty()) Hint(tr("Kept in the app only, they do not show up in your gallery.", "Są tylko w aplikacji, nie pojawiają się w galerii."))
            else LazyRow(contentPadding = PaddingValues(horizontal = GUTTER), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(photos.take(8), key = { it.id }) { photo ->
                    AsyncImage(
                        vm.photoFile(photo.thumbName), tr("${POSES[photo.pose] ?: "Photo"}, ${LocalDate.parse(photo.localDate).short()}", "${POSES[photo.pose] ?: "Zdjęcie"}, ${LocalDate.parse(photo.localDate).short()}"),
                        Modifier.size(104.dp).clip(MaterialTheme.shapes.small).clickable(onClick = openPhotos), contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        Metric.entries.groupBy { it.group }.forEach { (group, metrics) ->
            item(key = "group-$group") { Section(group.label) }
            itemsIndexed(metrics, key = { _, it -> it.key }) { index, metric ->
                if (index > 0) Rule(GUTTER)
                val entries = latest[metric.key].orEmpty()
                val last = entries.firstOrNull()
                Entry(
                    metric.label, supporting = last?.let { LocalDate.parse(it.localDate).relative() }, onClick = { openMetric(metric.key) },
                    trailing = {
                        if (last != null) Column(horizontalAlignment = Alignment.End) {
                            Text(metric.format(last.value, settings.weightUnit, settings.lengthUnit), style = Numerals.medium)
                            entries.getOrNull(1)?.let {
                                Text(metric.change(last.value - it.value, settings.weightUnit, settings.lengthUnit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else Text(tr("Add", "Dodaj"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    },
                )
            }
        }
        item(key = "goals") {
            Section(tr("Habits", "Nawyki"))
            Entry(tr("Daily goals", "Cele dzienne"), supporting = tr("Water, sleep, steps and anything else you track every day", "Woda, sen, kroki i wszystko, co zapisujesz codziennie"), onClick = openGoals)
        }
    }
}

fun Metric.change(stored: Double, weight: WeightUnit, length: LengthUnit): String {
    val text = trimNumber(toDisplay(stored, weight, length), 1)
    return if (text == "0") tr("no change", "bez zmian") else "${if (stored > 0) "+" else ""}$text ${unit(weight, length)}"
}
