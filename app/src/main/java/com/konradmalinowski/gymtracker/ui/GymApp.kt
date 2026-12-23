package com.konradmalinowski.gymtracker.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.konradmalinowski.gymtracker.MainViewModel
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.notifications.OPEN_GOALS
import com.konradmalinowski.gymtracker.notifications.OPEN_WORKOUT
import com.konradmalinowski.gymtracker.notifications.START_DAY
import com.konradmalinowski.gymtracker.notifications.START_EMPTY
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.exercises.ExerciseFormScreen
import com.konradmalinowski.gymtracker.ui.exercises.ExerciseScreen
import com.konradmalinowski.gymtracker.ui.exercises.ExercisesScreen
import com.konradmalinowski.gymtracker.ui.exercises.PickerScreen
import com.konradmalinowski.gymtracker.ui.goals.GoalFormScreen
import com.konradmalinowski.gymtracker.ui.goals.GoalsScreen
import com.konradmalinowski.gymtracker.ui.goals.ReminderFormScreen
import com.konradmalinowski.gymtracker.ui.goals.RemindersScreen
import com.konradmalinowski.gymtracker.ui.plans.PlanDayScreen
import com.konradmalinowski.gymtracker.ui.plans.PlanScreen
import com.konradmalinowski.gymtracker.ui.profile.PersonalScreen
import com.konradmalinowski.gymtracker.ui.profile.ProfileTab
import com.konradmalinowski.gymtracker.ui.progress.CompareScreen
import com.konradmalinowski.gymtracker.ui.progress.MetricScreen
import com.konradmalinowski.gymtracker.ui.progress.PhotoScreen
import com.konradmalinowski.gymtracker.ui.progress.PhotosScreen
import com.konradmalinowski.gymtracker.ui.progress.ProgressScreen
import com.konradmalinowski.gymtracker.ui.settings.BackupScreen
import com.konradmalinowski.gymtracker.ui.settings.SettingsGroup
import com.konradmalinowski.gymtracker.ui.settings.SettingsScreen
import com.konradmalinowski.gymtracker.ui.settings.UpdateScreen
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.today.TodayScreen
import com.konradmalinowski.gymtracker.ui.training.TrainingScreen
import com.konradmalinowski.gymtracker.ui.workout.LocalConsoleHeight
import com.konradmalinowski.gymtracker.ui.workout.SessionScreen
import com.konradmalinowski.gymtracker.ui.workout.WorkoutScreen
import com.konradmalinowski.gymtracker.ui.workout.rememberNow

private class TopLevel(val route: Any, private val en: String, private val pl: String, val icon: ImageVector, val selected: ImageVector) {
    val label get() = tr(en, pl)
}

private val TOP_LEVEL = listOf(
    TopLevel(TodayRoute, "Today", "Dzisiaj", Icons.Outlined.Today, Icons.Filled.Today),
    TopLevel(TrainingRoute, "Training", "Trening", Icons.Outlined.ViewList, Icons.Filled.ViewList),
    TopLevel(ExercisesRoute, "Exercises", "Ćwiczenia", Icons.Outlined.FitnessCenter, Icons.Filled.FitnessCenter),
    TopLevel(ProgressRoute, "Progress", "Postępy", Icons.Outlined.Insights, Icons.Filled.Insights),
    TopLevel(ProfileRoute, "Profile", "Profil", Icons.Outlined.Person, Icons.Filled.Person),
)

@Composable
fun GymApp(vm: MainViewModel, active: SessionEntity?) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = TOP_LEVEL.firstOrNull { top -> entry?.destination?.hasRoute(top.route::class) == true }
    val suite = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
    val snackbar = remember { SnackbarHostState() }
    val narrow = LocalConfiguration.current.screenWidthDp < 400
    val console = remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        vm.messenger.messages.collect { message ->
            val result = snackbar.showSnackbar(message.text, message.action, duration = if (message.action != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) vm.messenger.run { message.onAction() }
        }
    }
    val destination by vm.destination.collectAsStateWithLifecycle()
    LaunchedEffect(destination, entry != null) {
        if (destination == null || entry == null) return@LaunchedEffect
        val wanted = destination.orEmpty()
        when {
            wanted == START_EMPTY || wanted.startsWith(START_DAY) -> {
                val open: (String) -> Unit = { nav.navigate(WorkoutRoute(it)) { launchSingleTop = true } }
                if (active != null) open(active.id) else vm.startWorkout(wanted.removePrefix(START_DAY).takeIf { wanted != START_EMPTY }, open)
            }
            wanted == OPEN_WORKOUT -> active?.let { nav.navigate(WorkoutRoute(it.id)) { launchSingleTop = true } }
            wanted == OPEN_GOALS -> nav.navigate(GoalsRoute) { launchSingleTop = true }
        }
        vm.destination.value = null
    }

    NavigationSuiteScaffold(
        layoutType = if (current != null || entry == null) suite else NavigationSuiteType.None,
        navigationSuiteItems = {
            TOP_LEVEL.forEach { top ->
                val on = top === current
                item(on, { nav.openTop(top.route) }, { Icon(if (on) top.selected else top.icon, null) }, label = {
                    // Five labels share the width, so they stop growing before they get cut.
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(if (narrow) 1f else 1.15f))) { Text(top.label, maxLines = 1, softWrap = false) }
                })
            }
        },
    ) {
        Box {
            val strip = active != null && current != null && current.route != TodayRoute
            Column {
                Box(Modifier.weight(1f).then(if (strip) Modifier.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier)) { CompositionLocalProvider(LocalConsoleHeight provides console) { GymNavHost(nav) } }
                if (strip && active != null) ResumeStrip(active) { nav.navigate(WorkoutRoute(active.id)) { launchSingleTop = true } }
            }
            // Clears the workout controls or resume strip instead of covering them.
            val covered = if (strip) 72.dp else with(LocalDensity.current) { console.intValue.toDp() }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = covered))
        }
    }
}

