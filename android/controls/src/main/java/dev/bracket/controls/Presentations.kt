package dev.bracket.controls

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.bracket.renderer.Registry
import dev.bracket.renderer.Element
import dev.bracket.renderer.qualified

internal val LocalSnackbarHost = compositionLocalOf<SnackbarHostState?> { null }

@Composable
internal fun Submenu(
    label: String,
    actions: List<Element>,
    enabled: Boolean,
    visible: (Element) -> Boolean,
    disabled: (Element) -> Boolean,
    send: (Element) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        DropdownMenuItem(text = { Text(label) }, enabled = enabled, onClick = { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { action ->
                if (!visible(action)) return@forEach
                if (action.tag == qualified(CONTROLS, "submenu")) {
                    Submenu(action["label"], action.children, enabled && !disabled(action), visible, disabled, send)
                } else DropdownMenuItem(text = { Text(action.text) }, enabled = enabled && !disabled(action),
                    onClick = { expanded = false; send(action) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
internal fun Registry.installPresentations() {
    element(CONTROLS, "context-menu") { node ->
        var open by remember { mutableStateOf(false) }
        Box {
            Text(node["label"], Modifier.combinedClickable(enabled = enabled,
                onLongClick = { open = true }, onClick = { open = true }).padding(12.dp))
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                node.children.forEach { action ->
                    val props = registry.properties(action)
                    if (visible(action, props)) DropdownMenuItem(
                        text = { Text(props.text) }, enabled = enabled && !props.disabled,
                        onClick = { open = false; send(action) }
                    )
                }
            }
        }
    }
    element(CONTROLS, "submenu") { node ->
        Submenu(node["label"], node.children.filter { visible(it) }, enabled,
            { visible(it) }, { registry.properties(it).disabled }) { send(it) }
    }
    element(CONTROLS, "popover") { node ->
        var open by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { open = true }, enabled = enabled) { Text(node["label"]) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                Column { Children(node) }
            }
        }
    }
    element(CONTROLS, "dialog") { node ->
        var open by remember { mutableStateOf(false) }
        Button(onClick = { open = true }, enabled = enabled) { Text(node["label"]) }
        if (open) Dialog(onDismissRequest = { open = false }) {
            Surface(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(24.dp)) {
                    if (node["title"].isNotEmpty()) Text(node["title"], style = MaterialTheme.typography.titleLarge)
                    Column { Children(node) }
                    TextButton(onClick = { open = false }) { Text(node["close-label"].ifEmpty { "Done" }) }
                }
            }
        }
    }
    element(CONTROLS, "full-screen") { node ->
        var open by remember { mutableStateOf(false) }
        Button(onClick = { open = true }, enabled = enabled) { Text(node["label"]) }
        if (open) Dialog(onDismissRequest = { open = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                    TextButton(onClick = { open = false }) { Text(node["close-label"].ifEmpty { "Close" }) }
                    Children(node)
                }
            }
        }
    }
    element(CONTROLS, "tooltip") { node ->
        var open by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { open = true }, enabled = enabled) { Text(node["label"]) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text(node["message"]) }, onClick = { open = false })
            }
        }
    }
    element(CONTROLS, "snackbar") { node ->
        val host = LocalSnackbarHost.current
        if (node["popup"] == "true" && host != null) {
            LaunchedEffect(node) {
                host.currentSnackbarData?.dismiss()
                host.showSnackbar(node["message"], duration = SnackbarDuration.Short)
            }
            return@element
        }
        var shown by remember(node) { mutableStateOf(true) }
        if (shown) Snackbar(action = {
            TextButton(onClick = {
                node.children.firstOrNull { visible(it) && !registry.properties(it).disabled }?.let { send(it) }
                shown = false
            }, enabled = enabled, colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.inverseOnSurface
            )) { Text(node["action-label"].ifEmpty { "Dismiss" }) }
        }) { Text(node["message"]) }
    }
}
