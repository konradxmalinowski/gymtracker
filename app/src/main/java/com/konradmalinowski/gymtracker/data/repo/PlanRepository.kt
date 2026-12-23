package com.konradmalinowski.gymtracker.data.repo

import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.PlanDayEntity
import com.konradmalinowski.gymtracker.data.db.PlanDayExerciseEntity
import com.konradmalinowski.gymtracker.data.db.PlanDayRow
import com.konradmalinowski.gymtracker.data.db.PlanEntity
import com.konradmalinowski.gymtracker.domain.newId
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** [date] is set when the plan follows the calendar. */
data class UpcomingDay(val day: PlanDayRow, val date: LocalDate? = null)

/**
 * Days pinned to weekdays follow the calendar, skipping one already trained today. Otherwise it is the day after the one trained last,
 * wrapping around, and a plan nobody has started yet begins with day one.
 */
fun upcomingDay(days: List<PlanDayRow>, today: LocalDate = LocalDate.now()): UpcomingDay? {
    val usable = days.filter { it.exerciseCount > 0 }.ifEmpty { days }
    if (usable.any { it.weekdays != 0 }) {
        for (offset in 0L..7L) {
            val date = today.plusDays(offset)
            val bit = 1 shl (date.dayOfWeek.value - 1)
            val day = usable.firstOrNull { it.weekdays and bit != 0 && !(offset == 0L && it.lastDone?.toLocalDate() == today) }
            if (day != null) return UpcomingDay(day, date)
        }
    }
    val last = usable.filter { it.lastDone != null }.maxByOrNull { it.lastDone!! } ?: return usable.firstOrNull()?.let { UpcomingDay(it) }
    return UpcomingDay(usable[(usable.indexOf(last) + 1) % usable.size])
}

@Singleton
class PlanRepository @Inject constructor(private val db: GymDatabase) {
    private val dao = db.plans()
    private fun now() = System.currentTimeMillis()

    val plans = dao.observePlans()
    val active = dao.observeActive()
    fun plan(id: String) = dao.observePlan(id)
    fun days(planId: String) = dao.observeDays(planId)
    fun day(id: String) = dao.observeDay(id)
    fun exercises(dayId: String) = dao.observeDayExercises(dayId)
    fun targets(dayId: String) = dao.observeTargets(dayId)

    suspend fun create(name: String, description: String): String = db.withTransaction {
        val plan = PlanEntity(
            name = name.trim(), description = description.trim().ifEmpty { null },
            sortOrder = Int.MAX_VALUE / 2, createdAt = now(), updatedAt = now(),
        )
        dao.upsertPlan(plan)
        plan.id
    }

    suspend fun edit(id: String, name: String, description: String) = db.withTransaction {
        dao.plan(id)?.let {
            dao.upsertPlan(it.copy(name = name.trim().ifEmpty { it.name }, description = description.trim().ifEmpty { null }, updatedAt = now()))
        }
    }

    suspend fun setActive(id: String, active: Boolean) = db.withTransaction {
        dao.deactivateAll(now())
        if (active) dao.plan(id)?.let { dao.upsertPlan(it.copy(isActive = true, updatedAt = now())) }
    }

    suspend fun delete(id: String) = db.withTransaction {
        dao.plan(id)?.let { dao.upsertPlan(it.copy(isActive = false, deletedAt = now(), updatedAt = now())) }
    }

    suspend fun restore(id: String) = db.withTransaction {
        dao.plan(id)?.let { dao.upsertPlan(it.copy(deletedAt = null, updatedAt = now())) }
    }

    suspend fun duplicate(id: String): String? = db.withTransaction {
        val source = dao.plan(id) ?: return@withTransaction null
        val copy = source.copy(id = newId(), name = tr("${source.name} (copy)", "${source.name} (kopia)"), isActive = false, createdAt = now(), updatedAt = now())
        dao.upsertPlan(copy)
        dao.days(id).forEach { copyDay(it, copy.id, it.name, it.sortOrder) }
        copy.id
    }

    private suspend fun copyDay(day: PlanDayEntity, planId: String, name: String, order: Int) {
        val copy = day.copy(id = newId(), planId = planId, name = name, sortOrder = order, createdAt = now(), updatedAt = now())
        dao.upsertDays(listOf(copy))
        dao.upsertExercises(dao.dayExercises(day.id).map { it.copy(id = newId(), planDayId = copy.id, createdAt = now(), updatedAt = now()) })
    }

