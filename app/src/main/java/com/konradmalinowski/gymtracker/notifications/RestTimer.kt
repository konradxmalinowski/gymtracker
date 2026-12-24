package com.konradmalinowski.gymtracker.notifications

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import com.konradmalinowski.gymtracker.R
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.tr
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val RUNNING_ID = 1
private const val DONE_ID = 2

/** The deadline lives in the database and the system clock does the waiting, so rest survives the app being closed. */
@SuppressLint("MissingPermission")
@Singleton
class RestTimer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workouts: WorkoutRepository,
    private val settings: SettingsRepository,
) {
    suspend fun start(sessionId: String, seconds: Int) = run(sessionId, System.currentTimeMillis() + seconds * 1000L, seconds)

    suspend fun adjust(sessionId: String, delta: Int) {
        val state = workouts.timerState(sessionId).first() ?: return
        val deadline = state.timerDeadlineAt ?: return
        val now = System.currentTimeMillis()
        val next = deadline + delta * 1000L
        if (next <= now) stop(sessionId) else run(sessionId, next, maxOf(((next - now) / 1000).toInt(), (state.timerTotalSeconds ?: 0) + delta))
    }

    suspend fun stop(sessionId: String?) {
        if (sessionId != null) workouts.setTimer(sessionId, null, null)
        context.getSystemService<AlarmManager>()?.cancel(alarm(null))
        NotificationManagerCompat.from(context).run {
            cancel(RUNNING_ID)
            cancel(DONE_ID)
        }
    }

    private suspend fun run(sessionId: String, deadline: Long, total: Int) {
        workouts.setTimer(sessionId, deadline, total)
        context.alarmAt(deadline, alarm(sessionId))
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(DONE_ID)
        if (!settings.current().timerNotification || !context.canNotify()) return
        manager.notify(
            RUNNING_ID,
            NotificationCompat.Builder(context, Channels.TIMER_RUNNING)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(tr("Resting", "Przerwa"))
                .setContentText(tr("${formatClock(total)} rest", "Przerwa ${formatClock(total)}"))
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(deadline)
                .setOngoing(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setTimeoutAfter(deadline - System.currentTimeMillis())
                .setContentIntent(context.openAppIntent(OPEN_WORKOUT))
                .addAction(0, tr("Add 30 s", "Dodaj 30 s"), action(RestTimerReceiver.ADD, sessionId))
                .addAction(0, tr("Skip", "Pomiń"), action(RestTimerReceiver.SKIP, sessionId))
                .build(),
        )
    }

    suspend fun onFinished(sessionId: String) {
        val state = workouts.timerState(sessionId).first() ?: return
        val deadline = state.timerDeadlineAt ?: return
        if (deadline > System.currentTimeMillis() + 1500) return
        workouts.setTimer(sessionId, null, null)
        val options = settings.current()
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(RUNNING_ID)
        if (options.timerVibration) vibrate()
        if (options.timerNotification && context.canNotify()) {
            manager.notify(
                DONE_ID,
                NotificationCompat.Builder(context, if (options.timerSound) Channels.TIMER_DONE else Channels.TIMER_DONE_SILENT)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(tr("Rest is over", "Koniec przerwy"))
                    .setContentText(tr("Time for the next set.", "Czas na następną serię."))
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setAutoCancel(true)
                    .setTimeoutAfter(60_000)
                    .setContentIntent(context.openAppIntent(OPEN_WORKOUT))
                    .build(),
            )
        }
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService<VibratorManager>()?.defaultVibrator else context.getSystemService<Vibrator>()
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250), -1)
        // Android drops a vibration started in the background unless it is marked as an alarm.
        if (Build.VERSION.SDK_INT >= 33) vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    private fun intent(action: String, sessionId: String?) =
        Intent(context, RestTimerReceiver::class.java).setAction(action).putExtra(RestTimerReceiver.SESSION, sessionId)

    private fun alarm(sessionId: String?) = action(RestTimerReceiver.FINISHED, sessionId)

    private fun action(action: String, sessionId: String?) = PendingIntent.getBroadcast(
        context, 0, intent(action, sessionId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Keeps the process alive while a receiver finishes its database work. */
fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

@AndroidEntryPoint
class RestTimerReceiver : BroadcastReceiver() {
    @Inject lateinit var timer: RestTimer

    override fun onReceive(context: Context, intent: Intent) {
        val session = intent.getStringExtra(SESSION) ?: return
        async {
            when (intent.action) {
                FINISHED -> timer.onFinished(session)
                ADD -> timer.adjust(session, 30)
                SKIP -> timer.stop(session)
            }
        }
    }

    companion object {
        const val SESSION = "session"
        const val FINISHED = "rest.finished"
        const val ADD = "rest.add"
        const val SKIP = "rest.skip"
    }
}
