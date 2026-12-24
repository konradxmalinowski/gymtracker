package com.konradmalinowski.gymtracker.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.konradmalinowski.gymtracker.data.transfer.AutoBackup
import com.konradmalinowski.gymtracker.data.transfer.Bundle
import com.konradmalinowski.gymtracker.data.transfer.CsvFile
import com.konradmalinowski.gymtracker.data.transfer.ImportFile
import com.konradmalinowski.gymtracker.data.transfer.ImportPreview
import com.konradmalinowski.gymtracker.data.transfer.InvalidBackupException
import com.konradmalinowski.gymtracker.data.transfer.TransferRepository
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.toLocalDate
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.notifications.ReminderScheduler
import com.konradmalinowski.gymtracker.ui.Messenger
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Rule
import com.konradmalinowski.gymtracker.ui.components.Section
import com.konradmalinowski.gymtracker.ui.components.Segments
import com.konradmalinowski.gymtracker.ui.components.SwitchEntry
import com.konradmalinowski.gymtracker.ui.components.plusBottom
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the import section shows. The parsed file stays here, it is too large for saved state. */
data class ImportUi(val busy: Boolean = false, val error: String? = null, val bundle: Bundle? = null, val replace: Boolean = false, val preview: ImportPreview? = null, val csv: ImportFile.Csv? = null, val warnings: List<String> = emptyList(), val done: String? = null)

enum class ExportKind { ZIP, JSON, CSV }

@HiltViewModel
class BackupViewModel @Inject constructor(private val transfer: TransferRepository, private val auto: AutoBackup, private val reminders: ReminderScheduler, private val messenger: Messenger) : ViewModel() {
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
                state.value = ImportUi(error = tr("That did not work. Nothing was changed.", "Nie udało się. Nic nie zostało zmienione.") + tr(" Reason: ", " Powód: ") + (e.message ?: e.javaClass.simpleName).take(200))
                throw e
            }
        }
    }

    fun export(uri: Uri, kind: ExportKind) = work {
        when (kind) {
            ExportKind.ZIP -> transfer.writeZip(uri)
            ExportKind.JSON -> transfer.write(uri, transfer.exportJson())
            ExportKind.CSV -> transfer.write(uri, transfer.exportCsv())
        }
        messenger.show(tr("Export saved", "Eksport zapisany"))
        ImportUi()
    }

    fun open(uri: Uri) = work {
        when (val file = transfer.open(uri)) {
            is ImportFile.Backup -> ImportUi(bundle = file.bundle, preview = transfer.preview(file.bundle, false))
            is ImportFile.Csv -> ImportUi(csv = file)
        }
    }

    /** The first copy is made at once, so a folder that cannot be written to shows up now and not in a week. */
    fun startAuto(folder: Uri) = work {
        auto.setFolder(folder)
        messenger.show(if (auto.run()) tr("Weekly backup is on, first copy saved", "Cotygodniowa kopia włączona, pierwsza zapisana") else tr("The copy could not be saved in this folder", "Nie udało się zapisać kopii w tym folderze"))
        ImportUi()
    }

    fun backUpNow() = work {
        messenger.show(if (auto.run()) tr("Copy saved", "Kopia zapisana") else tr("The copy could not be saved in this folder", "Nie udało się zapisać kopii w tym folderze"))
        ImportUi()
    }

    fun stopAuto() = messenger.run { auto.setFolder(null) }

    fun setReplace(replace: Boolean) {
        val bundle = state.value.bundle ?: return
        work { ImportUi(bundle = bundle, replace = replace, preview = transfer.preview(bundle, replace)) }
    }

    /** [unit] counts only when the file names none. */
    fun import(unit: WeightUnit = WeightUnit.KG) {
        val current = state.value
        work {
            var done: String? = null
            val warnings = when {
                current.bundle != null -> transfer.import(current.bundle, current.replace).also { done = summary(current.preview) }
                current.csv != null -> {
                    val added = transfer.importCsv(current.csv.text, unit)
                    done = if (added == 0) tr("Nothing new, these workouts are already here.", "Nic nowego, te treningi już tu są.") else tr("Imported ${count(added, Noun.WORKOUT)}.", "Zaimportowano ${count(added, Noun.WORKOUT)}.")
                    emptyList()
                }
                else -> emptyList()
            }
            reminders.rescheduleAll()
            done?.let { messenger.show(it) }
            ImportUi(warnings = warnings, done = done)
        }
    }

    /** A merge that adds nothing looks like a failure unless it says so. */
    private fun summary(preview: ImportPreview?): String {
        val changed = preview?.counts.orEmpty().filter { it.create + it.update > 0 }
        if (changed.isEmpty()) return tr("Import finished. Everything in this file was already on the phone.", "Import zakończony. Wszystko z tego pliku było już w telefonie.")
        return tr("Import finished. ", "Import zakończony. ") + changed.joinToString(", ") { "${it.label}: ${it.create + it.update}" } + "."
    }

    fun cancel() {
        transfer.forgetOpened()
        state.value = ImportUi()
    }
}

