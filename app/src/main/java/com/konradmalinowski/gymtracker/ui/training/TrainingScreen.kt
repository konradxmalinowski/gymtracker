package com.konradmalinowski.gymtracker.ui.training

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.PlanDayRow
import com.konradmalinowski.gymtracker.data.db.PlanRow
import com.konradmalinowski.gymtracker.data.repo.upcomingDay
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.readyPlans
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
import com.konradmalinowski.gymtracker.ui.components.DateDialog
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Panel
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.plans.PlansViewModel
import com.konradmalinowski.gymtracker.ui.workout.name
import java.time.LocalDate

private enum class Part(private val en: String, private val pl: String) { PLAN("Plan", "Plan"), HISTORY("History", "Historia");

    val label get() = tr(en, pl)
}

/** What to train and what was trained: the plans, and every finished workout. */
@Composable
fun TrainingScreen(plans: PlansViewModel, history: HistoryViewModel, openPlan: (String) -> Unit, openDay: (String) -> Unit, openWorkout: (String) -> Unit, openSession: (String) -> Unit) {
    var part by rememberSaveable { mutableStateOf(Part.PLAN) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val holder = rememberSaveableStateHolder()
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri -> plans.import(uri, openPlan) } }
    Page(tr("Training", "Trening"), actions = {
        if (part == Part.HISTORY) return@Page IconButton({ dialog = "past" }) { Icon(Icons.Outlined.Add, tr("Log a past workout", "Zapisz dawny trening")) }
        IconButton({ dialog = "new" }) { Icon(Icons.Outlined.Add, tr("New plan", "Nowy plan")) }
        OverflowMenu(
            listOf(
                MenuAction(tr("Ready-made plans", "Gotowe plany")) { dialog = "ready" },
                MenuAction(tr("Import a plan from a file", "Wczytaj plan z pliku")) { import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
            ),
        )
    }) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding())) {
            Segments(Part.entries, part, { it.label }, Modifier.padding(horizontal = GUTTER, vertical = 8.dp)) { part = it }
            val inner = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)
            holder.SaveableStateProvider(part) {
                if (part == Part.PLAN) PlanList(plans, inner, { dialog = "new" }, { dialog = "ready" }, openPlan, openDay, openWorkout) else HistoryList(history, inner, openSession)
            }
        }
    }
    when (dialog) {
        "past" -> DateDialog(LocalDate.now().minusDays(1), { dialog = null }) { history.logPast(it, openSession) }
        "new" -> TextDialog(tr("New plan", "Nowy plan"), tr("Name", "Nazwa"), "", { dialog = null }, confirm = tr("Create", "Utwórz"), help = tr("For example Push Pull Legs", "Na przykład Push Pull Legs")) { plans.create(it, openPlan) }
        "ready" -> Sheet(tr("Ready-made plans", "Gotowe plany"), { dialog = null }) {
            readyPlans().forEach { ready ->
                Entry(
                    ready.name, supporting = "${ready.description}\n${ready.days.joinToString(", ") { it.name }}",
                    onClick = {
                        dialog = null
                        plans.addReady(ready, openPlan)
                    },
                    onClickLabel = tr("Add this plan", "Dodaj ten plan"),
                )
                Rule(GUTTER)
            }
            Hint(tr("The plan is added to yours. Every exercise, set and day can be changed.", "Plan trafi do Twoich planów. Każde ćwiczenie, serię i dzień można zmienić."))
        }
    }
}

