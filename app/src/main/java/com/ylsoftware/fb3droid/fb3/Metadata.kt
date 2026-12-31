package com.ylsoftware.fb3droid.fb3

/**
 * Book metadata. Only the title and the authors are read so far;
 * fb32epub also reads annotation, language, dates and ISBN.
 */
data class Metadata(
    val title: String = "",
    val authors: List<String> = emptyList(),
)

/** Reads the title and the authors from the book description (description.xml). */
internal fun descriptionMetadata(root: XNode): Metadata {
    val authors = root.child("fb3-relations")
        ?.childrenNamed("subject")
        ?.filter { it.attrs["link"] == "author" }
        ?.mapNotNull { subject ->
            authorName(
                display = subject.child("title")?.childText("main").orEmpty(),
                first = subject.childText("first-name"),
                middle = subject.childText("middle-name"),
                last = subject.childText("last-name"),
            ).ifEmpty { null }
        }
        .orEmpty()

    return Metadata(
        title = root.child("title")?.childText("main").orEmpty().trim(),
        authors = authors,
    )
}

/** The full title of an author if present, otherwise the first, middle and last name joined. */
internal fun authorName(display: String, first: String, middle: String, last: String): String {
    val full = display.trim()
    if (full.isNotEmpty()) return full
    return listOf(first, middle, last)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
}

/** Fills the fields still empty from the OPC core properties (dc:title, dc:creator). */
internal fun Metadata.fillFromCore(core: XNode): Metadata {
    val coreTitle = core.childText("title").trim()
    val coreCreator = core.childText("creator").trim()
    return copy(
        title = title.ifEmpty { coreTitle },
        authors = authors.ifEmpty { if (coreCreator.isEmpty()) emptyList() else listOf(coreCreator) },
    )
}
