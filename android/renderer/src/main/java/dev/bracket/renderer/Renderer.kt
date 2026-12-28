package dev.bracket.renderer

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Properties(var text: String) {
    var visible = true
    var disabled = false
    var input: String? = null
    var edit: ((String) -> Unit)? = null
}

typealias Renderer = @Composable RenderContext.(Element) -> Unit
typealias FieldRenderer = @Composable RenderContext.(Element, String, (String) -> Unit) -> Unit

class Registry {
    internal val elements = mutableMapOf<String, Renderer>()
    private val containers = mutableSetOf<String>()
    internal val fields = mutableMapOf<String, FieldRenderer>()
    private val attributes = mutableMapOf<String, (String, Properties) -> Unit>()
    internal val behaviors = mutableMapOf<String, (Element) -> Unit>()

    fun snapshot(): Registry = Registry().also {
        it.elements.putAll(elements)
        it.containers.addAll(containers)
        it.fields.putAll(fields)
        it.attributes.putAll(attributes)
        it.behaviors.putAll(behaviors)
    }

    fun element(namespace: String, name: String, render: Renderer) {
        val key = qualified(namespace, name)
        require(key !in fields && elements.putIfAbsent(key, render) == null) { "Duplicate element $name" }
    }

    /** Like element, but the children participate in the enclosing form. */
    fun container(namespace: String, name: String, render: Renderer) {
        element(namespace, name, render)
        containers.add(qualified(namespace, name))
    }

    /** Adapt a native control to a named draft value or a plugin-provided binding. */
    fun field(namespace: String, name: String, render: FieldRenderer) {
        val key = qualified(namespace, name)
        require(key !in elements && fields.putIfAbsent(key, render) == null) { "Duplicate element $name" }
    }

    internal fun isField(tag: String) =
        tag == "text-field" || tag == "picker-field" || tag == "switch" || tag in fields

    // Bindings and submission must agree on which fields belong to this form.
    internal fun inputs(form: Element, visit: (Element) -> Unit) {
        fun collect(node: Element) {
            when (node.tag) {
                "list", "section-list" -> node.listRows().forEach(::collect)
                "view", "section-title", "item", "header", in containers -> node.children.forEach(::collect)
                else -> if (node["name"].isNotEmpty() &&
                    (isField(node.tag) || node.tag == "select-single" || node.tag == "select-multiple")) visit(node)
            }
        }
        form.children.forEach(::collect)
    }

    fun attribute(namespace: String, name: String, apply: (String, Properties) -> Unit) {
        require(attributes.putIfAbsent(qualified(namespace, name), apply) == null) { "Duplicate attribute $name" }
    }

    fun behavior(action: String, run: (Element) -> Unit) {
        require(behaviors.putIfAbsent(action, run) == null) { "Duplicate behavior $action" }
    }

    fun properties(node: Element) = Properties(node.text).also { props ->
        for ((key, value) in node.attributes) attributes[key]?.invoke(value, props)
        if (node["disabled"] == "true") props.disabled = true
    }
}

class SelectionSnapshot internal constructor(
    internal val choices: Map<Pair<String, String>, Map<String, String>>,
    internal val tabs: Map<Pair<String, String>, String>
)

class Drafts {
    private val edits = mutableStateMapOf<Pair<String, String>, List<String>>()
    private val hidden = mutableStateMapOf<String, Boolean>()
    private val tabs = mutableStateMapOf<Pair<String, String>, String>()
    fun clear(id: String) {
        edits.keys.removeAll { it.first == id }
        tabs.keys.removeAll { it.first == id }
    }

    fun activeTab(form: Element?, node: Element): String? =
        if (form?.get("retain-selection") == "true") tabs[form["id"] to node["id"]] else null

    fun selectTab(form: Element?, node: Element, item: Element) {
        if (form?.get("retain-selection") == "true" && node["id"].isNotEmpty() && item["id"].isNotEmpty()) {
            tabs[form["id"] to node["id"]] = item["id"]
        }
    }

