package com.ylsoftware.fb3droid.fb3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlConverterTest {

    private fun convert(
        xml: String,
        imageRels: Map<String, String> = emptyMap(),
        images: Map<String, ByteArray> = emptyMap(),
    ): HtmlConverter.Result {
        val body = XmlTree.parse("<fb3-body>$xml</fb3-body>".utf8(), collapseWhitespace = true)
        return HtmlConverter(imageRels, images).convert(body)
    }

    private fun html(xml: String): String = convert(xml).html

    @Test
    fun paragraphKeepsInlineMarkup() {
        assertEquals("<p>Hello <em>world</em></p>", html("<p>Hello <em>world</em></p>"))
    }

    @Test
    fun strikethroughAndUnderlineMapToTextViewTags() {
        assertEquals(
            "<p><s>a</s><u>b</u></p>",
            html("<p><strikethrough>a</strikethrough><underline>b</underline></p>"),
        )
    }

    @Test
    fun unknownInlineElementKeepsItsContentOnly() {
        assertEquals("<p>bar</p>", html("<p><foo>bar</foo></p>"))
    }

    @Test
    fun textIsEscaped() {
        assertEquals("<p>a &lt; b &amp; c</p>", html("<p>a &lt; b &amp; c</p>"))
    }

    @Test
    fun titleBecomesHeadingOneLevelBelowSection() {
        val xml = "<section><title><p>Chapter</p></title><p>Body</p></section>"
        assertEquals("<h2>Chapter</h2>\n<p>Body</p>", html(xml))
    }

    @Test
    fun strayListChildrenAreWrappedInItems() {
        assertEquals("<ul>\n<li>\n<p>a</p>\n</li>\n</ul>", html("<ul><p>a</p></ul>"))
    }

    @Test
    fun blockInsideParagraphSplitsIt() {
        val result = html("<p>before<div><p>in</p></div>after</p>")

        assertTrue(result.contains("<p>before</p>"))
        assertTrue(result.contains("<p>after</p>"))
        assertFalse(result.contains("<p><div>"))
    }

    @Test
    fun imageReferencesItsRelationshipAndKeepsBytes() {
        val result = convert(
            "<img src=\"#r1\" alt=\"pic\"/>",
            imageRels = mapOf("r1" to "images/a.png"),
            images = mapOf("r1" to byteArrayOf(9)),
        )

        assertEquals("<img src=\"r1\" alt=\"pic\"/>", result.html)
        assertEquals(1, result.images.size)
    }

    @Test
    fun unknownImageKeepsItsSource() {
        assertEquals("<img src=\"#missing\" alt=\"\"/>", html("<img src=\"#missing\"/>"))
    }
}
