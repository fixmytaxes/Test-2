package de.gutscheinwallet.ui.crop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * Zuschneiden direkt nach der Aufnahme: Ecken und Kanten ziehen, Rahmen verschieben, um 90° drehen.
 * Zurück-Taste bzw. „Ohne Zuschneiden“ übernimmt das ganze Foto.
 */
@Composable
fun CropScreen(
    image: ImageBitmap?,
    busy: Boolean,
    onRotate: () -> Unit,
    onApply: (CropRect) -> Unit,
    onSkip: () -> Unit,
    onDiscard: () -> Unit,
) {
    // Bei jedem neuen (gedrehten) Bild wieder beim ganzen Foto beginnen
    var rect by remember(image) { mutableStateOf(CropRect.FULL) }
    BackHandler(onBack = onSkip)

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDiscard) { Icon(Icons.Outlined.Close, contentDescription = "Foto verwerfen", tint = Color.White) }
            Text("Zuschneiden", color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onSkip, enabled = !busy) { Text("Ohne Zuschneiden", color = Color.White) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
            if (image == null) {
                CircularProgressIndicator(color = Color.White)
                return@BoxWithConstraints
            }
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val scale = minOf(boxW / image.width, boxH / image.height)
            val dispW = image.width * scale
            val dispH = image.height * scale
            val tolerance = with(density) { 28.dp.toPx() }
            val geometry by rememberUpdatedState(Size(dispW, dispH))

            Box(Modifier.size(with(density) { dispW.toDp() }, with(density) { dispH.toDp() })) {
                Image(image, contentDescription = "Foto", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(image) {
                            var handle = CropHandle.NONE
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val g = geometry
                                    handle = hitTest(rect, pos.x / g.width, pos.y / g.height, tolerance / g.width, tolerance / g.height)
                                },
                                onDragEnd = { handle = CropHandle.NONE },
                            ) { change, drag ->
                                change.consume()
                                val g = geometry
                                rect = rect.drag(handle, drag.x / g.width, drag.y / g.height)
                            }
                        },
                ) {
                    val l = rect.left * size.width
                    val t = rect.top * size.height
                    val r = rect.right * size.width
                    val b = rect.bottom * size.height
                    val dim = Color.Black.copy(alpha = 0.55f)
                    // abgedunkelter Bereich außerhalb des Rahmens
                    drawRect(dim, Offset.Zero, Size(size.width, t))
                    drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                    drawRect(dim, Offset(0f, t), Size(l, b - t))
                    drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
                    // Drittel-Hilfslinien
                    val grid = Color.White.copy(alpha = 0.35f)
                    for (i in 1..2) {
                        val x = l + (r - l) * i / 3f
                        val y = t + (b - t) * i / 3f
                        drawLine(grid, Offset(x, t), Offset(x, b), strokeWidth = 1.dp.toPx())
                        drawLine(grid, Offset(l, y), Offset(r, y), strokeWidth = 1.dp.toPx())
                    }
                    drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
                    // Eckgriffe
                    val len = 22.dp.toPx()
                    val w = 4.dp.toPx()
                    listOf(Offset(l, t) to Offset(1f, 1f), Offset(r, t) to Offset(-1f, 1f),
                        Offset(l, b) to Offset(1f, -1f), Offset(r, b) to Offset(-1f, -1f)).forEach { (p, d) ->
                        drawLine(Color.White, p, Offset(p.x + d.x * len, p.y), strokeWidth = w)
                        drawLine(Color.White, p, Offset(p.x, p.y + d.y * len), strokeWidth = w)
                    }
                }
            }
            if (busy) CircularProgressIndicator(color = Color.White)
        }
        Text(
            "Ecken oder Kanten ziehen, um den Gutschein auszuschneiden. Den Rahmen in der Mitte verschieben.",
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onRotate, enabled = !busy) {
                Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = "Um 90° drehen", tint = Color.White)
            }
            IconButton(onClick = { rect = CropRect.FULL }, enabled = !busy) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = "Zurücksetzen", tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = { onApply(rect) }, enabled = !busy && image != null) {
                Icon(Icons.Outlined.Crop, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Übernehmen")
            }
        }
    }
}
