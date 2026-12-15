package demo.sessions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import demo.fields.installDateField
import dev.bracket.datastar.Datastar
import dev.bracket.renderer.Registry

private const val FIELDS = "urn:example:fields"

fun Registry.installEditors(signals: Datastar) {
    element(FIELDS, "integer") { node ->
        // Start empty and store a number so ds:send preserves the JSON type.
        val path = node["signal"]
        val current = when (val value = signals[path]) {
            is Int -> value.toString()
            is Long -> value.toString()
            else -> ""
        }
        OutlinedTextField(current, { text ->
            if (text.isEmpty()) signals[path] = null
            else if (text.all { it in '0'..'9' }) text.toLongOrNull()?.let { signals[path] = it }
        }, Modifier.fillMaxWidth(), enabled = enabled, singleLine = true,
            label = { Text(node["label"]) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    }

    installDateField()
}
