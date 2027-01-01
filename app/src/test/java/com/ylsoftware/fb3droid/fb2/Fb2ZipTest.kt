package com.ylsoftware.fb3droid.fb2

import com.ylsoftware.fb3droid.BookFormatException
import com.ylsoftware.fb3droid.fb3.LimitExceededException
import com.ylsoftware.fb3droid.fb3.Limits
import com.ylsoftware.fb3droid.fb3.utf8
import com.ylsoftware.fb3droid.fb3.writeZip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Fb2ZipTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val fb2 = (
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">" +
            "<body><section><p>Текст</p></section></body></FictionBook>"
        ).utf8()

    @Test
    fun extractsTheFb2FromTheArchive() {
        val zip = writeZip(tmp.newFile("book.zip"), mapOf("book.fb2" to fb2))
        assertTrue(Fb2Zip.isFb2Zip(zip))

        val out = tmp.newFile("out.fb2")
        Fb2Zip.extract(zip, out)
        assertArrayEquals(fb2, out.readBytes())
    }

    @Test
    fun picksTheLargestFb2AndIgnoresOtherFiles() {
        val zip = writeZip(
            tmp.newFile("book.zip"),
            mapOf(
                "small.fb2" to "x".utf8(),
                "Шорткат.url" to "[InternetShortcut]".utf8(),
                "big.fb2" to fb2,
            ),
        )
        val out = tmp.newFile("out.fb2")
        Fb2Zip.extract(zip, out)
        assertArrayEquals(fb2, out.readBytes())
    }

    @Test
    fun readsNamesInANonUtf8CodePage() {
        val file = tmp.newFile("book.zip")
        ZipOutputStream(file.outputStream(), Charset.forName("IBM866")).use { zip ->
            zip.putNextEntry(ZipEntry("Книга - тест.fb2"))
            zip.write(fb2)
            zip.closeEntry()
        }
        assertTrue(Fb2Zip.isFb2Zip(file))

        val out = tmp.newFile("out.fb2")
        Fb2Zip.extract(file, out)
        assertArrayEquals(fb2, out.readBytes())
    }

    @Test
    fun fb3ContainerIsNotAnFb2Zip() {
        val zip = writeZip(
            tmp.newFile("book.fb3"),
            mapOf("[Content_Types].xml" to "<Types/>".utf8(), "part.fb2" to fb2),
        )
        assertFalse(Fb2Zip.isFb2Zip(zip))
    }

    @Test
    fun archiveWithoutFb2IsRejected() {
        val zip = writeZip(tmp.newFile("other.zip"), mapOf("readme.txt" to "hi".utf8()))
        assertFalse(Fb2Zip.isFb2Zip(zip))
        assertThrows(BookFormatException::class.java) {
            Fb2Zip.extract(zip, tmp.newFile("out.fb2"))
        }
    }

    @Test
    fun notAZipIsNotAnFb2Zip() {
        val file = tmp.newFile("plain.fb2").apply { writeBytes(fb2) }
        assertFalse(Fb2Zip.isFb2Zip(file))
    }

    @Test
    fun compressionBombIsRejected() {
        // Eleven megabytes of zeros compress far beyond the allowed ratio.
        val zip = writeZip(
            tmp.newFile("bomb.zip"),
            mapOf("book.fb2" to ByteArray(11 * 1024 * 1024)),
        )
        assertThrows(LimitExceededException::class.java) {
            Fb2Zip.extract(zip, tmp.newFile("out.fb2"))
        }
    }

    @Test
    fun tooManyEntriesAreRejected() {
        val entries = LinkedHashMap<String, ByteArray>()
        for (i in 0..Limits.MAX_ENTRIES) entries["f$i.txt"] = ByteArray(0)
        entries["book.fb2"] = fb2
        val zip = writeZip(tmp.newFile("many.zip"), entries)
        assertThrows(LimitExceededException::class.java) {
            Fb2Zip.extract(zip, tmp.newFile("out.fb2"))
        }
    }
}
