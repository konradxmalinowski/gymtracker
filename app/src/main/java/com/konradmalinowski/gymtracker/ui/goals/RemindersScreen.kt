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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.net.toUri
import com.konradmalinowski.gymtracker.data.db.ReminderEntity
import com.konradmalinowski.gymtracker.data.repo.reminderStats
import com.konradmalinowski.gymtracker.domain.hasDay
import com.konradmalinowski.gymtracker.domain.hourMinute
import com.konradmalinowski.gymtracker.domain.toLocalDate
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
import com.konradmalinowski.gymtracker.ui.components.count
import com.konradmalinowski.gymtracker.ui.components.openNotificationSettings
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.workout.name
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.launch

private fun ReminderEntity.whenText(): String {
    val time = if (reminderType == REMINDER_INTERVAL) "Every ${intervalText(intervalMinutes ?: 0)}, 08:00 to 22:00" else "At $timeOfDay"
    return "$time. ${activeWeekdays.weekdaysLabel()}"
}

private fun intervalText(minutes: Int) = when {
    minutes % 60 == 0 && minutes > 0 -> count(minutes / 60, "hour")
    else -> "$minutes min"
}

@Composable
fun RemindersScreen(vm: GoalsViewModel, onBack: () -> Unit, openReminder: (String?) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val ui = state
    val today = LocalDate.now()
    Page("Reminders", onBack, actions = { IconButton({ openReminder(null) }) { Icon(Icons.Outlined.Add, "New reminder") } }) { padding ->
        if (ui == null) return@Page Loading()
        LazyColumn(contentPadding = padding.plusBottom()) {
            if (ui.reminders.isNotEmpty()) item(key = "blocked") {
                NotificationNotice()
                ExactAlarmNotice("Without this, Android may show reminders up to an hour late")
            }
            if (ui.reminders.isEmpty()) {
                item {
                    Empty("No reminders yet", "Get a notification you can answer with Done or Not today, without opening the app.") {
                        Button({ openReminder(null) }, shape = MaterialTheme.shapes.small) { Text("Add a reminder") }
                    }
                }
            }
            items(ui.reminders, key = { it.id }) { reminder ->
                val answer = ui.responses.firstOrNull { it.reminderId == reminder.id && it.localDate == today.toString() }?.response
                Column(Modifier.animateItem()) {
                    Entry(
                        reminder.name, supporting = listOfNotNull(reminder.whenText(), ui.goals.firstOrNull { it.id == reminder.goalId }?.takeIf { it.name != reminder.name }?.let { "Goal: ${it.name}" }).joinToString("\n"),
                        onClick = { openReminder(reminder.id) },
                        leading = { Icon(goalIcon(reminder.icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        trailing = { Switch(reminder.isEnabled, { vm.setReminderEnabled(reminder, it) }, Modifier.semantics { contentDescription = "${reminder.name} on" }) },
                    )
                    if (reminder.isEnabled && reminder.activeWeekdays.hasDay(today.dayOfWeek)) {
                        Row(Modifier.padding(start = 52.dp, end = GUTTER), Arrangement.spacedBy(8.dp)) {
                            FilterChip(answer == "done", { vm.respond(reminder, true) }, { Text("Done today") })
                            FilterChip(answer == "not_done", { vm.respond(reminder, false) }, { Text("Not today") })
                        }
                    }
                    val created = reminder.createdAt.toLocalDate()
                    val stats = reminderStats(reminder, ui.responses, maxOf(today.minusDays(29), created), today)
                    Hint("Last 30 days: ${stats.done} done, ${stats.notDone} not done, ${stats.ignored} without an answer", Modifier.padding(start = 36.dp))
                    Rule(GUTTER)
                }
            }
        }
    }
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
        Text("Notifications are off, so reminders stay silent.", Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
        TextButton({ if (Build.VERSION.SDK_INT >= 33) request.launch(android.Manifest.permission.POST_NOTIFICATIONS) else context.openNotificationSettings() }) {
            Text("Turn on", color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

private val INTERVALS = listOf(15, 30, 45, 60, 90, 120, 180, 240)

@Composable
fun ReminderFormScreen(vm: ReminderFormViewModel, onBack: () -> Unit) {
    val initial by vm.initial.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val reminder = initial ?: return Page("Reminder", onBack) { Loading() }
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
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var pickingGoal by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = LocalContext.current

    Page(if (vm.isNew) "New reminder" else "Edit reminder", onBack, actions = {
        SaveAction {
            tried = true
            if (name.isNotBlank() && days != 0) {
                if (Build.VERSION.SDK_INT >= 33 && !context.canNotify()) request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                val scheduled = type == REMINDER_SCHEDULED
                vm.save(reminder.copy(name = name.trim(), icon = icon, goalId = goalId, reminderType = type, timeOfDay = time.takeIf { scheduled }, intervalMinutes = interval.takeIf { !scheduled }, activeWeekdays = days), onBack)
            } else {
                scope.launch { scroll.animateScrollTo(0) }
            }
        }
        if (!vm.isNew) OverflowMenu(listOf(MenuAction("Delete reminder", destructive = true) { vm.delete(reminder, onBack) }))
    }) { padding ->
        Column(Modifier.verticalScroll(scroll).padding(padding.plusBottom()), Arrangement.spacedBy(8.dp)) {
            Field(name, { name = it }, "Name", Modifier.padding(horizontal = GUTTER), placeholder = "Drink water", error = "Give the reminder a name".takeIf { tried && name.isBlank() })
            Entry(
                "Linked goal", supporting = goals?.firstOrNull { it.id == goalId }?.let { "${it.name}. Answering Done completes it." } ?: "None",
                onClick = { pickingGoal = true },
            )
            Segments(listOf(REMINDER_SCHEDULED, REMINDER_INTERVAL), type, { if (it == REMINDER_SCHEDULED) "At a set time" else "Repeating" }, Modifier.padding(horizontal = GUTTER)) { type = it }
            if (type == REMINDER_SCHEDULED) Entry("Time", onClick = { pickingTime = true }, trailing = { Text(time, style = Numerals.medium) })
            else {
                Chips((INTERVALS + interval).distinct().sorted(), { it == interval }, { "Every ${intervalText(it)}" }, Modifier.padding(horizontal = GUTTER)) { interval = it }
                Hint("Repeats between 08:00 and 22:00.")
            }
            Section("Days")
            WeekdayPicker(days, Modifier.padding(horizontal = GUTTER)) { days = it }
            if (tried && days == 0) Text("Pick at least one day", Modifier.padding(horizontal = GUTTER), color = MaterialTheme.colorScheme.error)
            Section("Icon")
            IconPicker(icon) { icon = it }
        }
    }
    if (pickingTime) TimeDialog(LocalTime.parse(time), { pickingTime = false }) { time = it.format(hourMinute) }
    if (pickingGoal) {
        Sheet("Linked goal", { pickingGoal = false }) {
            (listOf(null) + goals.orEmpty()).forEach { goal ->
                Entry(goal?.name ?: "None", onClick = {
                    goalId = goal?.id
                    if (goal != null && name.isBlank()) name = goal.name
                    pickingGoal = false
                }, trailing = { if (goal?.id == goalId) Icon(Icons.Filled.Check, "Selected") })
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
        "Allow exact alarms", supporting = consequence, titleColor = MaterialTheme.colorScheme.primary,
        onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())) } },
    )
}
