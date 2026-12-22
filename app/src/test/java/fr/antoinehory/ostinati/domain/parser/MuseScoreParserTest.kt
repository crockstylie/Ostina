package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.ScoreEvent
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuseScoreParserTest {

    @Test
    fun `parses MuseScore 4 concertKey, TPC enharmonic, tempo, rehearsal mark and DIVISIONS 480`() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.20">
              <Score>
                <metaTag name="workTitle">Fanfare MS4</metaTag>
                <metaTag name="composer">Compositeur Libre</metaTag>
                <Part>
                  <Staff id="1"><defaultClef>G</defaultClef></Staff>
                  <trackName>Cor</trackName>
                  <Instrument>
                    <longName>Cor en Fa</longName>
                    <shortName>Cor</shortName>
                    <Channel><program value="60"/></Channel>
                  </Instrument>
                </Part>
                <Staff id="1">
                  <Measure>
                    <startRepeat/>
                    <voice>
                      <KeySig><concertKey>-1</concertKey></KeySig>
                      <TimeSig><sigN>3</sigN><sigD>4</sigD></TimeSig>
                      <Tempo><tempo>2.0</tempo></Tempo>
                      <RehearsalMark><text>Refrain</text></RehearsalMark>
                      <Chord>
                        <durationType>quarter</durationType>
                        <Note><pitch>61</pitch><tpc>21</tpc></Note>
                      </Chord>
                      <Chord>
                        <durationType>32nd</durationType>
                        <Note><pitch>61</pitch><tpc>9</tpc></Note>
                      </Chord>
                      <Chord>
                        <durationType>64th</durationType>
                        <Note><pitch>62</pitch><tpc>16</tpc></Note>
                      </Chord>
                      <Chord>
                        <durationType>quarter</durationType>
                        <dots>1</dots>
                        <Note><pitch>64</pitch><tpc>18</tpc></Note>
                      </Chord>
                    </voice>
                    <endRepeat/>
                  </Measure>
                  <Measure>
                    <voice>
                      <Rest><durationType>measure</durationType></Rest>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        assertEquals("Fanfare MS4", doc.title)
        assertEquals("Compositeur Libre", doc.composer)
        assertEquals(120, doc.defaultTempoBpm)
        assertEquals(2, doc.measureCount)
        assertEquals(60, doc.parts[0].info.midiProgram)
        assertEquals("Refrain", doc.sections.first().label)

        val m1 = doc.parts[0].measures[0]
        assertEquals(480, m1.divisions)
        assertEquals(-1, m1.keyFifths)
        assertEquals(3, m1.timeBeats)
        assertEquals(4, m1.timeBeatType)
        assertTrue(m1.startRepeat)
        assertTrue(m1.endRepeat)

        val events = m1.voices[1]!!
        val n1 = (events[0] as ScoreEvent.NoteGroup)
        val n2 = (events[1] as ScoreEvent.NoteGroup)
        val n3 = (events[2] as ScoreEvent.NoteGroup)
        val n4 = (events[3] as ScoreEvent.NoteGroup)
        assertEquals(480, n1.durationTicks)
        assertEquals(60, n2.durationTicks)
        assertEquals(30, n3.durationTicks)
        assertEquals(720, n4.durationTicks)

        assertEquals('C', n1.pitches.first().step)
        assertEquals(1, n1.pitches.first().alter)
        assertEquals('D', n2.pitches.first().step)
        assertEquals(-1, n2.pitches.first().alter)

        val rest = doc.parts[0].measures[1].voices[1]!!.first() as ScoreEvent.Rest
        assertTrue(rest.isFullMeasure)
        assertEquals(1440, rest.durationTicks) // 3/4 avec divisions=480 => 1440 ticks
    }

    @Test
    fun `parses MuseScore 3 accidental tag fallback`() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="3.02">
              <Score>
                <metaTag name="workTitle">Polyphonie MS3</metaTag>
                <Part>
                  <Staff id="1"/>
                  <trackName>Hautbois</trackName>
                </Part>
                <Staff id="1">
                  <Measure>
                    <voice>
                      <KeySig><accidental>2</accidental></KeySig>
                      <Chord>
                        <durationType>half</durationType>
                        <Note><pitch>62</pitch><tpc>16</tpc></Note>
                      </Chord>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        assertEquals("Polyphonie MS3", doc.title)
        assertEquals(2, doc.parts[0].measures[0].keyFifths)
    }

    @Test
    fun `skips MIDI channel 10 for melodic instruments in large ensembles`() {
        val partsXml = (1..11).joinToString("\n") { i ->
            """<Part><Staff id="$i"/><trackName>Voice $i</trackName></Part>"""
        }
        val stavesXml = (1..11).joinToString("\n") { i ->
            """<Staff id="$i"><Measure><voice><Rest><durationType>measure</durationType></Rest></voice></Measure></Staff>"""
        }
        val mscx = """<museScore version="4.20"><Score>$partsXml$stavesXml</Score></museScore>"""
        val doc = MuseScoreParser.parseMscx(mscx)
        assertEquals(11, doc.parts.size)
        val channels = doc.parts.map { it.info.midiChannel }
        assertFalse("Melodic instruments must skip channel 10", 10 in channels)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 12), channels)
    }

    @Test
    fun `round-trips real MS4 mscz piano polyphony with multi-staff, VBox, tuplets, ties and backup`() {
        val msczFile = resolveSampleFile("05_musescore4_piano_polyphony.mscz")
        val (_, mscx) = ScoreArchiveExtractor.extractMainXml(msczFile.readBytes(), setOf("mscx")).getOrThrow()
        val doc = MuseScoreParser.parseMscx(mscx, ScoreFormat.MSCZ)

        assertEquals("Nocturne MS4 Test", doc.title)
        // Binary fixture sample_scores/05_musescore4_piano_polyphony.mscz embeds the original composer tag.
        assertEquals("Ostina Reference", doc.composer)
        assertEquals(90, doc.defaultTempoBpm)
        assertEquals(2, doc.parts.size)
        assertEquals("G", doc.parts[0].info.clefSign)
        assertEquals("F", doc.parts[1].info.clefSign)
        assertEquals("A", doc.sections.first().label)

        val m1v1 = doc.parts[0].measures[0].voices[1]!!
        val m1v2 = doc.parts[0].measures[0].voices[2]!!
        val firstNote = m1v1[0] as ScoreEvent.NoteGroup
        val secondNote = m1v1[1] as ScoreEvent.NoteGroup
        assertTrue(firstNote.tieStart)
        assertTrue(secondNote.tieStop)
        // Triplet of 3 eighth notes in time of 2 = 160 ticks each
        assertEquals(160, (m1v1[2] as ScoreEvent.NoteGroup).durationTicks)
        assertEquals(2, m1v2.size)

        val serialized = MusicXmlSerializer.serialize(doc)
        assertTrue("Serialized multi-voice MusicXML must contain <backup>", serialized.contains("<backup><duration>"))
        val reparsed = MusicXmlParser.parse(serialized)
        assertEquals(2, reparsed.parts.size)
        assertEquals(2, reparsed.parts[0].measures[0].voices.size)
    }
}
