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

    /** Reminders outlive their goal: they stay on as standalone reminders. */
    suspend fun deleteGoal(goal: GoalEntity) = db.withTransaction {
        dao.upsertGoals(listOf(goal.copy(deletedAt = now(), updatedAt = now())))
        dao.detachReminders(goal.id, now())
    }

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
