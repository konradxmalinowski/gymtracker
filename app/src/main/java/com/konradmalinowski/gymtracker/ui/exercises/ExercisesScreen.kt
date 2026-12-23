package com.konradmalinowski.gymtracker.ui.exercises

import com.konradmalinowski.gymtracker.domain.sentenceCase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.db.ExerciseRow
import com.konradmalinowski.gymtracker.data.repo.ExerciseFilter
import com.konradmalinowski.gymtracker.data.repo.muscleList
import com.konradmalinowski.gymtracker.data.transfer.rows
import com.konradmalinowski.gymtracker.domain.BODY_PARTS
import com.konradmalinowski.gymtracker.domain.CATEGORIES
import com.konradmalinowski.gymtracker.domain.EQUIPMENT
import com.konradmalinowski.gymtracker.domain.LEVELS
import com.konradmalinowski.gymtracker.domain.MUSCLES
import com.konradmalinowski.gymtracker.domain.bodyPartLabel
import com.konradmalinowski.gymtracker.domain.equipmentLabel
import com.konradmalinowski.gymtracker.domain.muscleLabel
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.ExerciseThumb
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.components.SwitchEntry
import com.konradmalinowski.gymtracker.ui.components.count
import com.konradmalinowski.gymtracker.ui.components.toggle
import com.konradmalinowski.gymtracker.ui.theme.gym
import com.konradmalinowski.gymtracker.ui.workout.name
import kotlinx.coroutines.flow.map

