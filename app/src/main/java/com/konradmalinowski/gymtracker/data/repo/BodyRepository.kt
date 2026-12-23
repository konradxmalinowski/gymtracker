package com.konradmalinowski.gymtracker.data.repo

import android.net.Uri
import com.konradmalinowski.gymtracker.data.db.BodyMetricEntity
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.PhotoEntity
import com.konradmalinowski.gymtracker.data.db.ProfileEntity
import com.konradmalinowski.gymtracker.domain.Metric
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BodyRepository @Inject constructor(private val db: GymDatabase, private val store: PhotoStore) {
    private val dao = db.body()
    private fun now() = System.currentTimeMillis()
    private fun LocalDate.stamp() =
        if (this == LocalDate.now()) now() else atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val metrics = dao.observeMetrics()
    val photos = dao.observePhotos()

    suspend fun saveMetric(existing: BodyMetricEntity?, metric: Metric, value: Double, date: LocalDate, note: String) {
        val base = existing ?: BodyMetricEntity(
            metric = metric.key, value = value, measuredAt = date.stamp(), localDate = date.toString(), createdAt = now(), updatedAt = now(),
        )
        val moved = base.localDate != date.toString()
        dao.upsertMetric(
            base.copy(
                value = value,
                localDate = date.toString(),
                measuredAt = if (moved) date.stamp() else base.measuredAt,
                note = note.trim().ifEmpty { null },
                updatedAt = now(),
            ),
        )
    }

    suspend fun setMetricDeleted(id: String, deleted: Boolean) = dao.markMetricDeleted(id, if (deleted) now() else null, now())

    suspend fun addPhoto(uri: Uri, pose: String, date: LocalDate = LocalDate.now()): String {
        val stored = store.importPhoto(uri)
        val row = PhotoEntity(
            fileName = stored.fileName, thumbName = stored.thumbName, pose = pose, takenAt = date.stamp(), localDate = date.toString(),
            width = stored.width, height = stored.height, byteSize = stored.bytes, createdAt = now(), updatedAt = now(),
        )
        dao.upsertPhoto(row)
        return row.id
    }

    suspend fun editPhoto(id: String, pose: String, date: LocalDate, note: String) {
        dao.photo(id)?.let {
            dao.upsertPhoto(
                it.copy(
                    pose = pose, note = note.trim().ifEmpty { null }, localDate = date.toString(),
                    takenAt = if (it.localDate == date.toString()) it.takenAt else date.stamp(), updatedAt = now(),
                ),
            )
        }
    }

    suspend fun setPhotoDeleted(id: String, deleted: Boolean) {
        dao.photo(id)?.let { dao.upsertPhoto(it.copy(deletedAt = if (deleted) now() else null, updatedAt = now())) }
    }

    /** Deleted photos keep their files only until the undo window has passed; this runs at the next app start. */
    suspend fun purgeDeletedPhotos() = dao.deletedPhotos().forEach {
        store.delete(it.fileName, it.thumbName)
        dao.deletePhoto(it.id)
    }
}

@Singleton
class ProfileRepository @Inject constructor(private val db: GymDatabase, private val store: PhotoStore) {
    val profile = db.profile().observe()

    suspend fun save(nickname: String, birthDate: LocalDate?, sex: String?) = edit(nickname) {
        it.copy(nickname = nickname.trim(), birthDate = birthDate?.toString(), sex = sex)
    }

    suspend fun setAvatar(uri: Uri) {
        val name = store.importAvatar(uri)
        edit("") { it.copy(avatarFileName = name) }
    }

    suspend fun removeAvatar() = edit("") { row ->
        row.avatarFileName?.let { store.avatar(it).delete() }
        row.copy(avatarFileName = null)
    }

    private suspend fun edit(nickname: String, change: (ProfileEntity) -> ProfileEntity) {
        val now = System.currentTimeMillis()
        val row = db.profile().get() ?: ProfileEntity(nickname = nickname.trim(), createdAt = now, updatedAt = now)
        db.profile().upsert(change(row).copy(updatedAt = now))
    }
}
