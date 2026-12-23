package com.konradmalinowski.gymtracker.ui.progress

import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.BodyPartTotal
import com.konradmalinowski.gymtracker.data.db.SessionTotal
import com.konradmalinowski.gymtracker.data.repo.BodyRepository
import com.konradmalinowski.gymtracker.data.repo.Improvement
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.Stalled
import com.konradmalinowski.gymtracker.data.repo.StatsRange
import com.konradmalinowski.gymtracker.data.repo.StatsRepository
import com.konradmalinowski.gymtracker.data.settings.SettingKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.currentStreak
import com.konradmalinowski.gymtracker.domain.monday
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

data class TrainingUi(val range: StatsRange, val today: LocalDate, val sessions: List<SessionTotal>, val year: List<SessionTotal>, val parts: List<BodyPartTotal>, val streak: Int, val muscles: Map<String, Double>, val stalled: List<Stalled>, val improved: List<Improvement> = emptyList(), /** The equally long period before, or null when it is not fully covered by the log. */ val before: List<SessionTotal>? = null)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val messenger: Messenger,
    private val settings: SettingsRepository,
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
        combine(stats.sessions(null), stats.bodyParts(from), stats.muscleSets(today.monday()), stats.stalled(today), stats.improvements(from)) { all, parts, muscles, stalled, improved ->
            val previous = range.previousStart(today)?.takeIf { start -> all.firstOrNull()?.let { it.date <= start.toString() } == true }
            val yearStart = today.monday().minusWeeks(52)
            TrainingUi(
                range, today,
                if (from == null) all else all.filter { it.date >= from.toString() },
                all.filter { it.date >= yearStart.toString() }, parts,
                currentStreak(all.mapTo(HashSet()) { LocalDate.parse(it.date) }, today),
                muscles, stalled, improved,
                previous?.let { start -> all.filter { it.date >= start.toString() && it.date < from.toString() } },
            )
        }
    }.asState()
    val records = records.current.asState()
    val metrics = body.metrics.asState()
    val photos = body.photos.asState()
    val photoFile: (String) -> File = photos::photo

    fun setMuscleTarget(muscle: String, sets: Int) = messenger.run {
        val all = settings.current().muscleTargets + (muscle to sets)
        settings.setRaw(SettingKeys.MUSCLE_TARGETS, all.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" })
    }
}
