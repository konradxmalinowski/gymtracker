package com.konradmalinowski.gymtracker.data.repo

import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.db.GoalEntity
import com.konradmalinowski.gymtracker.data.db.GoalEntryEntity
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.ReminderEntity
import com.konradmalinowski.gymtracker.data.db.ReminderResponseEntity
import com.konradmalinowski.gymtracker.domain.hasDay
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

const val GOAL_BOOLEAN = "boolean"
const val GOAL_COUNTER = "counter"
const val GOAL_NUMERIC = "numeric"

val GoalEntity.target get() = if (goalType == GOAL_BOOLEAN) 1.0 else targetValue ?: 1.0
fun GoalEntity.isDone(progress: Double) = progress >= target
fun GoalEntity.isDueOn(date: LocalDate) = isEnabled && activeWeekdays.hasDay(date.dayOfWeek)

/** When a goal's own reminder comes. */
data class ReminderPlan(val type: String, val timeOfDay: String?, val intervalMinutes: Int?)

/** The reminder the goal form edits. A goal can have more, added on the Reminders screen. */
fun List<ReminderEntity>.main() = firstOrNull { it.isEnabled } ?: firstOrNull()

data class ReminderStats(val done: Int, val notDone: Int, val ignored: Int)

fun reminderStats(reminder: ReminderEntity, responses: List<ReminderResponseEntity>, from: LocalDate, to: LocalDate): ReminderStats {
    val mine = responses.filter { it.reminderId == reminder.id && it.localDate in from.toString()..to.toString() }
    val due = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.count { reminder.activeWeekdays.hasDay(it.dayOfWeek) }
    return ReminderStats(
        done = mine.count { it.response == "done" },
        notDone = mine.count { it.response == "not_done" },
        ignored = max(0, due - mine.distinctBy { it.localDate }.size),
    )
}

@Singleton
class GoalRepository @Inject constructor(private val db: GymDatabase) {
    private val dao = db.goals()
    private fun now() = System.currentTimeMillis()

    val goals = dao.observeGoals()
    val reminders = dao.observeReminders()
    fun entries(from: LocalDate, to: LocalDate) = dao.observeEntries(from.toString(), to.toString())
    fun responses(from: LocalDate) = dao.observeResponses(from.toString())
    suspend fun goal(id: String) = dao.goal(id)
    suspend fun reminder(id: String) = dao.reminder(id)
    suspend fun allReminders() = dao.reminders()

    suspend fun saveGoal(goal: GoalEntity) = dao.upsertGoals(listOf(goal.copy(updatedAt = now())))

    suspend fun reorderGoals(goals: List<GoalEntity>) =
        dao.upsertGoals(goals.mapIndexed { i, goal -> goal.copy(sortOrder = i, updatedAt = now()) })

    suspend fun remindersOf(goalId: String) = dao.remindersOf(goalId)

    /**
     * Saves the goal with its reminder; no [plan] silences all its reminders. Name, icon and days follow the goal
     * unless the person gave the reminder its own. Returns the reminders whose alarms have to be set again.
     */
    suspend fun saveGoal(goal: GoalEntity, plan: ReminderPlan?): List<ReminderEntity> = db.withTransaction {
        val before = dao.goal(goal.id) ?: goal
        saveGoal(goal)
        val linked = dao.remindersOf(goal.id).map {
            it.copy(
                name = if (it.name == before.name) goal.name else it.name,
                icon = if (it.icon == before.icon) goal.icon else it.icon,
                activeWeekdays = if (it.activeWeekdays == before.activeWeekdays) goal.activeWeekdays else it.activeWeekdays,
            )
        }
        val rows = if (plan == null) linked.map { it.copy(isEnabled = false) } else {
            val main = linked.main() ?: ReminderEntity(
                goalId = goal.id, name = goal.name, icon = goal.icon, reminderType = plan.type, activeWeekdays = goal.activeWeekdays, createdAt = now(), updatedAt = now(),
            )
            linked.filter { it.id != main.id } + main.copy(isEnabled = true, reminderType = plan.type, timeOfDay = plan.timeOfDay, intervalMinutes = plan.intervalMinutes)
        }
        rows.onEach { saveReminder(it) }
    }

    /** Its reminders go with it. Returns them, so their alarms can be cancelled. */
    suspend fun deleteGoal(goal: GoalEntity): List<ReminderEntity> = db.withTransaction {
        dao.upsertGoals(listOf(goal.copy(deletedAt = now(), updatedAt = now())))
        dao.remindersOf(goal.id).map { it.copy(deletedAt = now()) }.onEach { saveReminder(it) }
    }

    suspend fun isDoneOn(goal: GoalEntity, date: LocalDate) = goal.isDone(dao.entry(goal.id, date.toString())?.progressValue ?: 0.0)

    suspend fun setProgress(goalId: String, date: LocalDate, value: Double) = db.withTransaction {
        val entry = dao.entry(goalId, date.toString())
            ?: GoalEntryEntity(goalId = goalId, localDate = date.toString(), createdAt = now(), updatedAt = now())
        dao.upsertEntry(entry.copy(progressValue = max(0.0, value), updatedAt = now()))
    }

    suspend fun addProgress(goalId: String, date: LocalDate, amount: Double) = db.withTransaction {
        setProgress(goalId, date, (dao.entry(goalId, date.toString())?.progressValue ?: 0.0) + amount)
    }

    suspend fun saveReminder(reminder: ReminderEntity) = dao.upsertReminder(reminder.copy(updatedAt = now()))
    suspend fun deleteReminder(reminder: ReminderEntity) = dao.upsertReminder(reminder.copy(deletedAt = now(), updatedAt = now()))

    suspend fun respond(reminderId: String, done: Boolean, date: LocalDate = LocalDate.now()) = db.withTransaction {
        val reminder = dao.reminder(reminderId) ?: return@withTransaction
        val existing = dao.response(reminderId, date.toString())
        val answer = if (done) "done" else "not_done"
        dao.upsertResponse(
            existing?.copy(response = answer, respondedAt = now())
                ?: ReminderResponseEntity(reminderId = reminderId, localDate = date.toString(), response = answer, respondedAt = now(), createdAt = now()),
        )
        if (done) reminder.goalId?.let { dao.goal(it) }?.let { goal -> setProgress(goal.id, date, max(goal.target, dao.entry(goal.id, date.toString())?.progressValue ?: 0.0)) }
    }
}
