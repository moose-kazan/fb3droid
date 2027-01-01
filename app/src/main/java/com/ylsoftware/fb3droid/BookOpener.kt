package com.ylsoftware.fb3droid

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.text.Html
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.URLSpan
import android.provider.OpenableColumns
import com.ylsoftware.fb3droid.fb2.Fb2Reader
import com.ylsoftware.fb3droid.fb2.Fb2Zip
import com.ylsoftware.fb3droid.fb3.Fb3Loader
import com.ylsoftware.fb3droid.fb3.HtmlConverter
import com.ylsoftware.fb3droid.fb3.LimitExceededException
import com.ylsoftware.fb3droid.fb3.Limits
import com.ylsoftware.fb3droid.fb3.Metadata
import com.ylsoftware.fb3droid.fb3.escapeHtml
import java.io.File
import java.io.IOException
import kotlin.math.max

/**
 * Turns the book into text for the reader. The book is kept in app storage (filesDir),
 * so it can be shown again after the app restarts and no storage permission is needed.
 * FB3 books are ZIP containers; anything else is read as FB2 (XML, any encoding).
 * Blocking: call it from a background thread.
 */
object BookOpener {
    /** Images are downscaled so that their longer side fits into this many pixels. */
    private const val MAX_IMAGE_SIDE = 1600
    private const val FB3_FILE = "book.fb3"
    private const val FB2_FILE = "book.fb2"
    private const val TEMP_FILE = "book.tmp"
    private const val EXTRACT_FILE = "book.extract"

    /** The parts of a book that the reader shows. */
    private class Content(val html: String, val images: Map<String, ByteArray>, val metadata: Metadata)

    /**
     * Copies the book from [uri] into app storage and returns its text. The stored book is
     * replaced only after the new one has loaded, so a broken file does not remove the old one.
     */
    fun open(context: Context, uri: Uri): Spanned {
        val temp = File(context.filesDir, TEMP_FILE)
        val extracted = File(context.filesDir, EXTRACT_FILE)
        try {
            copyToFile(context, uri, temp)
            // A .fb2.zip is unpacked, and the FB2 file is stored under a name taken from the archive.
            val (source, name) = if (Fb2Zip.isFb2Zip(temp)) {
                Fb2Zip.extract(temp, extracted)
                extracted to BookFile.storedNameForFb2Zip(displayName(context, uri))
            } else {
                temp to storedName(temp)
            }
            val text = render(context, source)
            removeStored(context)
            if (!source.renameTo(File(context.filesDir, name))) throw IOException("cannot store the book")
            return text
        } finally {
            temp.delete()
            extracted.delete()
        }
    }

    /** The book stored by the last successful [open], or null if there is none. */
    fun openStored(context: Context): Spanned? {
        val stored = storedBooks(context).firstOrNull() ?: return null
        return render(context, stored)
    }

    /** Book files in app storage. Only one is kept: the one stored by the last [open]. */
    private fun storedBooks(context: Context): List<File> =
        context.filesDir
            .listFiles { f -> f.isFile && (f.name.endsWith(".fb2") || f.name.endsWith(".fb3")) }
            .orEmpty()
            .toList()

    private fun removeStored(context: Context) {
        storedBooks(context).forEach { it.delete() }
    }

    /** The name the file was picked under, or its last path segment if the provider gives no name. */
    private fun displayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return uri.lastPathSegment
    }

    private fun storedName(file: File): String = if (isZip(file)) FB3_FILE else FB2_FILE

    /** A ZIP container starts with the local file header signature "PK\u0003\u0004". */
    private fun isZip(file: File): Boolean {
        val magic = ByteArray(4)
        val read = file.inputStream().use { it.read(magic) }
        return read == 4 && magic[0] == 'P'.code.toByte() && magic[1] == 'K'.code.toByte() &&
            magic[2] == 3.toByte() && magic[3] == 4.toByte()
    }

    private fun render(context: Context, file: File): Spanned {
        val content = if (isZip(file)) readFb3(file) else readFb2(context, file)
        val html = buildHeader(content.metadata.title, content.metadata.authors) + content.html
        return routeLinks(
            Html.fromHtml(
                html,
                Html.FROM_HTML_MODE_LEGACY,
                imageGetter(context.resources, content.images),
                null,
            ),
        )
    }

    /**
     * Turns the links of [text] into [ExternalLinkSpan]s for links to other applications.
     * Other links lose their link span but keep their text.
     */
    private fun routeLinks(text: Spanned): Spanned {
        val result = SpannableStringBuilder(text)
        for (span in result.getSpans(0, result.length, URLSpan::class.java)) {
            val start = result.getSpanStart(span)
            val end = result.getSpanEnd(span)
            val flags = result.getSpanFlags(span)
            result.removeSpan(span)
            LinkPolicy.externalUrl(span.url)?.let {
                result.setSpan(ExternalLinkSpan(it), start, end, flags)
            }
        }
        return result
    }

    private fun readFb3(file: File): Content {
        val book = Fb3Loader.load(file)
        val converted = HtmlConverter(book.imageRels, book.images).convert(book.body)
        return Content(converted.html, converted.images, book.metadata)
    }

    private fun readFb2(context: Context, file: File): Content {
        val book = Fb2Reader.read(file, context.filesDir)
        return Content(book.html, book.images, book.metadata)
    }

    private fun copyToFile(context: Context, uri: Uri, target: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("cannot open the selected file")
        input.use { source ->
            target.outputStream().use { out ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val n = source.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > Limits.MAX_ARCHIVE_BYTES) {
                        throw LimitExceededException("file exceeds size limit")
                    }
                    out.write(buffer, 0, n)
                }
            }
        }
    }

    private fun buildHeader(title: String, authors: List<String>): String = buildString {
        if (title.isNotEmpty()) append("<h1>").append(escapeHtml(title)).append("</h1>")
        if (authors.isNotEmpty()) append("<p>").append(escapeHtml(authors.joinToString(", "))).append("</p>")
    }

    private fun imageGetter(resources: Resources, images: Map<String, ByteArray>) =
        Html.ImageGetter { src ->
            val bitmap = images[src]?.let { decodeScaled(it) }
            bitmap?.let { BitmapDrawable(resources, it).apply { setBounds(0, 0, it.width, it.height) } }
        }

    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_SIDE) sample *= 2
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }
}
