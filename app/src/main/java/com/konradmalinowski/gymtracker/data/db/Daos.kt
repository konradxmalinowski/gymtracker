package com.konradmalinowski.gymtracker.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Own name first, then the Polish one while the app is in Polish. Needs `e` = exercise and `u` = exercise_user_data. */
private const val TITLE =
    "COALESCE(u.display_name_override, (SELECT e.name_pl FROM language WHERE polish = 1), e.name_en)"

data class ExerciseRow(
    val id: String,
    @ColumnInfo(name = "display_name") val name: String,
    @ColumnInfo(name = "name_search") val nameSearch: String,
    val source: String,
    val category: String?,
    val mechanic: String?,
    val level: String?,
    @ColumnInfo(name = "equipment_slug") val equipment: String?,
    @ColumnInfo(name = "body_part") val bodyPart: String?,
    @ColumnInfo(name = "tracking_type") val trackingType: String,
    val images: String,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "last_performed_at") val lastPerformedAt: Long?,
    val muscles: String?,
    @ColumnInfo(name = "helping_muscles") val helpingMuscles: String?,
)

@Dao
interface ExerciseDao {
    @Query(
        """
        SELECT e.id, $TITLE AS display_name, e.name_search, e.source, e.category,
               e.mechanic, e.level, e.equipment_slug, e.body_part, e.tracking_type, e.images,
               COALESCE(u.is_favorite, 0) AS is_favorite, u.last_performed_at,
               (SELECT GROUP_CONCAT(m.muscle_slug, '|') FROM exercise_muscle m
                WHERE m.exercise_id = e.id AND m.role = 'primary') AS muscles,
               (SELECT GROUP_CONCAT(m.muscle_slug, '|') FROM exercise_muscle m
                WHERE m.exercise_id = e.id AND m.role = 'secondary') AS helping_muscles
        FROM exercise e LEFT JOIN exercise_user_data u ON u.exercise_id = e.id
        WHERE e.deleted_at IS NULL
        ORDER BY display_name COLLATE NOCASE
        """,
    )
    fun observeLibrary(): Flow<List<ExerciseRow>>

