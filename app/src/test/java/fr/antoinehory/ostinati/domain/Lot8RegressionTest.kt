package fr.antoinehory.ostinati.domain

import android.view.KeyEvent
import fr.antoinehory.ostinati.domain.music.MusicXmlTransposeNormalizer
import fr.antoinehory.ostinati.domain.parser.DrumKitMapping
import fr.antoinehory.ostinati.domain.parser.MuseScoreParser
import fr.antoinehory.ostinati.domain.parser.MusicXmlParser
import fr.antoinehory.ostinati.domain.parser.MusicXmlSerializer
import fr.antoinehory.ostinati.domain.playback.MetronomeSoundCatalog
import fr.antoinehory.ostinati.domain.playback.TapTempoCalculator
import fr.antoinehory.ostinati.ui.reader.PedalAction
import fr.antoinehory.ostinati.ui.reader.PedalKeyHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests unitaires JVM dédiés au Lot 8 (v1.2.0). */
class Lot8RegressionTest {

    @Test
    fun drumKitMapping_linesAndNoteheads_matchVerovioSpec() {
        assertEquals('F' to 5, DrumKitMapping.lineToDisplayPosition(0, staffLines = 5))
        assertEquals('B' to 4, DrumKitMapping.lineToDisplayPosition(4, staffLines = 5))
        assertEquals('B' to 4, DrumKitMapping.lineToDisplayPosition(0, staffLines = 1))
        assertEquals("x", DrumKitMapping.mapNotehead("cross"))
        assertEquals("circle-x", DrumKitMapping.mapNotehead("xcircle"))
        assertEquals("triangle", DrumKitMapping.mapNotehead("triangle"))
        assertEquals("diamond", DrumKitMapping.mapNotehead("diamond"))
        assertNull(DrumKitMapping.mapNotehead("normal"))
    }

    @Test
    fun museScorePercussion_serializesUnpitchedMidi1BasedAndStaffLines() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.0">
              <Score>
                <Part>
                  <Staff id="1">
                    <StaffType group="percussion"><lines>1</lines></StaffType>
                    <defaultClef>PERC</defaultClef>
                  </Staff>
                  <trackName>Caisse Claire</trackName>
                  <Instrument>
                    <longName>Caisse Claire</longName>
                    <useDrumset>1</useDrumset>
                    <Drum pitch="36">
                      <head>normal</head>
                      <line>0</line>
                      <stemDirection>down</stemDirection>
                      <name>Bass Drum</name>
                    </Drum>
                    <Drum pitch="42">
                      <head>cross</head>
                      <line>0</line>
                      <stemDirection>up</stemDirection>
                      <name>Closed Hi-Hat</name>
                    </Drum>
                  </Instrument>
                </Part>
                <Staff id="1">
                  <Measure>
                    <voice>
                      <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                      <Chord><durationType>quarter</durationType><Note><pitch>36</pitch></Note></Chord>
                      <Chord><durationType>quarter</durationType><Note><pitch>42</pitch></Note></Chord>
                      <Rest><durationType>half</durationType></Rest>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        val part = doc.parts.single()
        assertTrue(part.info.isPercussion)
        assertEquals(10, part.info.midiChannel)
        assertEquals(1, part.info.staffLines)

