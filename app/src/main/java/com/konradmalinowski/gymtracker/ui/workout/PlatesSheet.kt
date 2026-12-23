package com.konradmalinowski.gymtracker.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.loadPlates
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.decimalKeyboard
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals

@Composable
fun PlatesSheet(request: PlatesRequest, unit: WeightUnit, onDismiss: () -> Unit) {
    val settings = LocalSettings.current
    var target by rememberSaveable { mutableStateOf(request.weightKg?.let(unit::number).orEmpty()) }
    var ez by rememberSaveable { mutableStateOf(request.ezBar) }
    val bar = if (ez) settings.ezBarWeightKg else settings.barWeightKg
    val targetKg = parseDecimal(target)?.let(unit::toKg)
    val load = targetKg?.let { loadPlates(it, bar, settings.platesKg) }

    Sheet(tr("Plates", "Talerze"), onDismiss) {
        Segments(listOf(false, true), ez, { if (it) tr("EZ bar, ${unit.format(settings.ezBarWeightKg)}", "Sztanga łamana, ${unit.format(settings.ezBarWeightKg)}") else tr("Barbell, ${unit.format(settings.barWeightKg)}", "Sztanga, ${unit.format(settings.barWeightKg)}") }, Modifier.padding(horizontal = GUTTER)) { ez = it }
        Field(target, { target = it }, tr("Total weight", "Łączny ciężar"), Modifier.padding(horizontal = GUTTER, vertical = 12.dp), suffix = unit.label, keyboard = decimalKeyboard)
        when {
            targetKg == null -> Hint(tr("Enter the weight you want on the bar.", "Podaj ciężar, który chcesz mieć na sztandze."))
            load == null -> Hint(tr("The bar alone weighs ${unit.format(bar)}, which is more than that.", "Sama sztanga waży ${unit.format(bar)}, czyli więcej."))
            load.perSide.isEmpty() -> Hint(tr("Just the bar.", "Sama sztanga."))
            else -> {
                val heaviest = load.perSide.maxOf { it.first }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 8.dp).height(96.dp).clearAndSetSemantics {},
                    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(40.dp).height(8.dp).background(MaterialTheme.colorScheme.outline))
                    load.perSide.forEach { (plate, count) ->
                        repeat(count) {
                            Box(
                                Modifier.width(if (plate >= 10) 16.dp else 10.dp).height((36 + 60 * (plate / heaviest)).dp)
                                    .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall),
                            )
                        }
                    }
                    Box(Modifier.width(24.dp).height(8.dp).background(MaterialTheme.colorScheme.outline))
                }
                Hint(tr("On each side", "Na każdą stronę"))
                load.perSide.forEach { (plate, count) -> Entry(unit.format(plate), trailing = { Text("× $count", style = Numerals.medium) }) }
            }
        }
        if (load != null && load.deltaKg > 0.01) {
            Hint(tr("Your plates make ${unit.format(load.achievedKg)}. That is ${unit.format(load.deltaKg)} short.", "Z Twoich talerzy wychodzi ${unit.format(load.achievedKg)}. Brakuje ${unit.format(load.deltaKg)}."))
        }
    }
}
