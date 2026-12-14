package demo.sessions

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import dev.bracket.datastar.Signals
import dev.bracket.renderer.Registry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val FIELDS = "urn:example:fields"

fun Registry.installEditors(signals: Signals) {
    element(FIELDS, "integer") { node ->
        // Start empty and store a number so ds:send preserves the JSON type.
        val path = node["signal"]
        OutlinedTextField((signals[path] as? Long)?.toString().orEmpty(), { text ->
            if (text.isEmpty()) signals[path] = null
            else if (text.all { it in '0'..'9' }) text.toLongOrNull()?.let { signals[path] = it }
        }, Modifier.fillMaxWidth(), enabled = enabled, singleLine = true,
            label = { Text(node["label"]) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    }

    element(FIELDS, "date") { node ->
        val props = properties(node)
        val edit = props.edit ?: return@element
        val day = runCatching { LocalDate.parse(props.input) }.getOrNull() ?: return@element
        val context = LocalContext.current
        val picker = remember(context, day, node) {
            DatePickerDialog(context, { _, year, month, date ->
                edit(LocalDate.of(year, month + 1, date).toString())
            }, day.year, day.monthValue - 1, day.dayOfMonth)
        }
        DisposableEffect(picker) { onDispose { picker.dismiss() } }
        OutlinedButton(onClick = picker::show, enabled = enabled) {
            Text("${node["label"]}: ${day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}")
        }
    }
}
