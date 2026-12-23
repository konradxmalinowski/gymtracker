package com.konradmalinowski.gymtracker.ui.workout

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.ActiveStateEntity
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.volumeOf
import com.konradmalinowski.gymtracker.notifications.canNotify
import com.konradmalinowski.gymtracker.ui.components.Confirm
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Wall clock aligned to whole seconds. Read it in the smallest composable possible: it changes every second. */
@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (isActive) {
        delay(1000 - System.currentTimeMillis() % 1000)
        value = System.currentTimeMillis()
    }
}

@Composable
fun WorkoutScreen(
    vm: SessionViewModel,
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
    onFinished: () -> Unit,
    openSwap: (String) -> Unit,
    openExercise: (String) -> Unit,
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val ui = state
    val settings = LocalSettings.current
    val dialogs = remember { LogDialogs() }
    var finishing by rememberSaveable { mutableStateOf(false) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var writingNotes by rememberSaveable { mutableStateOf(false) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var staleSeen by rememberSaveable { mutableStateOf(false) }

    val session = ui?.detail?.session
    if (ui == null) return Page(tr("Workout", "Trening"), onBack) { Loading() }
    // Finished from another entry point, such as a second window or the notification.
    if (session == null || session.status != "in_progress") {
        LaunchedEffect(Unit) { onBack() }
        return Page(tr("Workout", "Trening"), onBack) {}
    }
    val sets = ui.detail.exercises.flatMap { it.sets }
    val done = sets.count { it.isCompleted }
    val open = sets.size - done
    val volume = sets.filter { it.isCompleted }.sumOf { volumeOf(it.type, it.values.weightKg, it.values.reps) }
    fun discard() = vm.discard(onBack)

    val stopwatch by vm.stopwatch.collectAsStateWithLifecycle()
    KeepScreenOn(settings.keepScreenOn)
    AskForNotifications(ui.timer?.timerDeadlineAt != null)

    Page(
        title = session.title,
        subtitle = (if (session.isDeload) "Deload, " else "") + if (done == 0) tr("Nothing logged yet", "Nic jeszcze nie zapisano").let { if (session.isDeload) it.replaceFirstChar(Char::lowercase) else it } else tr("${count(done, Noun.SET)}, ${settings.weightUnit.volume(volume)}", "${count(done, Noun.SET)}, ${settings.weightUnit.volume(volume)}"),
        onBack = onBack,
        actions = {
            Button({ finishing = true }, shape = MaterialTheme.shapes.small) { Text(tr("Finish", "Zakończ")) }
            OverflowMenu(
                listOf(
                    MenuAction(tr("Rename", "Zmień nazwę")) { renaming = true },
                    MenuAction(if (session.notes == null) tr("Add workout note", "Dodaj notatkę do treningu") else tr("Edit workout note", "Edytuj notatkę do treningu")) { writingNotes = true },
                    MenuAction(tr("Reorder exercises", "Zmień kolejność ćwiczeń")) { reordering = true },
                    MenuAction(tr("Discard workout", "Odrzuć trening"), destructive = true) { if (settings.confirmDiscard && done > 0) discarding = true else discard() },
                ),
            )
        },
        bottomBar = { RestBar(session, ui.timer, settings.defaultRestSeconds, ui.upNext()?.let { id -> ui.detail.exercises.firstOrNull { it.entry.id == id }?.name }, vm) },
    ) { padding ->
        LazyColumn(contentPadding = padding.plusBottom()) {
            session.notes?.let { notes ->
                item(key = "notes") { Text(notes, Modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium) }
            }
            if (ui.detail.exercises.isEmpty()) {
                item(key = "empty") { Empty(tr("Add your first exercise", "Dodaj pierwsze ćwiczenie"), tr("Sets you log here start from what you lifted last time.", "Serie zaczynają się od tego, co było podniesione ostatnio.")) }
            }
            exerciseLog(ui, live = true, vm, dialogs, stopwatch, openSwap, openExercise)
            item(key = "add") {
                Column(Modifier.animateItem()) {
                    Rule()
                    OutlinedButton(onAddExercise, Modifier.fillMaxWidth().padding(GUTTER).heightIn(min = 48.dp), shape = MaterialTheme.shapes.small) { Text(tr("Add exercise", "Dodaj ćwiczenie")) }
                }
            }
        }
    }

    LogDialogHost(ui, live = true, vm, dialogs)
    if (finishing) {
        if (done == 0) {
            Confirm(tr("No sets ticked off", "Brak odhaczonych serii"), tr("There is nothing to save yet. Tick the sets you have done, or discard this workout.", "Nie ma jeszcze czego zapisać. Odhacz zrobione serie albo odrzuć trening."), tr("Discard workout", "Odrzuć trening"), { finishing = false }, tr("Keep training", "Trenuj dalej")) { discard() }
        } else {
            Confirm(
                tr("Finish workout?", "Zakończyć trening?"),
                if (open == 0) (if (done == 1) tr("Your set is done.", "Twoja seria jest zrobiona.") else tr("All $done sets are done.", "Wszystkie serie są zrobione ($done).")) else tr("${if (done == 1) "1 set" else "$done sets"} done. ${if (open == 1) "1 set is not ticked and will be left out." else "$open sets are not ticked and will be left out."}", "Zrobione: ${count(done, Noun.SET)}. Nieodhaczone, które zostaną pominięte: ${count(open, Noun.SET)}."),
                tr("Finish", "Zakończ"), { finishing = false }, tr("Keep training", "Trenuj dalej"), destructive = false,
            ) { vm.finish(onFinished) }
        }
    }
    if (discarding) Confirm(tr("Discard this workout?", "Odrzucić ten trening?"), if (done == 1) tr("The set you logged will not be saved.", "Twoja seria nie zostanie zapisana.") else tr("The $done sets you logged will not be saved.", "Twoje serie ($done) nie zostaną zapisane."), tr("Discard", "Odrzuć"), { discarding = false }) { discard() }
    if (renaming) TextDialog(tr("Rename workout", "Zmień nazwę treningu"), tr("Name", "Nazwa"), session.title, { renaming = false }) { vm.rename(it) }
    if (writingNotes) TextDialog(tr("Workout note", "Notatka do treningu"), tr("Note", "Notatka"), session.notes.orEmpty(), { writingNotes = false }, optional = true, lines = 3) { vm.setNotes(it) }
    if (reordering) ReorderSheet(tr("Reorder exercises", "Zmień kolejność ćwiczeń"), ui.detail.exercises.map { it.entry.id to it.name }, { reordering = false }) { vm.reorder(it) }
    if (!staleSeen && remember(session.id) { WorkoutRepository.isStale(session, settings.staleAfterHours) }) {
        Confirm(
            tr("Still training?", "Trening nadal trwa?"),
            tr("This workout has been open for ${(System.currentTimeMillis() - session.startedAt) / 3_600_000} hours. If you finish it now, it ends at your last ticked set.", "Ten trening jest otwarty od ${(System.currentTimeMillis() - session.startedAt) / 3_600_000} h. Jeśli zakończysz go teraz, skończy się na ostatniej odhaczonej serii."),
            if (done > 0) tr("Finish it", "Zakończ go") else tr("Discard it", "Odrzuć go"), { staleSeen = true }, tr("Keep going", "Trwa dalej"), destructive = done == 0,
        ) { if (done > 0) vm.finish(onFinished) else discard() }
    }
}

/** Asked once the first rest starts, when it is clear what the notification is for. */
@Composable
private fun AskForNotifications(resting: Boolean) {
    val context = LocalContext.current
    val wanted = LocalSettings.current.timerNotification
    var asked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(resting) {
        if (resting && wanted && !asked && Build.VERSION.SDK_INT >= 33 && !context.canNotify()) {
            asked = true
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun RestBar(session: SessionEntity, timer: ActiveStateEntity?, defaultRest: Int, upNext: String?, vm: SessionViewModel) {
    val deadline = timer?.timerDeadlineAt
    val now by rememberNow()
    LaunchedEffect(deadline) {
        if (deadline != null) {
            delay((deadline - System.currentTimeMillis()).coerceAtLeast(0))
            vm.restOver()
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding()) {
            upNext?.let {
                Text(
                    tr("Next: $it", "Następne: $it"), Modifier.padding(start = GUTTER, end = GUTTER, top = 8.dp), style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (deadline != null) {
                val left = ((deadline - now + 999) / 1000).coerceAtLeast(0).toInt()
                val total = (timer.timerTotalSeconds ?: left).coerceAtLeast(1)
                LinearProgressIndicator({ (left / total.toFloat()).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), drawStopIndicator = {}, gapSize = 0.dp)
                Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(formatClock(left), Modifier.semantics { contentDescription = tr("Rest, $left seconds left", "Przerwa, zostało $left s") }, style = Numerals.large)
                    }
                    TextButton({ vm.adjustRest(-15) }) { Text("−15 s") }
                    TextButton({ vm.adjustRest(15) }) { Text("+15 s") }
                    TextButton({ vm.skipRest() }) { Text(tr("Skip", "Pomiń")) }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp).heightIn(min = 64.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    val elapsed = ((now - session.startedAt - session.pausedMs) / 1000).coerceAtLeast(0).toInt()
                    Text(formatClock(elapsed), Modifier.semantics { contentDescription = tr("Workout time ${elapsed / 60} minutes", "Czas treningu: ${elapsed / 60} min") }, style = Numerals.large)
                    TextButton({ vm.startRest(defaultRest) }) { Text(tr("Rest ${formatClock(defaultRest)}", "Przerwa ${formatClock(defaultRest)}")) }
                }
            }
        }
    }
}

@Composable
fun ReorderSheet(title: String, items: List<Pair<String, String>>, onDismiss: () -> Unit, onDone: (List<String>) -> Unit) {
    val order = remember { mutableStateListOf(*items.toTypedArray()) }
    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to -> order.add(to.index, order.removeAt(from.index)) }
    fun move(from: Int, to: Int): Boolean {
        if (to !in order.indices) return false
        order.add(to, order.removeAt(from))
        return true
    }
    Sheet(title, onDismiss, scrollable = false) {
        LazyColumn(Modifier.weight(1f, fill = false), list) {
            itemsIndexed(order, key = { _, item -> item.first }) { index, (id, name) ->
                ReorderableItem(reorder, id) { dragging ->
                    Surface(color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = GUTTER, end = 4.dp).semantics(mergeDescendants = true) {
                                customActions = listOf(
                                    CustomAccessibilityAction(tr("Move up", "Przesuń w górę")) { move(index, index - 1) },
                                    CustomAccessibilityAction(tr("Move down", "Przesuń w dół")) { move(index, index + 1) },
                                )
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            IconButton({}, Modifier.draggableHandle()) { Icon(Icons.Outlined.DragHandle, tr("Drag to move $name", "Przeciągnij, aby przenieść $name")) }
                        }
                    }
                }
            }
        }
        Button({
            onDone(order.map { it.first })
            onDismiss()
        }, Modifier.fillMaxWidth().padding(GUTTER), shape = MaterialTheme.shapes.small) { Text(tr("Save order", "Zapisz kolejność")) }
    }
}
