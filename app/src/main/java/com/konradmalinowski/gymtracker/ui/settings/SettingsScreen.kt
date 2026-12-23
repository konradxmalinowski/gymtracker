package com.konradmalinowski.gymtracker.ui.settings

import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.BuildConfig
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.LanguageChoice
import com.konradmalinowski.gymtracker.data.settings.SettingKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.data.settings.ThemeMode
import com.konradmalinowski.gymtracker.data.settings.reminderDaysJson
import com.konradmalinowski.gymtracker.domain.DELOAD_DAYS
import com.konradmalinowski.gymtracker.domain.LengthUnit
import com.konradmalinowski.gymtracker.domain.OneRmFormula
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.hourMinute
import com.konradmalinowski.gymtracker.domain.isDeload
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
import com.konradmalinowski.gymtracker.health.HealthSync
import com.konradmalinowski.gymtracker.health.READ_WEIGHT
import com.konradmalinowski.gymtracker.health.WRITE_WORKOUTS
import com.konradmalinowski.gymtracker.notifications.ReminderScheduler
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.RestDialog
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.StepperEntry
import com.konradmalinowski.gymtracker.ui.components.SwitchEntry
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.components.TimeDialog
import com.konradmalinowski.gymtracker.ui.components.WeekdayPicker
import com.konradmalinowski.gymtracker.ui.components.decimalKeyboard
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.goals.ExactAlarmNotice
import com.konradmalinowski.gymtracker.ui.goals.NotificationNotice
import com.konradmalinowski.gymtracker.ui.lock.AppLock
import com.konradmalinowski.gymtracker.ui.lock.hasScreenLock
import com.konradmalinowski.gymtracker.ui.lock.rememberOwnerCheck
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.flow.map

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val records: RecordRepository,
    private val reminders: ReminderScheduler,
    private val messenger: Messenger,
    private val health: HealthSync,
) : ViewModel() {
    val healthStatus get() = health.status()

    /** Turns a switch on only when Health Connect really gave access. */
    fun healthAnswered(key: String, permission: String) = messenger.run {
        val granted = permission in health.granted()
        settings.set(key, granted)
        if (granted) health.sync() else messenger.show(tr("Health Connect did not give access", "Health Connect nie udzielił dostępu"))
    }
    fun set(key: String, value: Boolean) = messenger.run { settings.set(key, value) }
    fun set(key: String, value: Int) = messenger.run { settings.set(key, value) }
    fun set(key: String, value: Double) = messenger.run { settings.set(key, value) }
    fun set(key: String, value: String) = messenger.run { settings.set(key, value) }
    fun setPlates(kg: List<Double>) = messenger.run { settings.setRaw(SettingKeys.PLATES, kg.sortedDescending().joinToString(",", "[", "]")) }

    /** Estimated 1RM records depend on the formula, so they are replayed from the logged sets. */
    fun setFormula(formula: OneRmFormula) = messenger.run {
        settings.set(SettingKeys.ONE_RM_FORMULA, formula.key)
        records.rebuildAll()
        messenger.show(tr("Records recalculated", "Rekordy przeliczone"))
    }

    fun setReminder(enabled: Boolean, days: Int, time: String) = messenger.run {
        settings.setAll(
            mapOf(
                SettingKeys.REMINDER_ENABLED to enabled.toString(),
                SettingKeys.REMINDER_DAYS to reminderDaysJson(days),
                SettingKeys.REMINDER_TIME to "\"$time\"",
            ),
        )
        reminders.scheduleTraining()
    }
}

private const val MON_WED_FRI = 0b0010101
private val KG_PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 2.0, 1.25, 1.0, 0.5)
private val LB_PLATES = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5, 1.25)

