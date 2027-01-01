package com.ylsoftware.fb3droid.xml

import com.ylsoftware.fb3droid.BookFormatException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.Charset

class XmlInputTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun declared(encoding: String, text: String) =
        "<?xml version=\"1.0\" encoding=\"$encoding\"?>$text".toByteArray(Charset.forName(encoding))

    private fun utf8(bytes: ByteArray) = String(bytes, Charsets.UTF_8)

    @Test
    fun windows1251IsTranscodedAndDeclarationRewritten() {
        val out = utf8(XmlInput.toUtf8(declared("windows-1251", "<t>Привет</t>")))
        assertTrue(out, out.contains("encoding=\"UTF-8\""))
        assertTrue(out, out.endsWith("<t>Привет</t>"))
    }

    @Test
    fun koi8rIsTranscoded() {
        val out = utf8(XmlInput.toUtf8(declared("KOI8-R", "<t>Мир</t>")))
        assertTrue(out, out.endsWith("<t>Мир</t>"))
    }

    @Test
    fun utf16WithBomIsTranscoded() {
        val bytes = "<?xml version=\"1.0\"?><t>Юг</t>".toByteArray(Charsets.UTF_16)
        assertTrue(utf8(XmlInput.toUtf8(bytes)).endsWith("<t>Юг</t>"))
    }

    @Test
    fun bomlessUtf16IsDetectedByItsZeroBytes() {
        val bytes = "<t>x</t>".toByteArray(Charsets.UTF_16LE)
        assertEquals("<t>x</t>", utf8(XmlInput.toUtf8(bytes)))
    }

    @Test
    fun utf8WithoutDeclarationIsUnchanged() {
        val bytes = "<t>Текст</t>".toByteArray(Charsets.UTF_8)
        assertArrayEquals(bytes, XmlInput.toUtf8(bytes))
    }

    @Test
    fun utf8BomIsDropped() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "<t/>".toByteArray()
        assertEquals("<t/>", utf8(XmlInput.toUtf8(bytes)))
    }

    @Test
    fun unknownEncodingIsRejected() {
        assertThrows(BookFormatException::class.java) {
            XmlInput.toUtf8("<?xml version=\"1.0\" encoding=\"no-such-charset\"?><t/>".toByteArray())
        }
    }

    @Test
    fun doctypeIsRejected() {
        assertThrows(BookFormatException::class.java) {
            XmlInput.toUtf8("<!DOCTYPE t [<!ENTITY e \"x\">]><t/>".toByteArray())
        }
    }

    @Test
    fun doctypeInFileIsRejectedAcrossChunkBoundary() {
        val file = tmp.newFile("doc.xml")
        // The chunk size is 64 KB; put "<!DOCTYPE" so that it starts right at the boundary.
        val padding = " ".repeat(64 * 1024 - 4)
        file.writeText("$padding<!DOCTYPE t><t/>")
        assertThrows(BookFormatException::class.java) { XmlInput.requireNoDoctypeInFile(file) }
    }

    @Test
    fun fileWithoutDoctypePasses() {
        val file = tmp.newFile("ok.xml")
        file.writeText("<t>ok</t>")
        XmlInput.requireNoDoctypeInFile(file)
    }

    @Test
    fun transcodeFileMatchesInMemoryTranscoding() {
        val bytes = declared("windows-1251", "<t>Файл</t>")
        val source = tmp.newFile("src.xml").apply { writeBytes(bytes) }
        val target = tmp.newFile("dst.xml")
        XmlInput.transcodeFile(source, target)
        assertArrayEquals(XmlInput.toUtf8(bytes), target.readBytes())
    }

    @Test
    fun sniffReadsBomsAndDeclarations() {
        assertEquals(Charsets.UTF_8 to 3, XmlInput.sniff(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())))
        assertEquals(Charsets.UTF_16LE to 2, XmlInput.sniff(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), '<'.code.toByte(), 0)))
        val (charset, skip) = XmlInput.sniff("<?xml version='1.0' encoding='windows-1251'?>".toByteArray())
        assertEquals(Charset.forName("windows-1251"), charset)
        assertEquals(0, skip)
        assertEquals(Charsets.UTF_8, XmlInput.sniff("<t/>".toByteArray()).first)
    }
}
