package demo.hypermedia

import android.util.Xml
import org.xmlpull.v1.XmlPullParser

private const val HXML = "https://hyperview.org/hyperview"
private const val ALERT = "https://hyperview.org/hyperview-alert"

data class Element(
    val tag: String,
    val attributes: Map<String, String>,
    val children: List<Element>,
    val text: String = ""
) {
    operator fun get(name: String) = attributes[name].orEmpty()

    fun replace(target: String, node: Element): Element {
        require(target.isNotBlank())
        if (this["id"] == target) return node
        if (children.isEmpty()) return this
        return copy(children = children.map { it.replace(target, node) })
    }
}

fun parseDocument(xml: String): Element {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    parser.setInput(xml.reader())
    fun read(): Element {
        val tag = when (parser.namespace) {
            HXML -> parser.name
            ALERT -> "alert:" + parser.name
            else -> error("Unknown element namespace")
        }
        val attrs = buildMap {
            for (i in 0 until parser.attributeCount) {
                when (parser.getAttributeNamespace(i)) {
                    "" -> put(parser.getAttributeName(i), parser.getAttributeValue(i))
                    ALERT -> put("alert:" + parser.getAttributeName(i), parser.getAttributeValue(i))
                    "urn:demo:live" -> put("live:" + parser.getAttributeName(i), parser.getAttributeValue(i))
                }
            }
        }
        if (tag == "text") return Element(tag, attrs, emptyList(), parser.nextText())
        val children = mutableListOf<Element>()
        while (parser.nextTag() == XmlPullParser.START_TAG) children.add(read())
        return Element(tag, attrs, children)
    }
    require(parser.nextTag() == XmlPullParser.START_TAG)
    return read()
}
