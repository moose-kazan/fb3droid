package com.ylsoftware.fb3droid.xml

import com.ylsoftware.fb3droid.BookFormatException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Reader
import java.nio.charset.Charset

/**
 * Prepares XML input for parsing.
 *
 * Books come in any encoding their declaration names (windows-1251, KOI8-R, UTF-16, ...), but the
 * platform SAX parser does not support every encoding. So the document is decoded in its declared
 * encoding and written out as UTF-8, with the declaration changed to UTF-8 to match.
 *
 * DOCTYPE declarations are rejected, so no entities are expanded.
 */
object XmlInput {
    private const val HEAD_BYTES = 512
    private const val DECLARATION_CHARS = 1024
    private const val DOCTYPE = "<!DOCTYPE"
    private const val STREAM_CHUNK = 64 * 1024
    private val ENCODING_ATTRIBUTE = Regex("""encoding\s*=\s*(["'])([A-Za-z0-9._:-]+)\1""")

    /** Returns the document as UTF-8 bytes. Throws if it has a DOCTYPE or an unknown encoding. */
    fun toUtf8(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(bytes.size)
        transcode({ ByteArrayInputStream(bytes) }, out)
        val result = out.toByteArray()
        requireNoDoctype(result)
        return result
    }

    /** Writes the UTF-8 form of [source] to [target], without loading the whole file into memory. */
    fun transcodeFile(source: File, target: File) {
        FileOutputStream(target).use { out -> transcode({ FileInputStream(source) }, out) }
    }

    /** Throws if the UTF-8 file [file] contains a DOCTYPE. The file is read in chunks. */
    fun requireNoDoctypeInFile(file: File) {
        val pattern = DOCTYPE.toByteArray(Charsets.UTF_8)
        FileInputStream(file).use { input ->
            val chunk = ByteArray(STREAM_CHUNK)
            var carry = ByteArray(0)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                val window = carry + chunk.copyOf(n)
                if (window.containsSequence(pattern)) throw doctypeError()
                // Keep the tail that could be the start of a match in the next chunk.
                val keep = minOf(window.size, pattern.size - 1)
                carry = window.copyOfRange(window.size - keep, window.size)
            }
        }
    }

    /** Throws if the UTF-8 [bytes] contain a DOCTYPE. */
    fun requireNoDoctype(bytes: ByteArray) {
        if (bytes.containsSequence(DOCTYPE.toByteArray(Charsets.UTF_8))) throw doctypeError()
    }

    private fun doctypeError() = BookFormatException("DOCTYPE declarations are not allowed")

    private fun transcode(open: () -> InputStream, out: OutputStream) {
        val (charset, bomLength) = open().use { sniff(readHead(it)) }
        open().use { raw ->
            skip(raw, bomLength)
            if (charset == Charsets.UTF_8) {
                // Already UTF-8: copy the bytes as they are.
                raw.copyTo(out)
                return
            }
            val reader = InputStreamReader(raw, charset)
            val writer = OutputStreamWriter(out, Charsets.UTF_8)
            val head = readChars(reader, DECLARATION_CHARS)
            val end = if (head.startsWith("<?xml")) head.indexOf("?>") else -1
            if (end >= 0) {
                writer.write(ENCODING_ATTRIBUTE.replace(head.substring(0, end + 2), "encoding=\"UTF-8\""))
                writer.write(head.substring(end + 2))
            } else {
                writer.write(head)
            }
            reader.copyTo(writer)
            writer.flush()
        }
    }

    /**
     * The charset of a document, from its byte order mark or its XML declaration, and the number
     * of BOM bytes to skip. Without either, the document is UTF-8.
     */
    internal fun sniff(head: ByteArray): Pair<Charset, Int> {
        fun at(i: Int): Int = if (i < head.size) head[i].toInt() and 0xFF else -1
        when {
            at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF -> return Charsets.UTF_8 to 3
            at(0) == 0xFE && at(1) == 0xFF -> return Charsets.UTF_16BE to 2
            at(0) == 0xFF && at(1) == 0xFE -> return Charsets.UTF_16LE to 2
            at(0) == 0x00 && at(1) == '<'.code -> return Charsets.UTF_16BE to 0
            at(0) == '<'.code && at(1) == 0x00 -> return Charsets.UTF_16LE to 0
        }

        val ascii = String(head, Charsets.ISO_8859_1)
        if (!ascii.startsWith("<?xml")) return Charsets.UTF_8 to 0
        val declaration = ascii.substringBefore("?>")
        val name = ENCODING_ATTRIBUTE.find(declaration)?.groupValues?.get(2)
            ?: return Charsets.UTF_8 to 0
        val charset = try {
            Charset.forName(name)
        } catch (e: IllegalArgumentException) {
            throw BookFormatException("unsupported encoding: $name", e)
        }
        return charset to 0
    }

    private fun readHead(input: InputStream): ByteArray {
        val buffer = ByteArray(HEAD_BYTES)
        var n = 0
        while (n < HEAD_BYTES) {
            val r = input.read(buffer, n, HEAD_BYTES - n)
            if (r < 0) break
            n += r
        }
        return buffer.copyOf(n)
    }

    private fun readChars(reader: Reader, max: Int): String {
        val buffer = CharArray(max)
        var n = 0
        while (n < max) {
            val r = reader.read(buffer, n, max - n)
            if (r < 0) break
            n += r
        }
        return String(buffer, 0, n)
    }

    private fun skip(input: InputStream, count: Int) {
        var left = count
        while (left > 0 && input.read() >= 0) left--
    }

    internal fun ByteArray.containsSequence(pattern: ByteArray): Boolean {
        if (pattern.isEmpty() || pattern.size > size) return false
        outer@ for (start in 0..size - pattern.size) {
            for (k in pattern.indices) {
                if (this[start + k] != pattern[k]) continue@outer
            }
            return true
        }
        return false
    }
}
