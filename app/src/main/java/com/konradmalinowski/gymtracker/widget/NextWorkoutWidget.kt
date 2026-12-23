package com.konradmalinowski.gymtracker.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.konradmalinowski.gymtracker.R
import com.konradmalinowski.gymtracker.data.db.PlanDayRow
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.repo.upcomingDay
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.sentenceCase
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.notifications.OPEN_WORKOUT
import com.konradmalinowski.gymtracker.notifications.START_DAY
import com.konradmalinowski.gymtracker.notifications.START_EMPTY
import com.konradmalinowski.gymtracker.notifications.async
import com.konradmalinowski.gymtracker.notifications.openAppIntent
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

data class WidgetContent(val label: String, val title: String, val detail: String?, val button: String, val destination: String)

fun widgetContent(active: SessionEntity?, days: List<PlanDayRow>, today: LocalDate): WidgetContent {
    if (active != null) return WidgetContent(tr("Workout in progress", "Trening w toku"), active.title, null, tr("Resume", "Wróć"), OPEN_WORKOUT)
    val next = upcomingDay(days, today)?.takeIf { it.day.exerciseCount > 0 }
        ?: return WidgetContent(tr("Ready to train?", "Czas na trening?"), tr("Empty workout", "Pusty trening"), null, tr("Start", "Zacznij"), START_EMPTY)
    val label = next.date?.let { tr("Next workout, ${it.relative(today).lowercase()}", "Następny trening, ${it.relative(today).lowercase()}") } ?: tr("Next workout", "Następny trening")
    return WidgetContent(label, next.day.name, count(next.day.exerciseCount, Noun.EXERCISE), tr("Start", "Zacznij"), START_DAY + next.day.id)
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class WidgetUpdater @Inject constructor(@ApplicationContext private val context: Context, plans: PlanRepository, workouts: WorkoutRepository) {
    private val source = combine(workouts.active, plans.active.flatMapLatest { plan -> plan?.let { plans.days(it.id) } ?: flowOf(emptyList()) }, ::Pair).distinctUntilChanged()

    /** Keeps the widget in step for as long as the caller runs. */
    suspend fun follow() = source.collect { (active, days) -> show(widgetContent(active, days, LocalDate.now())) }

    suspend fun refresh() = source.first().let { (active, days) -> show(widgetContent(active, days, LocalDate.now())) }

    private fun show(content: WidgetContent) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val views = RemoteViews(context.packageName, R.layout.widget_next_workout).apply {
            setTextViewText(R.id.widget_label, content.label)
            setTextViewText(R.id.widget_title, content.title)
            setTextViewText(R.id.widget_detail, content.detail)
            setViewVisibility(R.id.widget_detail, if (content.detail == null) View.GONE else View.VISIBLE)
            setTextViewText(R.id.widget_button, content.button)
            setOnClickPendingIntent(R.id.widget_button, context.openAppIntent(content.destination))
            setOnClickPendingIntent(android.R.id.background, context.openAppIntent(null))
        }
        manager.updateAppWidget(ComponentName(context, NextWorkoutWidget::class.java), views)
    }
}

@AndroidEntryPoint
class NextWorkoutWidget : AppWidgetProvider() {
    @Inject lateinit var updater: WidgetUpdater

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = async { updater.refresh() }
}
