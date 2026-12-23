package com.konradmalinowski.gymtracker.ui.exercises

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
import com.konradmalinowski.gymtracker.data.db.WorkingSetView
import com.konradmalinowski.gymtracker.data.repo.assetUri
import com.konradmalinowski.gymtracker.data.repo.decodeList
import com.konradmalinowski.gymtracker.data.repo.title
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.data.repo.values
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.RecordType
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.categoryLabel
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.describeSet
import com.konradmalinowski.gymtracker.domain.equipmentLabel
import com.konradmalinowski.gymtracker.domain.estimateOneRm
import com.konradmalinowski.gymtracker.domain.formatClock
import com.konradmalinowski.gymtracker.domain.formatDistance
import com.konradmalinowski.gymtracker.domain.isPlateau
import com.konradmalinowski.gymtracker.domain.levelLabel
import com.konradmalinowski.gymtracker.domain.mechanicLabel
import com.konradmalinowski.gymtracker.domain.muscleLabel
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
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
import com.konradmalinowski.gymtracker.ui.components.ValueDialog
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

private enum class Trend(private val en: String, private val pl: String) { TOP("Heaviest set", "Najcięższa seria"), ONE_RM("Estimated 1RM", "Szacowany 1RM"), VOLUME("Volume", "Objętość"), REPS("Most reps", "Najwięcej powtórzeń"), TIME("Longest time", "Najdłuższy czas"), DISTANCE("Longest distance", "Najdłuższy dystans");

    val label get() = tr(en, pl)
}

private fun trendsFor(tracking: TrackingType) = when {
    tracking == TrackingType.WEIGHT_REPS -> listOf(Trend.TOP, Trend.ONE_RM, Trend.VOLUME)
    tracking.isBodyweight -> listOf(Trend.REPS, Trend.TOP)
    tracking.hasReps -> listOf(Trend.REPS)
    tracking.hasDistance -> listOf(Trend.DISTANCE, Trend.TIME)
    tracking.hasWeight -> listOf(Trend.TIME, Trend.TOP)
    else -> listOf(Trend.TIME)
}

private fun Trend.worth(set: WorkingSetView): Double? = when (this) {
    Trend.TOP -> set.weightKg
    Trend.REPS -> set.reps?.toDouble()
    Trend.TIME -> set.durationSeconds?.toDouble()
    else -> null
}

/** What a goal for this exercise is measured in, or null when a goal makes no sense for it. */
private fun goalTrend(tracking: TrackingType) = trendsFor(tracking).first().takeIf { it != Trend.DISTANCE }

private fun Trend.show(value: Double, unit: WeightUnit) = when (this) {
    Trend.TOP, Trend.ONE_RM -> unit.format(value)
    Trend.VOLUME -> unit.volume(value)
    Trend.REPS -> if (value.toInt() == 1) tr("1 rep", "1 powt.") else tr("${value.toInt()} reps", "${value.toInt()} powt.")
    Trend.TIME -> formatClock(value.toInt())
    Trend.DISTANCE -> formatDistance(value)
}

