package dev.bracket.controls

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

@Composable
internal fun ImageCropDialog(
    source: Bitmap,
    shape: String,
    cropLabel: String,
    cancelLabel: String,
    useLabel: String,
    onCancel: () -> Unit,
    onConfirm: (Bitmap) -> Unit
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(android.util.SizeF(1f, 1f)) }
    val ratio = if (shape == "square") 1f else source.width.toFloat() / source.height
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(cropLabel.ifEmpty { "Crop image" }) },
        text = {
            Canvas(
                Modifier.fillMaxWidth().aspectRatio(ratio).clipToBounds()
                    .pointerInput(source) {
                        detectTransformGestures { _, delta, scale, _ ->
                            zoom = (zoom * scale).coerceIn(1f, 8f)
                            pan += delta
                        }
                    }
            ) {
                viewport = android.util.SizeF(size.width, size.height)
                val base = max(size.width / source.width, size.height / source.height)
                val scale = base * zoom
                val w = source.width * scale
                val h = source.height * scale
                val maxX = max(0f, (w - size.width) / 2)
                val maxY = max(0f, (h - size.height) / 2)
                pan = Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
                drawIntoCanvas {
                    val left = (size.width - w) / 2 + pan.x
                    val top = (size.height - h) / 2 + pan.y
                    it.nativeCanvas.drawBitmap(source, null,
                        android.graphics.RectF(left, top, left + w, top + h), null)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                cropBitmap(source, viewport, zoom, pan, ratio)?.let(onConfirm)
            }) { Text(useLabel.ifEmpty { "Use image" }) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(cancelLabel.ifEmpty { "Cancel" }) } }
    )
}

private fun cropBitmap(source: Bitmap, viewport: android.util.SizeF, zoom: Float, pan: Offset, ratio: Float): Bitmap? =
    runCatching {
        val vw = viewport.width.coerceAtLeast(1f)
        val vh = viewport.height.coerceAtLeast(1f)
        val scale = max(vw / source.width, vh / source.height) * zoom
        val left = ((vw - source.width * scale) / 2 + pan.x)
        val top = ((vh - source.height * scale) / 2 + pan.y)
        val x = ((-left / scale).toInt()).coerceIn(0, source.width - 1)
        val y = ((-top / scale).toInt()).coerceIn(0, source.height - 1)
        val width = min((vw / scale).toInt(), source.width - x).coerceAtLeast(1)
        val height = min((vh / scale).toInt(), source.height - y).coerceAtLeast(1)
        val aspect = width.toFloat() / height
        val finalWidth: Int
        val finalHeight: Int
        if (aspect > ratio) { finalHeight = height; finalWidth = (height * ratio).toInt().coerceAtLeast(1) }
        else { finalWidth = width; finalHeight = (width / ratio).toInt().coerceAtLeast(1) }
        Bitmap.createBitmap(source, x + (width - finalWidth) / 2, y + (height - finalHeight) / 2, finalWidth, finalHeight)
    }.getOrNull()
