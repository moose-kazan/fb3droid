package com.ylsoftware.fb3droid.fb3

import org.xml.sax.SAXException
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** The FB3 file is malformed or does not contain a book. */
class Fb3Exception(message: String, cause: Throwable? = null) : IOException(message, cause)

/** A loaded book: the parsed body, image paths and bytes by relationship id, and metadata. */
class Fb3Book(
    val body: List<XNode>,
    val imageRels: Map<String, String>,
    val images: Map<String, ByteArray>,
    val metadata: Metadata,
)

/**
 * Loads FB3 files (OPC/ZIP containers). Port of fb32epub's loader (loader.go, metadata.go).
 * Every archive read goes through [Budget], so the limits in [Limits] apply.
 */
object Fb3Loader {
    private const val DEFAULT_BODY_PATH = "fb3/body.xml"
    private const val FB3_BODY_CONTENT_TYPE = "application/fb3-body+xml"
    private val IMAGE_REL_TYPES = setOf(
        "http://www.fictionbook.org/index.php/3.0/rel/image",
        "http://www.fictionbook.org/FictionBook3/relationships/image",
    )

    fun load(file: File): Fb3Book = ZipFile(file).use { ArchiveReader(it).load() }

    private class Relation(val type: String, val target: String)

    private class ArchiveReader(private val zip: ZipFile) {
        private val entries: List<ZipEntry> = Collections.list(zip.entries())
        private val budget = Budget(Limits.MAX_ARCHIVE_BYTES)

        fun load(): Fb3Book {
            if (entries.size > Limits.MAX_ENTRIES) {
                throw Fb3Exception("archive has ${entries.size} entries, limit is ${Limits.MAX_ENTRIES}")
            }

            val bodyPath = discoverBodyPath()
            val (bodyBytes, imageRels) = extractBodyAndRels(bodyPath)
            val bodyDir = ArchivePath.dir(bodyPath)
            val images = extractImages(imageRels, bodyDir)
            val metadata = loadMetadata(bodyDir)

            val body = try {
                XmlTree.parse(bodyBytes, collapseWhitespace = true)
            } catch (e: SAXException) {
                throw Fb3Exception("parse fb3 body: ${e.message}", e)
            }
            return Fb3Book(body, imageRels, images, metadata)
        }

        /** Returns the archive path of body.xml, from the Override in [Content_Types].xml. */
        private fun discoverBodyPath(): String {
            val contentTypes = findEntry("[content_types].xml") ?: return DEFAULT_BODY_PATH
            val data = readEntry(contentTypes, Limits.MAX_XML_ENTRY_BYTES)
            // A malformed [Content_Types].xml falls back to the default path, as in fb32epub.
            // Other failures (such as a parser that is not available) are not hidden.
            val root = try {
                parseRoot(data, "[Content_Types].xml")
            } catch (e: Fb3Exception) {
                return DEFAULT_BODY_PATH
            }

            for (override in root.childrenNamed("Override")) {
                if (override.attrs["ContentType"] == FB3_BODY_CONTENT_TYPE) {
                    val partName = override.attrs["PartName"].orEmpty().removePrefix("/")
                    if (partName.isNotEmpty()) return partName
                }
            }
            return DEFAULT_BODY_PATH
        }

        /** Reads body.xml and the image relationships from body.xml.rels next to it. */
        private fun extractBodyAndRels(bodyPath: String): Pair<ByteArray, Map<String, String>> {
            val relsPath = ArchivePath.join(
                ArchivePath.dir(bodyPath), "_rels", ArchivePath.base(bodyPath) + ".rels",
            )
            var body: ByteArray? = null
            val imageRels = LinkedHashMap<String, String>()

            for (entry in entries) {
                if (ArchivePath.matches(entry.name, bodyPath)) {
                    body = readEntry(entry, Limits.MAX_XML_ENTRY_BYTES)
                } else if (ArchivePath.matches(entry.name, relsPath)) {
                    val data = readEntry(entry, Limits.MAX_XML_ENTRY_BYTES)
                    for (rel in parseRoot(data, "body.xml.rels").childrenNamed("Relationship")) {
                        val type = rel.attrs["Type"].orEmpty()
                        if (type in IMAGE_REL_TYPES) {
                            imageRels[rel.attrs["Id"].orEmpty()] = rel.attrs["Target"].orEmpty().removePrefix("/")
                        }
                    }
                }
            }

            val bodyBytes = body ?: throw Fb3Exception("body.xml not found in archive")
            return bodyBytes to imageRels
        }

        /** Loads every image listed in the relationships, not only those used in the body. */
        private fun extractImages(imageRels: Map<String, String>, bodyDir: String): Map<String, ByteArray> {
            val images = LinkedHashMap<String, ByteArray>()
            for ((relId, imagePath) in imageRels) {
                val entry = findEntry(imagePath, ArchivePath.join(bodyDir, imagePath)) ?: continue
                images[relId] = readEntry(entry, Limits.MAX_IMAGE_ENTRY_BYTES)
            }
            return images
        }

        /** Reads the description (the Book relationship target, or description.xml next to the body) and core properties. */
        private fun loadMetadata(bodyDir: String): Metadata {
            val descriptionPath = descriptionPath(bodyDir)
            val fromDescription = findEntry(descriptionPath)?.let { entry ->
                descriptionMetadata(parseRoot(readEntry(entry, Limits.MAX_XML_ENTRY_BYTES), "description.xml"))
            } ?: Metadata()

            val core = corePropertiesPath()?.let { findEntry(it) }?.let { entry ->
                parseRoot(readEntry(entry, Limits.MAX_XML_ENTRY_BYTES), "core properties")
            }
            return if (core != null) fromDescription.fillFromCore(core) else fromDescription
        }

        private fun descriptionPath(bodyDir: String): String {
            val book = readRels("_rels/.rels").firstOrNull { it.type.endsWith("/relationships/Book") }
            return if (book != null) {
                ArchivePath.resolveTarget("", book.target)
            } else {
                ArchivePath.join(bodyDir, "description.xml")
            }
        }

        private fun corePropertiesPath(): String {
            val core = readRels("_rels/.rels").firstOrNull { it.type.endsWith("/core-properties") }
            return if (core != null) ArchivePath.resolveTarget("", core.target) else "meta/core.xml"
        }

        private fun readRels(relsPath: String): List<Relation> {
            val entry = findEntry(relsPath) ?: return emptyList()
            val data = readEntry(entry, Limits.MAX_XML_ENTRY_BYTES)
            return parseRoot(data, relsPath).childrenNamed("Relationship").map {
                Relation(type = it.attrs["Type"].orEmpty(), target = it.attrs["Target"].orEmpty())
            }
        }

        /** The first entry whose name matches one of [candidates] (see [ArchivePath.matches]). */
        private fun findEntry(vararg candidates: String): ZipEntry? =
            entries.firstOrNull { entry -> candidates.any { ArchivePath.matches(entry.name, it) } }

        private fun readEntry(entry: ZipEntry, max: Long): ByteArray = budget.readEntry(zip, entry, max)

        private fun parseRoot(data: ByteArray, what: String): XNode {
            val root = try {
                XmlTree.parse(data).firstOrNull { !it.isText }
            } catch (e: SAXException) {
                throw Fb3Exception("parse $what: ${e.message}", e)
            }
            return root ?: throw Fb3Exception("parse $what: no root element")
        }
    }
}
