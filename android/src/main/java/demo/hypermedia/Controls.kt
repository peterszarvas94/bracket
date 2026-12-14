@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package demo.hypermedia

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.bracket.renderer.*
import dev.bracket.runtime.Runtime
import dev.bracket.runtime.RuntimeContent
import dev.bracket.runtime.RuntimeNotice

@Composable
fun Overview(body: Element, runtime: Runtime) {
    val balances = body.part("balances")?.children.orEmpty()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val title = body.part("navigation")?.children?.firstOrNull()?.takeIf { it.selected }?.text ?: body.value("heading")
        item { Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium) }
        if (balances.isNotEmpty()) item {
            Card {
                for (pair in balances.chunked(2)) Row(Modifier.fillMaxWidth()) {
                    for (fact in pair) Column(Modifier.weight(1f)
                        .clickable(enabled = fact.press != null) { runtime.follow(fact) }.padding(16.dp)) {
                        Text(fact.children.first().text, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(fact.children.last().text, style = MaterialTheme.typography.titleLarge)
                        fact.part("detail")?.let { Text(it.text, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        items(body.children.filter { it.role == "card" || it.role == "preview" }) { card ->
            Card(Modifier.fillMaxWidth()) {
                card.part("heading")?.let {
                    Row(Modifier.fillMaxWidth().clickable { runtime.follow(card) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(it.text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Glyph("next", size = 18)
                    }
                }
                val facts = card.children.filter { it.role == "fact" }
                if (card["id"] == "income") {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom) {
                        for (month in facts) Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                            stateDescription = month.children.last().text
                        }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height((month[BANDCASH, "percent"].toIntOrNull() ?: 0).dp)
                                .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall))
                            Text(month.children.first().text.take(1), style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.semantics { contentDescription = month.children.first().text })
                        }
                    }
                } else for (fact in facts) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(fact.children.first().text, style = MaterialTheme.typography.bodyLarge)
                            fact.part("detail")?.let { Text(it.text, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            fact.part("status")?.let { Text(it.text, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary) }
                            Text(fact.children.last().text, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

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
                    region.part("count")?.let { Text(runtime.registry.properties(it).text) }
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
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val label = colors.onSurfaceVariant
    Card(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHighest)
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(total.children.first().text, style = MaterialTheme.typography.labelLarge, color = label)
            Text(total.children.last().text, style = MaterialTheme.typography.headlineLarge,
                color = if (dark) colors.primary else colors.onSurface)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (fact in facts.children.drop(1)) Column(Modifier.weight(1f)) {
                    Text(fact.children.first().text, style = MaterialTheme.typography.labelMedium, color = label)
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
    val tone = status[BANDCASH, "tone"]
    val colors = MaterialTheme.colorScheme
    val tint = when (tone) {
        "paid" -> colors.tertiary
        "partial" -> colors.primary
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
            RuntimeNotice(runtime)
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
            row.part("action")?.let {
                Surface(Modifier.padding(16.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primary) {
                    RuntimeContent(it, runtime)
                }
            }
        }
    }
}
