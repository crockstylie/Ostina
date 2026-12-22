package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.ScoreEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicXmlParserTest {

    @Test
    fun `parses partwise MusicXML with title, tempo, repeat and rehearsal mark`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <work><work-title>Marche d'Essai</work-title></work>
              <identification><creator type="composer">Ostinati Test</creator></identification>
              <part-list>
                <score-part id="P1">
                  <part-name>Trompette Sib</part-name>
                  <midi-instrument id="P1-I1">
                    <midi-channel>1</midi-channel>
                    <midi-program>57</midi-program>
                  </midi-instrument>
                </score-part>
              </part-list>
              <part id="P1">
                <measure number="1">
                  <barline location="left"><repeat direction="forward"/></barline>
                  <attributes>
                    <divisions>4</divisions>
                    <key><fifths>-2</fifths></key>
                    <time><beats>4</beats><beat-type>4</beat-type></time>
                    <clef><sign>G</sign><line>2</line></clef>
                  </attributes>
                  <direction><direction-type><rehearsal>A</rehearsal></direction-type></direction>
                  <direction><sound tempo="112"/></direction>
                  <note>
                    <pitch><step>C</step><octave>4</octave></pitch>
                    <duration>4</duration>
                    <voice>1</voice>
                    <type>quarter</type>
                  </note>
                  <note>
                    <rest/>
                    <duration>4</duration>
                    <voice>1</voice>
                    <type>quarter</type>
                  </note>
                  <barline location="right"><repeat direction="backward"/></barline>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val doc = MusicXmlParser.parse(xml)
        assertEquals("Marche d'Essai", doc.title)
        assertEquals("Ostinati Test", doc.composer)
        assertEquals(112, doc.defaultTempoBpm)
        assertEquals(1, doc.parts.size)
        assertEquals(56, doc.parts[0].info.midiProgram)
        assertEquals(1, doc.sections.size)
        assertEquals("A", doc.sections[0].label)

        val measure = doc.parts[0].measures[0]
        assertTrue(measure.startRepeat)
        assertTrue(measure.endRepeat)
        assertEquals(-2, measure.keyFifths)
        val events = measure.voices[1].orEmpty()
        assertEquals(2, events.size)
        assertTrue(events[0] is ScoreEvent.NoteGroup)
        assertTrue(events[1] is ScoreEvent.Rest)
    }

    @Test
    fun `parses score-timewise with propagated divisions and initial clef`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-timewise version="3.1">
              <work><work-title>Timewise Study</work-title></work>
              <part-list>
                <score-part id="P1"><part-name>Basse</part-name></score-part>
              </part-list>
              <measure number="1">
                <part id="P1">
                  <attributes>
                    <divisions>12</divisions>
                    <clef><sign>F</sign><line>4</line></clef>
                  </attributes>
                  <sound tempo="96"/>
                  <note>
                    <pitch><step>F</step><octave>2</octave></pitch>
                    <duration>12</duration>
                    <type>quarter</type>
                  </note>
                </part>
              </measure>
              <measure number="2">
                <part id="P1">
                  <note>
                    <unpitched><display-step>E</display-step><display-octave>4</display-octave></unpitched>
                    <type>quarter</type>
                  </note>
                </part>
              </measure>
            </score-timewise>
        """.trimIndent()

        val doc = MusicXmlParser.parse(xml)
        assertEquals("Timewise Study", doc.title)
        assertEquals(96, doc.defaultTempoBpm)
        assertEquals("F", doc.parts[0].info.clefSign)
        assertEquals(4, doc.parts[0].info.clefLine)
        assertEquals(12, doc.parts[0].measures[1].divisions)
        val unpitched = (doc.parts[0].measures[1].voices[1]!![0] as ScoreEvent.NoteGroup).pitches.first()
        assertEquals('E', unpitched.step)
        assertEquals(4, unpitched.octave)
        assertEquals(12, (doc.parts[0].measures[1].voices[1]!![0] as ScoreEvent.NoteGroup).durationTicks)
    }

    @Test
    fun `decodes UTF-8 BOM, UTF-16 LE BOM and resolves external DTD offline`() {
        val rawXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE score-partwise PUBLIC "-//Recordare//DTD MusicXML 3.1 Partwise//EN" "http://www.musicxml.org/dtds/partwise.dtd">
            <score-partwise version="3.1">
              <work><work-title>DTD BOM Test</work-title></work>
              <part-list><score-part id="P1"><part-name>Flute</part-name></score-part></part-list>
              <part id="P1">
                <measure number="1">
                  <note><pitch><step>G</step><octave>4</octave></pitch><duration>4</duration><type>quarter</type></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + rawXml.toByteArray(Charsets.UTF_8)
        val doc8 = MusicXmlParser.parse(XmlTextDecoder.decode(utf8Bom))
        assertEquals("DTD BOM Test", doc8.title)

        val utf16Xml = rawXml.replace("UTF-8", "UTF-16")
        val utf16LeBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + utf16Xml.toByteArray(Charsets.UTF_16LE)
        val doc16 = MusicXmlParser.parse(XmlTextDecoder.decode(utf16LeBom))
        assertEquals("DTD BOM Test", doc16.title)
    }

    @Test
    fun `regression check parses all 4 reference MusicXML scores cleanly`() {
        val samples = listOf(
            "01_facile_clementi_sonatina.xml",
            "02_ancienne_bach_air.xml",
            "03_complexe_joplin_elite_syncopations.xml",
            "04_test_notation_osmd_all.xml"
        )
        samples.forEach { fileName ->
            val xml = resolveSampleFile(fileName).readText(Charsets.UTF_8)
            val doc = MusicXmlParser.parse(xml)
            assertTrue("$fileName must have a non-empty title", doc.title.isNotBlank())
            assertTrue("$fileName must have at least 1 part", doc.parts.isNotEmpty())
            assertTrue("$fileName must have measures > 0", doc.measureCount > 0)
            if (fileName == "03_complexe_joplin_elite_syncopations.xml") {
                assertEquals("Joplin Piano must detect 2 staves", 2, doc.parts[0].info.staffCount)
            }
        }
    }
}