    @Query("SELECT * FROM exercise WHERE id = :id")
    fun observe(id: String): Flow<ExerciseEntity?>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun find(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercise WHERE id IN (SELECT exercise_id FROM session_exercise WHERE session_id = :sessionId)")
    fun observeForSession(sessionId: String): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercise WHERE source = 'catalog'")
    suspend fun catalog(): List<ExerciseEntity>

    @Query("SELECT COUNT(*) FROM exercise WHERE source = 'catalog'")
    suspend fun catalogSize(): Int

    @Query("SELECT * FROM exercise WHERE deleted_at IS NULL")
    suspend fun all(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise_user_data WHERE exercise_id = :id")
    fun observeUserData(id: String): Flow<ExerciseUserDataEntity?>

    @Query("SELECT * FROM exercise_user_data WHERE exercise_id = :id")
    suspend fun userData(id: String): ExerciseUserDataEntity?

    @Query("SELECT * FROM exercise_user_data WHERE exercise_id IN (SELECT exercise_id FROM session_exercise WHERE session_id = :sessionId)")
    fun observeUserDataForSession(sessionId: String): Flow<List<ExerciseUserDataEntity>>

    @Query("SELECT * FROM exercise_muscle WHERE exercise_id = :id")
    fun observeMuscles(id: String): Flow<List<ExerciseMuscleEntity>>

    @Query("SELECT * FROM exercise_muscle WHERE exercise_id = :id")
    suspend fun muscles(id: String): List<ExerciseMuscleEntity>

    @Query("SELECT * FROM exercise_video WHERE exercise_id = :id AND deleted_at IS NULL ORDER BY sort_order, created_at")
    fun observeVideos(id: String): Flow<List<ExerciseVideoEntity>>

    @Upsert suspend fun upsert(rows: List<ExerciseEntity>)
    @Upsert suspend fun upsertUserData(row: ExerciseUserDataEntity)
    @Upsert suspend fun upsertVideo(row: ExerciseVideoEntity)
    @Upsert suspend fun upsertMuscles(rows: List<ExerciseMuscleEntity>)

    @Query("DELETE FROM exercise_muscle WHERE exercise_id IN (:ids)")
    suspend fun clearMuscles(ids: List<String>)

    @Query("UPDATE exercise_video SET deleted_at = :now, updated_at = :now WHERE id = :id")
    suspend fun deleteVideo(id: String, now: Long)

    @Query(
        """
        SELECT COUNT(*) FROM plan_day_exercise pde
        JOIN plan_day d ON d.id = pde.plan_day_id AND d.deleted_at IS NULL
        JOIN plan p ON p.id = d.plan_id AND p.deleted_at IS NULL
        WHERE pde.exercise_id = :id AND pde.deleted_at IS NULL
        """,
    )
    suspend fun planUses(id: String): Int

    @Query("UPDATE exercise SET deleted_at = :now, updated_at = :now WHERE id = :id AND source = 'custom'")
    suspend fun deleteCustom(id: String, now: Long)
}

data class PlanRow(
    val id: String,
    val name: String,
    val description: String?,
    @ColumnInfo(name = "is_active") val isActive: Boolean,
    @ColumnInfo(name = "day_count") val dayCount: Int,
    @ColumnInfo(name = "exercise_count") val exerciseCount: Int,
)

data class PlanDayRow(
    val id: String,
    @ColumnInfo(name = "plan_id") val planId: String,
    val name: String,
    @ColumnInfo(name = "exercise_count") val exerciseCount: Int,
    @ColumnInfo(name = "exercise_names") val exerciseNames: String?,
    @ColumnInfo(name = "last_done") val lastDone: Long?,
    val weekdays: Int = 0,
)

data class PlanExerciseRow(
    val id: String,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    val name: String,
    val images: String,
    @ColumnInfo(name = "tracking_type") val trackingType: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "target_sets") val targetSets: Int?,
    @ColumnInfo(name = "target_rep_min") val targetRepMin: Int?,
    @ColumnInfo(name = "target_rep_max") val targetRepMax: Int?,
    @ColumnInfo(name = "target_rpe") val targetRpe: Double?,
    @ColumnInfo(name = "rest_seconds") val restSeconds: Int?,
    @ColumnInfo(name = "superset_group") val supersetGroup: Int?,
    val note: String?,
)

@Dao
interface PlanDao {
    @Query(
        """
        SELECT p.id, p.name, p.description, p.is_active,
               (SELECT COUNT(*) FROM plan_day d WHERE d.plan_id = p.id AND d.deleted_at IS NULL) AS day_count,
               (SELECT COUNT(*) FROM plan_day_exercise x JOIN plan_day d ON d.id = x.plan_day_id
                WHERE d.plan_id = p.id AND d.deleted_at IS NULL AND x.deleted_at IS NULL) AS exercise_count
        FROM plan p WHERE p.deleted_at IS NULL ORDER BY p.is_active DESC, p.sort_order, p.created_at
        """,
    )
    fun observePlans(): Flow<List<PlanRow>>

    @Query("SELECT * FROM plan WHERE id = :id AND deleted_at IS NULL")
    fun observePlan(id: String): Flow<PlanEntity?>

    @Query("SELECT * FROM plan WHERE id = :id")
    suspend fun plan(id: String): PlanEntity?

    @Query("SELECT * FROM plan WHERE is_active = 1 AND deleted_at IS NULL LIMIT 1")
    fun observeActive(): Flow<PlanEntity?>

