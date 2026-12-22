package fr.antoinehory.ostinati.domain.music

import fr.antoinehory.ostinati.domain.model.PitchValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicXmlTransposerTest {

    @Test
    fun tubaCToEuphoniumBbTreble_transposesClefKeyPitchAndPreservesConcertAudio() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <part-list>
                <score-part id="P1"><part-name>Tuba</part-name></score-part>
              </part-list>
              <part id="P1">
                <measure number="1">
                  <attributes>
                    <divisions>4</divisions>
                    <key><fifths>-2</fifths></key>
                    <time><beats>4</beats><beat-type>4</beat-type></time>
                    <clef><sign>F</sign><line>4</line></clef>
                  </attributes>
                  <note>
                    <pitch><step>B</step><alter>-1</alter><octave>2</octave></pitch>
                    <duration>8</duration><voice>1</voice><type>half</type>
                  </note>
                  <note>
                    <pitch><step>F</step><octave>1</octave></pitch>
                    <duration>8</duration><voice>1</voice><type>half</type>
                  </note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val result = MusicXmlTransposer.transpose(
            xml = xml,
            mode = TransposeMode.Instrument(
                targetPartId = "P1",
                sourceInstrument = InstrumentCatalog.TUBA_C,
                targetInstrument = InstrumentCatalog.EUPHONIUM_BB_TREBLE,
                octaveShift = 0
            )
        )

        assertEquals(14, result.deltaSemitones)
        assertEquals(8, result.deltaDiatonic)
        assertEquals(-2, result.sourceKeyFifths)
        assertEquals(0, result.targetKeyFifths) // Sib (-2) -> Do (0)
        assertEquals("F", result.sourceClef?.sign)
        assertEquals("G", result.targetClef?.sign)

        // Clé passée en Sol ligne 2
        assertTrue(result.xml.contains("<sign>G</sign>"))
        assertTrue(result.xml.contains("<line>2</line>"))
        // Armure passée en Do majeur (0)
        assertTrue(result.xml.contains("<fifths>0</fifths>"))
        // Notes écrites : Bb2 (+14 st) -> C4, F1 (+14 st) -> G2
        assertTrue(result.xml.contains("<step>C</step><octave>4</octave>"))
        assertTrue(result.xml.contains("<step>G</step><octave>2</octave>"))
        // Audio concert conservé grâce à <transpose> (-8 diatonic, -14 chromatic)
        assertTrue(result.xml.contains("<diatonic>-8</diatonic>"))
        assertTrue(result.xml.contains("<chromatic>-14</chromatic>"))

        // Tessiture : F1 est sous la zone de confort de l'Euphonium -> recommande +8va
        val report = result.tessituraReport
        assertNotNull(report)
        assertTrue(report!!.notesBelowComfort > 0)
        assertEquals(1, report.recommendedOctaveShift)
    }

    @Test
    fun losslessTransform_preservesSlursDynamicsArticulationsAndLyrics() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <part-list><score-part id="P1"><part-name>Flute</part-name></score-part></part-list>
              <part id="P1">
                <measure number="1">
                  <attributes><divisions>4</divisions><key><fifths>0</fifths></key><time><beats>4</beats><beat-type>4</beat-type></time><clef><sign>G</sign><line>2</line></clef></attributes>
                  <direction placement="below"><direction-type><dynamics><mf/></dynamics></direction-type></direction>
                  <note>
                    <pitch><step>C</step><octave>5</octave></pitch>
                    <duration>8</duration><voice>1</voice><type>half</type>
                    <notations><slur type="start" number="1"/><articulations><staccato/></articulations></notations>
                    <lyric number="1"><syllabic>single</syllabic><text>La</text></lyric>
                  </note>
                  <note>
                    <pitch><step>E</step><octave>5</octave></pitch>
                    <duration>8</duration><voice>1</voice><type>half</type>
                    <notations><slur type="stop" number="1"/></notations>
                    <lyric number="1"><syllabic>single</syllabic><text>sol</text></lyric>
                  </note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val result = MusicXmlTransposer.transpose(xml, TransposeMode.Global(semitones = 2))
        assertTrue(result.xml.contains("<mf/>"))
        assertTrue(result.xml.contains("""<slur number="1" type="start"/>""") || result.xml.contains("""<slur type="start" number="1"/>"""))
        assertTrue(result.xml.contains("<staccato/>"))
        assertTrue(result.xml.contains("<text>La</text>"))
        assertTrue(result.xml.contains("<text>sol</text>"))
        // C5 -> D5, E5 -> F#5
        assertTrue(result.xml.contains("<step>D</step><octave>5</octave>"))
        assertTrue(result.xml.contains("<step>F</step><alter>1</alter><octave>5</octave>"))
    }

    @Test
    fun globalMode_excludesPercussionParts_andTransposesHarmonyChords() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <part-list>
                <score-part id="P1"><part-name>Guitar</part-name></score-part>
                <score-part id="P2">
                  <part-name>Drums</part-name>
                  <midi-instrument id="P2-I1"><midi-channel>10</midi-channel><midi-program>1</midi-program></midi-instrument>
                </score-part>
              </part-list>
              <part id="P1">
                <measure number="1">
                  <attributes><divisions>4</divisions><key><fifths>0</fifths></key><time><beats>4</beats><beat-type>4</beat-type></time><clef><sign>G</sign><line>2</line></clef></attributes>
                  <harmony>
                    <root><root-step>C</root-step></root>
                    <kind>major</kind>
                    <bass><bass-step>E</bass-step></bass>
                  </harmony>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>16</duration><voice>1</voice><type>whole</type></note>
                </measure>
              </part>
              <part id="P2">
                <measure number="1">
                  <note><unpitched><display-step>C</display-step><display-octave>5</display-octave></unpitched><duration>16</duration><voice>1</voice><type>whole</type></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val result = MusicXmlTransposer.transpose(xml, TransposeMode.Global(semitones = 2))
        assertEquals(1, result.transposedPartsCount)
        assertEquals(1, result.skippedPercussionPartsCount)
        // Accords C/E -> D/F#
        assertTrue(result.xml.contains("<root-step>D</root-step>"))
        assertTrue(result.xml.contains("<bass-step>F</bass-step><bass-alter>1</bass-alter>"))
        // Batterie inchangée
        assertTrue(result.xml.contains("<display-step>C</display-step><display-octave>5</display-octave>"))
    }

    @Test
    fun bMajorPlusTwoSemitones_normalizesEnharmonicallyToDbMajor() {
        val (fifths, diatonicShift) = PitchMath.normalizeKeyFifths(
            rawFifths = 5 + 2, // Si maj (+5) + 2 quintes (+7 C#)
            preference = EnharmonicPreference.AUTO
        )
        assertEquals(-5, fifths) // Réb majeur (-5)
        assertEquals(1, diatonicShift)
        assertEquals("Db", PitchMath.keySignatureName(fifths))

        // Préférence SHARP vs FLAT sur ±6
        assertEquals(6, PitchMath.normalizeKeyFifths(6, EnharmonicPreference.SHARP).first)
        assertEquals(-6, PitchMath.normalizeKeyFifths(6, EnharmonicPreference.FLAT).first)
        assertEquals("F#", PitchMath.keySignatureName(6))
        assertEquals("Gb", PitchMath.keySignatureName(-6))
    }

    @Test
    fun accidentalTracker_tracksPerMeasureAndPerOctave_andEmitsNaturalWhenNeeded() {
        val tracker = PitchMath.MeasureAccidentalTracker(keyFifths = 0)
        // Do#4 -> émet sharp
        assertEquals("sharp", tracker.resolveAccidental(PitchValue('C', 1, 4)))
        // Deuxième Do#4 dans la même mesure -> pas d'altération répétée
        assertEquals(null, tracker.resolveAccidental(PitchValue('C', 1, 4)))
        // Do#5 (autre octave !) -> doit émettre sharp
        assertEquals("sharp", tracker.resolveAccidental(PitchValue('C', 1, 5)))
        // Do bécarre 4 -> doit émettre natural
        assertEquals("natural", tracker.resolveAccidental(PitchValue('C', 0, 4)))
        // Nouvelle mesure -> Do4 est à nouveau naturel par l'armure
        tracker.reset(0)
        assertEquals(null, tracker.resolveAccidental(PitchValue('C', 0, 4)))
        assertFalse(PitchMath.alterToMusicXmlAccidental(-1).isBlank())
    }
}
