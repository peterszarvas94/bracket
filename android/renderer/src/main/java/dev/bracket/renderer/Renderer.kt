package dev.bracket.renderer

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Properties(var text: String) {
    var visible = true
    var disabled = false
    var input: String? = null
    var edit: ((String) -> Unit)? = null
}

typealias Renderer = @Composable RenderContext.(Element) -> Unit

class Registry {
    internal val elements = mutableMapOf<String, Renderer>()
    private val attributes = mutableMapOf<String, (String, Properties) -> Unit>()
    internal val behaviors = mutableMapOf<String, (Element) -> Unit>()

    fun element(namespace: String, name: String, render: Renderer) {
        require(elements.putIfAbsent(qualified(namespace, name), render) == null) { "Duplicate element $name" }
    }

    fun attribute(namespace: String, name: String, apply: (String, Properties) -> Unit) {
        require(attributes.putIfAbsent(qualified(namespace, name), apply) == null) { "Duplicate attribute $name" }
    }

    fun behavior(action: String, run: (Element) -> Unit) {
        require(behaviors.putIfAbsent(action, run) == null) { "Duplicate behavior $action" }
    }

    fun properties(node: Element) = Properties(node.text).also { props ->
        for ((key, value) in node.attributes) attributes[key]?.invoke(value, props)
    }
}

class Drafts {
    private val edits = mutableStateMapOf<Pair<String, String>, String>()
    fun clear(id: String) { edits.keys.removeAll { it.first == id } }
    fun value(form: Element?, field: Element) = edits[form?.get("id").orEmpty() to field["name"]] ?: field["value"]
    fun edit(form: Element?, field: Element, value: String) {
        edits[form?.get("id").orEmpty() to field["name"]] = value
    }
}

class RenderContext internal constructor(
    val registry: Registry,
    val drafts: Drafts,
    val form: Element?,
    private val styles: Map<String, Element>,
    private val follow: (Element, Element?) -> Unit,
    val enabled: Boolean,
) {
    fun send(action: Element) {
        if (!enabled) return
        val run = registry.behaviors[action["action"]]
        if (run != null) run(action) else follow(action, form)
    }

    @Composable fun Children(node: Element) {
        val next = if (node.tag == "form") RenderContext(registry, drafts, node, styles, follow, enabled) else this
        for ((i, child) in node.children.withIndex()) {
            key(child.attributes["id"] ?: child.attributes["key"] ?: i) { next.Render(child) }
        }
    }

    @Composable fun Render(node: Element) {
        if (node.tag in listOf("styles", "style", "behavior")) return
        val props = registry.properties(node)
        if (!props.visible) return
        val custom = registry.elements[node.tag]
        if (custom != null) {
            custom(this, node)
            return
        }
        val style = buildMap {
            for (id in node["style"].split(' ')) styles[id]?.let { putAll(it.attributes) }
        }
        val enabled = this.enabled && !props.disabled
        val focus = LocalFocusManager.current
        val action = node.press
        var confirming by remember(action) { mutableStateOf(false) }
        fun press() {
            if (action == null) return
            focus.clearFocus()
            if (action["action"] == "alert") confirming = true else send(action)
        }
        if (confirming && action != null) {
            val cancel = action.children.find { it[ALERT, "style"] == "cancel" }
            val confirm = action.children.find { it[ALERT, "style"] != "cancel" }
            AlertDialog(onDismissRequest = { confirming = false },
                title = { Text(action[ALERT, "title"]) }, text = { Text(action[ALERT, "message"]) },
                dismissButton = { if (cancel != null) TextButton(onClick = { confirming = false }) { Text(cancel[ALERT, "label"]) } },
                confirmButton = {
                    if (confirm != null) TextButton(enabled = enabled, onClick = { confirming = false; send(confirm) }) {
                        Text(confirm[ALERT, "label"])
                    }
                })
        }
        val modifier = Modifier.padding((style["padding"]?.toFloatOrNull() ?: 0f).dp)
        val value = props.input ?: drafts.value(form, node)
        val edit = props.edit ?: { text: String -> drafts.edit(form, node, text) }
        Surface(color = color(style["backgroundColor"], Color.Transparent), contentColor = LocalContentColor.current) {
            when (node.tag) {
                "text-field" -> OutlinedTextField(value, edit, modifier.fillMaxWidth(), enabled = enabled,
                    label = { Text(node["placeholder"]) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType =
                        if (node["keyboard-type"] == "number-pad") KeyboardType.Number else KeyboardType.Text))
                "picker-field" -> Picker(node, value, edit, modifier, enabled)
                "text" -> {
                    val label: @Composable () -> Unit = {
                        Text(props.text, color = color(style["color"], Color.Unspecified),
                            fontSize = style["fontSize"]?.toFloatOrNull()?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                            fontWeight = if (style["fontWeight"] == "bold") FontWeight.Bold else null)
                    }
                    if (action != null) Button(onClick = ::press, modifier = modifier, enabled = enabled) { label() }
                    else Box(modifier) { label() }
                }
                "screen", "body", "view", "list", "item", "form", "header" -> {
                    val box = if (action != null) modifier.clickable(enabled = enabled, onClick = ::press).padding(12.dp) else modifier
                    if (style["flexDirection"] == "row") Row(box, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Children(node) }
                    else Column(box, verticalArrangement = Arrangement.spacedBy(12.dp)) { Children(node) }
                }
                else -> LaunchedEffect(node.tag) { Log.w("Bracket", "Unsupported HXML element: ${node.tag}") }
            }
        }
    }
}

private fun color(hex: String?, fallback: Color): Color {
    if (hex?.length != 7 || hex[0] != '#') return fallback
    return hex.drop(1).toIntOrNull(16)?.let { Color(it or 0xff000000.toInt()) } ?: fallback
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Picker(node: Element, value: String, edit: (String) -> Unit, modifier: Modifier, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(node.children.find { it["value"] == value }?.get("label") ?: value, {},
            Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled).fillMaxWidth(),
            enabled = enabled, readOnly = true, label = { Text(node["placeholder"]) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) })
        ExposedDropdownMenu(open, { open = false }) {
            for (option in node.children) DropdownMenuItem(text = { Text(option["label"]) },
                onClick = { edit(option["value"]); open = false })
        }
    }
}

@Composable fun HXMLView(
    root: Element,
    registry: Registry = remember { Registry() },
    drafts: Drafts = remember { Drafts() },
    follow: (Element, Element?) -> Unit = { _, _ -> },
) = HXMLView(root, true, registry, drafts, follow)

@Composable fun HXMLView(
    root: Element,
    enabled: Boolean,
    registry: Registry = remember { Registry() },
    drafts: Drafts = remember { Drafts() },
    follow: (Element, Element?) -> Unit = { _, _ -> },
) {
    val screen = if (root.tag == "doc") root.children.firstOrNull { it.tag == "screen" } ?: return else root
    val styles = screen.children.find { it.tag == "styles" }?.children.orEmpty().associateBy { it["id"] }
    RenderContext(registry, drafts, null, styles, follow, enabled).Render(screen)
}