    suspend fun addDay(planId: String, name: String): String = db.withTransaction {
        val order = (dao.days(planId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        val day = PlanDayEntity(planId = planId, name = name.trim(), sortOrder = order, createdAt = now(), updatedAt = now())
        dao.upsertDays(listOf(day))
        day.id
    }

    suspend fun editDay(id: String, name: String, note: String) = db.withTransaction {
        dao.day(id)?.let {
            dao.upsertDays(listOf(it.copy(name = name.trim().ifEmpty { it.name }, note = note.trim().ifEmpty { null }, updatedAt = now())))
        }
    }

    suspend fun duplicateDay(id: String) = db.withTransaction {
        dao.day(id)?.let { copyDay(it, it.planId, tr("${it.name} (copy)", "${it.name} (kopia)"), (dao.days(it.planId).maxOfOrNull { d -> d.sortOrder } ?: 0) + 1) }
    }

    suspend fun setDayDeleted(id: String, deleted: Boolean) = db.withTransaction {
        dao.day(id)?.let { dao.upsertDays(listOf(it.copy(deletedAt = if (deleted) now() else null, updatedAt = now()))) }
    }

    suspend fun reorderDays(planId: String, ids: List<String>) = db.withTransaction {
        val byId = dao.days(planId).associateBy { it.id }
        dao.upsertDays(ids.mapNotNull { byId[it] }.mapIndexed { i, day -> day.copy(sortOrder = i, updatedAt = now()) })
    }

    suspend fun addExercises(dayId: String, exerciseIds: List<String>) = db.withTransaction {
        val start = (dao.dayExercises(dayId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.upsertExercises(
            exerciseIds.mapIndexed { i, id ->
                PlanDayExerciseEntity(
                    planDayId = dayId, exerciseId = id, sortOrder = start + i,
                    targetSets = 3, targetRepMin = 8, targetRepMax = 12, createdAt = now(), updatedAt = now(),
                )
            },
        )
    }

    /** Turns a finished workout into a plan day: its working sets and the reps done become the targets. */
    suspend fun addDayFromSession(planId: String, sessionId: String, name: String): String = db.withTransaction {
        val dayId = addDay(planId, name)
        val sets = db.workouts().sessionSets(sessionId).filter { it.isCompleted && it.parentSetId == null && it.type.counted }.groupBy { it.sessionExerciseId }
        dao.upsertExercises(
            db.workouts().exercises(sessionId).mapIndexed { i, entry ->
                val done = sets[entry.id].orEmpty()
                val reps = done.mapNotNull { it.reps }
                PlanDayExerciseEntity(
                    planDayId = dayId, exerciseId = entry.exerciseId, sortOrder = i, targetSets = done.size.coerceAtLeast(1),
                    targetRepMin = reps.minOrNull(), targetRepMax = reps.maxOrNull(), restSeconds = entry.restSecondsOverride,
                    supersetGroup = entry.supersetGroup, createdAt = now(), updatedAt = now(),
                )
            },
        )
        dayId
    }

    suspend fun setWeekdays(dayId: String, mask: Int) = db.withTransaction {
        dao.day(dayId)?.let { dao.upsertDays(listOf(it.copy(weekdays = mask, updatedAt = now()))) }
    }

    suspend fun editExercise(id: String, edit: (PlanDayExerciseEntity) -> PlanDayExerciseEntity) = db.withTransaction {
        dao.dayExercise(id)?.let { dao.upsertExercises(listOf(edit(it).copy(updatedAt = now()))) }
    }

    suspend fun reorderExercises(dayId: String, ids: List<String>) = db.withTransaction {
        val byId = dao.dayExercises(dayId).associateBy { it.id }
        dao.upsertExercises(ids.mapNotNull { byId[it] }.mapIndexed { i, row -> row.copy(sortOrder = i, updatedAt = now()) })
    }

    suspend fun supersetWithNext(dayId: String, id: String) = db.withTransaction {
        val rows = dao.dayExercises(dayId)
        val index = rows.indexOfFirst { it.id == id }
        val next = rows.getOrNull(index + 1) ?: return@withTransaction
        val group = rows[index].supersetGroup ?: next.supersetGroup ?: ((rows.mapNotNull { it.supersetGroup }.maxOrNull() ?: 0) + 1)
        dao.upsertExercises(listOf(rows[index], next).map { it.copy(supersetGroup = group, updatedAt = now()) })
    }

    suspend fun leaveSuperset(dayId: String, id: String) = db.withTransaction {
        editExercise(id) { it.copy(supersetGroup = null) }
        val lonely = dao.dayExercises(dayId).filter { it.supersetGroup != null }.groupBy { it.supersetGroup }.values.filter { it.size == 1 }.flatten()
        dao.upsertExercises(lonely.map { it.copy(supersetGroup = null, updatedAt = now()) })
    }
}
