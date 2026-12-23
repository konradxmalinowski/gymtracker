package com.konradmalinowski.gymtracker.ui.workout

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.RecordRow
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.db.WorkingSetView
import com.konradmalinowski.gymtracker.data.repo.LoggedExercise
import com.konradmalinowski.gymtracker.data.repo.SessionDetail
import com.konradmalinowski.gymtracker.data.repo.setLabels
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.clockTime
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.formatDuration
import com.konradmalinowski.gymtracker.domain.long
import com.konradmalinowski.gymtracker.domain.percentChange
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.setDelta
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.signedPercent
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.Confirm
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Figure
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.RecordEntry
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.ShareImageSheet
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.Tally
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.components.numberKeyboard
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.components.shareFile
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.components.type
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym
import java.time.LocalDate

/** A finished workout: the summary right after training, and the history entry later on. */
@Composable
fun SessionScreen(
    vm: SessionViewModel,
    justFinished: Boolean,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    onAddExercise: () -> Unit,
    openWorkout: (String) -> Unit,
    openPlanDay: (String) -> Unit,
    openExercise: (String) -> Unit,
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val ui = state ?: return Page(tr("Workout", "Trening"), onBack) { Loading() }
    val detail = ui.detail ?: return Page(tr("Workout", "Trening"), onBack) { Empty(tr("Workout not found", "Nie znaleziono treningu"), tr("It may have been deleted.", "Mogło zostać usunięte.")) }
    val session = detail.session
    val settings = LocalSettings.current
    val context = LocalContext.current
    val dialogs = remember { LogDialogs() }
    var editing by rememberSaveable { mutableStateOf(detail.exercises.isEmpty()) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.parse(session.localDate)

    Page(
        title = if (editing) tr("Edit workout", "Edytuj trening") else session.title,
        subtitle = if (editing) session.title else listOfNotNull(date.relative(), session.startedAt.clockTime(), "deload".takeIf { session.isDeload }).joinToString(", "),
        onBack = { if (editing && detail.exercises.isNotEmpty()) editing = false else onBack() },
        actions = {
            if (editing) {
                Button({ editing = false }, Modifier.padding(end = 8.dp), shape = MaterialTheme.shapes.small) { Text(tr("Done", "Zrobione")) }
            } else {
                IconButton({ sharing = true }) { Icon(Icons.Outlined.Share, tr("Share workout", "Udostępnij trening")) }
                OverflowMenu(
                    listOf(
                        MenuAction(tr("Repeat workout", "Powtórz trening")) { vm.repeat(openWorkout) },
                        MenuAction(tr("Save as a plan day", "Zapisz jako dzień planu")) { dialog = "plan" },
                        MenuAction(tr("Edit sets", "Edytuj serie")) { editing = true },
                        MenuAction(tr("Rename", "Zmień nazwę")) { dialog = "name" },
                        MenuAction(tr("Change duration", "Zmień czas trwania")) { dialog = "duration" },
                        MenuAction(if (session.notes == null) tr("Add note", "Dodaj notatkę") else tr("Edit note", "Edytuj notatkę")) { dialog = "notes" },
                        MenuAction(tr("Delete workout", "Usuń trening"), destructive = true) { dialog = "delete" },
                    ),
                )
            }
        },
    ) { padding ->
        BackHandler(editing && detail.exercises.isNotEmpty()) { editing = false }
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (!editing) {
                item(key = "summary") {
                    if (justFinished) Text(tr("Workout done", "Trening zakończony"), Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.headlineMedium)
                    SessionFigures(session, Modifier.padding(horizontal = GUTTER, vertical = 12.dp), ui.previous)
                    ui.previous?.let { Hint(tr("Compared with ${LocalDate.parse(it.localDate).short()}.", "W porównaniu z ${LocalDate.parse(it.localDate).short()}.")) }
                    session.notes?.let { Text(it, Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge) }
                }
                if (ui.records.isNotEmpty()) {
                    item(key = "records-title") { Section(if (ui.records.size == 1) tr("1 record", "1 rekord") else tr("${ui.records.size} records", "Rekordy: ${ui.records.size}")) }
                    items(ui.records, key = { it.record.id }) { row ->
                        RecordEntry(row.exerciseName, row.record.title(), row.record) { openExercise(row.record.exerciseId) }
                    }
                }
                item(key = "sets-title") {
                    Section(tr("Sets", "Serie"))
                    if (ui.last.values.any { it.isNotEmpty() }) Hint(tr("On the right, the change since the last workout with that exercise.", "Po prawej zmiana względem ostatniego treningu z tym ćwiczeniem."))
                }
                itemsIndexed(detail.exercises, key = { _, item -> item.entry.id }) { index, item ->
                    if (index > 0) Rule(GUTTER)
                    LoggedSummary(item, ui.last[item.entry.exerciseId].orEmpty(), settings.weightUnit) { openExercise(item.entry.exerciseId) }
                }
            } else {
                if (detail.exercises.isEmpty()) item(key = "empty") { Empty(tr("What did you do?", "Co było w treningu?"), tr("Add the exercises, then fill in the sets.", "Dodaj ćwiczenia, a potem uzupełnij serie.")) }
                exerciseLog(ui, vm, dialogs, openExercise)
                item(key = "add") {
                    Rule()
                    OutlinedButton(onAddExercise, Modifier.fillMaxWidth().padding(GUTTER).heightIn(min = 48.dp), shape = MaterialTheme.shapes.small) { Text(tr("Add exercise", "Dodaj ćwiczenie")) }
                }
            }
        }
    }

    LogDialogHost(ui, vm, dialogs)
    when (dialog) {
        "plan" -> {
            val plans by vm.planList.collectAsStateWithLifecycle()
            Sheet(tr("Save as a plan day", "Zapisz jako dzień planu"), { dialog = null }) {
                Hint(tr("Exercises, sets and reps from this workout become the targets of a new day.", "Ćwiczenia, serie i powtórzenia z tego treningu staną się celami nowego dnia."))
                plans.forEach { plan -> Entry(plan.name, supporting = count(plan.dayCount, Noun.DAY), onClick = {
                    dialog = null
                    vm.saveToPlan(plan.id, session.title, openPlanDay)
                }) }
                Entry(tr("New plan", "Nowy plan"), titleColor = MaterialTheme.colorScheme.primary, onClick = {
                    dialog = null
                    vm.saveToPlan(null, session.title, openPlanDay)
                })
            }
        }
        "name" -> TextDialog(tr("Rename workout", "Zmień nazwę treningu"), tr("Name", "Nazwa"), session.title, { dialog = null }) { vm.rename(it) }
        "notes" -> TextDialog(tr("Workout note", "Notatka do treningu"), tr("Note", "Notatka"), session.notes.orEmpty(), { dialog = null }, optional = true, lines = 3) { vm.setNotes(it) }
        "duration" -> TextDialog(
            tr("Workout duration", "Czas treningu"), tr("Minutes", "Minuty"), ((session.durationSeconds ?: 0) / 60).toString(), { dialog = null }, keyboard = numberKeyboard,
            help = tr("Between 0 and 1440 minutes", "Od 0 do 1440 minut"),
        ) { text -> text.toIntOrNull()?.let { vm.setDuration(it.coerceIn(0, 1440) * 60) } }
        "delete" -> Confirm(tr("Delete this workout?", "Usunąć ten trening?"), tr("Its sets and the records set in it are removed. This cannot be undone.", "Znikną jego serie i ustanowione w nim rekordy. Tego nie da się cofnąć."), tr("Delete", "Usuń"), { dialog = null }) { vm.delete(onDeleted) }
    }
    if (sharing) {
        ShareSheet(detail, ui.records, { sharing = false }) { bitmap ->
            vm.share(bitmap) { context.shareFile(it, "image/png") }
            sharing = false
        }
    }
}

