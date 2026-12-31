package com.ylsoftware.fb3droid

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.text.Html
import android.text.Spanned
import com.ylsoftware.fb3droid.fb3.Fb3Loader
import com.ylsoftware.fb3droid.fb3.HtmlConverter
import com.ylsoftware.fb3droid.fb3.LimitExceededException
import com.ylsoftware.fb3droid.fb3.Limits
import com.ylsoftware.fb3droid.fb3.escapeHtml
import java.io.File
import java.io.IOException
import kotlin.math.max

/**
 * Turns the book into text for the reader. The book is kept in app storage (filesDir),
 * so it can be shown again after the app restarts and no storage permission is needed.
 * Blocking: call it from a background thread.
 */
object BookOpener {
    /** Images are downscaled so that their longer side fits into this many pixels. */
    private const val MAX_IMAGE_SIDE = 1600
    private const val BOOK_FILE = "book.fb3"
    private const val TEMP_FILE = "book.tmp"

    /**
     * Copies the book from [uri] into app storage and returns its text. The stored book is
     * replaced only after the new one has loaded, so a broken file does not remove the old one.
     */
    fun open(context: Context, uri: Uri): Spanned {
        val temp = File(context.filesDir, TEMP_FILE)
        try {
            copyToFile(context, uri, temp)
            val text = render(context, temp)
            val stored = File(context.filesDir, BOOK_FILE)
            stored.delete()
            if (!temp.renameTo(stored)) throw IOException("cannot store the book")
            return text
        } finally {
            temp.delete()
        }
    }

    /** The book stored by the last successful [open], or null if there is none. */
    fun openStored(context: Context): Spanned? {
        val stored = File(context.filesDir, BOOK_FILE)
        return if (stored.isFile) render(context, stored) else null
    }

    private fun render(context: Context, file: File): Spanned {
        val book = Fb3Loader.load(file)
        val converted = HtmlConverter(book.imageRels, book.images).convert(book.body)
        val html = buildHeader(book.metadata.title, book.metadata.authors) + converted.html
        return Html.fromHtml(
            html,
            Html.FROM_HTML_MODE_LEGACY,
            imageGetter(context.resources, converted.images),
            null,
        )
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
