package com.konradmalinowski.gymtracker.ui.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.db.PlanDayExerciseEntity
import com.konradmalinowski.gymtracker.data.repo.LoggedExercise
import com.konradmalinowski.gymtracker.data.repo.setLabels
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.domain.Advice
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.Suggestion
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.formatClock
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
import com.konradmalinowski.gymtracker.ui.theme.Numerals

val LoggedExercise.name get() = userData?.displayNameOverride ?: exercise?.nameEn ?: entry.exerciseNameSnapshot
val LoggedExercise.tracking get() = TrackingType.of(exercise?.trackingType.orEmpty())

fun repRange(min: Int?, max: Int?): String? = when {
    min != null && max != null && min != max -> "$min-$max"
    else -> (min ?: max)?.toString()
}

fun targetText(sets: Int?, min: Int?, max: Int?, rpe: Double?, rest: Int?): String? {
    val reps = repRange(min, max)
    val core = when {
        sets != null && reps != null -> "$sets × $reps"
        sets != null -> if (sets == 1) "1 set" else "$sets sets"
        reps != null -> "$reps reps"
        else -> null
    }
    return listOfNotNull(listOfNotNull(core, rpe?.let { "@ RPE ${trimNumber(it, 1)}" }).joinToString(" ").ifEmpty { null }, rest?.let { "rest ${formatClock(it)}" })
        .joinToString(", ").ifEmpty { null }
}

private fun PlanDayExerciseEntity.text() = targetText(targetSets, targetRepMin, targetRepMax, targetRpe, null)

private fun Suggestion.text(unit: WeightUnit): String? {
    val load = "${unit.format(weightKg ?: return null)} × ${reps ?: return null}"
    return when (advice) {
        Advice.FIRST_TIME -> null
        Advice.INCREASE_WEIGHT -> "Go up to $load"
        Advice.ADD_REP -> "One more rep: $load"
        Advice.REPEAT -> "Stay at $load"
    }
}

/** Which dialog is open for which row. Lives in the screen so it survives the row scrolling away. */
class LogDialogs {
    var set by mutableStateOf<String?>(null)
    var note by mutableStateOf<LoggedExercise?>(null)
    var rest by mutableStateOf<LoggedExercise?>(null)
    var plates by mutableStateOf<PlatesRequest?>(null)
}

data class PlatesRequest(val weightKg: Double?, val ezBar: Boolean)

/** The exercises of one workout as ruled tables. Used while training and when editing a finished workout. */
fun LazyListScope.exerciseLog(ui: SessionUi, live: Boolean, vm: SessionViewModel, dialogs: LogDialogs, openExercise: (String) -> Unit) {
    val exercises = ui.detail?.exercises.orEmpty()
    exercises.forEachIndexed { position, item ->
        val inSuperset = item.entry.supersetGroup != null
        item(key = "head-${item.entry.id}", contentType = "head") {
            ExerciseHead(item, position, exercises, ui, live, inSuperset, vm, dialogs, openExercise)
        }
        val labels = setLabels(item.sets)
        val last = ui.last[item.entry.exerciseId].orEmpty()
        val working = item.sets.filter { it.parentSetId == null && it.type.counted }
        itemsIndexed(item.sets, key = { _, set -> set.id }, contentType = { _, _ -> "set" }) { _, set ->
            val haptics = LocalHapticFeedback.current
            val hapticsOn = LocalSettings.current.haptics
            SetRow(
                set = set,
                label = labels[set.id].orEmpty(),
                tracking = item.tracking,
                last = if (set.parentSetId == null && set.type != SetType.WARMUP) last.getOrNull(working.indexOf(set)) else null,
                live = live,
                onValues = { vm.saveValues(set.id, it) },
                onComplete = { values ->
                    if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    vm.complete(set, values) { if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                },
                onUncomplete = { vm.uncomplete(set.id) },
                onOptions = { dialogs.set = set.id },
                onPlates = { dialogs.plates = PlatesRequest(it, item.exercise?.equipmentSlug == "e-z curl bar") },
                modifier = Modifier.animateItem().supersetMark(inSuperset),
            )
        }
        item(key = "foot-${item.entry.id}", contentType = "foot") {
            Column(Modifier.animateItem().supersetMark(inSuperset)) {
                TextButton({ vm.addSet(item.entry.id) }, Modifier.padding(start = 4.dp)) {
                    Icon(Icons.Outlined.Add, null, Modifier.padding(end = 8.dp))
                    Text("Add set")
                }
            }
        }
    }
}

@Composable
private fun Modifier.supersetMark(on: Boolean): Modifier {
    if (!on) return this
    val color = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        drawRect(color, size = Size(3.dp.toPx(), size.height))
    }
}

