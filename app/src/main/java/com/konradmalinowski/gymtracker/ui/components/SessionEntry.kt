package com.konradmalinowski.gymtracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.konradmalinowski.gymtracker.data.db.SessionRow
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.formatDuration
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import java.io.File
import java.time.LocalDate

@Composable
fun SessionEntry(row: SessionRow, today: LocalDate, onClick: () -> Unit) {
    val unit = LocalSettings.current.weightUnit
    val session = row.session
    val facts = listOfNotNull(
        LocalDate.parse(session.localDate).relative(today),
        session.durationSeconds?.takeIf { it > 0 }?.let(::formatDuration),
        row.recordCount.takeIf { it > 0 }?.let { count(it, Noun.RECORD) },
    ).joinToString(", ")
    Entry(
        session.title, supporting = listOfNotNull(facts, row.exerciseNames).joinToString("\n"), onClick = onClick,
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(unit.volume(session.totalVolumeKg ?: 0.0), style = Numerals.body)
                Text(count(session.totalSets ?: 0, Noun.SET), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
fun Avatar(file: File?, size: Dp, description: String?) {
    if (file != null && file.exists()) AsyncImage(file, description, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    else Icon(Icons.Outlined.AccountCircle, description, Modifier.size(size))
}
