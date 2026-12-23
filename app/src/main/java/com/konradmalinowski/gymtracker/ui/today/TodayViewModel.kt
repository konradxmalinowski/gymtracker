package com.konradmalinowski.gymtracker.ui.today

import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.db.GoalEntity
import com.konradmalinowski.gymtracker.data.db.PlanDayRow
import com.konradmalinowski.gymtracker.data.db.PlanEntity
import com.konradmalinowski.gymtracker.data.db.RecordRow
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.db.SessionRow
import com.konradmalinowski.gymtracker.data.db.SessionTotal
import com.konradmalinowski.gymtracker.data.repo.GoalRepository
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.StatsRepository
import com.konradmalinowski.gymtracker.data.repo.UpcomingDay
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.repo.isDueOn
import com.konradmalinowski.gymtracker.data.repo.upcomingDay
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import com.konradmalinowski.gymtracker.ui.workout.name
import com.konradmalinowski.gymtracker.update.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** One exercise of the next or current workout, counted in sets. */
data class PlannedExercise(val id: String, val name: String, val done: Int, val total: Int)

data class NextWorkout(val upcoming: UpcomingDay?, val exercises: List<PlannedExercise>, val previous: SessionEntity?)

data class WeekTotals(val workouts: Int, val volumeKg: Double, val sets: Int) {
    constructor(rows: List<SessionTotal>) : this(rows.size, rows.sumOf { it.volumeKg ?: 0.0 }, rows.sumOf { it.sets ?: 0 })
}

data class Week(val today: LocalDate, val trained: Set<LocalDate>, val now: WeekTotals, val before: WeekTotals)

data class TodayUi(
    val active: SessionEntity?,
    val plan: PlanEntity?,
    val days: List<PlanDayRow>,
    val last: SessionRow?,
    val next: NextWorkout,
    val week: Week,
    val goals: List<Pair<GoalEntity, Double>>,
    val record: RecordRow?,
) {
    val today get() = week.today
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val goalRepo: GoalRepository,
    private val messenger: Messenger,
    plans: PlanRepository,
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

    private val plan = plans.active.flatMapLatest { plan ->
        if (plan == null) flowOf(null to emptyList()) else plans.days(plan.id).map { plan to it }
    }
    private val next = combine(workouts.active.map { it?.id }.distinctUntilChanged(), plan, today, ::Triple).flatMapLatest { (activeId, plan, date) ->
        val upcoming = upcomingDay(plan.second, date)
        when {
            activeId != null -> workouts.detail(activeId).map { detail ->
                NextWorkout(upcoming, detail?.exercises.orEmpty().map { item -> PlannedExercise(item.entry.id, item.name, item.sets.count { it.isCompleted }, item.sets.size) }, null)
            }
            upcoming == null -> flowOf(NextWorkout(null, emptyList(), null))
            else -> combine(plans.exercises(upcoming.day.id), workouts.lastOfDay(upcoming.day.id)) { rows, last ->
                NextWorkout(upcoming, rows.map { PlannedExercise(it.id, it.name, 0, it.targetSets ?: 1) }, last)
            }
        }
    }
    private val goals = today.flatMapLatest { date ->
        combine(goalRepo.goals, goalRepo.entries(date, date)) { goals, entries ->
            val progress = entries.associate { it.goalId to it.progressValue }
            goals.filter { it.isDueOn(date) }.map { it to (progress[it.id] ?: 0.0) }
        }
    }
    private val week = today.flatMapLatest { date ->
        val monday = date.monday()
        stats.sessions(monday.minusWeeks(1)).map { rows ->
            val (now, before) = rows.partition { it.date >= monday.toString() }
            Week(date, now.mapTo(HashSet()) { LocalDate.parse(it.date) }, WeekTotals(now), WeekTotals(before))
        }
    }

    val ui = combine(
        combine(workouts.active, workouts.history(1), ::Pair),
        plan, next, week, combine(goals, records.current, ::Pair),
    ) { (active, history), (plan, days), next, week, (goals, records) ->
        TodayUi(active, plan, days, history.firstOrNull(), next, week, goals, records.firstOrNull())
    }.asState()

    fun setGoal(id: String, value: Double) = messenger.run { goalRepo.setProgress(id, today.value, value) }
    fun startEmpty(open: (String) -> Unit) = messenger.run { open(workouts.startEmpty()) }
    fun startDay(id: String, open: (String) -> Unit) = messenger.run { open(workouts.startFromPlanDay(id)) }
}
