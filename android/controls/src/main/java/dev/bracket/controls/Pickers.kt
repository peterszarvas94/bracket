package dev.bracket.controls

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.bracket.renderer.Registry
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val minimumDate = LocalDate.of(1, 1, 1)
private val maximumDate = LocalDate.of(9999, 12, 31)

internal fun Registry.installPickers() {
    field(CONTROLS, "date") { node, value, edit ->
        val optional = node["optional"] == "true"
        val initial = parseDate(node["default-value"]) ?: LocalDate.now()
        DateControl(attribute(node, "label"), parseDate(value), enabled, optional || node["presentation"] == "row",
            if (optional) optionalToggle(value, initial.format(dateFormatter), edit) else null,
            onChange = { edit(it.format(dateFormatter)) })
    }
    field(CONTROLS, "time") { node, value, edit ->
        val optional = node["optional"] == "true"
        val initial = parseTime(node["default-value"]) ?: LocalTime.now()
        TimeControl(attribute(node, "label"), parseTime(value), enabled, optional || node["presentation"] == "row",
            if (optional) optionalToggle(value, initial.format(timeFormatter), edit) else null,
            onChange = { edit(it.format(timeFormatter)) })
    }
    field(CONTROLS, "date-range") { node, value, edit ->
        val parts = value.split("/", limit = 2)
        val parsedStart = parts.getOrNull(0)?.let(::parseDate)
        val parsedEnd = parts.getOrNull(1)?.let(::parseDate)
        val start = parsedStart ?: parsedEnd
        val end = parsedEnd ?: parsedStart
        val startLabel = attribute(node, "start-label").ifEmpty { attribute(node, "label") + " · Start" }
        val endLabel = attribute(node, "end-label").ifEmpty { "End" }
        DateControl(startLabel, start, enabled, onChange = {
            val newEnd = end?.coerceAtLeast(it)
            edit("${it.format(dateFormatter)}/${newEnd?.format(dateFormatter) ?: it.format(dateFormatter)}")
        })
        DateControl(endLabel, end, enabled, onChange = {
            val newStart = start?.coerceAtMost(it)
            edit("${newStart?.format(dateFormatter) ?: it.format(dateFormatter)}/${it.format(dateFormatter)}")
        })
    }
    field(CONTROLS, "color") { node, value, edit ->
        ColorControl(attribute(node, "label"), value, enabled, edit)
    }
}

private fun parseDate(value: String): LocalDate? =
    runCatching { LocalDate.parse(value, dateFormatter).takeIf { it in minimumDate..maximumDate } }.getOrNull()

private fun parseTime(value: String): LocalTime? =
    runCatching { LocalTime.parse(value, timeFormatter).takeIf { it.format(timeFormatter) == value } }.getOrNull()

@Composable private fun optionalToggle(value: String, initial: String, edit: (String) -> Unit): (Boolean) -> Unit {
    var previous by remember { mutableStateOf("") }
    return { on ->
        if (on) edit(previous.ifEmpty { initial })
        else {
            previous = value
            edit("")
        }
    }
}

@Composable private fun PickerRow(label: String, display: String?, icon: ImageVector, enabled: Boolean,
                                  toggle: ((Boolean) -> Unit)?, show: () -> Unit) {
    val active = toggle == null || display != null
    val row = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    Row(if (active) row.clickable(enabled, role = Role.Button, onClick = show) else row,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (toggle != null) {
            Switch(checked = display != null, onCheckedChange = toggle, enabled = enabled,
                modifier = Modifier.semantics { contentDescription = label })
        }
        if (active) {
            Text(display ?: "—", style = MaterialTheme.typography.bodyMedium)
            Icon(icon, null, Modifier.size(20.dp), tint = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
        }
    }
}

@Composable private fun DateControl(label: String, date: LocalDate?, enabled: Boolean, row: Boolean = false,
                                    toggle: ((Boolean) -> Unit)? = null, onChange: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onChange)
    val current = date ?: LocalDate.now()
    val picker = remember(current) {
        val utc = TimeZone.getTimeZone("UTC")
        val minCalendar = Calendar.getInstance(utc).apply { clear(); set(1, Calendar.JANUARY, 1) }
        val maxCalendar = Calendar.getInstance(utc).apply { clear(); set(9999, Calendar.DECEMBER, 31) }
        DatePickerDialog(context, { _, y, m, d -> latest(LocalDate.of(y, m + 1, d)) },
            current.year, current.monthValue - 1, current.dayOfMonth).apply {
            datePicker.minDate = minCalendar.timeInMillis
            datePicker.maxDate = maxCalendar.timeInMillis
        }
    }
    DisposableEffect(picker) { onDispose { picker.dismiss() } }
    if (row) {
        PickerRow(label, date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
            Icons.Outlined.CalendarToday, enabled, toggle, picker::show)
    } else OutlinedButton(onClick = picker::show, enabled = enabled) { Text("$label: ${date ?: "Select date"}") }
}

@Composable private fun TimeControl(label: String, time: LocalTime?, enabled: Boolean, row: Boolean,
                                    toggle: ((Boolean) -> Unit)?, onChange: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onChange)
    val current = time ?: LocalTime.NOON
    val use24h = DateFormat.is24HourFormat(context)
    val picker = remember(current, use24h) { TimePickerDialog(context, { _, h, m -> latest(LocalTime.of(h, m)) }, current.hour, current.minute, use24h) }
    DisposableEffect(picker) { onDispose { picker.dismiss() } }
    if (row) {
        val display = time?.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a"))
        PickerRow(label, display, Icons.Outlined.Schedule, enabled, toggle, picker::show)
    } else OutlinedButton(onClick = picker::show, enabled = enabled) { Text("$label: ${time?.format(timeFormatter) ?: "Select time"}") }
}

private data class Rgb(val red: Int, val green: Int, val blue: Int) {
    fun hex() = "#%02X%02X%02X".format(red, green, blue)
}

private fun parseColor(value: String): Rgb? {
    if (!Regex("^#[0-9A-Fa-f]{6}$").matches(value)) return null
    val color = value.drop(1).toLong(16)
    return Rgb(((color shr 16) and 255).toInt(), ((color shr 8) and 255).toInt(), (color and 255).toInt())
}

@Composable private fun ColorControl(label: String, value: String, enabled: Boolean, edit: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val initial = remember(value) { parseColor(value) ?: Rgb(53, 104, 89) }
    var red by remember(value, open) { mutableIntStateOf(initial.red) }
    var green by remember(value, open) { mutableIntStateOf(initial.green) }
    var blue by remember(value, open) { mutableIntStateOf(initial.blue) }
    OutlinedButton(onClick = { open = true }, enabled = enabled) {
        Text("$label: ${parseColor(value)?.hex() ?: "Select color"}")
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = Color(red / 255f, green / 255f, blue / 255f), modifier = Modifier.fillMaxWidth().height(52.dp)) {}
                Text("Red  $red")
                Slider(red.toFloat(), { red = it.toInt().coerceIn(0, 255) }, valueRange = 0f..255f)
                Text("Green  $green")
                Slider(green.toFloat(), { green = it.toInt().coerceIn(0, 255) }, valueRange = 0f..255f)
                Text("Blue  $blue")
                Slider(blue.toFloat(), { blue = it.toInt().coerceIn(0, 255) }, valueRange = 0f..255f)
                Text(Rgb(red, green, blue).hex(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { edit(Rgb(red, green, blue).hex()); open = false }) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}
