package com.konradmalinowski.gymtracker.ui.goals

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
import com.konradmalinowski.gymtracker.data.repo.isDone
import com.konradmalinowski.gymtracker.data.repo.isDueOn
import com.konradmalinowski.gymtracker.domain.WEEKDAY_SHORT
import com.konradmalinowski.gymtracker.domain.long
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.monthYear
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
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
import com.konradmalinowski.gymtracker.ui.components.WeekdayPicker
import com.konradmalinowski.gymtracker.ui.components.count
import com.konradmalinowski.gymtracker.ui.components.decimalKeyboard
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.workout.ReorderSheet
import com.konradmalinowski.gymtracker.ui.workout.name
import java.time.LocalDate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private enum class Span(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month") }

@Composable
fun GoalsScreen(vm: GoalsViewModel, openGoal: (String?) -> Unit, openReminders: () -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val date by vm.date.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    var span by rememberSaveable { mutableStateOf(Span.DAY) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<GoalEntity?>(null) }
    val ui = state

    Page("Goals", actions = {
        IconButton(openReminders) { Icon(Icons.Outlined.NotificationsNone, "Reminders") }
        IconButton({ openGoal(null) }) { Icon(Icons.Outlined.Add, "New goal") }
        if ((ui?.goals?.size ?: 0) > 1) OverflowMenu(listOf(MenuAction("Reorder goals") { reordering = true }))
    }) { padding ->
        if (ui == null) return@Page Loading()
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (ui.goals.isEmpty()) {
                item {
                    Empty("No goals yet", "Track water, sleep, steps or any daily habit next to your training.") {
                        Button({ openGoal(null) }, shape = MaterialTheme.shapes.small) { Text("Add a goal") }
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
                    Span.WEEK -> "${date.monday().short(today)} to ${date.monday().plusDays(6).short(today)}"
                    Span.MONTH -> date.format(monthYear)
                }
                DateBar(label, { vm.date.value = moved(-1) }, { vm.date.value = minOf(moved(1), today) }, date < today) { picking = true }
            }
            when (span) {
                Span.DAY -> {
                    val due = ui.goals.filter { it.isDueOn(date) }
                    val rest = ui.goals - due.toSet()
                    if (due.isEmpty()) item(key = "none") { Hint("No goals planned for this day.") }
                    items(due, key = { it.id }) { goal ->
                        GoalRow(goal, ui.progress(goal, date), { vm.set(goal, it) }) { GoalMenu(goal, vm, openGoal) { deleting = goal } }
                    }
                    if (rest.isNotEmpty()) {
                        item(key = "rest") { Section("Not on this day") }
                        items(rest, key = { it.id }) { goal ->
                            Entry(
                                goal.name, supporting = if (goal.isEnabled) goal.activeWeekdays.weekdaysLabel() else "Paused", onClick = { openGoal(goal.id) },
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
                    MonthGrid(date.withDayOfMonth(1), today, date, { day -> "${day.long()}, ${ui.score(day)?.let { "${(it * 100).toInt()} percent of goals done" } ?: "no goals"}" }, { day ->
                        ui.score(day)?.takeIf { it > 0 }?.let { MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = .25f + it * .75f) }
                    }) {
                        vm.date.value = it
                        span = Span.DAY
                    }
                    Hint("The stronger the colour, the more of that day's goals were done.")
                }
            }
            item(key = "trend") {
                val scores = (0L..29L).map { date.minusDays(29 - it) }.filter { it <= today }.map { it to ui.score(it) }
                val met = scores.mapNotNull { it.second }
                if (met.isNotEmpty()) {
                    Section("Last 30 days")
                    if (met.any { it > 0 }) BarChart(
                        scores.map { (day, score) -> ChartBar(day.short(today), (score ?: 0f) * 100.0) }, { "${it.toInt()}%" },
                        "Goals done per day, ${(met.average() * 100).toInt()} percent on average",
                    )
                    Hint("On average ${(met.average() * 100).toInt()}% of your goals done, ${count(met.count { it == 1f }, "perfect day")}.")
                }
            }
        }
    }
    if (picking) DateDialog(date, { picking = false }) { vm.date.value = it }
    if (reordering && ui != null) ReorderSheet("Reorder goals", ui.goals.map { it.id to it.name }, { reordering = false }) { vm.reorder(it) }
    deleting?.let { goal -> Confirm("Delete ${goal.name}?", "Its history goes with it. Reminders linked to it stay on.", "Delete", { deleting = null }) { vm.delete(goal) } }
}

@Composable
private fun GoalMenu(goal: GoalEntity, vm: GoalsViewModel, openGoal: (String) -> Unit, onDelete: () -> Unit) = OverflowMenu(
    listOf(
        MenuAction("Edit") { openGoal(goal.id) },
        MenuAction(if (goal.isEnabled) "Pause" else "Resume") { vm.setEnabled(goal, !goal.isEnabled) },
        MenuAction("Delete", destructive = true, onClick = onDelete),
    ),
    "Options for ${goal.name}",
)

/** Goals down the side, days across: a filled cell means done. */
@Composable
private fun WeekTable(ui: GoalsUi, monday: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit) = Column(Modifier.padding(horizontal = GUTTER)) {
    val days = (0L..6L).map(monday::plusDays)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        days.forEachIndexed { i, day ->
            Column(
                Modifier.width(36.dp).clickable(day <= today, onClickLabel = "Open ${day.long()}") { onDay(day) }.heightIn(min = 48.dp),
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
            Modifier.heightIn(min = 48.dp).semantics(mergeDescendants = true) { contentDescription = "${goal.name}, done on ${count(done.size, "day")}" },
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
    val goal = initial ?: return Page("Goal", onBack) { Loading() }
    var name by rememberSaveable { mutableStateOf(goal.name) }
    var type by rememberSaveable { mutableStateOf(goal.goalType) }
    var target by rememberSaveable { mutableStateOf(goal.targetValue?.let { trimNumber(it) }.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(goal.unit.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(goal.activeWeekdays) }
    var icon by rememberSaveable { mutableStateOf(goal.icon ?: DEFAULT_GOAL_ICON) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val amount = parseDecimal(target)?.takeIf { it > 0 }
    val valid = name.isNotBlank() && days != 0 && (type == GOAL_BOOLEAN || amount != null)

    Page(if (vm.isNew) "New goal" else "Edit goal", onBack, actions = {
        SaveAction {
            tried = true
            if (valid) vm.save(goal.copy(name = name.trim(), goalType = type, targetValue = if (type == GOAL_BOOLEAN) null else amount, unit = unit.trim().ifEmpty { null }.takeIf { type != GOAL_BOOLEAN }, activeWeekdays = days, icon = icon), onBack)
            else scope.launch { scroll.animateScrollTo(0) }
        }
    }) { padding ->
        Column(Modifier.verticalScroll(scroll).padding(padding.plusBottom()), Arrangement.spacedBy(12.dp)) {
            Field(name, { name = it }, "Name", Modifier.padding(horizontal = GUTTER), placeholder = "Drink water", error = "Give the goal a name".takeIf { tried && name.isBlank() })
            Section("How do you track it?")
            Segments(listOf(GOAL_BOOLEAN, GOAL_COUNTER, GOAL_NUMERIC), type, { mapOf(GOAL_BOOLEAN to "Yes or no", GOAL_COUNTER to "Count", GOAL_NUMERIC to "Amount").getValue(it) }, Modifier.padding(horizontal = GUTTER)) { type = it }
            Hint(
                when (type) {
                    GOAL_BOOLEAN -> "One tick a day."
                    GOAL_COUNTER -> "Tap plus each time, such as 8 glasses of water."
                    else -> "Type in the day's total, such as 10,000 steps."
                },
            )
            if (type != GOAL_BOOLEAN) {
                Row(Modifier.padding(horizontal = GUTTER), Arrangement.spacedBy(12.dp)) {
                    Field(target, { target = it }, "Daily target", Modifier.weight(1f), keyboard = decimalKeyboard, error = "Enter a number above 0".takeIf { tried && amount == null })
                    Field(unit, { unit = it }, "Unit (optional)", Modifier.weight(1f), placeholder = "glasses")
                }
            }
            Section("Days")
            WeekdayPicker(days, Modifier.padding(horizontal = GUTTER)) { days = it }
            if (tried && days == 0) Text("Pick at least one day", Modifier.padding(horizontal = GUTTER), color = MaterialTheme.colorScheme.error)
            Section("Icon")
            IconPicker(icon) { icon = it }
        }
    }
}
