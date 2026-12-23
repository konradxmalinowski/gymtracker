package com.konradmalinowski.gymtracker.ui.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.db.PlanDayExerciseEntity
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.db.WorkingSetView
import com.konradmalinowski.gymtracker.data.repo.LoggedExercise
import com.konradmalinowski.gymtracker.data.repo.setLabels
import com.konradmalinowski.gymtracker.data.repo.title
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.domain.Advice
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.SetTurn
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.Suggestion
import com.konradmalinowski.gymtracker.domain.SupersetMember
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.nextInSuperset
import com.konradmalinowski.gymtracker.domain.nextSet
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.RestDialog
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings

val LoggedExercise.name get() = userData?.displayNameOverride ?: exercise?.title ?: entry.exerciseNameSnapshot
val LoggedExercise.tracking get() = TrackingType.of(exercise?.trackingType.orEmpty())

fun repRange(min: Int?, max: Int?): String? = when {
    min != null && max != null && min != max -> "$min-$max"
    else -> (min ?: max)?.toString()
}

fun targetText(sets: Int?, min: Int?, max: Int?, rpe: Double?, rest: Int?): String? {
    val reps = repRange(min, max)
    val core = when {
        sets != null && reps != null -> "$sets × $reps"
        sets != null -> count(sets, Noun.SET)
        reps != null -> tr("$reps reps", "$reps powt.")
        else -> null
    }
    return listOfNotNull(listOfNotNull(core, rpe?.let { "@ RPE ${trimNumber(it, 1)}" }).joinToString(" ").ifEmpty { null }, rest?.let { tr("rest ${formatClock(it)}", "przerwa ${formatClock(it)}") })
        .joinToString(", ").ifEmpty { null }
}

internal fun PlanDayExerciseEntity.text() = targetText(targetSets, targetRepMin, targetRepMax, targetRpe, null)

internal fun Suggestion.text(tracking: TrackingType, unit: WeightUnit): String? {
    if (reps == null || (weightKg == null && !tracking.isBodyweight)) return null
    val load = describeSet(SetValues(weightKg, reps), tracking, unit)
    return when (advice) {
        Advice.FIRST_TIME -> null
        Advice.INCREASE_WEIGHT -> tr("Go up to $load", "Wejdź na $load")
        Advice.ADD_REP -> tr("One more rep: $load", "Jedno powtórzenie więcej: $load")
        Advice.REPEAT -> tr("Stay at $load", "Zostań przy $load")
    }
}

/** Entry id of the exercise whose turn it is in the superset being trained. */
internal fun SessionUi.upNext(): String? = nextInSuperset(
    detail?.exercises.orEmpty().map { item ->
        val parents = item.sets.filter { it.parentSetId == null && it.type.counted }
        SupersetMember(item.entry.id, item.entry.supersetGroup, parents.count { it.isCompleted }, parents.count { !it.isCompleted }, item.sets.filter { it.isCompleted }.maxOfOrNull { it.completedAt ?: 0L })
    },
)

/** Which dialog is open for which row. Lives in the screen so it survives the row scrolling away. */
class LogDialogs {
    var set by mutableStateOf<String?>(null)
    var note by mutableStateOf<LoggedExercise?>(null)
    var rest by mutableStateOf<LoggedExercise?>(null)
    var plates by mutableStateOf<PlatesRequest?>(null)
}

data class PlatesRequest(val weightKg: Double?, val ezBar: Boolean)

/** The set to log next, unless the lifter picked another one. */
internal fun SessionUi.nextSet(): String? = nextSet(
    detail?.exercises.orEmpty().flatMap { item -> item.sets.map { SetTurn(it.id, item.entry.id, it.parentSetId != null, if (it.isCompleted) it.completedAt ?: 0L else null) } },
    upNext(),
)

/** The same set of the previous workout. Warm-ups and drops have no counterpart. */
internal fun SessionUi.lastTime(item: LoggedExercise, set: SetEntity): WorkingSetView? {
    if (set.parentSetId != null || !set.type.counted) return null
    return last[item.entry.exerciseId].orEmpty().getOrNull(item.sets.filter { it.parentSetId == null && it.type.counted }.indexOf(set))
}

