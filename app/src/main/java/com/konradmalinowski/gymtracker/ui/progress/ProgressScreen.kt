package com.konradmalinowski.gymtracker.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.konradmalinowski.gymtracker.data.repo.StatsRange
import com.konradmalinowski.gymtracker.data.repo.bucketSessions
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.domain.LengthUnit
import com.konradmalinowski.gymtracker.domain.Metric
import com.konradmalinowski.gymtracker.domain.POSES
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.bodyPartLabel
import com.konradmalinowski.gymtracker.domain.groupedNumber
import com.konradmalinowski.gymtracker.domain.heatLevels
import com.konradmalinowski.gymtracker.domain.long
import com.konradmalinowski.gymtracker.domain.monthYear
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.BarChart
import com.konradmalinowski.gymtracker.ui.components.ChartBar
import com.konradmalinowski.gymtracker.ui.components.DateBar
import com.konradmalinowski.gymtracker.ui.components.DateDialog
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Figure
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Legend
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MonthGrid
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.RecordEntry
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.SessionEntry
import com.konradmalinowski.gymtracker.ui.components.ShareRow
import com.konradmalinowski.gymtracker.ui.components.YearHeatmap
import com.konradmalinowski.gymtracker.ui.components.count
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.components.type
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

private val TABS = listOf("Training", "History", "Records", "Body")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(vm: ProgressViewModel, openSession: (String) -> Unit, openExercise: (String) -> Unit, openMetric: (String) -> Unit, openPhotos: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var logging by rememberSaveable { mutableStateOf(false) }
    val holder = rememberSaveableStateHolder()
    LifecycleResumeEffect(Unit) {
        vm.refreshDate()
        onPauseOrDispose {}
    }
    Page("Progress", actions = { if (tab == 1) IconButton({ logging = true }) { Icon(Icons.Outlined.Add, "Log a past workout") } }) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding())) {
            val tabs = @Composable {
                TABS.forEachIndexed { i, name -> Tab(tab == i, { tab = i }, text = { Text(name, maxLines = 1) }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (LocalDensity.current.fontScale > 1.2f) PrimaryScrollableTabRow(tab, edgePadding = 0.dp, tabs = tabs) else PrimaryTabRow(tab, tabs = tabs)
            val inner = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)
            holder.SaveableStateProvider(tab) {
                when (tab) {
                    0 -> TrainingTab(vm, inner)
                    1 -> HistoryTab(vm, inner, openSession)
                    2 -> RecordsTab(vm, inner, openExercise)
                    else -> BodyTab(vm, inner, openMetric, openPhotos)
                }
            }
        }
    }
    if (logging) DateDialog(LocalDate.now().minusDays(1), { logging = false }) { vm.logPast(it, openSession) }
}

private enum class Measure(val label: String) { VOLUME("Volume"), WORKOUTS("Workouts"), DURATION("Duration") }

