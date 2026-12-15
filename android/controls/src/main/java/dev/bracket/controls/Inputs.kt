package dev.bracket.controls

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.state.ToggleableState
import dev.bracket.renderer.Registry
import dev.bracket.renderer.Element

@OptIn(ExperimentalMaterial3Api::class)
internal fun Registry.installInputs() {
    field(CONTROLS, "slider") { node, value, edit ->
        val range = inputRange(node)
        val number = value.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(range) ?: range.start
        Column {
            Text(node["label"].ifEmpty { node["name"] })
            Slider(number, { edit(inputNumber(snap(it, node, range))) }, enabled = enabled, valueRange = range)
        }
    }
    field(CONTROLS, "range-slider") { node, value, edit ->
        val range = inputRange(node)
        val parts = value.split(',').mapNotNull { it.toFloatOrNull()?.takeIf(Float::isFinite) }
        val first = (parts.getOrNull(0) ?: range.start).coerceIn(range.start, range.endInclusive)
        val second = (parts.getOrNull(1) ?: range.endInclusive).coerceIn(range.start, range.endInclusive)
        val selected = minOf(first, second)..maxOf(first, second)
        Column {
            Text(node["label"].ifEmpty { node["name"] })
            RangeSlider(selected, {
                edit("${inputNumber(snap(it.start, node, range))},${inputNumber(snap(it.endInclusive, node, range))}")
            }, enabled = enabled, valueRange = range)
        }
    }
    field(CONTROLS, "stepper") { node, value, edit ->
        val range = inputRange(node)
        val number = value.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(range) ?: range.start
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(node["label"].ifEmpty { node["name"] }, Modifier.weight(1f))
            TextButton(enabled = enabled && number > range.start, onClick = { edit(inputNumber((number - inputStep(node)).coerceAtLeast(range.start))) }) { Text("−") }
            Text(inputNumber(number))
            TextButton(enabled = enabled && number < range.endInclusive, onClick = { edit(inputNumber((number + inputStep(node)).coerceAtMost(range.endInclusive))) }) { Text("+") }
        }
    }
    field(CONTROLS, "chip") { node, value, edit ->
        FilterChip(value == "on" || value == "true", { edit(if (value == "on" || value == "true") "off" else "on") }, label = { Text(node["label"].ifEmpty { node["name"] }) }, enabled = enabled)
    }
    field(CONTROLS, "tri-state") { node, value, edit ->
        val state = when (value) { "on", "true" -> ToggleableState.On; "mixed" -> ToggleableState.Indeterminate; else -> ToggleableState.Off }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TriStateCheckbox(state, { edit(when (state) { ToggleableState.Off -> "on"; ToggleableState.On -> "mixed"; ToggleableState.Indeterminate -> "off" }) }, enabled = enabled)
            Text(node["label"].ifEmpty { node["name"] })
        }
    }
    field(CONTROLS, "toggle-button") { node, value, edit ->
        FilterChip(value == "on" || value == "true", { edit(if (value == "on" || value == "true") "off" else "on") }, label = { Text(node["label"].ifEmpty { node["name"] }) }, enabled = enabled)
    }
    field(CONTROLS, "search") { node, value, edit ->
        var expanded by remember { mutableStateOf(false) }
        val focus = LocalFocusManager.current
        val submit = node.children.find { it.tag == "behavior" && it["trigger"] == "submit" }
        fun search() {
            expanded = false
            focus.clearFocus()
            submit?.let(::send)
        }
        val matches = node.children.filter { it.tag == "option" && visible(it) && (it["value"].contains(value, true) || it["label"].contains(value, true)) }
        ExposedDropdownMenuBox(expanded && node["autocomplete"] == "true" && matches.isNotEmpty(), { expanded = it }) {
            OutlinedTextField(value, { edit(it); expanded = true }, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled), enabled = enabled, singleLine = true,
                placeholder = { Text(node["placeholder"].ifEmpty { "Search" }) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                trailingIcon = {
                    if (value.isNotEmpty()) IconButton(onClick = {
                        edit("")
                        expanded = false
                        if (node["value"].isNotEmpty()) search()
                    }, enabled = enabled) { Icon(Icons.Outlined.Close, node["clear-label"].ifEmpty { "Clear" }) }
                })
            ExposedDropdownMenu(expanded && node["autocomplete"] == "true" && matches.isNotEmpty(), { expanded = false }) {
                matches.forEach { option -> DropdownMenuItem(text = { Text(option["label"].ifEmpty { option["value"] }) }, enabled = enabled && !registry.properties(option).disabled, onClick = { edit(option["value"]); expanded = false }) }
            }
        }
    }
}

private fun inputRange(node: Element): ClosedFloatingPointRange<Float> {
    val limit = 1_000_000f
    val a = (node["min"].toFloatOrNull()?.takeIf(Float::isFinite) ?: 0f).coerceIn(-limit, limit)
    val b = (node["max"].toFloatOrNull()?.takeIf(Float::isFinite) ?: 100f).coerceIn(-limit, limit)
    val low = minOf(a, b)
    val high = maxOf(a, b)
    return if (low < high) low..high else (low - 0.5f)..(high + 0.5f)
}
private fun inputStep(node: Element) =
    (node["step"].toFloatOrNull()?.takeIf { it.isFinite() && it > 0 } ?: 1f).coerceAtMost(2_000_000f)
private fun inputNumber(value: Float) = value.toString().removeSuffix(".0")
private fun snap(value: Float, node: Element, range: ClosedFloatingPointRange<Float>): Float {
    val step = inputStep(node).coerceIn((range.endInclusive - range.start) / 1_000_000, range.endInclusive - range.start)
    return (range.start + kotlin.math.round((value - range.start) / step) * step).coerceIn(range)
}