    fun snapshot(screen: Element?, registry: Registry): SelectionSnapshot {
        val saved = mutableMapOf<Pair<String, String>, Map<String, String>>()
        retainedForms(screen).forEach { form ->
            registry.inputs(form) { field ->
                if (field.tag == "select-multiple") {
                    val values = selection(form, field)
                    saved[key(form, field)] = field.children.filter { it.tag == "option" && it["value"] in values }
                        .associate { it["value"] to it["amount"] }
                }
            }
        }
        return SelectionSnapshot(saved, tabs.toMap())
    }

    fun restore(snapshot: SelectionSnapshot, screen: Element?, registry: Registry) {
        retainedForms(screen).forEach { form ->
            tabs.putAll(snapshot.tabs.filterKeys { it.first == form["id"] })
            var remaining = form["max-selected"].toIntOrNull()?.takeIf { it > 0 } ?: Int.MAX_VALUE
            registry.inputs(form) { field ->
                if (field.tag != "select-multiple") return@inputs
                val values = snapshot.choices[key(form, field)] ?: return@inputs
                val matched = field.children.filter { it.tag == "option" && !registry.properties(it).disabled &&
                    values[it["value"]] == it["amount"] }.take(remaining)
                edits[key(form, field)] = matched.map { it["value"] }
                remaining -= matched.size
            }
        }
    }

    private fun retainedForms(screen: Element?) = screen?.children?.firstOrNull { it.tag == "body" }
        ?.children.orEmpty().filter { it.tag == "form" && it["id"].isNotEmpty() && it["retain-selection"] == "true" }

    private fun clearFeedback(form: Element?, field: Element) {
        fun visit(node: Element) {
            val name = node["dismiss-on-edit"]
            if (node["id"].isNotEmpty() && (name == "*" || name == field["name"])) hidden[node["id"]] = true
            node.children.forEach(::visit)
        }
        if (form != null && form["dismiss-feedback"] == "true") visit(form)
    }

    fun hasChanges(form: Element, registry: Registry): Boolean {
        if (form["dirty"] == "true") return true
        fun fields(node: Element): List<Element> =
            (if (node["name"].isNotEmpty()) listOf(node) else emptyList()) + node.children.flatMap(::fields)
        return fields(form).any { field ->
            val original = if (field.tag == "select-single" || field.tag == "select-multiple") {
                field.children.filter { it.tag == "option" && it["selected"] == "true" }.map { it["value"] }
            } else listOf(field["value"])
            val current = registry.properties(field).input
            val edited = edits[form["id"] to field["name"]]
            (current != null && original != listOf(current)) || (edited != null && edited != original)
        }
    }

    internal fun isHidden(node: Element) = hidden[node["id"]] ?: (node["hide"] == "true")

    fun resetVisibility(node: Element) {
        if (hidden.isEmpty()) return
        hidden.remove(node["id"])
        node.children.forEach(::resetVisibility)
    }

    internal fun applyAction(action: Element, node: Element, form: Element?, registry: Registry) {
        when (action["action"]) {
            "show" -> hidden[node["id"]] = false
            "hide" -> hidden[node["id"]] = true
            "toggle" -> hidden[node["id"]] = !isHidden(node)
            "set-value" -> {
                val value = action.attributes["new-value"] ?: return
                when {
                    node.tag == "select-single" && node["name"].isNotEmpty() -> select(form, node, listOf(value))
                    registry.isField(node.tag) -> binding(form, node, registry.properties(node)).edit(value)
                }
            }
            "select-all" -> if (node.tag == "select-multiple") {
                select(form, node, node.children.filter { it.tag == "option" }.map { it["value"] })
            }
            "unselect-all" -> if (node.tag == "select-single" || node.tag == "select-multiple") {
                select(form, node, emptyList())
            }
        }
    }

    private fun key(form: Element?, field: Element) = form?.get("id").orEmpty() to field["name"]
    fun value(form: Element?, field: Element) = if (field["name"].isEmpty()) field["value"]
        else edits[key(form, field)]?.firstOrNull() ?: field["value"]
    fun edit(form: Element?, field: Element, value: String) {
        if (field["name"].isEmpty()) return
        if (value != value(form, field)) clearFeedback(form, field)
        edits[key(form, field)] = listOf(value)
    }

    internal fun binding(form: Element?, node: Element, props: Properties) =
        BoundValue(props.input ?: value(form, node), props.edit ?: { edit(form, node, it) })

