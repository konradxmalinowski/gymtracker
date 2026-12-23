package com.konradmalinowski.gymtracker.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.repo.isDone
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.WEEKDAY_SHORT
import com.konradmalinowski.gymtracker.domain.clockTime
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.formatDuration
import com.konradmalinowski.gymtracker.domain.isDeload
import com.konradmalinowski.gymtracker.domain.long
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Figure
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Panel
import com.konradmalinowski.gymtracker.ui.components.RecordEntry
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.SessionEntry
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.Tally
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.goals.GoalRow
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import java.time.LocalDate

@Composable
fun TodayScreen(
    vm: TodayViewModel,
    openWorkout: (String) -> Unit,
    openSession: (String) -> Unit,
    openTraining: () -> Unit,
    openPlanDay: (String) -> Unit,
    openGoals: () -> Unit,
    openExercise: (String) -> Unit,
    openUpdates: () -> Unit,
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refreshDate()
        onPauseOrDispose {}
    }
    val ui = state
    Page(tr("Today", "Dzisiaj"), subtitle = (ui?.today ?: LocalDate.now()).long()) { padding ->
        if (ui == null) return@Page Loading()
        val deloadUntil = LocalSettings.current.deloadUntil
        LazyColumn(contentPadding = padding.plusBottom()) {
            item(key = "start") { StartBlock(ui, vm, openWorkout, openTraining, openPlanDay) }
            deloadUntil?.takeIf { isDeload(it, ui.today) }?.let { until ->
                item(key = "deload") { Hint(tr("Deload week until ${until.short()}: fewer sets and lighter weights", "Tydzień deload do ${until.short()}: mniej serii i lżejsze ciężary")) }
            }
            update.release?.let { release ->
                item(key = "update") { Entry(tr("Version ${release.version} is ready", "Jest wersja ${release.version}"), supporting = tr("Tap to update the app", "Dotknij, by zaktualizować aplikację"), onClick = openUpdates) }
            }
            item(key = "week") { WeekBlock(ui.week) }
            ui.last?.let { last ->
                item(key = "last") {
                    Section(tr("Last workout", "Ostatni trening"))
                    SessionEntry(last, ui.today) { openSession(last.session.id) }
                }
            }
            ui.record?.let { row ->
                item(key = "record") {
                    Section(tr("Latest record", "Najnowszy rekord"))
                    RecordEntry(row.exerciseName, "${row.record.title()}, ${row.record.achievedAt.toLocalDate().relative(ui.today).lowercase()}", row.record) { openExercise(row.record.exerciseId) }
                }
            }
            item(key = "goals") {
                val done = ui.goals.count { (goal, progress) -> goal.isDone(progress) }
                Section(if (ui.goals.isEmpty()) tr("Daily goals", "Cele dzienne") else tr("Daily goals, $done of ${ui.goals.size} done", "Cele dzienne, zrobione $done z ${ui.goals.size}")) { TextButton(openGoals) { Text(tr("All goals", "Wszystkie cele")) } }
                if (ui.goals.isEmpty()) Hint(tr("Water, sleep, steps or another habit to tick off next to your training.", "Woda, sen, kroki albo inny nawyk do odhaczenia obok treningu."))
            }
            items(ui.goals, key = { it.first.id }) { (goal, progress) -> GoalRow(goal, progress, { vm.setGoal(goal.id, it) }) }
        }
    }
}