@Composable
private fun SessionFigures(session: SessionEntity, modifier: Modifier = Modifier, previous: SessionEntity? = null) {
    fun change(value: (SessionEntity) -> Number?): String? {
        val before = previous?.let(value)?.toDouble() ?: return null
        return percentChange((value(session) ?: 0).toDouble(), before)?.let(::signedPercent)
    }
    val settings = LocalSettings.current
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Figure(settings.weightUnit.volume(session.totalVolumeKg ?: 0.0), tr("Volume", "Objętość"), context = change { it.totalVolumeKg })
        session.durationSeconds?.takeIf { it > 0 }?.let { Figure(formatDuration(it), tr("Duration", "Czas trwania"), context = change { it.durationSeconds }) }
        Figure("${session.totalSets ?: 0}", tr("Sets", "Serie"), context = change { it.totalSets })
        Figure("${session.totalReps ?: 0}", tr("Reps", "Powtórzenia"), context = change { it.totalReps })
        if (settings.showCalories) session.estimatedKcal?.let { Figure("~$it kcal", tr("Calories, a rough estimate", "Kalorie, przybliżenie")) }
    }
}

@Composable
private fun LoggedSummary(item: LoggedExercise, last: List<WorkingSetView>, unit: WeightUnit, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = GUTTER, vertical = 12.dp),
) {
    Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Tally(item.sets.size, item.sets.size, Modifier.widthIn(max = 96.dp), description = count(item.sets.size, Noun.SET))
    }
    val working = item.sets.filter { it.type.records }
    val labels = setLabels(item.sets)
    item.sets.forEach { set ->
        Row(Modifier.padding(start = if (set.parentSetId != null) 16.dp else 0.dp, top = 2.dp, bottom = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(labels[set.id].orEmpty(), Modifier.width(28.dp), style = Numerals.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(describeSet(set.values, item.tracking, unit), style = Numerals.body)
            val extra = listOfNotNull(set.type.label.takeIf { set.type != SetType.NORMAL && set.type != SetType.DROP }, set.rpe?.let { "RPE ${trimNumber(it, 1)}" }, set.note).joinToString(", ")
            Text(extra, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val before = last.getOrNull(working.indexOfFirst { it.id == set.id })
            if (before != null) Text(
                setDelta(set.values, before.values, item.tracking, unit) ?: tr("same", "bez zmian"),
                style = Numerals.small, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    item.entry.note?.let { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** Shows exactly the image that will be sent. */
@Composable
private fun ShareSheet(detail: SessionDetail, records: List<RecordRow>, onDismiss: () -> Unit, onShare: (Bitmap) -> Unit) {
    val unit = LocalSettings.current.weightUnit
    ShareImageSheet(tr("Share workout", "Udostępnij trening"), onDismiss, onShare) {
        Column {
            Text(detail.session.title, style = MaterialTheme.typography.headlineMedium)
            Text(LocalDate.parse(detail.session.localDate).long(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SessionFigures(detail.session)
        Column {
            detail.exercises.take(8).forEach { item ->
                val best = item.sets.filter { it.type.records }.maxByOrNull { (it.weightKg ?: 0.0) * 1000 + (it.reps ?: it.durationSeconds ?: 0) }
                Rule()
                Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                    Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (best != null) Text(describeSet(best.values, item.tracking, unit), style = Numerals.body)
                }
            }
            if (detail.exercises.size > 8) Text(tr("and ${detail.exercises.size - 8} more", "i jeszcze ${detail.exercises.size - 8}"), style = MaterialTheme.typography.bodyMedium)
        }
        if (records.isNotEmpty()) Text(if (records.size == 1) tr("1 new record", "1 nowy rekord") else tr("${records.size} new records", "Nowe rekordy: ${records.size}"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.gym.record)
    }
}
