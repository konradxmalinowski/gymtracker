package com.konradmalinowski.gymtracker.ui.workout

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.db.WorkingSetView
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.AppLanguage
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.parseClock
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import kotlinx.coroutines.delay

private val LABEL_WIDTH = 52.dp
private const val LAST_WEIGHT = 1.15f

/** What the fields of one set currently show. */
private data class Draft(val weight: String, val reps: String, val time: String, val distance: String)

private fun draftOf(v: SetValues, unit: WeightUnit) = Draft(
    weight = v.weightKg?.let(unit::number).orEmpty(),
    reps = v.reps?.toString().orEmpty(),
    time = v.durationSeconds?.let(::formatClock).orEmpty(),
    distance = v.distanceM?.let { trimNumber(it / 1000) }.orEmpty(),
)

/** Untouched fields keep the stored value, so showing 100 kg as 220.5 lb never rewrites it. */
private fun Draft.applyTo(v: SetValues, unit: WeightUnit): SetValues {
    val shown = draftOf(v, unit)
    return v.copy(
        weightKg = if (weight == shown.weight) v.weightKg else parseDecimal(weight)?.let(unit::toKg),
        reps = if (reps == shown.reps) v.reps else reps.toIntOrNull(),
        durationSeconds = if (time == shown.time) v.durationSeconds else parseClock(time),
        distanceM = if (distance == shown.distance) v.distanceM else parseDecimal(distance)?.let { it * 1000 },
    )
}

/** Digits fill in from the right, like a microwave timer: 130 becomes 1:30. */
internal fun clockFromDigits(input: String): String {
    val digits = input.filter { it.isDigit() }.trimStart('0').take(5)
    if (digits.isEmpty()) return ""
    val seconds = digits.takeLast(2).padStart(2, '0')
    val minutes = digits.dropLast(2)
    return if (minutes.length > 2) "${minutes.dropLast(2)}:${minutes.takeLast(2)}:$seconds" else "${minutes.ifEmpty { "0" }}:$seconds"
}

