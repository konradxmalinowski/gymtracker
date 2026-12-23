package com.konradmalinowski.gymtracker.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.domain.tr
import kotlinx.coroutines.launch

/** Previews [content] exactly as it will be shared: the image is what is on screen, signed with the app name. */
@Composable
fun ShareImageSheet(title: String, onDismiss: () -> Unit, onShare: (Bitmap) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    Sheet(title, onDismiss) {
        Surface(
            Modifier.padding(horizontal = GUTTER).fillMaxWidth().drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
                content()
                Text("GymTracker", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Button(
            { scope.launch { onShare(layer.toImageBitmap().asAndroidBitmap()) } },
            Modifier.fillMaxWidth().padding(GUTTER).heightIn(min = 48.dp), shape = MaterialTheme.shapes.small,
        ) { Text(tr("Share image", "Udostępnij obraz")) }
    }
}
