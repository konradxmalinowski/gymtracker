package com.konradmalinowski.gymtracker.ui.goals

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.GoalEntity
import com.konradmalinowski.gymtracker.data.repo.GOAL_BOOLEAN
import com.konradmalinowski.gymtracker.data.repo.GOAL_COUNTER
import com.konradmalinowski.gymtracker.data.repo.GOAL_NUMERIC
import com.konradmalinowski.gymtracker.data.repo.ReminderPlan
import com.konradmalinowski.gymtracker.data.repo.isDone
import com.konradmalinowski.gymtracker.data.repo.isDueOn
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.WEEKDAY_SHORT
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.long
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.monthAndYear
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
import com.konradmalinowski.gymtracker.notifications.REMINDER_SCHEDULED
import com.konradmalinowski.gymtracker.notifications.canNotify
import com.konradmalinowski.gymtracker.ui.components.BarChart
import com.konradmalinowski.gymtracker.ui.components.ChartBar
import com.konradmalinowski.gymtracker.ui.components.Confirm
import com.konradmalinowski.gymtracker.ui.components.DateBar
import com.konradmalinowski.gymtracker.ui.components.DateDialog
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.MonthGrid
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.SaveAction
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.SwitchEntry
import com.konradmalinowski.gymtracker.ui.components.WeekdayPicker
import com.konradmalinowski.gymtracker.ui.components.decimalKeyboard
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.workout.ReorderSheet
import com.konradmalinowski.gymtracker.ui.workout.name
import java.time.LocalDate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private enum class Span(private val en: String, private val pl: String) { DAY("Day", "Dzień"), WEEK("Week", "Tydzień"), MONTH("Month", "Miesiąc");

    val label get() = tr(en, pl)
}

