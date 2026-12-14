@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package demo.hypermedia

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun Collection(body: Element, state: LazyListState, runtime: Runtime) {
    val facts = body.children.first { it.role == "facts" }
    val region = body.children.first { it.part("count") != null }
    val rows = region.children.find { it.tag == "list" }?.children.orEmpty()
    // Keep an ID, not a row snapshot: live replacements also update the open sheet.
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    val current = rows.find { it["key"] == detail }
    LaunchedEffect(current) { if (current == null) detail = null }
    LazyColumn(state = state, contentPadding = PaddingValues(bottom = 96.dp)) {
        item("heading") {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(body.part("heading")?.text.orEmpty(), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium)
                Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(region.part("count")?.text.orEmpty())
                }
            }
        }
        item("totals") { Totals(facts) }
        body.part("tools")?.let { tools ->
            item("tools") { Tools(tools, facts, runtime) }
        }
        region.part("muted")?.let { empty ->
            item { Text(empty.text, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(rows, key = { it["key"] }) { row ->
            ListItem(
                modifier = Modifier.animateItem().clickable(onClickLabel = "Quick view") { detail = row["key"] },
                overlineContent = { Text(row.value("reference")) },
                headlineContent = { Text(row.value("headline")) },
                supportingContent = { Text("${row.value("date")} · ${row.value("wallet")}") },
                trailingContent = {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(row.value("amount"), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface)
                        Status(row)
                    }
                }
            )
        }
    }
    if (current != null) DetailSheet(current, runtime) { detail = null }
}

@Composable
private fun Totals(facts: Element) {
    val total = facts.children.first()
    Card(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(total.children.first().text, style = MaterialTheme.typography.labelLarge)
            Text(total.children.last().text, style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (fact in facts.children.drop(1)) Column(Modifier.weight(1f)) {
                    Text(fact.children.first().text, style = MaterialTheme.typography.labelMedium)
                    Text(fact.children.last().text, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Tools(tools: Element, facts: Element, runtime: Runtime) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (tool in tools.children) {
            var open by remember { mutableStateOf(false) }
            if (tool.role == "summary") {
                AssistChip(onClick = { open = true }, label = { Text(tool.text) },
                    leadingIcon = { Glyph(tool.role, size = 18) })
                if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
                    Text(tool.text, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.headlineSmall)
                    for (fact in facts.children) Fact(fact.children.first().text, fact.children.last().text)
                }
            } else Box {
                val options = tool.children.drop(1)
                FilterChip(
                    selected = options.drop(1).any { it.selected },
                    onClick = { open = true },
                    label = { Text(tool.children.first().text) },
                    leadingIcon = { Glyph(tool.role, size = 18) }
                )
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    for (option in options) DropdownMenuItem(
                        text = { Text(option.text) },
                        trailingIcon = { if (option.selected) Glyph("tick", "Selected") },
                        onClick = { open = false; if (!option.selected) runtime.follow(option) }
                    )
                }
            }
        }
    }
}

private fun Element.value(role: String) = part(role)?.text.orEmpty()

@Composable
private fun Status(row: Element) {
    val status = row.part("status") ?: return
    val tone = status["style"].substringAfter(' ')
    val colors = MaterialTheme.colorScheme
    val tint = when (tone) {
        "paid" -> colors.primary
        "partial" -> colors.tertiary
        else -> colors.onSurfaceVariant
    }
    CompositionLocalProvider(LocalContentColor provides tint) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Glyph(tone, size = 16)
            Text(status.text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = { Text(value, style = MaterialTheme.typography.bodyLarge) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    )
}

@Composable
private fun DetailSheet(row: Element, runtime: Runtime, dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(row.value("reference"), style = MaterialTheme.typography.labelLarge)
                Text(row.value("headline"), style = MaterialTheme.typography.headlineSmall)
                Text(row.value("amount"), style = MaterialTheme.typography.displaySmall)
                Status(row)
            }
            Spacer(Modifier.height(16.dp))
            Fact("Date", row.value("date"))
            Fact("Wallet", row.value("wallet"))
            row.part("progress")?.let { Fact("Paid", it.text) }
            row.part("paid-at")?.let { Fact("Paid on", it.text) }
            row.part("action")?.let { AlertAction(it, runtime) }
        }
    }
}

@Composable
private fun AlertAction(node: Element, runtime: Runtime) {
    val alert = node.children.first { it["action"] == "alert" }
    val cancel = alert.children.first { it["alert:style"] == "cancel" }
    val confirm = alert.children.first { it["href"].isNotEmpty() }
    var open by remember(alert) { mutableStateOf(false) }
    val enabled = !runtime.saving && !runtime.loading && runtime.error == null
    Button(onClick = { open = true }, enabled = enabled,
        modifier = Modifier.padding(16.dp).fillMaxWidth()) { Text(node.children.first().text) }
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

@Composable
fun Form(form: Element, runtime: Runtime) {
    val focus = LocalFocusManager.current
    val enabled = !runtime.saving
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        for (field in form.children) {
            val value = runtime.value(form, field)
            when (field.tag) {
                "text-field" -> {
                    val numeric = field["keyboard-type"] == "number-pad"
                    OutlinedTextField(
                        value, { runtime.edit(form, field, it) }, Modifier.fillMaxWidth(),
                        label = { Text(field["placeholder"]) }, enabled = enabled, singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                            imeAction = if (numeric) ImeAction.Done else ImeAction.Next
                        )
                    )
                }
                "picker-field" -> {
                    var open by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(open, { open = it }) {
                        OutlinedTextField(
                            value, {}, Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled).fillMaxWidth(),
                            readOnly = true, label = { Text(field["placeholder"]) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) }
                        )
                        ExposedDropdownMenu(open, { open = false }) {
                            for (option in field.children) DropdownMenuItem(
                                text = { Text(option["label"]) },
                                trailingIcon = { if (option["value"] == value) Glyph("tick", "Selected") },
                                onClick = { runtime.edit(form, field, option["value"]); open = false }
                            )
                        }
                    }
                }
                "text" -> if (field.role == "error") {
                    Text(field.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                } else if (field["href"].isNotBlank()) {
                    Button(onClick = { focus.clearFocus(); runtime.follow(field, form) },
                        enabled = enabled && runtime.error == null, modifier = Modifier.fillMaxWidth()) {
                        Text(field.text)
                    }
                }
            }
        }
    }
}