@Composable
private fun TrainingTab(vm: ProgressViewModel, padding: PaddingValues) {
    val state by vm.training.collectAsStateWithLifecycle()
    val ui = state ?: return Loading()
    val unit = LocalSettings.current.weightUnit
    var measure by rememberSaveable { mutableStateOf(Measure.VOLUME) }
    LazyColumn(contentPadding = padding) {
        item(key = "range") { Segments(StatsRange.entries, ui.range, { it.label }, Modifier.padding(horizontal = GUTTER, vertical = 12.dp)) { vm.range.value = it } }
        if (ui.sessions.isEmpty()) {
            item(key = "empty") { Empty("No workouts in this period", "Finish a workout and your volume, muscle split and streak show up here.") }
        } else {
            item(key = "figures") {
                FlowRow(Modifier.padding(horizontal = GUTTER, vertical = 8.dp), Arrangement.spacedBy(32.dp), Arrangement.spacedBy(12.dp)) {
                    Figure("${ui.sessions.size}", if (ui.sessions.size == 1) "workout" else "workouts")
                    Figure(groupedNumber(unit.fromKg(ui.sessions.sumOf { it.volumeKg ?: 0.0 }).toLong()), "${unit.label} lifted")
                    Figure(groupedNumber(ui.sessions.sumOf { it.sets ?: 0 }.toLong()), "sets")
                }
            }
            item(key = "chart") {
                val bars = remember(ui.sessions, ui.range, ui.today, measure) {
                    bucketSessions(ui.sessions, ui.range, ui.today).map {
                        ChartBar(it.label, when (measure) {
                            Measure.VOLUME -> it.volumeKg
                            Measure.WORKOUTS -> it.sessions.size.toDouble()
                            Measure.DURATION -> it.averageMinutes
                        })
                    }
                }
                Section(if (measure == Measure.DURATION) "Average workout length" else "Over time")
                BarChart(bars, {
                    when (measure) {
                        Measure.VOLUME -> unit.volume(it)
                        Measure.WORKOUTS -> count(it.toInt(), "workout")
                        Measure.DURATION -> "${it.roundToInt()} min"
                    }
                }, "${measure.label} over time")
                Segments(Measure.entries, measure, { it.label }, Modifier.padding(horizontal = GUTTER, vertical = 12.dp)) { measure = it }
            }
        }
        if (ui.parts.isNotEmpty()) {
            item(key = "parts-title") { Section("Sets by body part") }
            val total = ui.parts.sumOf { it.sets }.coerceAtLeast(1)
            items(ui.parts.sortedByDescending { it.sets }, key = { "part-${it.bodyPart}" }) {
                ShareRow(it.bodyPart?.let(::bodyPartLabel) ?: "Other", "${count(it.sets, "set")}, ${it.sets * 100 / total}%", it.sets / total.toFloat())
            }
        }
        item(key = "year") {
            val levels = remember(ui.year) {
                // A bodyweight day has no volume but still counts as trained.
                heatLevels(ui.year.groupBy { LocalDate.parse(it.date) }.mapValues { (_, rows) -> rows.sumOf { it.volumeKg ?: 0.0 }.coerceAtLeast(1.0) })
            }
            val series = MaterialTheme.gym.series
            Section("The past year")
            Hint(if (ui.streak > 0) "${count(levels.size, "training day")}, ${ui.streak} in a row right now" else count(levels.size, "training day"))
            YearHeatmap(ui.today, "${count(levels.size, "training day")} in the past year") { day -> levels[day]?.let { series[it - 1] } }
            Legend(listOf(series[0] to "Less volume", series[3] to "More volume"))
        }
    }
}

@Composable
private fun HistoryTab(vm: ProgressViewModel, padding: PaddingValues, openSession: (String) -> Unit) {
    val rows = vm.history.collectAsStateWithLifecycle().value ?: return Loading()
    val today = LocalDate.now()
    var month by rememberSaveable { mutableStateOf(today.withDayOfMonth(1)) }
    var day by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val byDate = remember(rows) { rows.groupBy { LocalDate.parse(it.session.localDate) } }
    val trained = MaterialTheme.colorScheme.tertiaryContainer
    LazyColumn(contentPadding = padding) {
        item(key = "calendar") {
            DateBar(month.format(monthYear), { month = month.minusMonths(1); day = null }, { month = month.plusMonths(1); day = null }, month.plusMonths(1) <= today)
            MonthGrid(
                month, today, day,
                { "${it.long()}, ${byDate[it]?.let { rows -> count(rows.size, "workout") } ?: "no workout"}" },
                { if (it in byDate) trained else null },
            ) { day = if (day == it) null else it }
        }
        val chosen = day
        if (chosen != null) {
            item(key = "day") { Section(chosen.long()) { TextButton({ day = null }) { Text("Show all") } } }
            val found = byDate[chosen].orEmpty()
            items(found, key = { it.session.id }) { row -> SessionEntry(row, today) { openSession(row.session.id) } }
            if (found.isEmpty()) {
                item(key = "none") {
                    Empty("No workout on this day", "Forgot to log it? Add it now, records are worked out again in the right order.") {
                        OutlinedButton({ vm.logPast(chosen, openSession) }, shape = MaterialTheme.shapes.small) { Text("Log a workout") }
                    }
                }
            }
        } else if (rows.isEmpty()) {
            item(key = "empty") { Empty("No workouts yet", "Finished workouts are listed here. Tap a day to log one you did earlier.") }
        } else {
            byDate.entries.groupBy { it.key.withDayOfMonth(1) }.forEach { (start, days) ->
                val sessions = days.flatMap { it.value }
                item(key = "month-$start") { Section("${start.format(monthYear)}, ${count(sessions.size, "workout")}") }
                items(sessions, key = { it.session.id }, contentType = { "session" }) { row ->
                    SessionEntry(row, today) { openSession(row.session.id) }
                    Rule(GUTTER)
                }
            }
        }
    }
}

