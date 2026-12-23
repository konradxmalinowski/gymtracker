package com.konradmalinowski.gymtracker.ui.exercises

import com.konradmalinowski.gymtracker.ui.components.count

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.konradmalinowski.gymtracker.data.repo.assetUri
import com.konradmalinowski.gymtracker.data.repo.decodeList
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.equipmentLabel
import com.konradmalinowski.gymtracker.domain.estimateOneRm
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.formatDistance
import com.konradmalinowski.gymtracker.domain.muscleLabel
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.sentenceCase
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.ui.components.ChartPoint
import com.konradmalinowski.gymtracker.ui.components.Confirm
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.LineChart
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.RecordEntry
import com.konradmalinowski.gymtracker.ui.components.RestDialog
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.components.title
import com.konradmalinowski.gymtracker.ui.components.type
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym
import com.konradmalinowski.gymtracker.ui.workout.name
import com.konradmalinowski.gymtracker.ui.workout.tracking
import com.konradmalinowski.gymtracker.ui.workout.values
import kotlinx.coroutines.flow.first

private enum class Trend(val label: String) { TOP("Heaviest set"), ONE_RM("Estimated 1RM"), VOLUME("Volume"), REPS("Most reps"), TIME("Longest time"), DISTANCE("Longest distance") }

