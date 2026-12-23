package com.konradmalinowski.gymtracker.ui.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.BuildConfig
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.SwitchEntry
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.update.UpdateWork
import com.konradmalinowski.gymtracker.update.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class UpdateViewModel @Inject constructor(val updater: Updater, private val settings: SettingsRepository, private val messenger: Messenger) : ViewModel() {
    fun setAuto(on: Boolean) = messenger.run { settings.set(DeviceKeys.UPDATE_AUTO, on) }
}

@Composable
fun UpdateScreen(vm: UpdateViewModel, onBack: () -> Unit) {
    val state by vm.updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val release = state.release
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val body = MaterialTheme.typography.bodyLarge
    Page(tr("Updates", "Aktualizacje"), onBack) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding.plusBottom())) {
            Column(Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
                Text(tr("Installed: ${BuildConfig.VERSION_NAME}", "Zainstalowana: ${BuildConfig.VERSION_NAME}"), style = body, color = quiet)
                Text(
                    when {
                        release != null -> tr("Version ${release.version} is ready", "Jest wersja ${release.version}")
                        state.upToDate -> tr("You have the latest version", "Masz najnowszą wersję")
                        else -> tr("Is there a newer version?", "Czy jest nowsza wersja?")
                    },
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineLarge,
                )
                if (release != null) {
                    Text(tr("Android will ask you to confirm. The app then closes, and your data and any open workout stay.", "Android poprosi o potwierdzenie. Potem aplikacja się zamknie, a dane i otwarty trening zostaną."), style = body, color = quiet)
                }
                state.error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = body, color = MaterialTheme.colorScheme.error) }
                when (state.work) {
                    UpdateWork.DOWNLOADING -> {
                        Text(tr("Downloading, ${(state.progress * 100).roundToInt()}%", "Pobieranie, ${(state.progress * 100).roundToInt()}%"), Modifier.padding(top = 8.dp), style = body)
                        LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
                        TextButton(vm.updater::cancel) { Text(tr("Cancel", "Anuluj")) }
                    }
                    else -> {
                        val label = when {
                            state.work == UpdateWork.CHECKING -> tr("Checking", "Sprawdzanie")
                            state.work == UpdateWork.INSTALLING -> tr("Preparing", "Przygotowywanie")
                            release != null -> tr("Download and install, ${release.size / 1_000_000} MB", "Pobierz i zainstaluj, ${release.size / 1_000_000} MB")
                            else -> tr("Check for updates", "Sprawdź aktualizacje")
                        }
                        Button({ if (release != null) vm.updater.install() else vm.updater.check() }, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 56.dp), enabled = state.work == UpdateWork.NONE, shape = MaterialTheme.shapes.small) {
                            Text(label, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                if (release != null) FlowRow {
                    TextButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, release.page.toUri())) } }) { Text(tr("What changed (in the browser)", "Co się zmieniło (w przeglądarce)")) }
                }
            }
            Rule()
            SwitchEntry(
                tr("Check once a day", "Sprawdzaj raz dziennie"), LocalSettings.current.updateAuto,
                tr("When you open the app. It asks GitHub for the latest version and sends none of your data.", "Po otwarciu aplikacji. Pyta GitHuba o najnowszą wersję i nie wysyła Twoich danych."),
                onChange = vm::setAuto,
            )
        }
    }
}
