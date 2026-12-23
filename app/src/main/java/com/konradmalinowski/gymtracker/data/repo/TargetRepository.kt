package com.konradmalinowski.gymtracker.data.repo

import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.LanguageEntity
import com.konradmalinowski.gymtracker.data.db.TargetEntity
import com.konradmalinowski.gymtracker.domain.Metric
import javax.inject.Inject
import javax.inject.Singleton

/** Values to reach: one per exercise and one per body measurement. */
@Singleton
class TargetRepository @Inject constructor(private val db: GymDatabase) {
    private val dao = db.targets()

    fun forExercise(id: String) = dao.observeForExercise(id)
    fun forMetric(metric: Metric) = dao.observeForMetric(metric.key)

    suspend fun setForExercise(id: String, value: Double?) = set(id, null, value)
    suspend fun setForMetric(metric: Metric, value: Double?) = set(null, metric.key, value)

    private suspend fun set(exerciseId: String?, metric: String?, value: Double?) = db.withTransaction {
        val now = System.currentTimeMillis()
        dao.clear(exerciseId, metric, now)
        if (value != null) dao.upsert(TargetEntity(exerciseId = exerciseId, metric = metric, value = value, createdAt = now, updatedAt = now))
    }

    /** The queries that return exercise names read this row. */
    suspend fun setPolishNames(polish: Boolean) = dao.setLanguage(LanguageEntity(polish = polish))
}