@Composable
fun GoalsScreen(vm: GoalsViewModel, onBack: () -> Unit, openGoal: (String?) -> Unit, openReminders: () -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val date by vm.date.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    var span by rememberSaveable { mutableStateOf(Span.DAY) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<GoalEntity?>(null) }
    val ui = state

    Page(tr("Goals", "Cele"), onBack, actions = {
        IconButton(openReminders) { Icon(Icons.Outlined.NotificationsNone, tr("Reminders", "Przypomnienia")) }
        IconButton({ openGoal(null) }) { Icon(Icons.Outlined.Add, tr("New goal", "Nowy cel")) }
        if ((ui?.goals?.size ?: 0) > 1) OverflowMenu(listOf(MenuAction(tr("Reorder goals", "Zmień kolejność celów")) { reordering = true }))
    }) { padding ->
        if (ui == null) return@Page Loading()
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (ui.goals.isEmpty()) {
                item {
                    Empty(tr("No goals yet", "Nie masz jeszcze celów"), tr("Track water, sleep, steps or any daily habit next to your training.", "Śledź wodę, sen, kroki albo inny codzienny nawyk obok treningu.")) {
                        Button({ openGoal(null) }, shape = MaterialTheme.shapes.small) { Text(tr("Add a goal", "Dodaj cel")) }
                    }
                }
                return@LazyColumn
            }
            item(key = "span") { Segments(Span.entries, span, { it.label }, Modifier.padding(horizontal = GUTTER, vertical = 8.dp)) { span = it } }
            item(key = "date") {
                fun moved(by: Long) = when (span) {
                    Span.DAY -> date.plusDays(by)
                    Span.WEEK -> date.plusWeeks(by)
                    Span.MONTH -> date.plusMonths(by)
                }
                val label = when (span) {
                    Span.DAY -> date.relative(today)
                    Span.WEEK -> tr("${date.monday().short(today)} to ${date.monday().plusDays(6).short(today)}", "${date.monday().short(today)} do ${date.monday().plusDays(6).short(today)}")
                    Span.MONTH -> date.monthAndYear()
                }
                DateBar(label, { vm.date.value = moved(-1) }, { vm.date.value = minOf(moved(1), today) }, date < today) { picking = true }
            }
            when (span) {
                Span.DAY -> {
                    val due = ui.goals.filter { it.isDueOn(date) }
                    val rest = ui.goals - due.toSet()
                    if (due.isEmpty()) item(key = "none") { Hint(tr("No goals planned for this day.", "Na ten dzień nie ma celów.")) }
                    items(due, key = { it.id }) { goal ->
                        GoalRow(goal, ui.progress(goal, date), { vm.set(goal, it) }) { GoalMenu(goal, vm, openGoal) { deleting = goal } }
                    }
                    if (rest.isNotEmpty()) {
                        item(key = "rest") { Section(tr("Not on this day", "Nie w tym dniu")) }
                        items(rest, key = { it.id }) { goal ->
                            Entry(
                                goal.name, supporting = if (goal.isEnabled) goal.activeWeekdays.weekdaysLabel() else tr("Paused", "Wstrzymany"), onClick = { openGoal(goal.id) },
                                leading = { Icon(goalIcon(goal.icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                trailing = { GoalMenu(goal, vm, openGoal) { deleting = goal } },
                            )
                        }
                    }
                }
                Span.WEEK -> item(key = "week") {
                    WeekTable(ui, date.monday(), today) {
                        vm.date.value = it
                        span = Span.DAY
                    }
                }
                Span.MONTH -> item(key = "month") {
                    MonthGrid(date.withDayOfMonth(1), today, date, { day -> tr("${day.long()}, ${ui.score(day)?.let { "${(it * 100).toInt()} percent of goals done" } ?: "no goals"}", "${day.long()}, ${ui.score(day)?.let { "${(it * 100).toInt()} procent celów zrobionych" } ?: "brak celów"}") }, { day ->
                        ui.score(day)?.takeIf { it > 0 }?.let { MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = .25f + it * .75f) }
                    }) {
                        vm.date.value = it
                        span = Span.DAY
                    }
                    Hint(tr("The stronger the colour, the more of that day's goals were done.", "Im mocniejszy kolor, tym więcej celów z tego dnia jest zrobionych."))
                }
            }
            item(key = "trend") {
                val scores = (0L..29L).map { date.minusDays(29 - it) }.filter { it <= today }.map { it to ui.score(it) }
                val met = scores.mapNotNull { it.second }
                if (met.isNotEmpty()) {
                    Section(tr("Last 30 days", "Ostatnie 30 dni"))
                    if (met.any { it > 0 }) BarChart(
                        scores.map { (day, score) -> ChartBar(day.short(today), (score ?: 0f) * 100.0) }, { "${it.toInt()}%" },
                        tr("Goals done per day, ${(met.average() * 100).toInt()} percent on average", "Cele zrobione każdego dnia, średnio ${(met.average() * 100).toInt()} procent"),
                    )
                    Hint(tr("On average ${(met.average() * 100).toInt()}% of your goals done, ${count(met.count { it == 1f }, Noun.PERFECT_DAY)}.", "Średnio ${(met.average() * 100).toInt()}% celów zrobionych, ${count(met.count { it == 1f }, Noun.PERFECT_DAY)}."))
                }
            }
        }
    }
    if (picking) DateDialog(date, { picking = false }) { vm.date.value = it }
    if (reordering && ui != null) ReorderSheet(tr("Reorder goals", "Zmień kolejność celów"), ui.goals.map { it.id to it.name }, { reordering = false }) { vm.reorder(it) }
    deleting?.let { goal -> Confirm(tr("Delete ${goal.name}?", "Usunąć ${goal.name}?"), tr("Its history and reminders go with it.", "Razem z celem znikną jego historia i przypomnienia."), tr("Delete", "Usuń"), { deleting = null }) { vm.delete(goal) } }
}

@Composable
private fun GoalMenu(goal: GoalEntity, vm: GoalsViewModel, openGoal: (String) -> Unit, onDelete: () -> Unit) = OverflowMenu(
    listOf(
        MenuAction(tr("Edit", "Edytuj")) { openGoal(goal.id) },
        MenuAction(if (goal.isEnabled) tr("Pause", "Wstrzymaj") else tr("Resume", "Wróć")) { vm.setEnabled(goal, !goal.isEnabled) },
        MenuAction(tr("Delete", "Usuń"), destructive = true, onClick = onDelete),
    ),
    tr("Options for ${goal.name}", "Opcje: ${goal.name}"),
)

/** Goals down the side, days across: a filled cell means done. */
@Composable
private fun WeekTable(ui: GoalsUi, monday: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit) = Column(Modifier.padding(horizontal = GUTTER)) {
    val days = (0L..6L).map(monday::plusDays)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        days.forEachIndexed { i, day ->
            Column(
                Modifier.width(36.dp).clickable(day <= today, onClickLabel = tr("Open ${day.long()}", "Otwórz ${day.long()}")) { onDay(day) }.heightIn(min = 48.dp),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                Text(WEEKDAY_SHORT[i].take(1), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${day.dayOfMonth}", style = Numerals.small, color = if (day == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    ui.goals.filter { goal -> days.any(goal::isDueOn) }.forEach { goal ->
        Rule()
        val done = days.filter { goal.isDueOn(it) && goal.isDone(ui.progress(goal, it)) }
        Row(
            Modifier.heightIn(min = 48.dp).semantics(mergeDescendants = true) { contentDescription = tr("${goal.name}, done on ${count(done.size, Noun.DAY)}", "${goal.name}, zrobione: ${count(done.size, Noun.DAY)}") },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(goal.name, Modifier.weight(1f).padding(end = 8.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            days.forEach { day ->
                Box(Modifier.width(36.dp), Alignment.Center) {
                    when {
                        day in done -> Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.tertiary, MaterialTheme.shapes.extraSmall), Alignment.Center) {
                            Icon(Icons.Filled.Check, null, Modifier.size(16.dp), MaterialTheme.colorScheme.onTertiary)
                        }
                        goal.isDueOn(day) -> Box(Modifier.size(24.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall))
                    }
                }
            }
        }
    }
    Rule()
}

@Composable
fun GoalFormScreen(vm: GoalFormViewModel, onBack: () -> Unit) {
    val initial by vm.initial.collectAsStateWithLifecycle()
    val (goal, reminder) = initial ?: return Page(tr("Goal", "Cel"), onBack) { Loading() }
    var name by rememberSaveable { mutableStateOf(goal.name) }
    var type by rememberSaveable { mutableStateOf(goal.goalType) }
    var target by rememberSaveable { mutableStateOf(goal.targetValue?.let { trimNumber(it) }.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(goal.unit.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(goal.activeWeekdays) }
    var icon by rememberSaveable { mutableStateOf(goal.icon ?: DEFAULT_GOAL_ICON) }
    var remind by rememberSaveable { mutableStateOf(reminder?.isEnabled ?: vm.isNew) }
    var remindType by rememberSaveable { mutableStateOf(reminder?.reminderType ?: REMINDER_SCHEDULED) }
    var time by rememberSaveable { mutableStateOf(reminder?.timeOfDay ?: "18:00") }
    var interval by rememberSaveable { mutableStateOf(reminder?.intervalMinutes ?: 60) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = LocalContext.current
    var tried by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val amount = parseDecimal(target)?.takeIf { it > 0 }
    val valid = name.isNotBlank() && days != 0 && (type == GOAL_BOOLEAN || amount != null)

    Page(if (vm.isNew) tr("New goal", "Nowy cel") else tr("Edit goal", "Edytuj cel"), onBack, actions = {
        SaveAction {
            tried = true
            if (valid) {
                if (remind && Build.VERSION.SDK_INT >= 33 && !context.canNotify()) request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                val scheduled = remindType == REMINDER_SCHEDULED
                val plan = ReminderPlan(remindType, time.takeIf { scheduled }, interval.takeIf { !scheduled }).takeIf { remind }
                vm.save(goal.copy(name = name.trim(), goalType = type, targetValue = if (type == GOAL_BOOLEAN) null else amount, unit = unit.trim().ifEmpty { null }.takeIf { type != GOAL_BOOLEAN }, activeWeekdays = days, icon = icon), plan, onBack)
            } else scope.launch { scroll.animateScrollTo(0) }
        }
    }) { padding ->
        Column(Modifier.verticalScroll(scroll).padding(padding.plusBottom()), Arrangement.spacedBy(12.dp)) {
            Field(name, { name = it }, tr("Name", "Nazwa"), Modifier.padding(horizontal = GUTTER), placeholder = tr("Drink water", "Pić wodę"), error = tr("Give the goal a name", "Nazwij cel").takeIf { tried && name.isBlank() })
            Section(tr("How do you track it?", "Jak go śledzisz?"))
            Segments(listOf(GOAL_BOOLEAN, GOAL_COUNTER, GOAL_NUMERIC), type, { mapOf(GOAL_BOOLEAN to tr("Yes or no", "Tak lub nie"), GOAL_COUNTER to tr("Count", "Licznik"), GOAL_NUMERIC to tr("Amount", "Ilość")).getValue(it) }, Modifier.padding(horizontal = GUTTER)) { type = it }
            Hint(
                when (type) {
                    GOAL_BOOLEAN -> tr("One tick a day.", "Jedno odhaczenie dziennie.")
                    GOAL_COUNTER -> tr("Tap plus each time, such as 8 glasses of water.", "Plus za każdym razem, na przykład 8 szklanek wody.")
                    else -> tr("Type in the day's total, such as 10,000 steps.", "Wpisujesz sumę z dnia, na przykład 10 000 kroków.")
                },
            )
            if (type != GOAL_BOOLEAN) {
                Row(Modifier.padding(horizontal = GUTTER), Arrangement.spacedBy(12.dp)) {
                    Field(target, { target = it }, tr("Daily target", "Cel dzienny"), Modifier.weight(1f), keyboard = decimalKeyboard, error = tr("Enter a number above 0", "Podaj liczbę większą od 0").takeIf { tried && amount == null })
                    Field(unit, { unit = it }, tr("Unit (optional)", "Jednostka (opcjonalnie)"), Modifier.weight(1f), placeholder = tr("glasses", "szklanek"))
                }
            }
            Section(tr("Days", "Dni"))
            WeekdayPicker(days, Modifier.padding(horizontal = GUTTER)) { days = it }
            if (tried && days == 0) Text(tr("Pick at least one day", "Wybierz co najmniej jeden dzień"), Modifier.padding(horizontal = GUTTER), color = MaterialTheme.colorScheme.error)
            Section(tr("Reminder", "Przypomnienie"))
            SwitchEntry(tr("Remind me", "Przypominaj"), remind, tr("On the days above, until the goal is done that day.", "W wybrane wyżej dni, dopóki cel nie jest zrobiony."), onChange = { remind = it })
            if (remind) {
                NotificationNotice()
                ReminderWhen(remindType, { remindType = it }, time, { time = it }, interval) { interval = it }
            }
            Section(tr("Icon", "Ikona"))
            IconPicker(icon) { icon = it }
        }
    }
}
