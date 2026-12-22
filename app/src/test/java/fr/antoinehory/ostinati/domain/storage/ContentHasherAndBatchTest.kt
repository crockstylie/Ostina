package fr.antoinehory.ostinati.domain.storage

import fr.antoinehory.ostinati.domain.parser.ScoreArchiveExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ContentHasherAndBatchTest {

    @Test
    fun sha256Hex_isDeterministicAndStandardLength() {
        val h1 = ContentHasher.sha256Hex("ostinati-score-data".toByteArray())
        val h2 = ContentHasher.sha256Hex("ostinati-score-data".toByteArray())
        val h3 = ContentHasher.sha256Hex("ostinati-score-other".toByteArray())

        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        // Known SHA-256 of empty bytes
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ContentHasher.sha256Hex(ByteArray(0))
        )
    }

    @Test
    fun extractAllScoreEntries_filtersNonMusicalAndBlocksZipSlip() {
        val zipBytes = buildZip(
            mapOf(
                "folder/piece1.musicxml" to "<score-partwise/>".toByteArray(),
                "folder/piece2.mscz" to "fake-mscz".toByteArray(),
                "folder/readme.txt" to "ignore me".toByteArray(),
                "folder/cover.pdf" to "%PDF".toByteArray(),
                "__MACOSX/._piece1.musicxml" to "appledouble".toByteArray(),
                "../../evil.musicxml" to "zip-slip".toByteArray()
            )
        )

        val result = ScoreArchiveExtractor.extractAllScoreEntries(zipBytes).getOrThrow()
        val names = result.map { it.first }
        assertEquals(listOf("folder/piece1.musicxml", "folder/piece2.mscz"), names)
    }

    @Test
    fun batchImportModels_progressFractionIsClamped() {
        assertEquals(0f, BatchImportProgress(0, 0, "").fraction, 0.0001f)
        assertEquals(0.5f, BatchImportProgress(50, 100, "a.xml").fraction, 0.0001f)
        assertEquals(1f, BatchImportProgress(120, 100, "z.xml").fraction, 0.0001f)

        val report = BatchImportReport(
            importedCount = 10,
            duplicateCount = 2,
            ignoredCount = 1,
            errorCount = 0
        )
        assertTrue(report.hasIssues)
    }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
