package com.ylsoftware.fb3droid.fb2

import com.ylsoftware.fb3droid.BookFormatException
import com.ylsoftware.fb3droid.fb3.Metadata
import com.ylsoftware.fb3droid.fb3.escapeHtml
import com.ylsoftware.fb3droid.xml.Base64
import com.ylsoftware.fb3droid.xml.XmlInput
import org.xml.sax.Attributes
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import javax.xml.parsers.SAXParserFactory

/** A book read from an FB2 file: an HTML fragment for the body, images by id, and metadata. */
class Fb2Book(
    val html: String,
    val images: Map<String, ByteArray>,
    val metadata: Metadata,
)

/**
 * Reads FictionBook 2.x files (format description: fictionbook.org, "XML схема FictionBook2.2").
 * The file may be in any encoding its declaration names. It is parsed as a stream, so the
 * whole document is never held as a tree.
 */
object Fb2Reader {

    /** Reads [file]. The UTF-8 copy made for parsing is kept in [workDir] only while it is read. */
    fun read(file: File, workDir: File): Fb2Book {
        val utf8 = File.createTempFile("fb2-", ".xml", workDir)
        try {
            XmlInput.transcodeFile(file, utf8)
            XmlInput.requireNoDoctypeInFile(utf8)
            val handler = Fb2Handler()
            try {
                SAXParserFactory.newInstance()
                    .apply { isNamespaceAware = true }
                    .newSAXParser()
                    .parse(utf8, handler)
            } catch (e: SAXException) {
                throw BookFormatException("parse FB2: ${e.message}", e)
            }
            return Fb2Book(handler.html.toString(), handler.images, Metadata(handler.title, handler.authors))
        } finally {
            utf8.delete()
        }
    }
}

/**
 * Builds the HTML body while the document is parsed. Only markup that `TextView.fromHtml`
 * understands is produced. Block elements end with a newline, and whitespace between
 * blocks is dropped, so the HTML reads like the text.
 */
private class Fb2Handler : DefaultHandler() {
    val html = StringBuilder()
    val images = LinkedHashMap<String, ByteArray>()
    var title = ""
    val authors = mutableListOf<String>()

    private val open = ArrayDeque<String>()
    private var sectionDepth = 0
    private var titleDepth = 0
    private var inDescription = false
    private var inTitleInfo = false

    /** Name parts of the author being read, keyed by element name. */
    private var author: MutableMap<String, String>? = null

    /** Text of a metadata element being read, and the name of that element. */
    private var capture: StringBuilder? = null
    private var captureKey = ""

    private var binaryId: String? = null
    private var binaryText: StringBuilder? = null

