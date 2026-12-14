package demo.fields

import android.app.DatePickerDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import dev.bracket.renderer.Registry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun Registry.installDateField() {
    field("urn:example:fields", "date") { node, value, edit ->
        val day = runCatching { LocalDate.parse(value) }.getOrNull() ?: return@field
        DateField(attribute(node, "label"), day, enabled) { edit(it.toString()) }
    }
}

@Composable
private fun DateField(label: String, day: LocalDate, enabled: Boolean, onChange: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val change = rememberUpdatedState(onChange)
    val picker = remember(context, day) {
        DatePickerDialog(context, { _, year, month, date ->
            change.value(LocalDate.of(year, month + 1, date))
        }, day.year, day.monthValue - 1, day.dayOfMonth)
    }
    DisposableEffect(picker) { onDispose { picker.dismiss() } }
    OutlinedButton(onClick = picker::show, enabled = enabled) {
        Text("$label: ${day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}")
    }
}
