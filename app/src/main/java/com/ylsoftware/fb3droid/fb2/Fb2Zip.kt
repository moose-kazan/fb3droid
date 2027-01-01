package com.ylsoftware.fb3droid.fb2

import com.ylsoftware.fb3droid.BookFormatException
import com.ylsoftware.fb3droid.fb3.LimitExceededException
import com.ylsoftware.fb3droid.fb3.Limits
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * FB2 books packed in a ZIP archive (`.fb2.zip`). The archive may hold other files, such as
 * `.url` shortcuts, which are ignored. If it holds several FB2 files, the largest one is used.
 */
object Fb2Zip {
    private const val FB3_MARKER = "[Content_Types].xml"

    /**
     * True if [file] is a ZIP archive that holds an FB2 file. FB3 containers are not counted,
     * even when they happen to hold an FB2 file, because they have a content types part.
     */
    fun isFb2Zip(file: File): Boolean {
        return try {
            ZipFile(file, Charsets.ISO_8859_1).use { zip ->
                zip.getEntry(FB3_MARKER) == null && pick(zip) != null
            }
        } catch (e: ZipException) {
            false
        }
    }

    /**
     * Extracts the largest FB2 file of the archive [zipFile] into [target]. Entry names are read
     * as bytes, so archives written in a non-UTF-8 code page (common for Cyrillic names) open too.
     */
    fun extract(zipFile: File, target: File) {
        ZipFile(zipFile, Charsets.ISO_8859_1).use { zip ->
            if (zip.size() > Limits.MAX_ENTRIES) {
                throw LimitExceededException("the archive has too many entries")
            }
            val entry = pick(zip) ?: throw BookFormatException("no FB2 file in the archive")
            checkDeclaredSize(entry)
            copyLimited(zip, entry, target)
        }
    }

    /** The largest entry whose name ends with `.fb2`, or null. */
    private fun pick(zip: ZipFile): ZipEntry? {
        var best: ZipEntry? = null
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory || !entry.name.endsWith(".fb2", ignoreCase = true)) continue
            if (best == null || entry.size > best.size) best = entry
        }
        return best
    }

    /** Refuses an entry that is declared too large or compresses implausibly well. */
    private fun checkDeclaredSize(entry: ZipEntry) {
        if (entry.size > Limits.MAX_XML_ENTRY_BYTES) {
            throw LimitExceededException("${entry.name}: entry exceeds size limit")
        }
        if (entry.compressedSize > 0 &&
            entry.size >= Limits.RATIO_CHECK_MIN_BYTES &&
            entry.size / entry.compressedSize > Limits.MAX_COMPRESSION_RATIO
        ) {
            throw LimitExceededException("${entry.name}: implausible compression ratio")
        }
    }

    /** Copies the entry to [target] as a stream. The bytes actually read are counted, since declared sizes can lie. */
    private fun copyLimited(zip: ZipFile, entry: ZipEntry, target: File) {
        zip.getInputStream(entry).use { input ->
            target.outputStream().use { out ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > Limits.MAX_XML_ENTRY_BYTES) {
                        throw LimitExceededException("${entry.name}: entry exceeds size limit")
                    }
                    out.write(buffer, 0, n)
                }
            }
        }
    }
}
