package com.konradmalinowski.gymtracker.ui.components

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.domain.WEEKDAY_SHORT
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** Previous, label, next. Tapping the label opens a date picker when [onPick] is given. */
@Composable
fun DateBar(label: String, onPrevious: () -> Unit, onNext: () -> Unit, canGoForward: Boolean, onPick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onPrevious) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, tr("Earlier", "Wcześniej")) }
    Box(
        Modifier.weight(1f).heightIn(min = 48.dp).then(if (onPick != null) Modifier.clickable(onClickLabel = tr("Pick a date", "Wybierz datę"), onClick = onPick) else Modifier),
        Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
    IconButton(onNext, enabled = canGoForward) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, tr("Later", "Później")) }
}

/** Month starting on Monday. [mark] gives the background of a day, or null for none. */
@Composable
fun MonthGrid(month: LocalDate, today: LocalDate, selected: LocalDate?, describe: (LocalDate) -> String, mark: @Composable (LocalDate) -> Color?, onDay: (LocalDate) -> Unit) = Column(
    Modifier.padding(horizontal = GUTTER),
) {
    Row {
        WEEKDAY_SHORT.forEach {
            Text(it, Modifier.weight(1f).padding(vertical = 4.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
    val first = month.monday()
    for (week in 0L..5L) {
        val monday = first.plusWeeks(week)
        if (monday.isAfter(month.plusMonths(1).minusDays(1))) break
        Row {
            for (offset in 0L..6L) {
                val day = monday.plusDays(offset)
                Box(Modifier.weight(1f).height(48.dp), Alignment.Center) {
                    if (day.month == month.month) {
                        val color = mark(day)
                        val edge = when (day) {
                            selected -> MaterialTheme.colorScheme.onSurface
                            today -> MaterialTheme.colorScheme.primary
                            else -> Color.Transparent
                        }
                        Box(
                            Modifier.fillMaxSize().padding(2.dp).background(color ?: Color.Transparent, MaterialTheme.shapes.extraSmall)
                                .border(1.5.dp, edge, MaterialTheme.shapes.extraSmall)
                                .clickable(day <= today) { onDay(day) }.semantics { contentDescription = describe(day) },
                            Alignment.Center,
                        ) {
                            Text("${day.dayOfMonth}", Modifier.clearAndSetSemantics {}, style = Numerals.small, color = if (day > today) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SaveAction(onClick: () -> Unit) = Button(onClick, Modifier.padding(end = 8.dp), shape = MaterialTheme.shapes.small) { Text(tr("Save", "Zapisz")) }

fun Context.openNotificationSettings() = startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