    @Query(
        """
        SELECT d.id, d.plan_id, d.name, d.weekdays,
               (SELECT COUNT(*) FROM plan_day_exercise x WHERE x.plan_day_id = d.id AND x.deleted_at IS NULL) AS exercise_count,
               (SELECT GROUP_CONCAT(title, ', ') FROM
                  (SELECT $TITLE AS title FROM plan_day_exercise x
                   JOIN exercise e ON e.id = x.exercise_id
                   LEFT JOIN exercise_user_data u ON u.exercise_id = x.exercise_id
                   WHERE x.plan_day_id = d.id AND x.deleted_at IS NULL ORDER BY x.sort_order)) AS exercise_names,
               (SELECT MAX(s.started_at) FROM workout_session s
                WHERE s.plan_day_id = d.id AND s.status = 'completed' AND s.deleted_at IS NULL) AS last_done
        FROM plan_day d
        WHERE d.plan_id = :planId AND d.deleted_at IS NULL
        ORDER BY d.sort_order, d.created_at
        """,
    )
    fun observeDays(planId: String): Flow<List<PlanDayRow>>

    @Query("SELECT * FROM plan_day WHERE plan_id = :planId AND deleted_at IS NULL ORDER BY sort_order, created_at")
    suspend fun days(planId: String): List<PlanDayEntity>

    @Query("SELECT * FROM plan_day WHERE id = :id AND deleted_at IS NULL")
    fun observeDay(id: String): Flow<PlanDayEntity?>

    @Query("SELECT * FROM plan_day WHERE id = :id")
    suspend fun day(id: String): PlanDayEntity?

    @Query(
        """
        SELECT x.id, x.exercise_id, $TITLE AS name, e.images, e.tracking_type,
               x.sort_order, x.target_sets, x.target_rep_min, x.target_rep_max, x.target_rpe, x.rest_seconds,
               x.superset_group, x.note
        FROM plan_day_exercise x JOIN exercise e ON e.id = x.exercise_id
        LEFT JOIN exercise_user_data u ON u.exercise_id = x.exercise_id
        WHERE x.plan_day_id = :dayId AND x.deleted_at IS NULL ORDER BY x.sort_order, x.created_at
        """,
    )
    fun observeDayExercises(dayId: String): Flow<List<PlanExerciseRow>>

    @Query("SELECT * FROM plan_day_exercise WHERE plan_day_id = :dayId AND deleted_at IS NULL ORDER BY sort_order, created_at")
    suspend fun dayExercises(dayId: String): List<PlanDayExerciseEntity>

    @Query("SELECT * FROM plan_day_exercise WHERE plan_day_id = :dayId AND deleted_at IS NULL")
    fun observeTargets(dayId: String): Flow<List<PlanDayExerciseEntity>>

    @Query("SELECT * FROM plan_day_exercise WHERE id = :id")
    suspend fun dayExercise(id: String): PlanDayExerciseEntity?

    @Query("UPDATE plan SET is_active = 0, updated_at = :now WHERE is_active = 1")
    suspend fun deactivateAll(now: Long)

    @Upsert suspend fun upsertPlan(row: PlanEntity)
    @Upsert suspend fun upsertDays(rows: List<PlanDayEntity>)
    @Upsert suspend fun upsertExercises(rows: List<PlanDayExerciseEntity>)
}

data class SessionRow(
    @Embedded val session: SessionEntity,
    @ColumnInfo(name = "exercise_names") val exerciseNames: String?,
    @ColumnInfo(name = "record_count") val recordCount: Int,
)

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workout_session WHERE status = 'in_progress' LIMIT 1")
    fun observeActive(): Flow<SessionEntity?>

    @Query("SELECT * FROM workout_session WHERE status = 'in_progress' LIMIT 1")
    suspend fun active(): SessionEntity?

    @Query("SELECT * FROM workout_session WHERE updated_at > :since AND status <> 'in_progress' ORDER BY updated_at")
    suspend fun changedSince(since: Long): List<SessionEntity>

    @Query("SELECT * FROM workout_session WHERE id = :id")
    fun observeSession(id: String): Flow<SessionEntity?>

    @Query("SELECT * FROM workout_session WHERE id = :id")
    suspend fun session(id: String): SessionEntity?