@Composable
private fun LazyItemScope.ExerciseHead(
    item: LoggedExercise,
    position: Int,
    all: List<LoggedExercise>,
    ui: SessionUi,
    live: Boolean,
    inSuperset: Boolean,
    vm: SessionViewModel,
    dialogs: LogDialogs,
    openExercise: (String) -> Unit,
) = Column(Modifier.animateItem().supersetMark(inSuperset)) {
    val unit = LocalSettings.current.weightUnit
    if (position > 0) Rule()
    Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = "Exercise details") { openExercise(item.entry.exerciseId) },
            verticalArrangement = Arrangement.Center,
        ) {
            Text(item.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            val target = ui.targets[item.entry.exerciseId]?.text()?.let { "Target $it" }
            val rest = item.entry.restSecondsOverride?.let { "rest ${formatClock(it)}" }
            val line = listOfNotNull("Superset".takeIf { inSuperset }, target, rest.takeIf { live }).joinToString(", ").replace("Superset, Target", "Superset, target")
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val next = all.getOrNull(position + 1)
        OverflowMenu(
            buildList {
                add(MenuAction(if (item.entry.note == null) "Add note" else "Edit note") { dialogs.note = item })
                if (live) add(MenuAction("Rest time") { dialogs.rest = item })
                if (next != null && (!inSuperset || next.entry.supersetGroup != item.entry.supersetGroup)) {
                    add(MenuAction("Superset with ${next.name}") { vm.supersetWithNext(item.entry.id) })
                }
                if (inSuperset) add(MenuAction("Leave superset") { vm.leaveSuperset(item.entry.id) })
                add(MenuAction("Remove exercise", destructive = true) { vm.removeExercise(item.entry.id) })
            },
            "Options for ${item.name}",
        )
    }
    listOfNotNull(item.entry.note, item.userData?.note).distinct().forEach {
        Text(it, Modifier.padding(horizontal = GUTTER, vertical = 2.dp), style = MaterialTheme.typography.bodyMedium)
    }
    val suggestion = ui.suggestions[item.entry.exerciseId]
    val advice = suggestion?.text(unit)
    val open = item.sets.any { !it.isCompleted && it.parentSetId == null }
    if (live && open && advice != null) {
        Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(advice, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            TextButton({ vm.applySuggestion(item, suggestion) }) { Text("Use") }
        }
    }
    if (item.sets.isNotEmpty()) SetTableHead(item.tracking, live)
}

private val RPE_STEPS = listOf(6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)

@Composable
fun LogDialogHost(ui: SessionUi, live: Boolean, vm: SessionViewModel, dialogs: LogDialogs) {
    val unit = LocalSettings.current.weightUnit
    dialogs.set?.let { id ->
        val item = ui.detail?.exercises.orEmpty().firstOrNull { e -> e.sets.any { it.id == id } }
        val set = item?.sets?.firstOrNull { it.id == id }
        if (item == null || set == null) dialogs.set = null
        else {
            var noteOpen by rememberSaveable(id) { mutableStateOf(false) }
            val isDrop = set.parentSetId != null
            Sheet("Set ${setLabels(item.sets)[id]}, ${item.name}", { dialogs.set = null }) {
                if (!isDrop) {
                    Text("Type", Modifier.padding(horizontal = GUTTER, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                    Chips(SetType.entries - SetType.DROP, { it == set.type }, { it.label }, Modifier.padding(horizontal = GUTTER)) { vm.setType(id, it) }
                    Text(
                        when (set.type) {
                            SetType.WARMUP -> "Left out of volume and records."
                            SetType.ASSISTED, SetType.PARTIAL -> "Counted as a set, left out of volume and records."
                            else -> "Counts towards volume and records."
                        },
                        Modifier.padding(horizontal = GUTTER, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Effort (RPE)", Modifier.padding(start = GUTTER, top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge)
                Chips(RPE_STEPS, { it == set.rpe }, { trimNumber(it, 1) }, Modifier.padding(horizontal = GUTTER)) { vm.setRpe(id, if (it == set.rpe) null else it) }
                if (!isDrop) Entry("Add a drop", supporting = "Lighter weight straight after this set", onClick = {
                    dialogs.set = null
                    vm.addDrop(id)
                })
                Entry(if (set.note.isNullOrEmpty()) "Add note" else "Edit note", supporting = set.note, onClick = { noteOpen = true })
                Entry("Delete set", titleColor = MaterialTheme.colorScheme.error, onClick = {
                    dialogs.set = null
                    vm.deleteSet(id)
                })
            }
            if (noteOpen) TextDialog("Set note", "Note", set.note.orEmpty(), { noteOpen = false }, optional = true, lines = 2) { vm.setSetNote(id, it) }
        }
    }
    dialogs.note?.let { item ->
        TextDialog("Note for this workout", "Note", item.entry.note.orEmpty(), { dialogs.note = null }, optional = true, lines = 3) { vm.setExerciseNote(item.entry.id, it) }
    }
    dialogs.rest?.let { item ->
        RestDialog(item.entry.restSecondsOverride, { dialogs.rest = null }) { vm.setExerciseRest(item.entry.id, it) }
    }
    dialogs.plates?.let { PlatesSheet(it, unit) { dialogs.plates = null } }
}
