package dev.bracket.controls

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.bracket.renderer.Registry

internal fun Registry.installLayouts() {
    container(CONTROLS, "grid") { node ->
        val columns = node["columns"].toIntOrNull()?.coerceIn(1, 6) ?: 2
        val gap = node["gap"].safeDp(8)
        val children = node.children.filter { visible(it) }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            children.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { child -> Box(Modifier.weight(1f)) { Render(child) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    container(CONTROLS, "overlay") { node ->
        Box(contentAlignment = node["alignment"].alignment()) {
            node.children.filter { visible(it) }.forEach { Render(it) }
        }
    }
    container(CONTROLS, "wrap") { node ->
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(node["gap"].safeDp(8)),
            verticalArrangement = Arrangement.spacedBy(node["gap"].safeDp(8))) {
            node.children.filter { visible(it) }.forEach { Render(it) }
        }
    }
    container(CONTROLS, "split") { node ->
        val panels = node.children.filter { visible(it) }
        if (node["compact"] == "true" && panels.size == 2) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val limit = (maxWidth - 12.dp).coerceAtLeast(0.dp) / 2
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Render(panels[0]) }
                    Box(Modifier.widthIn(max = limit)) { Render(panels[1]) }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                panels.forEach { child -> Box(Modifier.weight(1f)) { Render(child) } }
            }
        }
    }
    container(CONTROLS, "resizable") { node ->
        var fraction by remember { mutableFloatStateOf(0.5f) }
        val panels = node.children.filter { visible(it) }.take(2)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val parentWidth = maxWidth
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                panels.firstOrNull()?.let { Box(Modifier.weight(fraction)) { Render(it) } }
                Box(Modifier.width(48.dp).heightIn(min = 80.dp).pointerInput(enabled, parentWidth) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, amount ->
                        change.consume()
                        fraction = (fraction + amount.x / parentWidth.toPx().coerceAtLeast(1f)).coerceIn(0.25f, 0.75f)
                    }
                }) {
                    Box(Modifier.width(4.dp).height(72.dp).align(androidx.compose.ui.Alignment.Center)
                        .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)))
                }
                panels.getOrNull(1)?.let { Box(Modifier.weight(1f - fraction)) { Render(it) } }
            }
        }
    }
    container(CONTROLS, "fieldset") { node ->
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (node["label"].isNotEmpty()) Text(node["label"], style = MaterialTheme.typography.titleMedium)
                Children(node)
            }
        }
    }
    container(CONTROLS, "dynamic-color") { node ->
        val context = LocalContext.current
        val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else MaterialTheme.colorScheme
        MaterialTheme(colorScheme = scheme) { Children(node) }
    }
}

private fun String.safeDp(fallback: Int) =
    toFloatOrNull()?.takeIf { it.isFinite() && it in 0f..128f }?.dp ?: fallback.dp

private fun String.alignment() = when (this) {
    "top" -> androidx.compose.ui.Alignment.TopCenter
    "bottom" -> androidx.compose.ui.Alignment.BottomCenter
    "leading" -> androidx.compose.ui.Alignment.CenterStart
    "trailing" -> androidx.compose.ui.Alignment.CenterEnd
    "top-leading" -> androidx.compose.ui.Alignment.TopStart
    "top-trailing" -> androidx.compose.ui.Alignment.TopEnd
    "bottom-leading" -> androidx.compose.ui.Alignment.BottomStart
    "bottom-trailing" -> androidx.compose.ui.Alignment.BottomEnd
    else -> androidx.compose.ui.Alignment.Center
}
