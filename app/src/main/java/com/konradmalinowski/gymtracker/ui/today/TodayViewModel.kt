package com.konradmalinowski.gymtracker.ui.today

import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.GoalEntity
import com.konradmalinowski.gymtracker.data.db.PlanDayRow
import com.konradmalinowski.gymtracker.data.db.PlanEntity
import com.konradmalinowski.gymtracker.data.db.ProfileEntity
import com.konradmalinowski.gymtracker.data.db.RecordRow
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.db.SessionRow
import com.konradmalinowski.gymtracker.data.repo.GoalRepository
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.ProfileRepository
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.StatsRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.repo.isDueOn
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import com.konradmalinowski.gymtracker.update.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class TodayUi(
    val profile: ProfileEntity?,
    val active: SessionEntity?,
    val plan: PlanEntity?,
    val days: List<PlanDayRow>,
    val last: SessionRow?,
    val trained: Set<LocalDate>,
    val goals: List<Pair<GoalEntity, Double>>,
    val record: RecordRow?,
    val today: LocalDate,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val goalRepo: GoalRepository,
    private val messenger: Messenger,
    photos: PhotoStore,
    plans: PlanRepository,
    profiles: ProfileRepository,
    stats: StatsRepository,
    records: RecordRepository,
    updater: Updater,
) : ViewModel() {
    /** Refreshed whenever the screen comes back, so leaving the app open overnight does not show yesterday. */
    private val today = MutableStateFlow(LocalDate.now())
    fun refreshDate() {
        today.value = LocalDate.now()
    }

    val update = updater.state
    val avatar: (String) -> java.io.File = photos::avatar

    private val plan = plans.active.flatMapLatest { plan ->
        if (plan == null) flowOf(null to emptyList()) else plans.days(plan.id).map { plan to it }
    }
    private val goals = today.flatMapLatest { date ->
        combine(goalRepo.goals, goalRepo.entries(date, date)) { goals, entries ->
            val progress = entries.associate { it.goalId to it.progressValue }
            goals.filter { it.isDueOn(date) }.map { it to (progress[it.id] ?: 0.0) }
        }
    }
    private val week = today.flatMapLatest { date -> stats.sessions(date.monday()).map { rows -> date to rows.map { LocalDate.parse(it.date) }.toSet() } }

    val ui = combine(
        combine(profiles.profile, workouts.active, workouts.history(1), ::Triple),
        plan, goals, week, records.current,
    ) { (profile, active, history), (plan, days), goals, (date, trained), records ->
        TodayUi(profile, active, plan, days, history.firstOrNull(), trained, goals, records.firstOrNull(), date)
    }.asState()

    fun setGoal(id: String, value: Double) = messenger.run { goalRepo.setProgress(id, today.value, value) }
    fun startEmpty(open: (String) -> Unit) = messenger.run { open(workouts.startEmpty()) }
    fun startDay(id: String, open: (String) -> Unit) = messenger.run { open(workouts.startFromPlanDay(id)) }
}
