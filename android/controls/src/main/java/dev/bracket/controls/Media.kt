package dev.bracket.controls

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.bracket.renderer.Registry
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
