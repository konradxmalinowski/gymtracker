package com.konradmalinowski.gymtracker.data.db

import androidx.room.ColumnInfo
import androidx.room.DatabaseView

/** Completed sets of finished, non-deleted workouts: the only rows statistics and records may read. */
@DatabaseView(
    viewName = "v_working_set",
    value = """
        SELECT ws.id, ws.session_id, ws.session_exercise_id, ws.exercise_id, ws.set_type, ws.weight_kg, ws.reps,
               ws.duration_seconds, ws.distance_m, ws.performed_at, s.local_date,
               CASE WHEN ws.set_type IN ('warmup', 'assisted', 'partial') OR ws.weight_kg IS NULL OR ws.reps IS NULL
                    THEN 0.0 ELSE ws.weight_kg * ws.reps END AS volume_kg
        FROM workout_set ws
        JOIN workout_session s ON s.id = ws.session_id
        JOIN session_exercise se ON se.id = ws.session_exercise_id
        WHERE ws.deleted_at IS NULL AND se.deleted_at IS NULL AND ws.is_completed = 1
          AND s.deleted_at IS NULL AND s.status = 'completed'
    """,
)
data class WorkingSetView(
    val id: String,
    @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "session_exercise_id") val sessionExerciseId: String,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "set_type") val setType: String,
    @ColumnInfo(name = "weight_kg") val weightKg: Double?,
    val reps: Int?,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int?,
    @ColumnInfo(name = "distance_m") val distanceM: Double?,
    @ColumnInfo(name = "performed_at") val performedAt: Long,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "volume_kg") val volumeKg: Double,
)