    @Query(
        """
        SELECT s.*,
               (SELECT GROUP_CONCAT(title, ', ') FROM
                  (SELECT COALESCE($TITLE, x.exercise_name_snapshot) AS title FROM session_exercise x
                   LEFT JOIN exercise e ON e.id = x.exercise_id
                   LEFT JOIN exercise_user_data u ON u.exercise_id = x.exercise_id
                   WHERE x.session_id = s.id AND x.deleted_at IS NULL ORDER BY x.sort_order)) AS exercise_names,
               (SELECT COUNT(DISTINCT exercise_id || record_type || IFNULL(rep_bucket, '')) FROM personal_record r
                WHERE r.session_id = s.id AND r.previous_value IS NOT NULL) AS record_count
        FROM workout_session s
        WHERE s.status = 'completed' AND s.deleted_at IS NULL
        ORDER BY s.started_at DESC LIMIT :limit
        """,
    )
    fun observeHistory(limit: Int): Flow<List<SessionRow>>

    @Query("SELECT * FROM workout_session WHERE status = 'completed' AND deleted_at IS NULL AND plan_day_id = :dayId ORDER BY started_at DESC LIMIT 1")
    fun observeLastOfDay(dayId: String): Flow<SessionEntity?>

    @Query(
        """
        SELECT * FROM workout_session WHERE plan_day_id = :dayId AND started_at < :before
          AND status = 'completed' AND deleted_at IS NULL ORDER BY started_at DESC LIMIT 1
        """,
    )
    suspend fun previousOfDay(dayId: String, before: Long): SessionEntity?

    @Query("SELECT * FROM workout_session WHERE status = 'completed' AND deleted_at IS NULL ORDER BY started_at")
    suspend fun completedSessions(): List<SessionEntity>

    @Query("SELECT * FROM session_exercise WHERE session_id = :sessionId AND deleted_at IS NULL ORDER BY sort_order, created_at")
    fun observeExercises(sessionId: String): Flow<List<SessionExerciseEntity>>

    @Query("SELECT * FROM session_exercise WHERE session_id = :sessionId AND deleted_at IS NULL ORDER BY sort_order, created_at")
    suspend fun exercises(sessionId: String): List<SessionExerciseEntity>

    @Query("SELECT * FROM session_exercise WHERE id = :id")
    suspend fun exercise(id: String): SessionExerciseEntity?

    @Query("SELECT * FROM workout_set WHERE session_id = :sessionId AND deleted_at IS NULL ORDER BY set_index, created_at, id")
    fun observeSets(sessionId: String): Flow<List<SetEntity>>

    @Query("SELECT * FROM workout_set WHERE session_id = :sessionId AND deleted_at IS NULL ORDER BY set_index, created_at, id")
    suspend fun sessionSets(sessionId: String): List<SetEntity>

    @Query("SELECT * FROM workout_set WHERE session_exercise_id = :id AND deleted_at IS NULL ORDER BY set_index, created_at, id")
    suspend fun exerciseSets(id: String): List<SetEntity>

    @Query("SELECT * FROM workout_set WHERE id = :id")
    suspend fun set(id: String): SetEntity?

    /** Working sets of the workout with the exercise that came before [session]. Deload weeks are skipped, they would drag the loads down. */
    @Query(
        """
        SELECT * FROM v_working_set WHERE exercise_id = :exerciseId AND set_type IN ('normal', 'failure')
          AND session_id = (SELECT session_id FROM v_working_set
                            WHERE exercise_id = :exerciseId AND set_type IN ('normal', 'failure') AND session_id <> :session
                              AND performed_at < (SELECT started_at FROM workout_session WHERE id = :session)
                              AND session_id NOT IN (SELECT id FROM workout_session WHERE is_deload = 1)
                            ORDER BY performed_at DESC LIMIT 1)
        ORDER BY performed_at, id
        """,
    )
    suspend fun lastSets(exerciseId: String, session: String): List<WorkingSetView>

    @Query("SELECT * FROM v_working_set WHERE exercise_id = :exerciseId ORDER BY performed_at, id")
    fun observeWorkingSets(exerciseId: String): Flow<List<WorkingSetView>>

