package dev.bracket.runtime

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.ScrollState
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
    fun clear() {}
}

enum class RuntimeIssue(val message: String) {
    Navigation("Couldn’t load the screen."),
    UpdateRejected("Not saved. Check the form and try again."),
    UpdateUnconfirmed("Check whether your changes were saved before submitting again."),
    Reconnecting("Reconnecting…")
}

open class Runtime(
    origin: String,
    val registry: Registry = Registry(),
    private val plugin: RuntimePlugin? = null,
    headers: (URL, String) -> Map<String, String> = { _, _ -> emptyMap() },
    onResponse: (HttpResponse) -> Unit = {}
) : ViewModel() {
    private val http = Http(headers, onResponse)
    private var subscription: Job? = null
    private var document by mutableStateOf<Element?>(null)
    private val initial = URL(origin).resolve(origin)
    private var path = initial
    private var destination = path
    private enum class Move { Replace, Push, Back }
    private var move = Move.Replace
    private class Visit(val url: URL, val scroll: ScrollState)
    private val history = mutableStateListOf<Visit>()
    internal var scroll by mutableStateOf(ScrollState(0))
        private set
    private val stack = mutableStateListOf<String>()
    val canGoBack get() = stack.isNotEmpty() || history.isNotEmpty()
    val root get() = document?.children?.firstOrNull { it.tag == "screen" }
    val screen get() = document?.children?.let { screens ->
        screens.find { it.tag == "screen" && it["id"] == stack.lastOrNull() } ?: root
    }
    var loading by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    private var navigationFailed by mutableStateOf(false)
    private var updateIssue by mutableStateOf<RuntimeIssue?>(null)
    var reconnecting by mutableStateOf(false)
        private set
    val issue get() = updateIssue ?: when {
        navigationFailed -> RuntimeIssue.Navigation
        reconnecting -> RuntimeIssue.Reconnecting
        else -> null
    }
    val error get() = issue?.message

    var drafts = Drafts()
        private set
    init {
        plugin?.install(registry)
        load()
    }

    /** Retire this runtime before changing accounts. The host owns the cookie store. */
    fun close() {
        if (!viewModelScope.isActive) return
        viewModelScope.cancel()
        document = null
        stack.clear()
        history.clear()
        path = initial
        destination = initial
        scroll = ScrollState(0)
        drafts = Drafts()
        plugin?.clear()
        loading = false
        saving = false
        navigationFailed = false
        updateIssue = null
        reconnecting = false
    }

    fun back() {
        if (saving || loading) return
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        else history.lastOrNull()?.let { navigate(it.url, Move.Back) }
    }

    // Dock destinations are peers: switching tabs doesn't pile up Back entries.
    fun selectTab(link: Element) {
        if (saving || loading) return
        follow(link)
    }

    fun load() = if (navigationFailed) navigate(destination, move) else navigate(path)

    fun retryNavigation() {
        if (navigationFailed) load()
    }

    fun dismissUpdateNotice() {
        updateIssue = null
    }

    private fun navigate(url: URL, direction: Move = Move.Replace) {
        if (!viewModelScope.isActive || saving || loading) return
        startNavigation(url, direction)
    }

    private fun startNavigation(url: URL, direction: Move) {
        destination = url
        move = direction
        navigationFailed = false
        loading = true
        viewModelScope.launch {
            try {
                val doc = http.fetch(url)
                val screens = doc.children.filter { it.tag == "screen" }
                require(doc.tag == "doc" && screens.isNotEmpty() && screens.all { screen ->
                    screen.children.any { it.tag == "body" }
                })
                val live = plugin?.begin(doc)
                subscription?.cancel()
                reconnecting = false
                // Commit history only after a valid GET. Retry keeps its direction.
                if (direction == Move.Push) history.add(Visit(path, scroll))
                scroll = if (direction == Move.Back) history.removeAt(history.lastIndex).scroll else ScrollState(0)
                path = url
                updateIssue = null
                stack.clear()
                drafts = Drafts()
                document = doc
                if (!live.isNullOrEmpty()) {
                    val stream = runCatching { path.resolve(live) }.getOrNull()
                    if (stream == null) Log.w("Bracket", "Ignoring invalid stream URL")
                    else subscription = viewModelScope.launch { listen(stream) }
                }
            } catch (e: Exception) {
                ensureActive()
                Log.w("Bracket", "Document connection failed", e)
                navigationFailed = true
            } finally {
                loading = false
            }
        }
    }

    private suspend fun listen(stream: URL) {
        val context = currentCoroutineContext()
        while (context.isActive) {
            try {
                http.subscribe(stream) { event, data ->
                    context.ensureActive()
                    reconnecting = false
                    try {
                        val region = plugin?.receive(event, data) ?: return@subscribe
                        val next = document?.replace(region["id"], region)
                        if (next === document) Log.w("Bracket", "Missing patch target ${region["id"]}")
                        else {
                            drafts.resetVisibility(region)
                            document = next
                        }
                    } catch (e: Exception) {
                        Log.w("Bracket", "Skipping invalid $event patch", e)
                    }
                }
            } catch (e: Exception) {
                context.ensureActive()
                reconnecting = true
            }
            delay(2000)
        }
    }

    // Only a local push shares the current document's drafts and stream.
    fun follow(link: Element, form: Element? = null) {
        if (!viewModelScope.isActive || saving || loading) return
        when (link["action"]) {
            "back" -> return back()
            "navigate" -> {
                val target = runCatching { path.resolve(link["href"]) }.getOrNull() ?: return
                return navigate(target)
            }
            "push" -> {
                val href = link["href"]
                if (href.startsWith("#")) {
                    val id = href.drop(1)
                    if (document?.children?.any { it.tag == "screen" && it["id"] == id } == true) stack.add(id)
                } else if (href.isNotEmpty()) {
                    val target = runCatching { path.resolve(href) }.getOrNull() ?: return
                    navigate(target, Move.Push)
                }
                return
            }
            "replace" -> if (link["verb"] != "post" && link["verb"] != "put") return
            else -> { Log.w("Bracket", "Unsupported HXML action: ${link["action"]}"); return }
        }
        dismissUpdateNotice()
        saving = true
        viewModelScope.launch {
            try {
                val fields = form?.let { drafts.fields(it, registry) }.orEmpty()
                val replacement = http.fetch(path.resolve(link["href"]), link["verb"].uppercase(), fields, plugin?.body(link))
                val target = link["target"]
                require(replacement["id"] == target)
                val next = document?.replace(target, replacement)
                if (next === document) return@launch
                plugin?.submitted(replacement)
                document = next
                drafts.clear(target)
                drafts.resetVisibility(replacement)
                if (replacement.children.any {
                    it.tag == "behavior" && it["trigger"] == "load" && it["action"] == "back"
                }) {
                    saving = false
                    back()
                }
            } catch (e: Exception) {
                ensureActive()
                val response = (e as? HttpFailure)?.response
                when {
                    response?.status == 422 -> updateIssue = RuntimeIssue.UpdateRejected
                    // Retry only the GET if the next document fails.
                    response?.status == 303 && response.redirect != null -> {
                        val returning = history.lastOrNull()?.url?.toExternalForm() == response.redirect.toExternalForm()
                        startNavigation(response.redirect, if (returning) Move.Back else Move.Replace)
                    }
                    else -> updateIssue = RuntimeIssue.UpdateUnconfirmed
                }
            } finally {
                saving = false
            }
        }
    }
}

