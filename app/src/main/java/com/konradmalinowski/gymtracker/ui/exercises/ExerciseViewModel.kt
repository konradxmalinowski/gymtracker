package com.konradmalinowski.gymtracker.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.ExerciseEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseMuscleEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseUserDataEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseVideoEntity
import com.konradmalinowski.gymtracker.data.db.RecordEntity
import com.konradmalinowski.gymtracker.data.db.WorkingSetView
import com.konradmalinowski.gymtracker.data.repo.CustomExercise
import com.konradmalinowski.gymtracker.data.repo.ExerciseNotes
import com.konradmalinowski.gymtracker.data.repo.ExerciseRepository
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.TargetRepository
import com.konradmalinowski.gymtracker.data.repo.decodeList
import com.konradmalinowski.gymtracker.data.repo.title
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import com.konradmalinowski.gymtracker.ui.workout.values
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class ExerciseUi(
    val exercise: ExerciseEntity,
    val personal: ExerciseUserDataEntity?,
    val muscles: List<ExerciseMuscleEntity>,
    val videos: List<ExerciseVideoEntity>,
    /** Newest workout first, sets in the order they were done. */
    val history: List<Pair<LocalDate, List<WorkingSetView>>>,
    val records: List<RecordEntity>,
    /** In the unit of the exercise's main measure: kilograms, reps or seconds. */
    val goal: Double? = null,
    val polishNote: String? = null,
) {
    val name get() = personal?.displayNameOverride ?: exercise.title
    val tracking get() = TrackingType.of(exercise.trackingType)
}

@HiltViewModel
class ExerciseViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: ExerciseRepository,
    records: RecordRepository,
    private val targets: TargetRepository,
    private val notes: ExerciseNotes,
    private val messenger: Messenger,
) : ViewModel() {
    private val id: String = checkNotNull(handle["exerciseId"])
    val ui = combine(
        combine(repo.exercise(id), repo.userData(id), repo.muscles(id), repo.videos(id)) { exercise, personal, muscles, videos ->
            exercise?.let { ExerciseUi(it, personal, muscles, videos, emptyList(), emptyList(), polishNote = it.catalogSlug?.let { slug -> notes.polish(slug) }) }
        },
        repo.workingSets(id), records.forExercise(id), targets.forExercise(id),
    ) { base, sets, found, goal ->
        val sessions = sets.groupBy { it.sessionId }.values.sortedByDescending { rows -> rows.maxOf { it.performedAt } }
        Result(base?.copy(history = sessions.map { rows -> LocalDate.parse(rows.first().localDate) to rows.sortedBy { it.performedAt } }, records = found.filter { it.isCurrent }, goal = goal?.value))
    }.asState()

    /** Wrapped so that "deleted" and "still loading" stay apart. */
    class Result(val exercise: ExerciseUi?)

    fun setFavorite(on: Boolean) = messenger.run { repo.setFavorite(id, on) }
    fun setPersonal(name: String, note: String, rest: Int?) = messenger.run { repo.setPersonal(id, name, note, rest) }
    fun setGoal(value: Double?) = messenger.run { targets.setForExercise(id, value) }
    fun addVideo(title: String, url: String) = messenger.run { repo.addVideo(id, title, url) }
    fun deleteVideo(videoId: String) = messenger.run { repo.deleteVideo(videoId) }
    fun delete(onDone: () -> Unit) = messenger.run {
        if (repo.deleteCustom(id)) {
            onDone()
            messenger.show(tr("Exercise deleted", "Ćwiczenie usunięte"))
        } else messenger.show(tr("A plan still uses this exercise. Remove it from the plan first.", "To ćwiczenie jest jeszcze w planie. Najpierw usuń je z planu."))
    }
}

@HiltViewModel
class ExerciseFormViewModel @Inject constructor(handle: SavedStateHandle, private val repo: ExerciseRepository, private val messenger: Messenger) : ViewModel() {
    private val id: String? = handle["exerciseId"]
    val isNew = id == null
    val initial = kotlinx.coroutines.flow.flow {
        val row = id?.let { repo.find(it) }
        val muscles = id?.let { repo.musclesOf(it) }.orEmpty()
        emit(
            CustomExercise(
                row?.nameEn.orEmpty(), row?.equipmentSlug, row?.category ?: "strength", TrackingType.of(row?.trackingType.orEmpty()),
                muscles.filter { it.role == "primary" }.map { it.muscleSlug }.toSet(), muscles.filter { it.role != "primary" }.map { it.muscleSlug }.toSet(),
                row?.let { decodeList(it.instructions) }.orEmpty(),
            ),
        )
    }.asState()

    fun save(form: CustomExercise, onDone: (String) -> Unit) = messenger.run { onDone(repo.saveCustom(id, form)) }
}
