package com.konradmalinowski.gymtracker.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import com.konradmalinowski.gymtracker.MainActivity
import com.konradmalinowski.gymtracker.domain.tr

object Channels {
    const val TIMER_RUNNING = "rest-timer-running"
    const val TIMER_DONE = "rest-timer-done"
    const val TIMER_DONE_SILENT = "rest-timer-done-silent"
    const val GOALS = "goal-reminders"
    const val TRAINING = "workout-reminders"
    /** Up to 2.4.0. They did not vibrate, and Android never lets an app change that on an existing channel. */
    private val RETIRED = listOf("daily-goals-reminders", "training-reminders")

    fun create(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        fun channel(id: String, name: String, importance: Int, silent: Boolean = false, vibrates: Boolean = false) = NotificationChannel(id, name, importance).apply {
            if (silent) setSound(null, null)
            enableVibration(vibrates)
        }
        RETIRED.forEach(manager::deleteNotificationChannel)
        manager.createNotificationChannels(
            listOf(
                channel(TIMER_RUNNING, tr("Rest timer, counting down", "Odliczanie przerwy"), NotificationManager.IMPORTANCE_LOW),
                channel(TIMER_DONE, tr("Rest is over", "Koniec przerwy"), NotificationManager.IMPORTANCE_HIGH),
                channel(TIMER_DONE_SILENT, tr("Rest is over, no sound", "Koniec przerwy, bez dźwięku"), NotificationManager.IMPORTANCE_HIGH, silent = true),
                channel(GOALS, tr("Goal reminders", "Przypomnienia o celach"), NotificationManager.IMPORTANCE_DEFAULT, vibrates = true),
                channel(TRAINING, tr("Training reminders", "Przypomnienia o treningu"), NotificationManager.IMPORTANCE_DEFAULT, vibrates = true),
            ),
        )
    }
}

/** Also false when notifications were switched off in the system settings, which older versions allow without a permission. */
fun Context.canNotify() = NotificationManagerCompat.from(this).areNotificationsEnabled()

fun Context.canScheduleExact() = Build.VERSION.SDK_INT < 31 || getSystemService<AlarmManager>()?.canScheduleExactAlarms() == true

/** Exact when the system allows it, otherwise as close as Android will do without that permission. */
fun Context.alarmAt(at: Long, intent: PendingIntent) {
    val alarms = getSystemService<AlarmManager>() ?: return
    if (canScheduleExact()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
}

const val EXTRA_DESTINATION = "destination"
const val OPEN_WORKOUT = "workout"
const val OPEN_GOALS = "goals"
const val START_EMPTY = "start"
/** Followed by the id of the plan day. */
const val START_DAY = "start:"

fun Context.openAppIntent(destination: String?): PendingIntent = PendingIntent.getActivity(
    this,
    destination.hashCode(),
    Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_DESTINATION, destination),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