@Composable
fun ExercisesScreen(vm: ExercisesViewModel, openExercise: (String) -> Unit, onCreate: () -> Unit) {
    Page("Exercises", actions = { IconButton(onCreate) { Icon(Icons.Outlined.Add, "Create exercise") } }) { padding ->
        ExerciseList(vm, padding, onCreate) { row ->
            ExerciseEntry(row, { openExercise(row.id) }) {
                IconToggleButton(row.isFavorite, { vm.setFavorite(row.id, it) }) {
                    Icon(
                        if (row.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        if (row.isFavorite) "Remove ${row.name} from favourites" else "Add ${row.name} to favourites",
                        tint = if (row.isFavorite) MaterialTheme.gym.record else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun PickerScreen(vm: ExercisesViewModel, onBack: () -> Unit, onCreate: () -> Unit) {
    val chosen by vm.chosen.collectAsStateWithLifecycle()
    Page(
        "Add exercises", onBack, actions = { IconButton(onCreate) { Icon(Icons.Outlined.Add, "Create exercise") } },
        bottomBar = {
            if (chosen.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Button(
                        { vm.confirm(onBack) },
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = GUTTER, vertical = 12.dp).heightIn(min = 52.dp), shape = MaterialTheme.shapes.small,
                    ) { Text("Add ${count(chosen.size, "exercise")}") }
                }
            }
        },
    ) { padding ->
        ExerciseList(vm, padding, onCreate) { row ->
            val on = row.id in chosen
            ExerciseEntry(row, null, Modifier.toggle(on, true, Role.Checkbox) { vm.toggle(row.id) }) { Checkbox(on, null, Modifier.padding(12.dp)) }
        }
    }
}

@Composable
private fun ExerciseEntry(row: ExerciseRow, onClick: (() -> Unit)?, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) = Entry(
    row.name, modifier, supporting = listOfNotNull(row.muscleList.firstOrNull()?.let(::muscleLabel), equipmentLabel(row.equipment), "Yours".takeIf { row.source == "custom" }).joinToString(", "),
    onClick = onClick, leading = { ExerciseThumb(row.images, 52.dp) }, trailing = trailing,
)

@Composable
private fun ExerciseList(vm: ExercisesViewModel, padding: PaddingValues, onCreate: () -> Unit, row: @Composable (ExerciseRow) -> Unit) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val focus = LocalFocusManager.current
    var filtering by rememberSaveable { mutableStateOf(false) }
    // A new query starts from the top. Compared with the last seen filter so returning to the list keeps its place.
    var seen by remember { mutableStateOf(filter) }
    LaunchedEffect(rows) {
        if (seen != filter) {
            seen = filter
            list.scrollToItem(0)
        }
    }
    Column(Modifier.padding(top = padding.calculateTopPadding())) {
        Row(Modifier.padding(start = GUTTER, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                filter.query, { vm.filter.value = filter.copy(query = it) }, Modifier.weight(1f), singleLine = true, shape = MaterialTheme.shapes.small,
                placeholder = { Text("Name, muscle or equipment", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (filter.query.isNotEmpty()) IconButton({ vm.filter.value = filter.copy(query = "") }) { Icon(Icons.Outlined.Close, "Clear search") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
            IconButton({ filtering = true }) {
                BadgedBox({ if (filter.extraCount > 0) Badge { Text("${filter.extraCount}") } }) {
                    Icon(Icons.Outlined.Tune, if (filter.extraCount > 0) "Filters, ${filter.extraCount} on" else "Filters")
                }
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = GUTTER, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(filter.favoritesOnly, { vm.filter.value = filter.copy(favoritesOnly = !filter.favoritesOnly) }, { Text("Favourites") }) }
            items(BODY_PARTS.keys.toList()) { part ->
                FilterChip(filter.bodyPart == part, { vm.filter.value = filter.copy(bodyPart = if (filter.bodyPart == part) null else part) }, { Text(bodyPartLabel(part)) })
            }
        }
        val shown = rows
        when {
            shown == null -> Loading()
            shown.isEmpty() -> Empty("Nothing found", "Try fewer filters, or add the exercise yourself.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onCreate, shape = MaterialTheme.shapes.small) { Text("Create exercise") }
                    if (filter != ExerciseFilter()) TextButton({ vm.filter.value = ExerciseFilter() }) { Text("Clear filters") }
                }
            }
            else -> LazyColumn(state = list, contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)) {
                item(key = "count") { Hint(count(shown.size, "exercise")) }
                items(shown, key = { it.id }, contentType = { "row" }) { row(it) }
            }
        }
    }
    if (filtering) FilterSheet(filter, rows?.size ?: 0, { filtering = false }) { vm.filter.value = it }
}

@Composable
private fun FilterSheet(filter: ExerciseFilter, matches: Int, onDismiss: () -> Unit, onChange: (ExerciseFilter) -> Unit) = Sheet("Filters", onDismiss) {
    SwitchEntry("At home", filter.homeOnly, "Only exercises you can do without a gym") { onChange(filter.copy(homeOnly = it)) }
    SwitchEntry("Your exercises", filter.customOnly, "Only the ones you created") { onChange(filter.copy(customOnly = it)) }
    val inset = Modifier.padding(horizontal = GUTTER)
    Section("Muscle")
    Chips(MUSCLES.map { it.slug }, { it == filter.muscle }, ::muscleLabel, inset) { onChange(filter.copy(muscle = it.takeIf { it != filter.muscle })) }
    Section("Equipment")
    Chips(EQUIPMENT.map { it.slug }, { it == filter.equipment }, { equipmentLabel(it).orEmpty() }, inset) { onChange(filter.copy(equipment = it.takeIf { it != filter.equipment })) }
    Section("Level")
    Chips(LEVELS, { it == filter.level }, String::sentenceCase, inset) { onChange(filter.copy(level = it.takeIf { it != filter.level })) }
    Section("Movement")
    Chips(listOf("compound", "isolation"), { it == filter.mechanic }, String::sentenceCase, inset) { onChange(filter.copy(mechanic = it.takeIf { it != filter.mechanic })) }
    Section("Category")
    Chips(CATEGORIES, { it == filter.category }, String::sentenceCase, inset) { onChange(filter.copy(category = it.takeIf { it != filter.category })) }
    Row(Modifier.fillMaxWidth().padding(GUTTER), Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ onChange(ExerciseFilter(query = filter.query, bodyPart = filter.bodyPart, favoritesOnly = filter.favoritesOnly)) }, enabled = filter.extraCount > 0, shape = MaterialTheme.shapes.small) { Text("Clear") }
        Button(onDismiss, Modifier.weight(1f), shape = MaterialTheme.shapes.small) { Text("Show ${count(matches, "exercise")}") }
    }
}
