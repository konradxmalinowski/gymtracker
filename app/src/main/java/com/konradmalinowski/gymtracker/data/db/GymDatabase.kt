package com.konradmalinowski.gymtracker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

const val DATABASE_FILE = "gymtracker.db"

@Database(
    entities = [
        ProfileEntity::class, ExerciseEntity::class, ExerciseUserDataEntity::class, ExerciseMuscleEntity::class,
        ExerciseVideoEntity::class, PlanEntity::class, PlanDayEntity::class, PlanDayExerciseEntity::class,
        SessionEntity::class, SessionExerciseEntity::class, SetEntity::class, ActiveStateEntity::class,
        RecordEntity::class, BodyMetricEntity::class, PhotoEntity::class, GoalEntity::class, GoalEntryEntity::class,
        ReminderEntity::class, ReminderResponseEntity::class, TargetEntity::class, LanguageEntity::class,
    ],
    views = [WorkingSetView::class],
    version = 2,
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
    abstract fun targets(): TargetDao
}

private val FROM_1_TO_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE plan_day ADD COLUMN weekdays INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE workout_session ADD COLUMN is_deload INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `target` (`id` TEXT NOT NULL, `exercise_id` TEXT, `metric` TEXT,
            `value` REAL NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `deleted_at` INTEGER,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`exercise_id`) REFERENCES `exercise`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)
            """,
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_target_exercise_id` ON `target` (`exercise_id`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `language` (`id` INTEGER NOT NULL, `polish` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    }
}

val MIGRATIONS = arrayOf<Migration>(FROM_1_TO_2)