@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit, openBackup: () -> Unit, openUpdates: () -> Unit) {
    val settings = LocalSettings.current
    val unit = settings.weightUnit
    val context = LocalContext.current
    val activity = LocalActivity.current
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val inset = Modifier.padding(horizontal = GUTTER, vertical = 4.dp)

    /** Steps in the unit on screen, so pounds stay whole pounds. */
    fun step(key: String, kg: Double, direction: Int, size: Double, range: ClosedFloatingPointRange<Double>) =
        vm.set(key, unit.toKg((Math.round(unit.fromKg(kg) / size) + direction) * size).coerceIn(range))

    Page(tr("Settings", "Ustawienia"), onBack) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding.plusBottom())) {
            Section(tr("Appearance", "Wygląd"))
            val language = remember { LanguageChoice.current(context) }
            Choice(tr("Language", "Język")) {
                Segments(LanguageChoice.entries, language, { it.label }) { if (it != language && LanguageChoice.set(context, it)) activity?.recreate() }
            }
            Hint(tr("Step-by-step exercise instructions are in English only.", "Instrukcje ćwiczeń krok po kroku są tylko po angielsku."))
            Choice(tr("Theme", "Motyw")) { Segments(ThemeMode.entries, settings.theme, { it.label }) { vm.set(SettingKeys.THEME, it.key) } }
            SwitchEntry(tr("Vibrate on touch", "Wibracja przy dotyku"), settings.haptics, tr("A short tick when you complete a set", "Krótki impuls po zaliczeniu serii")) { vm.set(SettingKeys.HAPTICS, it) }

            Section(tr("Units", "Jednostki"))
            Choice(tr("Weight", "Ciężar")) { Segments(WeightUnit.entries, unit, { it.label }) { vm.set(SettingKeys.WEIGHT_UNIT, it.key) } }
            Choice(tr("Body measurements", "Pomiary ciała")) { Segments(LengthUnit.entries, settings.lengthUnit, { it.label }) { vm.set(SettingKeys.LENGTH_UNIT, it.key) } }

            Section(tr("Rest timer", "Licznik przerwy"))
            SwitchEntry(tr("Start after each set", "Start po każdej serii"), settings.timerAutoStart) { vm.set(SettingKeys.TIMER_AUTO_START, it) }
            Entry(tr("Default rest", "Domyślna przerwa"), supporting = tr("Used when an exercise has no time of its own", "Gdy ćwiczenie nie ma własnego czasu"), onClick = { dialog = "rest" }, trailing = { Text(formatClock(settings.defaultRestSeconds), style = Numerals.body) })
            SwitchEntry(tr("Notification", "Powiadomienie"), settings.timerNotification, tr("Countdown on the lock screen and an alert when rest is over", "Odliczanie na ekranie blokady i sygnał na koniec przerwy")) { vm.set(SettingKeys.TIMER_NOTIFICATION, it) }
            SwitchEntry(tr("Sound", "Dźwięk"), settings.timerSound, enabled = settings.timerNotification) { vm.set(SettingKeys.TIMER_SOUND, it) }
            SwitchEntry(tr("Vibration", "Wibracja"), settings.timerVibration) { vm.set(SettingKeys.TIMER_VIBRATION, it) }
            ExactAlarmNotice(tr("Without this, Android may announce the end of rest late when the screen is off", "Bez tego Android może zgłosić koniec przerwy z opóźnieniem, gdy ekran jest wyłączony"))

            Section(tr("Workout", "Trening"))
            SwitchEntry(tr("Keep the screen on", "Nie wygaszaj ekranu"), settings.keepScreenOn, tr("While a workout is open", "Gdy trening jest otwarty")) { vm.set(SettingKeys.KEEP_SCREEN_ON, it) }
            SwitchEntry(tr("Add warm-up sets", "Dodawaj serie rozgrzewkowe"), settings.autoWarmup, tr("Before compound lifts, worked out from the weight you used last time", "Przed ćwiczeniami wielostawowymi, na podstawie ostatniego ciężaru")) { vm.set(SettingKeys.AUTO_WARMUP, it) }
            val deload = isDeload(settings.deloadUntil, LocalDate.now())
            SwitchEntry(
                tr("Deload week", "Tydzień deload"), deload,
                if (deload) tr("Until ${settings.deloadUntil!!.short()}. New workouts start with fewer sets and about 10% less weight.", "Do ${settings.deloadUntil!!.short()}. Nowe treningi mają mniej serii i około 10% mniejszy ciężar.")
                else tr("For seven days, workouts start with fewer sets and about 10% less weight", "Przez siedem dni treningi mają mniej serii i około 10% mniejszy ciężar"),
            ) { vm.set(SettingKeys.DELOAD_UNTIL, if (it) LocalDate.now().plusDays(DELOAD_DAYS - 1).toString() else "") }
            StepperEntry(tr("Ask about a forgotten workout", "Pytaj o zapomniany trening"), "${settings.staleAfterHours} h", tr("After it has been open this long", "Gdy jest otwarty tak długo")) { vm.set(SettingKeys.STALE_HOURS, (settings.staleAfterHours + it).coerceIn(1, 72)) }
            SwitchEntry(tr("Confirm before discarding", "Potwierdzaj odrzucenie"), settings.confirmDiscard) { vm.set(SettingKeys.CONFIRM_DISCARD, it) }
            SwitchEntry(tr("Estimated calories", "Szacowane kalorie"), settings.showCalories, tr("Rough guess from workout length and body weight", "Przybliżenie z czasu treningu i masy ciała")) { vm.set(SettingKeys.SHOW_CALORIES, it) }

            Section(tr("Progression", "Progresja"))
            Hint(tr("Added to the suggested weight once every set reached the top of its rep range.", "Tyle doda podpowiedź, gdy każda seria dojdzie do górnej granicy powtórzeń."))
            StepperEntry(tr("Upper body", "Góra ciała"), unit.format(settings.upperIncrementKg)) { step(SettingKeys.UPPER_INCREMENT, settings.upperIncrementKg, it, .5, .2..50.0) }
            StepperEntry(tr("Lower body", "Dół ciała"), unit.format(settings.lowerIncrementKg)) { step(SettingKeys.LOWER_INCREMENT, settings.lowerIncrementKg, it, .5, .2..50.0) }
            Choice(tr("1RM formula", "Wzór na 1RM")) { Segments(OneRmFormula.entries, settings.oneRmFormula, { it.label }) { if (it != settings.oneRmFormula) vm.setFormula(it) } }

            Section(tr("Plate calculator", "Kalkulator talerzy"))
            val barStep = if (unit == WeightUnit.KG) 1.0 else 5.0
            StepperEntry(tr("Barbell", "Sztanga"), unit.format(settings.barWeightKg)) { step(SettingKeys.BAR_WEIGHT, settings.barWeightKg, it, barStep, 0.0..100.0) }
            StepperEntry(tr("EZ bar", "Sztanga łamana"), unit.format(settings.ezBarWeightKg)) { step(SettingKeys.EZ_BAR_WEIGHT, settings.ezBarWeightKg, it, barStep, 0.0..100.0) }
            Text(tr("Plates your gym has", "Talerze na Twojej siłowni"), inset.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
            val standard = if (unit == WeightUnit.KG) KG_PLATES else LB_PLATES.map(unit::toKg)
            Chips((standard + settings.platesKg).distinctBy { trimNumber(it, 3) }.sortedDescending(), { plate -> settings.platesKg.any { abs(it - plate) < .001 } }, { unit.format(it) }, inset) { plate ->
                val without = settings.platesKg.filter { abs(it - plate) >= .001 }
                vm.setPlates(if (without.size < settings.platesKg.size) without else without + plate)
            }
            TextButton({ dialog = "plate" }, Modifier.padding(horizontal = 4.dp)) { Text(tr("Add another plate", "Dodaj inny talerz")) }

            Section(tr("Training reminder", "Przypomnienie o treningu"))
            SwitchEntry(tr("Remind me to train", "Przypominaj mi o treningu"), settings.reminderEnabled, if (settings.reminderEnabled) "${settings.reminderDays.weekdaysLabel()}, ${settings.reminderTime}" else null) {
                vm.setReminder(it, settings.reminderDays.takeIf { days -> days != 0 } ?: MON_WED_FRI, settings.reminderTime)
            }
            if (settings.reminderEnabled) {
                NotificationNotice()
                WeekdayPicker(settings.reminderDays, inset) { if (it != 0) vm.setReminder(true, it, settings.reminderTime) }
                Entry(tr("Time", "Czas"), onClick = { dialog = "time" }, trailing = { Text(settings.reminderTime, style = Numerals.body) })
            }

            HealthSection(vm)

            Section(tr("Data", "Dane"))
            Entry(tr("Backup and import", "Kopia i import"), supporting = tr("Copies, export and moving to another phone", "Kopie, eksport i przenoszenie na inny telefon"), onClick = openBackup)
            val secured = context.hasScreenLock()
            val switchLock = rememberOwnerCheck {
                AppLock.unlock()
                vm.set(DeviceKeys.APP_LOCK, !settings.appLock)
            }
            SwitchEntry(
                tr("Lock the app", "Blokuj aplikację"), settings.appLock && secured,
                if (secured) tr("Asks for your fingerprint, face or screen lock on opening and after 5 minutes away", "Prosi o odcisk palca, twarz lub blokadę ekranu przy otwarciu i po 5 minutach poza aplikacją")
                else tr("Set a screen lock on the phone first", "Najpierw ustaw blokadę ekranu w telefonie"),
                enabled = secured,
            ) { switchLock() }
            Section(tr("About", "O aplikacji"))
            Entry(tr("Updates", "Aktualizacje"), supporting = tr("Check for a new version and install it", "Sprawdź i zainstaluj nową wersję"), onClick = openUpdates)
            Entry(tr("Exercise sources", "Źródła ćwiczeń"), supporting = tr("Who made the library, and its licences", "Autorzy bazy ćwiczeń i licencje"), onClick = { dialog = "sources" })
            Entry("GymTracker ${BuildConfig.VERSION_NAME}", supporting = tr("Works offline. No account, ads or tracking.", "Działa bez internetu. Bez konta, reklam i śledzenia."))
        }
    }
    when (dialog) {
        "sources" -> SourcesDialog { dialog = null }
        "rest" -> RestDialog(settings.defaultRestSeconds, { dialog = null }, clearLabel = null) { it?.let { seconds -> vm.set(SettingKeys.DEFAULT_REST, seconds) } }
        "time" -> TimeDialog(LocalTime.parse(settings.reminderTime), { dialog = null }) { vm.setReminder(true, settings.reminderDays, it.format(hourMinute)) }
        "plate" -> TextDialog(
            tr("Add a plate", "Dodaj talerz"), tr("Weight in ${unit.label}", "Ciężar w ${unit.label}"), "", { dialog = null }, confirm = tr("Add", "Dodaj"), keyboard = decimalKeyboard,
            validate = { text -> if (parseDecimal(text)?.let { it > 0 && it <= 100 } == true) null else tr("Enter a weight up to 100 ${unit.label}", "Podaj ciężar do 100 ${unit.label}") },
        ) { text -> vm.setPlates((settings.platesKg + unit.toKg(parseDecimal(text)!!)).distinct()) }
    }
}

