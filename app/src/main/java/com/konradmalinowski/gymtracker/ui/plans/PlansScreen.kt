package com.konradmalinowski.gymtracker.ui.plans

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.repo.upcomingDay
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.SwitchEntry
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.workout.ReorderSheet
import com.konradmalinowski.gymtracker.ui.workout.name
import kotlinx.coroutines.flow.map

@Composable
fun PlansScreen(vm: PlansViewModel, openPlan: (String) -> Unit) {
    val plans by vm.plans.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    Page(tr("Plans", "Plany"), actions = { IconButton({ creating = true }) { Icon(Icons.Outlined.Add, tr("New plan", "Nowy plan")) } }) { padding ->
        val rows = plans ?: return@Page Loading()
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (rows.isEmpty()) {
                item {
                    Empty(tr("No plans yet", "Nie masz jeszcze planów"), tr("A plan is a set of training days. Today then shows which one comes next.", "Plan to zestaw dni treningowych. Ekran Dzisiaj pokazuje, który dzień jest następny.")) {
                        Button({ creating = true }, shape = MaterialTheme.shapes.small) { Text(tr("Create a plan", "Utwórz plan")) }
                    }
                }
            }
            items(rows, key = { it.id }) { plan ->
                Column(Modifier.animateItem()) {
                    Entry(
                        plan.name,
                        supporting = listOfNotNull(tr("${count(plan.dayCount, Noun.DAY)}, ${count(plan.exerciseCount, Noun.EXERCISE)}", "${count(plan.dayCount, Noun.DAY)}, ${count(plan.exerciseCount, Noun.EXERCISE)}"), plan.description).joinToString("\n"),
                        onClick = { openPlan(plan.id) },
                        trailing = {
                            if (plan.isActive) Text(tr("Active", "Aktywny"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                            OverflowMenu(
                                listOf(
                                    MenuAction(if (plan.isActive) tr("Stop following", "Przestań realizować") else tr("Set as active", "Ustaw jako aktywny")) { vm.setActive(plan.id, !plan.isActive) },
                                    MenuAction(tr("Duplicate", "Duplikuj")) { vm.duplicate(plan.id) },
                                    MenuAction(tr("Delete", "Usuń"), destructive = true) { vm.delete(plan) },
                                ),
                                tr("Options for ${plan.name}", "Opcje: ${plan.name}"),
                            )
                        },
                    )
                    Rule(GUTTER)
                }
            }
        }
    }
    if (creating) TextDialog(tr("New plan", "Nowy plan"), tr("Name", "Nazwa"), "", { creating = false }, confirm = tr("Create", "Utwórz"), help = tr("For example Push Pull Legs", "Na przykład Push Pull Legs")) { vm.create(it, openPlan) }
}

@Composable
fun PlanScreen(vm: PlanViewModel, onBack: () -> Unit, openDay: (String) -> Unit, openPlan: (String) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val (plan, days) = state ?: return Page(tr("Plan", "Plan"), onBack) { Loading() }
    if (plan == null) return Page(tr("Plan", "Plan"), onBack) { Empty(tr("Plan not found", "Nie znaleziono planu"), tr("It may have been deleted.", "Mogło zostać usunięte.")) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    Page(plan.name, onBack, actions = {
        IconButton({ dialog = "day" }) { Icon(Icons.Outlined.Add, tr("Add day", "Dodaj dzień")) }
        OverflowMenu(
            buildList {
                add(MenuAction(tr("Rename", "Zmień nazwę")) { dialog = "name" })
                add(MenuAction(if (plan.description == null) tr("Add description", "Dodaj opis") else tr("Edit description", "Edytuj opis")) { dialog = "description" })
                if (days.size > 1) add(MenuAction(tr("Reorder days", "Zmień kolejność dni")) { dialog = "order" })
                add(MenuAction(tr("Duplicate plan", "Duplikuj plan")) { vm.duplicate(openPlan) })
                add(MenuAction(tr("Delete plan", "Usuń plan"), destructive = true) { vm.delete(plan.isActive, onBack) })
            },
        )
    }) { padding ->
        LazyColumn(contentPadding = padding.plusBottom()) {
            item(key = "head") {
                plan.description?.let { Text(it, Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge) }
                SwitchEntry(tr("Active plan", "Aktywny plan"), plan.isActive, tr("Today shows the next day of this plan", "Ekran Dzisiaj pokazuje następny dzień tego planu")) { vm.setActive(it) }
                Rule()
            }
            if (days.isEmpty()) {
                item(key = "empty") {
                    Empty(tr("Add the first day", "Dodaj pierwszy dzień"), tr("Split the plan the way you train, such as Upper and Lower.", "Podziel plan tak, jak trenujesz, na przykład na górę i dół.")) {
                        Button({ dialog = "day" }, shape = MaterialTheme.shapes.small) { Text(tr("Add day", "Dodaj dzień")) }
                    }
                }
            }
            val next = upcomingDay(days)?.day?.id
            items(days, key = { it.id }) { day ->
                Column(Modifier.animateItem()) {
                    val status = when {
                        day.id == next && plan.isActive -> tr("Up next", "Następny")
                        day.lastDone != null -> tr("Last done ${day.lastDone.toLocalDate().relative().lowercase()}", "Ostatnio ${day.lastDone.toLocalDate().relative().lowercase()}")
                        else -> null
                    }
                    Entry(
                        day.name, supporting = listOfNotNull(status, day.exerciseNames ?: tr("No exercises yet", "Nie ma jeszcze ćwiczeń")).joinToString("\n"), onClick = { openDay(day.id) },
                        trailing = {
                            OverflowMenu(
                                listOf(
                                    MenuAction(tr("Duplicate", "Duplikuj")) { vm.duplicateDay(day.id) },
                                    MenuAction(tr("Delete", "Usuń"), destructive = true) { vm.deleteDay(day.id) },
                                ),
                                tr("Options for ${day.name}", "Opcje: ${day.name}"),
                            )
                        },
                    )
                    Rule(GUTTER)
                }
            }
        }
    }
    when (dialog) {
        "day" -> TextDialog(tr("New day", "Nowy dzień"), tr("Name", "Nazwa"), "", { dialog = null }, confirm = tr("Add", "Dodaj"), help = tr("For example Push or Upper A", "Na przykład Push albo Góra A")) { vm.addDay(it, openDay) }
        "name" -> TextDialog(tr("Rename plan", "Zmień nazwę planu"), tr("Name", "Nazwa"), plan.name, { dialog = null }) { vm.edit(it, plan.description.orEmpty()) }
        "description" -> TextDialog(tr("Description", "Opis"), tr("Description", "Opis"), plan.description.orEmpty(), { dialog = null }, optional = true, lines = 3) { vm.edit(plan.name, it) }
        "order" -> ReorderSheet(tr("Reorder days", "Zmień kolejność dni"), days.map { it.id to it.name }, { dialog = null }) { vm.reorderDays(it) }
    }
}
