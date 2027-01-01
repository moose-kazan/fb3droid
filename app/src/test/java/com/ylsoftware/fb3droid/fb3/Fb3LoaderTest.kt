package com.ylsoftware.fb3droid.fb3

import com.ylsoftware.fb3droid.BookFormatException

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Fb3LoaderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val body = """
        <fb3-body>
          <section>
            <title><p>Hi</p></title>
            <p>Text <em>x</em></p>
            <img src="#rId1" alt="pic"/>
          </section>
        </fb3-body>
    """.trimIndent()

    private val standardEntries: Map<String, ByteArray> = mapOf(
        "[Content_Types].xml" to
            """<Types><Override PartName="/fb3/body.xml" ContentType="application/fb3-body+xml"/></Types>""".utf8(),
        "fb3/body.xml" to body.utf8(),
        "fb3/_rels/body.xml.rels" to
            """<Relationships><Relationship Id="rId1" Type="http://www.fictionbook.org/FictionBook3/relationships/image" Target="images/a.png"/></Relationships>""".utf8(),
        "fb3/images/a.png" to byteArrayOf(1, 2, 3),
        "_rels/.rels" to
            """<Relationships><Relationship Id="r1" Type="http://www.fictionbook.org/FictionBook3/relationships/Book" Target="/fb3/description.xml"/></Relationships>""".utf8(),
        "fb3/description.xml" to
            """<fb3-description id="d1"><title><main>My Book</main></title><fb3-relations><subject link="author"><title><main>Ann Author</main></title></subject></fb3-relations></fb3-description>""".utf8(),
    )

    private fun load(entries: Map<String, ByteArray>): Fb3Book =
        Fb3Loader.load(writeZip(tmp.newFile("book.fb3"), entries))

    @Test
    fun loadsBodyImagesAndDescription() {
        val book = load(standardEntries)

        assertEquals("My Book", book.metadata.title)
        assertEquals(listOf("Ann Author"), book.metadata.authors)
        assertEquals("images/a.png", book.imageRels["rId1"])
        assertArrayEquals(byteArrayOf(1, 2, 3), book.images["rId1"])
    }

    @Test
    fun fallsBackToCorePropertiesWithoutDescription() {
        val entries = standardEntries - "fb3/description.xml" + mapOf(
            "meta/core.xml" to
                """<coreProperties><title>Core title</title><creator>Core author</creator></coreProperties>""".utf8(),
        )

        val book = load(entries)

        assertEquals("Core title", book.metadata.title)
        assertEquals(listOf("Core author"), book.metadata.authors)
    }

    @Test
    fun convertsLoadedBodyToHtml() {
        val book = load(standardEntries)
        val html = HtmlConverter(book.imageRels, book.images).convert(book.body)

        assertTrue(html.html.contains("<h2>Hi</h2>"))
        assertTrue(html.html.contains("<p>Text <em>x</em></p>"))
        assertTrue(html.html.contains("<img src=\"rId1\" alt=\"pic\"/>"))
        assertArrayEquals(byteArrayOf(1, 2, 3), html.images["rId1"])
    }

    @Test
    fun resolvesEscapedTargetsAgainstUnicodeEntryNames() {
        // The archive stores Cyrillic names as UTF-8; relationships and content types escape them as URIs.
        val entries = mapOf(
            "[Content_Types].xml" to
                """<Types><Override PartName="/%D1%84b3/body.xml" ContentType="application/fb3-body+xml"/></Types>""".utf8(),
            "фb3/body.xml" to body.utf8(),
            "фb3/_rels/body.xml.rels" to
                """<Relationships><Relationship Id="rId1" Type="http://www.fictionbook.org/FictionBook3/relationships/image" Target="images/a.png"/></Relationships>""".utf8(),
            "фb3/images/a.png" to byteArrayOf(4, 5),
            "_rels/.rels" to
                """<Relationships><Relationship Id="r2" Type="http://www.fictionbook.org/FictionBook3/relationships/Book" Target="/%D1%84b3/description.xml"/></Relationships>""".utf8(),
            "фb3/description.xml" to
                """<fb3-description><title><main>Unicode Book</main></title></fb3-description>""".utf8(),
        )

        val book = load(entries)

        assertEquals("Unicode Book", book.metadata.title)
        assertArrayEquals(byteArrayOf(4, 5), book.images["rId1"])
    }

    @Test
    fun archiveWithoutBodyIsAnError() {
        val entries = standardEntries - "fb3/body.xml" - "[Content_Types].xml"

        val error = assertThrows(BookFormatException::class.java) { load(entries) }

        assertTrue(error.message!!.contains("body.xml not found"))
    }

    @Test
    fun malformedBodyIsAnError() {
        val entries = standardEntries + ("fb3/body.xml" to "<fb3-body><section></fb3-body>".utf8())

        assertThrows(BookFormatException::class.java) { load(entries) }
    }
}
