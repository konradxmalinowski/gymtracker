package com.konradmalinowski.gymtracker.domain

enum class Metric(val key: String, val label: String, val group: String, val max: Double) {
    BODY_WEIGHT("body_weight", "Body weight", "General", 500.0),
    BODY_FAT("body_fat_pct", "Body fat", "General", 80.0),
    SLEEP("sleep_hours", "Sleep", "General", 24.0),
    HEIGHT("height", "Height", "General", 260.0),
    NECK("neck", "Neck", "Upper body", 300.0),
    SHOULDERS("shoulders", "Shoulders", "Upper body", 300.0),
    CHEST("chest", "Chest", "Upper body", 300.0),
    WAIST("waist", "Waist", "Upper body", 300.0),
    HIPS("hips", "Hips", "Upper body", 300.0),
    ARM_LEFT("arm_left", "Left arm", "Arms", 300.0),
    ARM_RIGHT("arm_right", "Right arm", "Arms", 300.0),
    FOREARM_LEFT("forearm_left", "Left forearm", "Arms", 300.0),
    FOREARM_RIGHT("forearm_right", "Right forearm", "Arms", 300.0),
    THIGH_LEFT("thigh_left", "Left thigh", "Legs", 300.0),
    THIGH_RIGHT("thigh_right", "Right thigh", "Legs", 300.0),
    CALF_LEFT("calf_left", "Left calf", "Legs", 300.0),
    CALF_RIGHT("calf_right", "Right calf", "Legs", 300.0);

    fun unit(weight: WeightUnit, length: LengthUnit) = when (this) {
        BODY_WEIGHT -> weight.label
        BODY_FAT -> "%"
        SLEEP -> "h"
        else -> length.label
    }

    fun toDisplay(stored: Double, weight: WeightUnit, length: LengthUnit) = when (this) {
        BODY_WEIGHT -> weight.fromKg(stored)
        BODY_FAT, SLEEP -> stored
        else -> length.fromCm(stored)
    }

    fun toStored(shown: Double, weight: WeightUnit, length: LengthUnit) = when (this) {
        BODY_WEIGHT -> weight.toKg(shown)
        BODY_FAT, SLEEP -> shown
        else -> length.toCm(shown)
    }

    fun format(stored: Double, weight: WeightUnit, length: LengthUnit) =
        "${trimNumber(toDisplay(stored, weight, length), 1)} ${unit(weight, length)}"

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

val POSES = linkedMapOf("front" to "Front", "side" to "Side", "back" to "Back", "other" to "Other")
