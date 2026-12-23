package com.konradmalinowski.gymtracker.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.transfer.Bundle
import com.konradmalinowski.gymtracker.data.transfer.ImportPreview
import com.konradmalinowski.gymtracker.data.transfer.InvalidBackupException
import com.konradmalinowski.gymtracker.data.transfer.TransferRepository
import com.konradmalinowski.gymtracker.data.transfer.decodeBackup
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.notifications.ReminderScheduler
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.components.Confirm
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.count
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the import section shows. The parsed file stays here, it is too large for saved state. */
data class ImportUi(val busy: Boolean = false, val error: String? = null, val bundle: Bundle? = null, val replace: Boolean = false, val preview: ImportPreview? = null, val csv: String? = null, val warnings: List<String> = emptyList())

@HiltViewModel
class BackupViewModel @Inject constructor(private val transfer: TransferRepository, private val reminders: ReminderScheduler, private val messenger: Messenger) : ViewModel() {
    val state = MutableStateFlow(ImportUi())

    private fun work(block: suspend () -> ImportUi) {
        state.update { it.copy(busy = true, error = null) }
        // Outlives the screen: leaving in the middle must not cut an import short.
        messenger.run {
            state.value = try {
                block()
            } catch (e: InvalidBackupException) {
                ImportUi(error = e.message)
            } catch (e: Exception) {
                state.value = ImportUi(error = "That did not work. Nothing was changed.")
                throw e
            }
        }
    }

    fun export(uri: Uri, csv: Boolean) = work {
        transfer.write(uri, if (csv) transfer.exportCsv() else transfer.exportJson())
        messenger.show("Export saved")
        ImportUi()
    }

    fun open(uri: Uri) = work {
        val text = transfer.read(uri)
        if (text.trimStart('\uFEFF', ' ', '\n', '\r', '\t').startsWith("{")) {
            val bundle = decodeBackup(text)
            ImportUi(bundle = bundle, preview = transfer.preview(bundle, false))
        } else ImportUi(csv = text)
    }

    fun setReplace(replace: Boolean) {
        val bundle = state.value.bundle ?: return
        work { ImportUi(bundle = bundle, replace = replace, preview = transfer.preview(bundle, replace)) }
    }

    fun import() {
        val current = state.value
        work {
            val warnings = when {
                current.bundle != null -> transfer.import(current.bundle, current.replace).also { messenger.show("Import finished") }
                current.csv != null -> {
                    val added = transfer.importCsv(current.csv)
                    messenger.show(if (added == 0) "Nothing new, these workouts are already here" else "${count(added, "workout")} imported")
                    emptyList()
                }
                else -> emptyList()
            }
            reminders.rescheduleAll()
            ImportUi(warnings = warnings)
        }
    }

    fun cancel() {
        state.value = ImportUi()
    }
}

@Composable
fun BackupScreen(vm: BackupViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { uri -> vm.export(uri, false) } }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { uri -> vm.export(uri, true) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::open) }
    Page("Backup and import", onBack) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding.plusBottom())) {
            if (ui.busy) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Working" })
            Section("Export")
            Entry("Full backup (JSON)", supporting = "Everything except photos. Use it to move to another phone.", onClick = { if (!ui.busy) json.launch("gymtracker-$today.json") })
            Rule(GUTTER)
            Entry("Workouts (CSV)", supporting = "One row per set, for a spreadsheet.", onClick = { if (!ui.busy) csv.launch("gymtracker-workouts-$today.csv") })
            Hint("Progress photos are not part of the export. Before you change phones, open Progress photos and choose Share all photos.")
            Section("Import")
            Entry("Choose a file", supporting = "A GymTracker JSON backup or a CSV of workouts. You see what changes before anything is saved.", onClick = { if (!ui.busy) open.launch(arrayOf("application/json", "text/*", "application/octet-stream", "application/vnd.ms-excel")) })
            ui.error?.let { Text(it, Modifier.padding(horizontal = GUTTER, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
            Warnings(ui.warnings)
            if (ui.preview != null) Preview(ui, vm)
        }
    }
    if (ui.csv != null) Confirm("Import these workouts?", "Workouts that are already here are skipped. Exercises the library does not have are created.", "Import", { if (!ui.busy) vm.cancel() }, destructive = false) { vm.import() }
}

@Composable
private fun Warnings(warnings: List<String>) = warnings.forEach { Hint(it) }

@Composable
private fun Preview(ui: ImportUi, vm: BackupViewModel) {
    val preview = ui.preview ?: return
    var typed by rememberSaveable { mutableStateOf("") }
    Section(preview.exportedAt?.let { "Backup from ${it.toLocalDate().short()}" } ?: "In this backup")
    Segments(listOf(false, true), ui.replace, { if (it) "Replace everything" else "Merge" }, Modifier.padding(horizontal = GUTTER)) { if (!ui.busy) vm.setReplace(it) }
    Hint(
        if (ui.replace) "Deletes what is on this phone and puts the backup in its place. A safety copy is saved inside the app first."
        else "Adds what is missing. Where both have the same entry, the newer one wins.",
    )
    preview.counts.forEach { row ->
        val parts = listOfNotNull(
            row.create.takeIf { it > 0 }?.let { if (ui.replace) "$it" else "$it new" }, row.update.takeIf { it > 0 }?.let { "$it updated" }, row.unchanged.takeIf { it > 0 }?.let { "$it unchanged" },
        )
        Entry(row.label, trailing = { Text(parts.joinToString(", ").ifEmpty { "None" }, style = MaterialTheme.typography.bodyMedium) })
        Rule(GUTTER)
    }
    Warnings(preview.warnings)
    if (ui.replace) Field(typed, { typed = it }, "Type REPLACE to confirm", Modifier.padding(horizontal = GUTTER, vertical = 8.dp), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
    Row(Modifier.padding(horizontal = GUTTER, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        OutlinedButton(vm::cancel, enabled = !ui.busy, shape = MaterialTheme.shapes.small) { Text("Cancel") }
        Button({ vm.import() }, Modifier.weight(1f), enabled = !ui.busy && (!ui.replace || typed.trim() == "REPLACE"), shape = MaterialTheme.shapes.small) { Text(if (ui.replace) "Replace my data" else "Merge") }
    }
}
