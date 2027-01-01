package com.ylsoftware.fb3droid

object BookFile {
    /** Extensions of the formats the app reads: FB3 (ZIP container) and FB2 (XML). */
    private val EXTENSIONS = listOf(".fb3", ".fb2", ".fb2.zip")
    private const val MAX_STEM = 120

    /**
     * Returns true if a file with this display name may be a book:
     * - a name ending with `.fb3` or `.fb2` (case-insensitive);
     * - a name without an extension, or an unknown name. Such files are sent to the
     *   opener, which decides from the content whether they are FB3 or FB2.
     *
     * Any other extension (for example `.epub` or `.zip`, including `.fb2.zip`) is rejected.
     */
    fun mayBeBook(fileName: String?): Boolean {
        if (fileName.isNullOrEmpty()) return true
        if (EXTENSIONS.any { fileName.endsWith(it, ignoreCase = true) }) return true
        return !fileName.contains('.')
    }

    /**
     * Name of the FB2 file extracted from a `.fb2.zip` named [displayName]. The archive name
     * without `.zip` is used, with characters that are unsafe in a file name replaced.
     * Letters of any script are kept. Empty names become `book.fb2`.
     */
    fun storedNameForFb2Zip(displayName: String?): String {
        val name = displayName.orEmpty().dropSuffixIgnoreCase(".zip").dropSuffixIgnoreCase(".fb2")
        val stem = name
            .map { if (it.isLetterOrDigit() || it in " ._-()") it else '_' }
            .joinToString("")
            .trim()
            .trimStart('.')
            .take(MAX_STEM)
            .trim()
        return "${stem.ifEmpty { "book" }}.fb2"
    }

    private fun String.dropSuffixIgnoreCase(suffix: String): String =
        if (endsWith(suffix, ignoreCase = true)) dropLast(suffix.length) else this
}
