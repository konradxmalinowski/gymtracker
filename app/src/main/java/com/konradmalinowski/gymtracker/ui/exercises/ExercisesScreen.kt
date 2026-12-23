package com.konradmalinowski.gymtracker.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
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
import com.konradmalinowski.gymtracker.data.repo.helpingList
import com.konradmalinowski.gymtracker.data.repo.muscleList
import com.konradmalinowski.gymtracker.data.transfer.rows
import com.konradmalinowski.gymtracker.domain.BODY_PARTS
import com.konradmalinowski.gymtracker.domain.CATEGORIES
import com.konradmalinowski.gymtracker.domain.EQUIPMENT
import com.konradmalinowski.gymtracker.domain.LEVELS
import com.konradmalinowski.gymtracker.domain.MUSCLES
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.bodyPartLabel
import com.konradmalinowski.gymtracker.domain.categoryLabel
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.equipmentLabel
import com.konradmalinowski.gymtracker.domain.levelLabel
import com.konradmalinowski.gymtracker.domain.mechanicLabel
import com.konradmalinowski.gymtracker.domain.muscleLabel
import com.konradmalinowski.gymtracker.domain.tr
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
import com.konradmalinowski.gymtracker.ui.components.toggle
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import com.konradmalinowski.gymtracker.ui.theme.gym
import com.konradmalinowski.gymtracker.ui.workout.name
import kotlinx.coroutines.flow.map

