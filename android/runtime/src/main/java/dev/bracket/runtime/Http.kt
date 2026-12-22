package dev.bracket.runtime

import dev.bracket.renderer.parseDocument
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder

internal const val DOCUMENT = "application/vnd.hyperview+xml"
internal const val FRAGMENT = "application/vnd.hyperview_fragment+xml"

internal fun validOrigin(url: URL): Boolean {
    val scheme = url.protocol?.lowercase() ?: return false
    if (scheme != "http" && scheme != "https") return false
    if (url.host.isNullOrEmpty() || url.userInfo != null) return false
    if (url.port != -1 && url.port !in 1..65535) return false
    return runCatching { url.toURI().host }.getOrNull() != null
}

private fun originKey(url: URL): Triple<String, String, Int>? {
    if (!validOrigin(url)) return null
    val scheme = url.protocol.lowercase()
    val port = if (url.port == -1) url.defaultPort else url.port
    return Triple(scheme, url.host.lowercase(), port)
}

internal fun URL.resolve(path: String): URL {
    val allowed = originKey(this) ?: throw IllegalArgumentException("Invalid origin")
    val url = URL(this, path)
    require(originKey(url) == allowed)
    return url
}

data class HttpResponse(val url: URL, val status: Int, val contentType: String?, val redirect: URL?)

internal class HttpFailure(val response: HttpResponse) : java.io.IOException("HTTP ${response.status}")

internal class Http(
    val headers: (URL, String) -> Map<String, String>,
    val onResponse: (HttpResponse) -> Unit
)

internal fun Http.connect(url: URL, accept: String, method: String = "GET"): HttpURLConnection {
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
        setRequestProperty("Bracket-Platform", "android")
        setRequestProperty("Accept", accept)
    }
}

internal suspend fun Http.checkResponse(connection: HttpURLConnection, expected: String) {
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

internal suspend fun Http.fetch(
    url: URL,
    method: String = "GET",
    fields: List<Pair<String, String>> = emptyList(),
    json: String? = null,
    expected: String = if (method == "GET") DOCUMENT else FRAGMENT,
) = withContext(Dispatchers.IO) {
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
        if (expected == DOCUMENT) {
            val screens = result.children.filter { it.tag == "screen" }
            require(result.tag == "doc" && screens.isNotEmpty() && screens.all { screen ->
                screen.children.any { it.tag == "body" }
            })
        } else require(result.tag != "doc")
        result
    } finally {
        connection.disconnect()
    }
}
