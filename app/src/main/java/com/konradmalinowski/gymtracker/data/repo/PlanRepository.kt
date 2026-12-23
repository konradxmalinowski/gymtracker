package com.konradmalinowski.gymtracker.data.repo

import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.db.ExerciseEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseMuscleEntity
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.PlanDayEntity
import com.konradmalinowski.gymtracker.data.db.PlanDayExerciseEntity
import com.konradmalinowski.gymtracker.data.db.PlanDayRow
import com.konradmalinowski.gymtracker.data.db.PlanEntity
import com.konradmalinowski.gymtracker.data.transfer.PlanFile
import com.konradmalinowski.gymtracker.data.transfer.PlanFileCustom
import com.konradmalinowski.gymtracker.data.transfer.PlanFileDay
import com.konradmalinowski.gymtracker.data.transfer.PlanFileExercise
import com.konradmalinowski.gymtracker.domain.ReadyPlan
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.fold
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

    /** Returns null when the catalog has not been loaded, which leaves nothing to build the plan from. */
    suspend fun addReady(ready: ReadyPlan): String? = db.withTransaction {
        val bySlug = db.exercises().catalog().associateBy { it.catalogSlug }
        if (bySlug.isEmpty()) return@withTransaction null
        val planId = create(ready.name, ready.description)
        ready.days.forEach { day ->
            val dayId = addDay(planId, day.name)
            setWeekdays(dayId, day.weekdays)
            dao.upsertExercises(
                day.exercises.mapIndexedNotNull { i, item ->
                    val exercise = bySlug[item.slug] ?: return@mapIndexedNotNull null
                    PlanDayExerciseEntity(
                        planDayId = dayId, exerciseId = exercise.id, sortOrder = i, targetSets = item.sets,
                        targetRepMin = item.low, targetRepMax = item.high, restSeconds = item.restSeconds, createdAt = now(), updatedAt = now(),
                    )
                },
            )
        }
        planId
    }

    suspend fun toFile(id: String): PlanFile? = db.withTransaction {
        val plan = dao.plan(id) ?: return@withTransaction null
        PlanFile(
            name = plan.name, description = plan.description,
            days = dao.days(id).map { day ->
                PlanFileDay(
                    day.name, day.note, day.weekdays,
                    dao.dayExercises(day.id).mapNotNull { row ->
                        val exercise = db.exercises().find(row.exerciseId) ?: return@mapNotNull null
                        val custom = if (exercise.catalogSlug != null) null else {
                            val muscles = db.exercises().muscles(exercise.id)
                            PlanFileCustom(
                                exercise.trackingType, exercise.equipmentSlug,
                                muscles.filter { it.role == "primary" }.map { it.muscleSlug }, muscles.filter { it.role != "primary" }.map { it.muscleSlug }, exercise.instructions,
                            )
                        }
                        PlanFileExercise(
                            exercise.catalogSlug, exercise.nameEn, row.targetSets, row.targetRepMin, row.targetRepMax, row.targetRpe,
                            row.restSeconds, row.supersetGroup, row.note, custom,
                        )
                    },
                )
            },
        )
    }

    /** Exercises this phone does not know are created as custom ones, so the plan arrives complete. */
    suspend fun addFile(file: PlanFile): String = db.withTransaction {
        val all = db.exercises().catalog() + db.exercises().all()
        val bySlug = all.filter { it.catalogSlug != null }.associateBy { it.catalogSlug }
        val byName = all.associateBy { it.nameEn.fold() }.toMutableMap()
        val planId = create(file.name.ifBlank { tr("Shared plan", "Udostępniony plan") }, file.description.orEmpty())
        file.days.forEach { day ->
            val dayId = addDay(planId, day.name)
            editDay(dayId, day.name, day.note.orEmpty())
            setWeekdays(dayId, day.weekdays)
            dao.upsertExercises(
                day.exercises.mapIndexed { i, item ->
                    val exercise = item.slug?.let { bySlug[it] } ?: byName.getOrPut(item.name.fold()) { createExercise(item) }
                    PlanDayExerciseEntity(
                        planDayId = dayId, exerciseId = exercise.id, sortOrder = i, targetSets = item.sets, targetRepMin = item.repMin, targetRepMax = item.repMax,
                        targetRpe = item.rpe, restSeconds = item.restSeconds, supersetGroup = item.superset, note = item.note, createdAt = now(), updatedAt = now(),
                    )
                },
            )
        }
        planId
    }

    private suspend fun createExercise(item: PlanFileExercise): ExerciseEntity {
        val custom = item.custom ?: PlanFileCustom()
        val exercise = ExerciseEntity(
            source = "custom", nameEn = item.name, nameSearch = item.name.fold(), trackingType = TrackingType.of(custom.trackingType).key,
            equipmentSlug = custom.equipment, instructions = custom.instructions, createdAt = now(), updatedAt = now(),
        )
        db.exercises().upsert(listOf(exercise))
        db.exercises().upsertMuscles(
            custom.primaryMuscles.distinct().map { ExerciseMuscleEntity(exercise.id, it, "primary") } +
                (custom.secondaryMuscles.distinct() - custom.primaryMuscles.toSet()).map { ExerciseMuscleEntity(exercise.id, it, "secondary") },
        )
        return exercise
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
