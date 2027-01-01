package com.ylsoftware.fb3droid

/**
 * Decides which links in a book are opened, and where. Links to other applications
 * (http, https, mailto) open there. Anchors (`#id`), relative references to other parts of
 * the book, and every other scheme (javascript:, intent:, file:, content:) are ignored.
 */
object LinkPolicy {
    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")
    private val EXTERNAL_SCHEMES = setOf("http", "https", "mailto")

    /** The trimmed link if it should open in another application, or null if it is ignored. */
    fun externalUrl(href: String?): String? {
        val url = href?.trim().orEmpty()
        val scheme = SCHEME.find(url)?.groupValues?.get(1)?.lowercase() ?: return null
        return url.takeIf { scheme in EXTERNAL_SCHEMES }
    }
}