@Composable
fun ExerciseScreen(vm: ExerciseViewModel, onBack: () -> Unit, onEdit: (String) -> Unit, openSession: (String) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val result = state ?: return Page(tr("Exercise", "Ćwiczenie"), onBack) { Loading() }
    val ui = result.exercise ?: return Page(tr("Exercise", "Ćwiczenie"), onBack) { Empty(tr("Exercise not found", "Nie znaleziono ćwiczenia"), tr("It may have been deleted.", "Mogło zostać usunięte.")) }
    val exercise = ui.exercise
    val unit = LocalSettings.current.weightUnit
    val uriHandler = LocalUriHandler.current
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val favorite = ui.personal?.isFavorite == true
    var allHistory by rememberSaveable { mutableStateOf(false) }

    Page(ui.name, onBack, actions = {
        IconToggleButton(favorite, { vm.setFavorite(it) }) {
            Icon(if (favorite) Icons.Filled.Star else Icons.Outlined.StarOutline, if (favorite) tr("Remove from favourites", "Usuń z ulubionych") else tr("Add to favourites", "Dodaj do ulubionych"), tint = if (favorite) MaterialTheme.gym.record else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OverflowMenu(
            buildList {
                add(MenuAction(tr("Your name and note", "Twoja nazwa i notatka")) { dialog = "personal" })
                if (goalTrend(ui.tracking) != null) add(MenuAction(if (ui.goal == null) tr("Set a goal", "Ustaw cel") else tr("Change goal", "Zmień cel")) { dialog = "goal" })
                add(MenuAction(tr("Rest time", "Czas przerwy")) { dialog = "rest" })
                add(MenuAction(tr("Add video link", "Dodaj link do filmu")) { dialog = "video" })
                if (exercise.source == "custom") {
                    add(MenuAction(tr("Edit exercise", "Edytuj ćwiczenie")) { onEdit(exercise.id) })
                    add(MenuAction(tr("Delete exercise", "Usuń ćwiczenie"), destructive = true) { dialog = "delete" })
                }
            },
        )
    }) { padding ->
        LazyColumn(contentPadding = padding.plusBottom()) {
            item(key = "images") { ExerciseImages(exercise.images, ui.name) }
            item(key = "facts") {
                Column(Modifier.padding(horizontal = GUTTER, vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
                    fun names(role: String) = ui.muscles.filter { it.role == role }.joinToString(", ") { muscleLabel(it.muscleSlug) }
                    if (ui.name != exercise.title) Fact(tr("Library name", "Nazwa w bibliotece"), exercise.title)
                    Fact(tr("Works", "Pracują"), names("primary"))
                    Fact(tr("Also works", "Pracują też"), names("secondary"))
                    Fact(tr("Equipment", "Sprzęt"), equipmentLabel(exercise.equipmentSlug).orEmpty())
                    Fact(tr("Type", "Rodzaj"), listOfNotNull(
                        exercise.mechanic?.let(::mechanicLabel), exercise.category?.let(::categoryLabel), exercise.level?.let(::levelLabel),
                    ).joinToString(", "))
                    ui.personal?.defaultRestSeconds?.let { Fact(tr("Your rest", "Twoja przerwa"), formatClock(it)) }
                    ui.personal?.note?.let { Fact(tr("Your note", "Twoja notatka"), it) }
                }
            }
            if (ui.history.isNotEmpty()) {
                item(key = "trend") { TrendChart(ui) }
                val best = ui.records.firstOrNull { it.type == RecordType.ESTIMATED_1RM }
                if (best != null) item(key = "max") { RepMaxTable(best.value) }
            }
            if (ui.records.isNotEmpty()) {
                item(key = "records-title") { Section(tr("Records", "Rekordy")) }
                items(ui.records.sortedWith(compareBy({ it.type.ordinal }, { it.repBucket ?: 0 })), key = { "record-${it.id}" }) { record ->
                    RecordEntry(record.title(), record.achievedAt.toLocalDate().relative(), record, record.sessionId?.let { id -> { openSession(id) } })
                }
            }
            if (ui.history.isNotEmpty()) {
                item(key = "history-title") { Section(tr("History", "Historia")) }
                itemsIndexed(if (allHistory) ui.history else ui.history.take(5), key = { _, it -> "history-${it.second.first().sessionId}" }) { index, (date, sets) ->
                    if (index > 0) Rule(GUTTER)
                    Entry(
                        date.relative(), supporting = sets.joinToString(",  ") { describeSet(it.values, ui.tracking, unit) },
                        onClick = { openSession(sets.first().sessionId) },
                    )
                }
                if (!allHistory && ui.history.size > 5) item(key = "more") { TextButton({ allHistory = true }, Modifier.padding(horizontal = 4.dp)) { Text(tr("Show all ${ui.history.size} workouts", "Pokaż całą historię (${ui.history.size})")) } }
            }
            if (ui.videos.isNotEmpty()) {
                item(key = "videos-title") { Section(tr("Videos", "Filmy")) }
                items(ui.videos, key = { it.id }) { video ->
                    Entry(
                        video.title, supporting = Uri.parse(video.url).host, onClick = { runCatching { uriHandler.openUri(video.url) } }, onClickLabel = tr("Open link", "Otwórz link"),
                        leading = { Icon(Icons.Outlined.PlayCircleOutline, null) },
                        trailing = { IconButton({ vm.deleteVideo(video.id) }) { Icon(Icons.Outlined.Delete, tr("Remove ${video.title}", "Usuń ${video.title}")) } },
                    )
                }
            }
            val steps = decodeList(exercise.instructions)
            val intro = tr("", ui.polishNote.orEmpty())
            if (steps.isNotEmpty() || intro.isNotEmpty()) {
                item(key = "steps-title") { Section(tr("How to do it", "Jak wykonać")) }
                if (intro.isNotEmpty()) item(key = "intro") { Text(intro, Modifier.padding(horizontal = GUTTER, vertical = 6.dp), style = MaterialTheme.typography.bodyLarge) }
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
        "goal" -> goalTrend(ui.tracking)?.let { trend -> GoalDialog(ui, trend, { dialog = null }, vm::setGoal) }
        "rest" -> RestDialog(ui.personal?.defaultRestSeconds, { dialog = null }) { vm.setPersonal(ui.personal?.displayNameOverride.orEmpty(), ui.personal?.note.orEmpty(), it) }
        "video" -> VideoDialog({ dialog = null }) { title, url -> vm.addVideo(title, url) }
        "delete" -> Confirm(tr("Delete this exercise?", "Usunąć to ćwiczenie?"), tr("Workouts you already logged with it stay in your history.", "Zapisane z nim treningi zostaną w historii."), tr("Delete", "Usuń"), { dialog = null }) { vm.delete(onBack) }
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
                assetUri(file), if (files.size == 1) name else if (i == 0) tr("$name, start position", "$name, pozycja początkowa") else tr("$name, end position", "$name, pozycja końcowa"),
                Modifier.weight(1f).aspectRatio(if (files.size == 1) 16 / 9f else 1f).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun TrendChart(ui: ExerciseUi) {
    val settings = LocalSettings.current
    val unit = settings.weightUnit
    val options = trendsFor(ui.tracking)
    val goalTrend = goalTrend(ui.tracking)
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
    Section(tr("Progress", "Postępy"))
    if (options.size > 1) Segments(options, trend, { it.label }, Modifier.padding(start = GUTTER, end = GUTTER, bottom = 12.dp)) { trend = it }
    if (points.isEmpty()) Hint(tr("Not enough data for this chart yet.", "Za mało danych na ten wykres."))
    else LineChart(points, { trend.show(it, unit) }, tr("${trend.label} over ${count(points.size, Noun.WORKOUT)}", "${trend.label}, treningi: ${points.size}"), goal = ui.goal.takeIf { trend == goalTrend || trend == Trend.ONE_RM && goalTrend == Trend.TOP })
    if (ui.goal != null && goalTrend != null) {
        val best = ui.history.flatMap { it.second }.mapNotNull { goalTrend.worth(it) }.maxOrNull() ?: 0.0
        val left = ui.goal - best
        Hint(
            if (left <= 0) tr("Goal reached: ${goalTrend.show(ui.goal, unit)}.", "Cel osiągnięty: ${goalTrend.show(ui.goal, unit)}.")
            else tr("Goal ${goalTrend.show(ui.goal, unit)}, ${goalTrend.show(left, unit)} to go.", "Cel ${goalTrend.show(ui.goal, unit)}, brakuje ${goalTrend.show(left, unit)}."),
        )
    }
    val best = remember(ui.history) {
        ui.history.asReversed().mapNotNull { (_, sets) ->
            sets.mapNotNull { if (goalTrend == Trend.TOP) estimateOneRm(SetType.of(it.setType), it.weightKg, it.reps, settings.oneRmFormula) else goalTrend?.worth(it) }.maxOrNull()
        }
    }
    if (isPlateau(best)) Hint(tr("No progress in the last 3 workouts. A lighter week, another rep range or a swap for a similar exercise often helps.", "Brak postępu w 3 ostatnich treningach. Często pomaga lżejszy tydzień, inny zakres powtórzeń albo zamiana na podobne ćwiczenie."))
}

@Composable
private fun GoalDialog(ui: ExerciseUi, trend: Trend, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    val unit = LocalSettings.current.weightUnit
    ValueDialog(
        title = tr("Goal", "Cel"), label = trend.label,
        initial = ui.goal?.let { if (trend == Trend.TOP) unit.number(it) else trimNumber(it, 0) }.orEmpty(),
        suffix = when (trend) {
            Trend.TOP -> unit.label
            Trend.TIME -> "s"
            else -> null
        },
        max = if (trend == Trend.TOP) unit.fromKg(1000.0) else 10_000.0,
        help = tr("Shown as a line on the chart.", "Pojawi się jako linia na wykresie."),
        onRemove = if (ui.goal == null) null else ({ onSave(null) }), onDismiss = onDismiss,
    ) { onSave(if (trend == Trend.TOP) unit.toKg(it) else it) }
}

@Composable
private fun RepMaxTable(oneRm: Double) {
    val settings = LocalSettings.current
    Section(tr("What you could lift", "Ile możesz podnieść"))
    Column(Modifier.padding(horizontal = GUTTER)) {
        for (row in 0 until 4) {
            Rule()
            Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
                for (column in 0 until 3) {
                    val reps = row + 1 + column * 4
                    Row(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(if (reps == 1) tr("1 rep", "1 powt.") else tr("$reps reps", "$reps powt."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(settings.weightUnit.number(settings.oneRmFormula.weightFor(oneRm, reps)), style = Numerals.body)
                    }
                }
            }
        }
        Rule()
    }
    Hint(tr("In ${settings.weightUnit.label}, worked out from your best estimated 1RM (${settings.oneRmFormula.label}).", "W ${settings.weightUnit.label}, na podstawie Twojego najlepszego szacowanego 1RM (${settings.oneRmFormula.label})."))
}

@Composable
private fun PersonalDialog(ui: ExerciseUi, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(ui.personal?.displayNameOverride.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(ui.personal?.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(tr("Your name and note", "Twoja nazwa i notatka")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(name, { name = it }, tr("What you call it (optional)", "Jak je nazywasz (opcjonalnie)"), placeholder = ui.exercise.title)
                Field(note, { note = it }, tr("Note (optional)", "Notatka (opcjonalnie)"), placeholder = tr("Seat at 4, neutral grip", "Siedzisko na 4, chwyt neutralny"), help = tr("Shown every time you train it", "Widoczna przy każdym treningu z tym ćwiczeniem"))
            }
        },
        confirmButton = {
            TextButton({
                onSave(name, note)
                onDismiss()
            }) { Text(tr("Save", "Zapisz")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) } },
    )
}

@Composable
private fun VideoDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    val uri = Uri.parse(url.trim())
    val valid = uri.scheme in listOf("http", "https") && !uri.host.isNullOrEmpty()
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(tr("Add video link", "Dodaj link do filmu")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(url, { url = it }, "Link", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri), placeholder = "https://", error = tr("Enter a full https:// address", "Podaj pełny adres https://").takeIf { url.length > 8 && !valid })
                Field(title, { title = it }, tr("Title (optional)", "Tytuł (opcjonalnie)"))
            }
        },
        confirmButton = {
            TextButton({
                onSave(title.trim().ifEmpty { uri.host.orEmpty() }, url)
                onDismiss()
            }, enabled = valid) { Text(tr("Add", "Dodaj")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) } },
    )
}
