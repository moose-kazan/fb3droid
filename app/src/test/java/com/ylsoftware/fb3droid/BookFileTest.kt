package com.ylsoftware.fb3droid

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
        assertFalse(BookFile.mayBeBook("book.fb2.zip"))
        assertFalse(BookFile.mayBeBook("book.epub"))
        assertFalse(BookFile.mayBeBook("book.fb3.txt"))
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