    internal fun selection(form: Element?, field: Element): List<String> {
        val edited = edits[key(form, field)]
        val selected = field.children.filter {
            it.tag == "option" && (edited?.contains(it["value"]) ?: (it["selected"] == "true"))
        }.map { it["value"] }
        return if (field.tag == "select-single") selected.take(1) else selected
    }

    internal fun select(form: Element?, field: Element, values: List<String>) {
        if (field["name"].isEmpty()) return
        if (values != selection(form, field)) clearFeedback(form, field)
        edits[key(form, field)] = values
    }

    fun fields(form: Element, registry: Registry): List<Pair<String, String>> = buildList {
        registry.inputs(form) { node ->
            val name = node["name"]
            when (node.tag) {
                "select-single", "select-multiple" -> {
                    for (value in selection(form, node)) add(name to value)
                }
                else -> {
                    val input = binding(form, node, registry.properties(node)).value
                    add(name to if (node.tag == "switch" && input != "on") "off" else input)
                }
            }
        }
    }
}

private fun Element.rowKey(index: Int) = when {
    tag == "item" && this["key"].isNotEmpty() -> "key:${this["key"]}"
    this["id"].isNotEmpty() -> "id:${this["id"]}"
    else -> "index:$index"
}

private val Element.plainContainer get() = attributes.keys.all { it == "id" } && press == null
private val Element.plainList get() = (tag == "list" || tag == "section-list") && plainContainer

