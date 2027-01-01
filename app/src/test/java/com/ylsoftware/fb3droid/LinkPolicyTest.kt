package com.ylsoftware.fb3droid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkPolicyTest {

    @Test
    fun httpAndHttpsOpenExternally() {
        assertEquals("https://example.com/book", LinkPolicy.externalUrl("https://example.com/book"))
        assertEquals("http://example.com", LinkPolicy.externalUrl("http://example.com"))
    }

    @Test
    fun schemeIsCaseInsensitiveAndUrlIsTrimmed() {
        assertEquals("HTTPS://EXAMPLE.COM", LinkPolicy.externalUrl("  HTTPS://EXAMPLE.COM  "))
    }

    @Test
    fun mailtoOpensExternally() {
        assertEquals("mailto:a@example.com", LinkPolicy.externalUrl("mailto:a@example.com"))
    }

    @Test
    fun anchorsAreIgnored() {
        assertNull(LinkPolicy.externalUrl("#note1"))
        assertNull(LinkPolicy.externalUrl("#"))
    }

    @Test
    fun relativeReferencesToOtherPartsAreIgnored() {
        assertNull(LinkPolicy.externalUrl("chapter2.html"))
        assertNull(LinkPolicy.externalUrl("chapter2.html#note"))
    }

    @Test
    fun otherSchemesAreIgnored() {
        assertNull(LinkPolicy.externalUrl("javascript:alert(1)"))
        assertNull(LinkPolicy.externalUrl("intent://example.com#Intent;end"))
        assertNull(LinkPolicy.externalUrl("file:///sdcard/book.fb2"))
        assertNull(LinkPolicy.externalUrl("content://com.example/doc"))
    }

    @Test
    fun emptyAndMissingLinksAreIgnored() {
        assertNull(LinkPolicy.externalUrl(null))
        assertNull(LinkPolicy.externalUrl(""))
        assertNull(LinkPolicy.externalUrl("   "))
    }
}