@Composable
private fun Choice(title: String, control: @Composable () -> Unit) = Column(Modifier.padding(horizontal = GUTTER, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    control()
}

@Composable
private fun HealthSection(vm: SettingsViewModel) {
    val settings = LocalSettings.current
    val context = LocalContext.current
    val status = remember { vm.healthStatus }
    if (status == HealthConnectClient.SDK_UNAVAILABLE) return
    Section("Health Connect")
    if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
        Entry(tr("Install or update Health Connect", "Zainstaluj lub zaktualizuj Health Connect"), supporting = tr("Needed to share workouts and weight with other apps", "Potrzebne, by dzielić treningi i masę ciała z innymi aplikacjami"), onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=com.google.android.apps.healthdata".toUri())) }
        })
        return
    }
    val contract = remember { PermissionController.createRequestPermissionResultContract() }
    val write = rememberLauncherForActivityResult(contract) { vm.healthAnswered(DeviceKeys.HEALTH_WRITE, WRITE_WORKOUTS) }
    val read = rememberLauncherForActivityResult(contract) { vm.healthAnswered(DeviceKeys.HEALTH_WEIGHT, READ_WEIGHT) }
    SwitchEntry(tr("Save workouts there", "Zapisuj tam treningi"), settings.healthWrite, tr("Time and name of every finished workout, earlier ones included", "Czas i nazwa każdego ukończonego treningu, także wcześniejszych")) {
        if (it) write.launch(setOf(WRITE_WORKOUTS)) else vm.set(DeviceKeys.HEALTH_WRITE, false)
    }
    SwitchEntry(tr("Read body weight", "Odczytuj masę ciała"), settings.healthWeight, tr("Weigh-ins from a scale or another app, from the last 30 days on", "Pomiary z wagi lub innej aplikacji, od ostatnich 30 dni")) {
        if (it) read.launch(setOf(READ_WEIGHT)) else vm.set(DeviceKeys.HEALTH_WEIGHT, false)
    }
}

