package com.konradmalinowski.gymtracker.ui.workout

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals

private val LABEL_WIDTH = 52.dp

@Composable
fun SetTableHead(tracking: TrackingType) {
    val unit = LocalSettings.current.weightUnit
    @Composable
    fun RowScope.Head(text: String) =
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Row(
        Modifier.fillMaxWidth().padding(start = GUTTER, end = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(tr("Set", "Seria"), Modifier.width(LABEL_WIDTH), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (tracking.hasDistance) Head("km")
        if (tracking.hasWeight) Head(if (tracking.isBodyweight) "+${unit.label}" else unit.label)
        if (tracking.hasReps) Head(tr("Reps", "Powt."))
        if (tracking.hasDuration) Head(tr("Time", "Czas"))
        Box(Modifier.width(48.dp))
    }
}

/** One editable line of a finished workout. Its sets are always done, so there is nothing to tick. */
@Composable
fun SetRow(set: SetEntity, label: String, tracking: TrackingType, onValues: (SetValues) -> Unit, onOptions: () -> Unit, modifier: Modifier = Modifier) {
    val unit = LocalSettings.current.weightUnit
    val focusManager = LocalFocusManager.current
    var draft by remember(set.id, unit) { mutableStateOf(draftOf(set.values, unit)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(set, focused, unit) { if (!focused) draft = draftOf(set.values, unit) }

    fun change(next: Draft) {
        draft = next
        onValues(next.applyTo(set.values, unit))
    }

    Column(modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }) {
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
                val note = set.typeNote()
                if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            val lastField = when {
                tracking.hasDuration -> 3
                tracking.hasReps -> 2
                else -> 1
            }
            val submit = { focusManager.clearFocus() }
            if (tracking.hasDistance) Cell(draft.distance, tr("Distance in kilometres, set $label", "Dystans w kilometrach, seria $label"), KeyboardType.Decimal, false, submit) { change(draft.copy(distance = it.decimalOnly())) }
            if (tracking.hasWeight) Cell(draft.weight, tr("Weight in ${unit.label}, set $label", "Ciężar w ${unit.label}, seria $label"), KeyboardType.Decimal, lastField == 1, submit) { change(draft.copy(weight = it.decimalOnly())) }
            if (tracking.hasReps) Cell(draft.reps, tr("Repetitions, set $label", "Powtórzenia, seria $label"), KeyboardType.Number, lastField == 2, submit) { change(draft.copy(reps = it.filter(Char::isDigit).take(4))) }
            if (tracking.hasDuration) Cell(draft.time, tr("Time, set $label", "Czas, seria $label"), KeyboardType.Number, true, submit) { change(draft.copy(time = clockFromDigits(it))) }
            IconButton(onOptions) { Icon(Icons.Outlined.MoreVert, tr("Options for set $label", "Opcje serii $label"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (!set.note.isNullOrEmpty()) {
            Text(set.note, Modifier.padding(start = GUTTER + LABEL_WIDTH + 6.dp, end = GUTTER, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** "Warm-up @8": what sets this one apart from a plain working set. */
internal fun SetEntity.typeNote() = listOfNotNull(type.shortLabel(), rpe?.let { "@${trimNumber(it, 1)}" }).joinToString(" ").ifEmpty { null }

@Composable
private fun RowScope.Cell(text: String, description: String, keyboard: KeyboardType, isLast: Boolean, onSubmit: () -> Unit, onChange: (String) -> Unit) =
    NumberField(text, description, keyboard, isLast, Numerals.medium, 44.dp, onSubmit, Modifier.weight(1f), onChange = onChange)

/** A number to type over: focusing it selects everything. */
@Composable
internal fun NumberField(
    text: String,
    description: String,
    keyboard: KeyboardType,
    isLast: Boolean,
    style: TextStyle,
    height: Dp,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    unit: String? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    onChange: (String) -> Unit,
) {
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
        modifier = modifier.semantics { contentDescription = description },
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = if (isLast) ImeAction.Done else ImeAction.Next),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        interactionSource = interaction,
        decorationBox = { inner ->
            Box(Modifier.heightIn(min = height + 4.dp).padding(vertical = 2.dp), Alignment.Center) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = height)
                        .background(container, MaterialTheme.shapes.extraSmall)
                        .border(
                            if (focused) 2.dp else 0.dp,
                            if (focused) MaterialTheme.colorScheme.primary else container,
                            MaterialTheme.shapes.extraSmall,
                        )
                        .padding(horizontal = 6.dp),
                    Arrangement.Center, Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f, fill = unit == null), Alignment.Center) { inner() }
                    if (unit != null) Text(unit, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        },
    )
}
