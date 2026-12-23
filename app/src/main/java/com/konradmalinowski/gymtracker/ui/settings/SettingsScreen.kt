package com.konradmalinowski.gymtracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.settings.SettingKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.data.settings.ThemeMode
import com.konradmalinowski.gymtracker.data.settings.reminderDaysJson
import com.konradmalinowski.gymtracker.domain.LengthUnit
import com.konradmalinowski.gymtracker.domain.OneRmFormula
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.hourMinute
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.domain.weekdaysLabel
import com.konradmalinowski.gymtracker.notifications.ReminderScheduler
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.goals.ExactAlarmNotice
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
import com.konradmalinowski.gymtracker.ui.goals.NotificationNotice
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import dagger.hilt.android.lifecycle.HiltViewModel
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
) : ViewModel() {
    fun set(key: String, value: Boolean) = messenger.run { settings.set(key, value) }
    fun set(key: String, value: Int) = messenger.run { settings.set(key, value) }
    fun set(key: String, value: Double) = messenger.run { settings.set(key, value) }
    fun set(key: String, value: String) = messenger.run { settings.set(key, value) }
    fun setPlates(kg: List<Double>) = messenger.run { settings.setRaw(SettingKeys.PLATES, kg.sortedDescending().joinToString(",", "[", "]")) }

    /** Estimated 1RM records depend on the formula, so they are replayed from the logged sets. */
    fun setFormula(formula: OneRmFormula) = messenger.run {
        settings.set(SettingKeys.ONE_RM_FORMULA, formula.key)
        records.rebuildAll()
        messenger.show("Records recalculated")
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
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit, openBackup: () -> Unit) {
    val settings = LocalSettings.current
    val unit = settings.weightUnit
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val inset = Modifier.padding(horizontal = GUTTER, vertical = 4.dp)

    /** Steps in the unit on screen, so pounds stay whole pounds. */
    fun step(key: String, kg: Double, direction: Int, size: Double, range: ClosedFloatingPointRange<Double>) =
        vm.set(key, unit.toKg((Math.round(unit.fromKg(kg) / size) + direction) * size).coerceIn(range))

    Page("Settings", onBack) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding.plusBottom())) {
            Section("Appearance")
            Segments(ThemeMode.entries, settings.theme, { it.label }, inset) { vm.set(SettingKeys.THEME, it.key) }
            SwitchEntry("Vibrate on touch", settings.haptics, "A short tick when you complete a set") { vm.set(SettingKeys.HAPTICS, it) }

            Section("Units")
            Choice("Weight") { Segments(WeightUnit.entries, unit, { it.label }) { vm.set(SettingKeys.WEIGHT_UNIT, it.key) } }
            Choice("Body measurements") { Segments(LengthUnit.entries, settings.lengthUnit, { it.label }) { vm.set(SettingKeys.LENGTH_UNIT, it.key) } }

            Section("Rest timer")
            SwitchEntry("Start after each set", settings.timerAutoStart) { vm.set(SettingKeys.TIMER_AUTO_START, it) }
            Entry("Default rest", supporting = "Used when an exercise has no time of its own", onClick = { dialog = "rest" }, trailing = { Text(formatClock(settings.defaultRestSeconds), style = Numerals.body) })
            SwitchEntry("Notification", settings.timerNotification, "Countdown on the lock screen and an alert when rest is over") { vm.set(SettingKeys.TIMER_NOTIFICATION, it) }
            SwitchEntry("Sound", settings.timerSound, enabled = settings.timerNotification) { vm.set(SettingKeys.TIMER_SOUND, it) }
            SwitchEntry("Vibration", settings.timerVibration) { vm.set(SettingKeys.TIMER_VIBRATION, it) }
            ExactAlarmNotice("Without this, Android may announce the end of rest late when the screen is off")

            Section("Workout")
            StepperEntry("Ask about a forgotten workout", "${settings.staleAfterHours} h", "After it has been open this long") { vm.set(SettingKeys.STALE_HOURS, (settings.staleAfterHours + it).coerceIn(1, 72)) }
            SwitchEntry("Confirm before discarding", settings.confirmDiscard) { vm.set(SettingKeys.CONFIRM_DISCARD, it) }
            SwitchEntry("Estimated calories", settings.showCalories, "Rough guess from workout length and body weight") { vm.set(SettingKeys.SHOW_CALORIES, it) }

            Section("Progression")
            Hint("Added to the suggested weight once every set reached the top of its rep range.")
            StepperEntry("Upper body", unit.format(settings.upperIncrementKg)) { step(SettingKeys.UPPER_INCREMENT, settings.upperIncrementKg, it, .5, .2..50.0) }
            StepperEntry("Lower body", unit.format(settings.lowerIncrementKg)) { step(SettingKeys.LOWER_INCREMENT, settings.lowerIncrementKg, it, .5, .2..50.0) }
            Choice("1RM formula") { Segments(OneRmFormula.entries, settings.oneRmFormula, { it.label }) { if (it != settings.oneRmFormula) vm.setFormula(it) } }

            Section("Plate calculator")
            val barStep = if (unit == WeightUnit.KG) 1.0 else 5.0
            StepperEntry("Barbell", unit.format(settings.barWeightKg)) { step(SettingKeys.BAR_WEIGHT, settings.barWeightKg, it, barStep, 0.0..100.0) }
            StepperEntry("EZ bar", unit.format(settings.ezBarWeightKg)) { step(SettingKeys.EZ_BAR_WEIGHT, settings.ezBarWeightKg, it, barStep, 0.0..100.0) }
            Text("Plates your gym has", inset.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
            val standard = if (unit == WeightUnit.KG) KG_PLATES else LB_PLATES.map(unit::toKg)
            Chips((standard + settings.platesKg).distinctBy { trimNumber(it, 3) }.sortedDescending(), { plate -> settings.platesKg.any { abs(it - plate) < .001 } }, { unit.format(it) }, inset) { plate ->
                val without = settings.platesKg.filter { abs(it - plate) >= .001 }
                vm.setPlates(if (without.size < settings.platesKg.size) without else without + plate)
            }
            TextButton({ dialog = "plate" }, Modifier.padding(horizontal = 4.dp)) { Text("Add another plate") }

            Section("Training reminder")
            SwitchEntry("Remind me to train", settings.reminderEnabled, if (settings.reminderEnabled) "${settings.reminderDays.weekdaysLabel()}, ${settings.reminderTime}" else null) {
                vm.setReminder(it, settings.reminderDays.takeIf { days -> days != 0 } ?: MON_WED_FRI, settings.reminderTime)
            }
            if (settings.reminderEnabled) {
                NotificationNotice()
                WeekdayPicker(settings.reminderDays, inset) { if (it != 0) vm.setReminder(true, it, settings.reminderTime) }
                Entry("Time", onClick = { dialog = "time" }, trailing = { Text(settings.reminderTime, style = Numerals.body) })
            }

            Section("Data")
            Entry("Backup and import", supporting = "Export to JSON or CSV, move to another phone", onClick = openBackup)
            Section("About")
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            Entry("GymTracker $version", supporting = "Works offline. No account, ads or tracking.")
        }
    }
    when (dialog) {
        "rest" -> RestDialog(settings.defaultRestSeconds, { dialog = null }, clearLabel = null) { it?.let { seconds -> vm.set(SettingKeys.DEFAULT_REST, seconds) } }
        "time" -> TimeDialog(LocalTime.parse(settings.reminderTime), { dialog = null }) { vm.setReminder(true, settings.reminderDays, it.format(hourMinute)) }
        "plate" -> TextDialog(
            "Add a plate", "Weight in ${unit.label}", "", { dialog = null }, confirm = "Add", keyboard = decimalKeyboard,
            validate = { text -> if (parseDecimal(text)?.let { it > 0 && it <= 100 } == true) null else "Enter a weight up to 100 ${unit.label}" },
        ) { text -> vm.setPlates((settings.platesKg + unit.toKg(parseDecimal(text)!!)).distinct()) }
    }
}

@Composable
private fun Choice(title: String, control: @Composable () -> Unit) = Column(Modifier.padding(horizontal = GUTTER, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    control()
}
