package com.konradmalinowski.gymtracker.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.konradmalinowski.gymtracker.data.repo.imageUri
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import kotlinx.coroutines.delay

val GUTTER = 16.dp

/** Shared page frame. Content is capped at a readable width and centred on tablets. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    subtitle: String? = null,
    bottomBar: @Composable () -> Unit = {},
    maxWidth: Dp = 760.dp,
    content: @Composable (PaddingValues) -> Unit,
) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.imePadding().nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                        if (subtitle != null) {
                            Text(
                                subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Wstecz")) }
                },
                actions = actions,
                scrollBehavior = scroll,
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = maxWidth).fillMaxSize()) { content(padding) }
        }
    }
}

fun PaddingValues.plusBottom(extra: Dp = 24.dp) =
    PaddingValues(top = calculateTopPadding(), bottom = calculateBottomPadding() + extra)

/** Data comes from local storage, so the spinner only shows when a read is unusually slow. */
@Composable
fun Loading() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        visible = true
    }
    if (visible) Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun Rule(inset: Dp = 0.dp) = HorizontalDivider(Modifier.padding(start = inset), color = MaterialTheme.colorScheme.outlineVariant)

/** Starts a part of the page. [divided] is off for the first one, which has nothing above it to be told apart from. */
@Composable
fun Section(text: String, modifier: Modifier = Modifier, divided: Boolean = true, trailing: @Composable () -> Unit = {}) = Column(modifier.padding(top = if (divided) 20.dp else 0.dp)) {
    if (divided) Rule()
    Row(
        Modifier.fillMaxWidth().padding(start = GUTTER, end = 8.dp, top = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        trailing()
    }
}

/** The app's standard list row: text on the left, one value or control on the right. */
@Composable
fun Entry(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    titleColor: Color = Color.Unspecified,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = GUTTER, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!supporting.isNullOrEmpty()) {
                Text(
                    supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SwitchEntry(title: String, checked: Boolean, supporting: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .toggle(checked, enabled, Role.Switch, onChange)
        .heightIn(min = 56.dp)
        .padding(horizontal = GUTTER, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked, null, enabled = enabled)
}

/** [context] says what the number is measured against, usually the period before. */
@Composable
fun Figure(value: String, label: String, modifier: Modifier = Modifier, context: String? = null) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(value, style = Numerals.large, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(label, style = MaterialTheme.typography.bodyMedium)
    if (context != null) Text(context, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(horizontal = GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) = Column(
    modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 32.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (action != null) Box(Modifier.padding(top = 8.dp)) { action() }
}

@Composable
fun ExerciseThumb(images: String, name: String, size: Dp = 48.dp) {
    val uri = remember(images) { imageUri(images) }
    Surface(Modifier.size(size), shape = MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        if (uri != null) AsyncImage(uri, null, contentScale = ContentScale.Crop)
        else Box(Modifier.clearAndSetSemantics {}, Alignment.Center) {
            Text(initials(name), style = if (size < 56.dp) Numerals.body else Numerals.medium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** First letters of the first two words that are not in brackets. Most of the library has no photo, and these tell rows apart. */
internal fun initials(name: String): String =
    name.substringBefore('(').split(' ', '-', '/').filter { it.firstOrNull()?.isLetterOrDigit() == true }.take(2).joinToString("") { it.take(1).uppercase() }

/** The one raised block on a screen, holding its focal point. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth().padding(horizontal = GUTTER), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(vertical = 12.dp), content = content)
    }

class MenuAction(val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

@Composable
fun OverflowMenu(actions: List<MenuAction>, description: String = tr("More options", "Więcej opcji")) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Outlined.MoreVert, description) }
        DropdownMenu(open, { open = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label, color = if (action.destructive) MaterialTheme.colorScheme.error else LocalContentColor.current) },
                    onClick = {
                        open = false
                        action.onClick()
                    },
                )
            }
        }
    }
}

@Composable
fun Confirm(title: String, body: String, confirm: String, onDismiss: () -> Unit, dismiss: String = tr("Cancel", "Anuluj"), destructive: Boolean = true, onConfirm: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton({
                onDismiss()
                onConfirm()
            }) { Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        },
        dismissButton = { TextButton(onDismiss) { Text(dismiss) } },
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String?, onDismiss: () -> Unit, scrollable: Boolean = true, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    Column((if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(bottom = 16.dp)) {
        if (title != null) {
            Text(
                title,
                Modifier.padding(horizontal = GUTTER).padding(bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
        }
        content()
    }
}

/** Falls back to wrapping chips when the font is too large for every label to fit in its segment. */
@Composable
fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) =
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.labelLarge
        val widest = with(LocalDensity.current) { options.maxOf { measurer.measure(label(it), style, maxLines = 1).size.width }.toDp() }
        if (widest + 26.dp > maxWidth / options.size) {
            Chips(options, { it == selected }, label, onClick = onSelect)
        } else {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option == selected,
                        onClick = { onSelect(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size, MaterialTheme.shapes.small),
                        icon = {},
                    ) { Text(label(option), maxLines = 1) }
                }
            }
        }
    }

@Composable
fun Swatch(color: Color, size: Dp = 12.dp) = Surface(Modifier.size(size).clip(MaterialTheme.shapes.extraSmall), color = color) {}

@Composable
fun Tint(color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides color, content = content)

/** Opens the system share sheet for one file of this app. */
fun Context.shareFile(uri: Uri, type: String) {
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(send, null))
}
