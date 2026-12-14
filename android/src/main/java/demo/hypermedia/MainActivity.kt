@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package demo.hypermedia

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val runtime by viewModels<Runtime>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else if (dark) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = scheme) { App(runtime) }
        }
    }
}

val Element.role get() = this["style"].substringBefore(' ')
val Element.selected get() = "selected" in this["style"].split(' ')
fun Element.part(role: String) = children.find { it.role == role }
private val Element.body get() = children.first { it.tag == "body" }

@Composable
private fun App(runtime: Runtime) {
    val screen = runtime.screen
    val root = runtime.root
    val header = screen?.body?.children?.find { it.tag == "header" }
    val title = header?.part("title")?.text.orEmpty()
    val drawer = header?.part("drawer")
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val fab = screen?.body?.part("fab")
    val listState = rememberLazyListState()
    val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val tabs = root?.body?.part("navigation")?.children.orEmpty()
    val showTabs = screen === root || tabs.any { it["href"] == "#${screen?.get("id")}" }
    val enabled = !runtime.loading && !runtime.saving
    BackHandler(enabled = runtime.canGoBack) { runtime.back() }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawer != null,
        drawerContent = {
            // Keep the sheet measured even while a pushed screen hides the menu.
            ModalDrawerSheet(drawerState = drawerState) {
                if (drawer != null) Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(title, Modifier.padding(24.dp), style = MaterialTheme.typography.titleLarge)
                    for (link in drawer.children) {
                        NavigationDrawerItem(
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                            label = { Text(link.text) },
                            icon = { Glyph(link.role) },
                            selected = link.selected,
                            onClick = {
                                scope.launch {
                                    drawerState.close()
                                    if (!link.selected) runtime.follow(link)
                                }
                            }
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                if (drawer != null) {
                    PageSearch(title, drawer.children, { scope.launch { drawerState.open() } }, runtime::follow)
                } else if (header != null) {
                    TopAppBar(
                        title = { Text(title) },
                        navigationIcon = {
                            IconButton(onClick = runtime::back, enabled = !runtime.saving) { Glyph("back", "Back") }
                        }
                    )
                }
            },
            bottomBar = {
                if (showTabs && tabs.isNotEmpty()) NavigationBar {
                    for (link in tabs) {
                        val selected = link["href"] == "#${screen?.get("id")}"
                        NavigationBarItem(
                            selected = selected,
                            enabled = enabled,
                            onClick = { if (!selected) runtime.selectTab(link) },
                            icon = { Glyph(link.role) },
                            label = { Text(link.text) }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (fab != null) ExtendedFloatingActionButton(
                    onClick = { runtime.follow(fab) },
                    expanded = atTop,
                    icon = { Glyph("add", if (atTop) null else fab.text) },
                    text = { Text(fab.text) }
                )
            }
        ) { padding ->
            Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
                if (runtime.loading || runtime.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                runtime.error?.let { message ->
                    Snackbar(
                        modifier = Modifier.padding(16.dp),
                        action = { TextButton(onClick = runtime::load, enabled = enabled) { Text("Reconnect") } }
                    ) { Text(message) }
                }
                AnimatedContent(screen, contentKey = { it?.get("id") }, label = "Page") { page ->
                    if (page != null) {
                        val body = page.body
                        when {
                            body.part("facts") != null -> Collection(body, listState, runtime)
                            body.part("preview") != null -> LazyColumn {
                                items(body.part("preview")!!.children) { fact ->
                                    ListItem(headlineContent = { Text(fact.children.first().text) },
                                        trailingContent = { Text(fact.children.last().text) })
                                }
                            }
                            else -> body.children.find { it.tag == "form" }?.let { Form(it, runtime) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageSearch(band: String, links: List<Element>, openDrawer: () -> Unit, follow: (Element) -> Unit) {
    val state = rememberSearchBarState()
    val query = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    val results = links.filter { it.text.contains(query.text, ignoreCase = true) }
    fun close(link: Element? = null) {
        scope.launch {
            state.animateToCollapsed()
            if (link != null && !link.selected) follow(link)
        }
    }
    val expanded = state.currentValue == SearchBarValue.Expanded
    LaunchedEffect(expanded) { if (!expanded) query.clearText() }
    val input: @Composable () -> Unit = {
        SearchBarDefaults.InputField(
            textFieldState = query,
            searchBarState = state,
            onSearch = { results.firstOrNull()?.let { close(it) } },
            placeholder = { Text(if (expanded) "Find a page" else "Search $band") },
            leadingIcon = {
                if (expanded) IconButton(onClick = { close() }) { Glyph("back", "Back") }
                else IconButton(onClick = openDrawer) { Glyph("menu", "Open navigation") }
            },
            trailingIcon = {
                if (query.text.isNotEmpty()) IconButton(onClick = { query.clearText() }) { Glyph("close", "Clear") }
                else Glyph("search")
            }
        )
    }
    TopSearchBar(state = state, inputField = input)
    ExpandedFullScreenSearchBar(state = state, inputField = input) {
        LazyColumn {
            if (results.isEmpty()) item { ListItem(headlineContent = { Text("No pages found") }) }
            items(results, key = { it["href"] }) { link ->
                ListItem(
                    modifier = Modifier.clickable { close(link) },
                    leadingContent = { Glyph(link.role) },
                    headlineContent = { Text(link.text) }
                )
            }
        }
    }
}