@Composable
fun BackupScreen(vm: BackupViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val settings = LocalSettings.current
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let { uri -> vm.export(uri, ExportKind.ZIP) } }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::startAuto) }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { uri -> vm.export(uri, ExportKind.JSON) } }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { uri -> vm.export(uri, ExportKind.CSV) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::open) }
    Page(tr("Backup and import", "Kopia i import"), onBack) { padding ->
        val scroll = rememberScrollState()
        var importTop by remember { mutableIntStateOf(0) }
        // The answer to a chosen file appears below the last row, often off screen.
        LaunchedEffect(ui.preview != null, ui.error, ui.done) { if (ui.preview != null || ui.error != null || ui.done != null) scroll.animateScrollTo(importTop) }
        Column(Modifier.verticalScroll(scroll).padding(padding.plusBottom())) {
            if (ui.busy) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = tr("Working", "Trwa przetwarzanie") })
            Section(tr("Weekly backup", "Cotygodniowa kopia"), divided = false)
            SwitchEntry(
                tr("Save a full copy every week", "Zapisuj pełną kopię co tydzień"), settings.backupFolder != null,
                tr("In a folder you choose, photos included. The eight newest copies are kept.", "W wybranym folderze, razem ze zdjęciami. Zostaje osiem najnowszych kopii."), enabled = !ui.busy,
            ) { if (it) folder.launch(null) else vm.stopAuto() }
            if (settings.backupFolder != null) {
                if (settings.backupFailed) Text(
                    tr("The last copy could not be saved. Choose the folder again.", "Ostatniej kopii nie udało się zapisać. Wybierz folder jeszcze raz."),
                    Modifier.padding(horizontal = GUTTER, vertical = 8.dp), color = MaterialTheme.colorScheme.error,
                )
                Entry(tr("Change folder", "Zmień folder"), supporting = settings.backupFolder.toUri().lastPathSegment?.substringAfter(':')?.ifEmpty { null }, onClick = { if (!ui.busy) folder.launch(null) })
                Rule(GUTTER)
                Entry(tr("Back up now", "Zapisz kopię teraz"), supporting = settings.backupLast?.let { tr("Last copy: ${it.short()}", "Ostatnia kopia: ${it.short()}") }, onClick = { if (!ui.busy) vm.backUpNow() })
            }
            Section(tr("Export", "Eksport"))
            Entry(tr("Full backup (ZIP)", "Pełna kopia (ZIP)"), supporting = tr("Everything, photos included. Use it to move to another phone.", "Wszystko razem ze zdjęciami. Użyj jej, aby przenieść się na inny telefon."), onClick = { if (!ui.busy) zip.launch("gymtracker-$today.zip") })
            Rule(GUTTER)
            Entry(tr("Data only (JSON)", "Same dane (JSON)"), supporting = tr("A small text file with everything except photos.", "Mały plik tekstowy, wszystko oprócz zdjęć."), onClick = { if (!ui.busy) json.launch("gymtracker-$today.json") })
            Rule(GUTTER)
            Entry(tr("Workouts (CSV)", "Treningi (CSV)"), supporting = tr("One row per set, for a spreadsheet.", "Jeden wiersz na serię, do arkusza kalkulacyjnego."), onClick = { if (!ui.busy) csv.launch("gymtracker-workouts-$today.csv") })
            Box(Modifier.onGloballyPositioned { importTop = it.positionInParent().y.toInt() }) { Section(tr("Import", "Import")) }
            Entry(tr("Choose a file", "Wybierz plik"), supporting = tr("A GymTracker backup (ZIP or JSON), or workouts from Strong, Hevy or a spreadsheet (CSV). Nothing is saved until you confirm.", "Kopia GymTrackera (ZIP lub JSON) albo treningi ze Strong, Hevy lub arkusza (CSV). Nic się nie zapisze bez Twojej zgody."), onClick = { if (!ui.busy) open.launch(arrayOf("*/*")) })
            ui.error?.let { Text(it, Modifier.padding(horizontal = GUTTER, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
            ui.done?.let { Text(it, Modifier.padding(horizontal = GUTTER, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
            Warnings(ui.warnings)
            if (ui.preview != null) Preview(ui, vm)
        }
    }
    ui.csv?.let { CsvDialog(it.file, settings.weightUnit, { if (!ui.busy) vm.cancel() }, vm::import) }
}

@Composable
private fun CsvDialog(file: CsvFile, ownUnit: WeightUnit, onDismiss: () -> Unit, onImport: (WeightUnit) -> Unit) {
    var unit by rememberSaveable { mutableStateOf(ownUnit) }
    val days = remember(file) { file.workouts.mapNotNull { runCatching { LocalDate.parse(it.rows.first()["date"]) }.getOrNull() } }
    val first = days.minOrNull()?.short()
    val last = days.maxOrNull()?.short()
    val found = count(file.workouts.size, Noun.WORKOUT) + when (first) {
        null -> ""
        last -> ", $first"
        else -> tr(", $first to $last", ", od $first do $last")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Import these workouts?", "Zaimportować te treningi?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text("${file.source.label}: $found.")
                Text(tr("Workouts that are already here are skipped. Exercises the library does not have are created.", "Treningi, które już tu są, zostaną pominięte. Brakujące ćwiczenia zostaną utworzone."))
                if (file.unitMissing) {
                    Text(tr("The file does not say which unit its weights are in. Pick the one you used there:", "Plik nie podaje jednostki ciężaru. Wybierz tę, której tam używasz:"))
                    Segments(WeightUnit.entries, unit, { it.label }) { unit = it }
                }
            }
        },
        confirmButton = { TextButton({ onImport(unit) }) { Text(tr("Import", "Importuj")) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("Cancel", "Anuluj")) } },
    )
}

