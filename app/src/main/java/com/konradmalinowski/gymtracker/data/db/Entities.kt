package com.konradmalinowski.gymtracker.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.konradmalinowski.gymtracker.domain.newId

// Table and column names match the original Expo app, so its database and backups map onto these one to one.

@Entity(tableName = "user_profile")
data class ProfileEntity(
    @PrimaryKey val id: String = "local",
    val nickname: String,
    @ColumnInfo(name = "avatar_file_name") val avatarFileName: String? = null,
    @ColumnInfo(name = "birth_date") val birthDate: String? = null,
    val sex: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "exercise",
    indices = [Index("catalog_slug", unique = true)],
)
data class ExerciseEntity(
    @PrimaryKey val id: String = newId(),
    val source: String,
    @ColumnInfo(name = "catalog_slug") val catalogSlug: String? = null,
    @ColumnInfo(name = "name_en") val nameEn: String,
    @ColumnInfo(name = "name_pl") val namePl: String? = null,
    @ColumnInfo(name = "name_search") val nameSearch: String,
    val aliases: String = "[]",
    val category: String? = null,
    val force: String? = null,
    val mechanic: String? = null,
    val level: String? = null,
    @ColumnInfo(name = "equipment_slug") val equipmentSlug: String? = null,
    @ColumnInfo(name = "body_part") val bodyPart: String? = null,
    @ColumnInfo(name = "tracking_type") val trackingType: String = "weight_reps",
    val instructions: String = "[]",
    val images: String = "[]",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "exercise_user_data",
    foreignKeys = [
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ExerciseUserDataEntity(
    @PrimaryKey @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean = false,
    @ColumnInfo(name = "favorited_at") val favoritedAt: Long? = null,
    val note: String? = null,
    @ColumnInfo(name = "default_rest_seconds") val defaultRestSeconds: Int? = null,
    @ColumnInfo(name = "display_name_override") val displayNameOverride: String? = null,
    @ColumnInfo(name = "last_performed_at") val lastPerformedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "exercise_muscle",
    primaryKeys = ["exercise_id", "muscle_slug", "role"],
    foreignKeys = [
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("muscle_slug")],
)
data class ExerciseMuscleEntity(
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "muscle_slug") val muscleSlug: String,
    val role: String,
)

@Entity(
    tableName = "exercise_video",
    foreignKeys = [
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("exercise_id")],
)
data class ExerciseVideoEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    val url: String,
    val title: String,
    val channel: String? = null,
    val language: String = "en",
    val source: String = "user",
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(tableName = "plan")
data class PlanEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val description: String? = null,
    val color: String? = null,
    @ColumnInfo(name = "is_active") val isActive: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "plan_day",
    foreignKeys = [
        ForeignKey(PlanEntity::class, ["id"], ["plan_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("plan_id")],
)
data class PlanDayEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "plan_id") val planId: String,
    val name: String,
    val note: String? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "0") val weekdays: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "plan_day_exercise",
    foreignKeys = [
        ForeignKey(PlanDayEntity::class, ["id"], ["plan_day_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("plan_day_id"), Index("exercise_id")],
)
data class PlanDayExerciseEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "plan_day_id") val planDayId: String,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "target_sets") val targetSets: Int? = null,
    @ColumnInfo(name = "target_rep_min") val targetRepMin: Int? = null,
    @ColumnInfo(name = "target_rep_max") val targetRepMax: Int? = null,
    @ColumnInfo(name = "target_rpe") val targetRpe: Double? = null,
    @ColumnInfo(name = "rest_seconds") val restSeconds: Int? = null,
    @ColumnInfo(name = "superset_group") val supersetGroup: Int? = null,
    val note: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "workout_session",
    foreignKeys = [
        ForeignKey(PlanEntity::class, ["id"], ["plan_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(PlanDayEntity::class, ["id"], ["plan_day_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("plan_id"), Index("plan_day_id"), Index("status"), Index("local_date")],
)
data class SessionEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "plan_id") val planId: String? = null,
    @ColumnInfo(name = "plan_day_id") val planDayId: String? = null,
    @ColumnInfo(name = "plan_name_snapshot") val planNameSnapshot: String? = null,
    @ColumnInfo(name = "plan_day_name_snapshot") val planDayNameSnapshot: String? = null,
    val title: String,
    val status: String = "in_progress",
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long? = null,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "tz_offset_minutes") val tzOffsetMinutes: Int,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int? = null,
    @ColumnInfo(name = "paused_ms") val pausedMs: Long = 0,
    @ColumnInfo(name = "total_volume_kg") val totalVolumeKg: Double? = null,
    @ColumnInfo(name = "total_sets") val totalSets: Int? = null,
    @ColumnInfo(name = "total_reps") val totalReps: Int? = null,
    @ColumnInfo(name = "estimated_kcal") val estimatedKcal: Int? = null,
    val notes: String? = null,
    @ColumnInfo(name = "is_deload", defaultValue = "0") val isDeload: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "session_exercise",
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("session_id"), Index("exercise_id")],
)
data class SessionExerciseEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "exercise_name_snapshot") val exerciseNameSnapshot: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "superset_group") val supersetGroup: Int? = null,
    @ColumnInfo(name = "rest_seconds_override") val restSecondsOverride: Int? = null,
    val note: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [
        ForeignKey(SessionExerciseEntity::class, ["id"], ["session_exercise_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(SetEntity::class, ["id"], ["parent_set_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("session_exercise_id"), Index("session_id"), Index("exercise_id", "performed_at"), Index("parent_set_id")],
)
data class SetEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "session_exercise_id") val sessionExerciseId: String,
    @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "set_index") val setIndex: Int,
    @ColumnInfo(name = "set_type") val setType: String = "normal",
    @ColumnInfo(name = "parent_set_id") val parentSetId: String? = null,
    @ColumnInfo(name = "weight_kg") val weightKg: Double? = null,
    val reps: Int? = null,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int? = null,
    @ColumnInfo(name = "distance_m") val distanceM: Double? = null,
    val rpe: Double? = null,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
    @ColumnInfo(name = "performed_at") val performedAt: Long,
    val note: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "active_session_state",
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ActiveStateEntity(
    @PrimaryKey @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "timer_deadline_at") val timerDeadlineAt: Long? = null,
    @ColumnInfo(name = "timer_total_seconds") val timerTotalSeconds: Int? = null,
    @ColumnInfo(name = "paused_at") val pausedAt: Long? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "personal_record",
    foreignKeys = [
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SetEntity::class, ["id"], ["workout_set_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("exercise_id", "record_type"), Index("workout_set_id"), Index("session_id")],
)
data class RecordEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "record_type") val recordType: String,
    @ColumnInfo(name = "rep_bucket") val repBucket: Int? = null,
    val value: Double,
    @ColumnInfo(name = "weight_kg") val weightKg: Double? = null,
    val reps: Int? = null,
    @ColumnInfo(name = "workout_set_id") val workoutSetId: String? = null,
    @ColumnInfo(name = "session_id") val sessionId: String? = null,
    @ColumnInfo(name = "achieved_at") val achievedAt: Long,
    @ColumnInfo(name = "previous_value") val previousValue: Double? = null,
    @ColumnInfo(name = "is_current") val isCurrent: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "body_metric_entry",
    indices = [Index("metric", "measured_at")],
)
data class BodyMetricEntity(
    @PrimaryKey val id: String = newId(),
    val metric: String,
    val value: Double,
    @ColumnInfo(name = "measured_at") val measuredAt: Long,
    @ColumnInfo(name = "local_date") val localDate: String,
    val note: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "progress_photo",
    indices = [Index("file_name", unique = true)],
)
data class PhotoEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "thumb_name") val thumbName: String,
    val pose: String = "front",
    @ColumnInfo(name = "taken_at") val takenAt: Long,
    @ColumnInfo(name = "local_date") val localDate: String,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "byte_size") val byteSize: Long,
    val note: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(tableName = "daily_goal")