    /** True at the start of a block, so whitespace there is dropped. */
    private var atLineStart = true

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        if (open.isEmpty() && localName != "FictionBook") {
            throw SAXException("not an FB2 file: the root element is <$localName>")
        }
        open.addLast(localName)
        if (inDescription && localName !in DESCRIPTION_ELEMENTS) return
        when (localName) {
            "description" -> inDescription = true
            "title-info" -> if (inDescription) inTitleInfo = true
            "book-title" -> if (inTitleInfo) startCapture(localName)
            "author" -> if (inTitleInfo) author = mutableMapOf()
            "first-name", "middle-name", "last-name", "nickname" -> if (author != null) startCapture(localName)
            "section" -> sectionDepth++
            "title" -> if (!inDescription) {
                titleDepth++
                openBlock("<h${headingLevel()}>")
            }
            "p" -> if (titleDepth == 0) openBlock("<p>") else if (!atLineStart) raw(" ")
            "empty-line" -> closeBlock("<br/>")
            "subtitle" -> openBlock("<p><strong>")
            "text-author" -> openBlock("<p><em>")
            "epigraph", "cite" -> openBlock("<blockquote>")
            "stanza" -> openBlock("<p>")
            "emphasis" -> raw("<em>")
            "strong" -> raw("<strong>")
            "strikethrough" -> raw("<s>")
            "sub" -> raw("<sub>")
            "sup" -> raw("<sup>")
            "code" -> raw("<code>")
            "a" -> raw("<a href=\"${escapeHtml(attributes.attribute("href").orEmpty())}\">")
            "image" -> {
                val id = attributes.attribute("href").orEmpty().removePrefix("#")
                raw("<img src=\"${escapeHtml(id)}\" alt=\"\"/>")
            }
            "table" -> openBlock("<table>")
            "tr" -> openBlock("<tr>")
            "td" -> raw("<td>")
            "th" -> raw("<th>")
            "binary" -> {
                binaryId = attributes.attribute("id")
                binaryText = StringBuilder()
            }
        }
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        if (inDescription && localName !in DESCRIPTION_ELEMENTS) {
            open.removeLast()
            return
        }
        when (localName) {
            "description" -> inDescription = false
            "title-info" -> inTitleInfo = false
            "book-title", "first-name", "middle-name", "last-name", "nickname" -> endCapture()
            "author" -> endAuthor()
            "section" -> sectionDepth--
            "title" -> if (!inDescription) {
                closeBlock("</h${headingLevel()}>")
                titleDepth--
            }
            "p" -> if (titleDepth == 0) closeBlock("</p>")
            "subtitle" -> closeBlock("</strong></p>")
            "text-author" -> closeBlock("</em></p>")
            "epigraph", "cite" -> closeBlock("</blockquote>")
            "stanza" -> closeBlock("</p>")
            "v" -> {
                raw("<br/>")
                atLineStart = true
            }
            "emphasis" -> raw("</em>")
            "strong" -> raw("</strong>")
            "strikethrough" -> raw("</s>")
            "sub" -> raw("</sub>")
            "sup" -> raw("</sup>")
            "code" -> raw("</code>")
            "a" -> raw("</a>")
            "table" -> closeBlock("</table>")
            "tr" -> closeBlock("</tr>")
            "td" -> raw("</td>")
            "th" -> raw("</th>")
            "binary" -> endBinary()
        }
        open.removeLast()
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        val text = String(ch, start, length)
        val binary = binaryText
        val captured = capture
        when {
            binary != null -> binary.append(text)
            captured != null -> captured.append(text)
            inDescription -> Unit
            else -> appendText(text)
        }
    }

    /** Heading level of a title: the body's title is h1, a title in a top section is h2, and so on. */
    private fun headingLevel(): Int = minOf(sectionDepth + 1, MAX_HEADING)

    private fun appendText(text: String) {
        var collapsed = text.replace(WHITESPACE, " ")
        if (atLineStart) collapsed = collapsed.trimStart()
        if (collapsed.isEmpty()) return
        html.append(escapeHtml(collapsed))
        atLineStart = false
    }

    private fun openBlock(tag: String) {
        html.append(tag)
        atLineStart = true
    }

    private fun closeBlock(tag: String) {
        html.append(tag).append('\n')
        atLineStart = true
    }

    private fun raw(tag: String) {
        html.append(tag)
    }

    private fun startCapture(key: String) {
        capture = StringBuilder()
        captureKey = key
    }

    private fun endCapture() {
        val text = capture?.toString()?.replace(WHITESPACE, " ")?.trim().orEmpty()
        capture = null
        if (captureKey == "book-title") {
            if (title.isEmpty()) title = text
        } else {
            author?.put(captureKey, text)
        }
    }

    private fun endAuthor() {
        val parts = author ?: return
        author = null
        val name = listOf("first-name", "middle-name", "last-name")
            .mapNotNull { parts[it]?.takeIf { value -> value.isNotEmpty() } }
            .joinToString(" ")
            .ifEmpty { parts["nickname"].orEmpty() }
        if (name.isNotEmpty()) authors += name
    }

    private fun endBinary() {
        val id = binaryId
        val text = binaryText
        binaryId = null
        binaryText = null
        if (id != null && text != null) images[id] = Base64.decode(text)
    }

    private fun Attributes.attribute(localName: String): String? {
        for (i in 0 until length) {
            if (getLocalName(i) == localName) return getValue(i)
        }
        return null
    }

    private companion object {
        const val MAX_HEADING = 6
        val WHITESPACE = Regex("\\s+")

        /** Elements inside <description> whose text is metadata. The rest of it (annotation, cover) is not shown. */
        val DESCRIPTION_ELEMENTS = setOf(
            "description", "title-info", "book-title", "author",
            "first-name", "middle-name", "last-name", "nickname",
        )
    }
}
