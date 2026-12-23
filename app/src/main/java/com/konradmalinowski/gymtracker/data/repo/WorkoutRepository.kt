package com.konradmalinowski.gymtracker.data.repo

import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.db.ActiveStateEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseUserDataEntity
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.RecordEntity
import com.konradmalinowski.gymtracker.data.db.RecordRow
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.db.SessionExerciseEntity
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.settings.Settings
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.deloadSets
import com.konradmalinowski.gymtracker.domain.deloadWeight
import com.konradmalinowski.gymtracker.domain.isDeload
import com.konradmalinowski.gymtracker.domain.newId
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.volumeOf
import com.konradmalinowski.gymtracker.domain.warmupSets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class LoggedExercise(
    val entry: SessionExerciseEntity,
    val exercise: ExerciseEntity?,
    val userData: ExerciseUserDataEntity?,
    /** Parents in order, each followed by its drop segments. */
    val sets: List<SetEntity>,
)

data class SessionDetail(val session: SessionEntity, val exercises: List<LoggedExercise>)

data class SetCompletion(val records: List<RecordEntity>, val restSeconds: Int?)

/** Name in the language of the app. Exercises people add themselves have only one. */
val ExerciseEntity.title get() = tr(nameEn, namePl ?: nameEn)

val SetEntity.type get() = SetType.of(setType)
val SetEntity.values get() = SetValues(weightKg, reps, durationSeconds, distanceM, rpe)

fun orderSets(sets: List<SetEntity>): List<SetEntity> {
    val drops = sets.filter { it.parentSetId != null }.groupBy { it.parentSetId }
    return sets.filter { it.parentSetId == null }.sortedWith(compareBy({ it.setIndex }, { it.createdAt }, { it.id }))
        .flatMap { parent -> listOf(parent) + drops[parent.id].orEmpty().sortedWith(compareBy({ it.createdAt }, { it.id })) }
}

/** "1", "2", and "2.1" for the first drop of set 2. Expects [orderSets] order. */
fun setLabels(ordered: List<SetEntity>): Map<String, String> {
    var parent = 0
    var drop = 0
    return ordered.associate { set ->
        if (set.parentSetId == null) {
            parent++
            drop = 0
            set.id to "$parent"
        } else {
            drop++
            set.id to "$parent.$drop"
        }
    }
}