data class GoalEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val icon: String? = null,
    @ColumnInfo(name = "goal_type") val goalType: String,
    @ColumnInfo(name = "target_value") val targetValue: Double? = null,
    val unit: String? = null,
    @ColumnInfo(name = "active_weekdays") val activeWeekdays: Int,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "daily_goal_entry",
    foreignKeys = [
        ForeignKey(GoalEntity::class, ["id"], ["goal_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("goal_id", "local_date", unique = true), Index("local_date")],
)
data class GoalEntryEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "goal_id") val goalId: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "progress_value") val progressValue: Double = 0.0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "daily_reminder",
    foreignKeys = [
        ForeignKey(GoalEntity::class, ["id"], ["goal_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("goal_id")],
)
data class ReminderEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "goal_id") val goalId: String? = null,
    val name: String,
    val icon: String? = null,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "reminder_type") val reminderType: String,
    @ColumnInfo(name = "time_of_day") val timeOfDay: String? = null,
    @ColumnInfo(name = "interval_minutes") val intervalMinutes: Int? = null,
    @ColumnInfo(name = "active_weekdays") val activeWeekdays: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Entity(
    tableName = "daily_reminder_response",
    foreignKeys = [
        ForeignKey(ReminderEntity::class, ["id"], ["reminder_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("reminder_id", "local_date", unique = true)],
)
data class ReminderResponseEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "reminder_id") val reminderId: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    val response: String,
    @ColumnInfo(name = "responded_at") val respondedAt: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** A value to reach: the heaviest set of an exercise, or a body measurement. */
@Entity(
    tableName = "target",
    foreignKeys = [
        ForeignKey(ExerciseEntity::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("exercise_id")],
)
data class TargetEntity(
    @PrimaryKey val id: String = newId(),
    @ColumnInfo(name = "exercise_id") val exerciseId: String? = null,
    val metric: String? = null,
    val value: Double,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

/** Single row telling the queries which exercise names to return, so every list refreshes when the language changes. */
@Entity(tableName = "language")
data class LanguageEntity(
    @PrimaryKey val id: Int = 1,
    val polish: Boolean,
)
