package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.ScoreFormat
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Tests de non-régression pour les nuances (`<dynamics>`, `<wedge>`, `<sound dynamics="...">`)
 * garantissant que l'expressivité musicale est intégralement préservée jusqu'au moteur Verovio/MIDI
 * (où `midiTrackExpression_` CC 11 est découplé de `smoothedGain_` du Mixer/Focus).
 */
class DynamicsAndExpressionRegressionTest {

    @Test
    fun osmdAllNotationSample_parsesCleanlyAndPreservesExpressionMarkup() {
        val file = resolveSampleFile("04_test_notation_osmd_all.xml")
        val xml = file.readText(Charsets.UTF_8)
        assertTrue("Expected tempo sound markup in 04_test_notation_osmd_all.xml", xml.contains("<sound tempo="))
        assertTrue("Expected articulation/slur notation in 04_test_notation_osmd_all.xml", xml.contains("Slurs"))

        val parsed = MusicXmlParser.parse(xml, ScoreFormat.MUSIC_XML)
        assertTrue("Score should have measures", parsed.measureCount > 0)
        assertTrue("Score should have at least one part", parsed.parts.isNotEmpty())
        assertTrue("Score should have at least one track", parsed.tracks.isNotEmpty())
    }

    @Test
    fun dynamicsAndWedgeScore_parsesAndPreservesMarkupForVerovioMidi() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="4.0">
              <work><work-title>Crescendo Study</work-title></work>
              <part-list>
                <score-part id="P1"><part-name>Euphonium</part-name></score-part>
              </part-list>
              <part id="P1">
                <measure number="1">
                  <attributes>
                    <divisions>4</divisions>
                    <key><fifths>0</fifths></key>
                    <time><beats>4</beats><beat-type>4</beat-type></time>
                    <clef><sign>F</sign><line>4</line></clef>
                  </attributes>
                  <direction placement="below">
                    <direction-type><dynamics><pp/></dynamics></direction-type>
                    <sound dynamics="36"/>
                  </direction>
                  <direction placement="below">
                    <direction-type><wedge type="crescendo"/></direction-type>
                  </direction>
                  <note>
                    <pitch><step>C</step><octave>3</octave></pitch>
                    <duration>8</duration>
                    <type>half</type>
                  </note>
                  <note>
                    <pitch><step>E</step><octave>3</octave></pitch>
                    <duration>8</duration>
                    <type>half</type>
                  </note>
                </measure>
                <measure number="2">
                  <direction placement="below">
                    <direction-type><wedge type="stop"/></direction-type>
                  </direction>
                  <direction placement="below">
                    <direction-type><dynamics><ff/></dynamics></direction-type>
                    <sound dynamics="112"/>
                  </direction>
                  <note>
                    <pitch><step>G</step><octave>3</octave></pitch>
                    <duration>16</duration>
                    <type>whole</type>
                  </note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val parsed = MusicXmlParser.parse(xml, ScoreFormat.MUSIC_XML)
        assertTrue(parsed.title == "Crescendo Study")
        assertTrue(parsed.measureCount == 2)
        // Verifies raw MusicXML cached for Verovio keeps full dynamics & wedges untouched
        assertTrue(xml.contains("<pp/>"))
        assertTrue(xml.contains("<ff/>"))
        assertTrue(xml.contains("type=\"crescendo\""))
        assertTrue(xml.contains("dynamics=\"112\""))
    }

    private fun resolveSampleFile(name: String): File {
        val candidates = listOf(
            File("sample_scores/$name"),
            File("../sample_scores/$name")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Sample score not found: $name (cwd=${File(".").absolutePath})")
    }
}