        val xml = MusicXmlSerializer.serialize(doc)
        assertTrue("Expected <midi-unpitched>37</midi-unpitched>", xml.contains("<midi-unpitched>37</midi-unpitched>"))
        assertTrue("Expected <midi-unpitched>43</midi-unpitched>", xml.contains("<midi-unpitched>43</midi-unpitched>"))
        assertTrue("Expected <staff-lines>1</staff-lines>", xml.contains("<staff-lines>1</staff-lines>"))
        assertTrue("Expected <unpitched>", xml.contains("<unpitched>"))
        assertTrue("Expected <notehead>x</notehead>", xml.contains("<notehead>x</notehead>"))
        assertFalse("Percussion must omit <key>", xml.contains("<key>"))
    }

    @Test
    fun harmony23Tracks_musicXmlParser_neverMarks10thMelodicPartAsDrum() {
        val partList = (1..23).joinToString("\n") { i ->
            """<score-part id="P$i"><part-name>Instrument $i</part-name></score-part>"""
        }
        val partsXml = (1..23).joinToString("\n") { i ->
            """
            <part id="P$i">
              <measure number="1">
                <attributes>
                  <divisions>1</divisions>
                  <key><fifths>0</fifths></key>
                  <time><beats>4</beats><beat-type>4</beat-type></time>
                  <clef><sign>G</sign><line>2</line></clef>
                </attributes>
                <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration><type>whole</type></note>
              </measure>
            </part>
            """.trimIndent()
        }
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
<score-partwise version="3.1">
  <part-list>$partList</part-list>
  $partsXml
</score-partwise>"""

        val doc = MusicXmlParser.parse(xml)
        assertEquals(23, doc.parts.size)
        doc.parts.forEachIndexed { idx, part ->
            assertFalse("Part ${idx + 1} should NOT be percussion", part.info.isPercussion)
            assertTrue("Part ${idx + 1} should NOT use channel 10", part.info.midiChannel != 10)
        }
    }

    @Test
    fun museScoreAnacrusisLocationAndOctaviatedClef_areParsedAccurately() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.0">
              <Score>
                <Part>
                  <Staff id="1"><defaultClef>G8vb</defaultClef></Staff>
                  <trackName>Tenor Sax</trackName>
                  <Instrument><longName>Tenor Sax</longName></Instrument>
                </Part>
                <Staff id="1">
                  <Measure len="1/4">
                    <voice>
                      <Rest><durationType>measure</durationType><duration>1/4</duration></Rest>
                    </voice>
                    <voice>
                      <location><fractions>1/8</fractions></location>
                      <Chord><durationType>eighth</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        val part = doc.parts.single()
        assertEquals("G", part.info.clefSign)
        assertEquals(-1, part.info.clefOctaveChange)

        val measure = part.measures.single()
        assertEquals(MuseScoreParser.DIVISIONS, measure.actualDurationTicks)
        val v1 = measure.voices[1]
        assertNotNull(v1)
        assertEquals(MuseScoreParser.DIVISIONS, v1!!.single().durationTicks)

        val xml = MusicXmlSerializer.serialize(doc)
        assertTrue("Expected <clef-octave-change>-1</clef-octave-change>", xml.contains("<clef-octave-change>-1</clef-octave-change>"))
        assertTrue("Expected <forward><duration>240</duration></forward>", xml.contains("<forward><duration>240</duration></forward>"))
    }

    @Test
    fun transposeNormalizer_rewritesMidScoreTransposeForVerovio() {
        val xml = """
            <score-partwise version="3.1">
              <part id="P1">
                <measure number="1">
                  <attributes><transpose><diatonic>-1</diatonic><chromatic>-2</chromatic></transpose></attributes>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
                <measure number="2">
                  <attributes><transpose><diatonic>-2</diatonic><chromatic>-3</chromatic></transpose></attributes>
                  <note><pitch><step>D</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val normalized = MusicXmlTransposeNormalizer.normalize(xml)
        // Measure 2 delta = (-3) - (-2) = -1 semitone : D4 (62) -> C#4 (61)
        assertTrue("Expected transposed C#4 in measure 2, got: $normalized", normalized.contains("<pitch><step>C</step><alter>1</alter><octave>4</octave></pitch>"))
    }

    @Test
    fun metronomeCatalogAndTapTempo_behaveAsExpected() {
        assertEquals(-1, MetronomeSoundCatalog.curated.first().key)
        assertFalse(MetronomeSoundCatalog.curated.first().isSoundFontDrum)
        assertEquals(47, MetronomeSoundCatalog.allGmDrums.size) // 35..81 inclusive
        assertTrue(MetronomeSoundCatalog.allGmDrums.all { it.isSoundFontDrum })

        val tap = TapTempoCalculator()
        assertNull(tap.tap(0L))
        assertEquals(120, tap.tap(500L))
        assertEquals(120, tap.tap(1000L))
        assertEquals(120, tap.tap(1500L))
        // After > 2s gap, resets
        assertNull(tap.tap(4000L))
        assertEquals(100, tap.tap(4600L))
    }

    @Test
    fun pedalKeyHandler_mapsBluetoothMediaKeys() {
        val handler = PedalKeyHandler()
        assertEquals(PedalAction.NEXT_PAGE_OR_SCORE, handler.mapKeyCode(KeyEvent.KEYCODE_MEDIA_NEXT))
        assertEquals(PedalAction.PREVIOUS_PAGE_OR_SCORE, handler.mapKeyCode(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        assertEquals(PedalAction.TOGGLE_PLAY_PAUSE, handler.mapKeyCode(KeyEvent.KEYCODE_MEDIA_PLAY))
        assertEquals(PedalAction.TOGGLE_PLAY_PAUSE, handler.mapKeyCode(KeyEvent.KEYCODE_MEDIA_PAUSE))
        assertEquals(PedalAction.TOGGLE_PLAY_PAUSE, handler.mapKeyCode(KeyEvent.KEYCODE_HEADSETHOOK))
    }

    @Test
    fun museScoreTransposingInstruments_doNotEmitDoubleTransposeTag() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.0">
              <Score>
                <Part>
                  <Staff id="1"><defaultClef>G</defaultClef></Staff>
                  <trackName>Clarinet in Bb</trackName>
                  <Instrument><longName>Clarinet in Bb</longName><transposeDiatonic>-1</transposeDiatonic><transposeChromatic>-2</transposeChromatic></Instrument>
                </Part>
                <Part>
                  <Staff id="2"><defaultClef>G</defaultClef></Staff>
                  <trackName>Alto Sax in Eb</trackName>
                  <Instrument><longName>Alto Sax in Eb</longName><transposeDiatonic>-5</transposeDiatonic><transposeChromatic>-9</transposeChromatic></Instrument>
                </Part>
                <Part>
                  <Staff id="3"><defaultClef>G</defaultClef></Staff>
                  <trackName>Horn in F</trackName>
                  <Instrument><longName>Horn in F</longName><transposeDiatonic>-4</transposeDiatonic><transposeChromatic>-7</transposeChromatic></Instrument>
                </Part>
                <Part>
                  <Staff id="4"><defaultClef>G</defaultClef></Staff>
                  <trackName>Flute</trackName>
                  <Instrument><longName>Flute</longName></Instrument>
                </Part>
                <Staff id="1"><Measure><voice><TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig><Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord></voice></Measure></Staff>
                <Staff id="2"><Measure><voice><Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord></voice></Measure></Staff>
                <Staff id="3"><Measure><voice><Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord></voice></Measure></Staff>
                <Staff id="4"><Measure><voice><Chord><durationType>whole</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord></voice></Measure></Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        doc.parts.forEach { part ->
            assertEquals("Concert pitches must not carry transposeChromatic", 0, part.info.transposeChromatic)
            assertEquals("Concert pitches must not carry transposeDiatonic", 0, part.info.transposeDiatonic)
        }
        val xml = MusicXmlSerializer.serialize(doc)
        assertFalse("Serializer must never emit <transpose> on MuseScore concert pitches", xml.contains("<transpose>"))
    }

    @Test
    fun museScorePairedNegativeAndPositiveLocation_emitsZeroForwardAndExactDuration() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.0">
              <Score>
                <Part>
                  <Staff id="1"><defaultClef>G</defaultClef></Staff>
                  <trackName>Trumpet</trackName>
                  <Instrument><longName>Trumpet</longName></Instrument>
                </Part>
                <Staff id="1">
                  <Measure>
                    <voice>
                      <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                      <Chord><durationType>quarter</durationType><Note><pitch>60</pitch><tpc>14</tpc></Note></Chord>
                      <Chord><durationType>quarter</durationType><Note><pitch>62</pitch><tpc>16</tpc></Note></Chord>
                      <location><fractions>-1/4</fractions></location>
                      <Dynamic><subtype>mf</subtype></Dynamic>
                      <location><fractions>1/4</fractions></location>
                      <Chord><durationType>half</durationType><Note><pitch>64</pitch><tpc>18</tpc></Note></Chord>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        val v1 = doc.parts.single().measures.single().voices[1]!!
        val totalTicks = v1.sumOf { it.durationTicks }
        assertEquals(MuseScoreParser.DIVISIONS * 4, totalTicks)
        val xml = MusicXmlSerializer.serialize(doc)
        assertFalse("Paired -1/4 + Dynamic + 1/4 must emit ZERO <forward>", xml.contains("<forward>"))
    }

    @Test
    fun museScore4FullMeasureRestIn3_4_omitsWholeType() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.0">
              <Score>
                <Part>
                  <Staff id="1"><defaultClef>G</defaultClef></Staff>
                  <trackName>Oboe</trackName>
                  <Instrument><longName>Oboe</longName></Instrument>
                </Part>
                <Staff id="1">
                  <Measure>
                    <voice>
                      <TimeSig><sigN>3</sigN><sigD>4</sigD></TimeSig>
                      <Rest><durationType>measure</durationType><duration>3/4</duration></Rest>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        val rest = doc.parts.single().measures.single().voices[1]!!.single() as fr.antoinehory.ostinati.domain.model.ScoreEvent.Rest
        assertTrue(rest.isFullMeasure)
        assertEquals(MuseScoreParser.DIVISIONS * 3, rest.durationTicks)
        val xml = MusicXmlSerializer.serialize(doc)
        assertTrue(xml.contains("""<rest measure="yes"/>"""))
        assertFalse("Full-measure rest must omit <type>whole</type>", xml.contains("<type>whole</type>"))
    }

    @Test
    fun museScore4AnacrusisMeasureRestIn4_4_decomposesAsQuarterAndImplicitMeasure() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="4.0">
              <Score>
                <Part>
                  <Staff id="1"><defaultClef>G</defaultClef></Staff>
                  <trackName>Flute</trackName>
                  <Instrument><longName>Flute</longName></Instrument>
                </Part>
                <Staff id="1">
                  <Measure len="1/4">
                    <voice>
                      <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                      <Rest><durationType>measure</durationType><duration>1/4</duration></Rest>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        val rest = doc.parts.single().measures.single().voices[1]!!.single() as fr.antoinehory.ostinati.domain.model.ScoreEvent.Rest
        assertFalse(rest.isFullMeasure)
        assertEquals("quarter", rest.noteType)
        assertEquals(480, rest.durationTicks)
        val xml = MusicXmlSerializer.serialize(doc)
        assertTrue(xml.contains("""<measure number="1" implicit="yes">"""))
    }

    @Test
    fun transposeNormalizer_handlesOctaveChangeAndMeasure1SoundTranspose() {
        // 1. Tenor Sax (-2, -1 oct = -14) switching to Soprano Sax (-2, 0 oct = -2) => delta = +12 semitones
        val xmlOct = """
            <score-partwise version="3.1">
              <part id="P1">
                <measure number="1">
                  <attributes><transpose><diatonic>-1</diatonic><chromatic>-2</chromatic><octave-change>-1</octave-change></transpose></attributes>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
                <measure number="2">
                  <attributes><transpose><diatonic>-1</diatonic><chromatic>-2</chromatic></transpose></attributes>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()
        val normOct = MusicXmlTransposeNormalizer.normalize(xmlOct)
        assertTrue(
            "Expected C5 (+12 semitones) in measure 2, got: $normOct",
            normOct.contains("<pitch><step>C</step><octave>5</octave></pitch>")
        )

        // 2. Measure 1 with <sound transpose="-9"/> and NO <attributes><transpose>
        val xmlSoundM1 = """
            <score-partwise version="3.1">
              <part id="P1">
                <measure number="1">
                  <attributes><divisions>1</divisions></attributes>
                  <direction><sound transpose="-9"/></direction>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
                <measure number="2">
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()
        val normSound = MusicXmlTransposeNormalizer.normalize(xmlSoundM1)
        assertTrue(
            "Expected <transpose><chromatic>-9</chromatic></transpose> injected in measure 1, got: $normSound",
            normSound.contains("<transpose><chromatic>-9</chromatic></transpose>")
        )
        assertFalse("Measure 1 sound transpose attribute must be removed", normSound.contains("""transpose="-9""""))
        assertTrue(
            "Measure 2 pitches must remain unshifted C4 when transpose stays -9, got: $normSound",
            normSound.contains("<pitch><step>C</step><octave>4</octave></pitch>")
        )
    }

    @Test
    fun playbackStatusEnded_andFullscreenToggle_workAsExpected() {
        assertTrue(fr.antoinehory.ostinati.domain.playback.PlaybackStatus.entries.contains(
            fr.antoinehory.ostinati.domain.playback.PlaybackStatus.ENDED
        ))
        val initial = fr.antoinehory.ostinati.ui.reader.ScoreReaderUiState()
        assertFalse(initial.isFullscreen)
        assertTrue(initial.copy(isFullscreen = true).isFullscreen)
    }
}
