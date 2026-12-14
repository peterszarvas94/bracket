package dev.bracket.runtime

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.net.Uri
import dev.bracket.renderer.*
import java.net.URL
import java.util.UUID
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
    onResponse: (HttpResponse) -> Unit = {},
) : ViewModel() {
    private val http = Http(headers, onResponse)
    private var subscription: Job? = null
    private var navigationJob: Job? = null
    private var document by mutableStateOf<Element?>(null)
    private val initial = URL(origin).resolve(origin)
    private var path = initial
    private enum class Move { Replace, Push, Refresh }
    private var move = Move.Refresh
    private var destination = path
    private var nav: NavHostController? = null
    internal var documentId by mutableStateOf("root")
        private set
    private var localScreen by mutableStateOf<String?>(null)
    var canGoBack by mutableStateOf(false)
        private set
    val root get() = document?.children?.firstOrNull { it.tag == "screen" }
    val screen get() = screenFor(localScreen)
    internal fun screenFor(id: String?) = if (id == null) root else
        document?.children?.find { it.tag == "screen" && it["id"] == id }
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
        navigationJob?.cancel()
        navigationJob = null
        path = initial
        destination = initial
        localScreen = null
        nav = null
        canGoBack = false
        drafts = Drafts()
        plugin?.clear()
        loading = false
        saving = false
        navigationFailed = false
        updateIssue = null
        reconnecting = false
    }

    fun back() {
        if (!canGoBack) return
        nav?.popBackStack() ?: run { localScreen = null; canGoBack = false }
    }

    internal val startRoute = "page/root/${Uri.encode(initial.toString())}"

    // The controller owns the history. Entries contain only an address and
    // identities, never a protected document or a saved form.
    private fun route(id: String? = null) = "page/$documentId/${Uri.encode(path.toString())}" +
        if (id == null) "" else "?screen=${Uri.encode(id)}"

    internal fun attach(controller: NavHostController): () -> Unit {
        nav = controller
        val listener = NavController.OnDestinationChangedListener { _, _, args ->
            if (!viewModelScope.isActive) return@OnDestinationChangedListener
            val id = args?.getString("doc") ?: return@OnDestinationChangedListener
            val address = initial.resolve(requireNotNull(args.getString("url")))
            canGoBack = controller.previousBackStackEntry != null
            val local = args.getString("screen")
            if (id != documentId || local != localScreen) {
                localScreen = local
                updateIssue = null
                navigationFailed = false
                navigationJob?.cancel()
                loading = false
                if (id != documentId || document == null) {
                    documentId = id
                    path = address
                    subscription?.cancel()
                    reconnecting = false
                    plugin?.clear()
                    document = null
                    drafts = Drafts()
                    startNavigation(address, Move.Refresh)
                }
            }
        }
        controller.addOnDestinationChangedListener(listener)
        return {
            controller.removeOnDestinationChangedListener(listener)
            if (nav === controller) nav = null
        }
    }

    fun selectTab(link: Element) = follow(link)

    fun load() {
        if (loading || saving) return
        if (navigationFailed) startNavigation(destination, move)
        else startNavigation(path, Move.Refresh)
    }

    fun retryNavigation() {
        if (navigationFailed) load()
    }

    fun dismissUpdateNotice() {
        updateIssue = null
    }

    private fun startNavigation(url: URL, direction: Move) {
        if (!viewModelScope.isActive) return
        navigationJob?.cancel()
        destination = url
        move = direction
        navigationFailed = false
        updateIssue = null
        loading = true
        navigationJob = viewModelScope.launch {
            try {
                val doc = http.fetch(url)
                val screens = doc.children.filter { it.tag == "screen" }
                require(doc.tag == "doc" && screens.isNotEmpty() && screens.all { screen ->
                    screen.children.any { it.tag == "body" }
                })
                if (direction == Move.Refresh && localScreen != null) require(screens.any { it["id"] == localScreen })
                val live = plugin?.begin(doc)
                subscription?.cancel()
                reconnecting = false
                path = url
                updateIssue = null
                drafts = Drafts()
                document = doc
                if (direction != Move.Refresh) {
                    localScreen = null
                    canGoBack = false
                    documentId = UUID.randomUUID().toString()
                    nav?.let { controller ->
                        val top = controller.currentDestination
                        controller.navigate(route()) {
                            if (direction == Move.Replace && top != null) popUpTo(top.id) { inclusive = true }
                        }
                    }
                }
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
                if (isActive) loading = false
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
                startNavigation(target, Move.Replace)
                return
            }
            "push" -> {
                val href = link["href"]
                if (href.startsWith("#")) {
                    val id = href.drop(1)
                    if (screenFor(id) != null) {
                        if (nav != null) nav?.navigate(route(id))
                        else {
                            localScreen = id
                            canGoBack = true
                        }
                    }
                } else if (href.isNotEmpty()) {
                    val target = runCatching { path.resolve(href) }.getOrNull() ?: return
                    startNavigation(target, Move.Push)
                }
                return
            }
            "replace" -> if (link["verb"] != "post" && link["verb"] != "put") return
            else -> { Log.w("Bracket", "Unsupported HXML action: ${link["action"]}"); return }
        }
        dismissUpdateNotice()
        saving = true
        val sender = nav?.currentBackStackEntry
        viewModelScope.launch {
            try {
                val fields = form?.let { drafts.fields(it, registry) }.orEmpty()
                val replacement = http.fetch(path.resolve(link["href"]), link["verb"].uppercase(), fields, plugin?.body(link))
                if (sender !== nav?.currentBackStackEntry) return@launch
                val target = link["target"]
                require(target.isNotEmpty() && replacement["id"] == target)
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
                if (sender !== nav?.currentBackStackEntry) return@launch
                val response = (e as? HttpFailure)?.response
                when {
                    response?.status == 422 -> updateIssue = RuntimeIssue.UpdateRejected
                    // Retry only the GET if the next document fails.
                    response?.status == 303 && response.redirect != null -> {
                        val previous = nav?.previousBackStackEntry?.arguments?.getString("url")
                        if (previous == response.redirect.toString()) {
                            back()
                            if (!loading) startNavigation(response.redirect, Move.Refresh)
                        } else startNavigation(response.redirect, Move.Replace)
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

@Composable fun RemoteScreen(runtime: Runtime, modifier: Modifier = Modifier) {
    val nav = rememberNavController()
    DisposableEffect(nav, runtime) { onDispose(runtime.attach(nav)) }
    NavHost(navController = nav, startDestination = runtime.startRoute, modifier = modifier) {
        composable("page/{doc}/{url}?screen={screen}", arguments = listOf(navArgument("screen") { nullable = true })) { entry ->
            val args = entry.arguments
            if (args?.getString("doc") == runtime.documentId) Column {
                if (runtime.loading || runtime.saving) LinearProgressIndicator()
                RuntimeNotice(runtime)
                val scroll = rememberScrollState()
                runtime.screenFor(args.getString("screen"))?.let {
                    Column(Modifier.verticalScroll(scroll)) { RuntimeContent(it, runtime) }
                }
            }
        }
    }
}

@Composable fun RuntimeContent(root: Element, runtime: Runtime) {
    HXMLView(root, enabled = !runtime.loading && !runtime.saving,
        registry = runtime.registry, drafts = runtime.drafts, follow = runtime::follow)
}
