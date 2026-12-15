package dev.bracket.renderer

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64

private const val MAX_BYTES = 1_048_576

private fun decodeImage(assets: AssetManager, source: String): ImageBitmap? {
    val type: String
    val bytes: ByteArray
    if (source.startsWith("./")) {
        val path = source.drop(2)
        if ('\\' in path || path.split('/').any { it.isEmpty() || it == "." || it == ".." }) return null
        type = when (path.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "jpeg", "jpg" -> "image/jpeg"
            else -> return null
        }
        bytes = try {
            assets.open(path).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_BYTES) return null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } catch (_: IOException) { return null }
    } else {
        if (source.length > 4 * ((MAX_BYTES + 2) / 3) + 32) return null
        type = when (source.substringBefore(',')) {
            "data:image/png;base64" -> "image/png"
            "data:image/jpeg;base64" -> "image/jpeg"
            else -> return null
        }
        bytes = try {
            Base64.getDecoder().decode(source.substringAfter(',', ""))
        } catch (_: IllegalArgumentException) { return null }
    }

    if (bytes.size !in 1..MAX_BYTES) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outMimeType != type || bounds.outWidth !in 1..2048 || bounds.outHeight !in 1..2048) return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

@Composable internal fun HXMLImage(
    node: Element, style: Map<String, String>, modifier: Modifier, enabled: Boolean, press: (() -> Unit)?
) {
    val width = style["width"]?.toFloatOrNull()?.takeIf { it > 0 && it <= 2048 } ?: return
    val height = style["height"]?.toFloatOrNull()?.takeIf { it > 0 && it <= 2048 } ?: return
    val source = node["source"]
    val assets = LocalContext.current.assets
    val scale = when (style["resizeMode"]) {
        "contain" -> ContentScale.Fit
        "stretch" -> ContentScale.FillBounds
        else -> ContentScale.Crop
    }
    // Drop the previous bitmap immediately if a replacement changes the source.
    key(source) {
        val bitmap by produceState<ImageBitmap?>(null, assets) {
            value = withContext(Dispatchers.IO) { decodeImage(assets, source) }
        }
        Box(modifier.size(width.dp, height.dp)) {
            bitmap?.let {
                val target = if (press == null) Modifier else Modifier.clickable(
                    enabled = enabled && node["disabled"] != "true", role = Role.Button, onClick = press)
                Image(it, if (press == null) null else node["id"].ifEmpty { "Image" },
                    target.fillMaxSize(), contentScale = scale)
            }
        }
    }
}