@Composable
private fun SourcesDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(tr("Close", "Zamknij")) } },
        dismissButton = { TextButton({ runCatching { uriHandler.openUri(NOTICES_URL) } }) { Text(tr("Full notices", "Pełne informacje")) } },
        title = { Text(tr("Exercise sources", "Źródła ćwiczeń")) },
        text = {
            Text(
                tr("The library merges these open databases. Entries were combined, corrected and given Polish names.", "Baza łączy poniższe otwarte zbiory. Wpisy zostały scalone, poprawione i dostały polskie nazwy.") +
                    "\n\nFree Exercise DB (Unlicense), " + tr("also the pictures", "także zdjęcia") + "\n$SOURCES\n\n" + tr("The merged library is shared under CC BY-SA 4.0.", "Połączona baza jest udostępniana na licencji CC BY-SA 4.0."),
                Modifier.verticalScroll(rememberScrollState()),
            )
        },
    )
}

private const val NOTICES_URL = "https://github.com/konradxmalinowski/gymtracker/blob/main/THIRD_PARTY_NOTICES.md"
private const val SOURCES = """Exercise data by MoveKit (https://movekit.com), licensed under CC BY 4.0
OpenExerciseDB, in part from wger.de (CC BY-SA 4.0)
Exercises Library by Hasan Emir Yıldırım (MIT)
Exercises DB by Kinetic.place (MIT)
Open ExerciseDB by Glowupp-app (MIT)"""
