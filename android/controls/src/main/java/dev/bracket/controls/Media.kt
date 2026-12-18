package dev.bracket.controls

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaPlayer
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import dev.bracket.renderer.Registry
import dev.bracket.renderer.Element
import dev.bracket.renderer.RenderContext
import java.io.ByteArrayInputStream
import java.net.CookieHandler
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun safeAsset(name: String, extension: String): String? {
    val pattern = Regex("[A-Za-z0-9_-]+\\.$extension")
    return name.takeIf { pattern.matches(it) }
}

internal fun Registry.installMedia(allowedImageHosts: Set<String>) {
    element(CONTROLS, "video") { node ->
        val context = LocalContext.current
        val source = node["source"].ifEmpty { "sample.mp4" }
        var player by remember(source) { mutableStateOf<MediaPlayer?>(null) }
        var playing by remember(source) { mutableStateOf(false) }
        var surface by remember { mutableStateOf<android.view.Surface?>(null) }
        DisposableEffect(source, surface) {
            val name = safeAsset(source, "mp4")
            if (name != null && surface != null) {
                player = runCatching {
                    context.assets.openFd(name).use { fd ->
                        MediaPlayer().apply {
                            setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                            setSurface(surface)
                            setOnCompletionListener { playing = false }
                            prepare()
                            seekTo(0)
                        }
                    }
                }.getOrNull()
            } else player = null
            onDispose {
                player?.let { it.setSurface(null); it.release() }
                player = null
                playing = false
            }
        }
        Column {
            AndroidView(factory = { viewContext ->
                TextureView(viewContext).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(texture: android.graphics.SurfaceTexture, width: Int, height: Int) {
                            surface = android.view.Surface(texture)
                        }
                        override fun onSurfaceTextureSizeChanged(texture: android.graphics.SurfaceTexture, width: Int, height: Int) = Unit
                         override fun onSurfaceTextureDestroyed(texture: android.graphics.SurfaceTexture): Boolean {
                            surface?.release()
                            surface = null
                            return true
                        }
                        override fun onSurfaceTextureUpdated(texture: android.graphics.SurfaceTexture) = Unit
                    }
                    if (isAvailable) surface = android.view.Surface(surfaceTexture)
                }
            },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9))
            Button(enabled = enabled && player != null, onClick = {
                player?.let {
                    if (it.isPlaying) { it.pause(); playing = false }
                    else { if (it.currentPosition >= it.duration) it.seekTo(0); it.start(); playing = true }
                }
            }) { Text(if (playing) "Pause video" else "Play video") }
        }
    }
    element(CONTROLS, "audio") { node ->
        val context = LocalContext.current
        val source = node["source"].ifEmpty { "sample.wav" }
        var playing by remember(source) { mutableStateOf(false) }
        val player = remember(source) {
            safeAsset(source, "wav")?.let { name ->
                runCatching {
                    context.assets.openFd(name).use { fd ->
                        MediaPlayer().apply {
                            setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                            setOnCompletionListener { playing = false }
                            prepare()
                        }
                    }
                }.getOrNull()
            }
        }
        DisposableEffect(player) { onDispose { player?.release(); playing = false } }
        Button(enabled = enabled && player != null, onClick = {
            player?.let {
                if (it.isPlaying) { it.pause(); playing = false }
                else { if (it.currentPosition >= it.duration) it.seekTo(0); it.start(); playing = true }
            }
        }) { Text(if (playing) "Pause audio" else "Play audio") }
    }
    element(CONTROLS, "remote-image") { node ->
        val bitmap = produceState<Bitmap?>(null, node["source"]) {
            value = null
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = URI(node["source"])
                    val host = uri.host ?: return@runCatching null
                    if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1 ||
                        host != host.lowercase() || host !in allowedImageHosts || CookieHandler.getDefault() != null) {
                        return@runCatching null
                    }
                    val parsedUrl = uri.toURL()
                    val connection = parsedUrl.openConnection() as HttpURLConnection
                    try {
                        connection.instanceFollowRedirects = false
                        connection.connectTimeout = 5000
                        connection.readTimeout = 5000
                        connection.connect()
                        if (connection.responseCode != HttpURLConnection.HTTP_OK ||
                            connection.contentLengthLong > 5_000_000L) return@runCatching null
                        val output = java.io.ByteArrayOutputStream()
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > 5_000_000) return@runCatching null
                                output.write(buffer, 0, count)
                            }
                        }
                        val bytes = output.toByteArray()
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        if (bounds.outWidth !in 1..4096 || bounds.outHeight !in 1..4096) null
                        else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } finally {
                        connection.disconnect()
                    }
                }.getOrNull()
            }
        }
        bitmap.value?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth()) }
            ?: Text("Image unavailable")
    }
}

