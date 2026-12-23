package com.konradmalinowski.gymtracker.ui.plans

import com.konradmalinowski.gymtracker.ui.components.count

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.PlanExerciseRow
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.ExerciseThumb
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.RestDialog
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.StepperEntry
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.components.numberKeyboard
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.workout.ReorderSheet
import com.konradmalinowski.gymtracker.ui.workout.name
import com.konradmalinowski.gymtracker.ui.workout.targetText
import kotlinx.coroutines.flow.map

@Composable
fun PlanDayScreen(vm: PlanDayViewModel, onBack: () -> Unit, onAddExercises: () -> Unit, openExercise: (String) -> Unit, openWorkout: (String) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val (day, rows, active) = state ?: return Page("Plan day", onBack) { Loading() }
    if (day == null) return Page("Plan day", onBack) { Empty("Day not found", "It may have been deleted.") }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var target by rememberSaveable { mutableStateOf<String?>(null) }

    Page(
        day.name, onBack,
        subtitle = if (rows.isEmpty()) null else "${count(rows.size, "exercise")}, ${count(rows.sumOf { it.targetSets ?: 1 }, "set")}",
        actions = {
            IconButton(onAddExercises) { Icon(Icons.Outlined.Add, "Add exercises") }
            OverflowMenu(
                buildList {
                    add(MenuAction("Rename") { dialog = "name" })
                    add(MenuAction(if (day.note == null) "Add note" else "Edit note") { dialog = "note" })
                    if (rows.size > 1) add(MenuAction("Reorder exercises") { dialog = "order" })
                    add(MenuAction("Delete day", destructive = true) { vm.delete(onBack) })
                },
            )
        },
        bottomBar = {
            if (rows.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Button(
                        { if (active != null) openWorkout(active.id) else vm.start(openWorkout) },
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = GUTTER, vertical = 12.dp).heightIn(min = 52.dp), shape = MaterialTheme.shapes.small,
                    ) { Text(if (active != null) "Resume ${active.title}" else "Start workout", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding.plusBottom()) {
            day.note?.let { note -> item(key = "note") { Text(note, Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge) } }
            if (rows.isEmpty()) {
                item(key = "empty") {
                    Empty("No exercises yet", "Pick them from the library, then set how many sets and reps you are aiming for.") {
                        Button(onAddExercises, shape = MaterialTheme.shapes.small) { Text("Add exercises") }
                    }
                }
            }
            itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                val next = rows.getOrNull(index + 1)
                val bar = MaterialTheme.colorScheme.primary
                Column(Modifier.animateItem().then(if (row.supersetGroup != null) Modifier.drawBehind { drawRect(bar, size = Size(3.dp.toPx(), size.height)) } else Modifier)) {
                    Entry(
                        row.name,
                        supporting = listOfNotNull(
                            listOfNotNull("Superset".takeIf { row.supersetGroup != null }, targetText(row.targetSets, row.targetRepMin, row.targetRepMax, row.targetRpe, row.restSeconds) ?: "No target").joinToString(", "),
                            row.note,
                        ).joinToString("\n"),
                        onClick = { target = row.id }, onClickLabel = "Edit target",
                        leading = { ExerciseThumb(row.images) },
                        trailing = {
                            OverflowMenu(
                                buildList {
                                    add(MenuAction("Exercise details") { openExercise(row.exerciseId) })
                                    if (next != null && (row.supersetGroup == null || next.supersetGroup != row.supersetGroup)) add(MenuAction("Superset with ${next.name}") { vm.superset(row.id) })
                                    if (row.supersetGroup != null) add(MenuAction("Leave superset") { vm.leaveSuperset(row.id) })
                                    add(MenuAction("Remove", destructive = true) { vm.remove(row.id) })
                                },
                                "Options for ${row.name}",
                            )
                        },
                    )
                    Rule(GUTTER)
                }
            }
        }
    }
    when (dialog) {
        "name" -> TextDialog("Rename day", "Name", day.name, { dialog = null }) { vm.edit(it, day.note.orEmpty()) }
        "note" -> TextDialog("Note", "Note", day.note.orEmpty(), { dialog = null }, optional = true, lines = 3) { vm.edit(day.name, it) }
        "order" -> ReorderSheet("Reorder exercises", rows.map { it.id to it.name }, { dialog = null }) { vm.reorder(it) }
    }
    rows.firstOrNull { it.id == target }?.let { row -> TargetSheet(row, { target = null }) { vm.setTarget(it) } }
}

private val RPE_TARGETS = listOf(6.0, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)

@Composable
private fun TargetSheet(row: PlanExerciseRow, onDismiss: () -> Unit, onSave: (PlanExerciseRow) -> Unit) {
    var sets by rememberSaveable { mutableStateOf(row.targetSets ?: 3) }
    var low by rememberSaveable { mutableStateOf(row.targetRepMin?.toString().orEmpty()) }
    var high by rememberSaveable { mutableStateOf(row.targetRepMax?.toString().orEmpty()) }
    var rpe by rememberSaveable { mutableStateOf(row.targetRpe) }
    var rest by rememberSaveable { mutableStateOf(row.restSeconds) }
    var note by rememberSaveable { mutableStateOf(row.note.orEmpty()) }
    var pickingRest by rememberSaveable { mutableStateOf(false) }
    val hasReps = TrackingType.of(row.trackingType).hasReps
    val min = low.toIntOrNull()
    val max = high.toIntOrNull()
    val wrong = min != null && max != null && min > max

    Sheet(row.name, onDismiss) {
        StepperEntry("Sets", "$sets") { sets = (sets + it).coerceIn(1, 20) }
        if (hasReps) {
            Row(Modifier.padding(horizontal = GUTTER, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                Field(low, { low = it.filter(Char::isDigit).take(3) }, "Reps from", Modifier.weight(1f), keyboard = numberKeyboard, error = "Higher than the upper end".takeIf { wrong })
                Field(high, { high = it.filter(Char::isDigit).take(3) }, "Reps to", Modifier.weight(1f), keyboard = numberKeyboard)
            }
        }
        Text("Target effort (RPE)", Modifier.padding(start = GUTTER, top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge)
        Chips(RPE_TARGETS, { it == rpe }, { trimNumber(it, 1) }, Modifier.padding(horizontal = GUTTER)) { rpe = if (rpe == it) null else it }
        Entry("Rest", onClick = { pickingRest = true }, trailing = { Text(rest?.let(::formatClock) ?: "Default", style = Numerals.body) })
        Field(note, { note = it }, "Note (optional)", Modifier.padding(horizontal = GUTTER, vertical = 8.dp))
        Button(
            {
                onSave(row.copy(targetSets = sets, targetRepMin = min.takeIf { hasReps }, targetRepMax = max.takeIf { hasReps }, targetRpe = rpe, restSeconds = rest, note = note))
                onDismiss()
            },
            Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 8.dp).heightIn(min = 48.dp), enabled = !wrong, shape = MaterialTheme.shapes.small,
        ) { Text("Save target") }
    }
    if (pickingRest) RestDialog(rest, { pickingRest = false }) { rest = it }
}
