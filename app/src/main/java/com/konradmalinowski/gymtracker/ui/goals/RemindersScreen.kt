package com.konradmalinowski.gymtracker.ui.goals

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.ReminderEntity
import com.konradmalinowski.gymtracker.data.repo.reminderStats
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.hasDay
import com.konradmalinowski.gymtracker.domain.hourMinute
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
import com.konradmalinowski.gymtracker.notifications.REMINDER_INTERVAL
import com.konradmalinowski.gymtracker.notifications.REMINDER_SCHEDULED
import com.konradmalinowski.gymtracker.notifications.canNotify
import com.konradmalinowski.gymtracker.notifications.canScheduleExact
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.SaveAction
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.TimeDialog
import com.konradmalinowski.gymtracker.ui.components.WeekdayPicker
import com.konradmalinowski.gymtracker.ui.components.openNotificationSettings
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.workout.name
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.launch

private fun ReminderEntity.whenText(): String {
    val time = if (reminderType == REMINDER_INTERVAL) tr("Every ${intervalText(intervalMinutes ?: 0)}, 08:00 to 22:00", "Co ${intervalText(intervalMinutes ?: 0)}, od 08:00 do 22:00") else tr("At $timeOfDay", "O $timeOfDay")
    return "$time. ${activeWeekdays.weekdaysLabel()}"
}

private fun intervalText(minutes: Int) = when {
    minutes % 60 == 0 && minutes > 0 -> count(minutes / 60, Noun.HOUR)
    else -> "$minutes min"
}

