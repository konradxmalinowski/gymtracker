package com.konradmalinowski.gymtracker.ui.progress

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.konradmalinowski.gymtracker.data.db.PhotoEntity
import com.konradmalinowski.gymtracker.domain.Metric
import com.konradmalinowski.gymtracker.domain.Noun
import com.konradmalinowski.gymtracker.domain.POSES
import com.konradmalinowski.gymtracker.domain.count
import com.konradmalinowski.gymtracker.domain.monthAndYear
import com.konradmalinowski.gymtracker.domain.relative
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Chips
import com.konradmalinowski.gymtracker.ui.components.DateDialog
import com.konradmalinowski.gymtracker.ui.components.Empty
import com.konradmalinowski.gymtracker.ui.components.Entry
import com.konradmalinowski.gymtracker.ui.components.Field
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Loading
import com.konradmalinowski.gymtracker.ui.components.MenuAction
import com.konradmalinowski.gymtracker.ui.components.OverflowMenu
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.components.Sheet
import com.konradmalinowski.gymtracker.ui.theme.LocalSettings
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private fun PhotoEntity.date() = LocalDate.parse(localDate)

private fun Context.sharePhotos(uris: List<Uri>) {
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    startActivity(Intent.createChooser(send, if (uris.size == 1) tr("Share photo", "Udostępnij zdjęcie") else tr("Share photos", "Udostępnij zdjęcia")))
}

private fun PhotoEntity.poseLabel() = POSES[pose] ?: tr("Other", "Inna")

