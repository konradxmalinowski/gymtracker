package com.konradmalinowski.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.SessionRow
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.formatDuration
import com.konradmalinowski.gymtracker.domain.long
import com.konradmalinowski.gymtracker.domain.monthAndYear
import com.konradmalinowski.gymtracker.domain.sentenceCase
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.DateBar
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Figure
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MonthGrid
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.SessionEntry
import com.konradmalinowski.gymtracker.ui.components.ShareImageSheet
import com.konradmalinowski.gymtracker.ui.components.shareFile
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.gym
import java.time.LocalDate
import kotlinx.coroutines.flow.map

@Composable
internal fun HistoryList(vm: HistoryViewModel, padding: PaddingValues, openSession: (String) -> Unit) {
    val rows = vm.history.collectAsStateWithLifecycle().value ?: return Loading()
    val today = LocalDate.now()
    var month by rememberSaveable { mutableStateOf(today.withDayOfMonth(1)) }
    var day by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val byDate = remember(rows) { rows.groupBy { LocalDate.parse(it.session.localDate) } }
    val trained = MaterialTheme.colorScheme.tertiaryContainer
    var sharing by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    LazyColumn(contentPadding = padding) {
        item(key = "calendar") {
            DateBar(month.monthAndYear(), { month = month.minusMonths(1); day = null }, { month = month.plusMonths(1); day = null }, month.plusMonths(1) <= today)
            MonthGrid(
                month, today, day,
                { tr("${it.long()}, ${byDate[it]?.let { rows -> count(rows.size, Noun.WORKOUT) } ?: "no workout"}", "${it.long()}, ${byDate[it]?.let { rows -> count(rows.size, Noun.WORKOUT) } ?: "brak treningu"}") },
                { if (it in byDate) trained else null },
            ) { day = if (day == it) null else it }
        }
        val chosen = day
        if (chosen != null) {
            item(key = "day") { Section(chosen.long()) { TextButton({ day = null }) { Text(tr("Show all", "Pokaż wszystkie")) } } }
            val found = byDate[chosen].orEmpty()
            itemsIndexed(found, key = { _, row -> row.session.id }) { index, row ->
                if (index > 0) Rule(GUTTER)
                SessionEntry(row, today) { openSession(row.session.id) }
            }
            if (found.isEmpty()) {
                item(key = "none") {
                    Empty(tr("No workout on this day", "Brak treningu w tym dniu"), tr("Forgot to log it? Add it now, records are worked out again in the right order.", "Nie został zapisany? Dodaj go teraz, rekordy przeliczą się w dobrej kolejności.")) {
                        OutlinedButton({ vm.logPast(chosen, openSession) }, shape = MaterialTheme.shapes.small) { Text(tr("Log a workout", "Zapisz trening")) }
                    }
                }
            }
        } else if (rows.isEmpty()) {
            item(key = "empty") { Empty(tr("No workouts yet", "Nie masz jeszcze treningów"), tr("Finished workouts are listed here. Tap a day to log one you did earlier.", "Tu znajdziesz zakończone treningi. Dotknij dnia, aby zapisać dawniejszy.")) }
        } else {
            byDate.entries.groupBy { it.key.withDayOfMonth(1) }.forEach { (start, days) ->
                val sessions = days.flatMap { it.value }
                item(key = "month-$start") { Section("${start.monthAndYear()}, ${count(sessions.size, Noun.WORKOUT)}") { IconButton({ sharing = start }) { Icon(Icons.Outlined.Share, tr("Summary of ${start.monthAndYear()}", "Podsumowanie: ${start.monthAndYear()}")) } } }
                itemsIndexed(sessions, key = { _, row -> row.session.id }, contentType = { _, _ -> "session" }) { index, row ->
                    if (index > 0) Rule(GUTTER)
                    SessionEntry(row, today) { openSession(row.session.id) }
                }
            }
        }
    }
    sharing?.let { month -> MonthSheet(vm, month, byDate.filterKeys { it.withDayOfMonth(1) == month }) { sharing = null } }
}

@Composable
private fun MonthSheet(vm: HistoryViewModel, month: LocalDate, days: Map<LocalDate, List<SessionRow>>, onDismiss: () -> Unit) {
    val unit = LocalSettings.current.weightUnit
    val context = LocalContext.current
    val sessions = days.values.flatten().map { it.session }
    val records = days.values.flatten().sumOf { it.recordCount }
    val trained = MaterialTheme.colorScheme.tertiaryContainer
    ShareImageSheet(tr("Month summary", "Podsumowanie miesiąca"), onDismiss, { bitmap ->
        vm.share(bitmap) { context.shareFile(it, "image/png") }
        onDismiss()
    }) {
        Text(month.monthAndYear().sentenceCase(), style = MaterialTheme.typography.headlineMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure("${sessions.size}", if (sessions.size == 1) tr("workout", "trening") else tr("workouts", "treningi"))
            Figure(unit.volume(sessions.sumOf { it.totalVolumeKg ?: 0.0 }), tr("Volume", "Objętość"))
            sessions.sumOf { it.durationSeconds ?: 0 }.takeIf { it > 0 }?.let { Figure(formatDuration(it), tr("Time in the gym", "Czas na treningu")) }
        }
        MonthGrid(month, LocalDate.now(), null, { it.long() }, { if (it in days) trained else null }) {}
        if (records > 0) Text(if (records == 1) tr("1 new record", "1 nowy rekord") else tr("$records new records", "Nowe rekordy: $records"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.gym.record)
    }
}
