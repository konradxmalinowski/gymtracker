package com.konradmalinowski.gymtracker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

const val DATABASE_FILE = "gymtracker.db"

@Database(
    entities = [
        ProfileEntity::class, ExerciseEntity::class, ExerciseUserDataEntity::class, ExerciseMuscleEntity::class,
        ExerciseVideoEntity::class, PlanEntity::class, PlanDayEntity::class, PlanDayExerciseEntity::class,
        SessionEntity::class, SessionExerciseEntity::class, SetEntity::class, ActiveStateEntity::class,
        RecordEntity::class, BodyMetricEntity::class, PhotoEntity::class, GoalEntity::class, GoalEntryEntity::class,
        ReminderEntity::class, ReminderResponseEntity::class,
    ],
    views = [WorkingSetView::class],
    version = 1,
)
abstract class GymDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun plans(): PlanDao
    abstract fun workouts(): WorkoutDao
    abstract fun records(): RecordDao
    abstract fun stats(): StatsDao
    abstract fun body(): BodyDao
    abstract fun goals(): GoalDao
    abstract fun profile(): ProfileDao
}
