package com.ylsoftware.fb3droid.fb3

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipFile

class LimitsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun archive(): ZipFile = ZipFile(
        writeZip(
            tmp.newFile("archive.zip"),
            mapOf("small.bin" to ByteArray(100) { 1 }, "other.bin" to ByteArray(100) { 2 }),
        ),
    )

    @Test
    fun readsEntryWithinLimits() {
        archive().use { zip ->
            val data = Budget(1_000).readEntry(zip, zip.getEntry("small.bin"), 200)
            assertArrayEquals(ByteArray(100) { 1 }, data)
        }
    }

    @Test
    fun rejectsEntryLargerThanItsLimit() {
        archive().use { zip ->
            assertThrows(LimitExceededException::class.java) {
                Budget(1_000).readEntry(zip, zip.getEntry("small.bin"), 50)
            }
        }
    }

    @Test
    fun rejectsReadsThatExceedTheArchiveTotal() {
        archive().use { zip ->
            val budget = Budget(150)
            budget.readEntry(zip, zip.getEntry("small.bin"), 200)
            assertThrows(LimitExceededException::class.java) {
                budget.readEntry(zip, zip.getEntry("other.bin"), 200)
            }
        }
    }
}
