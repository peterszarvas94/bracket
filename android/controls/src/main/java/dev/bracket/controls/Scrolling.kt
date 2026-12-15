package dev.bracket.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.bracket.renderer.Element
import dev.bracket.renderer.Registry
import dev.bracket.renderer.RenderContext
import kotlinx.coroutines.launch

internal fun Registry.installScrolling() {
    container(CONTROLS, "disclosure") { node ->
        var open by remember { mutableStateOf(node["open"] == "true") }
        Column {
            TextButton(enabled = enabled, onClick = { open = !open }) {
                Text((if (open) "⌄ " else "› ") + node["label"])
            }
            if (open) Column(Modifier.padding(start = 16.dp)) { Children(node) }
        }
    }
    container(CONTROLS, "accordion") { node ->
        var open by remember { mutableIntStateOf(-1) }
        Column {
            node.children.forEachIndexed { index, child ->
                if (visible(child)) {
                    TextButton(enabled = enabled && !registry.properties(child).disabled, onClick = { open = if (open == index) -1 else index }) {
                        Text((if (open == index) "⌄ " else "› ") + child["label"])
                    }
                    if (open == index) Column(Modifier.padding(start = 16.dp)) { Render(child) }
                }
            }
        }
    }
    container(CONTROLS, "scroll") { node -> ScrollControl(node) }
    container(CONTROLS, "safe-area") { node ->
        val (inset, content) = node.children.partition { it["inset"] == "true" }
        val top = node["edge"] == "top"
        Column(Modifier.fillMaxWidth().height(node.heightLimit(120f)).safeDrawingPadding()) {
            if (top) inset.forEach { Render(it) }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content.forEach { Render(it) }
            }
            if (!top) inset.forEach { Render(it) }
        }
    }
    container(CONTROLS, "pager") { node -> PagerControl(node) }
    container(CONTROLS, "carousel") { node ->
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Children(node)
        }
    }
    container(CONTROLS, "refresh") { node -> RefreshControl(node) }
    container(CONTROLS, "collapsing-toolbar") { node -> CollapsingToolbarControl(node) }
}

@Composable private fun RenderContext.ScrollControl(node: Element) {
    val horizontal = node["axis"] == "horizontal"
    val state = rememberScrollState()
    val positions = remember(node) { mutableMapOf<String, Int>() }
    val scope = rememberCoroutineScope()
    val maxHeight = node.heightLimit(1f)
    Column {
        if (node["scroll-to"].isNotEmpty()) {
            TextButton(enabled = enabled, onClick = {
                positions[node["scroll-to"]]?.let { scope.launch { state.animateScrollTo(it.coerceAtLeast(0)) } }
            }) { Text(node["scroll-label"].ifEmpty { "Scroll to item" }) }
        }
        if (horizontal) {
            Row(Modifier.horizontalScroll(state)) {
                node.children.forEachIndexed { index, child ->
                    val id = child["id"].ifEmpty { "scroll-item-$index" }
                    Box(Modifier.onGloballyPositioned { positions[id] = it.positionInParent().x.toInt() }) { Render(child) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().height(maxHeight)) {
                Column(Modifier.weight(1f).verticalScroll(state)) {
                    node.children.forEachIndexed { index, child ->
                        val id = child["id"].ifEmpty { "scroll-item-$index" }
                        Box(Modifier.fillMaxWidth().onGloballyPositioned {
                            positions[id] = it.positionInParent().y.toInt()
                        }) { Render(child) }
                    }
                }
                Scrollbar(state, Modifier.fillMaxHeight().width(4.dp))
            }
        }
    }
}

@Composable private fun Scrollbar(state: androidx.compose.foundation.ScrollState, modifier: Modifier) {
    Canvas(modifier.padding(vertical = 2.dp)) {
        val total = state.maxValue + state.viewportSize
        if (total <= 0 || state.maxValue == 0) return@Canvas
        val thumb = (size.height * state.viewportSize / total).coerceAtLeast(18.dp.toPx())
        val y = (size.height - thumb).coerceAtLeast(0f) * state.value / state.maxValue
        drawRoundRect(Color.Gray.copy(alpha = 0.7f), Offset(0f, y), Size(size.width, thumb),
            cornerRadius = CornerRadius(size.width / 2))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun RenderContext.PagerControl(node: Element) {
    val pages = node.children.filter { visible(it) }
    if (pages.isEmpty()) return
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val height = (node["height"].toFloatOrNull()?.takeIf(Float::isFinite) ?: 220f).coerceIn(120f, 800f).dp
    Column(Modifier.height(height)) {
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = enabled) { page -> Render(pages[page]) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = enabled && pager.currentPage > 0, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
            }) { Text("Previous") }
            Text("${pager.currentPage + 1} of ${pages.size}")
            TextButton(enabled = enabled && pager.currentPage < pages.lastIndex, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }) { Text("Next") }
        }
    }
}

private fun Element.heightLimit(min: Float) =
    (this["max-height"].toFloatOrNull()?.takeIf(Float::isFinite) ?: 320f).coerceIn(min, 2048f).dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RenderContext.RefreshControl(node: Element) {
    val action = node.children.firstOrNull { it.tag == "behavior" }
    PullToRefreshBox(isRefreshing = false, onRefresh = { action?.let(::send) },
        modifier = Modifier.fillMaxWidth().height(node.heightLimit(120f))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Children(node) }
    }
}

@Composable private fun RenderContext.CollapsingToolbarControl(node: Element) {
    val density = LocalDensity.current
    val height = node.heightLimit(160f)
    val expanded = (node["expanded-height"].toFloatOrNull()?.takeIf(Float::isFinite) ?: 160f).coerceIn(96f, 320f).dp.coerceAtMost(height - 48.dp)
    val collapsed = 64.dp
    val rangePx = with(density) { expanded.toPx() - collapsed.toPx() }
    var collapsePx by remember { mutableFloatStateOf(0f) }
    val connection = remember(rangePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val old = collapsePx
                collapsePx = (collapsePx - available.y).coerceIn(0f, rangePx)
                return Offset(0f, -(collapsePx - old))
            }
        }
    }
    val toolbarHeight = with(density) { (rangePx + collapsed.toPx() - collapsePx).toDp() }
    Column(Modifier.fillMaxWidth().height(height).nestedScroll(connection)) {
        Surface(tonalElevation = 3.dp) {
            Text(node["title"], Modifier.fillMaxWidth().height(toolbarHeight).padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) { Children(node) }
    }
}
