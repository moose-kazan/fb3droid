package com.ylsoftware.fb3droid.xml

import com.ylsoftware.fb3droid.BookFormatException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Base64Test {

    @Test
    fun decodesPlainText() {
        assertArrayEquals(byteArrayOf(0, 1, 2), Base64.decode("AAEC"))
    }

    @Test
    fun decodesPaddedText() {
        assertArrayEquals(byteArrayOf(0, 1), Base64.decode("AAE="))
        assertArrayEquals(byteArrayOf(0), Base64.decode("AA=="))
    }

    @Test
    fun ignoresWhitespaceAsInsideFb2Binaries() {
        assertArrayEquals(byteArrayOf(0, 1, 2), Base64.decode("\n  AA\r\n  EC  \n"))
    }

    @Test
    fun rejectsInvalidCharacters() {
        assertThrows(BookFormatException::class.java) { Base64.decode("AA!C") }
    }
}
