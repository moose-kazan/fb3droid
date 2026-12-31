package com.ylsoftware.fb3droid.fb3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchivePathTest {

    @Test
    fun cleanResolvesDotsAndParents() {
        assertEquals("fb3/body.xml", ArchivePath.clean("fb3/../fb3/./body.xml"))
        assertEquals(".", ArchivePath.clean(""))
    }

    @Test
    fun joinSkipsEmptyElements() {
        assertEquals("x", ArchivePath.join("", "x"))
        assertEquals("", ArchivePath.join("", ""))
        assertEquals("fb3/_rels/body.xml.rels", ArchivePath.join("fb3", "_rels", "body.xml.rels"))
    }

    @Test
    fun dirAndBase() {
        assertEquals("fb3", ArchivePath.dir("fb3/body.xml"))
        assertEquals(".", ArchivePath.dir("body.xml"))
        assertEquals("body.xml", ArchivePath.base("fb3/body.xml"))
    }

    @Test
    fun percentDecodeRestoresUtf8AndKeepsInvalidEscapes() {
        assertEquals("фb3/body.xml", ArchivePath.percentDecode("%D1%84b3/body.xml"))
        assertEquals("a%ZZb%2", ArchivePath.percentDecode("a%ZZb%2"))
        assertEquals("a+b", ArchivePath.percentDecode("a+b"))
    }

    @Test
    fun matchesEntryWrittenEitherEscapedOrDecoded() {
        assertTrue(ArchivePath.matches("фb3/body.xml", "%D1%84b3/body.xml"))
        assertTrue(ArchivePath.matches("%D1%84b3/body.xml", "%D1%84b3/body.xml"))
        assertFalse(ArchivePath.matches("fb3/body.xml", "%D1%84b3/body.xml"))
    }

    @Test
    fun resolveTargetTreatsLeadingSlashAsPackageRoot() {
        assertEquals("fb3/description.xml", ArchivePath.resolveTarget("", "/fb3/description.xml"))
        assertEquals("b.xml", ArchivePath.resolveTarget("", "/a/../b.xml"))
        assertEquals("meta/core.xml", ArchivePath.resolveTarget("", "meta/core.xml"))
    }
}
