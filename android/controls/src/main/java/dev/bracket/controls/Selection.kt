package dev.bracket.controls

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalInspectionMode
import dev.bracket.renderer.Registry
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun displayName(context: android.content.Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0)?.takeIf(String::isNotBlank) else null
        }
    }.getOrNull() ?: "Selected"

private fun thumbnail(context: android.content.Context, uri: Uri): Bitmap? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > 12 * 1024 * 1024) return@runCatching null
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeStream(ByteArrayInputStream(bytes), null, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
    BitmapFactory.decodeStream(ByteArrayInputStream(bytes), null,
        BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

internal fun Registry.installSelection() {
    field(CONTROLS, "file-picker") { node, value, edit ->
        val context = LocalContext.current
        var unavailable by remember { mutableStateOf(false) }
        var uploading by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        var image by remember { mutableStateOf<Bitmap?>(null) }
        var cropImage by remember { mutableStateOf<Bitmap?>(null) }
        var cropName by remember { mutableStateOf("") }
        var cropType by remember { mutableStateOf("") }
        val uploadError = node["error-label"].ifBlank { "Couldn’t upload the file." }
        val scope = rememberCoroutineScope()
        val accepted = remember(node["accept"]) {
            node["accept"].split(',').map(String::trim).filter(String::isNotEmpty).ifEmpty {
                if (node["upload"].isBlank()) listOf("*/*") else listOf("image/*", "application/pdf")
            }.toTypedArray()
        }
        val maxSize = node["max-size"].toLongOrNull()?.takeIf { it > 0 }?.coerceAtMost(10L * 1024 * 1024)?.toInt()
            ?: 10 * 1024 * 1024
        val picker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
            unavailable = false
            if (uri != null) {
                val name = displayName(context, uri)
                message = ""
                if (node["crop"] in listOf("square", "free") && node["upload"].isNotBlank()) {
                    uploading = true
                    scope.launch {
                        try {
                            val source = withContext(Dispatchers.IO) {
                                requireNotNull(decodeOrientedImage(readBounded(context, uri, 20 * 1024 * 1024), 2048))
                            }
                            cropName = name
                            cropType = if (source.hasAlpha()) "image/png" else "image/jpeg"
                            cropImage = source
                        } catch (_: Exception) {
                            message = uploadError
                        } finally {
                            uploading = false
                        }
                    }
                    return@rememberLauncherForActivityResult
                }
                edit(name)
                uploading = !node["upload"].isNullOrBlank()
                scope.launch {
                    try {
                        if (!node["upload"].isNullOrBlank()) {
                            val bytes = withContext(Dispatchers.IO) { readBounded(context, uri, maxSize) }
                            image = if (context.contentResolver.getType(uri)?.startsWith("image/") == true)
                                withContext(Dispatchers.IO) { thumbnail(context, uri) } else null
                            val contentType = context.contentResolver.getType(uri) ?: "application/octet-stream"
                            uploadFile(node["upload"], name, contentType, bytes, node["target"].takeIf(String::isNotBlank))
                        }
                    } catch (_: Exception) {
                        message = uploadError
                    } finally { uploading = false }
                }
            }
        }
        Column {
            Button(onClick = {
                unavailable = runCatching { picker.launch(accepted) }.isFailure
            }, enabled = enabled && !uploading) {
                Text(if (uploading) node["uploading-label"].ifBlank { "Uploading…" } else node["label"].ifEmpty { "Choose file" })
            }
            if (unavailable) Text("Picker unavailable")
            if (message.isNotEmpty()) Text(message, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
            image?.let { Image(it.asImageBitmap(), "Selected image", Modifier.size(180.dp)) }
            if (value.isNotEmpty()) Text(value)
        }
        cropImage?.let { source ->
            ImageCropDialog(
                source = source,
                shape = node["crop"],
                cropLabel = node["crop-label"],
                cancelLabel = node["cancel-label"],
                useLabel = node["use-label"],
                onCancel = { cropImage = null }
            ) { bitmap ->
                cropImage = null
                uploading = true
                val type = if (cropType == "image/png") "image/png" else "image/jpeg"
                val extension = if (type == "image/png") ".png" else ".jpg"
                val uploadName = cropName.substringBeforeLast('.', cropName).ifBlank { "image" } + extension
                scope.launch {
                    try {
                        val output = withContext(Dispatchers.IO) {
                            val stream = ByteArrayOutputStream()
                            val format = if (type == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                            var quality = 92
                            do {
                                stream.reset()
                                bitmap.compress(format, quality, stream)
                                if (stream.size() <= maxSize) break
                                quality -= 8
                            } while (type != "image/png" && quality >= 32)
                            require(stream.size() in 1..maxSize)
                            stream.toByteArray()
                        }
                        edit(uploadName)
                        image = bitmap
                        uploadFile(node["upload"], uploadName, type, output,
                            node["target"].takeIf(String::isNotBlank))
                    } catch (_: Exception) {
                        message = uploadError
                    } finally { uploading = false }
                }
            }
        }
    }
    field(CONTROLS, "photo-picker") { node, value, edit ->
        val context = LocalContext.current
        val inspection = LocalInspectionMode.current
        var selected by remember { mutableStateOf<Uri?>(null) }
        var image by remember { mutableStateOf<Bitmap?>(null) }
        var failed by remember { mutableStateOf(false) }
        var unavailable by remember { mutableStateOf(false) }
        val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
            selected = uri
            failed = false
            unavailable = false
            if (uri != null) edit(displayName(context, uri))
        }
        LaunchedEffect(selected, inspection) {
            val uri = selected ?: return@LaunchedEffect
            if (!inspection) {
                image = withContext(Dispatchers.IO) { thumbnail(context, uri) }
                failed = image == null
            }
        }
        Column {
            Button(onClick = {
                unavailable = runCatching {
                    picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                }.isFailure
            }, enabled = enabled) { Text(node["label"].ifEmpty { "Choose photo" }) }
            if (unavailable) Text("Picker unavailable")
            image?.let { Image(it.asImageBitmap(), "Selected photo", Modifier.size(180.dp)) }
            if (failed) Text("Preview unavailable")
            if (value.isNotEmpty()) Text(value)
        }
    }
    field(CONTROLS, "camera") { node, value, edit ->
        var preview by remember { mutableStateOf<Bitmap?>(null) }
        var unavailable by remember { mutableStateOf(false) }
        val camera = rememberLauncherForActivityResult(TakePicturePreview()) { bitmap ->
            preview = bitmap
            unavailable = false
            if (bitmap != null) edit("Photo captured")
        }
        Column {
            Button(onClick = {
                unavailable = false
                try { camera.launch(null) } catch (_: Exception) { unavailable = true }
            }, enabled = enabled) { Text(node["label"].ifEmpty { "Take photo" }) }
            preview?.let { Image(it.asImageBitmap(), "Captured photo", Modifier.size(180.dp)) }
            if (unavailable) Text("Camera unavailable")
            if (value.isNotEmpty()) Text(value)
        }
    }
}

private fun readBounded(context: android.content.Context, uri: Uri, maxSize: Int): ByteArray {
    val input = context.contentResolver.openInputStream(uri) ?: error("No file")
    input.use {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = it.read(buffer)
            if (count < 0) break
            if (output.size() + count > maxSize) error("File too large")
            output.write(buffer, 0, count)
        }
        require(output.size() > 0)
        return output.toByteArray()
    }
}