@Composable
fun ExerciseScreen(vm: ExerciseViewModel, onBack: () -> Unit, onEdit: (String) -> Unit, openSession: (String) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val result = state ?: return Page("Exercise", onBack) { Loading() }
    val ui = result.exercise ?: return Page("Exercise", onBack) { Empty("Exercise not found", "It may have been deleted.") }
    val exercise = ui.exercise
    val unit = LocalSettings.current.weightUnit
    val uriHandler = LocalUriHandler.current
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val favorite = ui.personal?.isFavorite == true
    var allHistory by rememberSaveable { mutableStateOf(false) }

    Page(ui.name, onBack, actions = {
        IconToggleButton(favorite, { vm.setFavorite(it) }) {
            Icon(if (favorite) Icons.Filled.Star else Icons.Outlined.StarOutline, if (favorite) "Remove from favourites" else "Add to favourites", tint = if (favorite) MaterialTheme.gym.record else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OverflowMenu(
            buildList {
                add(MenuAction("Your name and note") { dialog = "personal" })
                add(MenuAction("Rest time") { dialog = "rest" })
                add(MenuAction("Add video link") { dialog = "video" })
                if (exercise.source == "custom") {
                    add(MenuAction("Edit exercise") { onEdit(exercise.id) })
                    add(MenuAction("Delete exercise", destructive = true) { dialog = "delete" })
                }
            },
        )
    }) { padding ->
        LazyColumn(contentPadding = padding.plusBottom()) {
            item(key = "images") { ExerciseImages(exercise.images, ui.name) }
            item(key = "facts") {
                Column(Modifier.padding(horizontal = GUTTER, vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
                    fun names(role: String) = ui.muscles.filter { it.role == role }.joinToString(", ") { muscleLabel(it.muscleSlug) }
                    if (ui.name != exercise.nameEn) Fact("Library name", exercise.nameEn)
                    Fact("Works", names("primary"))
                    Fact("Also works", names("secondary"))
                    Fact("Equipment", equipmentLabel(exercise.equipmentSlug).orEmpty())
                    Fact("Type", listOfNotNull(exercise.mechanic, exercise.category, exercise.level).joinToString(", ").sentenceCase())
                    ui.personal?.defaultRestSeconds?.let { Fact("Your rest", formatClock(it)) }
                    ui.personal?.note?.let { Fact("Your note", it) }
                }
            }
            if (ui.history.isNotEmpty()) {
                item(key = "trend") { TrendChart(ui) }
                val best = ui.records.firstOrNull { it.type == RecordType.ESTIMATED_1RM }
                if (best != null) item(key = "max") { RepMaxTable(best.value) }
            }
            if (ui.records.isNotEmpty()) {
                item(key = "records-title") { Section("Records") }
                items(ui.records.sortedWith(compareBy({ it.type.ordinal }, { it.repBucket ?: 0 })), key = { "record-${it.id}" }) { record ->
                    RecordEntry(record.title(), record.achievedAt.toLocalDate().relative(), record, record.sessionId?.let { id -> { openSession(id) } })
                }
            }
            if (ui.history.isNotEmpty()) {
                item(key = "history-title") { Section("History") }
                items(if (allHistory) ui.history else ui.history.take(5), key = { "history-${it.second.first().sessionId}" }) { (date, sets) ->
                    Entry(
                        date.relative(), supporting = sets.joinToString(",  ") { describeSet(it.values, ui.tracking, unit) },
                        onClick = { openSession(sets.first().sessionId) },
                    )
                    Rule(GUTTER)
                }
                if (!allHistory && ui.history.size > 5) item(key = "more") { TextButton({ allHistory = true }, Modifier.padding(horizontal = 4.dp)) { Text("Show all ${ui.history.size} workouts") } }
            }
            if (ui.videos.isNotEmpty()) {
                item(key = "videos-title") { Section("Videos") }
                items(ui.videos, key = { it.id }) { video ->
                    Entry(
                        video.title, supporting = Uri.parse(video.url).host, onClick = { runCatching { uriHandler.openUri(video.url) } }, onClickLabel = "Open link",
                        leading = { Icon(Icons.Outlined.PlayCircleOutline, null) },
                        trailing = { IconButton({ vm.deleteVideo(video.id) }) { Icon(Icons.Outlined.Delete, "Remove ${video.title}") } },
                    )
                }
            }
            val steps = decodeList(exercise.instructions)
            if (steps.isNotEmpty()) {
                item(key = "steps-title") { Section("How to do it") }
                itemsIndexed(steps, key = { i, _ -> "step-$i" }) { i, step ->
                    Row(Modifier.padding(horizontal = GUTTER, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
                        Text("${i + 1}", Modifier.width(24.dp), style = Numerals.medium, color = MaterialTheme.colorScheme.primary)
                        Text(step, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
    when (dialog) {
        "personal" -> PersonalDialog(ui, { dialog = null }) { name, note -> vm.setPersonal(name, note, ui.personal?.defaultRestSeconds) }
        "rest" -> RestDialog(ui.personal?.defaultRestSeconds, { dialog = null }) { vm.setPersonal(ui.personal?.displayNameOverride.orEmpty(), ui.personal?.note.orEmpty(), it) }
        "video" -> VideoDialog({ dialog = null }) { title, url -> vm.addVideo(title, url) }
        "delete" -> Confirm("Delete this exercise?", "Workouts you already logged with it stay in your history.", "Delete", { dialog = null }) { vm.delete(onBack) }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    if (value.isEmpty()) return
    Row(Modifier.semantics(mergeDescendants = true) {}) {
        Text(label, Modifier.width(112.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Start and end position side by side; most of the library has exactly two pictures. */
@Composable
private fun ExerciseImages(images: String, name: String) {
    val files = decodeList(images).take(2)
    if (files.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = GUTTER), Arrangement.spacedBy(4.dp)) {
        files.forEachIndexed { i, file ->
            AsyncImage(
                assetUri(file), if (files.size == 1) name else if (i == 0) "$name, start position" else "$name, end position",
                Modifier.weight(1f).aspectRatio(if (files.size == 1) 16 / 9f else 1f).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun TrendChart(ui: ExerciseUi) {
    val settings = LocalSettings.current
    val unit = settings.weightUnit
    val options = when {
        ui.tracking == TrackingType.WEIGHT_REPS -> listOf(Trend.TOP, Trend.ONE_RM, Trend.VOLUME)
        ui.tracking.hasReps -> listOf(Trend.REPS)
        ui.tracking.hasDistance -> listOf(Trend.DISTANCE, Trend.TIME)
        ui.tracking.hasWeight -> listOf(Trend.TIME, Trend.TOP)
        else -> listOf(Trend.TIME)
    }
    var trend by rememberSaveable { mutableStateOf(options.first()) }
    val points = remember(ui.history, trend, settings.oneRmFormula) {
        ui.history.asReversed().mapNotNull { (date, sets) ->
            val value = when (trend) {
                Trend.TOP -> sets.mapNotNull { it.weightKg }.maxOrNull()
                Trend.ONE_RM -> sets.mapNotNull { estimateOneRm(SetType.of(it.setType), it.weightKg, it.reps, settings.oneRmFormula) }.maxOrNull()
                Trend.VOLUME -> sets.sumOf { it.volumeKg ?: 0.0 }
                Trend.REPS -> sets.mapNotNull { it.reps }.maxOrNull()?.toDouble()
                Trend.TIME -> sets.mapNotNull { it.durationSeconds }.maxOrNull()?.toDouble()
                Trend.DISTANCE -> sets.mapNotNull { it.distanceM }.maxOrNull()
            }
            value?.let { ChartPoint(date, it) }
        }
    }
    Section("Progress")
    if (options.size > 1) Segments(options, trend, { it.label }, Modifier.padding(start = GUTTER, end = GUTTER, bottom = 12.dp)) { trend = it }
    if (points.isEmpty()) Hint("Not enough data for this chart yet.")
    else LineChart(points, {
        when (trend) {
            Trend.TOP, Trend.ONE_RM -> unit.format(it)
            Trend.VOLUME -> unit.volume(it)
            Trend.REPS -> if (it.toInt() == 1) "1 rep" else "${it.toInt()} reps"
            Trend.TIME -> formatClock(it.toInt())
            Trend.DISTANCE -> formatDistance(it)
        }
    }, "${trend.label} over ${count(points.size, "workout")}")
}

@Composable
private fun RepMaxTable(oneRm: Double) {
    val settings = LocalSettings.current
    Section("What you could lift")
    Column(Modifier.padding(horizontal = GUTTER)) {
        for (row in 0 until 4) {
            Rule()
            Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
                for (column in 0 until 3) {
                    val reps = row + 1 + column * 4
                    Row(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(if (reps == 1) "1 rep" else "$reps reps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(settings.weightUnit.number(settings.oneRmFormula.weightFor(oneRm, reps)), style = Numerals.body)
                    }
                }
            }
        }
        Rule()
    }
    Hint("In ${settings.weightUnit.label}, worked out from your best estimated 1RM (${settings.oneRmFormula.label}).")
}

@Composable
private fun PersonalDialog(ui: ExerciseUi, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(ui.personal?.displayNameOverride.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(ui.personal?.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Your name and note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(name, { name = it }, "What you call it (optional)", placeholder = ui.exercise.nameEn)
                Field(note, { note = it }, "Note (optional)", placeholder = "Seat at 4, neutral grip", help = "Shown every time you train it")
            }
        },
        confirmButton = {
            TextButton({
                onSave(name, note)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun VideoDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    val uri = Uri.parse(url.trim())
    val valid = uri.scheme in listOf("http", "https") && !uri.host.isNullOrEmpty()
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Add video link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(url, { url = it }, "Link", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri), placeholder = "https://", error = "Enter a full https:// address".takeIf { url.length > 8 && !valid })
                Field(title, { title = it }, "Title (optional)")
            }
        },
        confirmButton = {
            TextButton({
                onSave(title.trim().ifEmpty { uri.host.orEmpty() }, url)
                onDismiss()
            }, enabled = valid) { Text("Add") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
