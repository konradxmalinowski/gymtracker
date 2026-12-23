package com.konradmalinowski.gymtracker.ui.plans

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.PlanExerciseRow
import com.konradmalinowski.gymtracker.data.db.PlanRow
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.transfer.InvalidBackupException
import com.konradmalinowski.gymtracker.data.transfer.TransferRepository
import com.konradmalinowski.gymtracker.data.transfer.decodePlan
import com.konradmalinowski.gymtracker.data.transfer.encodePlan
import com.konradmalinowski.gymtracker.domain.ReadyPlan
import com.konradmalinowski.gymtracker.domain.fold
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlansViewModel @Inject constructor(private val repo: PlanRepository, private val workouts: WorkoutRepository, private val transfer: TransferRepository, private val messenger: Messenger) : ViewModel() {
    val plans = repo.plans.asState()
    val activeDays = repo.active.map { it?.id }.distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.days(id) }.asState()
    val inWorkout = workouts.active.map { it != null }.asState()
    fun start(dayId: String, open: (String) -> Unit) = messenger.run { open(workouts.startFromPlanDay(dayId)) }

    /** The first plan is almost always the one to train, so it needs no second step. */
    private suspend fun opened(id: String, open: (String) -> Unit) {
        if (plans.value?.isEmpty() == true) repo.setActive(id, true)
        open(id)
    }

    fun create(name: String, open: (String) -> Unit) = messenger.run { opened(repo.create(name, ""), open) }
    fun addReady(plan: ReadyPlan, open: (String) -> Unit) = messenger.run {
        opened(checkNotNull(repo.addReady(plan)) { "Catalog is empty" }, open)
    }

    fun import(uri: Uri, open: (String) -> Unit) = messenger.run {
        try {
            opened(repo.addFile(decodePlan(transfer.read(uri))), open)
        } catch (e: InvalidBackupException) {
            messenger.show(e.message.orEmpty())
        }
    }

    fun setActive(id: String, active: Boolean) = messenger.run { repo.setActive(id, active) }
    fun duplicate(id: String) = messenger.run { repo.duplicate(id) }
    fun delete(plan: PlanRow) = messenger.run {
        repo.delete(plan.id)
        messenger.undo(tr("Plan deleted", "Plan usunięty")) {
            repo.restore(plan.id)
            if (plan.isActive) repo.setActive(plan.id, true)
        }
    }
}

@HiltViewModel
class PlanViewModel @Inject constructor(handle: SavedStateHandle, private val repo: PlanRepository, private val photos: PhotoStore, private val messenger: Messenger) : ViewModel() {
    private val id: String = checkNotNull(handle["planId"])
    val ui = combine(repo.plan(id), repo.days(id)) { plan, days -> plan to days }.asState()

    fun edit(name: String, description: String) = messenger.run { repo.edit(id, name, description) }
    fun setActive(active: Boolean) = messenger.run { repo.setActive(id, active) }
    fun share(send: (Uri) -> Unit) = messenger.run {
        val file = repo.toFile(id) ?: return@run
        val name = file.name.fold().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "plan" }
        send(photos.shareableFile("$name.gymplan.json", encodePlan(file)))
    }

    fun duplicate(open: (String) -> Unit) = messenger.run { repo.duplicate(id)?.let(open) }
    fun delete(wasActive: Boolean, onDone: () -> Unit) = messenger.run {
        onDone()
        repo.delete(id)
        messenger.undo(tr("Plan deleted", "Plan usunięty")) {
            repo.restore(id)
            if (wasActive) repo.setActive(id, true)
        }
    }

    fun addDay(name: String, open: (String) -> Unit) = messenger.run { open(repo.addDay(id, name)) }
    fun duplicateDay(dayId: String) = messenger.run { repo.duplicateDay(dayId) }
    fun reorderDays(ids: List<String>) = messenger.run { repo.reorderDays(id, ids) }
    fun deleteDay(dayId: String) = messenger.run {
        repo.setDayDeleted(dayId, true)
        messenger.undo(tr("Day deleted", "Dzień usunięty")) { repo.setDayDeleted(dayId, false) }
    }
}

@HiltViewModel
class PlanDayViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: PlanRepository,
    private val workouts: WorkoutRepository,
    private val messenger: Messenger,
) : ViewModel() {
    private val id: String = checkNotNull(handle["dayId"])
    val ui = combine(repo.day(id), repo.exercises(id), workouts.active, ::Triple).asState()

    fun setWeekdays(mask: Int) = messenger.run { repo.setWeekdays(id, mask) }
    fun edit(name: String, note: String) = messenger.run { repo.editDay(id, name, note) }
    fun reorder(ids: List<String>) = messenger.run { repo.reorderExercises(id, ids) }
    fun superset(rowId: String) = messenger.run { repo.supersetWithNext(id, rowId) }
    fun leaveSuperset(rowId: String) = messenger.run { repo.leaveSuperset(id, rowId) }
    fun setTarget(row: PlanExerciseRow) = messenger.run {
        repo.editExercise(row.id) {
            it.copy(
                targetSets = row.targetSets, targetRepMin = row.targetRepMin, targetRepMax = row.targetRepMax,
                targetRpe = row.targetRpe, restSeconds = row.restSeconds, note = row.note?.trim()?.ifEmpty { null },
            )
        }
    }

    fun remove(rowId: String) = messenger.run {
        repo.editExercise(rowId) { it.copy(deletedAt = System.currentTimeMillis()) }
        messenger.undo(tr("Exercise removed", "Ćwiczenie usunięte")) { repo.editExercise(rowId) { it.copy(deletedAt = null) } }
    }

    fun delete(onDone: () -> Unit) = messenger.run {
        onDone()
        repo.setDayDeleted(id, true)
        messenger.undo(tr("Day deleted", "Dzień usunięty")) { repo.setDayDeleted(id, false) }
    }

    fun start(open: (String) -> Unit) = messenger.run { open(workouts.startFromPlanDay(id)) }
}
