package com.konradmalinowski.gymtracker.ui.progress

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.konradmalinowski.gymtracker.data.db.BodyMetricEntity
import com.konradmalinowski.gymtracker.data.repo.BodyRepository
import com.konradmalinowski.gymtracker.data.repo.TargetRepository
import com.konradmalinowski.gymtracker.data.transfer.rows
import com.konradmalinowski.gymtracker.domain.Metric
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import com.konradmalinowski.gymtracker.ui.components.ChartPoint
import com.konradmalinowski.gymtracker.ui.components.DateDialog
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Legend
import com.konradmalinowski.gymtracker.ui.components.LineChart
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.ValueDialog
import com.konradmalinowski.gymtracker.ui.components.YearHeatmap
import com.konradmalinowski.gymtracker.ui.components.decimalKeyboard
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.gym
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MetricViewModel @Inject constructor(handle: SavedStateHandle, private val repo: BodyRepository, private val targets: TargetRepository, private val messenger: Messenger) : ViewModel() {
    val metric = Metric.of(checkNotNull(handle["metric"])) ?: Metric.BODY_WEIGHT
    val rows = repo.metrics.map { rows -> rows.filter { it.metric == metric.key } }.asState()

    val goal = targets.forMetric(metric).map { it?.value }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setGoal(value: Double?) = messenger.run { targets.setForMetric(metric, value) }
    fun save(existing: BodyMetricEntity?, value: Double, date: LocalDate, note: String) = messenger.run { repo.saveMetric(existing, metric, value, date, note) }
    fun delete(id: String) = messenger.run {
        repo.setMetricDeleted(id, true)
        messenger.undo(tr("Entry deleted", "Wpis usunięty")) { repo.setMetricDeleted(id, false) }
    }
}

@Composable
fun MetricScreen(vm: MetricViewModel, onBack: () -> Unit) {
    val state by vm.rows.collectAsStateWithLifecycle()
    val goal by vm.goal.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    val metric = vm.metric
    var settingGoal by rememberSaveable { mutableStateOf(false) }
    fun show(value: Double) = metric.format(value, settings.weightUnit, settings.lengthUnit)
    // "new" adds an entry, any other value is the id being edited.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Page(metric.label, onBack, actions = {
        IconButton({ editing = "new" }) { Icon(Icons.Outlined.Add, tr("Add entry", "Dodaj wpis")) }
        OverflowMenu(listOf(MenuAction(if (goal == null) tr("Set a goal", "Ustaw cel") else tr("Change goal", "Zmień cel")) { settingGoal = true }))
    }) { padding ->
        val rows = state ?: return@Page Loading()
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (rows.isEmpty()) {
                item {
                    Empty(tr("Nothing logged yet", "Nic jeszcze nie zapisano"), tr("Add the first entry. From the second one on you get a trend line.", "Dodaj pierwszy wpis. Od drugiego pojawi się wykres.")) {
                        Button({ editing = "new" }, shape = MaterialTheme.shapes.small) { Text(tr("Add entry", "Dodaj wpis")) }
                    }
                }
            } else {
                item(key = "chart") {
                    val points = remember(rows) { rows.asReversed().map { ChartPoint(LocalDate.parse(it.localDate), it.value) } }
                    LineChart(points, ::show, metric.label, Modifier.padding(top = 8.dp), goal)
                    goal?.let { Hint(goalText(it, rows, ::show)) }
                }
                if (metric == Metric.SLEEP) item(key = "sleep") { SleepYear(rows) }
                item(key = "title") { Section(tr("Entries", "Wpisy")) }
                itemsIndexed(rows, key = { _, row -> row.id }) { i, row ->
                    Column(Modifier.animateItem()) {
                        val change = rows.getOrNull(i + 1)?.let { metric.change(row.value - it.value, settings.weightUnit, settings.lengthUnit) }
                        Entry(
                            show(row.value), supporting = listOfNotNull(listOfNotNull(LocalDate.parse(row.localDate).relative(), change).joinToString(", "), row.note).joinToString("\n"),
                            onClick = { editing = row.id }, onClickLabel = tr("Edit entry", "Edytuj wpis"),
                            trailing = { IconButton({ vm.delete(row.id) }) { Icon(Icons.Outlined.Delete, tr("Delete ${show(row.value)}", "Usuń ${show(row.value)}")) } },
                        )
                        Rule(GUTTER)
                    }
                }
            }
        }
    }
    if (settingGoal) {
        ValueDialog(
            tr("Goal", "Cel"), metric.label, goal?.let { trimNumber(metric.toDisplay(it, settings.weightUnit, settings.lengthUnit), 1) }.orEmpty(),
            metric.unit(settings.weightUnit, settings.lengthUnit), metric.toDisplay(metric.max, settings.weightUnit, settings.lengthUnit),
            tr("Shown as a line on the chart.", "Pojawi się jako linia na wykresie."), if (goal == null) null else ({ vm.setGoal(null) }), { settingGoal = false },
        ) { vm.setGoal(metric.toStored(it, settings.weightUnit, settings.lengthUnit)) }
    }
    editing?.let { id ->
        val row = state?.firstOrNull { it.id == id }
        if (row != null || id == "new") EntrySheet(metric, row, { editing = null }) { value, date, note -> vm.save(row, value, date, note) }
    }
}

