package com.konradmalinowski.gymtracker.ui.progress

import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.BodyPartTotal
import com.konradmalinowski.gymtracker.data.db.SessionTotal
import com.konradmalinowski.gymtracker.data.repo.BodyRepository
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.StatsRange
import com.konradmalinowski.gymtracker.data.repo.StatsRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.domain.currentStreak
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest

data class TrainingUi(val range: StatsRange, val today: LocalDate, val sessions: List<SessionTotal>, val year: List<SessionTotal>, val parts: List<BodyPartTotal>, val streak: Int)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val messenger: Messenger,
    stats: StatsRepository,
    records: RecordRepository,
    body: BodyRepository,
    photos: PhotoStore,
) : ViewModel() {
    val range = MutableStateFlow(StatsRange.QUARTER)
    private val today = MutableStateFlow(LocalDate.now())
    fun refreshDate() {
        today.value = LocalDate.now()
    }

    val training = combine(range, today, ::Pair).flatMapLatest { (range, today) ->
        val from = range.start(today)
        combine(stats.sessions(null), stats.bodyParts(from)) { all, parts ->
            val yearStart = today.monday().minusWeeks(52)
            TrainingUi(
                range, today,
                if (from == null) all else all.filter { it.date >= from.toString() },
                all.filter { it.date >= yearStart.toString() }, parts,
                currentStreak(all.mapTo(HashSet()) { LocalDate.parse(it.date) }, today),
            )
        }
    }.asState()
    val history = workouts.history().asState()
    val records = records.current.asState()
    val metrics = body.metrics.asState()
    val photos = body.photos.asState()
    val photoFile: (String) -> File = photos::photo

    fun logPast(date: LocalDate, open: (String) -> Unit) = messenger.run { open(workouts.createPast(date, tr("Workout", "Trening"))) }
}
