package com.konradmalinowski.gymtracker.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.konradmalinowski.gymtracker.MainActivity

object Channels {
    const val TIMER_RUNNING = "rest-timer-running"
    const val TIMER_DONE = "rest-timer-done"
    const val TIMER_DONE_SILENT = "rest-timer-done-silent"
    const val GOALS = "daily-goals-reminders"
    const val TRAINING = "training-reminders"

    fun create(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        fun channel(id: String, name: String, importance: Int, silent: Boolean = false) = NotificationChannel(id, name, importance).apply {
            if (silent) setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannels(
            listOf(
                channel(TIMER_RUNNING, "Rest timer, counting down", NotificationManager.IMPORTANCE_LOW),
                channel(TIMER_DONE, "Rest is over", NotificationManager.IMPORTANCE_HIGH),
                channel(TIMER_DONE_SILENT, "Rest is over, no sound", NotificationManager.IMPORTANCE_HIGH, silent = true),
                channel(GOALS, "Goal reminders", NotificationManager.IMPORTANCE_DEFAULT),
                channel(TRAINING, "Training reminders", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }
}

fun Context.canNotify() = Build.VERSION.SDK_INT < 33 ||
    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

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

fun Context.openAppIntent(destination: String?): PendingIntent = PendingIntent.getActivity(
    this,
    destination.hashCode(),
    Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_DESTINATION, destination),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