/** The exercises of a finished workout as ruled tables, for corrections. */
fun LazyListScope.exerciseLog(ui: SessionUi, vm: SessionViewModel, dialogs: LogDialogs, openExercise: (String) -> Unit) {
    val exercises = ui.detail?.exercises.orEmpty()
    exercises.forEachIndexed { position, item ->
        val inSuperset = item.entry.supersetGroup != null
        item(key = "head-${item.entry.id}", contentType = "head") {
            Column(Modifier.animateItem().supersetMark(inSuperset)) {
                if (position > 0) Rule()
                Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExerciseName(item, ui, Modifier.weight(1f)) { openExercise(item.entry.exerciseId) }
                    ExerciseMenu(item, exercises.getOrNull(position + 1), live = false, vm, dialogs)
                }
                ExerciseNotes(item)
                if (item.sets.isNotEmpty()) SetTableHead(item.tracking)
            }
        }
        val labels = setLabels(item.sets)
        items(item.sets, key = { it.id }, contentType = { "set" }) { set ->
            SetRow(set, labels[set.id].orEmpty(), item.tracking, { vm.saveValues(set.id, it) }, { dialogs.set = set.id }, Modifier.animateItem().supersetMark(inSuperset))
        }
        item(key = "foot-${item.entry.id}", contentType = "foot") {
            Column(Modifier.animateItem().supersetMark(inSuperset)) { AddSet { vm.addSet(item.entry.id) } }
        }
    }
}

@Composable
internal fun AddSet(onClick: () -> Unit) = TextButton(onClick, Modifier.padding(start = 4.dp).heightIn(min = 48.dp)) {
    Icon(Icons.Outlined.Add, null, Modifier.padding(end = 8.dp))
    Text(tr("Add set", "Dodaj serię"))
}

@Composable
internal fun Modifier.supersetMark(on: Boolean): Modifier {
    if (!on) return this
    val color = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        drawRect(color, size = Size(3.dp.toPx(), size.height))
    }
}