@Composable
fun PhotosScreen(vm: PhotosViewModel, onBack: () -> Unit, openPhoto: (String) -> Unit, onCompare: (String, String) -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var pose by rememberSaveable { mutableStateOf<String?>(null) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    var first by rememberSaveable { mutableStateOf<String?>(null) }
    fun stop() {
        comparing = false
        first = null
    }
    BackHandler(comparing) { stop() }
    Page(
        if (comparing) (if (first == null) tr("Pick the first photo", "Wybierz pierwsze zdjęcie") else tr("Pick the second photo", "Wybierz drugie zdjęcie")) else tr("Progress photos", "Zdjęcia postępów"),
        { if (comparing) stop() else onBack() }, maxWidth = 1100.dp,
        actions = {
            if (comparing) TextButton({ stop() }) { Text(tr("Cancel", "Anuluj")) }
            else {
                if ((state?.photos?.size ?: 0) > 1) TextButton({ comparing = true }) { Text(tr("Compare", "Porównaj")) }
                IconButton({ adding = true }) { Icon(Icons.Outlined.AddAPhoto, tr("Add photos", "Dodaj zdjęcia")) }
                state?.photos?.takeIf { it.isNotEmpty() }?.let { all ->
                    OverflowMenu(listOf(MenuAction(tr("Share all photos", "Udostępnij wszystkie zdjęcia")) { context.sharePhotos(all.map { vm.shareable(it.fileName) }) }))
                }
            }
        },
    ) { padding ->
        val photos = state?.photos ?: return@Page Loading()
        if (photos.isEmpty()) {
            return@Page Empty(tr("No photos yet", "Nie masz jeszcze zdjęć"), tr("Same place, same light, every few weeks. Photos stay in the app and do not show up in your gallery.", "To samo miejsce, to samo światło, co kilka tygodni. Zdjęcia zostają w aplikacji i nie pojawiają się w galerii."), Modifier.padding(padding)) {
                Button({ adding = true }, shape = MaterialTheme.shapes.small) { Text(tr("Add photos", "Dodaj zdjęcia")) }
            }
        }
        val present = photos.map { it.pose }.distinct()
        val shown = photos.filter { pose == null || it.pose == pose }
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp), contentPadding = PaddingValues(GUTTER, padding.calculateTopPadding(), GUTTER, padding.calculateBottomPadding() + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (present.size > 1) {
                item(key = "poses", span = { GridItemSpan(maxLineSpan) }) {
                    Chips(POSES.keys.filter { it in present }, { it == pose }, { POSES.getValue(it) }) { pose = if (pose == it) null else it }
                }
            }
            shown.groupBy { it.date().withDayOfMonth(1) }.forEach { (month, group) ->
                item(key = "month-$month", span = { GridItemSpan(maxLineSpan) }) {
                    Text(month.monthAndYear(), Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                }
                items(group, key = { it.id }) { photo ->
                    val picked = photo.id == first
                    AsyncImage(
                        vm.file(photo.thumbName), "${photo.poseLabel()}, ${photo.date().short()}",
                        Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.extraSmall)
                            .then(if (picked) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall) else Modifier)
                            .clickable {
                                val other = first
                                when {
                                    !comparing -> openPhoto(photo.id)
                                    other == null || other == photo.id -> first = if (picked) null else photo.id
                                    else -> {
                                        stop()
                                        onCompare(other, photo.id)
                                    }
                                }
                            }.semantics { selected = picked },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
    if (adding) AddPhotoSheet(vm) { adding = false }
}

@Composable
private fun AddPhotoSheet(vm: PhotosViewModel, onDismiss: () -> Unit) {
    var pose by rememberSaveable { mutableStateOf("front") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf<Uri?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) {
            vm.add(uris, pose, date)
            onDismiss()
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = target
        if (taken && uri != null) {
            vm.add(listOf(uri), pose, date)
            onDismiss()
        }
    }
    val hasCamera = LocalContext.current.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    Sheet(tr("Add photos", "Dodaj zdjęcia"), onDismiss) {
        Chips(POSES.keys.toList(), { it == pose }, { POSES.getValue(it) }, Modifier.padding(horizontal = GUTTER)) { pose = it }
        Entry(tr("Date", "Data"), onClick = { picking = true }, trailing = { Text(date.relative(), style = MaterialTheme.typography.bodyLarge) })
        Column(Modifier.padding(horizontal = GUTTER, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            if (hasCamera) {
                Button({
                    val uri = vm.cameraTarget()
                    target = uri
                    runCatching { camera.launch(uri) }
                }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.small) { Text(tr("Take a photo", "Zrób zdjęcie")) }
            }
            OutlinedButton(
                { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.small,
            ) { Text(tr("Choose from gallery", "Wybierz z galerii")) }
        }
        Hint(tr("You can pick several at once. They all get the pose and date above.", "Możesz wybrać kilka naraz. Wszystkie dostaną ujęcie i datę ustawione wyżej."))
    }
    if (picking) DateDialog(date, { picking = false }) { date = it }
}

@Composable
fun PhotoScreen(vm: PhotosViewModel, photoId: String, onBack: () -> Unit) {
    val ui = vm.ui.collectAsStateWithLifecycle().value ?: return Page(tr("Photo", "Zdjęcie"), onBack) { Loading() }
    val photo = ui.photos.firstOrNull { it.id == photoId } ?: return Page(tr("Photo", "Zdjęcie"), onBack) { Empty(tr("Photo not found", "Nie znaleziono zdjęcia"), tr("It may have been deleted.", "Mogło zostać usunięte.")) }
    val settings = LocalSettings.current
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Page(
        photo.poseLabel(), onBack, maxWidth = 1100.dp,
        subtitle = listOfNotNull(photo.date().short(), ui.weightNear(photo.date())?.let(settings.weightUnit::format)).joinToString(", "),
        actions = {
            IconButton({ context.sharePhotos(listOf(vm.shareable(photo.fileName))) }) { Icon(Icons.Outlined.Share, tr("Share photo", "Udostępnij zdjęcie")) }
            IconButton({ editing = true }) { Icon(Icons.Outlined.Edit, tr("Edit details", "Edytuj szczegóły")) }
            IconButton({ vm.delete(photo.id, onBack) }) { Icon(Icons.Outlined.Delete, tr("Delete photo", "Usuń zdjęcie")) }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            val zoom = rememberTransformableState { change, pan, _ ->
                scale = (scale * change).coerceIn(1f, 5f)
                offset = if (scale == 1f) Offset.Zero else offset + pan * scale
            }
            AsyncImage(
                vm.file(photo.fileName), tr("${photo.poseLabel()} photo, ${photo.date().short()}", "Zdjęcie: ${photo.poseLabel().lowercase()}, ${photo.date().short()}"),
                Modifier.weight(1f).fillMaxWidth().clipToBounds()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale > 1f) 1f else 2.5f
                            offset = Offset.Zero
                        })
                    }
                    .transformable(zoom)
                    .graphicsLayer {
                        val x = size.width * (scale - 1) / 2
                        val y = size.height * (scale - 1) / 2
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x.coerceIn(-x, x)
                        translationY = offset.y.coerceIn(-y, y)
                    },
                contentScale = ContentScale.Fit,
            )
            photo.note?.let { Text(it, Modifier.padding(GUTTER), style = MaterialTheme.typography.bodyLarge) }
        }
    }
    if (editing) EditPhotoSheet(photo, { editing = false }) { pose, date, note -> vm.edit(photo.id, pose, date, note) }
}

@Composable
private fun EditPhotoSheet(photo: PhotoEntity, onDismiss: () -> Unit, onSave: (String, LocalDate, String) -> Unit) {
    var pose by rememberSaveable { mutableStateOf(photo.pose) }
    var date by rememberSaveable { mutableStateOf(photo.date()) }
    var note by rememberSaveable { mutableStateOf(photo.note.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    Sheet(tr("Edit details", "Edytuj szczegóły"), onDismiss) {
        Chips(POSES.keys.toList(), { it == pose }, { POSES.getValue(it) }, Modifier.padding(horizontal = GUTTER)) { pose = it }
        Entry(tr("Date", "Data"), onClick = { picking = true }, trailing = { Text(date.relative(), style = MaterialTheme.typography.bodyLarge) })
        Field(note, { note = it }, tr("Note (optional)", "Notatka (opcjonalnie)"), Modifier.padding(horizontal = GUTTER, vertical = 4.dp))
        Button({
            onSave(pose, date, note)
            onDismiss()
        }, Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 8.dp).heightIn(min = 48.dp), shape = MaterialTheme.shapes.small) { Text(tr("Save", "Zapisz")) }
    }
    if (picking) DateDialog(date, { picking = false }) { date = it }
}

@Composable
fun CompareScreen(vm: PhotosViewModel, firstId: String, secondId: String, onBack: () -> Unit) {
    val ui = vm.ui.collectAsStateWithLifecycle().value ?: return Page(tr("Compare", "Porównaj"), onBack) { Loading() }
    val pair = listOfNotNull(ui.photos.firstOrNull { it.id == firstId }, ui.photos.firstOrNull { it.id == secondId }).sortedBy { it.takenAt }
    if (pair.size < 2) return Page(tr("Compare", "Porównaj"), onBack) { Empty(tr("Photo not found", "Nie znaleziono zdjęcia"), tr("One of the two photos was deleted.", "Jedno z tych zdjęć zostało usunięte.")) }
    val unit = LocalSettings.current.weightUnit
    val weights = pair.map { ui.weightNear(it.date()) }
    val days = ChronoUnit.DAYS.between(pair[0].date(), pair[1].date()).toInt()
    val before = weights[0]
    val after = weights[1]
    val difference = if (before != null && after != null) Metric.BODY_WEIGHT.change(after - before, unit, LocalSettings.current.lengthUnit) else null
    Page(tr("Compare", "Porównaj"), onBack, subtitle = listOfNotNull(if (days == 0) tr("Same day", "Ten sam dzień") else tr("${count(days, Noun.DAY)} apart", "Odstęp: ${count(days, Noun.DAY)}"), difference).joinToString(", "), maxWidth = 1100.dp) { padding ->
        Row(Modifier.padding(padding).padding(horizontal = 4.dp).fillMaxSize(), Arrangement.spacedBy(4.dp)) {
            pair.forEachIndexed { i, photo ->
                Column(Modifier.weight(1f)) {
                    AsyncImage(vm.file(photo.fileName), tr("${photo.poseLabel()} photo, ${photo.date().short()}", "Zdjęcie: ${photo.poseLabel().lowercase()}, ${photo.date().short()}"), Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                    Text(photo.date().short(), Modifier.padding(start = 12.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
                    Text(weights[i]?.let(unit::format) ?: tr("No weight logged", "Brak zapisanej masy"), Modifier.padding(start = 12.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
