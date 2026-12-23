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
private val SEXES = listOf("male" to "Male", "female" to "Female", "other" to "Other")

@HiltViewModel
class ProfileViewModel @Inject constructor(private val repo: ProfileRepository, private val photos: PhotoStore, private val messenger: Messenger) : ViewModel() {
    // Wrapped so a missing profile is not mistaken for a pending read.
    val profile = repo.profile.map { listOfNotNull(it) }.asState()

    fun avatar(name: String): File = photos.avatar(name)
    fun save(nickname: String, birthDate: LocalDate?, sex: String?) = messenger.run { repo.save(nickname, birthDate, sex) }
    fun setAvatar(uri: Uri) = messenger.run("That picture could not be read. Try a different one.") { repo.setAvatar(uri) }
    fun removeAvatar() = messenger.run { repo.removeAvatar() }
}

/** Changes are saved as they are made; the nickname when its dialog closes. */
@Composable
fun ProfileScreen(vm: ProfileViewModel, onBack: () -> Unit, openBackup: () -> Unit) {
    val state by vm.profile.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::setAvatar) }
    fun choose() = pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    Page("Profile", onBack) { padding ->
        val rows = state ?: return@Page Loading()
        val profile = rows.firstOrNull() ?: return@Page
        val birth = profile.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding.plusBottom())) {
            Row(Modifier.padding(horizontal = GUTTER, vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Avatar(profile.avatarFileName?.let(vm::avatar), 88.dp, null)
                Column {
                    TextButton(::choose) { Text(if (profile.avatarFileName == null) "Add photo" else "Change photo") }
                    if (profile.avatarFileName != null) TextButton({ vm.removeAvatar() }) { Text("Remove photo") }
                }
            }
            Rule()
            Entry("Nickname", supporting = profile.nickname, onClick = { dialog = "name" }, onClickLabel = "Edit")
            Rule(GUTTER)
            Entry("Birth date", supporting = birth?.let { "${it.short(LocalDate.MIN)}, ${Period.between(it, LocalDate.now()).years} years old" } ?: "Not set", onClick = { dialog = "birth" }, onClickLabel = "Edit",
                trailing = { if (birth != null) IconButton({ vm.save(profile.nickname, null, profile.sex) }) { Icon(Icons.Outlined.Close, "Clear birth date") } })
            Rule(GUTTER)
            Section("Sex (optional)")
            Chips(SEXES, { it.first == profile.sex }, { it.second }, Modifier.padding(horizontal = GUTTER)) { (key) -> vm.save(profile.nickname, birth, key.takeIf { it != profile.sex }) }
            Section("Your data")
            Hint("GymTracker has no account and sends nothing anywhere. Your profile, workouts and photos exist on this phone only.")
            Entry("Back up or move your data", onClick = openBackup)
        }
        when (dialog) {
            "name" -> TextDialog("Nickname", "Nickname", profile.nickname, { dialog = null }, validate = { if (it.trim().length > MAX_NICKNAME) "Up to $MAX_NICKNAME characters" else null }) { vm.save(it, birth, profile.sex) }
            "birth" -> DateDialog(birth ?: LocalDate.now().minusYears(25), { dialog = null }) { vm.save(profile.nickname, it, profile.sex) }
        }
    }
}
