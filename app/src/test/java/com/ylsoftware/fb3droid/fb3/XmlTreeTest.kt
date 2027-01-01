package com.ylsoftware.fb3droid.fb3

import com.ylsoftware.fb3droid.BookFormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class XmlTreeTest {

    @Test
    fun buildsElementsAttributesAndText() {
        val root = XmlTree.parse("<a><b x=\"1\">t</b></a>".utf8()).single()
        assertEquals("a", root.type)
        val b = root.child("b")!!
        assertEquals("1", b.attrs["x"])
        assertEquals("t", b.directText())
    }

    @Test
    fun dropsNamespacePrefixes() {
        val root = XmlTree.parse("<f:a xmlns:f=\"urn:x\"><f:b/></f:a>".utf8()).single()
        assertEquals("a", root.type)
        assertEquals("b", root.children.single().type)
    }

    @Test
    fun collapsesWhitespaceOnlyWhenAsked() {
        val raw = XmlTree.parse("<p>a\n   b</p>".utf8()).single()
        assertEquals("a\n   b", raw.directText())

        val collapsed = XmlTree.parse("<p>a\n   b</p>".utf8(), collapseWhitespace = true).single()
        assertEquals("a b", collapsed.directText())
    }

    @Test
    fun rejectsDoctypeSoEntitiesAreNotExpanded() {
        assertThrows(BookFormatException::class.java) {
            XmlTree.parse("<!DOCTYPE a [<!ENTITY e \"x\">]><a>&e;</a>".utf8())
        }
    }
}
