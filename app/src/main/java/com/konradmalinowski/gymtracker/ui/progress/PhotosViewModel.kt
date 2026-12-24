package com.konradmalinowski.gymtracker.ui.progress

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.PhotoEntity
import com.konradmalinowski.gymtracker.data.repo.BodyRepository
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.domain.Metric
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine

data class PhotosUi(val photos: List<PhotoEntity>, val weights: Map<LocalDate, Double>) {
    /** Closest body weight entry within a week of the photo. */
    fun weightNear(date: LocalDate): Double? = weights.keys.minByOrNull { abs(ChronoUnit.DAYS.between(it, date)) }
        ?.takeIf { abs(ChronoUnit.DAYS.between(it, date)) <= 7 }?.let(weights::get)
}

@HiltViewModel
class PhotosViewModel @Inject constructor(private val repo: BodyRepository, private val store: PhotoStore, private val messenger: Messenger) : ViewModel() {
    val ui = combine(repo.photos, repo.metrics) { photos, metrics ->
        PhotosUi(photos, metrics.filter { it.metric == Metric.BODY_WEIGHT.key }.associate { LocalDate.parse(it.localDate) to it.value })
    }.asState()

    fun file(name: String): File = store.photo(name)
    fun shareable(name: String): Uri = store.shareablePhoto(name)
    fun cameraTarget(): Uri = store.cameraTarget()
    /** One at a time: a full-size picture takes a lot of memory. One that cannot be read does not stop the rest. */
    fun add(uris: List<Uri>, pose: String, date: LocalDate) = messenger.run {
        val failed = uris.count { uri ->
            try {
                repo.addPhoto(uri, pose, date)
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GymTracker", "Photo not added", e)
                true
            }
        }
        val added = uris.size - failed
        when {
            added == 0 && failed == 1 -> messenger.show(tr("That picture could not be read. Try a different one.", "Nie udało się odczytać tego zdjęcia. Wybierz inne."))
            added == 0 -> messenger.show(tr("None of these pictures could be read. Try different ones.", "Nie udało się odczytać żadnego z tych zdjęć. Wybierz inne."))
            failed > 0 -> messenger.show(tr("Added ${count(added, Noun.PHOTO)}. Could not be read: $failed.", "Dodano ${count(added, Noun.PHOTO)}. Nie udało się odczytać: $failed."))
            added > 1 -> messenger.show(tr("Added ${count(added, Noun.PHOTO)}", "Dodano ${count(added, Noun.PHOTO)}"))
        }
    }
    fun edit(id: String, pose: String, date: LocalDate, note: String) = messenger.run { repo.editPhoto(id, pose, date, note) }
    fun delete(id: String, onDone: () -> Unit) = messenger.run {
        onDone()
        repo.setPhotoDeleted(id, true)
        messenger.undo(tr("Photo deleted", "Zdjęcie usunięte")) { repo.setPhotoDeleted(id, false) }
    }
}
