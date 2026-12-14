package demo.sessions

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import dev.bracket.renderer.Registry
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.*

private const val FILES = "urn:bandcash:files"
private val eventFiles = Regex("/groups/[\\w-]+/events/[\\w-]+/files")
private val statement = Regex("/groups/[\\w-]+/me/statement/pdf")

fun Registry.installFiles(headers: () -> Map<String, String>) {
    element(FILES, "attach") { node ->
        val path = node["href"]
        if (eventFiles.matches(path) && node["action"] == "navigate") {
            key(path) { Attachment(path, headers, enabled) { send(node) } }
        }
    }
    element(FILES, "statement") { node ->
        val path = node["href"]
        if (statement.matches(path)) key(path) { Statement(path, enabled) }
    }
}

private class Denied : Exception()
private class InvalidFile : Exception()

private fun <T> transfer(path: String, block: HttpURLConnection.() -> T): T {
    val connection = URL(ORIGIN + path).openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        return connection.block()
    } finally {
        connection.disconnect()
    }
}

private fun InputStream.boundedBytes(): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        if (output.size() + count > 10 * 1024 * 1024) throw InvalidFile()
        output.write(buffer, 0, count)
    }
    if (output.size() == 0) throw InvalidFile()
    return output.toByteArray()
}

private suspend fun upload(context: Context, uri: Uri, path: String, headers: () -> Map<String, String>) {
    val resolver = context.contentResolver
    val (name, bytes) = try {
        val filename = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "attachment"
        filename.replace(Regex("""[\p{Cntrl}"\\/]"""), "_") to
            (resolver.openInputStream(uri)?.use { it.boundedBytes() } ?: throw InvalidFile())
    } catch (e: Exception) {
        throw InvalidFile()
    }
    currentCoroutineContext().ensureActive()
    transfer("$path/upload") {
        val boundary = UUID.randomUUID().toString()
        val start = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$name\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray()
        val end = "\r\n--$boundary--\r\n".toByteArray()
        requestMethod = "POST"
        doOutput = true
        headers().forEach { (key, value) -> setRequestProperty(key, value) }
        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        setFixedLengthStreamingMode(start.size + bytes.size + end.size)
        outputStream.use { it.write(start); it.write(bytes); it.write(end) }
        when (responseCode) {
            303 -> if (getHeaderField("Location") != path) throw Denied()
            401, 403, 404 -> throw Denied()
            422 -> throw InvalidFile()
            else -> error("Upload unconfirmed")
        }
    }
}

@Composable
private fun Attachment(path: String, headers: () -> Map<String, String>, enabled: Boolean, refresh: () -> Unit) {
    val context = LocalContext.current
    var file by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf("") }
    var uncertain by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(OpenDocument()) { file = it }
    LaunchedEffect(file) {
        val uri = file ?: return@LaunchedEffect
        message = ""
        try {
            withContext(Dispatchers.IO) { upload(context, uri, path, headers) }
            refresh()
        } catch (_: InvalidFile) {
            message = "Choose a readable PDF or image up to 10 MB."
        } catch (_: Denied) {
            message = "Access denied."
        } catch (_: Exception) {
            ensureActive()
            message = "Upload unconfirmed."
            uncertain = true
        } finally { file = null }
    }
    if (message.isNotEmpty()) Text(message)
    when {
        uncertain -> TextButton(onClick = refresh, enabled = enabled) { Text("Check files") }
        file != null -> CircularProgressIndicator()
        else -> Button(onClick = { picker.launch(arrayOf("application/pdf", "image/png", "image/jpeg")) },
            enabled = enabled) { Text("Attach file") }
    }
}

private fun download(path: String, file: File) = transfer(path) {
    setRequestProperty("Accept", "application/pdf")
    when (responseCode) {
        200 -> check(contentType?.substringBefore(';') == "application/pdf")
        in 300..399, 401, 403, 404 -> throw Denied()
        else -> error("Download failed")
    }
    val bytes = inputStream.use { it.boundedBytes() }
    check(contentLengthLong < 0 || bytes.size.toLong() == contentLengthLong)
    check(bytes.take(5).toByteArray().decodeToString() == "%PDF-")
    file.writeBytes(bytes)
}

private fun render(file: File, index: Int): Pair<Bitmap, Int> {
    val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = try { PdfRenderer(descriptor) } catch (e: Exception) {
        descriptor.close()
        throw e
    }
    return renderer.use {
        it.openPage(index).use { page ->
            val scale = 2048f / maxOf(page.width, page.height)
            val bitmap = createBitmap((page.width * scale).toInt(), (page.height * scale).toInt())
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap to renderer.pageCount
        }
    }
}

@Composable
private fun Statement(path: String, enabled: Boolean) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    Column {
        if (message.isNotEmpty()) Text(message)
        TextButton(onClick = { message = ""; open = true }, enabled = enabled && !open) {
            Text(if (message.isEmpty()) "My statement" else "Retry statement")
        }
    }
    if (!open) return
    val directory = remember { File(context.cacheDir, "statements/${UUID.randomUUID()}") }
    val file = File(directory, "Statement.pdf")
    var index by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<Pair<Bitmap, Int>?>(null) }
    LaunchedEffect(directory) {
        try {
            withContext(Dispatchers.IO) {
                directory.mkdirs()
                download(path, file)
            }
            snapshotFlow { index }.collect { page ->
                preview = withContext(Dispatchers.IO) { render(file, page) }
            }
        } catch (_: Denied) {
            message = "Access denied."
            open = false
        } catch (_: Exception) {
            ensureActive()
            message = "Couldn’t download the statement."
            open = false
        } finally {
            directory.deleteRecursively()
        }
    }
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { open = false }) { Text("Done") }
                    Text("My statement", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(enabled = preview != null, onClick = {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.statements", file)
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(share, null))
                    }) { Text("Share PDF") }
                }
                val (bitmap, count) = preview ?: run { CircularProgressIndicator(); return@Column }
                Image(bitmap.asImageBitmap(), "Statement page ${index + 1}", Modifier.weight(1f).fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = index > 0, onClick = { index-- }) { Text("Previous") }
                    Text("${index + 1} / $count")
                    TextButton(enabled = index + 1 < count, onClick = { index++ }) { Text("Next") }
                }
            }
        }
    }
}
