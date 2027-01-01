package com.ylsoftware.fb3droid.xml

import com.ylsoftware.fb3droid.BookFormatException
import java.io.ByteArrayOutputStream

/** Base64 decoding for embedded images (the standard alphabet). Whitespace is ignored. */
object Base64 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val values = IntArray(128) { -1 }.also { table ->
        for (i in ALPHABET.indices) table[ALPHABET[i].code] = i
    }

    /** Decodes [text]. Decoding stops at the first '='. Throws on any other character. */
    fun decode(text: CharSequence): ByteArray {
        val out = ByteArrayOutputStream(text.length / 4 * 3)
        var buffer = 0
        var bits = 0
        for (c in text) {
            if (c == '=') break
            if (c.isWhitespace()) continue
            val value = if (c.code < values.size) values[c.code] else -1
            if (value < 0) throw BookFormatException("invalid base64 data")
            buffer = ((buffer shl 6) or value) and 0xFFFF
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