@Composable
internal fun ExerciseName(item: LoggedExercise, ui: SessionUi, modifier: Modifier = Modifier, onClick: () -> Unit) = Column(
    modifier.heightIn(min = 48.dp).clickable(onClickLabel = tr("Exercise details", "Szczegóły ćwiczenia"), onClick = onClick),
    verticalArrangement = Arrangement.Center,
) {
    Text(item.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    val line = listOfNotNull(
        ui.targets[item.entry.exerciseId]?.text()?.let { tr("Target $it", "Cel $it") },
        item.entry.restSecondsOverride?.let { tr("rest ${formatClock(it)}", "przerwa ${formatClock(it)}") },
        tr("superset", "superseria").takeIf { item.entry.supersetGroup != null },
    ).joinToString(", ").replaceFirstChar(Char::uppercase)
    if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun ExerciseNotes(item: LoggedExercise) = listOfNotNull(item.entry.note, item.userData?.note).distinct().forEach {
    Text(it, Modifier.padding(horizontal = GUTTER, vertical = 2.dp), style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun ExerciseMenu(item: LoggedExercise, next: LoggedExercise?, live: Boolean, vm: SessionViewModel, dialogs: LogDialogs, openSwap: (String) -> Unit = {}) {
    val inSuperset = item.entry.supersetGroup != null
    OverflowMenu(
        buildList {
            add(MenuAction(if (item.entry.note == null) tr("Add note", "Dodaj notatkę") else tr("Edit note", "Edytuj notatkę")) { dialogs.note = item })
            if (live) add(MenuAction(tr("Swap for a similar one", "Zamień na podobne")) { openSwap(item.entry.id) })
            if (live && item.tracking == TrackingType.WEIGHT_REPS) add(MenuAction(tr("Add warm-up sets", "Dodaj serie rozgrzewkowe")) { vm.addWarmup(item.entry.id) })
            if (live) add(MenuAction(tr("Rest time", "Czas przerwy")) { dialogs.rest = item })
            if (next != null && (!inSuperset || next.entry.supersetGroup != item.entry.supersetGroup)) {
                add(MenuAction(tr("Superset with ${next.name}", "Superseria z: ${next.name}")) { vm.supersetWithNext(item.entry.id) })
            }
            if (inSuperset) add(MenuAction(tr("Leave superset", "Rozłącz superserię")) { vm.leaveSuperset(item.entry.id) })
            add(MenuAction(tr("Remove exercise", "Usuń ćwiczenie"), destructive = true) { vm.removeExercise(item.entry.id) })
        },
        tr("Options for ${item.name}", "Opcje: ${item.name}"),
    )
}

private val RPE_STEPS = listOf(6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)

@Composable
fun LogDialogHost(ui: SessionUi, vm: SessionViewModel, dialogs: LogDialogs) {
    val unit = LocalSettings.current.weightUnit
    dialogs.set?.let { id ->
        val item = ui.detail?.exercises.orEmpty().firstOrNull { e -> e.sets.any { it.id == id } }
        val set = item?.sets?.firstOrNull { it.id == id }
        if (item == null || set == null) dialogs.set = null
        else {
            var noteOpen by rememberSaveable(id) { mutableStateOf(false) }
            val isDrop = set.parentSetId != null
            Sheet(tr("Set ${setLabels(item.sets)[id]}, ${item.name}", "Seria ${setLabels(item.sets)[id]}, ${item.name}"), { dialogs.set = null }) {
                if (!isDrop) {
                    Text(tr("Type", "Rodzaj"), Modifier.padding(horizontal = GUTTER, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                    Chips(SetType.entries - SetType.DROP, { it == set.type }, { it.label }, Modifier.padding(horizontal = GUTTER)) { vm.setType(id, it) }
                    Text(
                        when (set.type) {
                            SetType.WARMUP -> tr("Left out of volume and records.", "Nie liczy się do objętości ani rekordów.")
                            SetType.ASSISTED, SetType.PARTIAL -> tr("Counted as a set, left out of volume and records.", "Liczy się jako seria, ale nie do objętości ani rekordów.")
                            else -> tr("Counts towards volume and records.", "Liczy się do objętości i rekordów.")
                        },
                        Modifier.padding(horizontal = GUTTER, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(tr("Effort (RPE)", "Wysiłek (RPE)"), Modifier.padding(start = GUTTER, top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge)
                Chips(RPE_STEPS, { it == set.rpe }, { trimNumber(it, 1) }, Modifier.padding(horizontal = GUTTER)) { vm.setRpe(id, if (it == set.rpe) null else it) }
                if (!isDrop) Entry(tr("Add a drop", "Dodaj drop set"), supporting = tr("Lighter weight straight after this set", "Mniejszy ciężar od razu po tej serii"), onClick = {
                    dialogs.set = null
                    vm.addDrop(id)
                })
                Entry(if (set.note.isNullOrEmpty()) tr("Add note", "Dodaj notatkę") else tr("Edit note", "Edytuj notatkę"), supporting = set.note, onClick = { noteOpen = true })
                Entry(tr("Delete set", "Usuń serię"), titleColor = MaterialTheme.colorScheme.error, onClick = {
                    dialogs.set = null
                    vm.deleteSet(id)
                })
            }
            if (noteOpen) TextDialog(tr("Set note", "Notatka do serii"), tr("Note", "Notatka"), set.note.orEmpty(), { noteOpen = false }, optional = true, lines = 2) { vm.setSetNote(id, it) }
        }
    }
    dialogs.note?.let { item ->
        TextDialog(tr("Note for this workout", "Notatka do tego treningu"), tr("Note", "Notatka"), item.entry.note.orEmpty(), { dialogs.note = null }, optional = true, lines = 3) { vm.setExerciseNote(item.entry.id, it) }
    }
    dialogs.rest?.let { item ->
        RestDialog(item.entry.restSecondsOverride, { dialogs.rest = null }) { vm.setExerciseRest(item.entry.id, it) }
    }
    dialogs.plates?.let { PlatesSheet(it, unit) { dialogs.plates = null } }
}
