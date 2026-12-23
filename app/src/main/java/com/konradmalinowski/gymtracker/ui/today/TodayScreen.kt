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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.repo.isDone
import com.konradmalinowski.gymtracker.data.repo.upcomingDay
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.WEEKDAY_SHORT
import com.konradmalinowski.gymtracker.domain.clockTime
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.isDeload
import com.konradmalinowski.gymtracker.domain.long
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Avatar
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.RecordEntry
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.SessionEntry
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.goals.GoalRow
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.workout.name
import java.time.LocalDate

@Composable
fun TodayScreen(
    vm: TodayViewModel,
    openWorkout: (String) -> Unit,
    openSession: (String) -> Unit,
    openPlans: () -> Unit,
    openPlanDay: (String) -> Unit,
    openGoals: () -> Unit,
    openExercise: (String) -> Unit,
    openProfile: () -> Unit,
    openSettings: () -> Unit,
    openUpdates: () -> Unit,
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refreshDate()
        onPauseOrDispose {}
    }
    val ui = state
    Page(
        title = tr("Today", "Dzisiaj"),
        subtitle = (ui?.today ?: LocalDate.now()).long(),
        actions = {
            IconButton(openSettings) { Icon(Icons.Outlined.Settings, tr("Settings", "Ustawienia")) }
            IconButton(openProfile) { Avatar(ui?.profile?.avatarFileName?.let(vm.avatar), 32.dp, tr("Profile", "Profil")) }
        },
    ) { padding ->
        if (ui == null) return@Page Loading()
        val deloadUntil = LocalSettings.current.deloadUntil
        LazyColumn(contentPadding = padding.plusBottom()) {
            item(key = "start") { StartBlock(ui, vm, openWorkout, openPlans, openPlanDay) }
            deloadUntil?.takeIf { isDeload(it, ui.today) }?.let { until ->
                item(key = "deload") { Hint(tr("Deload week until ${until.short()}: fewer sets and lighter weights", "Tydzień deload do ${until.short()}: mniej serii i lżejsze ciężary")) }
            }
            update.release?.let { release ->
                item(key = "update") {
                    HorizontalDivider(Modifier.padding(horizontal = GUTTER), color = MaterialTheme.colorScheme.outlineVariant)
                    Entry(tr("Version ${release.version} is ready", "Jest wersja ${release.version}"), supporting = tr("Tap to update the app", "Dotknij, by zaktualizować aplikację"), onClick = openUpdates)
                }
            }
            item(key = "week") { WeekStrip(ui.today, ui.trained) }
            if (ui.goals.isNotEmpty()) {
                item(key = "goals") {
                    val done = ui.goals.count { (goal, progress) -> goal.isDone(progress) }
                    Section(tr("Goals, $done of ${ui.goals.size} done", "Cele, zrobione $done z ${ui.goals.size}")) { TextButton(openGoals) { Text(tr("All goals", "Wszystkie cele")) } }
                }
                items(ui.goals, key = { it.first.id }) { (goal, progress) -> GoalRow(goal, progress, { vm.setGoal(goal.id, it) }) }
            }
            if (ui.last != null || ui.record != null) item(key = "recent") { Section(tr("Recently", "Ostatnio")) }
            ui.last?.let { last -> item(key = "last") { SessionEntry(last, ui.today) { openSession(last.session.id) } } }
            ui.record?.let { row ->
                item(key = "record") {
                    Rule(GUTTER)
                    RecordEntry(row.exerciseName, "${row.record.title()}, ${row.record.achievedAt.toLocalDate().relative(ui.today).lowercase()}", row.record) { openExercise(row.record.exerciseId) }
                }
            }
        }
    }
}

@Composable
private fun StartBlock(ui: TodayUi, vm: TodayViewModel, openWorkout: (String) -> Unit, openPlans: () -> Unit, openPlanDay: (String) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val upcoming = upcomingDay(ui.days, ui.today)
    val next = upcoming?.day
    val label = MaterialTheme.typography.bodyLarge
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 16.dp)) {
        when {
            ui.active != null -> {
                Text(tr("In progress since ${ui.active.startedAt.clockTime()}", "W trakcie od ${ui.active.startedAt.clockTime()}"), style = label, color = quiet)
                Text(ui.active.title, style = MaterialTheme.typography.headlineLarge)
                MainButton(tr("Resume workout", "Wróć do treningu")) { openWorkout(ui.active.id) }
            }
            next != null -> {
                val day = upcoming.date?.let { it.relative(ui.today) }
                Text(if (day != null) "$day, ${ui.plan?.name}" else tr("Next in ${ui.plan?.name}", "Następny w planie ${ui.plan?.name}"), style = label, color = quiet)
                Text(next.name, style = MaterialTheme.typography.headlineLarge)
                Text(
                    next.exerciseNames ?: tr("This day has no exercises yet.", "Ten dzień nie ma jeszcze ćwiczeń."), Modifier.padding(top = 4.dp),
                    style = label, color = quiet, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                if (next.exerciseCount > 0) MainButton(tr("Start workout", "Zacznij trening")) { vm.startDay(next.id, openWorkout) }
                else MainButton(tr("Add exercises", "Dodaj ćwiczenia")) { openPlanDay(next.id) }
                FlowRow {
                    if (ui.days.size > 1) TextButton({ choosing = true }) { Text(tr("Another day", "Inny dzień")) }
                    TextButton({ vm.startEmpty(openWorkout) }) { Text(tr("Empty workout", "Pusty trening")) }
                }
            }
            else -> {
                Text(tr("Ready to train?", "Czas na trening?"), style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (ui.plan == null) tr("Start with an empty workout, or set an active plan to see the next day here.", "Zacznij pusty trening albo ustaw aktywny plan, a zobaczysz tu następny dzień.") else tr("${ui.plan.name} has no days yet.", "${ui.plan.name} nie ma jeszcze dni."),
                    Modifier.padding(top = 4.dp), style = label, color = quiet,
                )
                MainButton(tr("Start empty workout", "Zacznij pusty trening")) { vm.startEmpty(openWorkout) }
                TextButton(openPlans) { Text(tr("Go to plans", "Przejdź do planów")) }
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
private fun MainButton(text: String, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp).heightIn(min = 56.dp), shape = MaterialTheme.shapes.small) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }

@Composable
private fun WeekStrip(today: LocalDate, trained: Set<LocalDate>) {
    val monday = today.monday()
    val count = trained.count { it >= monday }
    Column(Modifier.padding(horizontal = GUTTER).semantics(mergeDescendants = true) { contentDescription = tr("${count(count, Noun.TRAINING_DAY)} this week", "W tym tygodniu: ${count(count, Noun.TRAINING_DAY)}") }) {
        Rule()
        Row(Modifier.padding(vertical = 12.dp).clearAndSetSemantics {}) {
            for (offset in 0L..6L) {
                val day = monday.plusDays(offset)
                val did = day in trained
                val isToday = day == today
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Text(
                        WEEKDAY_SHORT[offset.toInt()], style = MaterialTheme.typography.bodySmall,
                        color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        Modifier.size(36.dp).then(
                            when {
                                did -> Modifier.background(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.shapes.extraSmall)
                                isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
                                else -> Modifier
                            },
                        ),
                        Alignment.Center,
                    ) {
                        if (did) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        else Text("${day.dayOfMonth}", style = Numerals.body, color = if (day > today) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Rule()
    }
}
