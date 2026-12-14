package demo.hypermedia

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*

class Runtime : ViewModel() {
    private var page: Job? = null
    private var document by mutableStateOf<Element?>(null)
    private var path = ""
    private val stack = mutableStateListOf<String>()
    val canGoBack get() = stack.isNotEmpty()
    val root get() = document?.children?.firstOrNull()
    val screen get() = document?.children?.let { screens ->
        screens.find { it["id"] == stack.lastOrNull() } ?: screens.first()
    }
    var loading by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    // Only local edits override the values supplied by the form.
    private val drafts = mutableStateMapOf<Pair<String, String>, String>()
    fun value(form: Element, field: Element) = drafts[form["id"] to field["name"]] ?: field["value"]
    fun edit(form: Element, field: Element, text: String) {
        drafts[form["id"] to field["name"]] = text
    }

    init { load() }

    fun back() {
        if (canGoBack && !saving) stack.removeAt(stack.lastIndex)
    }

    // Dock destinations are peers: switching tabs doesn't pile up Back entries.
    fun selectTab(link: Element) {
        if (saving || loading) return
        if (canGoBack) back()
        follow(link)
    }

    fun load() = navigate(path)

    private fun navigate(destination: String) {
        error = null
        loading = true
        page?.cancel()
        page = viewModelScope.launch {
            try {
                val doc = fetch(destination)
                require(doc.tag == "doc" && doc.children.isNotEmpty())
                path = destination
                document = doc
                loading = false
                val live = doc["live:href"]
                if (live.isNotEmpty()) {
                    subscribe(live) { region ->
                        document = document?.replace(region["id"], region)
                    }
                }
            } catch (e: Exception) {
                ensureActive()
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
                if (document?.children?.any { it["id"] == id } == true) stack.add(id)
                return
            }
        }
        if (error != null) return
        saving = true
        viewModelScope.launch {
            try {
                require(link["action"] == "replace" && link["verb"] == "post")
                val fields = if (form == null) emptyMap() else form.children
                    .filter { it.tag == "text-field" || it.tag == "picker-field" }
                    .associate { it["name"] to value(form, it) }
                val replacement = fetch(link["href"], fields)
                val target = link["target"]
                document = document?.replace(target, replacement)
                drafts.keys.removeAll { it.first == target }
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