@Composable
private fun Warnings(warnings: List<String>) = warnings.forEach { Hint(it) }

@Composable
private fun Preview(ui: ImportUi, vm: BackupViewModel) {
    val preview = ui.preview ?: return
    var typed by rememberSaveable { mutableStateOf("") }
    Section(preview.exportedAt?.let { tr("Backup from ${it.toLocalDate().short()}", "Kopia z ${it.toLocalDate().short()}") } ?: tr("In this backup", "W tej kopii"))
    Segments(listOf(false, true), ui.replace, { if (it) tr("Replace everything", "Zastąp wszystko") else tr("Merge", "Połącz") }, Modifier.padding(horizontal = GUTTER)) { if (!ui.busy) vm.setReplace(it) }
    Hint(
        if (ui.replace) tr("Deletes what is on this phone and puts the backup in its place. A safety copy is saved inside the app first.", "Usuwa dane z tego telefonu i wstawia te z kopii. Najpierw w aplikacji zapisze się kopia bezpieczeństwa.")
        else tr("Adds what is missing. Where both have the same entry, the newer one wins.", "Dodaje to, czego brakuje. Gdy wpis jest w obu miejscach, wygrywa nowszy."),
    )
    preview.counts.forEach { row ->
        val parts = listOfNotNull(
            row.create.takeIf { it > 0 }?.let { if (ui.replace) "$it" else tr("$it new", "nowe: $it") }, row.update.takeIf { it > 0 }?.let { tr("$it updated", "zaktualizowane: $it") }, row.unchanged.takeIf { it > 0 }?.let { tr("$it unchanged", "bez zmian: $it") },
        )
        Entry(row.label, trailing = { Text(parts.joinToString(", ").ifEmpty { tr("None", "Brak") }, style = MaterialTheme.typography.bodyMedium) })
        Rule(GUTTER)
    }
    Warnings(preview.warnings)
    if (ui.replace) Field(typed, { typed = it }, tr("Type REPLACE to confirm", "Wpisz REPLACE, aby potwierdzić"), Modifier.padding(horizontal = GUTTER, vertical = 8.dp), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
    Row(Modifier.padding(horizontal = GUTTER, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        OutlinedButton(vm::cancel, enabled = !ui.busy, shape = MaterialTheme.shapes.small) { Text(tr("Cancel", "Anuluj")) }
        Button({ vm.import() }, Modifier.weight(1f), enabled = !ui.busy && (!ui.replace || typed.trim() == "REPLACE"), shape = MaterialTheme.shapes.small) { Text(if (ui.replace) tr("Replace my data", "Zastąp moje dane") else tr("Merge", "Połącz")) }
    }
}
