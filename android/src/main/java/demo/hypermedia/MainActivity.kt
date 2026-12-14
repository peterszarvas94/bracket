@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package demo.hypermedia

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
import dev.bracket.renderer.*
import dev.bracket.runtime.Runtime
import dev.bracket.datastar.Datastar

class ExpensesRuntime : Runtime(BuildConfig.ORIGIN, plugin = Datastar())

class MainActivity : ComponentActivity() {
    private val runtime by viewModels<ExpensesRuntime>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scheme = if (isSystemInDarkTheme()) BandcashDark else BandcashLight
            MaterialTheme(colorScheme = scheme) { App(runtime) }
        }
    }
}

const val BANDCASH = "urn:bandcash"
val Element.role get() = this[BANDCASH, "role"]
val Element.selected get() = this[BANDCASH, "selected"] == "true"
fun Element.part(role: String) = children.find { it.role == role }
private val Element.body get() = children.first { it.tag == "body" }

@Composable
private fun App(runtime: Runtime) {
    val root = runtime.root
    val sheet = runtime.screen?.takeIf { it.role == "sheet" }
    val header = root?.body?.children?.find { it.tag == "header" }
    val title = header?.part("title")?.text.orEmpty()
    val drawer = header?.part("drawer")
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val fab = root?.body?.part("fab")
    val listState = rememberLazyListState()
    val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val tabs = root?.body?.part("navigation")?.children.orEmpty()
    val home = tabs.firstOrNull()
    val enabled = !runtime.loading && !runtime.saving
    BackHandler(enabled = home != null && !home.selected && drawerState.isClosed) { home?.let { runtime.follow(it) } }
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
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary),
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
                }
            },
            bottomBar = {
                if (tabs.isNotEmpty()) NavigationBar {
                    for (link in tabs) {
                        NavigationBarItem(
                            selected = link.selected,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary),
                            enabled = enabled,
                            onClick = { if (!link.selected) runtime.selectTab(link) },
                            icon = { Glyph(link.role) },
                            label = { Text(link.text, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (fab != null) ExtendedFloatingActionButton(
                    onClick = { runtime.follow(fab) },
                    containerColor = MaterialTheme.colorScheme.primaryFixedDim,
                    contentColor = MaterialTheme.colorScheme.onPrimaryFixed,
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
                AnimatedContent(root, contentKey = { it?.get("id") }, label = "Page") { page ->
                    if (page != null) {
                        val body = page.body
                        if (body.part("facts") != null) Collection(body, listState, runtime)
                        else Overview(body, runtime)
                    }
                }
            }
        }
    }
    if (sheet != null) {
        ModalBottomSheet(onDismissRequest = runtime::back,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
                confirmValueChange = { it != SheetValue.Hidden || !runtime.saving })) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(sheet.body.children.first().part("title")?.text.orEmpty(), style = MaterialTheme.typography.headlineSmall)
                if (runtime.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                runtime.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                sheet.body.children.find { it.tag == "form" }?.let {
                    HXMLView(it, runtime.registry, runtime.drafts, runtime::follow)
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
    CenterAlignedTopAppBar(
        title = { Text(band, style = MaterialTheme.typography.titleMedium) },
        navigationIcon = { IconButton(onClick = openDrawer) { Glyph("menu", "Open navigation") } },
        actions = { IconButton(onClick = { scope.launch { state.animateToExpanded() } }) { Glyph("search", "Search") } }
    )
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