    /** Record-eligible sets in the order they were lifted, including the workout still in progress. */
    @Query(
        """
        SELECT ws.* FROM workout_set ws
        JOIN workout_session s ON s.id = ws.session_id
        JOIN session_exercise se ON se.id = ws.session_exercise_id
        WHERE ws.exercise_id = :exerciseId AND ws.is_completed = 1 AND ws.set_type IN ('normal', 'failure')
          AND ws.deleted_at IS NULL AND se.deleted_at IS NULL AND s.deleted_at IS NULL AND s.status <> 'discarded'
        ORDER BY ws.performed_at, ws.created_at, ws.id
        """,
    )
    suspend fun recordSets(exerciseId: String): List<SetEntity>

    @Query("SELECT DISTINCT exercise_id FROM v_working_set")
    suspend fun trainedExercises(): List<String>

    @Query("SELECT * FROM active_session_state WHERE session_id = :sessionId")
    fun observeState(sessionId: String): Flow<ActiveStateEntity?>

    @Query("SELECT * FROM active_session_state WHERE session_id = :sessionId")
    suspend fun state(sessionId: String): ActiveStateEntity?

    @Upsert suspend fun upsertState(row: ActiveStateEntity)

    @Query("DELETE FROM active_session_state")
    suspend fun clearState()

    @Insert suspend fun insertSession(row: SessionEntity)
    @Update suspend fun updateSession(row: SessionEntity)
    @Upsert suspend fun upsertExercises(rows: List<SessionExerciseEntity>)
    @Upsert suspend fun upsertSets(rows: List<SetEntity>)

    @Query("SELECT id FROM workout_session WHERE status = 'completed'")
    suspend fun completedIds(): List<String>

    @Query("DELETE FROM workout_session WHERE id = :id")
    suspend fun deleteSession(id: String)

    @Query("UPDATE workout_set SET deleted_at = :now, updated_at = :now WHERE (id = :id OR parent_set_id = :id) AND deleted_at IS NULL")
    suspend fun softDeleteSet(id: String, now: Long)

    @Query("UPDATE workout_set SET deleted_at = NULL, updated_at = :now WHERE (id = :id OR parent_set_id = :id) AND deleted_at = :deletedAt")
    suspend fun restoreSet(id: String, deletedAt: Long, now: Long)

    @Query("UPDATE workout_set SET deleted_at = :now, updated_at = :now WHERE session_exercise_id = :id AND deleted_at IS NULL")
    suspend fun softDeleteSetsOf(id: String, now: Long)

    @Query("UPDATE workout_set SET deleted_at = NULL, updated_at = :now WHERE session_exercise_id = :id AND deleted_at = :deletedAt")
    suspend fun restoreSetsOf(id: String, deletedAt: Long, now: Long)

    @Query(
        """
        UPDATE exercise_user_data SET last_performed_at =
            (SELECT MAX(performed_at) FROM v_working_set v WHERE v.exercise_id = exercise_user_data.exercise_id)
        """,
    )
    suspend fun refreshLastPerformed()

    @Query(
        """
        INSERT OR IGNORE INTO exercise_user_data (exercise_id, is_favorite, created_at, updated_at)
        SELECT DISTINCT exercise_id, 0, :now, :now FROM v_working_set
        """,
    )
    suspend fun ensureUserData(now: Long)
}

data class RecordRow(
    @Embedded val record: RecordEntity,
    @ColumnInfo(name = "exercise_name") val exerciseName: String,
    val images: String,
)

@Dao
interface RecordDao {
    @Query("SELECT * FROM personal_record WHERE exercise_id = :exerciseId AND is_current = 1")
    suspend fun current(exerciseId: String): List<RecordEntity>

    @Query(
        """
        SELECT r.*, $TITLE AS exercise_name, e.images
        FROM personal_record r JOIN exercise e ON e.id = r.exercise_id
        LEFT JOIN exercise_user_data u ON u.exercise_id = r.exercise_id
        WHERE r.is_current = 1 ORDER BY r.achieved_at DESC
        """,
    )
    fun observeCurrent(): Flow<List<RecordRow>>

