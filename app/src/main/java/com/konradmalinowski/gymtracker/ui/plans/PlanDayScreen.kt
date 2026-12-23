package com.konradmalinowski.gymtracker.ui.plans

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
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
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
import com.konradmalinowski.gymtracker.ui.components.WeekdayPicker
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
    val (day, rows, active) = state ?: return Page(tr("Plan day", "Dzień planu"), onBack) { Loading() }
    if (day == null) return Page(tr("Plan day", "Dzień planu"), onBack) { Empty(tr("Day not found", "Nie znaleziono dnia"), tr("It may have been deleted.", "Mogło zostać usunięte.")) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var target by rememberSaveable { mutableStateOf<String?>(null) }

    Page(
        day.name, onBack,
        subtitle = if (rows.isEmpty()) null else tr("${count(rows.size, Noun.EXERCISE)}, ${count(rows.sumOf { it.targetSets ?: 1 }, Noun.SET)}", "${count(rows.size, Noun.EXERCISE)}, ${count(rows.sumOf { it.targetSets ?: 1 }, Noun.SET)}"),
        actions = {
            IconButton(onAddExercises) { Icon(Icons.Outlined.Add, tr("Add exercises", "Dodaj ćwiczenia")) }
            OverflowMenu(
                buildList {
                    add(MenuAction(tr("Rename", "Zmień nazwę")) { dialog = "name" })
                    add(MenuAction(if (day.note == null) tr("Add note", "Dodaj notatkę") else tr("Edit note", "Edytuj notatkę")) { dialog = "note" })
                    if (rows.size > 1) add(MenuAction(tr("Reorder exercises", "Zmień kolejność ćwiczeń")) { dialog = "order" })
                    add(MenuAction(tr("Delete day", "Usuń dzień"), destructive = true) { vm.delete(onBack) })
                },
            )
        },
        bottomBar = {
            if (rows.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Button(
                        { if (active != null) openWorkout(active.id) else vm.start(openWorkout) },
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = GUTTER, vertical = 12.dp).heightIn(min = 52.dp), shape = MaterialTheme.shapes.small,
                    ) { Text(if (active != null) tr("Resume ${active.title}", "Wróć do: ${active.title}") else tr("Start workout", "Zacznij trening"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding.plusBottom()) {
            day.note?.let { note -> item(key = "note") { Text(note, Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge) } }
            item(key = "weekdays") {
                Column(Modifier.padding(horizontal = GUTTER, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                    Text(tr("Training days", "Dni treningu"), style = MaterialTheme.typography.labelLarge)
                    WeekdayPicker(day.weekdays, onChange = vm::setWeekdays)
                    Text(
                        if (day.weekdays == 0) tr("Without a weekday, this day follows the previous one.", "Bez dnia tygodnia ten trening następuje po poprzednim.") else tr("Today suggests this workout on: ${day.weekdays.weekdaysLabel()}.", "Ekran Dzisiaj podpowie ten trening: ${day.weekdays.weekdaysLabel()}."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Rule()
            }
            if (rows.isEmpty()) {
                item(key = "empty") {
                    Empty(tr("No exercises yet", "Nie ma jeszcze ćwiczeń"), tr("Pick them from the library, then set how many sets and reps you are aiming for.", "Wybierz je z biblioteki, a potem ustaw liczbę serii i powtórzeń.")) {
                        Button(onAddExercises, shape = MaterialTheme.shapes.small) { Text(tr("Add exercises", "Dodaj ćwiczenia")) }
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
                            listOfNotNull(tr("Superset", "Superseria").takeIf { row.supersetGroup != null }, targetText(row.targetSets, row.targetRepMin, row.targetRepMax, row.targetRpe, row.restSeconds) ?: tr("No target", "Bez celu")).joinToString(", "),
                            row.note,
                        ).joinToString("\n"),
                        onClick = { target = row.id }, onClickLabel = tr("Edit target", "Edytuj cel"),
                        leading = { ExerciseThumb(row.images, row.name) },
                        trailing = {
                            OverflowMenu(
                                buildList {
                                    add(MenuAction(tr("Exercise details", "Szczegóły ćwiczenia")) { openExercise(row.exerciseId) })
                                    if (next != null && (row.supersetGroup == null || next.supersetGroup != row.supersetGroup)) add(MenuAction(tr("Superset with ${next.name}", "Superseria z: ${next.name}")) { vm.superset(row.id) })
                                    if (row.supersetGroup != null) add(MenuAction(tr("Leave superset", "Rozłącz superserię")) { vm.leaveSuperset(row.id) })
                                    add(MenuAction(tr("Remove", "Usuń"), destructive = true) { vm.remove(row.id) })
                                },
                                tr("Options for ${row.name}", "Opcje: ${row.name}"),
                            )
                        },
                    )
                    Rule(GUTTER)
                }
            }
        }
    }
    when (dialog) {
        "name" -> TextDialog(tr("Rename day", "Zmień nazwę dnia"), tr("Name", "Nazwa"), day.name, { dialog = null }) { vm.edit(it, day.note.orEmpty()) }
        "note" -> TextDialog(tr("Note", "Notatka"), tr("Note", "Notatka"), day.note.orEmpty(), { dialog = null }, optional = true, lines = 3) { vm.edit(day.name, it) }
        "order" -> ReorderSheet(tr("Reorder exercises", "Zmień kolejność ćwiczeń"), rows.map { it.id to it.name }, { dialog = null }) { vm.reorder(it) }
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
        StepperEntry(tr("Sets", "Serie"), "$sets") { sets = (sets + it).coerceIn(1, 20) }
        if (hasReps) {
            Row(Modifier.padding(horizontal = GUTTER, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                Field(low, { low = it.filter(Char::isDigit).take(3) }, tr("Reps from", "Powtórzenia od"), Modifier.weight(1f), keyboard = numberKeyboard, error = tr("Higher than the upper end", "Więcej niż górna granica").takeIf { wrong })
                Field(high, { high = it.filter(Char::isDigit).take(3) }, tr("Reps to", "Powtórzenia do"), Modifier.weight(1f), keyboard = numberKeyboard)
            }
        }
        Text(tr("Target effort (RPE)", "Docelowy wysiłek (RPE)"), Modifier.padding(start = GUTTER, top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge)
        Chips(RPE_TARGETS, { it == rpe }, { trimNumber(it, 1) }, Modifier.padding(horizontal = GUTTER)) { rpe = if (rpe == it) null else it }
        Entry(tr("Rest", "Odpoczynek"), onClick = { pickingRest = true }, trailing = { Text(rest?.let(::formatClock) ?: tr("Default", "Domyślna"), style = Numerals.body) })
        Field(note, { note = it }, tr("Note (optional)", "Notatka (opcjonalnie)"), Modifier.padding(horizontal = GUTTER, vertical = 8.dp))
        Button(
            {
                onSave(row.copy(targetSets = sets, targetRepMin = min.takeIf { hasReps }, targetRepMax = max.takeIf { hasReps }, targetRpe = rpe, restSeconds = rest, note = note))
                onDismiss()
            },
            Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 8.dp).heightIn(min = 48.dp), enabled = !wrong, shape = MaterialTheme.shapes.small,
        ) { Text(tr("Save target", "Zapisz cel")) }
    }
    if (pickingRest) RestDialog(rest, { pickingRest = false }) { rest = it }
}