class RenderContext internal constructor(
    val registry: Registry,
    val drafts: Drafts,
    val form: Element?,
    private val root: Element,
    private val styles: Map<String, Element>,
    private val follow: (Element, Element?) -> Unit,
    val enabled: Boolean,
    private val formFields: Map<String, Element> = emptyMap(),
    val uploadFile: suspend (String, String, String, ByteArray, String?) -> Unit,
    val shareFile: (String, String) -> Unit,
    val previewFile: (suspend (String, Int, Set<String>) -> ByteArray?)? = null,
) {
    /** Effective visibility from local hide/show and registered attributes. */
    fun visible(node: Element, props: Properties = registry.properties(node)) =
        props.visible && !drafts.isHidden(node)

    /** Resolve a field name in this form for custom elements and adapters. */
    fun binding(name: String): BoundValue? {
        val field = formFields[name] ?: return null
        return drafts.binding(form, field, registry.properties(field))
    }

    // A read-only integer total. Only named controls are submitted.
    private fun total(node: Element): String? {
        if (node.tag != "text") return null
        val selectionTotal = node.attributes["selection-total"]
        if (selectionTotal == "count" || selectionTotal == "amount") {
            var result = 0L
            var overflow = false
            form?.let { owner ->
                registry.inputs(owner) { field ->
                    if (field.tag == "select-multiple") {
                        val selected = drafts.selection(owner, field).toSet()
                        for (option in field.children) {
                            if (option.tag != "option" || option["value"] !in selected) continue
                            val amount = if (selectionTotal == "count") 1L else option["amount"].toLongOrNull() ?: 0L
                            try { result = Math.addExact(result, amount) }
                            catch (_: ArithmeticException) { overflow = true }
                        }
                    }
                }
            }
            if (overflow) return "—"
            return formattedTotal(result, node)
        }
        val terms = node.attributes["sum"] ?: return null
        var result = node["initial"].toLongOrNull() ?: 0L
        for (term in terms.split(' ')) {
            val value = binding(term.removePrefix("-"))?.value?.toLongOrNull() ?: 0L
            result = try {
                if (term.startsWith("-")) Math.subtractExact(result, value) else Math.addExact(result, value)
            } catch (_: ArithmeticException) { return "—" }
        }
        if (node["positive-only"] == "true" && result <= 0L) return ""
        return formattedTotal(result, node)
    }

    private fun formattedTotal(result: Long, node: Element): String {
        val digits = result.toString().removePrefix("-").reversed().chunked(3)
            .asReversed().joinToString(node["grouping"]) { it.reversed() }
        return node["prefix"] + (if (result < 0) "-" else "") + digits + node["suffix"]
    }

    fun attribute(node: Element, name: String): String =
        binding(node["urn:bracket:bind", name])?.value ?: node[name]

    fun send(action: Element) {
        if (!enabled) return
        val run = registry.behaviors[action["action"]]
        if (run != null) return run(action)
        when (action["action"]) {
            "show", "hide", "toggle", "set-value", "select-all", "unselect-all" -> {
                val id = action["target"]
                if (id.isEmpty()) return
                // Look up the target's form, which may differ from the sender's.
                fun visit(node: Element, form: Element?): Boolean {
                    if (node["id"] == id) {
                        drafts.applyAction(action, node, form, registry)
                        return true
                    }
                    val owner = if (node.tag == "form") node else form
                    return node.children.any { visit(it, owner) }
                }
                visit(root, null)
            }
            else -> follow(action, form)
        }
    }

    @Composable fun Children(node: Element) = children(node, null)

    @Composable private fun children(node: Element, rowSpacer: Modifier?) {
        if (node.tag == "list" || node.tag == "section-list") {
            for ((i, row) in node.listRows().withIndex()) {
                key(row.rowKey(i)) { Render(row) }
            }
            return
        }
        val next = if (node.tag == "form") formContext(node) else this
        for ((i, child) in node.children.withIndex()) {
            key(child.attributes["id"] ?: child.attributes["key"] ?: i) {
                next.render(node = child, rowSpacer = rowSpacer)
            }
        }
    }

    @Composable internal fun formContext(node: Element): RenderContext {
        val fields = remember(node, registry) {
            buildMap {
                registry.inputs(node) { field ->
                    if (registry.isField(field.tag)) put(field["name"], field)
                }
            }
        }
        return RenderContext(registry, drafts, node, root, styles, follow, enabled, fields, uploadFile, shareFile, previewFile)
    }

    @Composable fun Render(node: Element) = render(node, null)

    private fun styleFor(node: Element): Map<String, String> = buildMap {
        for (id in node["style"].split(' ')) styles[id]?.let { putAll(it.attributes) }
    }

    /** Custom fields can use the same switch palette as the built-in switch. */
    @Composable fun switchColors(node: Element): SwitchColors = switchColors(styleFor(node))

    @Composable private fun switchColors(style: Map<String, String>): SwitchColors {
        val defaults = SwitchDefaults.colors()
        return defaults.copy(
            checkedTrackColor = color(style["switchTintColor"], defaults.checkedTrackColor),
            checkedThumbColor = color(style["switchThumbColor"], defaults.checkedThumbColor),
        )
    }

    @Composable private fun render(node: Element, rowSpacer: Modifier?) {
        if (node.tag in listOf("styles", "style", "behavior")) return
        val props = registry.properties(node)
        if (!visible(node, props)) return
        val total = total(node)
        if (total == "") return
        var requiresChoice = node["requires-selection"] == "true"
        if (requiresChoice && form != null) registry.inputs(form) {
            if (it.tag == "select-multiple" && drafts.selection(form, it).isNotEmpty()) requiresChoice = false
        }
        val enabled = this.enabled && !props.disabled && !requiresChoice
        val context = if (enabled == this.enabled) this else RenderContext(registry, drafts, form, root, styles, follow, enabled, formFields, uploadFile, shareFile, previewFile)
        val style = styleFor(node)
        val padding = dimension(style["padding"]) ?: 0.dp
        val horizontalPadding = dimension(style["paddingHorizontal"]) ?: padding
        val verticalPadding = dimension(style["paddingVertical"]) ?: padding
        val radius = dimension(style["cornerRadius"]) ?: 0.dp
        val shape = RoundedCornerShape(radius)
        val background = color(style["backgroundColor"], Color.Transparent)
        val borderColor = color(style["borderColor"], Color.Transparent)
        val borderWidth = dimension(style["borderWidth"]) ?: 0.dp
        var decoration: Modifier = Modifier
        if (radius > 0.dp) decoration = decoration.clip(shape)
        if (background != Color.Transparent) decoration = decoration.background(background, shape)
        if (borderWidth > 0.dp && borderColor != Color.Transparent) decoration = decoration.border(borderWidth, borderColor, shape)
        val modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding)
        val styled = horizontalPadding != 0.dp || verticalPadding != 0.dp || decoration != Modifier
        val custom = registry.elements[node.tag]
        if (custom != null) {
            if (styled) StyledCustom(decoration, modifier) { custom(context, node) }
            else custom(context, node)
            return
        }
        val alias = if (props.input == null && node["name"].isEmpty()) binding(node["bind"]) else null
        val (value, edit) = alias ?: drafts.binding(form, node, props)
        val field = registry.fields[node.tag]
        if (field != null) {
            if (styled) StyledCustom(decoration, modifier) { field(context, node, value, edit) }
            else field(context, node, value, edit)
            return
        }
        if (node.tag == "spacer") {
            val minimum = dimension(node["min"]) ?: 0.dp
            val space = rowSpacer?.widthIn(min = minimum) ?: Modifier.height(minimum)
            Spacer(space.then(decoration).then(modifier))
            return
        }
        val focus = LocalFocusManager.current
        val action = node.press
        var confirming by remember(action) { mutableStateOf(false) }
        fun press() {
            if (action == null) return
            focus.clearFocus()
            if (action["action"] == "alert") confirming = true else send(action)
        }
        if (confirming && action != null) {
            val cancel = action.children.filter { it[ALERT, "style"] == "cancel" }
            val confirm = action.children.filter { it[ALERT, "style"] != "cancel" }
            val title = action[ALERT, "title"]
            val message = action[ALERT, "message"]
            AlertDialog(onDismissRequest = { confirming = false },
                title = if (title.isEmpty()) null else { { Text(title) } },
                text = if (message.isEmpty()) null else { { Text(message) } },
                dismissButton = if (cancel.isEmpty()) null else {
                    {
                        for (option in cancel) TextButton(onClick = { confirming = false }) {
                            Text(option[ALERT, "label"])
                        }
                    }
                },
                confirmButton = {
                    for (option in confirm) TextButton(enabled = enabled, onClick = {
                        confirming = false
                        send(option)
                    }) { Text(option[ALERT, "label"]) }
                })
        }
        Surface(modifier = decoration, color = Color.Transparent, contentColor = LocalContentColor.current) {
            when (node.tag) {
                "divider" -> HorizontalDivider(modifier = modifier, color = LocalContentColor.current.copy(alpha = 0.25f))
                "image" -> HXMLImage(node, style, modifier, enabled, if (action == null) null else ::press)
                "text-field" -> Input(node, value, edit, modifier.fillMaxWidth(), enabled, style["fieldStyle"] == "filled", radius)
                "switch" -> {
                    val checked = value == "on"
                    val change: (Boolean) -> Unit = { edit(if (it) "on" else "off") }
                    if (node["label"].isEmpty()) {
                        Switch(checked, change, modifier.semantics { contentDescription = node["name"] },
                            enabled = enabled, colors = switchColors(style))
                    } else {
                        Row(modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Switch, change),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(node["label"], Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Switch(checked, null, enabled = enabled, colors = switchColors(style))
                        }
                    }
                }
                "select-single", "select-multiple" -> context.Choices(node, modifier, style["flexDirection"] == "row")
                "picker-field" -> context.Picker(node, value, edit, modifier, style["fieldStyle"], radius)
                "text" -> {
                    val lines = style["numberOfLines"]?.toIntOrNull()?.takeIf { it > 0 }
                    val prominent = action != null && style["buttonStyle"] == "prominent"
                    val label: @Composable () -> Unit = {
                        val wide = node["wide-text"].isNotEmpty() &&
                            LocalWindowInfo.current.containerSize.width >= with(LocalDensity.current) { 600.dp.roundToPx() }
                        Text(total ?: alias?.value ?: if (wide) node["wide-text"] else props.text,
                            modifier = Modifier.widthIn(min = dimension(style["minWidth"]) ?: 0.dp),
                            color = if (prominent && !enabled) Color.Unspecified else color(style["color"], Color.Unspecified),
                            style = when (style["fontRole"]) {
                                "largeTitle" -> MaterialTheme.typography.displaySmall
                                "title" -> MaterialTheme.typography.headlineMedium
                                "headline" -> MaterialTheme.typography.titleMedium
                                "caption" -> MaterialTheme.typography.labelSmall
                                else -> LocalTextStyle.current.let { base ->
                                    style["fontSize"]?.toFloatOrNull()?.let { base.copy(fontSize = it.sp) } ?: base
                                }
                            },
                            fontWeight = when (style["fontWeight"]) {
                                "bold" -> FontWeight.Bold
                                "medium" -> FontWeight.Medium
                                "semibold" -> FontWeight.SemiBold
                                else -> null
                            },
                            textAlign = when (style["textAlign"]) {
                                "start" -> TextAlign.Start
                                "center" -> TextAlign.Center
                                "end" -> TextAlign.End
                                else -> null
                            },
                            maxLines = lines ?: Int.MAX_VALUE,
                            overflow = if (lines == null) TextOverflow.Clip else TextOverflow.Ellipsis,
                            fontFamily = when (style["fontFamily"]) {
                                "serif" -> FontFamily.Serif
                                "monospace" -> FontFamily.Monospace
                                else -> null
                            })
                    }
                    if (action != null) {
                        val size = if (style["width"] == "100%") modifier.fillMaxWidth() else modifier
                        val colors = if (prominent && "tintColor" in style) {
                            ButtonDefaults.buttonColors(containerColor = color(style["tintColor"], MaterialTheme.colorScheme.primary))
                        } else ButtonDefaults.buttonColors()
                        Button(onClick = ::press, modifier = size, enabled = enabled, colors = colors) { label() }
                    } else Box(modifier) { label() }
                }
                "section-list" -> Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    context.Children(node)
                }
                "screen", "body", "view", "list", "item", "section-title", "form", "header" -> {
                    val layout = if (node.tag == "section-title") modifier.semantics(mergeDescendants = true) { heading() }
                        else modifier
                    val box = if (action != null) layout.clickable(enabled = enabled, onClick = ::press).padding(12.dp) else layout
                    val gap = dimension(style["gap"])
                    if (style["flexDirection"] == "row") {
                        Row(box, horizontalArrangement = Arrangement.spacedBy(gap ?: 8.dp),
                            verticalAlignment = when (style["alignItems"]) {
                                "start" -> Alignment.Top
                                "end" -> Alignment.Bottom
                                else -> Alignment.CenterVertically
                            }) { context.children(node, Modifier.weight(1f)) }
                    } else {
                        Column(box, verticalArrangement = Arrangement.spacedBy(gap ?: 12.dp),
                            horizontalAlignment = when (style["alignItems"]) {
                                "center" -> Alignment.CenterHorizontally
                                "end" -> Alignment.End
                                else -> Alignment.Start
                            }) { context.Children(node) }
                    }
                }
                else -> LaunchedEffect(node.tag) { Log.w("Bracket", "Unsupported HXML element: ${node.tag}") }
            }
        }
    }

    @Composable private fun Choices(node: Element, modifier: Modifier, horizontal: Boolean) {
        val multiple = node.tag == "select-multiple"
        val selected = drafts.selection(form, node)
        val limit = form?.get("max-selected")?.toIntOrNull()?.takeIf { it > 0 } ?: 0
        fun fits(additions: Int): Boolean {
            if (limit == 0 || form == null || additions == 0) return true
            var count = 0
            registry.inputs(form) { field ->
                if (field.tag == "select-multiple") count += drafts.selection(form, field).size
            }
            return additions <= limit - count
        }
        val canAdd = !multiple || fits(1)
        val group = if (multiple) modifier else modifier.selectableGroup()
        val label = node["group-label"]
        val grouped = multiple && label.isNotBlank()
        val allOptions = node.children.filter { it.tag == "option" }
        val hasDuplicates = grouped && allOptions.distinctBy { it["value"] }.size != allOptions.size
        val options = allOptions.map { it to registry.properties(it) }
            .filter { (option, props) -> visible(option, props) }
        val choices: @Composable () -> Unit = {
            for ((option, props) in options) {
                val value = option["value"]
                val checked = value in selected
                val active = enabled && !hasDuplicates && !props.disabled && (checked || canAdd)
                val press = if (multiple) Modifier.toggleable(checked, active, Role.Checkbox) {
                    val current = drafts.selection(form, node)
                    if (it != (value in current) && (!it || fits(1))) {
                        drafts.select(form, node, if (it) current + value else current - value)
                    }
                } else Modifier.selectable(checked, active, Role.RadioButton) {
                    val current = drafts.selection(form, node)
                    val clear = value in current && node["allow-deselect"] == "true"
                    drafts.select(form, node, if (clear) emptyList() else listOf(value))
                }
                Row(press.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (multiple) Checkbox(checked, null, enabled = active)
                    else RadioButton(checked, null, enabled = active)
                    Column { Children(option) }
                }
            }
        }
        val layout: @Composable (Modifier) -> Unit = {
            if (horizontal) Row(it, horizontalArrangement = Arrangement.spacedBy(20.dp)) { choices() }
            else Column(it) { choices() }
        }
        if (!grouped) {
            layout(group)
            return
        }
        val selectable = options.filterNot { it.second.disabled }.map { it.first["value"] }.toSet()
        val missing = selectable - selected.toSet()
        val state = when {
            missing.size == selectable.size -> ToggleableState.Off
            missing.isEmpty() -> ToggleableState.On
            else -> ToggleableState.Indeterminate
        }
        val description = when (state) {
            ToggleableState.Off -> node["group-off-label"]
            ToggleableState.On -> node["group-on-label"]
            ToggleableState.Indeterminate -> node["group-mixed-label"]
        }
        val active = enabled && !hasDuplicates && selectable.isNotEmpty() && fits(missing.size)
        Column(group) {
            val press = Modifier.triStateToggleable(state, active, Role.Checkbox) {
                val current = drafts.selection(form, node).toSet()
                val additions = selectable - current
                if (fits(additions.size)) {
                    val next = if (additions.isEmpty()) current - selectable else current + additions
                    drafts.select(form, node, node.children.filter {
                        it.tag == "option" && it["value"] in next
                    }.map { it["value"] })
                }
            }.semantics { if (description.isNotBlank()) stateDescription = description }
            Row(press.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TriStateCheckbox(state, null, enabled = active)
                Column {
                    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val subtitle = node["group-subtitle"]
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            layout(Modifier.padding(start = 28.dp))
        }
    }
}

data class BoundValue(val value: String, val edit: (String) -> Unit)

private fun dimension(value: String?): Dp? = value?.toFloatOrNull()?.takeIf { it in 0f..2048f }?.dp

@Composable private fun color(name: String?, fallback: Color): Color = when (name) {
    "primary" -> MaterialTheme.colorScheme.onSurface
    "secondary" -> MaterialTheme.colorScheme.onSurfaceVariant
    "accent" -> MaterialTheme.colorScheme.primary
    "surface" -> MaterialTheme.colorScheme.surface
    "surfaceVariant" -> MaterialTheme.colorScheme.surfaceVariant
    else -> if (name?.length == 7 && name[0] == '#') {
        name.drop(1).toIntOrNull(16)?.let { Color(it or 0xff000000.toInt()) } ?: fallback
    } else fallback
}

@Composable private fun StyledCustom(decoration: Modifier, modifier: Modifier, content: @Composable () -> Unit) {
    Surface(modifier = decoration, color = Color.Transparent, contentColor = LocalContentColor.current) {
        Box(modifier) { content() }
    }
}

@Composable private fun Input(node: Element, value: String, edit: (String) -> Unit, modifier: Modifier,
                              enabled: Boolean, filled: Boolean, radius: Dp, trailingIcon: (@Composable () -> Unit)? = null) {
    val picker = node.tag == "picker-field"
    val secure = !picker && node["secure"] == "true"
    val multiline = !picker && !secure && node["multiline"] == "true"
    val label: @Composable () -> Unit = { Text(node["placeholder"]) }
    val mask = if (secure) PasswordVisualTransformation() else VisualTransformation.None
    val keyboard = KeyboardOptions(keyboardType = if (secure && node["keyboard-type"] == "number-pad") KeyboardType.NumberPassword
    else if (secure) KeyboardType.Password else when (node["keyboard-type"]) {
        "number-pad" -> KeyboardType.Number
        "decimal-pad" -> KeyboardType.Decimal
        "phone-pad" -> KeyboardType.Phone
        "email-address" -> KeyboardType.Email
        "url" -> KeyboardType.Uri
        else -> KeyboardType.Text
    })
    if (filled) {
        val interactions = remember { MutableInteractionSource() }
        val focused by interactions.collectIsFocusedAsState()
        val rounded = radius > 0.dp
        val shape = if (rounded) RoundedCornerShape(radius) else TextFieldDefaults.shape
        val outline = if (rounded && focused) modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else modifier
        TextField(value, edit, outline, enabled = enabled, readOnly = picker, label = label,
            interactionSource = interactions, shape = shape,
            colors = if (rounded) TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent)
            else TextFieldDefaults.colors(),
            trailingIcon = trailingIcon, singleLine = !multiline && !picker, minLines = if (multiline) 3 else 1,
            visualTransformation = mask, keyboardOptions = keyboard)
    } else {
        OutlinedTextField(value, edit, modifier, enabled = enabled, readOnly = picker, label = label,
            trailingIcon = trailingIcon, singleLine = !multiline && !picker,
            visualTransformation = mask, keyboardOptions = keyboard)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RenderContext.Picker(node: Element, value: String, edit: (String) -> Unit, modifier: Modifier, style: String?, radius: Dp) {
    var open by remember(node, enabled) { mutableStateOf(false) }
    val searchable = node["searchable"] == "true"
    val options = node.children.filter { it.tag == "picker-item" && visible(it) }
    ExposedDropdownMenuBox(open && !searchable, { open = it }, modifier) {
        val selected = options.find { it["value"] == value }?.get("label") ?: value
        val anchor = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled).fillMaxWidth()
        if (style == "row") {
            Row(anchor.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(node["placeholder"], Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(selected, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else Input(node, selected, {}, anchor, enabled, style == "filled", radius) {
            ExposedDropdownMenuDefaults.TrailingIcon(open)
        }
        if (searchable) {
            if (open) PickerDialog(node, options, value, { open = false }) { edit(it); open = false }
        } else ExposedDropdownMenu(open, { open = false }) {
            for (option in options) DropdownMenuItem(text = { Text(option["label"]) },
                enabled = enabled && !registry.properties(option).disabled,
                onClick = { edit(option["value"]); open = false })
        }
    }
}

val LocalPageScroll = compositionLocalOf<ScrollState?> { null }

@Composable fun HXMLView(
    root: Element,
    registry: Registry = remember { Registry() },
    drafts: Drafts = remember { Drafts() },
    enabled: Boolean = true,
    scrollable: Boolean = false,
    excludingTopLevel: Set<String> = emptySet(),
    follow: (Element, Element?) -> Unit = { _, _ -> },
    uploadFile: suspend (String, String, String, ByteArray, String?) -> Unit = { _, _, _, _, _ -> },
    shareFile: (String, String) -> Unit = { _, _ -> },
    previewFile: (suspend (String, Int, Set<String>) -> ByteArray?)? = null,
) {
    val screen = if (root.tag == "doc") root.children.firstOrNull { it.tag == "screen" } ?: return else root
    val styles = screen.children.find { it.tag == "styles" }?.children.orEmpty().associateBy { it["id"] }
    val context = RenderContext(registry, drafts, null, screen, styles, follow, enabled, uploadFile = uploadFile, shareFile = shareFile, previewFile = previewFile)
    val body = screen.children.firstOrNull { it.tag == "body" }
    if (excludingTopLevel.isNotEmpty()) {
        val footer = screen.children.firstOrNull { it.tag == "footer" }
        val owner = body?.children?.firstOrNull { it.tag == "form" && it["id"] == footer?.get("form") }
        val scroll = LocalPageScroll.current ?: rememberScrollState()
        Column {
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                screen.children.forEachIndexed { index, child ->
                    if (child.tag !in excludingTopLevel && child.tag != "footer") key(index) { context.Render(child) }
                }
            }
            if (footer != null && owner != null && context.visible(owner) && context.visible(footer)) {
                context.formContext(owner).Children(footer)
            }
        }
    } else if (!scrollable) context.Render(screen)
    else if (screen.plainContainer && body != null && body.plainContainer && body.children.any { it.plainList }) {
        if (context.visible(screen) && context.visible(body)) {
            val children = body.children.withIndex().filter { (_, child) -> !child.plainList || context.visible(child) }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((index, child) in children) {
                    if (child.plainList) {
                        itemsIndexed(child.listRows(), key = { i, row -> "$index:${row.rowKey(i)}" }) { _, row ->
                            context.Render(row)
                        }
                    } else item { context.Render(child) }
                }
            }
        }
    } else Column(Modifier.verticalScroll(rememberScrollState())) { context.Render(screen) }
}
