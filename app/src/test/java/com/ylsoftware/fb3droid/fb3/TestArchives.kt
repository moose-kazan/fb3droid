package com.ylsoftware.fb3droid.fb3

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes a ZIP file with the given entries, in order, and returns it. */
internal fun writeZip(file: File, entries: Map<String, ByteArray>): File {
    ZipOutputStream(file.outputStream()).use { zip ->
        for ((name, data) in entries) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(data)
            zip.closeEntry()
        }
    }
    return file
}

internal fun String.utf8(): ByteArray = toByteArray(Charsets.UTF_8)
