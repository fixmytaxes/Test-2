package de.gutscheinwallet.ui.photo

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.detail.VoucherDetailViewModel
import java.io.File

/** Originalfoto im Vollbild, mit zwei Fingern zoombar, Doppeltipp setzt zurück. */
@Composable
fun PhotoViewerScreen(container: AppContainer, id: Long, initialSide: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "detail-$id") { VoucherDetailViewModel(container.repository, id) }
    val voucher by vm.voucher.collectAsStateWithLifecycle()
    var side by remember { mutableStateOf(initialSide) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val v = voucher
    val name = if (side == "back") v?.photoBack else v?.photoFront
    val file = name?.let { File(container.photos.dir, it) }?.takeIf { it.exists() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = "Originalfoto",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(side) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale == 1f) Offset.Zero else offset + pan
                        }
                    }
                    .pointerInput(side) {
                        detectTapGestures(onDoubleTap = {
                            if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                        })
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        } else {
            Text("Kein Foto vorhanden", color = Color.White, modifier = Modifier.align(Alignment.Center))
        }
        Row(Modifier.safeDrawingPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück", tint = Color.White)
            }
            if (v?.photoFront != null && v.photoBack != null) {
                listOf("front" to "Vorderseite", "back" to "Rückseite").forEach { (key, label) ->
                    FilterChip(
                        selected = side == key,
                        onClick = { side = key; scale = 1f; offset = Offset.Zero },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color.White,
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Color.Black,
                        ),
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
        }
    }
}
