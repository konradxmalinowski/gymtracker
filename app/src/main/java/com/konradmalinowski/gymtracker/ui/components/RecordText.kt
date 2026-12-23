package com.konradmalinowski.gymtracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.konradmalinowski.gymtracker.data.db.RecordEntity
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.formatDistance
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym

val RecordEntity.type get() = RecordType.of(recordType)

fun RecordEntity.title(): String = if (type == RecordType.WEIGHT_AT_REPS) "Best weight for $repBucket ${if (repBucket == 1) "rep" else "reps"}" else type.label

fun formatRecord(type: RecordType, value: Double, unit: WeightUnit): String = when (type) {
    RecordType.MAX_WEIGHT, RecordType.WEIGHT_AT_REPS, RecordType.ESTIMATED_1RM -> unit.format(value)
    RecordType.MAX_REPS -> if (value.toInt() == 1) "1 rep" else "${value.toInt()} reps"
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
                Text("was ${formatRecord(record.type, it, unit)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    })
}

fun count(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"