internal fun Registry.installPreviewControls() {
    element(CONTROLS, "zoom-image") { node ->
        key(node["href"]) { ImagePreview(node) }
    }
    element(CONTROLS, "pdf-preview") { node ->
        key(node["href"]) { PdfPreview(node) }
    }
}

@Composable
private fun RenderContext.ImagePreview(node: Element) {
        var loading by remember { mutableStateOf(true) }
        val bitmap = produceState<Bitmap?>(null, node["href"]) {
            loading = true
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = previewFile?.invoke(node["href"], 20_000_000, setOf("image/jpeg", "image/png", "image/webp"))
                        ?: return@runCatching null
                    decodeOrientedImage(bytes)
                }.getOrNull()
            }
            loading = false
        }
        val zoomPan = rememberBoundedZoomPan(node["href"])
        bitmap.value?.let {
            Box(Modifier.fillMaxWidth().heightIn(max = 520.dp).clipToBounds()) {
                Image(it.asImageBitmap(), node["label"].ifBlank { "Zoomable image" }, Modifier.fillMaxWidth()
                    .heightIn(max = 520.dp).then(zoomPan.modifier))
            }
        } ?: Text(if (loading) node["loading-label"].ifBlank { "Loading preview" } else node["error-label"].ifBlank { "Preview unavailable" })
}

@Composable
private fun RenderContext.PdfPreview(node: Element) {
        val androidContext = LocalContext.current
        val href = node["href"]
        var loading by remember { mutableStateOf(true) }
        val pdfBytes = produceState<ByteArray?>(null, href) {
            loading = true
            value = runCatching {
                previewFile?.invoke(href, 30_000_000, setOf("application/pdf"))
            }.getOrNull()
            loading = false
        }
        var index by remember(href) { mutableIntStateOf(0) }
        var pageCountLoading by remember(href, pdfBytes.value) { mutableStateOf(true) }
        val pageCount = produceState(-1, href, pdfBytes.value) {
            pageCountLoading = true
            value = try {
                pdfBytes.value?.let { bytes ->
                    withContext(Dispatchers.IO) { pdfPageCount(bytes, androidContext.cacheDir) }
                } ?: -1
            } finally {
                pageCountLoading = false
            }
        }.value
        var pageLoading by remember(href, index) { mutableStateOf(true) }
        val page = produceState<Bitmap?>(null, href, index, pdfBytes.value, pageCount) {
            value = null
            val bytes = pdfBytes.value
            if (bytes != null && pageCount > index && index >= 0) {
                pageLoading = true
                value = withContext(Dispatchers.IO) {
                    renderPdfPage(bytes, index, androidContext.cacheDir)
                }
                pageLoading = false
            }
        }
        val zoomPan = rememberBoundedZoomPan("$href:$index")
        if (pdfBytes.value == null) {
            Text(if (loading) node["loading-label"].ifBlank { "Loading preview" } else node["error-label"].ifBlank { "Preview unavailable" })
        } else if (pageCount <= 0) {
            Text(if (pageCountLoading) node["loading-label"].ifBlank { "Loading preview" } else node["error-label"].ifBlank { "Preview unavailable" })
        } else {
            Column {
                if (pageCount > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    androidx.compose.material3.TextButton(
                        enabled = index > 0,
                        onClick = { index-- }
                    ) { Text(node["previous-label"].ifBlank { "Previous" }) }
                    Text("${index + 1} / $pageCount")
                    androidx.compose.material3.TextButton(
                        enabled = index < pageCount - 1,
                        onClick = { index++ }
                    ) { Text(node["next-label"].ifBlank { "Next" }) }
                }
                Box(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 620.dp)
                    .background(Color.White).clipToBounds(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    page.value?.let {
                        Image(it.asImageBitmap(), "PDF page ${index + 1}",
                            Modifier.fillMaxWidth().heightIn(max = 620.dp).then(zoomPan.modifier))
                    } ?: Text(if (pageLoading) node["loading-label"].ifBlank { "Loading preview" } else node["error-label"].ifBlank { "Preview unavailable" })
                }
            }
        }
}

