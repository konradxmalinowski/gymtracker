package com.konradmalinowski.gymtracker.domain

enum class MetricGroup(private val en: String, private val pl: String) {
    GENERAL("General", "Ogólne"),
    UPPER_BODY("Upper body", "Tułów"),
    ARMS("Arms", "Ręce"),
    LEGS("Legs", "Nogi");

    val label get() = tr(en, pl)
}

enum class Metric(val key: String, private val en: String, private val pl: String, val group: MetricGroup, val max: Double) {
    BODY_WEIGHT("body_weight", "Body weight", "Masa ciała", MetricGroup.GENERAL, 500.0),
    BODY_FAT("body_fat_pct", "Body fat", "Tkanka tłuszczowa", MetricGroup.GENERAL, 80.0),
    SLEEP("sleep_hours", "Sleep", "Sen", MetricGroup.GENERAL, 24.0),
    HEIGHT("height", "Height", "Wzrost", MetricGroup.GENERAL, 260.0),
    NECK("neck", "Neck", "Szyja", MetricGroup.UPPER_BODY, 300.0),
    SHOULDERS("shoulders", "Shoulders", "Barki", MetricGroup.UPPER_BODY, 300.0),
    CHEST("chest", "Chest", "Klatka piersiowa", MetricGroup.UPPER_BODY, 300.0),
    WAIST("waist", "Waist", "Talia", MetricGroup.UPPER_BODY, 300.0),
    HIPS("hips", "Hips", "Biodra", MetricGroup.UPPER_BODY, 300.0),
    ARM_LEFT("arm_left", "Left arm", "Lewe ramię", MetricGroup.ARMS, 300.0),
    ARM_RIGHT("arm_right", "Right arm", "Prawe ramię", MetricGroup.ARMS, 300.0),
    FOREARM_LEFT("forearm_left", "Left forearm", "Lewe przedramię", MetricGroup.ARMS, 300.0),
    FOREARM_RIGHT("forearm_right", "Right forearm", "Prawe przedramię", MetricGroup.ARMS, 300.0),
    THIGH_LEFT("thigh_left", "Left thigh", "Lewe udo", MetricGroup.LEGS, 300.0),
    THIGH_RIGHT("thigh_right", "Right thigh", "Prawe udo", MetricGroup.LEGS, 300.0),
    CALF_LEFT("calf_left", "Left calf", "Lewa łydka", MetricGroup.LEGS, 300.0),
    CALF_RIGHT("calf_right", "Right calf", "Prawa łydka", MetricGroup.LEGS, 300.0);

    val label get() = tr(en, pl)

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

val POSES
    get() = linkedMapOf(
        "front" to tr("Front", "Przód"), "side" to tr("Side", "Bok"), "back" to tr("Back", "Tył"), "other" to tr("Other", "Inne"),
    )
