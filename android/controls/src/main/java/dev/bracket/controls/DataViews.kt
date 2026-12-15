package dev.bracket.controls

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.bracket.renderer.Element
import dev.bracket.renderer.Registry
import dev.bracket.renderer.RenderContext
import kotlinx.coroutines.launch

internal fun Registry.installDataViews() {
    element(CONTROLS, "table") { node -> DataTable(node) }
    element(CONTROLS, "tree") { node -> DataTree(node) }
    element(CONTROLS, "pages") { node -> DataPages(node) }
    element(CONTROLS, "reorder") { node -> DataReorder(node) }
    element(CONTROLS, "swipe") { node -> DataSwipe(node) }
    element(CONTROLS, "sticky-list") { node -> DataSticky(node) }
}

private fun Element.dataRows() = children.flatMap { if (it.tag == "items") it.children else listOf(it) }
    .filter { it.tag == "item" }
private fun Element.displayLabel() = text.ifEmpty { this["label"] }
private fun stableKeys(rows: List<Element>) = buildList {
    val used = mutableSetOf<String>()
    rows.forEachIndexed { index, row ->
        val base = row["key"].ifEmpty { row["id"].ifEmpty { "index:$index" } }
        var candidate = base
        var suffix = 1
        while (!used.add(candidate)) {
            candidate = "$base#${suffix++}"
        }
        add(candidate)
    }
}

@Composable private fun RenderContext.DataTable(node: Element) {
    val headings = node.children.firstOrNull { it.tag == "headers" }?.children
        ?: node.children.filter { it.tag == "header" }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Column {
            Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp)) {
                headings.forEach { Text(it.displayLabel(), Modifier.width(128.dp).padding(end = 12.dp), style = MaterialTheme.typography.titleSmall) }
            }
            node.dataRows().filter { visible(it) }.forEach { row ->
                Row(Modifier.padding(10.dp)) { row.children.forEach { Box(Modifier.width(128.dp).padding(end = 12.dp)) { Render(it) } } }
                HorizontalDivider()
            }
        }
    }
}

@Composable private fun RenderContext.DataTree(node: Element) {
    Column {
        node.children.forEach { child -> if (visible(child)) TreeNode(child, 0) }
    }
}

@Composable private fun RenderContext.TreeNode(node: Element, depth: Int) {
    if (!visible(node)) return
    var expanded by remember(node) { mutableStateOf(true) }
    val titleIndex = if (node.tag == "view") node.children.indexOfFirst { it.tag == "text" }.takeIf { it >= 0 } else null
    val branches = node.children.filterIndexed { index, _ -> index != titleIndex }
    Column {
        Row(Modifier.padding(start = (depth.coerceAtMost(12) * 16).dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (branches.isNotEmpty()) TextButton(onClick = { expanded = !expanded }, enabled = enabled) { Text(if (expanded) "▾" else "▸") }
            when {
                titleIndex != null -> Render(node.children[titleIndex])
                node.tag == "text" -> Render(node)
                else -> Text(node.displayLabel())
            }
        }
        if (expanded) branches.forEach { TreeNode(it, depth + 1) }
    }
}

@Composable private fun RenderContext.DataPages(node: Element) {
    val rows = node.dataRows().filter { visible(it) }
    val size = node["page-size"].toIntOrNull()?.coerceIn(1, 100) ?: 4
    val pages = maxOf(1, (rows.size + size - 1) / size)
    var page by remember(node) { mutableIntStateOf(0) }
    LaunchedEffect(pages) { page = page.coerceIn(0, pages - 1) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.drop(page * size).take(size).forEach { Render(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { page = (page - 1).coerceAtLeast(0) }, enabled = enabled && page > 0) { Text("Previous") }
            Text("Page ${page + 1} of $pages", Modifier.padding(top = 12.dp))
            TextButton(onClick = { page = (page + 1).coerceAtMost(pages - 1) }, enabled = enabled && page < pages - 1) { Text("Next") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun RenderContext.DataReorder(node: Element) {
    val rows = node.dataRows().filter { visible(it) }
    val keys = stableKeys(rows)
    val orderState = remember(node) { mutableStateOf(keys) }
    var order by orderState
    LaunchedEffect(keys) { order = order.filter { it in keys } + keys.filter { it !in order } }
    val byKey = rows.mapIndexed { i, row -> keys[i] to row }.toMap()
    LazyColumn(Modifier.heightIn(max = 240.dp)) {
        itemsIndexed(order, key = { _, key -> key }) { index, key ->
            val row = byKey[key] ?: return@itemsIndexed
            Row(Modifier.animateItem().pointerInput(key, enabled) {
                if (enabled) {
                    var accumulated = 0f
                    detectDragGesturesAfterLongPress(onDragStart = { accumulated = 0f }, onDrag = { change, amount ->
                        accumulated += amount.y
                        val threshold = 48.dp.toPx()
                        if (accumulated > threshold || accumulated < -threshold) {
                            val currentOrder = orderState.value
                            val current = currentOrder.indexOf(key)
                            if (current >= 0 && currentOrder.size > 1) {
                                val next = (current + if (accumulated > 0) 1 else -1).coerceIn(0, currentOrder.lastIndex)
                                if (next != current) orderState.value = currentOrder.toMutableList().also { it.add(next, it.removeAt(current)) }
                            }
                            accumulated = 0f
                        }
                        change.consume()
                    })
                }
            }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Render(row) }
                Row {
                    TextButton(onClick = { order = order.toMutableList().also { it.add((index - 1).coerceAtLeast(0), it.removeAt(index)) } }, enabled = enabled && index > 0) { Text("↑") }
                    TextButton(onClick = { order = order.toMutableList().also { it.add((index + 1).coerceAtMost(it.lastIndex), it.removeAt(index)) } }, enabled = enabled && index < order.lastIndex) { Text("↓") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RenderContext.DataSwipe(node: Element) {
    node.dataRows().forEach { row ->
        val action = row.children.firstOrNull { it.tag == "behavior" } ?: row.press
        if (visible(row)) key(row) {
            val state = rememberSwipeToDismissBoxState()
            val scope = rememberCoroutineScope()
            SwipeToDismissBox(
                state = state,
                backgroundContent = {
                    if (action != null) Text(row["action-label"].ifEmpty { "Action" },
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer).padding(16.dp))
                },
                enableDismissFromStartToEnd = false,
                gesturesEnabled = enabled && action != null && !registry.properties(row).disabled,
                onDismiss = {
                    action?.let(::send)
                    scope.launch { state.reset() }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Children(row) } }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun RenderContext.DataSticky(node: Element) {
    LazyColumn(Modifier.heightIn(max = 240.dp)) {
        node.children.filter { it.tag == "section" && visible(it) }.forEach { section ->
            val title = section.children.firstOrNull { it.tag == "section-title" }
            if (title != null && visible(title)) stickyHeader { Surface(Modifier.fillMaxWidth()) { Render(title) } }
            itemsIndexed(section.children.filter { it.tag != "section-title" && visible(it) }) { _, item ->
                Box(Modifier.padding(vertical = 10.dp)) { Render(item) }
            }
        }
    }
}
