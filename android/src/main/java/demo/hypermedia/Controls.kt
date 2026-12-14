package demo.hypermedia

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun Render(node: Element, runtime: Runtime, form: Element? = null) {
    @Composable fun children() {
        for (child in node.children) Render(child, runtime, form)
    }
    when (node.tag) {
        "view" -> when (node["style"]) {
            "banner" -> Card(
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { children() }
            }
            "row" -> Row(
                Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { children() }
            else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { children() }
        }
        "text" -> if (node["href"].isNotBlank()) Action(node, runtime, form) else StyledText(node)
        "form" -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (child in node.children) Render(child, runtime, node)
        }
        "behavior" -> Unit // Runtime handles load actions.
        "picker-field" -> Picker(node, runtime, requireNotNull(form))
        "text-field" -> {
            requireNotNull(form)
            val numeric = node["keyboard-type"] == "number-pad"
            OutlinedTextField(
                value = runtime.value(form, node),
                onValueChange = { runtime.edit(form, node, it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(node["placeholder"]) },
                readOnly = runtime.saving,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                    imeAction = if (numeric) ImeAction.Done else ImeAction.Next
                )
            )
        }
        "list" -> Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column {
                node.children.forEachIndexed { index, child ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    key(child["key"]) { Render(child, runtime) }
                }
            }
        }
        "item" -> Item(node, runtime)
        else -> Text("Unsupported element: ${node.tag}")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Item(node: Element, runtime: Runtime) {
    var expanded by remember { mutableStateOf(false) }
    val headline = node.children.find { it["style"] == "headline" }?.text.orEmpty()
    val details = node.children.filter { it["style"] == "muted" || it["style"] == "amount" }
    @Composable fun trailing() {
        for (child in node.children) {
            when (child["style"]) {
                "action" -> AlertAction(child, runtime)
                "badge", "trailing" -> Text(child.text, style = MaterialTheme.typography.labelLarge)
                else -> if (child["href"].isNotEmpty()) Action(child, runtime, null)
            }
        }
    }
    ListItem(
        modifier = if (node["style"] == "details") Modifier.clickable { expanded = true } else Modifier,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        headlineContent = { Text(headline) },
        supportingContent = if (details.isEmpty()) null else ({
            Column { for (child in details) StyledText(child) }
        }),
        trailingContent = { Row { trailing() } }
    )
    if (expanded) ModalBottomSheet(onDismissRequest = { expanded = false }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(headline, style = MaterialTheme.typography.headlineSmall)
            for (child in details) {
                if (child["style"] == "amount") Text(child.text, style = MaterialTheme.typography.displaySmall)
                else StyledText(child)
            }
            Row { trailing() }
        }
    }
}

@Composable
private fun AlertAction(node: Element, runtime: Runtime) {
    val alert = node.children.find { it["action"] == "alert" } ?: return
    val cancel = alert.children.find { it["alert:style"] == "cancel" } ?: return
    val confirm = alert.children.find { it["href"].isNotEmpty() } ?: return
    var open by remember(alert) { mutableStateOf(false) }
    val enabled = !runtime.saving && !runtime.loading && runtime.error == null
    FilledTonalButton(onClick = { open = true }, enabled = enabled) {
        Text(node.children.first { it.tag == "text" }.text)
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(alert["alert:title"]) },
        text = { Text(alert["alert:message"]) },
        dismissButton = { TextButton(onClick = { open = false }) { Text(cancel["alert:label"]) } },
        confirmButton = {
            TextButton(onClick = { open = false; runtime.follow(confirm) }, enabled = enabled) {
                Text(confirm["alert:label"])
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(node: Element, runtime: Runtime, form: Element) {
    var expanded by remember { mutableStateOf(false) }
    val value = runtime.value(form, node)
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = node.children.find { it["value"] == value }?.get("label").orEmpty(),
            onValueChange = {},
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, !runtime.saving)
                .fillMaxWidth(),
            readOnly = true,
            label = { Text(node["placeholder"]) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in node.children) {
                DropdownMenuItem(
                    text = { Text(option["label"]) },
                    trailingIcon = { if (option["value"] == value) Glyph("tick", "Selected") },
                    onClick = {
                        runtime.edit(form, node, option["value"])
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun Action(node: Element, runtime: Runtime, form: Element?) {
    val focus = LocalFocusManager.current
    val enabled = !runtime.saving && !runtime.loading && runtime.error == null
    val click = { focus.clearFocus(); runtime.follow(node, form) }
    if (node["style"] == "primary") {
        Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(node.text)
        }
    } else FilledTonalButton(onClick = click, enabled = enabled) { Text(node.text) }
}

@Composable
private fun StyledText(node: Element) {
    val text = node.text
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    when (node["style"]) {
        "heading" -> Text(text, Modifier.semantics { heading() }, style = type.titleMedium)
        "badge" -> Badge(containerColor = colors.secondaryContainer) { Text(text) }
        "caption" -> Text(text, style = type.titleSmall)
        "display" -> Text(text, style = type.displaySmall)
        "amount" -> Text(text, style = type.titleMedium, color = colors.onSurface)
        "muted" -> Text(text, style = type.bodyMedium, color = colors.onSurfaceVariant)
        "error" -> Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.error)
        else -> Text(text)
    }
}
