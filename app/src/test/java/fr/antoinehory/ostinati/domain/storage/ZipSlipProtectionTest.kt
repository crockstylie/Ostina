package fr.antoinehory.ostinati.domain.storage

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipSlipProtectionTest {

    private fun buildRawZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun unpack_blocksParentDirectoryTraversal() {
        val zip = buildRawZip(
            listOf(
                "manifest.json" to "{}".toByteArray(),
                "../evil.xml" to "<x/>".toByteArray()
            )
        )
        val res = OstinatiPackageZip.unpack(zip)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is SecurityException)
    }

    @Test
    fun unpack_blocksNestedTraversal() {
        val zip = buildRawZip(listOf("scores/../../etc/passwd" to "root".toByteArray()))
        val res = OstinatiPackageZip.unpack(zip)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is SecurityException)
    }

    @Test
    fun unpack_blocksAbsoluteUnixPath() {
        val zip = buildRawZip(listOf("/tmp/evil.musicxml" to "<x/>".toByteArray()))
        val res = OstinatiPackageZip.unpack(zip)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is SecurityException)
    }

    @Test
    fun unpack_blocksWindowsBackslashPath() {
        val zip = buildRawZip(listOf("scores\\..\\evil.xml" to "<x/>".toByteArray()))
        val res = OstinatiPackageZip.unpack(zip)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is SecurityException)
    }

    @Test
    fun unpack_blocksWindowsDriveLetterPath() {
        val zip = buildRawZip(listOf("C:/Windows/evil.xml" to "<x/>".toByteArray()))
        val res = OstinatiPackageZip.unpack(zip)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is SecurityException)
    }

    @Test
    fun unpack_blocksMissingManifest() {
        val zip = buildRawZip(listOf("scores/a.musicxml" to "<x/>".toByteArray()))
        val res = OstinatiPackageZip.unpack(zip)
        assertTrue(res.isFailure)
    }

    @Test
    fun unpack_blocksManifestWithTraversalEntryPath() {
        val evilManifest = """
            {"version":1,"type":"SCORE","title":"Trap","scores":[
              {"id":"1","title":"Trap","entryPath":"../escape.xml","format":"MUSIC_XML"}
            ]}
        """.trimIndent()
        val zip = buildRawZip(listOf("manifest.json" to evilManifest.toByteArray()))
        val res = OstinatiPackageZip.unpack(zip)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is SecurityException)
    }
}