    @Query(
        """
        SELECT r.*, $TITLE AS exercise_name, e.images
        FROM personal_record r JOIN exercise e ON e.id = r.exercise_id
        LEFT JOIN exercise_user_data u ON u.exercise_id = r.exercise_id
        WHERE r.session_id = :sessionId AND r.previous_value IS NOT NULL ORDER BY r.achieved_at
        """,
    )
    fun observeForSession(sessionId: String): Flow<List<RecordRow>>

    @Query("SELECT * FROM personal_record WHERE exercise_id = :exerciseId AND is_current = 1")
    fun observeForExercise(exerciseId: String): Flow<List<RecordEntity>>

    @Upsert suspend fun upsert(rows: List<RecordEntity>)

    @Query("DELETE FROM personal_record WHERE exercise_id = :exerciseId")
    suspend fun clear(exerciseId: String)

    @Query("SELECT DISTINCT exercise_id FROM personal_record")
    suspend fun exerciseIds(): List<String>
}

data class SessionTotal(
    val id: String,
    @ColumnInfo(name = "local_date") val date: String,
    @ColumnInfo(name = "duration_seconds") val duration: Int?,
    @ColumnInfo(name = "total_volume_kg") val volumeKg: Double?,
    @ColumnInfo(name = "total_sets") val sets: Int?,
)

data class MuscleSets(
    @ColumnInfo(name = "muscle_slug") val muscle: String,
    val role: String,
    val sets: Int,
)

/** One finished working set, with what a progress check needs to know about it. */
data class ProgressRow(
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    val name: String,
    @ColumnInfo(name = "tracking_type") val trackingType: String,
    @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "local_date") val date: String,
    @ColumnInfo(name = "weight_kg") val weightKg: Double?,
    val reps: Int?,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int?,
)

data class BodyPartTotal(
    @ColumnInfo(name = "body_part") val bodyPart: String?,
    val volume: Double,
    val sets: Int,
)

@Dao
interface StatsDao {
    @Query(
        """
        SELECT id, local_date, duration_seconds, total_volume_kg, total_sets FROM workout_session
        WHERE status = 'completed' AND deleted_at IS NULL AND local_date >= :from ORDER BY local_date
        """,
    )
    fun observeSessions(from: String): Flow<List<SessionTotal>>

    @Query(
        """
        SELECT e.body_part, SUM(v.volume_kg) AS volume, COUNT(*) AS sets
        FROM v_working_set v JOIN exercise e ON e.id = v.exercise_id
        WHERE v.local_date >= :from AND v.set_type <> 'warmup'
        GROUP BY e.body_part ORDER BY sets DESC
        """,
    )
    fun observeBodyParts(from: String): Flow<List<BodyPartTotal>>

    @Query(
        """
        SELECT m.muscle_slug, m.role, COUNT(*) AS sets
        FROM v_working_set v JOIN exercise_muscle m ON m.exercise_id = v.exercise_id
        WHERE v.local_date >= :from AND v.set_type <> 'warmup'
        GROUP BY m.muscle_slug, m.role
        """,
    )
    fun observeMuscleSets(from: String): Flow<List<MuscleSets>>

    @Query(
        """
        SELECT v.exercise_id, $TITLE AS name, e.tracking_type, v.session_id, v.local_date,
               v.weight_kg, v.reps, v.duration_seconds
        FROM v_working_set v JOIN exercise e ON e.id = v.exercise_id AND e.deleted_at IS NULL
        LEFT JOIN exercise_user_data u ON u.exercise_id = e.id
        WHERE v.local_date >= :from AND v.set_type IN ('normal', 'failure')
          AND v.session_id NOT IN (SELECT id FROM workout_session WHERE is_deload = 1)
        ORDER BY v.performed_at, v.id
        """,
    )
    fun observeProgress(from: String): Flow<List<ProgressRow>>
}

