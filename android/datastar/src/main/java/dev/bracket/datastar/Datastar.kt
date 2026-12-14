package dev.bracket.datastar

import androidx.compose.runtime.*
import dev.bracket.renderer.*
import dev.bracket.runtime.RuntimePlugin
import org.json.JSONObject

const val DATASTAR = "urn:bracket:datastar"
private val reference = Regex("""\$[A-Za-z_]\w*(\.[A-Za-z_]\w*)*""")

private fun merge(old: JSONObject, delta: JSONObject, missing: Boolean): JSONObject {
    val result = JSONObject()
    for (key in old.keys()) result.put(key, old.get(key))
    for (key in delta.keys()) {
        val value = delta.get(key)
        if (value is JSONObject) {
            if (missing && old.has(key) && old.optJSONObject(key) == null) continue
            result.put(key, merge(old.optJSONObject(key) ?: JSONObject(), value, missing))
        } else if (!missing || !old.has(key)) {
            if (value === JSONObject.NULL) result.remove(key) else result.put(key, value)
        }
    }
    return result
}

class Signals {
    private var values by mutableStateOf(JSONObject())

    fun patch(delta: JSONObject, onlyIfMissing: Boolean = false) {
        values = merge(values, delta, onlyIfMissing)
    }

    operator fun get(path: String): Any? {
        if (!reference.matches(path)) return null
        var value: Any? = values
        for (key in path.drop(1).split('.')) value = (value as? JSONObject)?.opt(key)
        return value
    }

    private fun nested(path: String, value: Any): JSONObject {
        require(reference.matches(path))
        var result = value
        for (key in path.drop(1).split('.').asReversed()) result = JSONObject().put(key, result)
        return result as JSONObject
    }

    operator fun set(path: String, value: Any?) = patch(nested(path, value ?: JSONObject.NULL))

    internal fun clear() { values = JSONObject() }

    internal fun select(paths: String): String {
        var result = JSONObject()
        for (path in paths.split(' ').filter(String::isNotBlank)) {
            require(reference.matches(path))
            val value = get(path) ?: continue
            result = merge(result, nested(path, value), false)
        }
        return result.toString()
    }
}

class Datastar : RuntimePlugin {
    val signals = Signals()

    override fun install(registry: Registry) {
        registry.attribute(DATASTAR, "text") { ref, props -> signals[ref]?.let { props.text = it.toString() } }
        registry.attribute(DATASTAR, "show") { ref, props -> props.visible = signals[ref] == true }
        registry.attribute(DATASTAR, "disabled") { ref, props -> props.disabled = signals[ref] == true }
        registry.attribute(DATASTAR, "bind") { ref, props ->
            if (reference.matches(ref)) {
                props.input = signals[ref] as? String ?: ""
                props.edit = { signals[ref] = it }
            }
        }
    }

    override fun clear() = signals.clear()

    private fun applySignals(root: Element, reset: Boolean) {
        val delta = root[DATASTAR, "signals"].takeIf(String::isNotEmpty)?.let { JSONObject(it) }
        if (reset) signals.clear()
        if (delta != null) signals.patch(delta)
        bind(root)
    }

    override fun begin(document: Element): String {
        applySignals(document, reset = true)
        return document[DATASTAR, "stream"]
    }

    override fun submitted(fragment: Element) = applySignals(fragment, reset = false)

    private fun bind(fragment: Element) {
        val ref = fragment[DATASTAR, "bind"]
        if (reference.matches(ref)) signals[ref] = fragment["value"]
        fragment.children.forEach(::bind)
    }

    override fun body(action: Element) = action[DATASTAR, "send"].takeIf(String::isNotEmpty)?.let(signals::select)

    override fun receive(event: String, data: List<String>): Element? {
        val lines = mutableListOf<String>()
        var missing = false
        for (row in data) {
            require(row.substringBefore(' ').isNotEmpty())
            val value = row.substringAfter(' ', "")
            when (event to row.substringBefore(' ')) {
                "datastar-patch-elements" to "elements", "datastar-patch-signals" to "signals" -> lines.add(value)
                "datastar-patch-elements" to "mode" -> require(value == "outer")
                "datastar-patch-signals" to "onlyIfMissing" -> missing = value == "true"
                else -> error("Unsupported patch option")
            }
        }
        val payload = lines.joinToString("\n")
        if (event == "datastar-patch-signals") {
            signals.patch(JSONObject(payload), missing)
            return null
        }
        return parseDocument(payload).also { require(it["id"].isNotBlank() && it.tag != "script") }
    }
}