@Composable
private fun ResumeStrip(session: SessionEntity, onClick: () -> Unit) {
    val now by rememberNow()
    Surface(onClick, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.navigationBarsPadding().heightIn(min = 56.dp).padding(horizontal = GUTTER), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(session.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatClock(((now - session.startedAt) / 1000).toInt()), style = Numerals.body)
            Text(tr("Resume", "Wróć"), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun NavHostController.openTop(route: Any) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun GymNavHost(nav: NavHostController) {
    // Taps that land while a screen is already leaving would otherwise navigate twice.
    fun ready() = nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
    fun go(route: Any) {
        if (ready()) nav.navigate(route) { launchSingleTop = true }
    }
    val back: () -> Unit = { if (ready()) nav.popBackStack() }
    val workout: (String) -> Unit = { nav.navigate(WorkoutRoute(it)) { launchSingleTop = true } }
    val session: (String) -> Unit = { nav.navigate(SessionRoute(it)) { launchSingleTop = true } }
    val exercise: (String) -> Unit = { go(ExerciseRoute(it)) }

    NavHost(
        nav, TodayRoute,
        enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(180)) }, popExitTransition = { fadeOut(tween(120)) },
    ) {
        composable<TodayRoute> {
            TodayScreen(hiltViewModel(), workout, { go(SessionRoute(it)) }, { nav.openTop(TrainingRoute) }, { go(PlanDayRoute(it)) }, { go(GoalsRoute) }, exercise, { go(UpdateRoute) })
        }
        composable<TrainingRoute> { TrainingScreen(hiltViewModel(), hiltViewModel(), { nav.navigate(PlanRoute(it)) }, { go(PlanDayRoute(it)) }, workout, session) }
        composable<PlanRoute> { PlanScreen(hiltViewModel(), back, { nav.navigate(PlanDayRoute(it)) }, { nav.navigate(PlanRoute(it)) }) }
        composable<PlanDayRoute> {
            val id = it.toRoute<PlanDayRoute>().dayId
            PlanDayScreen(hiltViewModel(), back, { go(PickerRoute(planDayId = id)) }, exercise, workout)
        }
        composable<ExercisesRoute> { ExercisesScreen(hiltViewModel(), exercise) { go(ExerciseFormRoute()) } }
        composable<PickerRoute> { PickerScreen(hiltViewModel(), back) { go(ExerciseFormRoute()) } }
        composable<ExerciseRoute> { ExerciseScreen(hiltViewModel(), back, { go(ExerciseFormRoute(it)) }, { go(SessionRoute(it)) }) }
        composable<ExerciseFormRoute> { ExerciseFormScreen(hiltViewModel(), back) }

        composable<WorkoutRoute> {
            val id = it.toRoute<WorkoutRoute>().sessionId
            WorkoutScreen(
                hiltViewModel(), { nav.popBackStack<WorkoutRoute>(inclusive = true) }, { go(PickerRoute(sessionId = id)) },
                { nav.navigate(SessionRoute(id, justFinished = true)) { popUpTo<WorkoutRoute> { inclusive = true } } },
                { go(PickerRoute(swapEntryId = it)) }, exercise,
            )
        }
        composable<SessionRoute> {
            val route = it.toRoute<SessionRoute>()
            SessionScreen(hiltViewModel(), route.justFinished, back, { nav.popBackStack<SessionRoute>(inclusive = true) }, { go(PickerRoute(sessionId = route.sessionId)) }, workout, { nav.navigate(PlanDayRoute(it)) }, exercise)
        }

        composable<GoalsRoute> { GoalsScreen(hiltViewModel(), back, { go(GoalFormRoute(it)) }, { go(RemindersRoute) }) }
        composable<GoalFormRoute> { GoalFormScreen(hiltViewModel(), back) }
        composable<RemindersRoute> { RemindersScreen(hiltViewModel(), back) { go(ReminderFormRoute(it)) } }
        composable<ReminderFormRoute> { ReminderFormScreen(hiltViewModel(), back) }

        composable<ProgressRoute> { ProgressScreen(hiltViewModel(), exercise, { go(MetricRoute(it)) }, { go(PhotosRoute) }, { go(GoalsRoute) }) }
        composable<MetricRoute> { MetricScreen(hiltViewModel(), back) }
        composable<PhotosRoute> { PhotosScreen(hiltViewModel(), back, { go(PhotoRoute(it)) }, { a, b -> go(ComparePhotosRoute(a, b)) }) }
        composable<PhotoRoute> { PhotoScreen(hiltViewModel(), it.toRoute<PhotoRoute>().photoId, back) }
        composable<ComparePhotosRoute> {
            val route = it.toRoute<ComparePhotosRoute>()
            CompareScreen(hiltViewModel(), route.firstId, route.secondId, back)
        }

        composable<ProfileRoute> { ProfileTab(hiltViewModel(), hiltViewModel(), { go(PersonalRoute) }, { go(SettingsRoute(it.name)) }, { go(GoalsRoute) }, { go(BackupRoute) }, { go(UpdateRoute) }) }
        composable<PersonalRoute> { PersonalScreen(hiltViewModel(), back) }
        composable<SettingsRoute> { SettingsScreen(SettingsGroup.valueOf(it.toRoute<SettingsRoute>().group), hiltViewModel(), back) }
        composable<BackupRoute> { BackupScreen(hiltViewModel(), back) }
        composable<UpdateRoute> { UpdateScreen(hiltViewModel(), back) }
    }
}
