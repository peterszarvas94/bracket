package dev.bracket.renderer

import android.util.Xml
import org.xmlpull.v1.XmlPullParser

const val HXML = "https://hyperview.org/hyperview"
const val ALERT = "https://hyperview.org/hyperview-alert"
fun qualified(namespace: String, local: String) = if (namespace.isEmpty()) local else "{$namespace}$local"

data class Element(
    val tag: String,
    val attributes: Map<String, String>,
    val children: List<Element>,
    val text: String = ""
) {
    operator fun get(name: String) = attributes[name].orEmpty()
    operator fun get(namespace: String, name: String) = get(qualified(namespace, name))
    val press: Element? get() = if (this["action"].isNotEmpty() && this["trigger"] in listOf("", "press")) this
        else children.find { it.tag == "behavior" && it["trigger"] in listOf("", "press") }

    // Keep the parsed tree intact for replacements. An items wrapper adds
    // neither a layout container nor a separate key scope.
    internal fun listRows(): List<Element> = buildList {
        fun appendRow(child: Element) {
            if (child.tag == "item" || (tag == "section-list" && child.tag == "section-title")) add(child)
        }
        for (child in children) {
            if (child.tag == "items") child.children.forEach(::appendRow)
            else appendRow(child)
        }
    }

    fun replace(target: String, node: Element): Element {
        require(target.isNotBlank())
        if (this["id"] == target) return node
        for ((i, child) in children.withIndex()) {
            val next = child.replace(target, node)
            if (next !== child) return copy(children = children.toMutableList().apply { set(i, next) })
        }
        return this
    }
}

fun parseDocument(xml: String): Element {
    require("<!DOCTYPE" !in xml)
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    parser.setInput(xml.reader())
    fun read(): Element? {
        require(parser.depth <= 128)
        val tag = if (parser.namespace == HXML) parser.name else qualified(parser.namespace, parser.name)
        val attrs = buildMap {
            for (i in 0 until parser.attributeCount) {
                put(qualified(parser.getAttributeNamespace(i), parser.getAttributeName(i)), parser.getAttributeValue(i))
            }
        }
        val included = attrs["platform"]?.let { it == "android" } ?: true
        val children = mutableListOf<Element>()
        val text = StringBuilder()
        while (true) when (parser.next()) {
            XmlPullParser.START_TAG -> read()?.let { children.add(it) }
            XmlPullParser.TEXT -> text.append(parser.text)
            XmlPullParser.END_TAG -> return if (included) Element(tag, attrs, children, text.toString()) else null
            XmlPullParser.END_DOCUMENT -> error("Unclosed $tag")
        }
    }
    require(parser.nextTag() == XmlPullParser.START_TAG)
    val root = read() ?: error("Root element excluded for Android")
    while (parser.next() != XmlPullParser.END_DOCUMENT) require(parser.isWhitespace)
    return root
}
