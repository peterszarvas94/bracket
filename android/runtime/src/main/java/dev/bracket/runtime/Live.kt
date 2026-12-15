package dev.bracket.runtime

import android.util.Log
import java.net.URL
import kotlinx.coroutines.*

internal fun CoroutineScope.listen(http: Http, page: URL, href: String?, reconnecting: (Boolean) -> Unit,
                                   receive: (String, List<String>) -> Unit): Job? {
    if (href.isNullOrEmpty()) return null
    val url = runCatching { page.resolve(href) }.getOrElse {
        Log.w("Bracket", "Ignoring invalid stream URL")
        return null
    }
    return launch {
        while (isActive) {
            try {
                http.subscribe(url, onOpen = { reconnecting(false) }) { event, data ->
                    ensureActive()
                    try {
                        receive(event, data)
                    } catch (e: Exception) {
                        Log.w("Bracket", "Skipping invalid $event patch", e)
                    }
                }
            } catch (e: Exception) {
                ensureActive()
                reconnecting(true)
            }
            delay(2000)
        }
    }
}

private suspend fun Http.subscribe(url: URL, onOpen: () -> Unit,
                                   receive: (String, List<String>) -> Unit) = withContext(Dispatchers.IO) {
    val connection = connect(url, "text/event-stream, $DOCUMENT")
    connection.readTimeout = 35_000
    val closer = launch(start = CoroutineStart.UNDISPATCHED) {
        try { awaitCancellation() } finally { connection.disconnect() }
    }
    try {
        checkResponse(connection, "text/event-stream")
        withContext(Dispatchers.Main) { onOpen() }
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