@Singleton
class WorkoutRepository @Inject constructor(
    private val db: GymDatabase,
    private val settings: SettingsRepository,
    private val records: RecordRepository,
) {
    private val dao = db.workouts()
    private fun now() = System.currentTimeMillis()

    val active: Flow<SessionEntity?> = dao.observeActive()
    fun history(limit: Int = Int.MAX_VALUE) = dao.observeHistory(limit)
    fun lastOfDay(planDayId: String) = dao.observeLastOfDay(planDayId)
    fun timerState(sessionId: String) = dao.observeState(sessionId)
    fun sessionRecords(sessionId: String): Flow<List<RecordRow>> = db.records().observeForSession(sessionId).map { rows ->
        rows.groupBy { Triple(it.record.exerciseId, it.record.recordType, it.record.repBucket) }.values.map { it.last() }
    }

    fun detail(sessionId: String): Flow<SessionDetail?> = combine(
        dao.observeSession(sessionId),
        dao.observeExercises(sessionId),
        dao.observeSets(sessionId),
        db.exercises().observeForSession(sessionId),
        db.exercises().observeUserDataForSession(sessionId),
    ) { session, entries, sets, exercises, userData ->
        if (session == null || session.status == "discarded") return@combine null
        val setsByEntry = sets.groupBy { it.sessionExerciseId }
        val exerciseById = exercises.associateBy { it.id }
        val dataById = userData.associateBy { it.exerciseId }
        SessionDetail(
            session,
            entries.map {
                LoggedExercise(it, exerciseById[it.exerciseId], dataById[it.exerciseId], orderSets(setsByEntry[it.id].orEmpty()))
            },
        )
    }

    suspend fun exerciseOfEntry(entryId: String) = dao.exercise(entryId)?.let { db.exercises().find(it.exerciseId) }
    suspend fun activeSession() = dao.active()
    suspend fun lastSets(exerciseId: String, session: String) = dao.lastSets(exerciseId, session)
    suspend fun previousOfDay(session: SessionEntity) = session.planDayId?.let { dao.previousOfDay(it, session.startedAt) }

    private fun newSession(title: String, at: Long = now()) = SessionEntity(
        title = title,
        startedAt = at,
        localDate = at.toLocalDate().toString(),
        tzOffsetMinutes = ZoneId.systemDefault().rules.getOffset(java.time.Instant.ofEpochMilli(at)).totalSeconds / 60,
        createdAt = at,
        updatedAt = at,
    )

    /** Returns the running workout when there is one: only a single workout can be in progress. */
    suspend fun startEmpty(): String = db.withTransaction {
        dao.active()?.id ?: newSession(tr("Quick start", "Szybki start")).copy(isDeload = isDeload(settings.current().deloadUntil, LocalDate.now())).also { dao.insertSession(it) }.id
    }

    suspend fun startFromPlanDay(planDayId: String): String = db.withTransaction {
        dao.active()?.let { return@withTransaction it.id }
        val day = requireNotNull(db.plans().day(planDayId)) { "Plan day not found" }
        val options = settings.current()
        val plan = db.plans().plan(day.planId)
        val session = newSession(day.name).copy(
            planId = plan?.id,
            planDayId = day.id,
            planNameSnapshot = plan?.name,
            planDayNameSnapshot = day.name,
            isDeload = isDeload(options.deloadUntil, LocalDate.now()),
        )
        dao.insertSession(session)
        val planned = db.plans().dayExercises(planDayId)
        val entries = planned.mapIndexed { index, row ->
            entryFor(session.id, row.exerciseId, index).copy(supersetGroup = row.supersetGroup, restSecondsOverride = row.restSeconds, note = row.note)
        }
        dao.upsertExercises(entries)
        entries.zip(planned).forEach { (entry, row) -> prepareSets(entry, row.targetSets ?: 1, session.isDeload, options) }
        session.id
    }

    /** Lays out unticked sets filled with last time's numbers. [finish] drops the ones nobody ticked. */
    private suspend fun prepareSets(entry: SessionExerciseEntity, planned: Int, deload: Boolean, options: Settings) {
        val count = if (deload) deloadSets(planned) else planned
        val last = dao.lastSets(entry.exerciseId, entry.sessionId).filter { SetType.of(it.setType).counted }
        dao.upsertSets(
            List(count) { index ->
                val source = last.getOrNull(index) ?: last.lastOrNull()
                SetEntity(
                    sessionExerciseId = entry.id, sessionId = entry.sessionId, exerciseId = entry.exerciseId, setIndex = index,
                    weightKg = source?.weightKg?.let { if (deload) deloadWeight(it, options.weightUnit) else it }, reps = source?.reps, durationSeconds = source?.durationSeconds, distanceM = source?.distanceM,
                    performedAt = now(), createdAt = now(), updatedAt = now(),
                )
            },
        )
        if (options.autoWarmup && db.exercises().find(entry.exerciseId)?.mechanic == "compound") addWarmup(entry.id)
    }

    /**
     * Puts warm-up sets in front, worked out from the first set still to do. Warm-ups nobody ticked yet are replaced.
     * Returns the previous sets for undo, or null when there is no weight to work from.
     */
    suspend fun addWarmup(entryId: String): List<SetEntity>? = db.withTransaction {
        val entry = dao.exercise(entryId) ?: return@withTransaction null
        val exercise = db.exercises().find(entry.exerciseId) ?: return@withTransaction null
        if (TrackingType.of(exercise.trackingType) != TrackingType.WEIGHT_REPS) return@withTransaction null
        val before = dao.exerciseSets(entryId)
        val parents = orderSets(before).filter { it.parentSetId == null }
        val counted = parents.filter { it.type.counted }
        val working = (counted.firstOrNull { !it.isCompleted } ?: counted.firstOrNull())?.weightKg ?: return@withTransaction null
        val options = settings.current()
        val bar = when (exercise.equipmentSlug) {
            "barbell" -> options.barWeightKg
            "e-z curl bar" -> options.ezBarWeightKg
            else -> 0.0
        }
        val steps = warmupSets(working, bar, options.weightUnit).ifEmpty { return@withTransaction null }
        val at = now()
        val stale = parents.filter { it.type == SetType.WARMUP && !it.isCompleted }
        stale.forEach { dao.softDeleteSet(it.id, at) }
        val (ticked, rest) = (parents - stale.toSet()).partition { it.type == SetType.WARMUP }
        val added = steps.map {
            SetEntity(
                sessionExerciseId = entry.id, sessionId = entry.sessionId, exerciseId = entry.exerciseId, setIndex = 0, setType = SetType.WARMUP.key,
                weightKg = it.weightKg, reps = it.reps, performedAt = at, createdAt = at, updatedAt = at,
            )
        }
        dao.upsertSets((ticked + added + rest).mapIndexed { index, set -> set.copy(setIndex = index, updatedAt = at) })
        before
    }

    suspend fun undoWarmup(entryId: String, before: List<SetEntity>) = db.withTransaction {
        val kept = before.mapTo(mutableSetOf()) { it.id }
        val now = dao.exerciseSets(entryId)
        now.filter { it.id !in kept && it.type == SetType.WARMUP && !it.isCompleted }.forEach { dao.softDeleteSet(it.id, now()) }
        dao.upsertSets(before.filter { it.type == SetType.WARMUP && !it.isCompleted }.map { it.copy(updatedAt = now()) })
    }

    /** Lays the same workout out again, with the numbers lifted then. Null when another workout is running. */
    suspend fun repeat(sessionId: String): String? = db.withTransaction {
        if (dao.active() != null) return@withTransaction null
        val source = dao.session(sessionId) ?: return@withTransaction null
        val options = settings.current()
        val session = newSession(source.title).copy(
            planId = source.planId, planDayId = source.planDayId, planNameSnapshot = source.planNameSnapshot,
            planDayNameSnapshot = source.planDayNameSnapshot, isDeload = isDeload(options.deloadUntil, LocalDate.now()),
        )
        dao.insertSession(session)
        val sets = dao.sessionSets(sessionId).groupBy { it.sessionExerciseId }
        dao.exercises(sessionId).filter { db.exercises().find(it.exerciseId)?.deletedAt == null }.forEachIndexed { index, old ->
            val entry = entryFor(session.id, old.exerciseId, index)
                .copy(supersetGroup = old.supersetGroup, restSecondsOverride = old.restSecondsOverride)
            dao.upsertExercises(listOf(entry))
            val ids = mutableMapOf<String, String>()
            val copies = orderSets(sets[old.id].orEmpty()).map { set ->
                val id = newId().also { ids[set.id] = it }
                set.copy(
                    id = id, sessionExerciseId = entry.id, sessionId = session.id, parentSetId = set.parentSetId?.let { ids[it] },
                    weightKg = set.weightKg?.let { if (session.isDeload) deloadWeight(it, options.weightUnit) else it },
                    rpe = null, note = null, isCompleted = false, completedAt = null, performedAt = now(), createdAt = now(), updatedAt = now(),
                )
            }
            val kept = if (session.isDeload) deloadSets(copies.count { it.type.counted && it.parentSetId == null }) else Int.MAX_VALUE
            val dropped = copies.filter { it.type.counted && it.parentSetId == null }.drop(kept).mapTo(mutableSetOf()) { it.id }
            dao.upsertSets(copies.filter { it.id !in dropped && it.parentSetId !in dropped })
        }
        dissolveLoneSupersets(session.id)
        session.id
    }

    /** Work already ticked stays with the old exercise; only what is still open moves to the new one. */
    suspend fun swapExercise(entryId: String, exerciseId: String) = db.withTransaction {
        val entry = dao.exercise(entryId) ?: return@withTransaction
        if (entry.exerciseId == exerciseId) return@withTransaction
        val options = settings.current()
        val at = now()
        val sets = dao.exerciseSets(entryId)
        val open = sets.filter { !it.isCompleted && it.parentSetId == null }
        val started = sets.any { it.isCompleted }
        sets.filter { !it.isCompleted }.forEach { dao.softDeleteSet(it.id, at) }
        val fresh = entryFor(entry.sessionId, exerciseId, entry.sortOrder + if (started) 1 else 0)
            .copy(supersetGroup = entry.supersetGroup, restSecondsOverride = entry.restSecondsOverride)
        if (started) {
            dao.upsertExercises(dao.exercises(entry.sessionId).filter { it.sortOrder > entry.sortOrder }.map { it.copy(sortOrder = it.sortOrder + 1, updatedAt = at) })
        } else {
            dao.upsertExercises(listOf(entry.copy(deletedAt = at, updatedAt = at)))
        }
        dao.upsertExercises(listOf(fresh))
        // The set count is already the reduced one in a deload week.
        prepareSets(fresh, open.count { it.type.counted }.coerceAtLeast(1), deload = false, options)
        if (dao.session(entry.sessionId)?.isDeload == true) {
            dao.upsertSets(dao.exerciseSets(fresh.id).map { it.copy(weightKg = it.weightKg?.let { kg -> deloadWeight(kg, options.weightUnit) }) })
        }
    }

    /** Logs a workout after the fact. It stays editable from history. */
    suspend fun createPast(date: LocalDate, title: String): String = db.withTransaction {
        val at = LocalDateTime.of(date, java.time.LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val session = newSession(title, at).copy(
            status = "completed", finishedAt = at, durationSeconds = 0, totalVolumeKg = 0.0, totalSets = 0, totalReps = 0,
            createdAt = now(), updatedAt = now(),
        )
        dao.insertSession(session)
        session.id
    }

    private suspend fun entryFor(sessionId: String, exerciseId: String, order: Int): SessionExerciseEntity {
        val exercise = requireNotNull(db.exercises().find(exerciseId)) { "Exercise not found" }
        val name = db.exercises().userData(exerciseId)?.displayNameOverride
            ?: exercise.title
        return SessionExerciseEntity(
            sessionId = sessionId, exerciseId = exerciseId, exerciseNameSnapshot = name, sortOrder = order,
            createdAt = now(), updatedAt = now(),
        )
    }

    suspend fun addExercises(sessionId: String, exerciseIds: List<String>) = db.withTransaction {
        val start = (dao.exercises(sessionId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        val entries = exerciseIds.mapIndexed { i, id -> entryFor(sessionId, id, start + i) }
        dao.upsertExercises(entries)
        val session = dao.session(sessionId)
        if (session?.status == "in_progress") entries.forEach { prepareSets(it, 1, session.isDeload, settings.current()) }
    }

    /** Returns the deletion timestamp, which [restoreExercise] needs to bring back exactly these sets. */
    suspend fun removeExercise(id: String): Long = db.withTransaction {
        val at = now()
        val entry = dao.exercise(id) ?: return@withTransaction at
        dao.upsertExercises(listOf(entry.copy(deletedAt = at, updatedAt = at)))
        dao.softDeleteSetsOf(id, at)
        dissolveLoneSupersets(entry.sessionId)
        refresh(entry.sessionId, setOf(entry.exerciseId))
        at
    }

    suspend fun restoreExercise(id: String, deletedAt: Long) = db.withTransaction {
        val entry = dao.exercise(id) ?: return@withTransaction
        dao.upsertExercises(listOf(entry.copy(deletedAt = null, updatedAt = now())))
        dao.restoreSetsOf(id, deletedAt, now())
        refresh(entry.sessionId, setOf(entry.exerciseId))
    }

    suspend fun reorderExercises(sessionId: String, orderedIds: List<String>) = db.withTransaction {
        val byId = dao.exercises(sessionId).associateBy { it.id }
        dao.upsertExercises(orderedIds.mapNotNull { byId[it] }.mapIndexed { i, e -> e.copy(sortOrder = i, updatedAt = now()) })
    }

    suspend fun supersetWithNext(sessionId: String, id: String) = db.withTransaction {
        val entries = dao.exercises(sessionId)
        val index = entries.indexOfFirst { it.id == id }
        val next = entries.getOrNull(index + 1) ?: return@withTransaction
        val current = entries[index]
        val group = current.supersetGroup ?: next.supersetGroup ?: ((entries.mapNotNull { it.supersetGroup }.maxOrNull() ?: 0) + 1)
        dao.upsertExercises(
            entries.filter { it.id == current.id || it.id == next.id || (next.supersetGroup != null && it.supersetGroup == next.supersetGroup) }
                .map { it.copy(supersetGroup = group, updatedAt = now()) },
        )
    }

    suspend fun leaveSuperset(id: String) = db.withTransaction {
        val entry = dao.exercise(id) ?: return@withTransaction
        dao.upsertExercises(listOf(entry.copy(supersetGroup = null, updatedAt = now())))
        dissolveLoneSupersets(entry.sessionId)
    }

    private suspend fun dissolveLoneSupersets(sessionId: String) {
        val lonely = dao.exercises(sessionId).filter { it.supersetGroup != null }.groupBy { it.supersetGroup }.values.filter { it.size == 1 }.flatten()
        dao.upsertExercises(lonely.map { it.copy(supersetGroup = null, updatedAt = now()) })
    }

    suspend fun setExerciseNote(id: String, note: String) = db.withTransaction {
        dao.exercise(id)?.let { dao.upsertExercises(listOf(it.copy(note = note.trim().ifEmpty { null }, updatedAt = now()))) }
    }

    suspend fun setExerciseRest(id: String, seconds: Int?) = db.withTransaction {
        dao.exercise(id)?.let { dao.upsertExercises(listOf(it.copy(restSecondsOverride = seconds, updatedAt = now()))) }
    }

    /** A new set starts from the previous one in this workout, or from the last time this exercise was trained. */
    suspend fun addSet(sessionExerciseId: String, type: SetType? = null, values: SetValues? = null): String? = db.withTransaction {
        val entry = dao.exercise(sessionExerciseId) ?: return@withTransaction null
        val parents = dao.exerciseSets(sessionExerciseId).filter { it.parentSetId == null }
        val previous = parents.lastOrNull()
        val source = values ?: previous?.values
            ?: dao.lastSets(entry.exerciseId, entry.sessionId).firstOrNull()?.let { SetValues(it.weightKg, it.reps, it.durationSeconds, it.distanceM) }
            ?: SetValues()
        val session = dao.session(entry.sessionId)
        val past = session?.status == "completed"
        val at = if (past) max(session!!.startedAt, parents.maxOfOrNull { it.performedAt + 1 } ?: 0L) else now()
        val set = SetEntity(
            sessionExerciseId = entry.id,
            sessionId = entry.sessionId,
            exerciseId = entry.exerciseId,
            setIndex = (previous?.setIndex ?: -1) + 1,
            setType = (type ?: previous?.type ?: SetType.NORMAL).key,
            weightKg = source.weightKg,
            reps = source.reps,
            durationSeconds = source.durationSeconds,
            distanceM = source.distanceM,
            isCompleted = past,
            completedAt = if (past) at else null,
            performedAt = at,
            createdAt = now(),
            updatedAt = now(),
        )
        dao.upsertSets(listOf(set))
        if (past) refresh(entry.sessionId, setOf(entry.exerciseId))
        set.id
    }

    suspend fun addDrop(parentId: String): String? = db.withTransaction {
        val parent = dao.set(parentId) ?: return@withTransaction null
        val source = dao.exerciseSets(parent.sessionExerciseId).lastOrNull { it.parentSetId == parentId } ?: parent
        val past = dao.session(parent.sessionId)?.status == "completed"
        val drop = source.copy(
            id = newId(), parentSetId = parentId, setType = SetType.DROP.key, rpe = null, note = null,
            isCompleted = past, completedAt = if (past) source.completedAt else null, createdAt = now(), updatedAt = now(),
        )
        dao.upsertSets(listOf(drop))
        if (past) refresh(parent.sessionId, setOf(parent.exerciseId))
        drop.id
    }

    suspend fun updateSet(id: String, edit: (SetEntity) -> SetEntity) = db.withTransaction {
        val set = dao.set(id) ?: return@withTransaction
        dao.upsertSets(listOf(edit(set).copy(updatedAt = now())))
        if (set.isCompleted) refresh(set.sessionId, setOf(set.exerciseId))
    }

    suspend fun completeSet(id: String, values: SetValues): SetCompletion? = db.withTransaction {
        val set = dao.set(id) ?: return@withTransaction null
        val at = now()
        dao.upsertSets(
            listOf(
                set.copy(
                    weightKg = values.weightKg, reps = values.reps, durationSeconds = values.durationSeconds,
                    distanceM = values.distanceM, rpe = values.rpe,
                    isCompleted = true, completedAt = at, performedAt = at, updatedAt = at,
                ),
            ),
        )
        // The first time an exercise is trained there is nothing to prefill, so the set just done fills the ones after it.
        val blank = dao.exerciseSets(set.sessionExerciseId).filter { !it.isCompleted && it.setIndex > set.setIndex && it.values == SetValues() }
        dao.upsertSets(
            blank.map { it.copy(weightKg = values.weightKg, reps = values.reps, durationSeconds = values.durationSeconds, distanceM = values.distanceM, updatedAt = at) },
        )
        records.rebuild(set.exerciseId)
        val beaten = db.records().current(set.exerciseId).filter { it.workoutSetId == id && it.previousValue != null }
        SetCompletion(beaten, restAfter(set))
    }

    suspend fun uncompleteSet(id: String) = db.withTransaction {
        val set = dao.set(id) ?: return@withTransaction
        dao.upsertSets(listOf(set.copy(isCompleted = false, completedAt = null, updatedAt = now())))
        records.rebuild(set.exerciseId)
    }

    /** Null means "go straight to the next exercise": rest in a superset comes only after its last member. */
    private suspend fun restAfter(set: SetEntity): Int? {
        val entries = dao.exercises(set.sessionId)
        val entry = entries.firstOrNull { it.id == set.sessionExerciseId } ?: return null
        val group = entry.supersetGroup
        if (group != null && entries.last { it.supersetGroup == group }.id != entry.id) return null
        return entry.restSecondsOverride
            ?: db.exercises().userData(set.exerciseId)?.defaultRestSeconds
            ?: settings.current().defaultRestSeconds
    }

    suspend fun deleteSet(id: String): Long = db.withTransaction {
        val at = now()
        val set = dao.set(id) ?: return@withTransaction at
        dao.softDeleteSet(id, at)
        refresh(set.sessionId, setOf(set.exerciseId))
        at
    }

    suspend fun restoreSet(id: String, deletedAt: Long) = db.withTransaction {
        val set = dao.set(id) ?: return@withTransaction
        dao.restoreSet(id, deletedAt, now())
        refresh(set.sessionId, setOf(set.exerciseId))
    }

    /** Sets that were never ticked off, and exercises left without any, are dropped here, so history holds only work that was done. */
    suspend fun finish(sessionId: String) {
        val options = settings.current()
        db.withTransaction {
            val session = dao.session(sessionId)?.takeIf { it.status == "in_progress" } ?: return@withTransaction
            // A workout left open overnight ended with its last set, not with the tap on Finish.
            val at = if (isStale(session, options.staleAfterHours)) {
                dao.sessionSets(sessionId).mapNotNull { it.completedAt }.maxOrNull() ?: now()
            } else {
                now()
            }
            dao.sessionSets(sessionId).filter { !it.isCompleted }.forEach { dao.softDeleteSet(it.id, at) }
            val trained = dao.sessionSets(sessionId).mapTo(mutableSetOf()) { it.sessionExerciseId }
            dao.upsertExercises(dao.exercises(sessionId).filter { it.id !in trained }.map { it.copy(deletedAt = at, updatedAt = at) })
            dissolveLoneSupersets(sessionId)
            val duration = max(0, (at - session.startedAt - session.pausedMs) / 1000).toInt()
            dao.updateSession(
                session.copy(
                    status = "completed", finishedAt = at, durationSeconds = duration,
                    estimatedKcal = if (options.showCalories) (duration / 60.0 * KCAL_PER_MINUTE).roundToInt() else null,
                    updatedAt = at,
                ),
            )
            dao.clearState()
            refresh(sessionId, dao.exercises(sessionId).mapTo(mutableSetOf()) { it.exerciseId })
        }
    }

    suspend fun discard(sessionId: String) = db.withTransaction {
        val session = dao.session(sessionId) ?: return@withTransaction
        dao.updateSession(session.copy(status = "discarded", finishedAt = now(), updatedAt = now()))
        dao.clearState()
        dao.exercises(sessionId).map { it.exerciseId }.distinct().forEach { records.rebuild(it) }
    }

    suspend fun delete(sessionId: String) {
        db.withTransaction {
            val exercises = dao.exercises(sessionId).map { it.exerciseId }.distinct()
            dao.deleteSession(sessionId)
            exercises.forEach { records.rebuild(it) }
            dao.refreshLastPerformed()
        }
        settings.queueHealthDeletes(listOf(sessionId))
    }

    suspend fun rename(sessionId: String, title: String) = editSession(sessionId) { it.copy(title = title.trim().ifEmpty { it.title }) }
    suspend fun setNotes(sessionId: String, notes: String) = editSession(sessionId) { it.copy(notes = notes.trim().ifEmpty { null }) }
    suspend fun setDuration(sessionId: String, seconds: Int) =
        editSession(sessionId) { it.copy(durationSeconds = seconds, finishedAt = it.startedAt + seconds * 1000L) }

    private suspend fun editSession(id: String, edit: (SessionEntity) -> SessionEntity) = db.withTransaction {
        dao.session(id)?.let { dao.updateSession(edit(it).copy(updatedAt = now())) }
    }

    private suspend fun refresh(sessionId: String, exerciseIds: Set<String>) {
        dao.session(sessionId)?.takeIf { it.status == "completed" }?.let { session ->
            dao.updateSession(withTotals(session, dao.sessionSets(sessionId)).copy(updatedAt = now()))
            dao.ensureUserData(now())
            dao.refreshLastPerformed()
        }
        exerciseIds.forEach { records.rebuild(it) }
    }

    suspend fun setTimer(sessionId: String, deadline: Long?, totalSeconds: Int?) =
        dao.upsertState(ActiveStateEntity(sessionId, deadline, totalSeconds, null, now()))

    companion object {
        private const val KCAL_PER_MINUTE = 5

        fun isStale(session: SessionEntity, hours: Int, now: Long = System.currentTimeMillis()) = now - session.startedAt >= hours * 3_600_000L

        fun withTotals(session: SessionEntity, sets: List<SetEntity>): SessionEntity {
            val done = sets.filter { it.isCompleted && it.deletedAt == null }
            return session.copy(
                totalVolumeKg = done.sumOf { volumeOf(it.type, it.weightKg, it.reps) },
                totalSets = done.count { it.type.counted },
                totalReps = done.sumOf { it.reps ?: 0 },
            )
        }
    }
}