@Composable fun RuntimeNotice(runtime: Runtime) {
    val issue = runtime.issue ?: return
    Snackbar(action = {
        val foreground = MaterialTheme.colorScheme.inverseOnSurface
        val colors = ButtonDefaults.textButtonColors(
            contentColor = foreground, disabledContentColor = foreground.copy(alpha = 0.6f))
        when (issue) {
            RuntimeIssue.Navigation -> TextButton(onClick = runtime::retryNavigation, enabled = !runtime.saving, colors = colors) { Text("Retry") }
            RuntimeIssue.UpdateRejected, RuntimeIssue.UpdateUnconfirmed ->
                TextButton(onClick = runtime::dismissUpdateNotice, colors = colors) { Text("Dismiss") }
            RuntimeIssue.Reconnecting -> Unit
        }
    }) { Text(issue.message) }
}

@Composable fun RemoteScreen(runtime: Runtime) {
    Column {
        if (runtime.loading || runtime.saving) LinearProgressIndicator()
        RuntimeNotice(runtime)
        key(runtime.scroll) {
            Column(Modifier.verticalScroll(runtime.scroll)) {
                runtime.screen?.let { RuntimeContent(it, runtime) }
            }
        }
    }
}

@Composable fun RuntimeContent(root: Element, runtime: Runtime) {
    HXMLView(root, enabled = !runtime.loading && !runtime.saving,
        registry = runtime.registry, drafts = runtime.drafts, follow = runtime::follow)
}