@Composable
private fun StartBlock(ui: TodayUi, vm: TodayViewModel, openWorkout: (String) -> Unit, openTraining: () -> Unit, openPlanDay: (String) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val upcoming = ui.next.upcoming
    val next = upcoming?.day
    Panel(Modifier.padding(vertical = 8.dp)) {
        when {
            ui.active != null -> {
                BlockTitle(ui.active.title, tr("In progress since ${ui.active.startedAt.clockTime()}", "W trakcie od ${ui.active.startedAt.clockTime()}"))
                PlannedSets(ui.next.exercises)
                MainButton(tr("Resume workout", "Wróć do treningu")) { openWorkout(ui.active.id) }
            }
            next != null -> {
                val day = upcoming.date?.relative(ui.today)
                BlockTitle(next.name, if (day != null) "$day, ${ui.plan?.name}" else tr("Next in ${ui.plan?.name}", "Następny w planie ${ui.plan?.name}"))
                if (next.exerciseCount > 0) {
                    PlannedSets(ui.next.exercises)
                    val length = ui.next.previous?.durationSeconds?.takeIf { it > 0 }?.let { tr("last time ${formatDuration(it)}", "ostatnio ${formatDuration(it)}") }
                    Text(listOfNotNull(count(ui.next.exercises.sumOf { it.total }, Noun.SET), length).joinToString(", "), Modifier.padding(horizontal = GUTTER), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MainButton(tr("Start workout", "Zacznij trening")) { vm.startDay(next.id, openWorkout) }
                } else {
                    Text(tr("This day has no exercises yet.", "Ten dzień nie ma jeszcze ćwiczeń."), Modifier.padding(horizontal = GUTTER), style = MaterialTheme.typography.bodyLarge)
                    MainButton(tr("Add exercises", "Dodaj ćwiczenia")) { openPlanDay(next.id) }
                }
                FlowRow(Modifier.padding(horizontal = 4.dp)) {
                    if (ui.days.size > 1) TextButton({ choosing = true }) { Text(tr("Another day", "Inny dzień")) }
                    TextButton({ vm.startEmpty(openWorkout) }) { Text(tr("Empty workout", "Pusty trening")) }
                }
            }
            else -> {
                BlockTitle(
                    tr("Ready to train?", "Czas na trening?"),
                    if (ui.plan == null) tr("Start with an empty workout, or set an active plan to see the next day here.", "Zacznij pusty trening albo ustaw aktywny plan, a zobaczysz tu następny dzień.") else tr("${ui.plan.name} has no days yet.", "${ui.plan.name} nie ma jeszcze dni."),
                )
                MainButton(tr("Start empty workout", "Zacznij pusty trening")) { vm.startEmpty(openWorkout) }
                TextButton(openTraining, Modifier.padding(horizontal = 4.dp)) { Text(if (ui.plan == null) tr("Choose a plan", "Wybierz plan") else tr("Add days", "Dodaj dni")) }
            }
        }
    }
    if (choosing) {
        Sheet(tr("Choose a day", "Wybierz dzień"), { choosing = false }) {
            ui.days.forEach { day ->
                Entry(day.name, supporting = day.exerciseNames ?: tr("No exercises", "Brak ćwiczeń"), onClick = {
                    choosing = false
                    if (day.exerciseCount > 0) vm.startDay(day.id, openWorkout) else openPlanDay(day.id)
                })
            }
        }
    }
}

@Composable
private fun BlockTitle(title: String, context: String) = Column(Modifier.padding(horizontal = GUTTER, vertical = 4.dp)) {
    Text(context, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
}

private const val LISTED = 8

@Composable
private fun PlannedSets(exercises: List<PlannedExercise>) = Column(Modifier.padding(horizontal = GUTTER, vertical = 8.dp)) {
    val shown = if (exercises.size > LISTED) exercises.take(LISTED - 1) else exercises
    shown.forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(row.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Tally(row.done, row.total, description = if (row.done > 0) tr("${row.done} of ${row.total} sets done", "Zrobione serie: ${row.done} z ${row.total}") else count(row.total, Noun.SET))
        }
    }
    if (shown.size < exercises.size) Text(tr("and ${exercises.size - shown.size} more", "i jeszcze ${exercises.size - shown.size}"), Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun MainButton(text: String, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(horizontal = GUTTER).padding(top = 12.dp, bottom = 4.dp).heightIn(min = 56.dp), shape = MaterialTheme.shapes.small) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }

@Composable
private fun WeekBlock(week: Week) {
    val unit = LocalSettings.current.weightUnit
    val monday = week.today.monday()
    Section(tr("This week", "Ten tydzień"))
    Row(Modifier.padding(horizontal = GUTTER).semantics(mergeDescendants = true) { contentDescription = tr("${count(week.trained.size, Noun.TRAINING_DAY)} this week", "W tym tygodniu: ${count(week.trained.size, Noun.TRAINING_DAY)}") }) {
        for (offset in 0L..6L) Day(monday.plusDays(offset), week, Modifier.weight(1f).clearAndSetSemantics {})
    }
    FlowRow(Modifier.padding(horizontal = GUTTER).padding(top = 12.dp), Arrangement.spacedBy(28.dp), Arrangement.spacedBy(12.dp)) {
        fun before(value: String) = tr("last week $value", "poprzednio $value")
        Figure("${week.now.workouts}", Noun.WORKOUT.of(week.now.workouts), context = before("${week.before.workouts}"))
        Figure("${week.now.sets}", Noun.SET.of(week.now.sets), context = before("${week.before.sets}"))
        Figure(unit.volume(week.now.volumeKg), tr("lifted", "objętość"), context = before(unit.volume(week.before.volumeKg)))
    }
}

@Composable
private fun Day(day: LocalDate, week: Week, modifier: Modifier) {
    val did = day in week.trained
    val isToday = day == week.today
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Text(WEEKDAY_SHORT[day.dayOfWeek.value - 1], style = MaterialTheme.typography.bodySmall, color = if (isToday) MaterialTheme.colorScheme.onSurface else quiet)
        Box(
            Modifier.size(28.dp).then(
                when {
                    did -> Modifier.background(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.shapes.extraSmall)
                    isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
                    else -> Modifier
                },
            ),
            Alignment.Center,
        ) {
            if (did) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
            else Text("${day.dayOfMonth}", style = Numerals.small, color = if (day > week.today) quiet else MaterialTheme.colorScheme.onSurface)
        }
    }
}
