package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.ScoreFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RepeatVoltaPlaybackTest {

    @Test
    fun musicXml_parsesMultiMeasureVolta1AndVolta2_andUnfoldsInOrder() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <work><work-title>Volta Study</work-title></work>
              <part-list><score-part id="P1"><part-name>Flute</part-name></score-part></part-list>
              <part id="P1">
                <measure number="1">
                  <barline location="left"><repeat direction="forward"/></barline>
                  <attributes><divisions>4</divisions><key><fifths>0</fifths></key><time><beats>4</beats><beat-type>4</beat-type></time><clef><sign>G</sign><line>2</line></clef></attributes>
                  <note><pitch><step>C</step><octave>5</octave></pitch><duration>16</duration><voice>1</voice><type>whole</type></note>
                </measure>
                <measure number="2">
                  <note><pitch><step>D</step><octave>5</octave></pitch><duration>16</duration><voice>1</voice><type>whole</type></note>
                </measure>
                <measure number="3">
                  <barline location="left"><ending number="1" type="start">1.</ending></barline>
                  <note><pitch><step>E</step><octave>5</octave></pitch><duration>16</duration><voice>1</voice><type>whole</type></note>
                </measure>
                <measure number="4">
                  <note><pitch><step>F</step><octave>5</octave></pitch><duration>16</duration><voice>1</voice><type>whole</type></note>
                  <barline location="right"><ending number="1" type="stop"/><repeat direction="backward"/></barline>
                </measure>
                <measure number="5">
                  <barline location="left"><ending number="2" type="start">2.</ending></barline>
                  <note><pitch><step>G</step><octave>5</octave></pitch><duration>16</duration><voice>1</voice><type>whole</type></note>
                  <barline location="right"><ending number="2" type="discontinue"/></barline>
                </measure>
                <measure number="6">
                  <note><pitch><step>C</step><octave>5</octave></pitch><duration>16</duration><voice>1</voice><type>whole</type></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val doc = MusicXmlParser.parse(xml)
        val measures = doc.parts.single().measures
        assertEquals(6, measures.size)
        assertTrue(measures[0].startRepeat)
        assertEquals("1", measures[2].endingStartNumber)
        assertEquals("1.", measures[2].endingText)
        assertEquals("stop", measures[3].endingStopType)
        assertTrue(measures[3].endRepeat)
        assertEquals("2", measures[4].endingStartNumber)
        assertEquals("discontinue", measures[4].endingStopType)

        // Au 2e passage, M.3 et M.4 (boîte 1.) sont sautées vers M.5 (boîte 2.)
        val order = RepeatVoltaUnfolder.unfoldMeasureIndices(measures)
        assertEquals(listOf(0, 1, 2, 3, 0, 1, 4, 5), order)
    }

    @Test
    fun mscx_parsesVoltaSpannerMultiMeasure_withoutWarning_andSerializesEndings() {
        val mscx = buildVoltaMscx()
        val doc = MuseScoreParser.parseMscx(mscx, ScoreFormat.MSCX)

        assertTrue(
            "No VOLTA_APPROX warning should be emitted",
            doc.warnings.none { it.code == "VOLTA_APPROX" }
        )
        val measures = doc.parts.single().measures
        assertEquals(6, measures.size)
        assertEquals("1", measures[2].endingStartNumber)
        assertEquals("stop", measures[3].endingStopType)
        assertTrue(measures[3].endRepeat)
        assertEquals("2", measures[4].endingStartNumber)
        assertEquals("discontinue", measures[4].endingStopType)

        val order = RepeatVoltaUnfolder.unfoldMeasureIndices(measures)
        assertEquals(listOf(0, 1, 2, 3, 0, 1, 4, 5), order)

        val serialized = MusicXmlSerializer.serialize(doc)
        assertTrue(serialized.contains("""<ending number="1" type="start">1.</ending>"""))
        assertTrue(serialized.contains("""<ending number="1" type="stop"/>"""))
        assertTrue(serialized.contains("""<ending number="2" type="start">2.</ending>"""))
        assertTrue(serialized.contains("""<ending number="2" type="discontinue"/>"""))

        val roundtrip = MusicXmlParser.parse(serialized)
        assertEquals(order, RepeatVoltaUnfolder.unfoldMeasureIndices(roundtrip.parts.single().measures))
    }

    @Test
    fun mscz_roundtripsVoltaSpanner() {
        val mscxBytes = buildVoltaMscx().toByteArray(Charsets.UTF_8)
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("score.mscx"))
            zos.write(mscxBytes)
            zos.closeEntry()
        }
        val extracted = ScoreArchiveExtractor.extractMainXml(baos.toByteArray(), setOf("mscx")).getOrThrow()
        val doc = MuseScoreParser.parseMscx(extracted.second, ScoreFormat.MSCZ)
        assertFalse(doc.warnings.any { it.code == "VOLTA_APPROX" })
        val measures = doc.parts.single().measures
        assertNotNull(measures[2].endingStartNumber)
        assertEquals(listOf(0, 1, 2, 3, 0, 1, 4, 5), RepeatVoltaUnfolder.unfoldMeasureIndices(measures))
    }

    private fun buildVoltaMscx(): String = """
        <?xml version="1.0" encoding="UTF-8"?>
        <museScore version="4.20">
          <Score>
            <metaTag name="workTitle">Volta Brass</metaTag>
            <Part>
              <Staff id="1"/>
              <Instrument>
                <longName>Trumpet</longName>
                <Channel><program value="56"/></Channel>
              </Instrument>
            </Part>
            <Staff id="1">
              <Measure>
                <startRepeat/>
                <voice>
                  <KeySig><concertKey>0</concertKey></KeySig>
                  <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                  <Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord>
                </voice>
              </Measure>
              <Measure>
                <voice>
                  <Chord><durationType>whole</durationType><Note><pitch>62</pitch><tpc>16</tpc></Note></Chord>
                </voice>
              </Measure>
              <Measure>
                <voice>
                  <Spanner type="Volta">
                    <Volta>
                      <endHookType>1</endHookType>
                      <beginText>1.</beginText>
                      <endings>1</endings>
                    </Volta>
                    <next><location><measures>2</measures></location></next>
                  </Spanner>
                  <Chord><durationType>whole</durationType><Note><pitch>64</pitch><tpc>18</tpc></Note></Chord>
                </voice>
              </Measure>
              <Measure>
                <endRepeat>2</endRepeat>
                <voice>
                  <Chord><durationType>whole</durationType><Note><pitch>65</pitch><tpc>13</tpc></Note></Chord>
                </voice>
              </Measure>
              <Measure>
                <voice>
                  <Spanner type="Volta">
                    <prev><location><measures>-2</measures></location></prev>
                  </Spanner>
                  <Spanner type="Volta">
                    <Volta>
                      <endHookType>0</endHookType>
                      <beginText>2.</beginText>
                      <endings>2</endings>
                    </Volta>
                    <next><location><measures>1</measures></location></next>
                  </Spanner>
                  <Chord><durationType>whole</durationType><Note><pitch>67</pitch><tpc>15</tpc></Note></Chord>
                </voice>
              </Measure>
              <Measure>
                <voice>
                  <Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord>
                </voice>
              </Measure>
            </Staff>
          </Score>
        </museScore>
    """.trimIndent()
}
