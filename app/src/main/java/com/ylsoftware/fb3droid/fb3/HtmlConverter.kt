package com.ylsoftware.fb3droid.fb3

/**
 * Converts the FB3 body into an HTML fragment for `TextView.fromHtml`.
 *
 * Port of fb32epub's converter (converter.go, blocks.go). Differences from the EPUB
 * converter:
 * - the output is one fragment, not chapters, and there is no table of contents;
 * - only markup that TextView understands is produced: strikethrough and underline
 *   become `<s>` and `<u>`, classes and image sizes are dropped;
 * - an image is referenced by its relationship id, and [Result.images] maps that id
 *   to the bytes, so the caller can supply them through an `Html.ImageGetter`.
 */
class HtmlConverter(
    private val imageRels: Map<String, String>,
    private val images: Map<String, ByteArray>,
) {
    /** The HTML fragment and the image bytes it references, keyed by relationship id. */
    class Result(val html: String, val images: Map<String, ByteArray>)

    private val usedImages = HashMap<String, ByteArray>()

    fun convert(body: List<XNode>): Result {
        val top = body.flatMap { if (it.type == "fb3-body") it.children else listOf(it) }
        val html = top
            .filterNot { it.isText && it.text.isBlank() }
            .flatMap { processNode(it, level = 1) }
            .joinToString("\n")
        return Result(html, usedImages)
    }

    private fun processNode(node: XNode, level: Int): List<String> = when {
        node.isText -> node.text.trim().takeIf { it.isNotEmpty() }?.let { listOf(escapeHtml(it)) }.orEmpty()
        node.type == "section" -> node.children.flatMap {
            processNode(it, if (it.type == "section") level + 1 else level)
        }
        node.type == "title" -> processTitle(node, level)
        node.type == "p" -> processParagraph(node, level)
        node.type == "img" -> listOf(processImage(node))
        else -> processBlock(node, level)
    }

    /**
     * Renders a title as headings. Paragraphs with text, and runs of loose inline content,
     * become headings; image-only paragraphs stay paragraphs.
     */
    private fun processTitle(node: XNode, level: Int): List<String> {
        val heading = minOf(level + 1, 6)
        val parts = mutableListOf<String>()
        val pending = mutableListOf<XNode>()

        fun emit(nodes: List<XNode>) {
            val inner = inlineContent(nodes).trim()
            when {
                inner.isEmpty() -> Unit
                textOf(nodes).isNotBlank() -> parts += "<h$heading>$inner</h$heading>"
                else -> parts += "<p>$inner</p>"
            }
        }

        fun flush() {
            if (pending.isNotEmpty()) emit(pending.toList())
            pending.clear()
        }

        for (child in node.children) {
            when {
                child.type in INLINE_TYPES -> pending += child
                child.type == "p" && hasBlockChild(child.children) -> {
                    flush()
                    parts += blockContent(child.children, level)
                }
                child.type == "p" -> {
                    flush()
                    emit(child.children)
                }
                child.type == "img" -> {
                    flush()
                    parts += processImage(child)
                }
                else -> {
                    flush()
                    parts += processNode(child, level)
                }
            }
        }
        flush()
        return parts
    }

    /** A paragraph that holds blocks is split around them, so no paragraph ends up inside another. */
    private fun processParagraph(node: XNode, level: Int): List<String> =
        if (hasBlockChild(node.children)) {
            blockContent(node.children, level)
        } else {
            listOf("<p>${inlineContent(node.children).trim()}</p>")
        }

    /** Renders inline nodes. Inline elements are rendered recursively. */
    private fun inlineContent(nodes: List<XNode>): String {
        val out = StringBuilder()
        for (child in nodes) {
            when {
                child.isText -> out.append(escapeHtml(child.text))
                child.type == "img" -> out.append(processImage(child))
                child.type == "br" -> out.append("<br/>")
                child.type == "a" -> out
                    .append("<a href=\"").append(escapeHtml(child.attrs["href"].orEmpty())).append("\">")
                    .append(inlineContent(child.children))
                    .append("</a>")
                child.type == "note" -> out.append(wrapInline("sup", child))
                child.type in INLINE_TAGS -> out.append(wrapInline(child.type, child))
                child.type == "strikethrough" -> out.append(wrapInline("s", child))
                child.type == "underline" -> out.append(wrapInline("u", child))
                child.type in TRANSPARENT_INLINE -> out.append(inlineContent(child.children))
                // A block cannot sit inside inline markup, so its content stays inline,
                // separated from the neighbouring text.
                isBlockType(child.type) -> out.append(" ").append(inlineContent(child.children)).append(" ")
                // Unknown elements are transparent: their content is kept, their markup is not.
                else -> out.append(inlineContent(child.children))
            }
        }
        return out.toString()
    }

    private fun wrapInline(tag: String, node: XNode): String = "<$tag>${inlineContent(node.children)}</$tag>"

    private fun processImage(node: XNode): String {
        val relId = node.attrs["src"].orEmpty().removePrefix("#")
        val src = if (relId in imageRels) {
            val data = images[relId]
            if (data != null) usedImages[relId] = data
            relId
        } else {
            node.attrs["src"].orEmpty()
        }
        return "<img src=\"${escapeHtml(src)}\" alt=\"${escapeHtml(node.attrs["alt"].orEmpty())}\"/>"
    }

    private fun processChildren(node: XNode, level: Int): List<String> =
        node.children.flatMap { processNode(it, level) }

    private fun processBlock(node: XNode, level: Int): List<String> {
        val spec = BLOCK_SPECS[node.type] ?: return processChildren(node, level)
        return when (spec.kind) {
            BlockKind.STRUCTURAL -> processChildren(node, level)
            // A subtitle holds inline text only, so it is a paragraph of its own.
            BlockKind.SUBTITLE -> listOf("<p>${inlineContent(node.children).trim()}</p>")
            BlockKind.PRE -> listOf("<pre>${preContent(node.children)}</pre>")
            BlockKind.CONTAINER -> listOf("<${spec.tag}>") +
                containerContent(node.children, level, spec) +
                "</${spec.tag}>"
        }
    }

    /**
     * Renders the children of a container. Children the content model allows are rendered
     * as they are. Runs of other children are wrapped in [BlockSpec.wrap], so a list gets
     * items and a table gets rows and cells.
     */
    private fun containerContent(nodes: List<XNode>, level: Int, spec: BlockSpec): List<String> {
        val allowed = spec.allowed ?: return blockContent(nodes, level)
        val parts = mutableListOf<String>()
        val stray = mutableListOf<XNode>()

        fun flush() {
            if (stray.isEmpty()) return
            val inner = blockContent(stray.toList(), level)
            if (inner.isNotEmpty()) {
                parts += spec.wrap.map { "<$it>" }
                parts += inner
                parts += spec.wrap.reversed().map { "</$it>" }
            }
            stray.clear()
        }

        for (child in nodes) {
            val isSpace = child.isText && child.text.isBlank()
            val isAllowed = child.type in allowed
            when {
                // The run goes on: a space or a stray child belongs to it.
                stray.isNotEmpty() && (isSpace || !isAllowed) -> stray += child
                isSpace -> Unit
                isAllowed -> {
                    flush()
                    parts += processNode(child, level)
                }
                else -> stray += child
            }
        }
        flush()
        return parts
    }

    /**
     * Renders the children of a block container. Inline content between blocks is wrapped
     * in paragraphs, so the result is valid wherever the container sits.
     */
    private fun blockContent(nodes: List<XNode>, level: Int): List<String> {
        val parts = mutableListOf<String>()
        val pending = mutableListOf<XNode>()

        fun flush() {
            val inner = inlineContent(pending).trim()
            when {
                inner.isEmpty() -> Unit
                // Images are flow content of their own and need no paragraph.
                onlyImages(pending) -> parts += inner
                else -> parts += "<p>$inner</p>"
            }
            pending.clear()
        }

        for (child in nodes) {
            if (child.type in INLINE_TYPES || child.type == "img") {
                pending += child
            } else {
                flush()
                parts += processNode(child, level)
            }
        }
        flush()
        return parts
    }

    /** Renders preformatted text. Block elements become lines of their own. */
    private fun preContent(nodes: List<XNode>): String {
        val out = StringBuilder()
        for (child in nodes) {
            when {
                isBlockType(child.type) -> out.append(preContent(child.children)).append("\n")
                child.type in INLINE_TYPES || child.type == "img" -> out.append(inlineContent(listOf(child)))
                else -> out.append(preContent(child.children))
            }
        }
        return out.toString().trimEnd('\n')
    }

    private fun isBlockType(type: String): Boolean = BLOCK_SPECS.containsKey(type)

    private fun hasBlockChild(nodes: List<XNode>): Boolean = nodes.any { isBlockType(it.type) }

    private fun onlyImages(nodes: List<XNode>): Boolean =
        nodes.all { it.type == "img" || (it.isText && it.text.isBlank()) }

    private fun textOf(nodes: List<XNode>): String = nodes.joinToString("") { nodeText(it) }

    private fun nodeText(node: XNode): String =
        if (node.isText) node.text else node.children.joinToString("") { nodeText(it) }

    private companion object {
        /** Elements that appear inside a paragraph or a title as inline content. */
        val INLINE_TYPES = setOf(
            XNode.TEXT, "em", "strong", "a", "br", "sub", "sup", "strikethrough", "underline",
            "spacing", "code", "span", "note", "smallcaps",
        )

        /** Inline elements that map to the HTML element of the same name. */
        val INLINE_TAGS = setOf("em", "strong", "sub", "sup", "code", "span")

        /** Inline elements with no HTML equivalent; only their content is kept. */
        val TRANSPARENT_INLINE = setOf("spacing", "smallcaps")
    }
}

