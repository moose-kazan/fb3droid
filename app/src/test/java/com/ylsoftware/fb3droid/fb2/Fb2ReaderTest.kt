package com.ylsoftware.fb3droid.fb2

import com.ylsoftware.fb3droid.BookFormatException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.Charset

class Fb2ReaderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val defaultDescription = """
        <description><title-info>
          <author><first-name>Лев</first-name><last-name>Толстой</last-name></author>
          <book-title>Война</book-title>
        </title-info></description>
    """.trimIndent()

    /** Builds an FB2 document in [encoding] and returns it as a file. */
    private fun book(
        body: String,
        encoding: String = "UTF-8",
        description: String = defaultDescription,
        binaries: String = "",
    ): File {
        val text = """<?xml version="1.0" encoding="$encoding"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
            $description<body>$body</body>$binaries</FictionBook>""".trimIndent()
        val file = tmp.newFile()
        file.writeBytes(text.toByteArray(Charset.forName(encoding)))
        return file
    }

    private fun read(file: File) = Fb2Reader.read(file, tmp.root)

    @Test
    fun readsTitleAndAuthors() {
        val metadata = read(book("<section><p>x</p></section>")).metadata
        assertEquals("Война", metadata.title)
        assertEquals(listOf("Лев Толстой"), metadata.authors)
    }

    @Test
    fun nicknameIsUsedWhenThereAreNoNames() {
        val description = "<description><title-info><author><nickname>Ник</nickname></author>" +
            "<book-title>T</book-title></title-info></description>"
        assertEquals(listOf("Ник"), read(book("<p>x</p>", description = description)).metadata.authors)
    }

    @Test
    fun windows1251TextIsDecoded() {
        val html = read(book("<section><p>Привет, мир</p></section>", encoding = "windows-1251")).html
        assertTrue(html, html.contains("<p>Привет, мир</p>"))
        assertEquals("Война", read(book("<p>x</p>", encoding = "windows-1251")).metadata.title)
    }

    @Test
    fun koi8rTextIsDecoded() {
        val html = read(book("<p>Мир</p>", encoding = "KOI8-R")).html
        assertTrue(html, html.contains("<p>Мир</p>"))
    }

    @Test
    fun utf16TextIsDecoded() {
        val html = read(book("<p>Юг</p>", encoding = "UTF-16")).html
        assertTrue(html, html.contains("<p>Юг</p>"))
    }

    @Test
    fun bodyTitleBecomesH1AndSectionTitleH2() {
        val html = read(book("<title><p>Часть</p></title><section><title><p>Глава</p></title><p>T</p></section>")).html
        assertTrue(html, html.contains("<h1>Часть</h1>"))
        assertTrue(html, html.contains("<h2>Глава</h2>"))
    }

    @Test
    fun titleParagraphsAreSeparatedByASpace() {
        val html = read(book("<section><title><p>Глава</p><p>1</p></title></section>")).html
        assertTrue(html, html.contains("<h2>Глава 1</h2>"))
    }

    @Test
    fun emptyLineBecomesBreak() {
        val html = read(book("<section><p>a</p><empty-line/><p>b</p></section>")).html
        assertTrue(html, html.contains("<p>a</p>\n<br/>\n<p>b</p>"))
    }

    @Test
    fun inlineMarkupIsKept() {
        val html = read(book("<section><p><emphasis>e</emphasis> <strong>s</strong> <strikethrough>x</strikethrough></p></section>")).html
        assertTrue(html, html.contains("<em>e</em> <strong>s</strong> <s>x</s>"))
    }

    @Test
    fun poemLinesBecomeLinesOfOneParagraph() {
        val html = read(book("<section><poem><stanza><v>строка 1</v><v>строка 2</v></stanza></poem></section>")).html
        assertTrue(html, html.contains("<p>строка 1<br/>строка 2<br/></p>"))
    }

    @Test
    fun imageIsLinkedToItsBinary() {
        val binaries = "<binary id=\"pic.png\" content-type=\"image/png\">AAEC</binary>"
        val book = read(book("<section><image l:href=\"#pic.png\"/></section>", binaries = binaries))
        assertTrue(book.html, book.html.contains("<img src=\"pic.png\" alt=\"\"/>"))
        assertArrayEquals(byteArrayOf(0, 1, 2), book.images["pic.png"])
    }

    @Test
    fun annotationAndCoverAreNotInTheText() {
        val description = "<description><title-info><book-title>T</book-title>" +
            "<annotation><p>Аннотация</p></annotation>" +
            "<coverpage><image l:href=\"#cover.jpg\"/></coverpage></title-info></description>"
        val html = read(book("<section><p>Текст</p></section>", description = description)).html
        assertFalse(html, html.contains("Аннотация"))
        assertFalse(html, html.contains("cover.jpg"))
        assertTrue(html, html.contains("<p>Текст</p>"))
    }

    @Test
    fun textIsEscaped() {
        val html = read(book("<section><p>1 &lt; 2 &amp; 3</p></section>")).html
        assertTrue(html, html.contains("<p>1 &lt; 2 &amp; 3</p>"))
    }

    @Test
    fun rejectsOtherRootElement() {
        val file = tmp.newFile().apply { writeText("<?xml version=\"1.0\"?><html><body/></html>") }
        assertThrows(BookFormatException::class.java) { read(file) }
    }

    @Test
    fun rejectsDoctype() {
        val file = tmp.newFile().apply {
            writeText("<?xml version=\"1.0\"?><!DOCTYPE FictionBook><FictionBook/>")
        }
        assertThrows(BookFormatException::class.java) { read(file) }
    }

    @Test
    fun leavesNoTemporaryFileBehind() {
        read(book("<p>x</p>"))
        assertEquals(emptyList<String>(), tmp.root.listFiles()!!.filter { it.name.startsWith("fb2-") }.map { it.name })
    }
}
