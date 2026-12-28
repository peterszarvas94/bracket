package dev.bracket.renderer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.Normalizer

private val accents = Regex("\\p{Mn}+")
private fun String.folded() = Normalizer.normalize(this, Normalizer.Form.NFD).replace(accents, "")

@Composable
internal fun RenderContext.PickerDialog(node: Element, options: List<Element>, value: String,
                                        dismiss: () -> Unit, select: (String) -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val focus = LocalFocusManager.current
        var query by remember { mutableStateOf("") }
        val labels = remember(options) { options.map { it["label"].folded() } }
        val filter = query.trim().folded()
        val results = if (filter.isEmpty()) options else options.filterIndexed { i, _ -> labels[i].contains(filter, true) }
        Surface(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(node["placeholder"], Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = dismiss) { Text(node["cancel-label"].ifEmpty { "Cancel" }) }
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(node["search-label"].ifEmpty { "Search" }) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, node["clear-label"].ifEmpty { "Clear" })
                        }
                    })
                if (results.isEmpty()) Text(node["empty-label"].ifEmpty { "No results" },
                    Modifier.padding(vertical = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                key(filter) {
                    LazyColumn(Modifier.selectableGroup()) {
                        items(results) { option ->
                            val checked = option["value"] == value
                            val active = !registry.properties(option).disabled
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(checked, active, Role.RadioButton) { select(option["value"]) }
                                .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                RadioButton(checked, onClick = null, enabled = active)
                                Text(option["label"], color = LocalContentColor.current.copy(alpha = if (active) 1f else 0.38f))
                            }
                        }
                    }
                }
            }
        }
    }
}
