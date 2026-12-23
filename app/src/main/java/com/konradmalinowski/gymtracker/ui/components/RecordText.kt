package com.konradmalinowski.gymtracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.konradmalinowski.gymtracker.data.db.RecordEntity
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.formatDistance
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym

val RecordEntity.type get() = RecordType.of(recordType)

fun RecordEntity.title(): String = if (type == RecordType.WEIGHT_AT_REPS) tr("Best weight for $repBucket ${if (repBucket == 1) "rep" else "reps"}", "Najlepszy ciężar na $repBucket powt.") else type.label

fun formatRecord(type: RecordType, value: Double, unit: WeightUnit): String = when (type) {
    RecordType.MAX_WEIGHT, RecordType.WEIGHT_AT_REPS, RecordType.ESTIMATED_1RM -> unit.format(value)
    RecordType.MAX_REPS -> if (value.toInt() == 1) tr("1 rep", "1 powt.") else tr("${value.toInt()} reps", "${value.toInt()} powt.")
    RecordType.MAX_SET_VOLUME, RecordType.MAX_SESSION_VOLUME -> unit.volume(value)
    RecordType.MAX_DURATION -> formatClock(value.toInt())
    RecordType.MAX_DISTANCE -> formatDistance(value)
}

@Composable
fun RecordEntry(title: String, supporting: String?, record: RecordEntity, onClick: (() -> Unit)? = null) {
    val unit = LocalSettings.current.weightUnit
    Entry(title, supporting = supporting, onClick = onClick, trailing = {
        Column(horizontalAlignment = Alignment.End) {
            Text(formatRecord(record.type, record.value, unit), style = Numerals.medium, color = MaterialTheme.gym.record)
            record.previousValue?.let {
                Text(tr("was ${formatRecord(record.type, it, unit)}", "było ${formatRecord(record.type, it, unit)}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    })
}
