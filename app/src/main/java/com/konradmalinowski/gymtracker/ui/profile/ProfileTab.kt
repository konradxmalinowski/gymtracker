package com.konradmalinowski.gymtracker.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.BuildConfig
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.isDeload
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
import com.konradmalinowski.gymtracker.ui.components.Avatar
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.SwitchEntry
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.lock.AppLock
import com.konradmalinowski.gymtracker.ui.lock.hasScreenLock
import com.konradmalinowski.gymtracker.ui.lock.rememberOwnerCheck
import com.konradmalinowski.gymtracker.ui.settings.SettingsGroup
import com.konradmalinowski.gymtracker.ui.settings.SettingsViewModel
import com.konradmalinowski.gymtracker.ui.settings.SourcesDialog
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import java.time.LocalDate

/** The person and everything about the app itself. Each row shows its current value, so most visits end here. */
@Composable
fun ProfileTab(vm: ProfileViewModel, settingsVm: SettingsViewModel, openPersonal: () -> Unit, openGroup: (SettingsGroup) -> Unit, openGoals: () -> Unit, openBackup: () -> Unit, openUpdates: () -> Unit) {
    val profile = vm.profile.collectAsStateWithLifecycle().value?.firstOrNull()
    val settings = LocalSettings.current
    val context = LocalContext.current
    var sources by rememberSaveable { mutableStateOf(false) }
    val health = remember { settingsVm.healthStatus != HealthConnectClient.SDK_UNAVAILABLE }
    val on = tr("On", "Włączone")
    val off = tr("Off", "Wyłączone")

    @Composable
    fun Group(group: SettingsGroup, value: String) = Entry(group.label, supporting = value, onClick = { openGroup(group) })

    Page(tr("Profile", "Profil")) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding.plusBottom())) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = tr("Edit", "Edytuj"), onClick = openPersonal).padding(horizontal = GUTTER, vertical = 12.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                Avatar(profile?.avatarFileName?.let(vm::avatar), 64.dp, null)
                Column {
                    Text(profile?.nickname.orEmpty(), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tr("Photo and personal details", "Zdjęcie i dane osobowe"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Section(tr("Training", "Trening"))
            val increments = "+${settings.weightUnit.format(settings.upperIncrementKg)} / +${settings.weightUnit.format(settings.lowerIncrementKg)}"
            Group(
                SettingsGroup.WORKOUT,
                if (isDeload(settings.deloadUntil, LocalDate.now())) tr("Deload until ${settings.deloadUntil!!.short()}", "Deload do ${settings.deloadUntil!!.short()}") else tr("Steps $increments, 1RM: ${settings.oneRmFormula.label}", "Progresja $increments, 1RM: ${settings.oneRmFormula.label}"),
            )
            Rule(GUTTER)
            Group(SettingsGroup.REST, "${formatClock(settings.defaultRestSeconds)}, ${if (settings.timerAutoStart) tr("starts after each set", "start po każdej serii") else tr("started by hand", "start ręczny")}")
            Rule(GUTTER)
            Group(SettingsGroup.PLATES, tr("Barbell ${settings.weightUnit.format(settings.barWeightKg)}", "Sztanga ${settings.weightUnit.format(settings.barWeightKg)}"))
            Rule(GUTTER)
            Group(SettingsGroup.REMINDER, if (settings.reminderEnabled) "${settings.reminderDays.weekdaysLabel()}, ${settings.reminderTime}" else off)
            Rule(GUTTER)
            Entry(tr("Daily goals", "Cele dzienne"), supporting = tr("Habits, amounts and their reminders", "Nawyki, ilości i przypomnienia"), onClick = openGoals)

            Section(tr("App", "Aplikacja"))
            Group(SettingsGroup.APPEARANCE, "${settings.theme.label}, ${settings.weightUnit.label}, ${settings.lengthUnit.label}")
            Rule(GUTTER)
            if (health) {
                Group(SettingsGroup.HEALTH, if (settings.healthWrite || settings.healthWeight) on else off)
                Rule(GUTTER)
            }
            val secured = context.hasScreenLock()
            val switchLock = rememberOwnerCheck {
                AppLock.unlock()
                settingsVm.set(DeviceKeys.APP_LOCK, !settings.appLock)
            }
            SwitchEntry(
                tr("Lock the app", "Blokuj aplikację"), settings.appLock && secured,
                if (secured) tr("Asks for your fingerprint, face or screen lock on opening and after 5 minutes away", "Prosi o odcisk palca, twarz lub blokadę ekranu przy otwarciu i po 5 minutach poza aplikacją")
                else tr("Set a screen lock on the phone first", "Najpierw ustaw blokadę ekranu w telefonie"),
                enabled = secured,
            ) { switchLock() }

            Section(tr("Data", "Dane"))
            Entry(tr("Backup and import", "Kopia i import"), supporting = tr("Everything is on this phone only, so keep a copy elsewhere", "Wszystko jest tylko na tym telefonie, więc trzymaj kopię gdzie indziej"), onClick = openBackup)

            Section(tr("About", "O aplikacji"))
            Entry(tr("Updates", "Aktualizacje"), supporting = tr("You have version ${BuildConfig.VERSION_NAME}", "Masz wersję ${BuildConfig.VERSION_NAME}"), onClick = openUpdates)
            Rule(GUTTER)
            Entry(tr("Exercise sources", "Źródła ćwiczeń"), supporting = tr("Who made the library, and its licences", "Autorzy bazy ćwiczeń i licencje"), onClick = { sources = true })
        }
    }
    if (sources) SourcesDialog { sources = false }
}
