package com.ylsoftware.fb3droid.fb3

import org.junit.Assert.assertEquals
import org.junit.Test

class MetadataTest {

    @Test
    fun authorNamePrefersFullTitle() {
        assertEquals("Ann Author", authorName(" Ann Author ", "X", "Y", "Z"))
    }

    @Test
    fun authorNameJoinsNamePartsWhenTitleIsMissing() {
        assertEquals("Ann B Author", authorName("", "Ann", " B ", "Author"))
    }

    @Test
    fun onlyAuthorSubjectsAreRead() {
        val root = XmlTree.parse(
            """
            <fb3-description>
              <title><main>Book</main></title>
              <fb3-relations>
                <subject link="author"><first-name>Ann</first-name><last-name>Author</last-name></subject>
                <subject link="illustrator"><title><main>Someone</main></title></subject>
              </fb3-relations>
            </fb3-description>
            """.trimIndent().utf8(),
        ).single()

        val metadata = descriptionMetadata(root)

        assertEquals("Book", metadata.title)
        assertEquals(listOf("Ann Author"), metadata.authors)
    }

    @Test
    fun coreTitleAndCreatorFillOnlyEmptyFields() {
        val core = XmlTree.parse("<coreProperties><title>Core</title><creator>Core Author</creator></coreProperties>".utf8()).single()

        val filled = Metadata(title = "Own").fillFromCore(core)

        assertEquals("Own", filled.title)
        assertEquals(listOf("Core Author"), filled.authors)
    }
}
