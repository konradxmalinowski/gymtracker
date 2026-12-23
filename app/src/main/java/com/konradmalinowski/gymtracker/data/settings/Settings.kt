package com.konradmalinowski.gymtracker.data.settings

import com.konradmalinowski.gymtracker.domain.LengthUnit
import com.konradmalinowski.gymtracker.domain.OneRmFormula
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.tr
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

enum class ThemeMode(val key: String, private val en: String, private val pl: String) {
    SYSTEM("system", "Follow system", "Jak w systemie"),
    LIGHT("light", "Light", "Jasny"),
    DARK("dark", "Dark", "Ciemny");

    val label get() = tr(en, pl)
}

/** Keys and JSON value encoding are the ones old backups use, so settings import without translation. */
object SettingKeys {
    const val THEME = "appearance.theme"
    const val WEIGHT_UNIT = "units.weight"
    const val LENGTH_UNIT = "units.length"
    const val DEFAULT_REST = "timer.defaultRestSeconds"
    const val TIMER_SOUND = "timer.sound"
    const val TIMER_VIBRATION = "timer.vibration"
    const val TIMER_NOTIFICATION = "timer.notification"
    const val TIMER_AUTO_START = "timer.autoStart"
    const val STALE_HOURS = "workout.staleAfterHours"
    const val CONFIRM_DISCARD = "workout.confirmDiscard"
    const val SHOW_CALORIES = "workout.showEstimatedCalories"
    const val ONE_RM_FORMULA = "oneRm.formula"
    const val UPPER_INCREMENT = "progression.upperIncrementKg"
    const val LOWER_INCREMENT = "progression.lowerIncrementKg"
    const val HAPTICS = "haptics.enabled"
    const val BAR_WEIGHT = "plateCalculator.barWeightKg"
    const val EZ_BAR_WEIGHT = "plateCalculator.ezBarWeightKg"
    const val PLATES = "plateCalculator.availablePlatesKg"
    const val KEEP_SCREEN_ON = "workout.keepScreenOn"
    const val AUTO_WARMUP = "workout.autoWarmup"
    const val DELOAD_UNTIL = "training.deloadUntil"
    const val MUSCLE_TARGETS = "training.muscleTargets"
    const val REMINDER_ENABLED = "reminders.enabled"
    const val REMINDER_DAYS = "reminders.days"
    const val REMINDER_TIME = "reminders.time"

    val all = setOf(
        THEME, WEIGHT_UNIT, LENGTH_UNIT, DEFAULT_REST, TIMER_SOUND, TIMER_VIBRATION, TIMER_NOTIFICATION, TIMER_AUTO_START,
        STALE_HOURS, CONFIRM_DISCARD, SHOW_CALORIES, ONE_RM_FORMULA, UPPER_INCREMENT, LOWER_INCREMENT, HAPTICS, BAR_WEIGHT,
        EZ_BAR_WEIGHT, PLATES, REMINDER_ENABLED, REMINDER_DAYS, REMINDER_TIME, KEEP_SCREEN_ON, AUTO_WARMUP, DELOAD_UNTIL, MUSCLE_TARGETS,
    )
}

/** Choices tied to this phone, such as granted permissions. They stay out of backups. */
object DeviceKeys {
    const val BACKUP_FOLDER = "device.backupFolder"
    const val BACKUP_LAST = "device.backupLast"
    const val BACKUP_FAILED = "device.backupFailed"
    const val HEALTH_WRITE = "device.healthWriteWorkouts"
    const val HEALTH_WEIGHT = "device.healthReadWeight"
    const val HEALTH_LAST_WRITE = "device.healthLastWrite"
    const val HEALTH_DELETED = "device.healthDeleted"
    const val APP_LOCK = "device.appLock"
    const val UPDATE_AUTO = "device.updateAuto"
    const val UPDATE_CHECKED = "device.updateChecked"
    const val UPDATE_FOUND = "device.updateFound"
}

val REST_RANGE = 5..1800

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val lengthUnit: LengthUnit = LengthUnit.CM,
    val defaultRestSeconds: Int = 90,
    val timerSound: Boolean = true,
    val timerVibration: Boolean = true,
    val timerNotification: Boolean = true,
    val timerAutoStart: Boolean = true,
    val staleAfterHours: Int = 6,
    val confirmDiscard: Boolean = true,
    val showCalories: Boolean = false,
    val oneRmFormula: OneRmFormula = OneRmFormula.EPLEY,
    val upperIncrementKg: Double = 2.5,
    val lowerIncrementKg: Double = 5.0,
    val haptics: Boolean = true,
    val barWeightKg: Double = 20.0,
    val ezBarWeightKg: Double = 10.0,
    val platesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val reminderEnabled: Boolean = false,
    /** Bit 0 = Monday. Stored as 0 = Sunday for compatibility with old backups. */
    val reminderDays: Int = 0,
    val reminderTime: String = "18:00",
    val keepScreenOn: Boolean = true,
    val autoWarmup: Boolean = false,
    /** Last day of the deload week. */
    val deloadUntil: LocalDate? = null,
    /** Weekly sets by muscle slug, for the muscles whose target was changed. */
    val muscleTargets: Map<String, Int> = emptyMap(),
    val backupFolder: String? = null,
    val backupLast: LocalDate? = null,
    val backupFailed: Boolean = false,
    val healthWrite: Boolean = false,
    val healthWeight: Boolean = false,
    val appLock: Boolean = false,
    val updateAuto: Boolean = true,
    val updateChecked: LocalDate? = null,
)

