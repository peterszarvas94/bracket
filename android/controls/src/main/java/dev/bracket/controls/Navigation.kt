package dev.bracket.controls

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.bracket.renderer.Element
import dev.bracket.renderer.Registry
import dev.bracket.renderer.RenderContext

@OptIn(ExperimentalMaterial3Api::class)
internal fun Registry.installNavigation() {
    element(CONTROLS, "bar") { node ->
        TopAppBar(title = { Text(node["title"]) }, actions = { Children(node) }, windowInsets = WindowInsets(0))
    }
    container(CONTROLS, "form-tabs") { node -> NavigationItems(node, "tabs") }
    for (kind in listOf("tabs", "rail", "breadcrumbs", "bottom-bar", "drawer")) {
        element(CONTROLS, kind) { node -> NavigationItems(node, kind) }
    }
    element(CONTROLS, "fab") { node ->
        Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.BottomEnd) {
            Column { Children(node) }
            ExtendedFloatingActionButton(onClick = { if (enabled) node.press?.let(::send) },
                modifier = Modifier.padding(8.dp)) { Text("+  " + node["label"]) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RenderContext.NavigationItems(node: Element, kind: String) {
    val items = node.children.filter { it.tag == "item" && visible(it) }
    if (items.isEmpty()) return
    var selected by remember(node) { mutableIntStateOf(items.indexOfFirst { it["selected"] == "true" }.coerceAtLeast(0)) }
    var open by remember(node) { mutableStateOf(false) }
    val saved = if (kind == "tabs") drafts.activeTab(form, node) else null
    val current = items.indexOfFirst { it["id"] == saved && !registry.properties(it).disabled }
        .takeIf { it >= 0 } ?: selected.coerceAtMost(items.lastIndex)
    fun active(item: Element) = enabled && !registry.properties(item).disabled
    fun select(i: Int) {
        if (!active(items[i])) return
        selected = i
        if (kind == "tabs") drafts.selectTab(form, node, items[i])
        open = false
        items[i].press?.let(::send)
    }
    when (kind) {
        "tabs" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryScrollableTabRow(selectedTabIndex = current, edgePadding = 0.dp) {
                items.forEachIndexed { i, item ->
                    Tab(i == current, { select(i) }, enabled = active(item), text = { Text(item["label"]) })
                }
            }
            Children(items[current])
        }
        "rail" -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            NavigationRail(windowInsets = WindowInsets(0)) {
                items.forEachIndexed { i, item ->
                    NavigationRailItem(i == current, { select(i) }, enabled = active(item),
                        icon = { Text(item["label"].take(1)) }, label = { Text(item["label"]) })
                }
            }
            Column(Modifier.weight(1f)) { Children(items[current]) }
        }
        "breadcrumbs" -> Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, item ->
                if (i > 0) Text("/")
                TextButton(enabled = active(item), onClick = { select(i) }) { Text(item["label"]) }
            }
        }
        "bottom-bar" -> NavigationBar(windowInsets = WindowInsets(0)) {
            items.forEachIndexed { i, item ->
                NavigationBarItem(i == current, { select(i) }, enabled = active(item), icon = { Text(item["label"]) })
            }
        }
        "drawer" -> {
            TextButton(onClick = { open = true }, enabled = enabled) { Text(node["label"]) }
            if (open) Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                val state = rememberDrawerState(DrawerValue.Open)
                LaunchedEffect(state.currentValue) { if (state.isClosed) open = false }
                ModalNavigationDrawer(drawerState = state, drawerContent = {
                    ModalDrawerSheet(Modifier.fillMaxWidth(0.82f)) {
                        TextButton(onClick = { open = false }) { Text("Close") }
                        items.forEachIndexed { i, item ->
                            NavigationDrawerItem(label = { Text(item["label"]) }, selected = current == i, onClick = { select(i) })
                        }
                    }
                }) { Box(Modifier.fillMaxSize()) }
            }
        }
    }
}

internal fun Element.shareIntent(): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, this["text"]), null)

private fun externalIntent(href: String, mail: Boolean = false, phone: Boolean = false): Intent? {
    val uri = Uri.parse(href)
    if (href.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
    return when (uri.scheme) {
        "https" -> if (!uri.host.isNullOrBlank() && uri.userInfo == null)
            Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE) else null
        "mailto" -> if (mail && uri.isOpaque) Intent(Intent.ACTION_SENDTO, uri) else null
        "tel" -> if (phone && uri.isOpaque) Intent(Intent.ACTION_DIAL, uri) else null
        else -> null
    }
}

/** Register only for trusted documents. A custom action name keeps existing markup working. */
fun Registry.installExternalLinks(context: Context, action: String = "open-external",
                                  mail: Boolean = false, phone: Boolean = false) {
    val app = context.applicationContext
    behavior(action) { node ->
        externalIntent(node["href"], mail, phone)?.let { intent ->
            runCatching { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

internal fun Registry.installLinks() {
    element(CONTROLS, "link") { node ->
        externalIntent(node["href"])?.let { ExternalAction(node["label"], it) }
    }
    element(CONTROLS, "share") { node ->
        when {
            node["href"].isNotBlank() -> TextButton(
                enabled = enabled,
                onClick = { shareFile(node["href"], node["label"].ifBlank { "Share file" }) },
            ) { Text(node["label"].ifBlank { "Share file" }) }
            node["text"].isNotBlank() -> ExternalAction(node["label"], node.shareIntent())
        }
    }
}

@Composable private fun RenderContext.ExternalAction(label: String, intent: Intent) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    TextButton(enabled = enabled, onClick = { failed = runCatching { context.startActivity(intent) }.isFailure }) {
        Text(if (failed) "No app available" else label)
    }
}
