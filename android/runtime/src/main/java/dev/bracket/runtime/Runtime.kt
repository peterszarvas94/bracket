package dev.bracket.runtime

import android.util.Log
import androidx.compose.foundation.ScrollState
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
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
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

open class Runtime private constructor(
    origin: String,
    val registry: Registry,
    private val plugin: RuntimePlugin?,
    private val http: Http,
    initialDocument: Element?,
    private val sheetRegistry: Registry = if (plugin == null) registry else registry.snapshot(),
) : ViewModel() {
    constructor(
        origin: String,
        registry: Registry = Registry(),
        plugin: RuntimePlugin? = null,
        headers: (URL, String) -> Map<String, String> = { _, _ -> emptyMap() },
        onResponse: (HttpResponse) -> Unit = {},
    ) : this(origin, registry, plugin, Http(headers, onResponse), null)

    val isSheet = initialDocument != null
    private var subscription: Job? = null
    private var navigationJob: Job? = null
    private var document by mutableStateOf(initialDocument)
    private val initial = URL(origin).resolve(origin)
    private var path = initial
    private sealed interface Move {
        data object Replace : Move
        data object Push : Move
        data object Refresh : Move
        data object Reset : Move
        class Tab(val entries: List<Visit>) : Move
    }
    private class Visit(val id: String, val url: URL, val screen: String? = null, val visitId: String = id) {
        val scroll = ScrollState(0)
        var choices: SelectionSnapshot? = null
    }
    private val visits = mutableListOf(Visit("root", initial))
    internal fun scrollFor(id: String) = visits.lastOrNull { it.visitId == id }?.scroll
    private val stacks = mutableMapOf<String, List<Visit>>()
    private var restoring = false
    var presented by mutableStateOf<Runtime?>(null)
        private set
    var discardConfirmation by mutableStateOf<Element?>(null)
    private var presenter: Runtime? = null
    val isPresented get() = presenter != null
    private var move: Move = Move.Refresh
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
        if (initialDocument == null) load()
    }

    /** Retire this runtime before changing accounts. The host owns the cookie store. */
    fun close() {
        if (!viewModelScope.isActive) return
        viewModelScope.cancel()
        closePresented()
        presenter = null
        visits.clear()
        stacks.clear()
        move = Move.Refresh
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
        if (isSheet && saving) return
        if (presented?.isSheet == true) {
            presented?.back()
            return
        }
        if (!canGoBack) {
            presenter?.requestDismissPresented()
            return
        }
        nav?.popBackStack() ?: run { localScreen = null; canGoBack = false }
    }

    fun dismissPresented() {
        if (presented?.let { it.isSheet && it.saving } == true) return
        closePresented()
    }

    private fun closePresented() {
        presented?.close()
        presented = null
    }

    fun requestDismissPresented() {
        val child = presented ?: return
        if (child.isSheet && child.saving) return
        val form = child.discardForm
        if (form != null && child.drafts.hasChanges(form, child.registry)) child.discardConfirmation = form
        else dismissPresented()
    }

    val discardForm: Element?
        get() {
            fun find(node: Element): Element? {
                if (node.tag == "form" && node["discard-title"].isNotEmpty()) return node
                node.children.forEach { child -> find(child)?.let { return it } }
                return null
            }
            return screen?.let(::find)
        }

    fun confirmDiscard() {
        if (isSheet && saving) return
        discardConfirmation = null
        presenter?.dismissPresented()
    }

    fun cancelDiscard() { discardConfirmation = null }

    internal suspend fun uploadFile(upload: String, filename: String, contentType: String, bytes: ByteArray, target: String?) {
        if (!viewModelScope.isActive || saving || loading || bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) return
        saving = true
        updateIssue = null
        try {
            val response = withContext(Dispatchers.IO) {
                val url = path.resolve(upload)
                val connection = http.connect(url, "$DOCUMENT, $FRAGMENT", "POST")
                try {
                    val boundary = UUID.randomUUID().toString()
                    val safeName = filename.replace(Regex("""[\p{Cntrl}"\\/]"""), "_")
                    val start = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\nContent-Type: $contentType\r\n\r\n".toByteArray()
                    val end = "\r\n--$boundary--\r\n".toByteArray()
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(start.size + bytes.size + end.size)
                    connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                    connection.outputStream.use { it.write(start); it.write(bytes); it.write(end) }
                    val status = connection.responseCode
                    val location = connection.getHeaderField("Location")
                    val redirect = if (status in 300..399 && !location.isNullOrBlank())
                        runCatching { connection.url.resolve(location) }.getOrNull() else null
                    val body = if (status == 200) connection.inputStream.bufferedReader().use { it.readText() } else null
                    Triple(HttpResponse(connection.url, status, connection.contentType, redirect), body, connection.contentType)
                } finally { connection.disconnect() }
            }
            http.onResponse(response.first)
            val redirect = response.first.redirect
            when {
                response.first.status == 303 && redirect != null ->
                    startNavigation(redirect, Move.Replace)
                response.first.status == 200 && response.third?.substringBefore(';')?.trim()
                    .equals(FRAGMENT, ignoreCase = true) -> {
                    val fragment = parseDocument(response.second.orEmpty())
                    if (!target.isNullOrBlank() && fragment["id"] == target) applyFragment(fragment)
                    else updateIssue = RuntimeIssue.UpdateRejected
                }
                else -> updateIssue = if (response.first.status in 400..499)
                    RuntimeIssue.UpdateRejected else RuntimeIssue.UpdateUnconfirmed
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            updateIssue = RuntimeIssue.UpdateUnconfirmed
        } finally { saving = false }
    }

    fun shareFile(path: String, label: String, context: Context) {
        viewModelScope.launch {
            try {
                val (name, mimeType, bytes) = withContext(Dispatchers.IO) {
                    val url = this@Runtime.path.resolve(path)
                    val connection = http.connect(url, "*/*")
                    try {
                        val status = connection.responseCode
                        withContext(Dispatchers.Main) {
                            http.onResponse(HttpResponse(connection.url, status,
                                connection.contentType?.substringBefore(';')?.trim(), null))
                        }
                        if (status != 200) throw HttpFailure(HttpResponse(connection.url, status,
                            connection.contentType?.substringBefore(';')?.trim(), null))
                        val contentType = connection.contentType?.substringBefore(';')?.trim() ?: "application/octet-stream"
                        val disposition = connection.getHeaderField("Content-Disposition")
                        val filename = disposition?.let { header ->
                            Regex("filename\\*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
                                .find(header)?.groupValues?.get(1)?.let { encoded ->
                                    runCatching { java.net.URLDecoder.decode(encoded, "UTF-8") }.getOrNull()
                                } ?: Regex("filename\\s*=\\s*\"?([^;\"]+)", RegexOption.IGNORE_CASE)
                                    .find(header)?.groupValues?.get(1)?.trim()
                        }?.takeIf(String::isNotBlank) ?: label.ifBlank { "download" }
                        val data = connection.inputStream.use { input ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (output.size() + count > 10 * 1024 * 1024) error("Download too large")
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                        Triple(filename, contentType, data)
                    } finally { connection.disconnect() }
                }
                val safeName = java.io.File(name).name.replace(Regex("""[\p{Cntrl}/\\]"""), "_").ifBlank { "download" }
                val file = withContext(Dispatchers.IO) {
                    val root = java.io.File(context.cacheDir, "bracket-shared").apply { mkdirs() }
                    root.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 24 * 60 * 60 * 1000 }
                        ?.forEach { it.deleteRecursively() }
                    val dir = java.io.File(root, UUID.randomUUID().toString()).apply { mkdirs() }
                    java.io.File(dir, safeName).apply { writeBytes(bytes) }
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.bracket.files", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newUri(context.contentResolver, safeName, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, label.ifBlank { "Share file" }).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                updateIssue = RuntimeIssue.Navigation
            }
        }
    }

    suspend fun previewFile(path: String, maxBytes: Int, mediaTypes: Set<String>): ByteArray? =
        withContext(Dispatchers.IO) {
            runCatching {
                require(path.isNotBlank() && maxBytes in 1..30_000_000)
                val url = this@Runtime.path.resolve(path)
                val connection = http.connect(url, mediaTypes.joinToString(","))
                try {
                    if (connection.responseCode != 200) return@runCatching null
                    val contentType = connection.contentType?.substringBefore(';')?.trim()?.lowercase()
                    if (contentType !in mediaTypes || connection.contentLengthLong > maxBytes) {
                        return@runCatching null
                    }
                    connection.inputStream.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > maxBytes) return@runCatching null
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }

    private fun receivePresentedRedirect(target: URL, push: Boolean) {
        if (presented == null) return
        closePresented()
        if (push) {
            startNavigation(target, Move.Push)
            return
        }
        val previous = visits.getOrNull(visits.lastIndex - 1)?.url
        when {
            canGoBack && previous == target -> {
                back()
                if (!loading) startNavigation(target, Move.Refresh)
            }
            path == target -> startNavigation(target, Move.Refresh)
            else -> startNavigation(target, Move.Replace)
        }
    }

    override fun onCleared() {
        closePresented()
    }

    internal val startRoute = "page/root/${Uri.encode(initial.toString())}"

    // A local push shares the document ID, but even repeated pushes of
    // the same screen must have distinct entries when the controller pops.
    private fun route(entry: Visit) = "page/${entry.id}/${Uri.encode(entry.url.toString())}" +
        if (entry.screen == null) "" else "?screen=${Uri.encode(entry.screen)}&visit=${entry.visitId}"

    internal fun attach(controller: NavHostController): () -> Unit {
        nav = controller
        val listener = NavController.OnDestinationChangedListener { _, _, args ->
            if (!viewModelScope.isActive || restoring) return@OnDestinationChangedListener
            val id = args?.getString("doc") ?: return@OnDestinationChangedListener
            val address = initial.resolve(requireNotNull(args.getString("url")))
            canGoBack = controller.previousBackStackEntry != null
            val local = args.getString("screen")
            val visitId = args.getString("visit") ?: id
            val index = visits.indexOfLast { it.visitId == visitId }
            if (index >= 0) visits.subList(index + 1, visits.size).clear()
            else visits.add(Visit(id, address, local, visitId))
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
                val local = when (direction) {
                    Move.Refresh -> localScreen
                    is Move.Tab -> direction.entries.lastOrNull()?.screen
                    else -> null
                }
                if (local != null) {
                    require(doc.children.any { it.tag == "screen" && it["id"] == local })
                }
                val live = plugin?.begin(doc)
                subscription?.cancel()
                reconnecting = false
                path = url
                updateIssue = null
                drafts = Drafts()
                document = doc
                if (direction == Move.Reset || direction is Move.Tab) {
                    if (direction == Move.Reset) stacks.clear()
                    visits.clear()
                    if (direction is Move.Tab) {
                        visits.addAll(direction.entries)
                        visits.lastOrNull()?.choices?.let { drafts.restore(it, screenFor(local), registry) }
                    }
                    if (visits.isEmpty()) visits.add(Visit(UUID.randomUUID().toString(), url))
                    documentId = visits.last().id
                    localScreen = visits.last().screen
                    canGoBack = visits.size > 1
                    nav?.let { controller ->
                        restoring = true
                        try {
                            controller.navigate(route(visits.first())) { popUpTo(controller.graph.id) }
                            visits.drop(1).forEach { controller.navigate(route(it)) }
                        } finally { restoring = false }
                    }
                } else if (direction != Move.Refresh) {
                    localScreen = null
                    canGoBack = false
                    documentId = UUID.randomUUID().toString()
                    nav?.let { controller ->
                        val top = controller.currentDestination
                        if (direction == Move.Replace && visits.isNotEmpty()) visits.removeAt(visits.lastIndex)
                        controller.navigate(route(Visit(documentId, path))) {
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

    private fun applyFragment(fragment: Element, submitted: Boolean = false, form: Element? = null): Boolean {
        val target = fragment["id"]
        val next = document?.replace(target, fragment)
        if (next === document) {
            Log.w("Bracket", "Missing patch target $target")
            return false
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
        return submitted && fragment.children.any {
            it.tag == "behavior" && it["trigger"] == "load" && it["action"] == "back"
        }
    }

    // Only a local push shares the current document's drafts and stream.
    fun follow(link: Element, form: Element? = null) {
        if (!viewModelScope.isActive || saving || loading || presented?.isSheet == true) return
        val postSheet = link["action"] == "present" && link["verb"] == "post" && link["presentation"] == "sheet"
        if (form == null && link["form"].isNotEmpty() && (link["action"] == "replace" || postSheet)) {
            val target = screen?.find(link["form"])?.takeIf { it.tag == "form" } ?: return
            return follow(link, target)
        }
        if (postSheet) {
            if (presented != null || form == null || link["href"].isBlank()) return
        } else when (link["action"]) {
            "back" -> return back()
            "present", "reset", "tab" -> {
                val key = link["href"].ifEmpty { return }
                val target = runCatching { path.resolve(key) }.getOrNull() ?: return
                when (link["action"]) {
                    "present" -> if (presented == null) {
                        presented = Runtime(target.toString(), registry, null, http, null, sheetRegistry)
                            .also { it.presenter = this }
                    }
                    "reset" -> {
                        var owner = this
                        while (true) owner = owner.presenter ?: break
                        owner.dismissPresented()
                        owner.startNavigation(target, Move.Reset)
                    }
                    else -> {
                        val current = screen?.children?.find { it.tag == "header" }?.get("stack").orEmpty()
                        if (current.isNotEmpty()) {
                            visits.lastOrNull()?.choices = drafts.snapshot(screen, registry)
                            stacks[current] = visits.toList()
                        }
                        val stack = if (key == current || link["root"] == "true") emptyList() else stacks[key].orEmpty()
                        startNavigation(stack.lastOrNull()?.url ?: target, Move.Tab(stack))
                    }
                }
                return
            }
            "navigate" -> {
                var target = runCatching { path.resolve(link["href"]) }.getOrNull() ?: return
                if (link["verb"] == "get" && form != null) {
                    val uri = Uri.parse(target.toString())
                    val fields = drafts.fields(form, registry)
                    val names = fields.map { it.first }.toSet()
                    val query = uri.encodedQuery?.split('&')?.filterNot {
                        Uri.decode(it.substringBefore('=')) in names
                    }?.joinToString("&")
                    val builder = uri.buildUpon().encodedQuery(query?.takeIf { it.isNotEmpty() })
                    fields.forEach { (key, value) -> builder.appendQueryParameter(key, value) }
                    target = path.resolve(builder.toString())
                }
                startNavigation(target, Move.Replace)
                return
            }
            "push" -> {
                val href = link["href"]
                if (href.startsWith("#")) {
                    val id = href.drop(1)
                    if (screenFor(id) != null) {
                        if (nav != null) {
                            nav?.navigate(route(Visit(documentId, path, id, UUID.randomUUID().toString())))
                        } else {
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
            var goBack = false
            var refreshAfterBack: URL? = null
            try {
                val fields = form?.let { drafts.fields(it, registry) }.orEmpty()
                val url = path.resolve(link["href"])
                if (postSheet) {
                    val doc = http.fetch(url, "POST", fields, expected = DOCUMENT)
                    if (!stale() && presented == null) {
                        presented = Runtime(url.toString(), sheetRegistry, null, http, doc)
                            .also { it.presenter = this@Runtime }
                    }
                    return@launch
                }
                val replacement = http.fetch(url, link["verb"].uppercase(), fields, plugin?.body(link))
                if (stale()) return@launch
                val target = link["target"]
                require(target.isNotEmpty() && replacement["id"] == target)
                goBack = applyFragment(replacement, submitted = true, form = form)
            } catch (e: Exception) {
                ensureActive()
                if (stale()) return@launch
                val response = (e as? HttpFailure)?.response
                when {
                    response?.status == 422 -> updateIssue = RuntimeIssue.UpdateRejected
                    // Retry only the GET if the next document fails.
                    !postSheet && response?.status == 303 && response.redirect != null -> {
                        if (link["verb"] == "post" && link["dismiss"] == "true" && presenter != null) {
                            presenter?.receivePresentedRedirect(response.redirect, link["redirect"] == "push")
                            return@launch
                        }
                        val previous = nav?.previousBackStackEntry?.arguments?.getString("url")
                        if (previous == response.redirect.toString()) {
                            goBack = true
                            refreshAfterBack = response.redirect
                        } else startNavigation(response.redirect, Move.Replace)
                    }
                    else -> updateIssue = RuntimeIssue.UpdateUnconfirmed
                }
            } finally {
                saving = false
            }
            if (goBack) {
                back()
                refreshAfterBack?.let { if (!loading) startNavigation(it, Move.Refresh) }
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
        composable("page/{doc}/{url}?screen={screen}&visit={visit}", arguments = listOf(
            navArgument("screen") { nullable = true },
            navArgument("visit") { nullable = true },
        )) { entry ->
            val args = entry.arguments
            if (args?.getString("doc") == runtime.documentId) Column {
                val screen = runtime.screenFor(args.getString("screen"))
                if (screen?.get("show-progress") == "true" && (runtime.loading || runtime.saving)) {
                    LinearProgressIndicator()
                }
                RuntimeNotice(runtime, labels)
                if (screen != null) CompositionLocalProvider(
                    LocalPageScroll provides runtime.scrollFor(args.getString("visit") ?: runtime.documentId)
                ) {
                    RuntimeContent(screen, runtime, scrollable = true, excludingTopLevel = excludingTopLevel)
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
    val context = androidx.compose.ui.platform.LocalContext.current
    HXMLView(root, enabled = !runtime.loading && !runtime.saving, scrollable = scrollable,
        excludingTopLevel = excludingTopLevel,
        registry = runtime.registry, drafts = runtime.drafts, follow = runtime::follow,
        uploadFile = runtime::uploadFile, shareFile = { path, label -> runtime.shareFile(path, label, context) },
        previewFile = runtime::previewFile)
}