fun settingsFrom(raw: Map<String, String>): Settings {
    val defaults = Settings()
    fun element(key: String): JsonElement? = raw[key]?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }
    fun primitive(key: String) = element(key) as? JsonPrimitive
    fun bool(key: String, default: Boolean) = primitive(key)?.booleanOrNull ?: default
    fun text(key: String) = primitive(key)?.contentOrNull
    fun number(key: String, default: Double, range: ClosedFloatingPointRange<Double>) =
        primitive(key)?.doubleOrNull?.takeIf { it in range } ?: default
    fun numbers(key: String) = (element(key) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }

    return Settings(
        theme = ThemeMode.entries.firstOrNull { it.key == text(SettingKeys.THEME) } ?: defaults.theme,
        weightUnit = WeightUnit.of(text(SettingKeys.WEIGHT_UNIT).orEmpty()),
        lengthUnit = LengthUnit.of(text(SettingKeys.LENGTH_UNIT).orEmpty()),
        defaultRestSeconds = number(SettingKeys.DEFAULT_REST, 90.0, 5.0..1800.0).toInt(),
        timerSound = bool(SettingKeys.TIMER_SOUND, true),
        timerVibration = bool(SettingKeys.TIMER_VIBRATION, true),
        timerNotification = bool(SettingKeys.TIMER_NOTIFICATION, true),
        timerAutoStart = bool(SettingKeys.TIMER_AUTO_START, true),
        staleAfterHours = number(SettingKeys.STALE_HOURS, 6.0, 1.0..72.0).toInt(),
        confirmDiscard = bool(SettingKeys.CONFIRM_DISCARD, true),
        showCalories = bool(SettingKeys.SHOW_CALORIES, false),
        oneRmFormula = OneRmFormula.of(text(SettingKeys.ONE_RM_FORMULA).orEmpty()),
        upperIncrementKg = number(SettingKeys.UPPER_INCREMENT, 2.5, 0.1..50.0),
        lowerIncrementKg = number(SettingKeys.LOWER_INCREMENT, 5.0, 0.1..50.0),
        haptics = bool(SettingKeys.HAPTICS, true),
        barWeightKg = number(SettingKeys.BAR_WEIGHT, 20.0, 0.0..100.0),
        ezBarWeightKg = number(SettingKeys.EZ_BAR_WEIGHT, 10.0, 0.0..100.0),
        platesKg = numbers(SettingKeys.PLATES)?.filter { it > 0 } ?: defaults.platesKg,
        reminderEnabled = bool(SettingKeys.REMINDER_ENABLED, false),
        reminderDays = numbers(SettingKeys.REMINDER_DAYS).orEmpty().map { it.toInt() }.filter { it in 0..6 }
            .fold(0) { mask, sundayBased -> mask or (1 shl ((sundayBased + 6) % 7)) },
        reminderTime = text(SettingKeys.REMINDER_TIME)?.takeIf { Regex("([01]\\d|2[0-3]):[0-5]\\d").matches(it) }
            ?: defaults.reminderTime,
        keepScreenOn = bool(SettingKeys.KEEP_SCREEN_ON, true),
        autoWarmup = bool(SettingKeys.AUTO_WARMUP, false),
        deloadUntil = text(SettingKeys.DELOAD_UNTIL)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        muscleTargets = (element(SettingKeys.MUSCLE_TARGETS) as? JsonObject).orEmpty()
            .mapNotNull { (slug, value) -> (value as? JsonPrimitive)?.doubleOrNull?.toInt()?.takeIf { it in 0..60 }?.let { slug to it } }.toMap(),
        backupFolder = text(DeviceKeys.BACKUP_FOLDER)?.ifEmpty { null },
        backupLast = text(DeviceKeys.BACKUP_LAST)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        backupFailed = bool(DeviceKeys.BACKUP_FAILED, false),
        healthWrite = bool(DeviceKeys.HEALTH_WRITE, false),
        healthWeight = bool(DeviceKeys.HEALTH_WEIGHT, false),
        appLock = bool(DeviceKeys.APP_LOCK, false),
        updateAuto = bool(DeviceKeys.UPDATE_AUTO, true),
        updateChecked = text(DeviceKeys.UPDATE_CHECKED)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
    )
}

/** Monday-based bitmask back to the stored 0 = Sunday list. */
fun reminderDaysJson(mask: Int): String =
    (0..6).filter { mask and (1 shl it) != 0 }.map { (it + 1) % 7 }.sorted().joinToString(",", "[", "]")
