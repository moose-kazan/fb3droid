package com.ylsoftware.fb3droid

object BookFile {
    /** Extensions of the formats the app reads: FB3 (ZIP container) and FB2 (XML). */
    private val EXTENSIONS = listOf(".fb3", ".fb2")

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
}