/** The goal can lie above or below the first entry, so reaching it depends on the side it is approached from. */
private fun goalText(goal: Double, rows: List<BodyMetricEntity>, show: (Double) -> String): String {
    val start = rows.last().value
    val latest = rows.first().value
    val reached = if (goal >= start) latest >= goal else latest <= goal
    return if (reached) tr("Goal reached: ${show(goal)}.", "Cel osiągnięty: ${show(goal)}.")
    else tr("Goal ${show(goal)}, ${show(kotlin.math.abs(goal - latest))} to go.", "Cel ${show(goal)}, brakuje ${show(kotlin.math.abs(goal - latest))}.")
}

@Composable
private fun EntrySheet(metric: Metric, row: BodyMetricEntity?, onDismiss: () -> Unit, onSave: (Double, LocalDate, String) -> Unit) {
    val settings = LocalSettings.current
    var text by rememberSaveable { mutableStateOf(row?.let { trimNumber(metric.toDisplay(it.value, settings.weightUnit, settings.lengthUnit), 1) }.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(row?.localDate?.let(LocalDate::parse) ?: LocalDate.now()) }
    var note by rememberSaveable { mutableStateOf(row?.note.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val stored = parseDecimal(text)?.let { metric.toStored(it, settings.weightUnit, settings.lengthUnit) }
    val valid = stored != null && stored > 0 && stored <= metric.max
    val unit = metric.unit(settings.weightUnit, settings.lengthUnit)
    Sheet(if (row == null) tr("Add ${metric.label.lowercase()}", "Dodaj: ${metric.label.lowercase()}") else tr("Edit entry", "Edytuj wpis"), onDismiss) {
        val inset = Modifier.padding(horizontal = GUTTER, vertical = 4.dp)
        Field(
            text, { text = it }, metric.label, inset, suffix = unit, keyboard = decimalKeyboard,
            error = tr("Enter a number up to ${metric.format(metric.max, settings.weightUnit, settings.lengthUnit)}", "Podaj liczbę do ${metric.format(metric.max, settings.weightUnit, settings.lengthUnit)}").takeIf { text.isNotEmpty() && !valid },
        )
        Entry(tr("Date", "Data"), onClick = { picking = true }, trailing = { Text(date.relative(), style = MaterialTheme.typography.bodyLarge) })
        Field(note, { note = it }, tr("Note (optional)", "Notatka (opcjonalnie)"), inset)
        Button(
            {
                // Untouched text must not overwrite the stored value with its rounded display.
                val same = row != null && text == trimNumber(metric.toDisplay(row.value, settings.weightUnit, settings.lengthUnit), 1)
                onSave(if (same) row.value else stored!!, date, note)
                onDismiss()
            },
            Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 8.dp).heightIn(min = 48.dp), enabled = valid, shape = MaterialTheme.shapes.small,
        ) { Text(tr("Save", "Zapisz")) }
    }
    if (picking) DateDialog(date, { picking = false }) { date = it }
}

@Composable
private fun SleepYear(rows: List<BodyMetricEntity>) {
    val hours = remember(rows) { rows.groupBy { LocalDate.parse(it.localDate) }.mapValues { (_, list) -> list.first().value } }
    val series = MaterialTheme.gym.series
    Section(tr("Sleep over the year", "Sen w ciągu roku"))
    YearHeatmap(LocalDate.now(), tr("${count(hours.size, Noun.NIGHT)} logged in the past year", "Ostatni rok, zapisane: ${count(hours.size, Noun.NIGHT)}")) { day ->
        hours[day]?.let { if (it < 6) series[0] else if (it < 8) series[1] else series[3] }
    }
    Legend(listOf(series[0] to tr("Under 6 h", "Poniżej 6 h"), series[1] to "6-8 h", series[3] to tr("8 h or more", "8 h lub więcej")))
}