/** Escapes text for HTML element content and attribute values. */
internal fun escapeHtml(s: String): String = s
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

private enum class BlockKind {
    /** Wrapped in an HTML element; its children are blocks. */
    CONTAINER,

    /** A paragraph of inline content. */
    SUBTITLE,

    /** Preformatted text. */
    PRE,

    /** Rendered by a dedicated function (p, section, title, fb3-body). */
    STRUCTURAL,
}

/**
 * Describes one FB3 block element.
 * [allowed] lists the children the HTML content model of [tag] accepts; null means any.
 * [wrap] lists the elements that stray children are put in, outermost first.
 */
private class BlockSpec(
    val kind: BlockKind,
    val tag: String = "",
    val allowed: List<String>? = null,
    val wrap: List<String> = emptyList(),
)

/** The single table of FB3 block elements. A node is a block if and only if its type is in this table. */
private val BLOCK_SPECS: Map<String, BlockSpec> = buildMap {
    put("ol", BlockSpec(BlockKind.CONTAINER, "ol", allowed = listOf("li"), wrap = listOf("li")))
    put("ul", BlockSpec(BlockKind.CONTAINER, "ul", allowed = listOf("li"), wrap = listOf("li")))
    put("li", BlockSpec(BlockKind.CONTAINER, "li"))
    put("blockquote", BlockSpec(BlockKind.CONTAINER, "blockquote"))
    put("table", BlockSpec(BlockKind.CONTAINER, "table", allowed = listOf("tr"), wrap = listOf("tr", "td")))
    put("tr", BlockSpec(BlockKind.CONTAINER, "tr", allowed = listOf("td", "th"), wrap = listOf("td")))
    put("td", BlockSpec(BlockKind.CONTAINER, "td"))
    put("th", BlockSpec(BlockKind.CONTAINER, "th"))
    for (name in listOf(
        "div", "epigraph", "poem", "stanza", "cite", "annotation", "subscription", "notes", "notebody",
    )) {
        put(name, BlockSpec(BlockKind.CONTAINER, "div"))
    }
    put("subtitle", BlockSpec(BlockKind.SUBTITLE))
    put("pre", BlockSpec(BlockKind.PRE))
    for (name in listOf("p", "section", "title", "fb3-body")) {
        put(name, BlockSpec(BlockKind.STRUCTURAL))
    }
}
