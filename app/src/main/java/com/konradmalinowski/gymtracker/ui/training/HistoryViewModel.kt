package com.konradmalinowski.gymtracker.ui.training

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(private val workouts: WorkoutRepository, private val photos: PhotoStore, private val messenger: Messenger) : ViewModel() {
    val history = workouts.history().asState()

    fun share(bitmap: Bitmap, onReady: (Uri) -> Unit) = messenger.run(tr("The image could not be created.", "Nie udało się utworzyć obrazu.")) { onReady(photos.shareable(bitmap)) }

    fun logPast(date: LocalDate, open: (String) -> Unit) = messenger.run { open(workouts.createPast(date, tr("Workout", "Trening"))) }
}
