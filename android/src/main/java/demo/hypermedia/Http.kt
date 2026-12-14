package demo.hypermedia

import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val DOCUMENT = "application/vnd.hyperview+xml"
private const val FRAGMENT = "application/vnd.hyperview_fragment+xml"
private val origin = URL(BuildConfig.ORIGIN)

private fun connect(path: String, accept: String): HttpURLConnection {
    val url = URL(origin, path)
    require(url.protocol == origin.protocol && url.host == origin.host && url.port == origin.port)
    return (url.openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        useCaches = false
        connectTimeout = 10_000
        readTimeout = 10_000
        setRequestProperty("Accept", accept)
    }
}

suspend fun fetch(path: String, fields: Map<String, String>? = null) = withContext(Dispatchers.IO) {
    val connection = connect(path, if (fields == null) DOCUMENT else FRAGMENT)
    try {
        if (fields != null) {
            fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
            val body = fields.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }.toByteArray()
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            connection.outputStream.use { it.write(body) }
        }
        check(connection.responseCode == 200)
        connection.inputStream.bufferedReader().use { parseDocument(it.readText()) }
    } finally {
        connection.disconnect()
    }
}

// The demo stream uses only SSE data lines, blank event separators and comments.
suspend fun subscribe(path: String, receive: (Element) -> Unit) = withContext(Dispatchers.IO) {
    val connection = connect(path, "text/event-stream, $DOCUMENT")
    connection.readTimeout = 35_000 // Go sends a heartbeat every 15 seconds.
    try {
        check(connection.responseCode == 200)
        connection.inputStream.bufferedReader().use { input ->
            val data = StringBuilder()
            while (isActive) {
                val line = input.readLine() ?: error("Stream closed")
                if (line.startsWith("data: ")) data.appendLine(line.removePrefix("data: "))
                if (line.isEmpty() && data.isNotEmpty()) {
                    val region = parseDocument(data.toString())
                    data.clear()
                    withContext(Dispatchers.Main) { receive(region) }
                }
            }
        }
    } finally {
        connection.disconnect()
    }
}
