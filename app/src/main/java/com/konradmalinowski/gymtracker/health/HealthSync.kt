package com.konradmalinowski.gymtracker.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.konradmalinowski.gymtracker.data.db.BodyMetricEntity
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.Metric
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

val WRITE_WORKOUTS = HealthPermission.getWritePermission(ExerciseSessionRecord::class)
val READ_WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)

/** Health Connect shows apps the last 30 days before permission was given, so asking for more returns nothing. */
private const val WEIGHT_DAYS = 30L
private const val BATCH = 200

/** Copies finished workouts to Health Connect and weigh-ins from it. Runs while the app is open and only for what is switched on. */
@Singleton
class HealthSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: GymDatabase,
    private val settings: SettingsRepository,
) {
    private val lock = Mutex()

    fun status() = HealthConnectClient.getSdkStatus(context)

    suspend fun granted(): Set<String> =
        if (status() == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions() else emptySet()

    suspend fun sync() = lock.withLock {
        val options = settings.current()
        if (!options.healthWrite && !options.healthWeight) return@withLock
        try {
            val granted = granted()
            // Access can be withdrawn in the phone's settings at any time; the switches then say so.
            if (options.healthWrite) if (WRITE_WORKOUTS in granted) writeWorkouts() else settings.set(DeviceKeys.HEALTH_WRITE, false)
            if (options.healthWeight) if (READ_WEIGHT in granted) readWeight() else settings.set(DeviceKeys.HEALTH_WEIGHT, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The next sync starts from the same point, so nothing is lost.
            Log.w("GymTracker", "Health Connect sync failed", e)
        }
    }

    private suspend fun writeWorkouts() {
        val client = HealthConnectClient.getOrCreate(context)
        val deleted = settings.healthDeleted()
        if (deleted.isNotEmpty()) {
            deleted.chunked(BATCH).forEach { client.deleteRecords(ExerciseSessionRecord::class, emptyList(), it) }
            settings.clearHealthDeletes(deleted)
        }
        val since = settings.internalValue(DeviceKeys.HEALTH_LAST_WRITE)?.toLongOrNull() ?: 0
        val changed = db.workouts().changedSince(since).ifEmpty { return }
        val (current, gone) = changed.partition { it.deletedAt == null && it.status == "completed" }
        current.mapNotNull(::record).chunked(BATCH).forEach { client.insertRecords(it) }
        gone.map { it.id }.chunked(BATCH).forEach { client.deleteRecords(ExerciseSessionRecord::class, emptyList(), it) }
        settings.setRaw(DeviceKeys.HEALTH_LAST_WRITE, changed.maxOf { it.updatedAt }.toString())
    }

    private fun record(session: SessionEntity): ExerciseSessionRecord? {
        val end = session.finishedAt?.takeIf { it > session.startedAt } ?: return null
        val offset = ZoneOffset.ofTotalSeconds(session.tzOffsetMinutes * 60)
        return ExerciseSessionRecord(
            startTime = Instant.ofEpochMilli(session.startedAt), startZoneOffset = offset,
            endTime = Instant.ofEpochMilli(end), endZoneOffset = offset,
            // The same id and a higher version replace the earlier copy instead of adding a second one.
            metadata = Metadata.activelyRecorded(clientRecordId = session.id, clientRecordVersion = session.updatedAt, device = Device(type = Device.TYPE_PHONE)),
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = session.title,
        )
    }

    private suspend fun readWeight() {
        val client = HealthConnectClient.getOrCreate(context)
        val from = Instant.now().minus(WEIGHT_DAYS, ChronoUnit.DAYS)
        val now = System.currentTimeMillis()
        client.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.after(from))).records.forEach { row ->
            val id = "hc-${row.metadata.id}"
            // Also true for one deleted here, which must not come back.
            if (db.body().metric(id) != null) return@forEach
            db.body().upsertMetric(
                BodyMetricEntity(
                    id = id, metric = Metric.BODY_WEIGHT.key, value = row.weight.inKilograms, measuredAt = row.time.toEpochMilli(),
                    localDate = row.time.atZone(row.zoneOffset ?: ZoneId.systemDefault()).toLocalDate().toString(), createdAt = now, updatedAt = now,
                ),
            )
        }
    }
}
