package dev.bracket.controls

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bracket.renderer.Registry

const val CONTROLS = "urn:bracket:controls"

@OptIn(ExperimentalMaterial3Api::class)
fun Registry.installControls() {
    element(CONTROLS, "menu") { node ->
        var open by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { open = true }, enabled = enabled) { Text(node["label"]) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (option in node.children) {
                    val props = registry.properties(option)
                    if (!visible(option, props)) continue
                    DropdownMenuItem(
                        text = { Text(props.text) },
                        enabled = enabled && !props.disabled,
                        onClick = { open = false; send(option) }
                    )
                }
            }
        }
    }
    element(CONTROLS, "sheet") { node ->
        var open by remember { mutableStateOf(false) }
        Button(onClick = { open = true }, enabled = enabled) { Text(node["label"]) }
        if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) { Children(node) }
        }
    }
}
