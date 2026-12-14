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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val runtime by viewModels<Runtime>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else if (dark) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = scheme) { App(runtime) }
        }
    }
}

@Composable
private fun App(runtime: Runtime) {
    BackHandler(enabled = runtime.canGoBack) { runtime.back() }
    val states = rememberSaveableStateHolder()
    AnimatedContent(runtime.screen, contentKey = { it?.get("id") }, label = "Screen") { screen ->
        Screen(screen, runtime, states)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Screen(screen: Element?, runtime: Runtime, states: SaveableStateHolder) {
    val children = screen?.children?.firstOrNull { it.tag == "body" }?.children.orEmpty()
    val header = children.find { it.tag == "header" }
    val navigation = children.find { it["style"] == "navigation" }
    val fab = children.find { it["style"] == "fab" }
    val enabled = !runtime.saving && !runtime.loading
    val drawer = header?.children?.find { it["style"] == "drawer" }
    val title = header?.children?.find { it["style"] == "title" }?.text.orEmpty()
    Drawer(drawer, title, navigation, runtime) { openDrawer ->
        Scaffold(
            topBar = {
                if (header != null) {
                    val back = header.children.find { it["action"] == "back" }
                    val menu = header.children.find { it["style"] == "menu" }
                    TopAppBar(
                        title = { Text(title, Modifier.semantics { heading() }) },
                        navigationIcon = {
                            if (back != null) IconButton(onClick = { runtime.follow(back) }, enabled = enabled) {
                                Glyph("back", back.text)
                            } else if (drawer != null) IconButton(onClick = openDrawer) {
                                Glyph("menu", "Open navigation")
                            }
                        },
                        actions = { if (menu != null) Overflow(menu, runtime, enabled) }
                    )
                }
            },
            bottomBar = {
                if (navigation != null) NavigationBar {
                    for (tab in navigation.children) {
                        val styles = tab["style"].split(' ')
                        val selected = "selected" in styles
                        NavigationBarItem(
                            selected = selected,
                            enabled = enabled,
                            onClick = { if (!selected) runtime.follow(tab) },
                            icon = { Glyph(styles.first()) },
                            label = { Text(tab.text) }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (fab != null) ExtendedFloatingActionButton(
                    onClick = { runtime.follow(fab) },
                    icon = { Glyph("add") },
                    text = { Text(fab.text) }
                )
            }
        ) { padding ->
            val selected = navigation?.children?.find { it["style"].contains("selected") }
            states.SaveableStateProvider(selected?.get("href") ?: screen?.get("id") ?: "loading") {
                Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
                    if (runtime.loading || runtime.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    runtime.error?.let {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(it, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = runtime::load, enabled = enabled) { Text("Reconnect") }
                        }
                    }
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                            .padding(top = 8.dp, bottom = if (fab == null) 24.dp else 96.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        for (node in children) {
                            if (node !== header && node !== navigation && node !== fab) Render(node, runtime)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Drawer(
    drawer: Element?, title: String, navigation: Element?, runtime: Runtime,
    content: @Composable (() -> Unit) -> Unit
) {
    if (drawer == null) {
        content {}
        return
    }
    val state = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = state,
        drawerContent = {
            ModalDrawerSheet(drawerState = state) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    Text(title, Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
                    for (group in listOfNotNull(navigation, drawer)) {
                        if (group === drawer) HorizontalDivider(Modifier.padding(16.dp))
                        for (link in group.children) {
                            val styles = link["style"].split(' ')
                            NavigationDrawerItem(
                                label = { Text(link.text) },
                                selected = "selected" in styles,
                                icon = { Glyph(styles.first()) },
                                onClick = {
                                    scope.launch {
                                        state.close()
                                        if ("selected" !in styles) runtime.follow(link)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { content { scope.launch { state.open() } } }
}

@Composable
private fun Overflow(menu: Element, runtime: Runtime, enabled: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled) { Glyph("more", "More options") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (choice in menu.children) {
                DropdownMenuItem(
                    text = { Text(choice.text) },
                    leadingIcon = {
                        if (choice["style"] == "selected") Glyph("tick", "Selected")
                        else Spacer(Modifier.size(24.dp))
                    },
                    onClick = {
                        expanded = false
                        runtime.follow(choice)
                    }
                )
            }
        }
    }
}
