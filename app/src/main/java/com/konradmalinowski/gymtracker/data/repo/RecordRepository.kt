package com.konradmalinowski.gymtracker.data.repo

import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.RecordEntity
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.OneRmFormula
import com.konradmalinowski.gymtracker.domain.RecordKey
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.recordCandidates
import javax.inject.Inject
import javax.inject.Singleton

/** Replays sets in the order they were lifted; each value that beats the previous best becomes a record. */
fun replayRecords(exerciseId: String, sets: List<SetEntity>, formula: OneRmFormula, now: Long): List<RecordEntity> {
    val current = mutableMapOf<RecordKey, RecordEntity>()
    val beaten = mutableListOf<RecordEntity>()
    for (set in sets) {
        for ((key, value) in recordCandidates(set.type, set.values, formula)) {
            val best = current[key]
            if (best != null && value <= best.value) continue
            if (best != null) beaten += best.copy(isCurrent = false)
            current[key] = RecordEntity(
                exerciseId = exerciseId,
                recordType = key.type.key,
                repBucket = key.bucket,
                value = value,
                weightKg = set.weightKg,
                reps = set.reps,
                workoutSetId = set.id,
                sessionId = set.sessionId,
                achievedAt = set.performedAt,
                previousValue = best?.value,
                createdAt = now,
                updatedAt = now,
            )
        }
    }
    return beaten + current.values
}

@Singleton
class RecordRepository @Inject constructor(private val db: GymDatabase, private val settings: SettingsRepository) {
    val current = db.records().observeCurrent()
    fun forExercise(id: String) = db.records().observeForExercise(id)

    suspend fun rebuild(exerciseId: String) {
        val formula = settings.current().oneRmFormula
        db.withTransaction {
            // The added load alone says nothing about a one-rep maximum when the body is lifted too.
            val bodyweight = db.exercises().find(exerciseId)?.let { TrackingType.of(it.trackingType).isBodyweight } == true
            db.records().clear(exerciseId)
            db.records().upsert(
                replayRecords(exerciseId, db.workouts().recordSets(exerciseId), formula, System.currentTimeMillis())
                    .filterNot { bodyweight && it.recordType == RecordType.ESTIMATED_1RM.key },
            )
        }
    }

    suspend fun rebuildAll() = db.withTransaction {
        (db.workouts().trainedExercises() + db.records().exerciseIds()).distinct().forEach { rebuild(it) }
    }
}
