package com.konradmalinowski.gymtracker.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.repo.ExerciseFilter
import com.konradmalinowski.gymtracker.data.repo.ExerciseRepository
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.repo.filterExercises
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update

/** Library for browsing, and the multi-select picker when opened for a workout or a plan day. */
@HiltViewModel
class ExercisesViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val plans: PlanRepository,
    private val messenger: Messenger,
) : ViewModel() {
    private val sessionId: String? = handle["sessionId"]
    private val dayId: String? = handle["planDayId"]

    val filter = MutableStateFlow(ExerciseFilter())
    /** In the order they were tapped: that is the order they are added in. */
    val chosen = MutableStateFlow(emptyList<String>())
    val rows = combine(repo.library, filter, ::filterExercises).flowOn(Dispatchers.Default).asState()

    fun toggle(id: String) = chosen.update { if (id in it) it - id else it + id }
    fun setFavorite(id: String, favorite: Boolean) = messenger.run { repo.setFavorite(id, favorite) }
    fun confirm(onDone: () -> Unit) = messenger.run {
        val ids = chosen.value
        when {
            sessionId != null -> workouts.addExercises(sessionId, ids)
            dayId != null -> plans.addExercises(dayId, ids)
        }
        onDone()
    }
}
