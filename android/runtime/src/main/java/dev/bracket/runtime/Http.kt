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
    require(protocol in listOf("http", "https") && url.protocol == protocol && url.host == host &&
        url.port == port && url.userInfo == null && url.toURI().host != null)
    return url
}

data class HttpResponse(val url: URL, val status: Int, val contentType: String?, val redirect: URL?)

internal class HttpFailure(val response: HttpResponse) : java.io.IOException("HTTP ${response.status}")

internal class Http(
    val headers: (URL, String) -> Map<String, String>,
    val onResponse: (HttpResponse) -> Unit
)

private fun Http.connect(url: URL, accept: String, method: String = "GET"): HttpURLConnection {
    // A simulator's forwarded loopback port belongs to the device itself.
    val local = url.host == "127.0.0.1" || url.host == "localhost"
    val connection = if (local) url.openConnection(Proxy.NO_PROXY) else url.openConnection()
    return (connection as HttpURLConnection).apply {
        instanceFollowRedirects = false
        useCaches = false
        connectTimeout = 10_000
        readTimeout = 10_000
        requestMethod = method
        headers(url, method).forEach { (name, value) -> setRequestProperty(name, value) }
        setRequestProperty("Accept", accept)
    }
}

private suspend fun Http.checkResponse(connection: HttpURLConnection, expected: String) {
    val status = connection.responseCode
    val type = connection.contentType?.substringBefore(';')?.trim()
    val location = connection.getHeaderField("Location")
    val redirect = if (status in 300..399 && !location.isNullOrBlank())
        runCatching { connection.url.resolve(location) }.getOrNull() else null
    val response = HttpResponse(connection.url, status, type, redirect)
    withContext(Dispatchers.Main) { onResponse(response) }
    if (status != 200) throw HttpFailure(response)
    check(type.equals(expected, ignoreCase = true))
}

internal suspend fun Http.fetch(url: URL, method: String = "GET", fields: List<Pair<String, String>> = emptyList(),
                                json: String? = null) = withContext(Dispatchers.IO) {
    val expected = if (method == "GET") DOCUMENT else FRAGMENT
    val connection = connect(url, expected, method)
    try {
        if (method != "GET") {
            fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
            val body = (json ?: fields.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }).toByteArray()
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", if (json == null) "application/x-www-form-urlencoded" else "application/json")
            connection.outputStream.use { it.write(body) }
        }
        checkResponse(connection, expected)
        val result = connection.inputStream.bufferedReader().use { parseDocument(it.readText()) }
        if (method == "GET") {
            val screens = result.children.filter { it.tag == "screen" }
            require(result.tag == "doc" && screens.isNotEmpty() && screens.all { screen ->
                screen.children.any { it.tag == "body" }
            })
        }
        result
    } finally {
        connection.disconnect()
    }
}

internal suspend fun Http.subscribe(url: URL, receive: (String, List<String>) -> Unit) = withContext(Dispatchers.IO) {
    val connection = connect(url, "text/event-stream, $DOCUMENT")
    connection.readTimeout = 35_000
    val closer = launch {
        try { awaitCancellation() } finally { connection.disconnect() }
    }
    try {
        checkResponse(connection, "text/event-stream")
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
