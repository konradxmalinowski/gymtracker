package com.konradmalinowski.gymtracker.ui.exercises

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.repo.CustomExercise
import com.konradmalinowski.gymtracker.domain.CATEGORIES
import com.konradmalinowski.gymtracker.domain.EQUIPMENT
import com.konradmalinowski.gymtracker.domain.MUSCLES
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.equipmentLabel
import com.konradmalinowski.gymtracker.domain.muscleLabel
import com.konradmalinowski.gymtracker.domain.categoryLabel
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.SaveAction
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.components.sentenceKeyboard
import com.konradmalinowski.gymtracker.ui.workout.name
import com.konradmalinowski.gymtracker.ui.workout.tracking
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun ExerciseFormScreen(vm: ExerciseFormViewModel, onBack: () -> Unit) {
    val initial by vm.initial.collectAsStateWithLifecycle()
    val form = initial ?: return Page(tr("Exercise", "Ćwiczenie"), onBack) { Loading() }
    var name by rememberSaveable { mutableStateOf(form.name) }
    var equipment by rememberSaveable { mutableStateOf(form.equipment) }
    var category by rememberSaveable { mutableStateOf(form.category) }
    var tracking by rememberSaveable { mutableStateOf(form.tracking) }
    // Lists, because saved state cannot hold arbitrary sets.
    var primary by rememberSaveable { mutableStateOf(ArrayList(form.primary)) }
    var secondary by rememberSaveable { mutableStateOf(ArrayList(form.secondary)) }
    var steps by rememberSaveable { mutableStateOf(form.instructions.joinToString("\n")) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val inset = Modifier.padding(horizontal = GUTTER)
    val muscles = MUSCLES.map { it.slug }
    fun ArrayList<String>.toggled(item: String) = ArrayList(if (item in this) this - item else this + item)

    Page(if (vm.isNew) tr("New exercise", "Nowe ćwiczenie") else tr("Edit exercise", "Edytuj ćwiczenie"), onBack, actions = {
        SaveAction {
            tried = true
            if (name.isNotBlank() && primary.isNotEmpty()) {
                vm.save(CustomExercise(name, equipment, category, tracking, primary.toSet(), secondary.toSet(), steps.lines().map { it.trim() }.filter { it.isNotEmpty() })) { onBack() }
            } else {
                scope.launch { scroll.animateScrollTo(0) }
            }
        }
    }) { padding ->
        Column(Modifier.verticalScroll(scroll).padding(padding.plusBottom())) {
            Field(name, { name = it }, tr("Name", "Nazwa"), inset, error = tr("Give the exercise a name", "Nazwij ćwiczenie").takeIf { tried && name.isBlank() })
            Section(tr("What do you log?", "Co zapisujesz?"), divided = false)
            Chips(TrackingType.entries, { it == tracking }, { it.label }, inset) { tracking = it }
            Section(tr("Main muscles", "Główne mięśnie"))
            if (tried && primary.isEmpty()) Text(tr("Pick at least one", "Wybierz co najmniej jeden"), inset.padding(bottom = 4.dp), color = MaterialTheme.colorScheme.error)
            Chips(muscles, { it in primary }, ::muscleLabel, inset) { primary = primary.toggled(it) }
            Section(tr("Also works (optional)", "Pracują też (opcjonalnie)"))
            Chips(muscles.filter { it !in primary }, { it in secondary }, ::muscleLabel, inset) { secondary = secondary.toggled(it) }
            Section(tr("Equipment (optional)", "Sprzęt (opcjonalnie)"))
            Chips(EQUIPMENT.map { it.slug }, { it == equipment }, { equipmentLabel(it).orEmpty() }, inset) { equipment = it.takeIf { it != equipment } }
            Section(tr("Category", "Kategoria"))
            Chips(CATEGORIES, { it == category }, ::categoryLabel, inset) { category = it }
            Section(tr("Instructions (optional)", "Instrukcja (opcjonalnie)"))
            OutlinedTextField(steps, { steps = it }, inset.fillMaxWidth(), placeholder = { Text(tr("One step per line", "Jeden krok w każdym wierszu")) }, minLines = 3, keyboardOptions = sentenceKeyboard, shape = MaterialTheme.shapes.small)
        }
    }
}
