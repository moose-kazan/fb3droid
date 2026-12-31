package com.ylsoftware.fb3droid

object BookFile {
    const val EXTENSION = ".fb3"

    /**
     * Returns true if a file with this display name may be an FB3 book:
     * - a name ending with `.fb3` (case-insensitive);
     * - a name without an extension, or an unknown name. Such files are sent to the
     *   loader, which decides from the content whether they are FB3.
     *
     * Any other extension (for example `.epub` or `.zip`) is rejected.
     */
    fun mayBeFb3(fileName: String?): Boolean {
        if (fileName.isNullOrEmpty()) return true
        if (fileName.endsWith(EXTENSION, ignoreCase = true)) return true
        return !fileName.contains('.')
    }
}