@Composable
fun SetTableHead(tracking: TrackingType, live: Boolean) {
    val unit = LocalSettings.current.weightUnit
    @Composable
    fun RowScope.Head(text: String, weight: Float = 1f, align: TextAlign = TextAlign.Center) =
        Text(text, Modifier.weight(weight), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align)
    Row(
        Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(tr("Set", "Seria"), Modifier.width(LABEL_WIDTH), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (live) Head(tr("Last time", "Ostatnio"), LAST_WEIGHT, TextAlign.Start)
        if (tracking.hasDistance) Head("km")
        if (tracking.hasWeight) Head(if (tracking.isBodyweight) "+${unit.label}" else unit.label)
        if (tracking.hasReps) Head(tr("Reps", "Powtórzenia"))
        if (tracking.hasDuration) Head(tr("Time", "Czas"))
        if (live && tracking.hasStopwatch) Box(Modifier.width(48.dp))
        Box(Modifier.width(48.dp))
    }
}

/**
 * One line of the logbook. [live] rows have a tick; rows of a finished workout are always done and only editable.
 */
@Composable
fun SetRow(
    set: SetEntity,
    label: String,
    tracking: TrackingType,
    last: WorkingSetView?,
    live: Boolean,
    onValues: (SetValues) -> Unit,
    onComplete: (SetValues) -> Unit,
    onUncomplete: () -> Unit,
    stopwatch: Long? = null,
    onStart: () -> Unit = {},
    onStop: (SetValues) -> Unit = {},
    onOptions: () -> Unit,
    onPlates: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unit = LocalSettings.current.weightUnit
    val focusManager = LocalFocusManager.current
    var draft by remember(set.id, unit) { mutableStateOf(draftOf(set.values, unit)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(set, focused, unit) { if (!focused) draft = draftOf(set.values, unit) }

    val done = set.isCompleted && live
    val background by animateColorAsState(if (done) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface, label = "row")
    val type = set.type
    val values = draft.applyTo(set.values, unit)
    val loggable = (!tracking.hasReps || (values.reps ?: 0) > 0) &&
        (!tracking.hasDuration || tracking.hasDistance || (values.durationSeconds ?: 0) > 0) &&
        (!tracking.hasDistance || (values.distanceM ?: 0.0) > 0 || (values.durationSeconds ?: 0) > 0)

    fun change(next: Draft) {
        draft = next
        onValues(next.applyTo(set.values, unit))
    }

    fun toggle() {
        focusManager.clearFocus()
        if (set.isCompleted) onUncomplete() else if (loggable) onComplete(values)
    }

    Column(modifier.fillMaxWidth().background(background).onFocusChanged { focused = it.hasFocus }) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = GUTTER, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.width(LABEL_WIDTH).heightIn(min = 48.dp).clickable(onClickLabel = tr("Set options", "Opcje serii"), onClick = onOptions),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(label, style = Numerals.body)
                val note = listOfNotNull(type.shortLabel(), set.rpe?.let { "@${trimNumber(it, 1)}" }).joinToString(" ")
                if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (live) {
                Text(
                    last?.let { shortSet(it.values, tracking, unit) } ?: "",
                    Modifier.weight(LAST_WEIGHT), style = Numerals.small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val lastField = when {
                tracking.hasDuration -> 3
                tracking.hasReps -> 2
                else -> 1
            }
            val submit = { if (live && !set.isCompleted) toggle() else focusManager.clearFocus() }
            if (tracking.hasDistance) Cell(draft.distance, tr("Distance in kilometres, set $label", "Dystans w kilometrach, seria $label"), KeyboardType.Decimal, false, submit) { change(draft.copy(distance = it.decimalOnly())) }
            if (tracking.hasWeight) Cell(draft.weight, tr("Weight in ${unit.label}, set $label", "Ciężar w ${unit.label}, seria $label"), KeyboardType.Decimal, lastField == 1, submit) { change(draft.copy(weight = it.decimalOnly())) }
            if (tracking.hasReps) Cell(draft.reps, tr("Repetitions, set $label", "Powtórzenia, seria $label"), KeyboardType.Number, lastField == 2, submit) { change(draft.copy(reps = it.filter(Char::isDigit).take(4))) }
            if (tracking.hasDuration && stopwatch != null) StopwatchFace(stopwatch)
            else if (tracking.hasDuration) Cell(draft.time, tr("Time, set $label", "Czas, seria $label"), KeyboardType.Number, true, submit) { change(draft.copy(time = clockFromDigits(it))) }
            if (live && tracking.hasStopwatch) {
                if (set.isCompleted) Box(Modifier.width(48.dp))
                else FilledTonalIconButton({
                    focusManager.clearFocus()
                    if (stopwatch == null) onStart() else onStop(values)
                }, Modifier.size(48.dp).padding(4.dp), shape = MaterialTheme.shapes.small) {
                    if (stopwatch == null) Icon(Icons.Outlined.PlayArrow, tr("Start timing set $label", "Włącz stoper, seria $label"))
                    else Icon(Icons.Outlined.Stop, tr("Stop and save set $label", "Zatrzymaj i zapisz serię $label"))
                }
            }
            if (live) {
                IconToggleButton(
                    checked = set.isCompleted, onCheckedChange = { toggle() }, enabled = set.isCompleted || loggable,
                    colors = IconButtonDefaults.iconToggleButtonColors(),
                    modifier = Modifier.size(48.dp).semantics {
                        contentDescription = tr("Set $label done", "Seria $label zrobiona")
                        stateDescription = if (set.isCompleted) tr("Done", "Zrobione") else tr("Not done", "Niezrobiona")
                    },
                ) {
                    val color = if (set.isCompleted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surface
                    val edge = if (set.isCompleted) color else if (loggable) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
                    Box(
                        Modifier.size(28.dp).background(color, MaterialTheme.shapes.extraSmall).border(2.dp, edge, MaterialTheme.shapes.extraSmall),
                        Alignment.Center,
                    ) { if (set.isCompleted) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onTertiary) }
                }
            } else {
                IconButton(onOptions) { Icon(Icons.Outlined.MoreVert, tr("Options for set $label", "Opcje serii $label"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (!set.note.isNullOrEmpty()) {
            Text(set.note, Modifier.padding(start = GUTTER + LABEL_WIDTH + 6.dp, end = GUTTER, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
        AnimatedVisibility(focused && live && tracking.hasReps && tracking.hasWeight, enter = expandVertically(), exit = shrinkVertically()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                fun weightBy(delta: Double) {
                    val now = parseDecimal(draft.weight) ?: 0.0
                    val next = (now + delta).coerceAtLeast(0.0)
                    change(draft.copy(weight = if (next == 0.0 && tracking.isBodyweight) "" else trimNumber(next)))
                }
                Nudge("−${trimNumber(unit.step)} ${unit.label}") { weightBy(-unit.step) }
                Nudge("+${trimNumber(unit.step)} ${unit.label}") { weightBy(unit.step) }
                if (!tracking.isBodyweight) TextButton({ onPlates(values.weightKg) }) { Text(tr("Plates", "Talerze")) }
            }
        }
    }
}

/** Timing makes sense for holds. Runs and rides are read off the machine. */
private val TrackingType.hasStopwatch get() = hasDuration && !hasDistance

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
        formatClock(seconds), Modifier.weight(1f).semantics { contentDescription = tr("$seconds seconds", "$seconds s") },
        style = Numerals.medium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
    )
}

@Composable
private fun RowScope.Nudge(text: String, onClick: () -> Unit) =
    OutlinedButton(onClick, Modifier.weight(1f), shape = MaterialTheme.shapes.small) { Text(text, style = Numerals.small, maxLines = 1) }

private fun String.decimalOnly(): String {
    val text = filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').take(7)
    val dot = text.indexOf('.')
    val clean = if (dot < 0) text else text.take(dot + 1) + text.drop(dot + 1).replace(".", "")
    return if (AppLanguage.polish) clean.replace('.', ',') else clean
}

private fun SetType.shortLabel() = when (this) {
    SetType.NORMAL -> null
    SetType.WARMUP -> tr("Warm-up", "Rozgrz.")
    SetType.DROP -> tr("Drop", "Drop")
    SetType.FAILURE -> tr("Failure", "Upadek")
    SetType.ASSISTED -> tr("Assist", "Asek.")
    SetType.PARTIAL -> tr("Partial", "Część.")
}

private fun shortSet(v: SetValues, tracking: TrackingType, unit: WeightUnit) =
    if (tracking == TrackingType.WEIGHT_REPS && v.weightKg != null) "${unit.number(v.weightKg)} × ${v.reps ?: 0}" else describeSet(v, tracking, unit)

@Composable
private fun RowScope.Cell(text: String, description: String, keyboard: KeyboardType, isLast: Boolean, onSubmit: () -> Unit, onChange: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(text)) }
    if (field.text != text) field = TextFieldValue(text, TextRange(text.length))
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Focus arrives before the tap places its cursor, so select everything one frame later: typing then replaces the old number.
    LaunchedEffect(focused) { if (focused) field = field.copy(selection = TextRange(0, field.text.length)) }
    BasicTextField(
        value = field,
        onValueChange = {
            val changed = it.text != field.text
            field = it
            if (changed) onChange(it.text)
        },
        modifier = Modifier.weight(1f).semantics { contentDescription = description },
        textStyle = Numerals.medium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = if (isLast) ImeAction.Done else ImeAction.Next),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        interactionSource = interaction,
        decorationBox = { inner ->
            Box(Modifier.height(48.dp).padding(vertical = 2.dp), Alignment.Center) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraSmall)
                        .border(
                            if (focused) 2.dp else 0.dp,
                            if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.shapes.extraSmall,
                        ),
                    Alignment.Center,
                ) { inner() }
            }
        },
    )
}
