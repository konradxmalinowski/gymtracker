package com.konradmalinowski.gymtracker.ui.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.GoalEntity
import com.konradmalinowski.gymtracker.data.db.ReminderEntity
import com.konradmalinowski.gymtracker.data.db.ReminderResponseEntity
import com.konradmalinowski.gymtracker.data.repo.GOAL_BOOLEAN
import com.konradmalinowski.gymtracker.data.repo.GoalRepository
import com.konradmalinowski.gymtracker.data.repo.ReminderPlan
import com.konradmalinowski.gymtracker.data.repo.isDone
import com.konradmalinowski.gymtracker.data.repo.isDueOn
import com.konradmalinowski.gymtracker.data.repo.main
import com.konradmalinowski.gymtracker.domain.ALL_WEEKDAYS
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.notifications.REMINDER_SCHEDULED
import com.konradmalinowski.gymtracker.notifications.ReminderScheduler
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import com.konradmalinowski.gymtracker.ui.workout.name
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

data class GoalsUi(val goals: List<GoalEntity>, val entries: Map<Pair<String, LocalDate>, Double>, val reminders: List<ReminderEntity>, val responses: List<ReminderResponseEntity>) {
    fun progress(goal: GoalEntity, date: LocalDate) = entries[goal.id to date] ?: 0.0

    /** Share of the goals due that day that were met, or null when nothing was due. */
    fun score(date: LocalDate): Float? {
        val due = goals.filter { it.isDueOn(date) }
        return if (due.isEmpty()) null else due.count { it.isDone(progress(it, date)) } / due.size.toFloat()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GoalsViewModel @Inject constructor(private val repo: GoalRepository, private val scheduler: ReminderScheduler, private val messenger: Messenger) : ViewModel() {
    val date = MutableStateFlow(LocalDate.now())

    // Six weeks before the first of the month cover every view: the month grid, the week and the 30 day trend.
    private val entries = date.map { it.withDayOfMonth(1) }.distinctUntilChanged()
        .flatMapLatest { repo.entries(it.minusDays(42), it.plusMonths(1).plusDays(7)) }

    val ui = combine(repo.goals, entries, repo.reminders, repo.responses(LocalDate.now().minusDays(29))) { goals, entries, reminders, responses ->
        GoalsUi(goals, entries.associate { (it.goalId to LocalDate.parse(it.localDate)) to it.progressValue }, reminders, responses)
    }.asState()

    fun set(goal: GoalEntity, value: Double) = messenger.run { repo.setProgress(goal.id, date.value, value) }
    fun reorder(ids: List<String>) = messenger.run {
        val byId = ui.value?.goals.orEmpty().associateBy { it.id }
        repo.reorderGoals(ids.mapNotNull(byId::get))
    }

    fun setEnabled(goal: GoalEntity, enabled: Boolean) = messenger.run { repo.saveGoal(goal.copy(isEnabled = enabled)) }
    fun delete(goal: GoalEntity) = messenger.run { repo.deleteGoal(goal).forEach(scheduler::schedule) }

    fun respond(reminder: ReminderEntity, done: Boolean) = messenger.run { scheduler.answer(reminder.id, done) }
    fun setReminderEnabled(reminder: ReminderEntity, enabled: Boolean) = messenger.run {
        val row = reminder.copy(isEnabled = enabled)
        repo.saveReminder(row)
        scheduler.schedule(row)
    }
}

@HiltViewModel
class GoalFormViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: GoalRepository,
    private val scheduler: ReminderScheduler,
    private val messenger: Messenger,
) : ViewModel() {
    private val id: String? = handle["goalId"]
    val isNew = id == null
    val initial = kotlinx.coroutines.flow.flow {
        val now = System.currentTimeMillis()
        val goal = id?.let { repo.goal(it) } ?: GoalEntity(
            name = "", icon = DEFAULT_GOAL_ICON, goalType = GOAL_BOOLEAN, activeWeekdays = ALL_WEEKDAYS, sortOrder = Int.MAX_VALUE / 2, createdAt = now, updatedAt = now,
        )
        emit(goal to repo.remindersOf(goal.id).main())
    }.asState()

    fun save(goal: GoalEntity, plan: ReminderPlan?, onDone: () -> Unit) = messenger.run {
        repo.saveGoal(goal, plan).forEach(scheduler::schedule)
        onDone()
    }
}

@HiltViewModel
class ReminderFormViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: GoalRepository,
    private val scheduler: ReminderScheduler,
    private val messenger: Messenger,
) : ViewModel() {
    private val id: String? = handle["reminderId"]
    private val goalId: String? = handle["goalId"]
    val isNew = id == null
    val goals = repo.goals.asState()
    val initial = kotlinx.coroutines.flow.flow {
        val now = System.currentTimeMillis()
        val goal = goalId?.let { repo.goal(it) }
        emit(
            id?.let { repo.reminder(it) } ?: ReminderEntity(
                goalId = goalId, name = goal?.name.orEmpty(), icon = goal?.icon ?: "alarm-outline", reminderType = REMINDER_SCHEDULED, timeOfDay = "18:00",
                activeWeekdays = goal?.activeWeekdays ?: ALL_WEEKDAYS, createdAt = now, updatedAt = now,
            ),
        )
    }.asState()

    fun save(reminder: ReminderEntity, onDone: () -> Unit) = messenger.run {
        repo.saveReminder(reminder)
        scheduler.schedule(reminder)
        onDone()
    }

    fun delete(reminder: ReminderEntity, onDone: () -> Unit) = messenger.run {
        repo.deleteReminder(reminder)
        scheduler.schedule(reminder.copy(isEnabled = false))
        onDone()
        messenger.undo(tr("Reminder deleted", "Przypomnienie usunięte")) {
            repo.saveReminder(reminder.copy(deletedAt = null))
            scheduler.schedule(reminder)
        }
    }
}