@Composable
private fun RecordsTab(vm: ProgressViewModel, padding: PaddingValues, openExercise: (String) -> Unit) {
    val rows = vm.records.collectAsStateWithLifecycle().value ?: return Loading()
    var type by rememberSaveable { mutableStateOf<RecordType?>(null) }
    if (rows.isEmpty()) return Empty("No records yet", "The first time you log an exercise sets the mark. Beat it and it appears here.")
    val present = remember(rows) { rows.mapTo(sortedSetOf()) { it.record.type }.toList() }
    val shown = remember(rows, type) { rows.filter { type == null || it.record.type == type } }
    LazyColumn(contentPadding = padding) {
        item(key = "types") {
            LazyRow(contentPadding = PaddingValues(horizontal = GUTTER, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(present) { FilterChip(type == it, { type = if (type == it) null else it }, { Text(it.label) }) }
            }
        }
        items(shown, key = { it.record.id }, contentType = { "record" }) { row ->
            RecordEntry(row.exerciseName, "${row.record.title()}, ${row.record.achievedAt.toLocalDate().relative().lowercase()}", row.record) { openExercise(row.record.exerciseId) }
            Rule(GUTTER)
        }
    }
}

@Composable
private fun BodyTab(vm: ProgressViewModel, padding: PaddingValues, openMetric: (String) -> Unit, openPhotos: () -> Unit) {
    val rows = vm.metrics.collectAsStateWithLifecycle().value ?: return Loading()
    val photos = vm.photos.collectAsStateWithLifecycle().value ?: return Loading()
    val settings = LocalSettings.current
    val latest = remember(rows) { rows.groupBy { it.metric } }
    LazyColumn(contentPadding = padding) {
        item(key = "photos") {
            Section("Progress photos") { TextButton(openPhotos) { Text(if (photos.isEmpty()) "Add photos" else "All ${photos.size}") } }
            if (photos.isEmpty()) Hint("Kept in the app only, they do not show up in your gallery.")
            else LazyRow(contentPadding = PaddingValues(horizontal = GUTTER), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(photos.take(8), key = { it.id }) { photo ->
                    AsyncImage(
                        vm.photoFile(photo.thumbName), "${POSES[photo.pose] ?: "Photo"}, ${LocalDate.parse(photo.localDate).short()}",
                        Modifier.size(104.dp).clip(MaterialTheme.shapes.small).clickable(onClick = openPhotos), contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        Metric.entries.groupBy { it.group }.forEach { (group, metrics) ->
            item(key = "group-$group") { Section(group) }
            items(metrics, key = { it.key }) { metric ->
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
                        } else Text("Add", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    },
                )
                Rule(GUTTER)
            }
        }
    }
}

fun Metric.change(stored: Double, weight: WeightUnit, length: LengthUnit): String {
    val text = trimNumber(toDisplay(stored, weight, length), 1)
    return if (text == "0") "no change" else "${if (stored > 0) "+" else ""}$text ${unit(weight, length)}"
}
