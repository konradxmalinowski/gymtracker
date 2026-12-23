package com.konradmalinowski.gymtracker.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.repo.LoggedExercise
import com.konradmalinowski.gymtracker.data.repo.setLabels
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.setDelta
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.ExerciseThumb
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Tally
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym

/** One exercise that is not being trained right now: name, tally and what was lifted. */
@Composable
internal fun ClosedExercise(item: LoggedExercise, ui: SessionUi, modifier: Modifier = Modifier, onOpen: () -> Unit) = Column(modifier.supersetMark(item.entry.supersetGroup != null)) {
    val unit = LocalSettings.current.weightUnit
    val done = item.sets.filter { it.isCompleted }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = tr("Open", "Otwórz"), role = Role.Button, onClick = onOpen).heightIn(min = 72.dp).padding(horizontal = GUTTER, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        ExerciseThumb(item.exercise?.images.orEmpty(), item.name)
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Tally(done.size, item.sets.size)
                val line = done.lastOrNull()?.let { describeSet(it.values, item.tracking, unit) } ?: ui.targets[item.entry.exerciseId]?.text()
                if (line != null) Text(line, style = Numerals.small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (done.isNotEmpty() && done.size == item.sets.size) Icon(Icons.Filled.Check, tr("Done", "Zrobione"), tint = MaterialTheme.colorScheme.tertiary)
    }
    Rule(GUTTER)
}

/** The exercise being trained, with every set on its own line. Tapping a line loads it into the console. */
@Composable
internal fun OpenExercise(
    item: LoggedExercise,
    next: LoggedExercise?,
    ui: SessionUi,
    selected: String?,
    vm: SessionViewModel,
    dialogs: LogDialogs,
    onSelect: (String) -> Unit,
    openSwap: (String) -> Unit,
    openExercise: (String) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).supersetMark(item.entry.supersetGroup != null).padding(vertical = 8.dp)) {
    val unit = LocalSettings.current.weightUnit
    Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        ExerciseThumb(item.exercise?.images.orEmpty(), item.name, 56.dp)
        ExerciseName(item, ui, Modifier.weight(1f)) { openExercise(item.entry.exerciseId) }
        ExerciseMenu(item, next, live = true, vm, dialogs, openSwap)
    }
    ExerciseNotes(item)
    val suggestion = ui.suggestions[item.entry.exerciseId]
    val advice = suggestion?.text(item.tracking, unit)
    val open = item.sets.filter { !it.isCompleted && it.parentSetId == null }
    if (advice != null && open.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(advice, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            val used = open.all { it.weightKg == suggestion.weightKg && it.reps == suggestion.reps }
            if (!used) TextButton({ vm.applySuggestion(item, suggestion) }) { Text(tr("Use", "Użyj")) }
        }
    }
    val labels = setLabels(item.sets)
    val records = ui.records.mapNotNull { it.record.workoutSetId }.toSet()
    item.sets.forEach { set ->
        val before = ui.lastTime(item, set)?.values
        val chosen = set.id == selected
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
                .selectable(chosen, role = Role.Button) { onSelect(set.id) }
                .semantics { stateDescription = if (set.isCompleted) tr("Done", "Zrobione") else tr("Not done", "Niezrobiona") }
                .heightIn(min = 52.dp)
                .padding(horizontal = GUTTER, vertical = 4.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            val strong = if (chosen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            val quiet = if (chosen) strong else MaterialTheme.colorScheme.onSurfaceVariant
            Text(labels[set.id].orEmpty(), Modifier.widthIn(min = 28.dp), style = Numerals.small, color = quiet)
            Column(Modifier.weight(1f)) {
                Text(describeSet(set.values, item.tracking, unit), style = Numerals.medium, color = if (set.isCompleted || chosen) strong else quiet)
                val note = listOfNotNull(set.typeNote(), set.note?.ifEmpty { null }).joinToString(", ")
                if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = quiet)
            }
            if (set.id in records) {
                Text(
                    tr("Record", "Rekord"),
                    Modifier.background(MaterialTheme.gym.recordContainer, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.gym.record,
                )
            }
            if (before != null) {
                val line = if (set.isCompleted) setDelta(set.values, before, item.tracking, unit) ?: tr("same as last", "jak ostatnio") else tr("last ", "ostatnio ") + shortSet(before, item.tracking, unit)
                Text(line, Modifier.widthIn(max = 128.dp), style = Numerals.small, color = quiet, textAlign = TextAlign.End)
            }
            if (set.isCompleted) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), MaterialTheme.colorScheme.tertiary) else Spacer(Modifier.width(20.dp))
        }
    }
    AddSet { vm.addSet(item.entry.id) }
}
