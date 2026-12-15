package dev.bracket.runtime

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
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
    fun install(registry: Registry) {}
    fun begin(document: Element): String? = null
    fun receive(event: String, data: List<String>): Element? = null
    fun body(action: Element): String? = null
    fun submitted(fragment: Element) {}
    fun submitted(fragment: Element, formID: String?) = submitted(fragment)
    fun clear() {}
}

enum class RuntimeIssue(val message: String) {
    Navigation("Couldn’t load the screen."),
    UpdateRejected("Not saved. Check the form."),
    UpdateUnconfirmed("Check if your changes were saved before trying again."),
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
                if (direction == Move.Refresh && localScreen != null) {
                    require(doc.children.any { it.tag == "screen" && it["id"] == localScreen })
                }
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
                subscription = viewModelScope.listen(http, path, live, { reconnecting = it }) { event, data ->
                    plugin?.receive(event, data)?.let { applyFragment(it) }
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

    private fun Element.find(id: String): Element? {
        if (this["id"] == id) return this
        for (child in children) child.find(id)?.let { return it }
        return null
    }

    private fun applyFragment(fragment: Element, submitted: Boolean = false, form: Element? = null) {
        val target = fragment["id"]
        val next = document?.replace(target, fragment)
        if (next === document) {
            Log.w("Bracket", "Missing patch target $target")
            return
        }
        if (submitted) {
            val formID = form?.get("id")?.takeIf { it.isNotEmpty() }
            plugin?.submitted(fragment, formID)
            drafts.clear(target)
            if (formID != null && formID != target &&
                document?.find(target)?.find(formID)?.tag == "form") drafts.clear(formID)
        }
        drafts.resetVisibility(fragment)
        document = next
        if (submitted && fragment.children.any {
            it.tag == "behavior" && it["trigger"] == "load" && it["action"] == "back"
        }) back()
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
        val screen = localScreen
        viewModelScope.launch {
            fun stale() = sender !== nav?.currentBackStackEntry || screen != localScreen
            try {
                val fields = form?.let { drafts.fields(it, registry) }.orEmpty()
                val replacement = http.fetch(path.resolve(link["href"]), link["verb"].uppercase(), fields, plugin?.body(link))
                if (stale()) return@launch
                val target = link["target"]
                require(target.isNotEmpty() && replacement["id"] == target)
                applyFragment(replacement, submitted = true, form = form)
            } catch (e: Exception) {
                ensureActive()
                if (stale()) return@launch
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

/** Host-provided copy is available even when the first document can't load. */
class RuntimeLabels(
    val retry: String = "Retry",
    val dismiss: String = "Dismiss",
    val message: (RuntimeIssue) -> String = { it.message },
)

@Composable fun RuntimeNotice(runtime: Runtime, labels: RuntimeLabels = RuntimeLabels()) {
    val issue = runtime.issue ?: return
    if (issue == RuntimeIssue.Navigation && runtime.root == null) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Text(labels.message(issue), style = MaterialTheme.typography.titleMedium)
            Button(onClick = runtime::retryNavigation, enabled = !runtime.saving) { Text(labels.retry) }
        }
        return
    }
    Snackbar(action = {
        val foreground = MaterialTheme.colorScheme.inverseOnSurface
        val colors = ButtonDefaults.textButtonColors(
            contentColor = foreground, disabledContentColor = foreground.copy(alpha = 0.6f))
        when (issue) {
            RuntimeIssue.Navigation -> TextButton(onClick = runtime::retryNavigation, enabled = !runtime.saving, colors = colors) { Text(labels.retry) }
            RuntimeIssue.UpdateRejected, RuntimeIssue.UpdateUnconfirmed ->
                TextButton(onClick = runtime::dismissUpdateNotice, colors = colors) { Text(labels.dismiss) }
            RuntimeIssue.Reconnecting -> Unit
        }
    }) { Text(labels.message(issue)) }
}

@Composable fun RemoteScreen(
    runtime: Runtime,
    modifier: Modifier = Modifier,
    labels: RuntimeLabels = RuntimeLabels(),
    excludingTopLevel: Set<String> = emptySet(),
) {
    val nav = rememberNavController()
    DisposableEffect(nav, runtime) { onDispose(runtime.attach(nav)) }
    NavHost(navController = nav, startDestination = runtime.startRoute, modifier = modifier) {
        composable("page/{doc}/{url}?screen={screen}", arguments = listOf(navArgument("screen") { nullable = true })) { entry ->
            val args = entry.arguments
            if (args?.getString("doc") == runtime.documentId) Column {
                if (runtime.loading || runtime.saving) LinearProgressIndicator()
                RuntimeNotice(runtime, labels)
                runtime.screenFor(args.getString("screen"))?.let {
                    RuntimeContent(it, runtime, scrollable = true, excludingTopLevel = excludingTopLevel)
                }
            }
        }
    }
}

@Composable fun RuntimeContent(
    root: Element,
    runtime: Runtime,
    scrollable: Boolean = false,
    excludingTopLevel: Set<String> = emptySet(),
) {
    HXMLView(root, enabled = !runtime.loading && !runtime.saving, scrollable = scrollable,
        excludingTopLevel = excludingTopLevel,
        registry = runtime.registry, drafts = runtime.drafts, follow = runtime::follow)
}
