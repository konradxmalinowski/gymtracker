package com.konradmalinowski.gymtracker.ui.workout

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.db.ActiveStateEntity
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.repo.LoggedExercise
import com.konradmalinowski.gymtracker.data.repo.setLabels
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.parseClock
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.setDelta
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import kotlinx.coroutines.delay

/** Height of the workout controls in pixels, so messages show above them. */
val LocalConsoleHeight = staticCompositionLocalOf { mutableIntStateOf(0) }

/** The control surface of a workout, within reach of a thumb: the rest countdown on top of whatever comes next. */
@Composable
internal fun Console(timer: ActiveStateEntity?, vm: SessionViewModel, content: @Composable ColumnScope.() -> Unit) {
    val height = LocalConsoleHeight.current
    DisposableEffect(Unit) { onDispose { height.intValue = 0 } }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().onSizeChanged { height.intValue = it.height }) {
            val deadline = timer?.timerDeadlineAt
            if (deadline == null) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            else Rest(deadline, timer.timerTotalSeconds, vm)
            Column(Modifier.padding(bottom = 12.dp), content = content)
        }
    }
}

@Composable
private fun Rest(deadline: Long, totalSeconds: Int?, vm: SessionViewModel) {
    val now by rememberNow()
    LaunchedEffect(deadline) {
        delay((deadline - System.currentTimeMillis()).coerceAtLeast(0))
        vm.restOver()
    }
    val left = ((deadline - now + 999) / 1000).coerceAtLeast(0).toInt()
    val total = (totalSeconds ?: left).coerceAtLeast(1)
    LinearProgressIndicator({ (left / total.toFloat()).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), drawStopIndicator = {}, gapSize = 0.dp)
    Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            formatClock(left), Modifier.weight(1f).semantics { contentDescription = tr("Rest, $left seconds left", "Przerwa, zostało $left s") },
            style = Numerals.large, color = MaterialTheme.colorScheme.primary, maxLines = 1,
        )
        TextButton({ vm.adjustRest(-15) }) { Text("−15 s", maxLines = 1) }
        TextButton({ vm.adjustRest(15) }) { Text("+15 s", maxLines = 1) }
        TextButton({ vm.skipRest() }) { Text(tr("Skip", "Pomiń"), maxLines = 1) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** One set in the console: what it was last time, what it is now, and the button that logs it. */
@Composable
internal fun ColumnScope.SetConsole(
    item: LoggedExercise,
    set: SetEntity,
    ui: SessionUi,
    vm: SessionViewModel,
    dialogs: LogDialogs,
    stopwatch: Long?,
    resting: Boolean,
    onLogged: () -> Unit,
) {
    val options = LocalSettings.current
    val unit = options.weightUnit
    val tracking = item.tracking
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    var draft by remember(set.id, unit) { mutableStateOf(draftOf(set.values, unit)) }
    // Steppers can outrun the database. Until the last value sent comes back, older ones must not overwrite what is on screen.
    var sent by remember(set.id) { mutableStateOf<SetValues?>(null) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(set, focused, unit) {
        val stored = set.values.copy(rpe = null)
        if (sent == stored) sent = null
        if (!focused && sent == null) draft = draftOf(stored, unit)
    }
    val values = draft.applyTo(set.values, unit)
    val loggable = values.loggable(tracking)

    fun change(next: Draft) {
        draft = next
        val value = next.applyTo(set.values, unit)
        sent = value.copy(rpe = null).takeIf { it != set.values.copy(rpe = null) }
        vm.saveValues(set.id, value)
    }

    fun record() {
        if (options.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun log() {
        focusManager.clearFocus()
        if (set.isCompleted) return onLogged()
        if (!loggable) return
        if (options.haptics) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        vm.complete(set, values, ::record)
        onLogged()
    }

    val label = setLabels(item.sets)[set.id].orEmpty()
    Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val parents = item.sets.count { it.parentSetId == null }
        Column(Modifier.weight(1f)) {
            Text(
                tr("Set $label of $parents", "Seria $label z $parents") + (set.typeNote()?.let { ", $it" } ?: ""),
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(item.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tracking.hasWeight && tracking.hasReps && !tracking.isBodyweight) {
            TextButton({ dialogs.plates = PlatesRequest(values.weightKg, item.exercise?.equipmentSlug == "e-z curl bar") }) { Text(tr("Plates", "Talerze")) }
        }
        if (!resting) {
            IconButton({ vm.startRest(options.defaultRestSeconds) }) {
                Icon(Icons.Outlined.Timer, tr("Start rest, ${formatClock(options.defaultRestSeconds)}", "Zacznij przerwę, ${formatClock(options.defaultRestSeconds)}"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton({ dialogs.set = set.id }) { Icon(Icons.Outlined.MoreVert, tr("Options for set $label", "Opcje serii $label"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    ui.lastTime(item, set)?.values?.let { before ->
        Row(Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(tr("Last time ", "Ostatnio ") + describeSet(before, tracking, unit), Modifier.weight(1f), style = Numerals.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (stopwatch == null) Text(setDelta(values, before, tracking, unit) ?: tr("same", "tak samo"), Modifier.widthIn(max = 160.dp), style = Numerals.body, textAlign = TextAlign.End)
        }
    }
    val actions: @Composable RowScope.() -> Unit = {
        Actions(
            set, tracking.hasStopwatch, stopwatch, loggable,
            onUndo = { vm.uncomplete(set.id) },
            onStart = {
                focusManager.clearFocus()
                vm.startStopwatch(set.id)
            },
            onStop = {
                vm.stopStopwatch(set, values, ::record)
                onLogged()
            },
            onLog = ::log,
        )
    }
    val density = LocalDensity.current
    val typing = WindowInsets.ime.getBottom(density) > 0
    val short = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } < 600.dp
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 4.dp)) {
        val wide = maxWidth >= 520.dp
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.onFocusChanged { focused = it.hasFocus }, Arrangement.spacedBy(12.dp), Alignment.Top) {
                val steppers = !typing && !short
                if (tracking.hasDistance) {
                    Dial(draft.distance, tr("Distance in kilometres, set $label", "Dystans w kilometrach, seria $label"), "km", KeyboardType.Decimal, false, steppers, "0.1", 0.1, ::log, { change(draft.copy(distance = it.decimalOnly())) }) { delta ->
                        change(draft.copy(distance = trimNumber(((parseDecimal(draft.distance) ?: 0.0) + delta).coerceAtLeast(0.0))))
                    }
                }
                if (tracking.hasWeight) {
                    Dial(draft.weight, tr("Weight in ${unit.label}, set $label", "Ciężar w ${unit.label}, seria $label"), if (tracking.isBodyweight) "+${unit.label}" else unit.label, KeyboardType.Decimal, false, steppers, trimNumber(unit.step), unit.step, ::log, { change(draft.copy(weight = it.decimalOnly())) }) { delta ->
                        val next = ((parseDecimal(draft.weight) ?: 0.0) + delta).coerceAtLeast(0.0)
                        change(draft.copy(weight = if (next == 0.0 && tracking.isBodyweight) "" else trimNumber(next)))
                    }
                }
                if (tracking.hasReps) {
                    Dial(draft.reps, tr("Repetitions, set $label", "Powtórzenia, seria $label"), tr("reps", "powt."), KeyboardType.Number, true, steppers, "1", 1.0, ::log, { change(draft.copy(reps = it.filter(Char::isDigit).take(4))) }) { delta ->
                        change(draft.copy(reps = ((draft.reps.toIntOrNull() ?: 0) + delta.toInt()).coerceIn(0, 9999).toString()))
                    }
                }
                if (tracking.hasDuration) {
                    if (stopwatch != null) StopwatchFace(stopwatch)
                    else Dial(draft.time, tr("Time, set $label", "Czas, seria $label"), null, KeyboardType.Number, true, steppers, "5 s", 5.0, ::log, { change(draft.copy(time = clockFromDigits(it))) }) { delta ->
                        change(draft.copy(time = formatClock(((parseClock(draft.time) ?: 0) + delta.toInt()).coerceAtLeast(0))))
                    }
                }
                if (wide) Row(Modifier.weight(1.4f), Arrangement.spacedBy(8.dp)) { actions() }
            }
            if (!wide) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

@Composable
private fun RowScope.Actions(set: SetEntity, timed: Boolean, stopwatch: Long?, loggable: Boolean, onUndo: () -> Unit, onStart: () -> Unit, onStop: () -> Unit, onLog: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val size = Modifier.weight(1f).heightIn(min = 56.dp)
    @Composable
    fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    when {
        set.isCompleted -> {
            OutlinedButton(onUndo, size, shape = shape) { Label(tr("Not done", "Cofnij")) }
            Button(onLog, size, shape = shape) { Label(tr("Keep", "Gotowe")) }
        }
        stopwatch != null -> Button(onStop, size, shape = shape) { Label(tr("Stop and log", "Zatrzymaj i zapisz")) }
        else -> {
            if (timed) OutlinedButton(onStart, size, shape = shape) { Label(tr("Start timer", "Włącz stoper")) }
            Button(onLog, size, enabled = loggable, shape = shape) { Label(tr("Log set", "Zapisz serię")) }
        }
    }
}

/** A large value with a minus and a plus under it. The buttons step aside for the keyboard. */
@Composable
private fun RowScope.Dial(
    text: String,
    description: String,
    unit: String?,
    keyboard: KeyboardType,
    isLast: Boolean,
    steppers: Boolean,
    stepText: String,
    step: Double,
    onSubmit: () -> Unit,
    onChange: (String) -> Unit,
    onStep: (Double) -> Unit,
) = Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
    NumberField(text, description, keyboard, isLast, Numerals.large, 56.dp, onSubmit, Modifier.fillMaxWidth(), unit, MaterialTheme.colorScheme.surfaceContainerHighest, onChange)
    if (steppers) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Step("−$stepText", description) { onStep(-step) }
            Step("+$stepText", description) { onStep(step) }
        }
    }
}

@Composable
private fun RowScope.Step(text: String, field: String, onClick: () -> Unit) = FilledTonalButton(
    onClick, Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "$text, $field" },
    shape = MaterialTheme.shapes.small,
    contentPadding = PaddingValues(horizontal = 4.dp),
    colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface),
) { Text(text, style = Numerals.body, maxLines = 1) }

@Composable
private fun RowScope.StopwatchFace(start: Long) {
    val seconds by produceState(0, start) {
        while (true) {
            val passed = SystemClock.elapsedRealtime() - start
            value = (passed / 1000).toInt()
            delay(1000 - passed % 1000)
        }
    }
    Text(
        formatClock(seconds), Modifier.weight(1f).heightIn(min = 60.dp).semantics { contentDescription = tr("$seconds seconds", "$seconds s") },
        style = Numerals.hero, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, maxLines = 1,
    )
}

/** Shown when no set is open: what to do next instead of an empty bar. */
@Composable
internal fun ColumnScope.ConsoleNote(title: String, body: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>? = null) {
    Column(Modifier.padding(horizontal = GUTTER).padding(top = 12.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(Modifier.padding(horizontal = GUTTER), Arrangement.spacedBy(8.dp)) {
        val size = Modifier.weight(1f).heightIn(min = 56.dp)
        secondary?.let { (text, action) -> OutlinedButton(action, size, shape = MaterialTheme.shapes.small) { Text(text, textAlign = TextAlign.Center) } }
        Button(primary.second, size, shape = MaterialTheme.shapes.small) { Text(primary.first, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
    }
}
