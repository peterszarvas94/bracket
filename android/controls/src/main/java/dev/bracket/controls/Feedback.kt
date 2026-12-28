package dev.bracket.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.error
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.bracket.renderer.Registry
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt

internal fun Registry.installFeedback() {
    element(CONTROLS, "rich-text") { node ->
        val content = buildAnnotatedString {
            for (child in node.children) {
                if (child.tag != "text" || !visible(child)) continue
                if (child["weight"] == "bold") pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(registry.properties(child).text)
                if (child["weight"] == "bold") pop()
            }
        }
        Text(content)
    }
    element(CONTROLS, "icon") { node ->
        val image = symbol(node["name"])
        if (image != null) Icon(image, node["label"].ifEmpty { null })
        else Text(node["glyph"].ifEmpty { "●" }, modifier = Modifier.semantics {
            contentDescription = node["label"].ifEmpty { node["glyph"] }
        })
    }
    element(CONTROLS, "badge") { node ->
        Text(node.text, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 9.dp, vertical = 4.dp))
    }
    element(CONTROLS, "progress") { node ->
        val value = feedbackValue(attribute(node, "value"), 0f, 1f)
        LinearProgressIndicator(progress = { value },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = node["label"].ifEmpty { "Progress" } })
    }
    element(CONTROLS, "spinner") { node ->
        CircularProgressIndicator(modifier = Modifier.semantics {
            contentDescription = node["label"].ifEmpty { "Loading" }
        })
    }
    element(CONTROLS, "gauge") { node ->
        val value = feedbackValue(attribute(node, "value"), 0f, 100f)
        Column(Modifier.semantics { contentDescription = "${node["label"]}: ${value.roundToInt()} of 100" }) {
            Text("${value.roundToInt()} / 100", style = MaterialTheme.typography.labelMedium)
            LinearProgressIndicator(progress = { value / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
    element(CONTROLS, "empty") { node ->
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(node["glyph"].ifEmpty { "□" }, style = MaterialTheme.typography.headlineMedium)
            Text(node["title"].ifEmpty { node.text }, style = MaterialTheme.typography.titleMedium)
            if (node["message"].isNotEmpty()) Text(node["message"], color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    element(CONTROLS, "notice") { node ->
        val colors = MaterialTheme.colorScheme
        val problem = node["tone"] == "error"
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (problem) colors.errorContainer else colors.secondaryContainer)
            .semantics(mergeDescendants = true) {
                if (problem) error(node.text)
                if (node["announce"] == "true") liveRegion = LiveRegionMode.Polite
            }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (problem) Icon(Icons.Outlined.ErrorOutline, null, tint = colors.onErrorContainer)
            Text(node.text, color = if (problem) colors.onErrorContainer else colors.onSecondaryContainer)
        }
    }
    element(CONTROLS, "chart") { node ->
        val bars = node.children.filter { visible(it) }
        Column(Modifier.fillMaxWidth().semantics {
            contentDescription = bars.joinToString { "${it["label"]}: ${feedbackValue(attribute(it, "value"), 0f, 100f).roundToInt()}" }
        }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (bar in bars) {
                val value = feedbackValue(attribute(bar, "value"), 0f, 100f)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(bar["label"].ifEmpty { bar.text }, modifier = Modifier.width(76.dp))
                    LinearProgressIndicator(progress = { value / 100f }, modifier = Modifier.weight(1f))
                    Text(" ${value.roundToInt()}")
                }
            }
        }
    }
}

private fun feedbackValue(raw: String, low: Float, high: Float): Float =
    raw.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(low, high) ?: low
