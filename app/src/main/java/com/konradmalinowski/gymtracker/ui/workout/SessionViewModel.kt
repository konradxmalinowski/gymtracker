package com.konradmalinowski.gymtracker.ui.workout

import kotlinx.coroutines.flow.distinctUntilChangedBy
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.konradmalinowski.gymtracker.data.db.ActiveStateEntity
import com.konradmalinowski.gymtracker.data.db.PlanDayExerciseEntity
import com.konradmalinowski.gymtracker.data.db.RecordRow
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.db.WorkingSetView
import com.konradmalinowski.gymtracker.data.repo.LoggedExercise
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.SessionDetail
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.settings.Settings
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.ProgressionInput
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.Suggestion
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.suggestNext
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.notifications.RestTimer
import com.konradmalinowski.gymtracker.ui.Messenger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SessionUi(
    /** Null once the workout has been deleted or discarded. */
    val detail: SessionDetail?,
    val last: Map<String, List<WorkingSetView>>,
    val targets: Map<String, PlanDayExerciseEntity>,
    val suggestions: Map<String, Suggestion>,
    val records: List<RecordRow>,
    val timer: ActiveStateEntity?,
    /** The same plan day done the time before. */
    val previous: SessionEntity? = null,
)

val WorkingSetView.values get() = SetValues(weightKg, reps, durationSeconds, distanceM)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SessionViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val workouts: WorkoutRepository,
    private val plans: PlanRepository,
    private val timer: RestTimer,
    private val photos: PhotoStore,
    private val settings: SettingsRepository,
    private val messenger: Messenger,
) : ViewModel() {
    val sessionId: String = checkNotNull(handle["sessionId"])

    private val detail = workouts.detail(sessionId)
    private val last: Flow<Map<String, List<WorkingSetView>>> = detail
        .map { d -> d?.exercises.orEmpty().map { it.entry.exerciseId }.distinct() }.distinctUntilChanged()
        .mapLatest { ids -> ids.associateWith { workouts.lastSets(it, sessionId) } }.onStart { emit(emptyMap()) }
    private val targets = detail.map { it?.session?.planDayId }.distinctUntilChanged()
        .flatMapLatest { day -> if (day == null) flowOf(emptyList()) else plans.targets(day) }
        .map { rows -> rows.associateBy { it.exerciseId } }

    val ui = combine(
        combine(detail, last, targets, settings.settings) { detail, last, targets, options ->
            SessionUi(detail, last, targets, detail?.takeIf { !it.session.isDeload }?.exercises.orEmpty().associate { it.entry.exerciseId to suggest(it, last, targets, options) }.mapNotNullValues(), emptyList(), null)
        },
        workouts.sessionRecords(sessionId),
        workouts.timerState(sessionId),
        detail.map { it?.session }.distinctUntilChangedBy { it?.planDayId to it?.startedAt }.mapLatest { it?.let { session -> workouts.previousOfDay(session) } },
    ) { base, records, timer, previous -> base.copy(records = records, timer = timer, previous = previous) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun suggest(item: LoggedExercise, last: Map<String, List<WorkingSetView>>, targets: Map<String, PlanDayExerciseEntity>, options: Settings): Suggestion? {
        val exercise = item.exercise ?: return null
        val tracking = TrackingType.of(exercise.trackingType)
        if (tracking != TrackingType.WEIGHT_REPS && !tracking.isBodyweight) return null
        val sets = last[exercise.id].orEmpty().map { it.values }
        if (sets.isEmpty()) return null
        val target = targets[exercise.id]
        return suggestNext(
            ProgressionInput(
                sets, target?.targetRepMin, target?.targetRepMax,
                isLowerBody = exercise.bodyPart == "legs", isDumbbell = exercise.equipmentSlug == "dumbbell",
                upperIncrementKg = options.upperIncrementKg, lowerIncrementKg = options.lowerIncrementKg,
                isBodyweight = tracking.isBodyweight,
            ),
        )
    }

    // Typing produces many small writes; the lock keeps them in order, so ticking a set always wins over the edit before it.
    private val writes = Mutex()
    private fun write(block: suspend () -> Unit) = messenger.run(tr("The change was not saved. Try again.", "Zmiana nie została zapisana. Spróbuj ponownie.")) { writes.withLock { block() } }

    fun saveValues(setId: String, values: SetValues) = write {
        workouts.updateSet(setId) {
            it.copy(weightKg = values.weightKg, reps = values.reps, durationSeconds = values.durationSeconds, distanceM = values.distanceM)
        }
    }

    fun complete(set: SetEntity, values: SetValues, onRecord: () -> Unit) = write {
        val result = workouts.completeSet(set.id, values.copy(rpe = set.rpe)) ?: return@write
        if (settings.current().timerAutoStart) result.restSeconds?.let { timer.start(sessionId, it) }
        if (result.records.isNotEmpty()) {
            onRecord()
            val types = result.records.map { RecordType.of(it.recordType) }.distinct()
            val main = listOf(RecordType.MAX_WEIGHT, RecordType.ESTIMATED_1RM).firstOrNull { it in types } ?: types.first()
            messenger.show(tr("New record: ${main.label.lowercase()}", "Nowy rekord: ${main.label.lowercase()}") + if (types.size > 1) tr(" and ${types.size - 1} more", " i jeszcze ${types.size - 1}") else "")
        }
    }

    /** Set being timed, and the elapsed-realtime moment it started. Lives here so turning the phone does not reset it. */
    val stopwatch = MutableStateFlow<Pair<String, Long>?>(null)

    fun startStopwatch(setId: String) {
        stopwatch.value = setId to SystemClock.elapsedRealtime()
    }

    fun stopStopwatch(set: SetEntity, values: SetValues, onRecord: () -> Unit) {
        val (id, start) = stopwatch.value ?: return
        stopwatch.value = null
        val seconds = ((SystemClock.elapsedRealtime() - start) / 1000).toInt()
        if (id == set.id && seconds > 0) complete(set, values.copy(durationSeconds = seconds), onRecord)
    }

    fun addWarmup(entryId: String) = write {
        val before = workouts.addWarmup(entryId)
        if (before == null) messenger.show(tr("Enter the working weight first. It has to be heavy enough to warm up to.", "Najpierw wpisz ciężar roboczy. Musi być na tyle duży, żeby było do czego się rozgrzać."))
        else messenger.undo(tr("Warm-up sets added", "Dodano serie rozgrzewkowe")) { workouts.undoWarmup(entryId, before) }
    }

    val planList = plans.plans.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun repeat(open: (String) -> Unit) = write {
        val id = workouts.repeat(sessionId)
        if (id == null) messenger.show(tr("Finish the workout in progress first.", "Najpierw zakończ trwający trening.")) else open(id)
    }

    /** A null [planId] creates a plan named after the workout. */
    fun saveToPlan(planId: String?, name: String, open: (String) -> Unit) = write {
        open(plans.addDayFromSession(planId ?: plans.create(name, ""), sessionId, name))
    }

    fun uncomplete(setId: String) = write { workouts.uncompleteSet(setId) }
    fun setType(setId: String, type: SetType) = write { workouts.updateSet(setId) { it.copy(setType = type.key) } }
    fun setRpe(setId: String, rpe: Double?) = write { workouts.updateSet(setId) { it.copy(rpe = rpe) } }
    fun setSetNote(setId: String, note: String) = write { workouts.updateSet(setId) { it.copy(note = note.trim().ifEmpty { null }) } }
    fun addSet(entryId: String) = write { workouts.addSet(entryId) }
    fun addDrop(setId: String) = write { workouts.addDrop(setId) }
    fun deleteSet(setId: String) = write {
        val at = workouts.deleteSet(setId)
        messenger.undo(tr("Set deleted", "Seria usunięta")) { workouts.restoreSet(setId, at) }
    }

    fun applySuggestion(item: LoggedExercise, suggestion: Suggestion) = write {
        item.sets.filter { !it.isCompleted && it.parentSetId == null && it.type() != SetType.WARMUP }.forEach { set ->
            workouts.updateSet(set.id) { it.copy(weightKg = suggestion.weightKg, reps = suggestion.reps) }
        }
    }

    private fun SetEntity.type() = SetType.of(setType)

    fun removeExercise(entryId: String) = write {
        val at = workouts.removeExercise(entryId)
        messenger.undo(tr("Exercise removed", "Ćwiczenie usunięte")) { workouts.restoreExercise(entryId, at) }
    }

    fun reorder(ids: List<String>) = write { workouts.reorderExercises(sessionId, ids) }
    fun supersetWithNext(entryId: String) = write { workouts.supersetWithNext(sessionId, entryId) }
    fun leaveSuperset(entryId: String) = write { workouts.leaveSuperset(entryId) }
    fun setExerciseNote(entryId: String, note: String) = write { workouts.setExerciseNote(entryId, note) }
    fun setExerciseRest(entryId: String, seconds: Int?) = write { workouts.setExerciseRest(entryId, seconds) }
    fun rename(title: String) = write { workouts.rename(sessionId, title) }
    fun setNotes(notes: String) = write { workouts.setNotes(sessionId, notes) }
    fun setDuration(seconds: Int) = write { workouts.setDuration(sessionId, seconds) }

    fun startRest(seconds: Int) = write { timer.start(sessionId, seconds) }
    fun adjustRest(delta: Int) = write { timer.adjust(sessionId, delta) }
    fun skipRest() = write { timer.stop(sessionId) }
    fun restOver() = write { timer.onFinished(sessionId) }

    fun finish(onDone: () -> Unit) = write {
        timer.stop(sessionId)
        workouts.finish(sessionId)
        onDone()
    }

    fun discard(onDone: () -> Unit) = write {
        timer.stop(sessionId)
        onDone()
        workouts.discard(sessionId)
    }

    fun delete(onDone: () -> Unit) = write {
        onDone()
        workouts.delete(sessionId)
        messenger.show(tr("Workout deleted", "Trening usunięty"))
    }

    fun share(bitmap: Bitmap, onReady: (Uri) -> Unit) = messenger.run(tr("The image could not be created.", "Nie udało się utworzyć obrazu.")) { onReady(photos.shareable(bitmap)) }
}

private fun <K, V : Any> Map<K, V?>.mapNotNullValues(): Map<K, V> = buildMap { this@mapNotNullValues.forEach { (k, v) -> if (v != null) put(k, v) } }
