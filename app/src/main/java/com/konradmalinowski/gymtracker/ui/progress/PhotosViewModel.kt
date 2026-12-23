package com.konradmalinowski.gymtracker.ui.progress

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.PhotoEntity
import com.konradmalinowski.gymtracker.data.repo.BodyRepository
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.domain.Metric
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.abs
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
    fun add(uri: Uri, pose: String, date: LocalDate) = messenger.run(tr("That picture could not be read. Try a different one.", "Nie udało się odczytać tego zdjęcia. Wybierz inne.")) { repo.addPhoto(uri, pose, date) }
    fun edit(id: String, pose: String, date: LocalDate, note: String) = messenger.run { repo.editPhoto(id, pose, date, note) }
    fun delete(id: String, onDone: () -> Unit) = messenger.run {
        onDone()
        repo.setPhotoDeleted(id, true)
        messenger.undo(tr("Photo deleted", "Zdjęcie usunięte")) { repo.setPhotoDeleted(id, false) }
    }
}
