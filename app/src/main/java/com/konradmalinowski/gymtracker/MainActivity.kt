package com.konradmalinowski.gymtracker

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.konradmalinowski.gymtracker.data.db.CatalogSeeder
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.repo.BodyRepository
import com.konradmalinowski.gymtracker.data.repo.ProfileRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.settings.Settings
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.data.transfer.TransferRepository
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.notifications.EXTRA_DESTINATION
import com.konradmalinowski.gymtracker.notifications.ReminderScheduler
import com.konradmalinowski.gymtracker.ui.GymApp
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.onboarding.OnboardingScreen
import com.konradmalinowski.gymtracker.ui.theme.GymTheme
import com.konradmalinowski.gymtracker.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

enum class Startup { WORKING, READY, FAILED }

data class MainUi(val settings: Settings, val startup: Startup, val hasProfile: Boolean, val active: SessionEntity?)

@HiltViewModel
class MainViewModel @Inject constructor(
    val messenger: Messenger,
    settings: SettingsRepository,
    profiles: ProfileRepository,
    workouts: WorkoutRepository,
    private val transfer: TransferRepository,
    private val seeder: CatalogSeeder,
    private val body: BodyRepository,
    private val reminders: ReminderScheduler,
) : ViewModel() {
    private val startup = MutableStateFlow(Startup.WORKING)
    /** Screen requested by a notification, consumed once navigation is ready. */
    val destination = MutableStateFlow<String?>(null)
    val ui = combine(settings.settings, startup, profiles.profile, workouts.active) { settings, startup, profile, active ->
        MainUi(settings, startup, profile != null, active)
    }.asState()

    init {
        start()
    }

    fun start() {
        startup.value = Startup.WORKING
        viewModelScope.launch {
            startup.value = try {
                // The old database comes first: it carries catalogue ids that workouts refer to.
                transfer.migrateLegacyDatabase()
                seeder.seedIfNeeded()
                Startup.READY
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GymTracker", "Startup failed", e)
                Startup.FAILED
            }
            if (startup.value == Startup.READY) messenger.run {
                body.purgeDeletedPhotos()
                reminders.rescheduleAll()
            }
        }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { vm.ui.value.let { it == null || it.startup == Startup.WORKING } }
        if (savedInstanceState == null) vm.destination.value = intent.getStringExtra(EXTRA_DESTINATION)
        setContent {
            val ui = vm.ui.collectAsStateWithLifecycle().value ?: return@setContent
            val dark = ui.settings.isDark()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            GymTheme(ui.settings) {
                when {
                    ui.startup == Startup.FAILED -> StartupFailed(vm::start)
                    ui.startup == Startup.WORKING -> Surface(Modifier.fillMaxSize()) {}
                    !ui.hasProfile -> OnboardingScreen(hiltViewModel())
                    else -> GymApp(vm, ui.active)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_DESTINATION)?.let { vm.destination.value = it }
    }
}

@Composable
private fun StartupFailed(onRetry: () -> Unit) = Surface(Modifier.fillMaxSize()) {
    Box(Modifier.safeDrawingPadding(), Alignment.CenterStart) {
        Empty(tr("GymTracker could not open its data", "GymTracker nie mógł otworzyć swoich danych"), tr("Your workouts have not been changed. Check that the phone has free storage, then try again.", "Twoje treningi nie zostały zmienione. Sprawdź, czy telefon ma wolne miejsce, i spróbuj ponownie.")) {
            Button(onRetry, shape = MaterialTheme.shapes.small) { Text(tr("Try again", "Spróbuj ponownie")) }
        }
    }
}
