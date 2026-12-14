package dev.bracket.runtime

import dev.bracket.renderer.parseDocument
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder

private const val DOCUMENT = "application/vnd.hyperview+xml"
private const val FRAGMENT = "application/vnd.hyperview_fragment+xml"

internal fun URL.resolve(path: String): URL {
    val url = URL(this, path)
    require(protocol in listOf("http", "https") && url.protocol == protocol && url.host == host && url.port == port)
    return url
}

private fun connect(url: URL, accept: String): HttpURLConnection {
    // A simulator's forwarded loopback port belongs to the device itself.
    val local = url.host == "127.0.0.1" || url.host == "localhost"
    val connection = if (local) url.openConnection(Proxy.NO_PROXY) else url.openConnection()
    return (connection as HttpURLConnection).apply {
        instanceFollowRedirects = false
        useCaches = false
        connectTimeout = 10_000
        readTimeout = 10_000
        setRequestProperty("Accept", accept)
    }
}

internal suspend fun fetch(url: URL, fields: List<Pair<String, String>>? = null, json: String? = null) = withContext(Dispatchers.IO) {
    val expected = if (fields == null) DOCUMENT else FRAGMENT
    val connection = connect(url, expected)
    try {
        if (fields != null) {
            fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
            val body = (json ?: fields.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }).toByteArray()
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", if (json == null) "application/x-www-form-urlencoded" else "application/json")
            connection.outputStream.use { it.write(body) }
        }
        check(connection.responseCode == 200) { "Document HTTP ${connection.responseCode}" }
        check(connection.contentType?.substringBefore(';')?.trim().equals(expected, ignoreCase = true))
        connection.inputStream.bufferedReader().use { parseDocument(it.readText()) }
    } finally {
        connection.disconnect()
    }
}

internal suspend fun subscribe(url: URL, receive: (String, List<String>) -> Unit) = withContext(Dispatchers.IO) {
    val connection = connect(url, "text/event-stream, $DOCUMENT")
    connection.readTimeout = 35_000
    val closer = launch {
        try { awaitCancellation() } finally { connection.disconnect() }
    }
    try {
        check(connection.responseCode == 200) { "Stream HTTP ${connection.responseCode}" }
        check(connection.contentType?.substringBefore(';')?.trim().equals("text/event-stream", ignoreCase = true))
        connection.inputStream.bufferedReader().use { input ->
            val data = mutableListOf<String>()
            var event = ""
            while (isActive) {
                val line = input.readLine() ?: error("Stream closed")
                if (line.startsWith("event:")) event = line.substringAfter(':').trim()
                if (line.startsWith("data:")) data.add(line.substringAfter(':').removePrefix(" "))
                if (line.isEmpty()) {
                    if (data.isNotEmpty()) withContext(Dispatchers.Main) { receive(event, data) }
                    event = ""
                    data.clear()
                }
            }
        }
    } finally {
        closer.cancel()
    }
}
