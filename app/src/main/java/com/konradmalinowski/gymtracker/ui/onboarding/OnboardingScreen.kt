package com.konradmalinowski.gymtracker.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.profile.MAX_NICKNAME
import com.konradmalinowski.gymtracker.ui.profile.ProfileViewModel

@Composable
fun OnboardingScreen(vm: ProfileViewModel) {
    var name by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    val problem = when {
        name.isBlank() -> tr("Enter a nickname to continue", "Podaj pseudonim, żeby przejść dalej")
        name.trim().length > MAX_NICKNAME -> tr("Up to $MAX_NICKNAME characters", "Najwyżej $MAX_NICKNAME znaków")
        else -> null
    }
    fun submit() {
        tried = true
        if (problem == null) vm.save(name, null, null)
    }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding().fillMaxSize(), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 48.dp)) {
                Text(tr("Log every set. Beat the last one.", "Zapisz każdą serię. Pobij poprzednią."), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                Text(tr("No account and no internet needed. What you log stays on this phone.", "Bez konta i bez internetu. To, co zapiszesz, zostaje na tym telefonie."), Modifier.padding(top = 12.dp, bottom = 32.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(), label = { Text(tr("Nickname", "Pseudonim")) }, singleLine = true, isError = tried && problem != null,
                    supportingText = { Text(problem.takeIf { tried } ?: tr("You can add a photo and details later in Profile", "Zdjęcie i szczegóły dodasz później w profilu")) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
                    shape = MaterialTheme.shapes.small,
                )
                Button(::submit, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 56.dp), shape = MaterialTheme.shapes.small) { Text(tr("Start", "Zaczynamy"), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
