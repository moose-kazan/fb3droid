package com.ylsoftware.fb3droid.fb3

/** Path helpers for OPC/ZIP entry names. Entry names always use forward slashes. */
internal object ArchivePath {

    /** Removes "." and empty segments and resolves "..", like Go's path.Clean. */
    fun clean(path: String): String {
        val absolute = path.startsWith("/")
        val parts = ArrayList<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> {
                    if (parts.isNotEmpty() && parts.last() != "..") {
                        parts.removeAt(parts.lastIndex)
                    } else if (!absolute) {
                        parts.add("..")
                    }
                }
                else -> parts.add(segment)
            }
        }
        val joined = parts.joinToString("/")
        return when {
            absolute -> "/$joined"
            joined.isEmpty() -> "."
            else -> joined
        }
    }

    /** Joins path elements, skipping empty ones. Returns "" if all of them are empty. */
    fun join(vararg elements: String): String {
        val nonEmpty = elements.filter { it.isNotEmpty() }
        return if (nonEmpty.isEmpty()) "" else clean(nonEmpty.joinToString("/"))
    }

    fun dir(path: String): String = clean(path.substringBeforeLast('/', "."))

    fun base(path: String): String = path.substringAfterLast('/')

    /**
     * Decodes percent-escapes (%D1%84 -> the UTF-8 character). OPC targets and part names are
     * URIs, so they may be escaped while the ZIP entry name is not, and the other way round.
     * Invalid escapes are kept as they are.
     */
    fun percentDecode(path: String): String {
        if (!path.contains('%')) return path
        val bytes = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < path.length) {
            val hex = if (path[i] == '%' && i + 2 < path.length) path.substring(i + 1, i + 3) else null
            if (hex != null && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                bytes.write(hex.toInt(16))
                i += 3
            } else {
                bytes.write(path[i].toString().toByteArray(Charsets.UTF_8))
                i++
            }
        }
        return bytes.toString(Charsets.UTF_8.name())
    }

    /** True if an entry name is [path], either as written or with percent-escapes decoded. */
    fun matches(entryName: String, path: String): Boolean =
        entryName.equals(path, ignoreCase = true) || entryName.equals(percentDecode(path), ignoreCase = true)

    /** Resolves a relationship target. A target starting with "/" is relative to the package root. */
    fun resolveTarget(baseDir: String, target: String): String =
        if (target.startsWith("/")) clean(target.substring(1)) else join(baseDir, target)
}