@Composable
fun RemindersScreen(vm: GoalsViewModel, onBack: () -> Unit, openReminder: (String?) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val ui = state
    val today = LocalDate.now()
    Page(tr("Reminders", "Przypomnienia"), onBack, actions = { IconButton({ openReminder(null) }) { Icon(Icons.Outlined.Add, tr("New reminder", "Nowe przypomnienie")) } }) { padding ->
        if (ui == null) return@Page Loading()
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (ui.reminders.isNotEmpty()) item(key = "blocked") {
                NotificationNotice()
                ExactAlarmNotice(tr("Without this, Android may show reminders up to an hour late", "Bez tego Android może pokazać przypomnienie nawet godzinę później"))
            }
            if (ui.reminders.isEmpty()) {
                item {
                    Empty(tr("No reminders yet", "Nie masz jeszcze przypomnień"), tr("Get a notification you can answer with Done or Not today, without opening the app.", "Powiadomienie z przyciskami Zrobione i Nie dziś, bez otwierania aplikacji.")) {
                        Button({ openReminder(null) }, shape = MaterialTheme.shapes.small) { Text(tr("Add a reminder", "Dodaj przypomnienie")) }
                    }
                }
            }
            items(ui.reminders, key = { it.id }) { reminder ->
                val answer = ui.responses.firstOrNull { it.reminderId == reminder.id && it.localDate == today.toString() }?.response
                Column(Modifier.animateItem()) {
                    Entry(
                        reminder.name, supporting = listOfNotNull(reminder.whenText(), ui.goals.firstOrNull { it.id == reminder.goalId }?.takeIf { it.name != reminder.name }?.let { tr("Goal: ${it.name}", "Cel: ${it.name}") }).joinToString("\n"),
                        onClick = { openReminder(reminder.id) },
                        leading = { Icon(goalIcon(reminder.icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        trailing = { Switch(reminder.isEnabled, { vm.setReminderEnabled(reminder, it) }, Modifier.semantics { contentDescription = tr("${reminder.name} on", "${reminder.name}, włączone") }) },
                    )
                    if (reminder.isEnabled && reminder.activeWeekdays.hasDay(today.dayOfWeek)) {
                        Row(Modifier.padding(start = 52.dp, end = GUTTER), Arrangement.spacedBy(8.dp)) {
                            FilterChip(answer == "done", { vm.respond(reminder, true) }, { Text(tr("Done today", "Dziś zrobione")) })
                            FilterChip(answer == "not_done", { vm.respond(reminder, false) }, { Text(tr("Not today", "Nie dziś")) })
                        }
                    }
                    val created = reminder.createdAt.toLocalDate()
                    val stats = reminderStats(reminder, ui.responses, maxOf(today.minusDays(29), created), today)
                    Hint(tr("Last 30 days: ${stats.done} done, ${stats.notDone} not done, ${stats.ignored} without an answer", "Ostatnie 30 dni: zrobione ${stats.done}, niezrobione ${stats.notDone}, bez odpowiedzi ${stats.ignored}"), Modifier.padding(start = 36.dp))
                    Rule(GUTTER)
                }
            }
        }
    }
}

/** Shows Android's question about notifications, unless the answer was already yes. */
@Composable
fun rememberNotificationRequest(): () -> Unit {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return { if (Build.VERSION.SDK_INT >= 33 && !context.canNotify()) request.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
}

/** Only takes space while notifications are off. */
@Composable
fun NotificationNotice() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.canNotify()) }
    LifecycleResumeEffect(Unit) {
        allowed = context.canNotify()
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = context.canNotify()
        if (!granted) context.openNotificationSettings()
    }
    if (allowed) return
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(start = GUTTER, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Android does not let GymTracker show notifications.", "Android nie pozwala GymTrackerowi pokazywać powiadomień."), Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
        TextButton({ if (Build.VERSION.SDK_INT >= 33) request.launch(android.Manifest.permission.POST_NOTIFICATIONS) else context.openNotificationSettings() }) {
            Text(tr("Turn on", "Włącz"), color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@Composable
fun ReminderWhen(type: String, onType: (String) -> Unit, time: String, onTime: (String) -> Unit, interval: Int, onInterval: (Int) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Segments(listOf(REMINDER_SCHEDULED, REMINDER_INTERVAL), type, { if (it == REMINDER_SCHEDULED) tr("At a set time", "O stałej porze") else tr("Repeating", "Cyklicznie") }, Modifier.padding(horizontal = GUTTER), onType)
    if (type == REMINDER_SCHEDULED) Entry(tr("Time", "Czas"), onClick = { picking = true }, trailing = { Text(time, style = Numerals.medium) })
    else {
        Chips((INTERVALS + interval).distinct().sorted(), { it == interval }, { tr("Every ${intervalText(it)}", "Co ${intervalText(it)}") }, Modifier.padding(horizontal = GUTTER), onInterval)
        Hint(tr("Repeats between 08:00 and 22:00.", "Powtarza się od 08:00 do 22:00."))
    }
    if (picking) TimeDialog(LocalTime.parse(time), { picking = false }) { onTime(it.format(hourMinute)) }
}

private val INTERVALS = listOf(15, 30, 45, 60, 90, 120, 180, 240)

@Composable
fun ReminderFormScreen(vm: ReminderFormViewModel, onBack: () -> Unit) {
    val initial by vm.initial.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val reminder = initial ?: return Page(tr("Reminder", "Przypomnienie"), onBack) { Loading() }
    var name by rememberSaveable { mutableStateOf(reminder.name) }
    var icon by rememberSaveable { mutableStateOf(reminder.icon) }
    var goalId by rememberSaveable { mutableStateOf(reminder.goalId) }
    var type by rememberSaveable { mutableStateOf(reminder.reminderType) }
    var time by rememberSaveable { mutableStateOf(reminder.timeOfDay ?: "18:00") }
    var interval by rememberSaveable { mutableStateOf(reminder.intervalMinutes ?: 60) }
    var days by rememberSaveable { mutableStateOf(reminder.activeWeekdays) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var pickingGoal by rememberSaveable { mutableStateOf(false) }
    val askForNotifications = rememberNotificationRequest()

    Page(if (vm.isNew) tr("New reminder", "Nowe przypomnienie") else tr("Edit reminder", "Edytuj przypomnienie"), onBack, actions = {
        SaveAction {
            tried = true
            if (name.isNotBlank() && days != 0) {
                askForNotifications()
                val scheduled = type == REMINDER_SCHEDULED
                vm.save(reminder.copy(name = name.trim(), icon = icon, goalId = goalId, reminderType = type, timeOfDay = time.takeIf { scheduled }, intervalMinutes = interval.takeIf { !scheduled }, activeWeekdays = days), onBack)
            } else {
                scope.launch { scroll.animateScrollTo(0) }
            }
        }
        if (!vm.isNew) OverflowMenu(listOf(MenuAction(tr("Delete reminder", "Usuń przypomnienie"), destructive = true) { vm.delete(reminder, onBack) }))
    }) { padding ->
        Column(Modifier.verticalScroll(scroll).padding(padding.plusBottom()), Arrangement.spacedBy(8.dp)) {
            Field(name, { name = it }, tr("Name", "Nazwa"), Modifier.padding(horizontal = GUTTER), placeholder = tr("Drink water", "Pić wodę"), error = tr("Give the reminder a name", "Nazwij przypomnienie").takeIf { tried && name.isBlank() })
            Entry(
                tr("Linked goal", "Powiązany cel"), supporting = goals?.firstOrNull { it.id == goalId }?.let { tr("${it.name}. Answering Done completes it.", "${it.name}. Odpowiedź Zrobione zalicza ten cel.") } ?: tr("None", "Brak"),
                onClick = { pickingGoal = true },
            )
            ReminderWhen(type, { type = it }, time, { time = it }, interval) { interval = it }
            Section(tr("Days", "Dni"))
            WeekdayPicker(days, Modifier.padding(horizontal = GUTTER)) { days = it }
            if (tried && days == 0) Text(tr("Pick at least one day", "Wybierz co najmniej jeden dzień"), Modifier.padding(horizontal = GUTTER), color = MaterialTheme.colorScheme.error)
            Section(tr("Icon", "Ikona"))
            IconPicker(icon) { icon = it }
        }
    }
    if (pickingGoal) {
        Sheet(tr("Linked goal", "Powiązany cel"), { pickingGoal = false }) {
            (listOf(null) + goals.orEmpty()).forEach { goal ->
                Entry(goal?.name ?: tr("None", "Brak"), onClick = {
                    goalId = goal?.id
                    if (goal != null && name.isBlank()) name = goal.name
                    pickingGoal = false
                }, trailing = { if (goal?.id == goalId) Icon(Icons.Filled.Check, tr("Selected", "Wybrane")) })
            }
        }
    }
}

/** Only takes space while Android withholds exact alarms. */
@Composable
fun ExactAlarmNotice(consequence: String) {
    val context = LocalContext.current
    var exact by remember { mutableStateOf(context.canScheduleExact()) }
    LifecycleResumeEffect(Unit) {
        exact = context.canScheduleExact()
        onPauseOrDispose {}
    }
    if (exact || Build.VERSION.SDK_INT < 31) return
    Entry(
        tr("Allow exact alarms", "Zezwól na dokładne alarmy"), supporting = consequence, titleColor = MaterialTheme.colorScheme.primary,
        onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())) } },
    )
}
