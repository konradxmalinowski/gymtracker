package com.konradmalinowski.gymtracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.settings.REST_RANGE
import com.konradmalinowski.gymtracker.domain.APP_LOCALE
import com.konradmalinowski.gymtracker.domain.WEEKDAY_TINY
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.hasDay
import com.konradmalinowski.gymtracker.domain.parseClock
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.toggleDay
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.TextStyle

fun Modifier.toggle(checked: Boolean, enabled: Boolean, role: Role, onChange: (Boolean) -> Unit) = toggleable(checked, enabled, role, onValueChange = onChange)

val decimalKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
val sentenceKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    help: String? = null,
    suffix: String? = null,
    placeholder: String? = null,
    keyboard: KeyboardOptions = sentenceKeyboard,
    lines: Int = 1,
) = OutlinedTextField(
    value, onChange, modifier.fillMaxWidth(),
    label = { Text(label) },
    isError = error != null,
    supportingText = (error ?: help)?.let { { Text(it) } },
    suffix = suffix?.let { { Text(it) } },
    placeholder = placeholder?.let { { Text(it) } },
    keyboardOptions = keyboard,
    singleLine = lines == 1,
    minLines = lines,
)

/** One text value, opened with the keyboard up. An empty value is refused unless [optional]. */
@Composable
fun TextDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    confirm: String = tr("Save", "Zapisz"),
    optional: Boolean = false,
    lines: Int = 1,
    keyboard: KeyboardOptions = sentenceKeyboard,
    help: String? = null,
    validate: (String) -> String? = { null },
    onSave: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val problem = if (!optional && text.isBlank()) tr("Enter a value", "Podaj wartość") else validate(text)
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Field(text, { text = it }, label, Modifier.focusRequester(focus), problem.takeIf { tried }, help, keyboard = keyboard, lines = lines)
        },
        confirmButton = {
            TextButton({
                tried = true
                if (problem == null) {
                    onDismiss()
                    onSave(text)
                }
            }) { Text(confirm) }
        },
        dismissButton = { TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Chips(options: List<T>, isSelected: (T) -> Boolean, label: (T) -> String, modifier: Modifier = Modifier, onClick: (T) -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(isSelected(it), { onClick(it) }, { Text(label(it)) }) }
    }

@Composable
fun WeekdayPicker(mask: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) = MultiChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
    DayOfWeek.entries.forEachIndexed { index, day ->
        val name = day.getDisplayName(TextStyle.FULL, APP_LOCALE)
        SegmentedButton(
            checked = mask.hasDay(day),
            onCheckedChange = { onChange(mask.toggleDay(index)) },
            shape = SegmentedButtonDefaults.itemShape(index, 7, MaterialTheme.shapes.small),
            icon = {},
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            modifier = Modifier.semantics { contentDescription = name },
        ) { Text(WEEKDAY_TINY[index], Modifier.clearAndSetSemantics {}, maxLines = 1) }
    }
}

@Composable
fun Stepper(value: String, label: String, onStep: (Int) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onStep(-1) }) { Icon(Icons.Outlined.Remove, tr("Decrease $label", "Zmniejsz: $label")) }
        Text(value, Modifier.widthIn(min = 56.dp), style = Numerals.body, textAlign = TextAlign.Center)
        IconButton({ onStep(1) }) { Icon(Icons.Outlined.Add, tr("Increase $label", "Zwiększ: $label")) }
    }

@Composable
fun StepperEntry(title: String, value: String, supporting: String? = null, onStep: (Int) -> Unit) =
    Entry(title, supporting = supporting, trailing = { Stepper(value, title.lowercase(), onStep) })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, max: LocalDate? = LocalDate.now(), onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = max == null || Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= max
            override fun isSelectableYear(year: Int) = max == null || year <= max.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Column(Modifier.padding(top = 8.dp)) { TimePicker(state) } },
        confirmButton = {
            TextButton({
                onPick(LocalTime.of(state.hour, state.minute))
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) } },
    )
}

private val REST_PRESETS = listOf(30, 60, 90, 120, 180, 240, 300)

/** Null means "use the default". Leave [clearLabel] null where a value is required. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestDialog(initial: Int?, onDismiss: () -> Unit, clearLabel: String? = tr("Use default", "Użyj domyślnego"), onSave: (Int?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial?.let(::formatClock).orEmpty()) }
    val seconds = parseClock(text)
    val valid = seconds != null && seconds in REST_RANGE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Rest time", "Czas przerwy")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Chips(REST_PRESETS, { it == seconds }, ::formatClock) { text = formatClock(it) }
                Field(
                    text, { text = it }, tr("Minutes and seconds", "Minuty i sekundy"), placeholder = "1:30",
                    error = tr("Between 0:05 and 30:00", "Od 0:05 do 30:00").takeIf { text.isNotEmpty() && !valid },
                )
            }
        },
        confirmButton = {
            TextButton({
                onSave(seconds)
                onDismiss()
            }, enabled = valid) { Text(tr("Save", "Zapisz")) }
        },
        dismissButton = {
            Row {
                if (clearLabel != null && initial != null) TextButton({
                    onSave(null)
                    onDismiss()
                }) { Text(clearLabel) }
                TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) }
            }
        },
    )
}

/** Asks for one positive number, with a way to remove a value set earlier. */
@Composable
fun ValueDialog(
    title: String, label: String, initial: String, suffix: String?, max: Double, help: String, onRemove: (() -> Unit)?, onDismiss: () -> Unit, onSave: (Double) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val value = parseDecimal(text)?.takeIf { it > 0 && it <= max }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Field(
                text, { text = it }, label, suffix = suffix, help = help, keyboard = decimalKeyboard,
                error = tr("Enter a number up to ${trimNumber(max, 0)}", "Podaj liczbę do ${trimNumber(max, 0)}").takeIf { text.isNotEmpty() && value == null },
            )
        },
        confirmButton = {
            TextButton({
                onDismiss()
                onSave(value!!)
            }, enabled = value != null) { Text(tr("Save", "Zapisz")) }
        },
        dismissButton = {
            if (onRemove != null) {
                TextButton({
                    onDismiss()
                    onRemove()
                }) { Text(tr("Remove goal", "Usuń cel")) }
            }
            TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) }
        },
    )
}
