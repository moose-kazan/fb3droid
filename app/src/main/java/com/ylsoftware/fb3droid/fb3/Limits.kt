package com.ylsoftware.fb3droid.fb3

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Resource limits for reading untrusted FB3 archives.
 * Ported from fb32epub's `limits` package; the values are the same.
 */
object Limits {
    /** Largest uncompressed XML part (body, description, relationships, core properties). */
    const val MAX_XML_ENTRY_BYTES: Long = 64L * 1024 * 1024

    /** Largest uncompressed image. */
    const val MAX_IMAGE_ENTRY_BYTES: Long = 32L * 1024 * 1024

    /** Total uncompressed bytes read from one archive. Also used as the largest accepted file size. */
    const val MAX_ARCHIVE_BYTES: Long = 512L * 1024 * 1024

    /** Largest number of entries in an archive. */
    const val MAX_ENTRIES: Int = 10_000

    /** Highest accepted uncompressed/compressed ratio for entries of at least [RATIO_CHECK_MIN_BYTES]. */
    const val MAX_COMPRESSION_RATIO: Long = 100

    /** Size from which the compression ratio is checked. */
    const val RATIO_CHECK_MIN_BYTES: Long = 10L * 1024 * 1024
}

/** An entry, or the archive as a whole, is larger than allowed. */
class LimitExceededException(message: String) : IOException(message)

/** Tracks the uncompressed bytes read from one archive against a total. */
class Budget(private val total: Long) {
    private var used = 0L

    /**
     * Returns the contents of [entry]. Fails if the entry is larger than [max] bytes,
     * compresses implausibly well, or the archive budget is used up. The declared sizes
     * are checked first for an early refusal, then the bytes actually read are checked.
     */
    fun readEntry(zip: ZipFile, entry: ZipEntry, max: Long): ByteArray {
        if (entry.size > max) {
            throw LimitExceededException("${entry.name}: entry exceeds size limit")
        }
        if (entry.compressedSize > 0 &&
            entry.size >= Limits.RATIO_CHECK_MIN_BYTES &&
            entry.size / entry.compressedSize > Limits.MAX_COMPRESSION_RATIO
        ) {
            throw LimitExceededException("${entry.name}: implausible compression ratio")
        }

        val data = zip.getInputStream(entry).use { it.readAtMost(max) }
            ?: throw LimitExceededException("${entry.name}: entry exceeds size limit")
        if (used + data.size > total) {
            throw LimitExceededException("${entry.name}: archive total exceeds limit")
        }
        used += data.size
        return data
    }
}

/** Reads the whole stream, or returns null if it holds more than [max] bytes. */
private fun InputStream.readAtMost(max: Long): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        if (out.size().toLong() + n > max) return null
        out.write(buffer, 0, n)
    }
}
