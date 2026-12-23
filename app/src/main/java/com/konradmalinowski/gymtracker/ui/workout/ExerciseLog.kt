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
import com.konradmalinowski.gymtracker.data.repo.title
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.domain.Advice
import com.konradmalinowski.gymtracker.domain.Noun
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
import com.konradmalinowski.gymtracker.ui.theme.Numerals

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

private fun PlanDayExerciseEntity.text() = targetText(targetSets, targetRepMin, targetRepMax, targetRpe, null)

private fun Suggestion.text(tracking: TrackingType, unit: WeightUnit): String? {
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

/** The exercises of one workout as ruled tables. Used while training and when editing a finished workout. */
fun LazyListScope.exerciseLog(ui: SessionUi, live: Boolean, vm: SessionViewModel, dialogs: LogDialogs, stopwatch: Pair<String, Long>? = null, openSwap: (String) -> Unit = {}, openExercise: (String) -> Unit) {
    val upNext = if (live) ui.upNext() else null
    val exercises = ui.detail?.exercises.orEmpty()
    exercises.forEachIndexed { position, item ->
        val inSuperset = item.entry.supersetGroup != null
        item(key = "head-${item.entry.id}", contentType = "head") {
            ExerciseHead(item, position, exercises, ui, live, inSuperset, item.entry.id == upNext, vm, dialogs, openSwap, openExercise)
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
                stopwatch = stopwatch?.takeIf { it.first == set.id }?.second,
                onStart = { vm.startStopwatch(set.id) },
                onStop = { values -> vm.stopStopwatch(set, values) { if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.LongPress) } },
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
                    Text(tr("Add set", "Dodaj serię"))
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
    upNext: Boolean,
    vm: SessionViewModel,
    dialogs: LogDialogs,
    openSwap: (String) -> Unit,
    openExercise: (String) -> Unit,
) = Column(Modifier.animateItem().supersetMark(inSuperset)) {
    val unit = LocalSettings.current.weightUnit
    if (position > 0) Rule()
    Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = tr("Exercise details", "Szczegóły ćwiczenia")) { openExercise(item.entry.exerciseId) },
            verticalArrangement = Arrangement.Center,
        ) {
            Text(item.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            val target = ui.targets[item.entry.exerciseId]?.text()?.let { tr("Target $it", "Cel $it") }
            val rest = item.entry.restSecondsOverride?.let { tr("rest ${formatClock(it)}", "przerwa ${formatClock(it)}") }
            val line = listOfNotNull(tr("Superset", "Superseria").takeIf { inSuperset }, target, rest.takeIf { live }).joinToString(", ").replace(tr("Superset, Target", "Superseria, cel"), tr("Superset, target", "Superseria, cel"))
            if (upNext) Text(tr("Next in the superset", "Teraz w superserii"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val next = all.getOrNull(position + 1)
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
    listOfNotNull(item.entry.note, item.userData?.note).distinct().forEach {
        Text(it, Modifier.padding(horizontal = GUTTER, vertical = 2.dp), style = MaterialTheme.typography.bodyMedium)
    }
    val suggestion = ui.suggestions[item.entry.exerciseId]
    val advice = suggestion?.text(item.tracking, unit)
    val open = item.sets.any { !it.isCompleted && it.parentSetId == null }
    if (live && open && advice != null) {
        Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(advice, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            TextButton({ vm.applySuggestion(item, suggestion) }) { Text(tr("Use", "Użyj")) }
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