@Composable
fun ExercisesScreen(vm: ExercisesViewModel, openExercise: (String) -> Unit, onCreate: () -> Unit) {
    Page(tr("Exercises", "Ćwiczenia"), actions = { IconButton(onCreate) { Icon(Icons.Outlined.Add, tr("Create exercise", "Utwórz ćwiczenie")) } }) { padding ->
        ExerciseList(vm, padding, onCreate) { row ->
            ExerciseEntry(row, { openExercise(row.id) }) {
                IconToggleButton(row.isFavorite, { vm.setFavorite(row.id, it) }) {
                    Icon(
                        if (row.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        if (row.isFavorite) tr("Remove ${row.name} from favourites", "Usuń ${row.name} z ulubionych") else tr("Add ${row.name} to favourites", "Dodaj ${row.name} do ulubionych"),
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
    if (vm.swapping) {
        return Page(tr("Swap for", "Zamień na"), onBack) { padding ->
            ExerciseList(vm, padding, onCreate) { row -> ExerciseEntry(row, { vm.swap(row.id, onBack) }) {} }
        }
    }
    Page(
        tr("Add exercises", "Dodaj ćwiczenia"), onBack, actions = { IconButton(onCreate) { Icon(Icons.Outlined.Add, tr("Create exercise", "Utwórz ćwiczenie")) } },
        bottomBar = {
            if (chosen.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Button(
                        { vm.confirm(onBack) },
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = GUTTER, vertical = 12.dp).heightIn(min = 52.dp), shape = MaterialTheme.shapes.small,
                    ) { Text(tr("Add ${count(chosen.size, Noun.EXERCISE)}", "Dodaj ${count(chosen.size, Noun.EXERCISE)}")) }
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
    row.name, modifier,
    supporting = listOfNotNull(
        listOfNotNull(row.muscleList.firstOrNull()?.let(::muscleLabel), equipmentLabel(row.equipment), tr("Yours", "Własne").takeIf { row.source == "custom" }).joinToString(", "),
        row.helpingList.takeIf { it.isNotEmpty() }?.joinToString(", ", tr("Also: ", "Też: "), limit = 3, truncated = "+${row.helpingList.size - 3}") { muscleLabel(it).lowercase() },
    ).joinToString("\n"),
    onClick = onClick, leading = { ExerciseThumb(row.images, row.name, 56.dp) }, trailing = trailing,
)

@Composable
private fun ExerciseList(vm: ExercisesViewModel, padding: PaddingValues, onCreate: () -> Unit, row: @Composable (ExerciseRow) -> Unit) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val focus = LocalFocusManager.current
    var sheet by rememberSaveable { mutableStateOf<FilterGroup?>(null) }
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
                placeholder = { Text(tr("Name, muscle or equipment", "Nazwa, mięsień lub sprzęt"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (filter.query.isNotEmpty()) IconButton({ vm.filter.value = filter.copy(query = "") }) { Icon(Icons.Outlined.Close, tr("Clear search", "Wyczyść wyszukiwanie")) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
            IconButton({ sheet = FilterGroup.MORE }) {
                BadgedBox({ if (filter.extraCount > 0) Badge { Text("${filter.extraCount}") } }) {
                    Icon(Icons.Outlined.Tune, if (filter.extraCount > 0) tr("More filters, ${filter.extraCount} on", "Więcej filtrów, włączone: ${filter.extraCount}") else tr("More filters", "Więcej filtrów"))
                }
            }
        }
        FlowRow(Modifier.padding(horizontal = GUTTER), Arrangement.spacedBy(8.dp)) {
            FilterChip(filter.favoritesOnly, { vm.filter.value = filter.copy(favoritesOnly = !filter.favoritesOnly) }, { Text(tr("Favourites", "Ulubione")) })
            GroupChip(tr("Muscle", "Mięsień"), (filter.muscle?.let(::muscleLabel) ?: filter.bodyPart?.let(::bodyPartLabel))) { sheet = FilterGroup.MUSCLE }
            GroupChip(tr("Equipment", "Sprzęt"), equipmentLabel(filter.equipment)) { sheet = FilterGroup.EQUIPMENT }
            GroupChip(tr("Type", "Typ"), listOfNotNull(filter.category?.let(::categoryLabel), filter.mechanic?.let(::mechanicLabel)).joinToString(", ").ifEmpty { null }) { sheet = FilterGroup.TYPE }
        }
        val shown = rows
        when {
            shown == null -> Loading()
            shown.isEmpty() -> Empty(tr("Nothing found", "Nic nie znaleziono"), tr("Try fewer filters, or add the exercise yourself.", "Wyłącz część filtrów albo dodaj własne ćwiczenie.")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onCreate, shape = MaterialTheme.shapes.small) { Text(tr("Create exercise", "Utwórz ćwiczenie")) }
                    if (filter != ExerciseFilter()) TextButton({ vm.filter.value = ExerciseFilter() }) { Text(tr("Clear filters", "Wyczyść filtry")) }
                }
            }
            else -> LazyColumn(state = list, contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)) {
                val recent = if (filter == ExerciseFilter()) shown.filter { it.lastPerformedAt != null }.sortedByDescending { it.lastPerformedAt }.take(RECENT) else emptyList()
                if (recent.isNotEmpty()) {
                    item(key = "recent") { Section(tr("Recently trained", "Ostatnio trenowane"), divided = false) }
                    items(recent, key = { it.id }, contentType = { "row" }) { row(it) }
                    item(key = "all") { Section(tr("Whole library", "Cała baza")) { Text("${shown.size}", Modifier.padding(end = 8.dp), style = Numerals.body, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                    items(shown - recent.toSet(), key = { it.id }, contentType = { "row" }) { row(it) }
                } else {
                    item(key = "count") { Hint(count(shown.size, Noun.EXERCISE)) }
                    items(shown, key = { it.id }, contentType = { "row" }) { row(it) }
                }
            }
        }
    }
    sheet?.let { FilterSheet(it, filter, rows?.size ?: 0, { sheet = null }) { changed -> vm.filter.value = changed } }
}

private const val RECENT = 5

private enum class FilterGroup { MUSCLE, EQUIPMENT, TYPE, MORE }

/** Opens a group of filters, and shows what is picked in it. */
@Composable
private fun GroupChip(label: String, value: String?, onClick: () -> Unit) =
    FilterChip(value != null, onClick, { Text(value ?: label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) })

@Composable
private fun FilterSheet(group: FilterGroup, filter: ExerciseFilter, matches: Int, onDismiss: () -> Unit, onChange: (ExerciseFilter) -> Unit) = Sheet(
    when (group) {
        FilterGroup.MUSCLE -> tr("Muscle", "Mięsień")
        FilterGroup.EQUIPMENT -> tr("Equipment", "Sprzęt")
        FilterGroup.TYPE -> tr("Type", "Typ")
        FilterGroup.MORE -> tr("More filters", "Więcej filtrów")
    }, onDismiss,
) {
    val inset = Modifier.padding(horizontal = GUTTER)
    val cleared = when (group) {
        FilterGroup.MUSCLE -> filter.copy(muscle = null, bodyPart = null)
        FilterGroup.EQUIPMENT -> filter.copy(equipment = null)
        FilterGroup.TYPE -> filter.copy(category = null, mechanic = null)
        FilterGroup.MORE -> filter.copy(level = null, homeOnly = false, customOnly = false)
    }
    when (group) {
        FilterGroup.MUSCLE -> {
            Section(tr("Whole body part", "Cała partia"), divided = false)
            Chips(BODY_PARTS.keys.toList(), { it == filter.bodyPart }, ::bodyPartLabel, inset) { onChange(filter.copy(muscle = null, bodyPart = it.takeIf { it != filter.bodyPart })) }
            Section(tr("One muscle", "Jeden mięsień"))
            Chips(MUSCLES.map { it.slug }, { it == filter.muscle }, ::muscleLabel, inset) { onChange(filter.copy(bodyPart = null, muscle = it.takeIf { it != filter.muscle })) }
        }
        FilterGroup.EQUIPMENT -> Chips(EQUIPMENT.map { it.slug }, { it == filter.equipment }, { equipmentLabel(it).orEmpty() }, inset) { onChange(filter.copy(equipment = it.takeIf { it != filter.equipment })) }
        FilterGroup.TYPE -> {
            Section(tr("Category", "Kategoria"), divided = false)
            Chips(CATEGORIES, { it == filter.category }, ::categoryLabel, inset) { onChange(filter.copy(category = it.takeIf { it != filter.category })) }
            Section(tr("Movement", "Ruch"))
            Chips(listOf("compound", "isolation"), { it == filter.mechanic }, ::mechanicLabel, inset) { onChange(filter.copy(mechanic = it.takeIf { it != filter.mechanic })) }
        }
        FilterGroup.MORE -> {
            SwitchEntry(tr("At home", "W domu"), filter.homeOnly, tr("Only exercises you can do without a gym", "Tylko ćwiczenia, które zrobisz bez siłowni")) { onChange(filter.copy(homeOnly = it)) }
            SwitchEntry(tr("Your exercises", "Twoje ćwiczenia"), filter.customOnly, tr("Only the ones you created", "Tylko te, które dodajesz samodzielnie")) { onChange(filter.copy(customOnly = it)) }
            Section(tr("Level", "Poziom"))
            Chips(LEVELS, { it == filter.level }, ::levelLabel, inset) { onChange(filter.copy(level = it.takeIf { it != filter.level })) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(GUTTER), Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ onChange(cleared) }, enabled = cleared != filter, shape = MaterialTheme.shapes.small) { Text(tr("Clear", "Wyczyść")) }
        Button(onDismiss, Modifier.weight(1f), shape = MaterialTheme.shapes.small) { Text(tr("Show ${count(matches, Noun.EXERCISE)}", "Pokaż ${count(matches, Noun.EXERCISE)}")) }
    }
}
