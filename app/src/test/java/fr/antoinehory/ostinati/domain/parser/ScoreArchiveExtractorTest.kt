package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.ScoreFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ScoreArchiveExtractorTest {

    private fun buildZip(
        entries: Map<String, String>,
        charset: Charset = Charsets.UTF_8
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out, charset).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `extracts rootfile referenced in META-INF container xml for mxl`() {
        val bytes = buildZip(
            mapOf(
                "META-INF/container.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <container>
                      <rootfiles><rootfile full-path="scores/main.musicxml"/></rootfiles>
                    </container>
                """.trimIndent(),
                "other.xml" to "<ignored/>",
                "scores/main.musicxml" to "<score-partwise/>"
            )
        )
        val result = ScoreArchiveExtractor.extractMainXml(bytes, setOf("musicxml", "xml"))
        assertTrue(result.isSuccess)
        val (name, xml) = result.getOrThrow()
        assertEquals("scores/main.musicxml", name)
        assertEquals("<score-partwise/>", xml)
    }

    @Test
    fun `rejects zip slip traversal entries`() {
        val bytes = buildZip(
            mapOf(
                "../evil.xml" to "<evil/>",
                "foo/../../bar.mscx" to "<evil/>"
            )
        )
        val result = ScoreArchiveExtractor.extractMainXml(bytes, setOf("xml", "mscx"))
        assertTrue(result.isFailure)
    }

    @Test
    fun `fails cleanly on empty archive`() {
        val bytes = buildZip(emptyMap())
        val result = ScoreArchiveExtractor.extractMainXml(bytes, setOf("xml", "musicxml"))
        assertTrue(result.isFailure)
    }

    @Test
    fun `extracts real MuseScore 4 mscz sample archive`() {
        val sampleFile = resolveSampleFile("05_musescore4_piano_polyphony.mscz")
        val result = ScoreArchiveExtractor.extractMainXml(sampleFile.readBytes(), setOf("mscx"))
        assertTrue(result.isSuccess)
        val (name, xml) = result.getOrThrow()
        assertEquals("score.mscx", name)
        assertTrue(xml.contains("<museScore version=\"4.20\">"))
    }

    @Test
    fun `extracts main accented mscx ignoring mss json and excerpts in MuseScore 4 container xml`() {
        val mainScoreName = "Ma Partition d'Été.mscx"
        val mainScoreXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.20">
              <Score>
                <metaTag name="workTitle">Été à la fanfare</metaTag>
                <Part>
                  <Staff id="1"/>
                  <Instrument><trackName>Trompette</trackName></Instrument>
                </Part>
                <Staff id="1">
                  <Measure>
                    <voice>
                      <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                      <Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val bytes = buildZip(
            linkedMapOf(
                "META-INF/container.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <container>
                      <rootfiles>
                        <rootfile full-path="score_style.mss"/>
                        <rootfile full-path="audiosettings.json"/>
                        <rootfile full-path="Excerpts/01_Trompette/01_Trompette.mscx"/>
                        <rootfile full-path="Ma%20Partition%20d'%C3%89t%C3%A9.mscx"/>
                      </rootfiles>
                    </container>
                """.trimIndent(),
                "score_style.mss" to """<museScore version="4.20"><Style/></museScore>""",
                "audiosettings.json" to """{"tracks":[]}""",
                "Excerpts/01_Trompette/01_Trompette.mscx" to """<museScore version="4.20"><Score><Staff id="1"/></Score></museScore>""",
                mainScoreName to mainScoreXml
            )
        )

        val result = ScoreArchiveExtractor.extractMainXml(bytes, setOf("mscx"))
        assertTrue(result.isSuccess)
        val (name, xml) = result.getOrThrow()
        assertEquals(mainScoreName, name)

        val doc = MuseScoreParser.parseMscx(xml, ScoreFormat.MSCZ)
        assertEquals("Été à la fanfare", doc.title)
        assertTrue("Expected staves to be parsed", doc.parts.isNotEmpty())
        assertTrue(
            "Unexpected EMPTY_STAVES warning: ${doc.warnings}",
            doc.warnings.none { it.code == "EMPTY_STAVES" }
        )
    }

    @Test
    fun `fallback scan prefers root mscx over excerpts and ignores mss`() {
        val bytes = buildZip(
            linkedMapOf(
                "score_style.mss" to """<museScore version="4.20"><Style/></museScore>""",
                "Excerpts/01_Trompette/01_Trompette.mscx" to """<museScore version="4.20"><Score><Staff id="1"/></Score></museScore>""",
                "Partition Racine.mscx" to """<museScore version="4.20"><Score><Staff id="1"/></Score></museScore>"""
            )
        )

        val result = ScoreArchiveExtractor.extractMainXml(bytes, setOf("mscx"))
        assertTrue(result.isSuccess)
        assertEquals("Partition Racine.mscx", result.getOrThrow().first)
    }

    @Test
    fun `handles non-utf8 legacy zip entry names with accents`() {
        val bytes = buildZip(
            linkedMapOf(
                "score_style.mss" to """<museScore version="3.02"><Style/></museScore>""",
                "Été.mscx" to """<museScore version="3.02"><Score><Staff id="1"/></Score></museScore>"""
            ),
            charset = Charsets.ISO_8859_1
        )

        val result = ScoreArchiveExtractor.extractMainXml(bytes, setOf("mscx"))
        assertTrue("Unexpected error: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals("Été.mscx", result.getOrThrow().first)
    }
}

internal fun resolveSampleFile(fileName: String): File {
    val candidates = listOf(
        File("sample_scores/$fileName"),
        File("../sample_scores/$fileName")
    )
    return candidates.firstOrNull { it.exists() }
        ?: error("Sample file not found: $fileName (cwd=${File(".").absolutePath})")
}
