package com.ylsoftware.fb3droid

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookFileTest {

    @Test
    fun acceptsFb3Extension() {
        assertTrue(BookFile.mayBeFb3("book.fb3"))
    }

    @Test
    fun acceptsUppercaseExtension() {
        assertTrue(BookFile.mayBeFb3("BOOK.FB3"))
    }

    @Test
    fun rejectsOtherExtensions() {
        assertFalse(BookFile.mayBeFb3("book.fb2"))
        assertFalse(BookFile.mayBeFb3("book.zip"))
        assertFalse(BookFile.mayBeFb3("book.epub"))
        assertFalse(BookFile.mayBeFb3("book.fb3.txt"))
    }

    @Test
    fun acceptsNameWithoutExtensionForContentCheck() {
        assertTrue(BookFile.mayBeFb3("Anathomy tutorial example"))
        assertTrue(BookFile.mayBeFb3("fb3"))
    }

    @Test
    fun acceptsMissingNameForContentCheck() {
        assertTrue(BookFile.mayBeFb3(null))
        assertTrue(BookFile.mayBeFb3(""))
    }
}
