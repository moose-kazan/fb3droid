package com.ylsoftware.fb3droid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookFileTest {

    @Test
    fun acceptsFb3AndFb2Extensions() {
        assertTrue(BookFile.mayBeBook("book.fb3"))
        assertTrue(BookFile.mayBeBook("book.fb2"))
    }

    @Test
    fun acceptsUppercaseExtensions() {
        assertTrue(BookFile.mayBeBook("BOOK.FB3"))
        assertTrue(BookFile.mayBeBook("BOOK.FB2"))
    }

    @Test
    fun rejectsOtherExtensions() {
        assertFalse(BookFile.mayBeBook("book.zip"))
        assertFalse(BookFile.mayBeBook("book.epub"))
        assertFalse(BookFile.mayBeBook("book.fb3.txt"))
    }

    @Test
    fun acceptsFb2ZipArchives() {
        assertTrue(BookFile.mayBeBook("book.fb2.zip"))
        assertTrue(BookFile.mayBeBook("BOOK.FB2.ZIP"))
    }

    @Test
    fun storedNameForFb2ZipDropsZipAndKeepsLetters() {
        assertEquals(
            "Маркус_Зусак_-_Книжный_вор.fb2",
            BookFile.storedNameForFb2Zip("Маркус_Зусак_-_Книжный_вор.fb2.zip"),
        )
        assertEquals(
            "Сатоси Ягисава. Дни - royallib.com.fb2",
            BookFile.storedNameForFb2Zip("Сатоси Ягисава. Дни - royallib.com.fb2.zip"),
        )
    }

    @Test
    fun storedNameForFb2ZipReplacesUnsafeCharacters() {
        assertEquals("a_b_c_.fb2", BookFile.storedNameForFb2Zip("a/b:c?.fb2.zip"))
        assertEquals("book.fb2", BookFile.storedNameForFb2Zip(null))
        assertEquals("book.fb2", BookFile.storedNameForFb2Zip(".fb2.zip"))
        assertEquals("Книга.fb2", BookFile.storedNameForFb2Zip("Книга"))
    }

    @Test
    fun storedNameForFb2ZipIsLengthLimited() {
        val name = BookFile.storedNameForFb2Zip("x".repeat(300) + ".fb2.zip")
        assertEquals(120 + ".fb2".length, name.length)
    }

    @Test
    fun acceptsNameWithoutExtensionForContentCheck() {
        assertTrue(BookFile.mayBeBook("Anathomy tutorial example"))
        assertTrue(BookFile.mayBeBook("fb3"))
    }

    @Test
    fun acceptsMissingNameForContentCheck() {
        assertTrue(BookFile.mayBeBook(null))
        assertTrue(BookFile.mayBeBook(""))
    }
}
