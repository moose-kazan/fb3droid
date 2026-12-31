package com.ylsoftware.fb3droid.fb3

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import org.xml.sax.SAXException
import javax.xml.parsers.SAXParserFactory

/**
 * A node of a parsed XML document: an element, or a text run ([TEXT]).
 * Element names are local names; namespace prefixes are dropped, as in fb32epub.
 */
class XNode(
    val type: String,
    val attrs: Map<String, String> = emptyMap(),
    val text: String = "",
) {
    val children = mutableListOf<XNode>()

    val isText: Boolean get() = type == TEXT

    fun child(name: String): XNode? = children.firstOrNull { it.type == name }

    fun childrenNamed(name: String): List<XNode> = children.filter { it.type == name }

    /** Text directly inside this element, ignoring the text of child elements. */
    fun directText(): String = children.filter { it.isText }.joinToString("") { it.text }

    fun childText(name: String): String = child(name)?.directText().orEmpty()

    companion object {
        const val TEXT = "#text"
    }
}

/**
 * Parses XML into [XNode] trees. DOCTYPE declarations are rejected, so no entities are expanded.
 *
 * The check is done on the bytes, not with a SAX feature: Android's built-in SAX parser does not
 * support the feature flags that the JVM parser accepts, so setting them fails on the device.
 */
object XmlTree {
    private val whitespace = Regex("\\s+")
    private const val DOCTYPE = "<!DOCTYPE"

    /**
     * Parses [bytes] and returns the top-level nodes. With [collapseWhitespace], every run
     * of whitespace in text becomes one space, and whitespace-only text is kept as " ".
     */
    fun parse(bytes: ByteArray, collapseWhitespace: Boolean = false): List<XNode> {
        rejectDoctype(bytes)
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
        }
        val builder = TreeBuilder(collapseWhitespace)
        factory.newSAXParser().parse(ByteArrayInputStream(bytes), builder)
        return builder.roots
    }

    /** Rejects a DOCTYPE in UTF-8 or UTF-16 (either byte order). */
    private fun rejectDoctype(bytes: ByteArray) {
        val encodings = listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)
        for (charset in encodings) {
            if (bytes.containsSequence(DOCTYPE.toByteArray(charset))) {
                throw SAXException("DOCTYPE declarations are not allowed")
            }
        }
    }

    private fun ByteArray.containsSequence(pattern: ByteArray): Boolean {
        if (pattern.size > size) return false
        outer@ for (start in 0..size - pattern.size) {
            for (k in pattern.indices) {
                if (this[start + k] != pattern[k]) continue@outer
            }
            return true
        }
        return false
    }

    private class TreeBuilder(private val collapse: Boolean) : DefaultHandler() {
        val roots = mutableListOf<XNode>()
        private val open = ArrayDeque<XNode>()
        private val pending = StringBuilder()

        private fun add(node: XNode) {
            val parent = open.lastOrNull()
            if (parent == null) roots.add(node) else parent.children.add(node)
        }

        private fun flushText() {
            if (pending.isEmpty()) return
            val raw = pending.toString()
            pending.setLength(0)
            val text = if (collapse) raw.replace(whitespace, " ") else raw
            if (text.isNotEmpty()) add(XNode(XNode.TEXT, text = text))
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            pending.append(ch, start, length)
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            flushText()
            val attrs = HashMap<String, String>()
            for (i in 0 until attributes.length) {
                attrs[attributes.getLocalName(i)] = attributes.getValue(i)
            }
            val node = XNode(localName, attrs)
            add(node)
            open.addLast(node)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            flushText()
            open.removeLastOrNull()
        }
    }
}
