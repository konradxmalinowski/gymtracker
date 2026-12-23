package com.konradmalinowski.gymtracker.ui.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.ProfileRepository
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.asState
import com.konradmalinowski.gymtracker.ui.components.Avatar
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.DateDialog
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalDate
import java.time.Period
import javax.inject.Inject
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

const val MAX_NICKNAME = 40
private val SEXES get() = listOf("male" to tr("Male", "Mężczyzna"), "female" to tr("Female", "Kobieta"), "other" to tr("Other", "Inna"))

@HiltViewModel
class ProfileViewModel @Inject constructor(private val repo: ProfileRepository, private val photos: PhotoStore, private val messenger: Messenger) : ViewModel() {
    // Wrapped so a missing profile is not mistaken for a pending read.
    val profile = repo.profile.map { listOfNotNull(it) }.asState()

    fun avatar(name: String): File = photos.avatar(name)
    fun save(nickname: String, birthDate: LocalDate?, sex: String?) = messenger.run { repo.save(nickname, birthDate, sex) }
    fun setAvatar(uri: Uri) = messenger.run(tr("That picture could not be read. Try a different one.", "Nie udało się odczytać tego zdjęcia. Wybierz inne.")) { repo.setAvatar(uri) }
    fun removeAvatar() = messenger.run { repo.removeAvatar() }
}

/** Changes are saved as they are made; the nickname when its dialog closes. */
@Composable
fun ProfileScreen(vm: ProfileViewModel, onBack: () -> Unit, openBackup: () -> Unit) {
    val state by vm.profile.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::setAvatar) }
    fun choose() = pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    Page(tr("Profile", "Profil"), onBack) { padding ->
        val rows = state ?: return@Page Loading()
        val profile = rows.firstOrNull() ?: return@Page
        val birth = profile.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding.plusBottom())) {
            Row(Modifier.padding(horizontal = GUTTER, vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Avatar(profile.avatarFileName?.let(vm::avatar), 88.dp, null)
                Column {
                    TextButton(::choose) { Text(if (profile.avatarFileName == null) tr("Add photo", "Dodaj zdjęcie") else tr("Change photo", "Zmień zdjęcie")) }
                    if (profile.avatarFileName != null) TextButton({ vm.removeAvatar() }) { Text(tr("Remove photo", "Usuń zdjęcie")) }
                }
            }
            Rule()
            Entry(tr("Nickname", "Pseudonim"), supporting = profile.nickname, onClick = { dialog = "name" }, onClickLabel = tr("Edit", "Edytuj"))
            Rule(GUTTER)
            Entry(tr("Birth date", "Data urodzenia"), supporting = birth?.let { tr("${it.short(LocalDate.MIN)}, ${Period.between(it, LocalDate.now()).years} years old", "${it.short(LocalDate.MIN)}, wiek: ${Period.between(it, LocalDate.now()).years}") } ?: tr("Not set", "Nie podano"), onClick = { dialog = "birth" }, onClickLabel = tr("Edit", "Edytuj"),
                trailing = { if (birth != null) IconButton({ vm.save(profile.nickname, null, profile.sex) }) { Icon(Icons.Outlined.Close, tr("Clear birth date", "Wyczyść datę urodzenia")) } })
            Rule(GUTTER)
            Section(tr("Sex (optional)", "Płeć (opcjonalnie)"))
            Chips(SEXES, { it.first == profile.sex }, { it.second }, Modifier.padding(horizontal = GUTTER)) { (key) -> vm.save(profile.nickname, birth, key.takeIf { it != profile.sex }) }
            Section(tr("Your data", "Twoje dane"))
            Hint(tr("GymTracker has no account and sends nothing anywhere. Your profile, workouts and photos exist on this phone only.", "GymTracker nie ma konta i niczego nigdzie nie wysyła. Profil, treningi i zdjęcia są tylko na tym telefonie."))
            Entry(tr("Back up or move your data", "Zrób kopię lub przenieś dane"), onClick = openBackup)
        }
        when (dialog) {
            "name" -> TextDialog(tr("Nickname", "Pseudonim"), tr("Nickname", "Pseudonim"), profile.nickname, { dialog = null }, validate = { if (it.trim().length > MAX_NICKNAME) tr("Up to $MAX_NICKNAME characters", "Najwyżej $MAX_NICKNAME znaków") else null }) { vm.save(it, birth, profile.sex) }
            "birth" -> DateDialog(birth ?: LocalDate.now().minusYears(25), { dialog = null }) { vm.save(profile.nickname, it, profile.sex) }
        }
    }
}
