package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.GraceType
import fr.antoinehory.ostinati.domain.model.ScoreEvent
import fr.antoinehory.ostinati.domain.music.InstrumentCatalog
import fr.antoinehory.ostinati.domain.music.MusicXmlPartFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests unitaires JVM de non-régression pour le **Lot 7 (`v1.1.0`, ADR-018 & ADR-019)** :
 * - Liaisons de prolongation (`tie`/`tied`) par note individuelle (accords + syntaxe MS2/MS3/MS4)
 * - Liaisons d'expression (`slur` multi-mesures & imbriquées)
 * - Petites notes (`grace` à `0` tick, sans `<duration>`, hors `<backup>`, invariant rythmique)
 * - N-olets (`time-modification` + `notations/tuplet`) & `128th` sans repli en `"quarter"`
 * - Ornements, articulations, fermata, trémolo & glissandos
 * - Nuances, soufflets (`HairPin`), sauts (`Jump`), repères (`Marker`)
 * - Migration sans doublon des marqueurs système dans `MusicXmlPartFilter`
 * - Profil Cornemuse (`bagpipe`) dans `InstrumentCatalog`
 */
class Lot7EngravingFidelityTest {

    @Test
    fun `musicXml chord preserves per-note tieStart and tieStop and serializes tie plus tied`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <part-list>
                <score-part id="P1"><part-name>Piano</part-name></score-part>
              </part-list>
              <part id="P1">
                <measure number="1">
                  <attributes>
                    <divisions>480</divisions>
                    <key><fifths>0</fifths></key>
                    <time><beats>4</beats><beat-type>4</beat-type></time>
                    <clef><sign>G</sign><line>2</line></clef>
                  </attributes>
                  <note>
                    <pitch><step>C</step><octave>4</octave></pitch>
                    <duration>1920</duration>
                    <tie type="start"/>
                    <voice>1</voice>
                    <type>whole</type>
                  </note>
                  <note>
                    <chord/>
                    <pitch><step>E</step><octave>4</octave></pitch>
                    <duration>1920</duration>
                    <voice>1</voice>
                    <type>whole</type>
                  </note>
                  <note>
                    <chord/>
                    <pitch><step>G</step><octave>4</octave></pitch>
                    <duration>1920</duration>
                    <tie type="stop"/>
                    <tie type="start"/>
                    <voice>1</voice>
                    <type>whole</type>
                    <notations>
                      <slur type="start" number="1"/>
                    </notations>
                  </note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val doc = MusicXmlParser.parse(xml)
        val group = doc.parts[0].measures[0].voices[1]!![0] as ScoreEvent.NoteGroup
        assertEquals(3, group.notes.size)
        assertTrue(group.notes[0].tieStart)
        assertFalse(group.notes[0].tieStop)
        assertFalse(group.notes[1].tieStart)
        assertFalse(group.notes[1].tieStop)
        assertTrue(group.notes[2].tieStop)
        assertTrue(group.notes[2].tieStart)
        assertEquals(1, group.slurs.size)
        assertEquals("start", group.slurs[0].type)