@Composable
private fun PlanList(
    vm: PlansViewModel,
    padding: PaddingValues,
    onNew: () -> Unit,
    onReady: () -> Unit,
    openPlan: (String) -> Unit,
    openDay: (String) -> Unit,
    openWorkout: (String) -> Unit,
) {
    val state by vm.plans.collectAsStateWithLifecycle()
    val days by vm.activeDays.collectAsStateWithLifecycle()
    val plans = state ?: return Loading()
    val active = plans.firstOrNull { it.isActive }
    val others = plans.filter { !it.isActive }
    LazyColumn(contentPadding = padding) {
        if (plans.isEmpty()) {
            item(key = "empty") {
                Empty(tr("No plans yet", "Nie masz jeszcze planów"), tr("A plan is a set of training days. Today then shows which one comes next.", "Plan to zestaw dni treningowych. Ekran Dzisiaj pokazuje, który dzień jest następny.")) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onReady, shape = MaterialTheme.shapes.small) { Text(tr("Choose a ready-made plan", "Wybierz gotowy plan")) }
                        OutlinedButton(onNew, shape = MaterialTheme.shapes.small) { Text(tr("Create a plan", "Utwórz plan")) }
                    }
                }
            }
        }
        if (active != null) item(key = "active") { ActivePlan(active, days.orEmpty(), vm, openPlan, openDay, openWorkout) }
        if (others.isNotEmpty()) item(key = "others") { Section(if (active == null) tr("Your plans", "Twoje plany") else tr("Other plans", "Pozostałe plany"), divided = active != null) }
        if (active == null && others.isNotEmpty()) item(key = "pick") { Hint(tr("Set one as active and Today will show its next day.", "Ustaw jeden jako aktywny, a ekran Dzisiaj pokaże jego następny dzień.")) }
        itemsIndexed(others, key = { _, plan -> plan.id }) { index, plan ->
            Column(Modifier.animateItem()) {
                if (index > 0) Rule(GUTTER)
                Entry(
                    plan.name, supporting = listOfNotNull("${count(plan.dayCount, Noun.DAY)}, ${count(plan.exerciseCount, Noun.EXERCISE)}", plan.description).joinToString("\n"),
                    onClick = { openPlan(plan.id) }, trailing = { PlanMenu(plan, vm) },
                )
            }
        }
    }
}

@Composable
private fun PlanMenu(plan: PlanRow, vm: PlansViewModel) = OverflowMenu(
    listOf(
        MenuAction(if (plan.isActive) tr("Stop following", "Przestań realizować") else tr("Set as active", "Ustaw jako aktywny")) { vm.setActive(plan.id, !plan.isActive) },
        MenuAction(tr("Duplicate", "Duplikuj")) { vm.duplicate(plan.id) },
        MenuAction(tr("Delete", "Usuń"), destructive = true) { vm.delete(plan) },
    ),
    tr("Options for ${plan.name}", "Opcje: ${plan.name}"),
)

@Composable
private fun ActivePlan(plan: PlanRow, days: List<PlanDayRow>, vm: PlansViewModel, openPlan: (String) -> Unit, openDay: (String) -> Unit, openWorkout: (String) -> Unit) = Panel(Modifier.padding(vertical = 8.dp)) {
    val inWorkout by vm.inWorkout.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("Active plan", "Aktywny plan"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(plan.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        PlanMenu(plan, vm)
    }
    if (days.isEmpty()) Text(tr("No days yet.", "Nie ma jeszcze dni."), Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge)
    val next = upcomingDay(days)?.day?.id
    days.forEachIndexed { index, day ->
        if (index > 0) Rule(GUTTER)
        val status = when {
            day.id == next -> tr("Up next", "Następny")
            day.lastDone != null -> tr("Last done ${day.lastDone.toLocalDate().relative().lowercase()}", "Ostatnio ${day.lastDone.toLocalDate().relative().lowercase()}")
            else -> null
        }
        val schedule = listOfNotNull(day.weekdays.takeIf { it != 0 }?.weekdaysLabel(), status).joinToString(", ")
        Entry(
            day.name, supporting = listOf(schedule, day.exerciseNames ?: tr("No exercises yet", "Nie ma jeszcze ćwiczeń")).filter { it.isNotEmpty() }.joinToString("\n"), onClick = { openDay(day.id) },
            trailing = {
                // One workout runs at a time, and the strip below leads back to it.
                if (day.exerciseCount == 0 || inWorkout != false) return@Entry
                val label = Modifier.semantics { contentDescription = tr("Start ${day.name}", "Zacznij ${day.name}") }
                if (day.id == next) Button({ vm.start(day.id, openWorkout) }, label, shape = MaterialTheme.shapes.small) { Text(tr("Start", "Zacznij")) }
                else OutlinedButton({ vm.start(day.id, openWorkout) }, label, shape = MaterialTheme.shapes.small) { Text(tr("Start", "Zacznij")) }
            },
        )
    }
    TextButton({ openPlan(plan.id) }, Modifier.padding(horizontal = 4.dp)) { Text(if (days.isEmpty()) tr("Add days", "Dodaj dni") else tr("Edit plan", "Edytuj plan")) }
}