@Dao
interface TargetDao {
    @Query("SELECT * FROM target WHERE exercise_id = :exerciseId AND deleted_at IS NULL LIMIT 1")
    fun observeForExercise(exerciseId: String): Flow<TargetEntity?>

    @Query("SELECT * FROM target WHERE metric = :metric AND deleted_at IS NULL LIMIT 1")
    fun observeForMetric(metric: String): Flow<TargetEntity?>

    @Query(
        """
        UPDATE target SET deleted_at = :now, updated_at = :now
        WHERE deleted_at IS NULL AND exercise_id IS :exerciseId AND metric IS :metric
        """,
    )
    suspend fun clear(exerciseId: String?, metric: String?, now: Long)

    @Upsert suspend fun upsert(row: TargetEntity)

    @Upsert suspend fun setLanguage(row: LanguageEntity)
}

@Dao
interface BodyDao {
    @Query("SELECT * FROM body_metric_entry WHERE deleted_at IS NULL ORDER BY measured_at DESC")
    fun observeMetrics(): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metric_entry WHERE id = :id")
    suspend fun metric(id: String): BodyMetricEntity?

    @Upsert suspend fun upsertMetric(row: BodyMetricEntity)

    @Query("UPDATE body_metric_entry SET deleted_at = :deletedAt, updated_at = :now WHERE id = :id")
    suspend fun markMetricDeleted(id: String, deletedAt: Long?, now: Long)

    @Query("SELECT * FROM progress_photo WHERE deleted_at IS NULL ORDER BY taken_at DESC")
    fun observePhotos(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM progress_photo WHERE id = :id")
    suspend fun photo(id: String): PhotoEntity?

    @Query("SELECT * FROM progress_photo WHERE deleted_at IS NOT NULL")
    suspend fun deletedPhotos(): List<PhotoEntity>

    @Upsert suspend fun upsertPhoto(row: PhotoEntity)

    @Query("DELETE FROM progress_photo WHERE id = :id")
    suspend fun deletePhoto(id: String)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM daily_goal WHERE deleted_at IS NULL ORDER BY sort_order, created_at")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM daily_goal WHERE id = :id")
    suspend fun goal(id: String): GoalEntity?

    @Query("SELECT * FROM daily_goal_entry WHERE local_date BETWEEN :from AND :to")
    fun observeEntries(from: String, to: String): Flow<List<GoalEntryEntity>>

    @Query("SELECT * FROM daily_goal_entry WHERE goal_id = :goalId AND local_date = :date")
    suspend fun entry(goalId: String, date: String): GoalEntryEntity?

    @Upsert suspend fun upsertGoals(rows: List<GoalEntity>)
    @Upsert suspend fun upsertEntry(row: GoalEntryEntity)

    @Query("SELECT * FROM daily_reminder WHERE deleted_at IS NULL ORDER BY time_of_day, created_at")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM daily_reminder WHERE deleted_at IS NULL")
    suspend fun reminders(): List<ReminderEntity>

    @Query("SELECT * FROM daily_reminder WHERE id = :id")
    suspend fun reminder(id: String): ReminderEntity?

    @Upsert suspend fun upsertReminder(row: ReminderEntity)

    @Query("SELECT * FROM daily_reminder WHERE goal_id = :goalId AND deleted_at IS NULL ORDER BY created_at")
    suspend fun remindersOf(goalId: String): List<ReminderEntity>

    @Query("SELECT * FROM daily_reminder_response WHERE local_date >= :from")
    fun observeResponses(from: String): Flow<List<ReminderResponseEntity>>

    @Query("SELECT * FROM daily_reminder_response WHERE reminder_id = :reminderId AND local_date = :date")
    suspend fun response(reminderId: String, date: String): ReminderResponseEntity?

    @Upsert suspend fun upsertResponse(row: ReminderResponseEntity)
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 'local'")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 'local'")
    suspend fun get(): ProfileEntity?

    @Upsert suspend fun upsert(row: ProfileEntity)
}