        val serialized = MusicXmlSerializer.serialize(doc)
        assertTrue(serialized.contains("""<tie type="start"/>"""))
        assertTrue(serialized.contains("""<tied type="start"/>"""))
        assertTrue(serialized.contains("""<tie type="stop"/>"""))
        assertTrue(serialized.contains("""<tied type="stop"/>"""))
        assertTrue(serialized.contains("""<slur type="start" number="1"/>"""))
    }

    @Test
    fun `museScore parses MS2 tie id-endSpanner, slurs, grace notes at 0 tick, tuplets 128th and ornaments`() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="3.02">
              <Score>
                <metaTag name="workTitle">Lot7 Test</metaTag>
                <Part>
                  <Staff id="1"><defaultClef>G</defaultClef></Staff>
                  <trackName>Cornemuse</trackName>
                  <Instrument><longName>Cornemuse</longName></Instrument>
                </Part>
                <Staff id="1">
                  <Measure>
                    <voice>
                      <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                      <Dynamic><subtype>mf</subtype></Dynamic>
                      <Spanner type="HairPin">
                        <HairPin><subtype>0</subtype></HairPin>
                        <next><location><measures>1</measures></location></next>
                      </Spanner>
                      <Chord>
                        <durationType>16th</durationType>
                        <acciaccatura/>
                        <Note><pitch>74</pitch><tpc>16</tpc></Note>
                      </Chord>
                      <Chord>
                        <durationType>quarter</durationType>
                        <Spanner type="Slur"><Slur/><next><location><fractions>1/4</fractions></location></next></Spanner>
                        <Articulation><subtype>articStaccatoAbove</subtype></Articulation>
                        <Ornament><subtype>ornamentTrill</subtype></Ornament>
                        <Note>
                          <Tie id="2"/>
                          <pitch>72</pitch>
                          <tpc>14</tpc>
                        </Note>
                      </Chord>
                      <Chord>
                        <durationType>quarter</durationType>
                        <Spanner type="Slur"><prev><location><fractions>-1/4</fractions></location></prev></Spanner>
                        <Note>
                          <endSpanner id="2"/>
                          <pitch>72</pitch>
                          <tpc>14</tpc>
                        </Note>
                      </Chord>
                      <Tuplet><normalNotes>2</normalNotes><actualNotes>3</actualNotes><baseNote>eighth</baseNote></Tuplet>
                      <Chord><durationType>eighth</durationType><Note><pitch>69</pitch><tpc>17</tpc></Note></Chord>
                      <Chord><durationType>eighth</durationType><Note><pitch>71</pitch><tpc>19</tpc></Note></Chord>
                      <Chord><durationType>eighth</durationType><Note><pitch>72</pitch><tpc>14</tpc></Note></Chord>
                      <endTuplet/>
                      <Chord><durationType>128th</durationType><Note><pitch>74</pitch><tpc>16</tpc></Note></Chord>
                      <Rest><durationType>eighth</durationType></Rest>
                      <Marker><subtype>segno</subtype></Marker>
                      <Jump><text>D.S. al Fine</text><jumpTo>segno</jumpTo></Jump>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val doc = MuseScoreParser.parseMscx(mscx)
        val m1 = doc.parts[0].measures[0]
        val events = m1.voices[1]!!

        // Grace note = 0 tick & acciaccatura
        val grace = events[0] as ScoreEvent.NoteGroup
        assertEquals(GraceType.ACCIACCATURA, grace.graceType)
        assertEquals(0, grace.durationTicks)

        // Note 1: tie start, slur start, staccato, trill
        val n1 = events[1] as ScoreEvent.NoteGroup
        assertTrue(n1.notes[0].tieStart)
        assertFalse(n1.notes[0].tieStop)
        assertEquals("start", n1.slurs.firstOrNull()?.type)
        assertTrue(n1.articulations.contains("staccato"))
        assertTrue(n1.ornaments.contains("trill-mark"))

        // Note 2: tie stop (MS2 endSpanner), slur stop
        val n2 = events[2] as ScoreEvent.NoteGroup
        assertTrue(n2.notes[0].tieStop)
        assertEquals("stop", n2.slurs.firstOrNull()?.type)

        // Tuplet (triplet of eighths -> 160 ticks each, total 480 ticks = 1 quarter)
        val t1 = events[3] as ScoreEvent.NoteGroup
        val t3 = events[5] as ScoreEvent.NoteGroup
        assertEquals(160, t1.durationTicks)
        assertEquals(3, t1.tuplet?.actualNotes)
        assertEquals(2, t1.tuplet?.normalNotes)
        assertTrue(t1.tupletMarks.any { it.type == "start" })
        assertTrue(t3.tupletMarks.any { it.type == "stop" })

        // 128th preserved without fallback to "quarter"
        val fast128 = events[6] as ScoreEvent.NoteGroup
        assertEquals("128th", fast128.noteType)
        assertEquals(15, fast128.durationTicks)

        // Directions: mf, crescendo, segno, D.S. al Fine
        assertTrue(m1.directions.any { it.dynamic == "mf" })
        assertTrue(m1.directions.any { it.wedgeType == "crescendo" })
        assertTrue(m1.directions.any { it.markerType == "segno" })
        assertTrue(m1.directions.any { it.jumpSoundAttr == "dalsegno" })

        // Serialization checks: grace has NO <duration>, tuplet has <time-modification> + <notations><tuplet>
        val serialized = MusicXmlSerializer.serialize(doc)
        assertTrue(serialized.contains("""<grace slash="yes"/>"""))
        assertTrue(serialized.contains("""<time-modification>"""))
        assertTrue(serialized.contains("""<tuplet type="start" number="1"/>"""))
        assertTrue(serialized.contains("""<tuplet type="stop" number="1"/>"""))
        assertTrue(serialized.contains("""<dynamics><mf/></dynamics>"""))
        assertTrue(serialized.contains("""<wedge type="crescendo"/>"""))
        assertTrue(serialized.contains("""<segno/>"""))
        assertTrue(serialized.contains("""<sound dalsegno="yes"/>"""))
    }

    @Test
    fun `grace notes in musicXml have 0 duration tick and preserve measure rhythmic sum`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <part-list><score-part id="P1"><part-name>Trumpet</part-name></score-part></part-list>
              <part id="P1">
                <measure number="1">
                  <attributes>
                    <divisions>480</divisions>
                    <time><beats>4</beats><beat-type>4</beat-type></time>
                  </attributes>
                  <note><grace slash="yes"/><pitch><step>D</step><octave>5</octave></pitch><voice>1</voice><type>16th</type></note>
                  <note><pitch><step>C</step><octave>5</octave></pitch><duration>1920</duration><voice>1</voice><type>whole</type></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val doc = MusicXmlParser.parse(xml)
        val events = doc.parts[0].measures[0].voices[1]!!
        assertEquals(0, events[0].durationTicks)
        assertEquals(1920, events.sumOf { it.durationTicks })
    }

    @Test
    fun `part filter migrates system markers from hidden P1 to new first visible part without duplicating dynamics`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <part-list>
                <score-part id="P1"><part-name>Flute</part-name></score-part>
                <score-part id="P2"><part-name>Trumpet</part-name></score-part>
              </part-list>
              <part id="P1">
                <measure number="1">
                  <barline location="left"><repeat direction="forward"/></barline>
                  <direction placement="above"><direction-type><rehearsal>A</rehearsal></direction-type></direction>
                  <direction placement="above"><sound tempo="132"/></direction>
                  <direction placement="above"><direction-type><segno/></direction-type></direction>
                  <direction placement="below"><direction-type><dynamics><ff/></dynamics></direction-type></direction>
                  <note><pitch><step>C</step><octave>5</octave></pitch><duration>480</duration><voice>1</voice><type>quarter</type></note>
                  <barline location="right">
                    <ending number="1" type="stop"/>
                    <repeat direction="backward"/>
                  </barline>
                </measure>
              </part>
              <part id="P2">
                <measure number="1">
                  <direction placement="below"><direction-type><dynamics><mf/></dynamics></direction-type></direction>
                  <note><pitch><step>G</step><octave>4</octave></pitch><duration>480</duration><voice>1</voice><type>quarter</type></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val filtered = MusicXmlPartFilter.filter(xml, visiblePartIds = setOf("P2"))
        assertFalse(filtered.contains("""id="P1""""))
        assertTrue(filtered.contains("""id="P2""""))
        // System markers migrated from P1 to P2
        assertTrue(filtered.contains("""<repeat direction="forward"/>"""))
        assertTrue(filtered.contains("""<repeat direction="backward"/>"""))
        assertTrue(filtered.contains("""<ending number="1" type="stop"/>"""))
        assertTrue(filtered.contains("""<rehearsal>A</rehearsal>"""))
        assertTrue(filtered.contains("""tempo="132""""))
        assertTrue(filtered.contains("""<segno/>"""))
        // Trumpet keeps its own <mf/> and does NOT receive Flute's <ff/>
        assertTrue(filtered.contains("""<mf/>"""))
        assertFalse(filtered.contains("""<ff/>"""))
    }

    @Test
    fun `bagpipe profile exists and is auto-detected in InstrumentCatalog`() {
        val detected = InstrumentCatalog.autoDetectSourceInstrument("Cornemuse écossaise")
        assertEquals(InstrumentCatalog.BAGPIPE.id, detected.id)
        assertNotNull(InstrumentCatalog.findById("bagpipe"))
        assertNull(InstrumentCatalog.findById("nonexistent_instrument"))
    }
}
