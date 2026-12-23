package com.konradmalinowski.gymtracker.notifications

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import com.konradmalinowski.gymtracker.R
import com.konradmalinowski.gymtracker.data.db.ReminderEntity
import com.konradmalinowski.gymtracker.data.repo.GoalRepository
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.hasDay
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.widget.WidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

const val REMINDER_SCHEDULED = "scheduled"
const val REMINDER_INTERVAL = "interval"

/** Interval reminders stay inside waking hours. */
private val DAY_START: LocalTime = LocalTime.of(8, 0)
private val DAY_END: LocalTime = LocalTime.of(22, 0)

fun nextAtTime(time: LocalTime, days: Int, after: LocalDateTime): LocalDateTime? =
    (0L..7L).map { after.toLocalDate().plusDays(it) }.filter { days.hasDay(it.dayOfWeek) }.map { it.atTime(time) }.firstOrNull { it > after }

fun nextInterval(minutes: Int, days: Int, after: LocalDateTime): LocalDateTime? {
    if (minutes < 1) return null
    fun slots(date: LocalDate) = generateSequence(date.atTime(DAY_START)) { it.plusMinutes(minutes.toLong()) }.takeWhile { it <= date.atTime(DAY_END) }
    return (0L..7L).map { after.toLocalDate().plusDays(it) }.filter { days.hasDay(it.dayOfWeek) }.firstNotNullOfOrNull { day -> slots(day).firstOrNull { it > after } }
}

fun nextOccurrence(reminder: ReminderEntity, after: LocalDateTime): LocalDateTime? = when {
    !reminder.isEnabled || reminder.deletedAt != null -> null
    reminder.reminderType == REMINDER_INTERVAL -> nextInterval(reminder.intervalMinutes ?: 0, reminder.activeWeekdays, after)
    else -> reminder.timeOfDay?.let { runCatching { LocalTime.parse(it) }.getOrNull() }?.let { nextAtTime(it, reminder.activeWeekdays, after) }
}

/** Each reminder owns one alarm for its next occurrence; firing it schedules the one after. */
@SuppressLint("MissingPermission")
@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val goals: GoalRepository,
    private val settings: SettingsRepository,
) {
    suspend fun rescheduleAll() {
        goals.allReminders().forEach(::schedule)
        scheduleTraining()
    }

    fun schedule(reminder: ReminderEntity) = set(nextOccurrence(reminder, LocalDateTime.now()), broadcast(ReminderReceiver.FIRE, reminder.id))

    suspend fun scheduleTraining() {
        val options = settings.current()
        val next = if (options.reminderEnabled) nextAtTime(LocalTime.parse(options.reminderTime), options.reminderDays, LocalDateTime.now()) else null
        set(next, broadcast(ReminderReceiver.TRAINING, "training"))
    }

    private fun set(at: LocalDateTime?, intent: PendingIntent) {
        if (at == null) context.getSystemService<AlarmManager>()?.cancel(intent)
        else context.alarmAt(at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent)
    }

    suspend fun fire(reminderId: String) {
        val reminder = goals.reminder(reminderId) ?: return
        if (!reminder.isEnabled || reminder.deletedAt != null) return
        schedule(reminder)
        val goal = reminder.goalId?.let { goals.goal(it) }
        if (goal != null && (!goal.isEnabled || goals.isDoneOn(goal, LocalDate.now()))) return
        if (!context.canNotify()) return
        NotificationManagerCompat.from(context).notify(
            reminderId, REMINDER_NOTIFICATION,
            NotificationCompat.Builder(context, Channels.GOALS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(reminder.name)
                .setContentText(if (goal != null && goal.name != reminder.name) tr("Goal: ${goal.name}", "Cel: ${goal.name}") else tr("Did you do it today?", "Czy to już dziś zrobione?"))
                .setAutoCancel(true)
                .setContentIntent(context.openAppIntent(OPEN_GOALS))
                .addAction(0, tr("Done", "Zrobione"), broadcast(ReminderReceiver.DONE, reminderId))
                .addAction(0, tr("Not today", "Nie dziś"), broadcast(ReminderReceiver.NOT_DONE, reminderId))
                .build(),
        )
    }

    suspend fun fireTraining() {
        scheduleTraining()
        if (!settings.current().reminderEnabled || !context.canNotify()) return
        NotificationManagerCompat.from(context).notify(
            TRAINING_NOTIFICATION,
            NotificationCompat.Builder(context, Channels.TRAINING)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(tr("Time to train", "Czas na trening"))
                .setContentText(tr("Your workout is planned for today.", "Na dziś masz zaplanowany trening."))
                .setAutoCancel(true)
                .setContentIntent(context.openAppIntent(null))
                .build(),
        )
    }

    suspend fun answer(reminderId: String, done: Boolean) {
        goals.respond(reminderId, done)
        NotificationManagerCompat.from(context).cancel(reminderId, REMINDER_NOTIFICATION)
    }

    // The data uri makes each reminder's PendingIntent distinct; extras are ignored when Android compares them.
    private fun broadcast(action: String, id: String) = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ReminderReceiver::class.java).setAction(action).setData("gymtracker://reminder/${Uri.encode(id)}".toUri()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REMINDER_NOTIFICATION = 10
        const val TRAINING_NOTIFICATION = 11
    }
}

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.lastPathSegment ?: return
        async {
            when (intent.action) {
                FIRE -> scheduler.fire(id)
                TRAINING -> scheduler.fireTraining()
                DONE -> scheduler.answer(id, true)
                NOT_DONE -> scheduler.answer(id, false)
            }
        }
    }

    companion object {
        const val FIRE = "reminder.fire"
        const val TRAINING = "reminder.training"
        const val DONE = "reminder.done"
        const val NOT_DONE = "reminder.not_done"
    }
}

/** Alarms are lost on reboot and shift with the clock, so every such event schedules them again. */
@AndroidEntryPoint
class RescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var widget: WidgetUpdater

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != null) async {
            scheduler.rescheduleAll()
            widget.refresh()
        }
    }
}