private data class BoundedZoomPan(
    val modifier: Modifier,
)

@Composable
private fun rememberBoundedZoomPan(key: String): BoundedZoomPan {
    var scale by remember(key) { mutableFloatStateOf(1f) }
    var offsetX by remember(key) { mutableFloatStateOf(0f) }
    var offsetY by remember(key) { mutableFloatStateOf(0f) }
    var size by remember(key) { mutableStateOf(IntSize.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        val nextScale = (scale * zoom).coerceIn(1f, 5f)
        scale = nextScale
        if (nextScale <= 1f) {
            offsetX = 0f
            offsetY = 0f
        } else {
            val maxX = size.width * (nextScale - 1f) / 2f
            val maxY = size.height * (nextScale - 1f) / 2f
            offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
            offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
        }
    }
    val modifier = Modifier.onSizeChanged { size = it }.clipToBounds()
        .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY)
        .transformable(transform, canPan = { scale > 1f })
    return BoundedZoomPan(modifier)
}

internal fun decodeOrientedImage(bytes: ByteArray, maxSide: Int = 3072): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..12000 || bounds.outHeight !in 1..12000 ||
        bounds.outWidth.toLong() * bounds.outHeight > 60_000_000L) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > maxSide) inSampleSize *= 2
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    val orientation = ExifInterface(ByteArrayInputStream(bytes))
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_TRANSPOSE -> 90f
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180f
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_TRANSVERSE -> 270f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val flipped = orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL ||
        orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE
    if (degrees == 0f && !flipped) return decoded
    val matrix = Matrix().apply {
        postRotate(degrees)
        if (flipped) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
        if (it !== decoded) decoded.recycle()
    }
}

private fun pdfPageCount(bytes: ByteArray, cacheDir: java.io.File): Int? =
    withPdfRenderer(bytes, cacheDir) { it.pageCount }

private fun renderPdfPage(bytes: ByteArray, index: Int, cacheDir: java.io.File): Bitmap? =
    withPdfRenderer(bytes, cacheDir) { renderer ->
        if (index !in 0 until renderer.pageCount) return@withPdfRenderer null
        renderer.openPage(index).use { page ->
            val ratio = minOf(2f, 1800f / maxOf(page.width, page.height))
            val width = (page.width * ratio).toInt().coerceAtLeast(1)
            val height = (page.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                page.render(it, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

private inline fun <T> withPdfRenderer(
    bytes: ByteArray,
    cacheDir: java.io.File,
    block: (android.graphics.pdf.PdfRenderer) -> T,
): T? = runCatching {
    val file = java.io.File.createTempFile("bracket-preview-", ".pdf", cacheDir)
    try {
        file.writeBytes(bytes)
        val descriptor = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor.use { fd ->
            file.delete()
            android.graphics.pdf.PdfRenderer(fd).use(block)
        }
    } finally {
        file.delete()
    }
}.getOrNull()
