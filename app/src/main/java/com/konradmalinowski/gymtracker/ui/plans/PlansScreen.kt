package com.konradmalinowski.gymtracker.ui.plans

import com.konradmalinowski.gymtracker.ui.components.count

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
import com.konradmalinowski.gymtracker.data.repo.nextDay
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.toLocalDate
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
    Page("Plans", actions = { IconButton({ creating = true }) { Icon(Icons.Outlined.Add, "New plan") } }) { padding ->
        val rows = plans ?: return@Page Loading()
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (rows.isEmpty()) {
                item {
                    Empty("No plans yet", "A plan is a set of training days. Today then shows which one comes next.") {
                        Button({ creating = true }, shape = MaterialTheme.shapes.small) { Text("Create a plan") }
                    }
                }
            }
            items(rows, key = { it.id }) { plan ->
                Column(Modifier.animateItem()) {
                    Entry(
                        plan.name,
                        supporting = listOfNotNull("${count(plan.dayCount, "day")}, ${count(plan.exerciseCount, "exercise")}", plan.description).joinToString("\n"),
                        onClick = { openPlan(plan.id) },
                        trailing = {
                            if (plan.isActive) Text("Active", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                            OverflowMenu(
                                listOf(
                                    MenuAction(if (plan.isActive) "Stop following" else "Set as active") { vm.setActive(plan.id, !plan.isActive) },
                                    MenuAction("Duplicate") { vm.duplicate(plan.id) },
                                    MenuAction("Delete", destructive = true) { vm.delete(plan) },
                                ),
                                "Options for ${plan.name}",
                            )
                        },
                    )
                    Rule(GUTTER)
                }
            }
        }
    }
    if (creating) TextDialog("New plan", "Name", "", { creating = false }, confirm = "Create", help = "For example Push Pull Legs") { vm.create(it, openPlan) }
}

@Composable
fun PlanScreen(vm: PlanViewModel, onBack: () -> Unit, openDay: (String) -> Unit, openPlan: (String) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val (plan, days) = state ?: return Page("Plan", onBack) { Loading() }
    if (plan == null) return Page("Plan", onBack) { Empty("Plan not found", "It may have been deleted.") }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    Page(plan.name, onBack, actions = {
        IconButton({ dialog = "day" }) { Icon(Icons.Outlined.Add, "Add day") }
        OverflowMenu(
            buildList {
                add(MenuAction("Rename") { dialog = "name" })
                add(MenuAction(if (plan.description == null) "Add description" else "Edit description") { dialog = "description" })
                if (days.size > 1) add(MenuAction("Reorder days") { dialog = "order" })
                add(MenuAction("Duplicate plan") { vm.duplicate(openPlan) })
                add(MenuAction("Delete plan", destructive = true) { vm.delete(plan.isActive, onBack) })
            },
        )
    }) { padding ->
        LazyColumn(contentPadding = padding.plusBottom()) {
            item(key = "head") {
                plan.description?.let { Text(it, Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge) }
                SwitchEntry("Active plan", plan.isActive, "Today shows the next day of this plan") { vm.setActive(it) }
                Rule()
            }
            if (days.isEmpty()) {
                item(key = "empty") {
                    Empty("Add the first day", "Split the plan the way you train, such as Upper and Lower.") {
                        Button({ dialog = "day" }, shape = MaterialTheme.shapes.small) { Text("Add day") }
                    }
                }
            }
            val next = nextDay(days)?.id
            items(days, key = { it.id }) { day ->
                Column(Modifier.animateItem()) {
                    val status = when {
                        day.id == next && plan.isActive -> "Up next"
                        day.lastDone != null -> "Last done ${day.lastDone.toLocalDate().relative().lowercase()}"
                        else -> null
                    }
                    Entry(
                        day.name, supporting = listOfNotNull(status, day.exerciseNames ?: "No exercises yet").joinToString("\n"), onClick = { openDay(day.id) },
                        trailing = {
                            OverflowMenu(
                                listOf(
                                    MenuAction("Duplicate") { vm.duplicateDay(day.id) },
                                    MenuAction("Delete", destructive = true) { vm.deleteDay(day.id) },
                                ),
                                "Options for ${day.name}",
                            )
                        },
                    )
                    Rule(GUTTER)
                }
            }
        }
    }
    when (dialog) {
        "day" -> TextDialog("New day", "Name", "", { dialog = null }, confirm = "Add", help = "For example Push or Upper A") { vm.addDay(it, openDay) }
        "name" -> TextDialog("Rename plan", "Name", plan.name, { dialog = null }) { vm.edit(it, plan.description.orEmpty()) }
        "description" -> TextDialog("Description", "Description", plan.description.orEmpty(), { dialog = null }, optional = true, lines = 3) { vm.edit(plan.name, it) }
        "order" -> ReorderSheet("Reorder days", days.map { it.id to it.name }, { dialog = null }) { vm.reorderDays(it) }
    }
}
