package dev.bracket.runtime

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import dev.bracket.renderer.*
import java.net.URL
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*

interface RuntimePlugin {
    fun install(registry: Registry)
    fun begin(document: Element): String?
    fun receive(event: String, data: List<String>): Element?
    fun body(action: Element): String?
    fun submitted(fragment: Element)
}

open class Runtime(origin: String, val registry: Registry = Registry(), private val plugin: RuntimePlugin? = null) : ViewModel() {
    private var page: Job? = null
    private var document by mutableStateOf<Element?>(null)
    private var path = URL(origin)
    private val stack = mutableStateListOf<String>()
    val canGoBack get() = stack.isNotEmpty()
    val root get() = document?.children?.firstOrNull { it.tag == "screen" }
    val screen get() = document?.children?.let { screens ->
        screens.find { it.tag == "screen" && it["id"] == stack.lastOrNull() } ?: root
    }
    var loading by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var drafts = Drafts()
        private set
    init {
        plugin?.install(registry)
        load()
    }

    fun back() {
        if (canGoBack && !saving) stack.removeAt(stack.lastIndex)
    }

    // Dock destinations are peers: switching tabs doesn't pile up Back entries.
    fun selectTab(link: Element) {
        if (saving || loading) return
        if (canGoBack) back()
        follow(link)
    }

    fun load() = navigate(path.toString())

    private fun navigate(destination: String) {
        if (saving) return
        error = null
        loading = true
        page?.cancel()
        page = viewModelScope.launch {
            try {
                val url = path.resolve(destination)
                val doc = fetch(url)
                require(doc.tag == "doc" && doc.children.any { it.tag == "screen" })
                path = url
                stack.clear()
                drafts = Drafts()
                val live = plugin?.begin(doc)
                document = doc
                loading = false
                if (!live.isNullOrEmpty()) {
                    val stream = path.resolve(live)
                    while (isActive) {
                        try {
                            subscribe(stream) { event, data ->
                                if (error == "Reconnecting…") error = null
                                try {
                                    val region = plugin?.receive(event, data) ?: return@subscribe
                                    val next = document?.replace(region["id"], region)
                                    if (next === document) Log.w("Bracket", "Missing patch target ${region["id"]}")
                                    else document = next
                                } catch (e: Exception) {
                                    Log.w("Bracket", "Skipping invalid $event patch", e)
                                }
                            }
                        } catch (e: Exception) {
                            ensureActive()
                            error = "Reconnecting…"
                        }
                        delay(2000)
                    }
                }
            } catch (e: Exception) {
                ensureActive()
                Log.w("Bracket", "Document connection failed", e)
                error = if (loading) "Couldn’t load the screen." else "Live updates stopped."
                loading = false
            }
        }
    }

    // Top-level links GET a fresh document. Push opens an embedded screen
    // while the screen underneath continues to receive live patches.
    fun follow(link: Element, form: Element? = null) {
        if (saving || loading) return
        when (link["action"]) {
            "back" -> return back()
            "navigate" -> return navigate(link["href"])
            "push" -> {
                val id = link["href"].removePrefix("#")
                if (link["href"].startsWith("#") && document?.children?.any { it.tag == "screen" && it["id"] == id } == true) stack.add(id)
                return
            }
            "replace" -> if (link["verb"] != "post") return
            else -> { Log.w("Bracket", "Unsupported HXML action: ${link["action"]}"); return }
        }
        if (error != null) return
        saving = true
        viewModelScope.launch {
            try {
                val fields = if (form == null) emptyMap() else form.children
                    .filter { it.tag == "text-field" || it.tag == "picker-field" }
                    .associate { it["name"] to (registry.properties(it).input ?: drafts.value(form, it)) }
                val replacement = fetch(path.resolve(link["href"]), fields, plugin?.body(link))
                val target = link["target"]
                require(replacement["id"] == target)
                val next = document?.replace(target, replacement)
                if (next === document) return@launch
                document = next
                drafts.clear(target)
                plugin?.submitted(replacement)
                if (replacement.children.any {
                    it.tag == "behavior" && it["trigger"] == "load" && it["action"] == "back"
                } && canGoBack) stack.removeAt(stack.lastIndex)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = "Couldn’t confirm the update."
            } finally {
                saving = false
            }
        }
    }
}

@Composable fun RemoteScreen(runtime: Runtime) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        if (runtime.loading || runtime.saving) LinearProgressIndicator()
        runtime.error?.let { Button(onClick = runtime::load) { Text("$it Retry") } }
        runtime.screen?.let { HXMLView(it, runtime.registry, runtime.drafts, runtime::follow) }
    }
}
