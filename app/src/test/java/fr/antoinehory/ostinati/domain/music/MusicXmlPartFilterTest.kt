package fr.antoinehory.ostinati.domain.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicXmlPartFilterTest {

    private val fourPartXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <score-partwise version="4.0">
          <part-list>
            <part-group type="start" number="1"><group-symbol>bracket</group-symbol></part-group>
            <score-part id="P1"><part-name>Soprano</part-name></score-part>
            <score-part id="P2"><part-name>Alto</part-name></score-part>
            <part-group type="stop" number="1"/>
            <score-part id="P3"><part-name>Tenor</part-name></score-part>
            <score-part id="P4"><part-name>Bass</part-name></score-part>
          </part-list>
          <part id="P1"><measure number="1"><note><pitch><step>C</step><octave>5</octave></pitch><duration>4</duration></note></measure></part>
          <part id="P2"><measure number="1"><note><pitch><step>E</step><octave>4</octave></pitch><duration>4</duration></note></measure></part>
          <part id="P3"><measure number="1"><note><pitch><step>G</step><octave>3</octave></pitch><duration>4</duration></note></measure></part>
          <part id="P4"><measure number="1"><note><pitch><step>C</step><octave>3</octave></pitch><duration>4</duration></note></measure></part>
        </score-partwise>
    """.trimIndent()

    private val pianoTwoStavesXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <score-partwise version="4.0">
          <part-list>
            <score-part id="P1"><part-name>Piano</part-name></score-part>
          </part-list>
          <part id="P1">
            <measure number="1">
              <attributes>
                <divisions>1</divisions>
                <staves>2</staves>
                <clef number="1"><sign>G</sign><line>2</line></clef>
                <clef number="2"><sign>F</sign><line>4</line></clef>
              </attributes>
              <note><pitch><step>C</step><octave>5</octave></pitch><duration>4</duration><staff>1</staff></note>
              <backup><duration>4</duration></backup>
              <note><pitch><step>C</step><octave>3</octave></pitch><duration>4</duration><staff>2</staff></note>
            </measure>
          </part>
        </score-partwise>
    """.trimIndent()

    @Test
    fun filter_singlePartOutOfFour_removesOthersAndEmptyGroup() {
        val filtered = MusicXmlPartFilter.filter(fourPartXml, visiblePartIds = setOf("P3"))
        assertTrue(filtered.contains("""id="P3""""))
        assertTrue(filtered.contains("Tenor"))
        assertFalse(filtered.contains("""id="P1""""))
        assertFalse(filtered.contains("""id="P2""""))
        assertFalse(filtered.contains("""id="P4""""))
        // Empty bracket around P1+P2 must be pruned
        assertFalse(filtered.contains("part-group"))
    }

    @Test
    fun filter_allPartsVisible_returnsOriginalReferenceUnchanged() {
        val result = MusicXmlPartFilter.filter(fourPartXml, visiblePartIds = setOf("P1", "P2", "P3", "P4"))
        assertSame(fourPartXml, result)
    }

    @Test
    fun filter_emptyVisibleSet_returnsOriginalSafely() {
        val result = MusicXmlPartFilter.filter(fourPartXml, visiblePartIds = emptySet())
        assertSame(fourPartXml, result)
    }

    @Test
    fun filter_pianoStaff1Only_removesStaff2AndBassClef() {
        val infos = MusicXmlPartFilter.inspectPartStaves(pianoTwoStavesXml)
        assertEquals(1, infos.size)
        assertEquals(2, infos[0].staffCount)

        val filtered = MusicXmlPartFilter.filter(
            xml = pianoTwoStavesXml,
            visiblePartIds = setOf("P1"),
            visibleStavesByPartId = mapOf("P1" to setOf(1))
        )
        assertTrue(filtered.contains("<step>C</step><octave>5</octave>"))
        assertFalse(filtered.contains("<step>C</step><octave>3</octave>"))
        assertTrue(filtered.contains("<sign>G</sign>"))
        assertFalse(filtered.contains("<sign>F</sign>"))
        assertFalse(filtered.contains("<staves>2</staves>"))
        assertFalse(filtered.contains("<backup>"))
    }

    @Test
    fun filter_pianoStaff2Only_keepsBassClefAndStaff2Notes() {
        val filtered = MusicXmlPartFilter.filter(
            xml = pianoTwoStavesXml,
            visiblePartIds = setOf("P1"),
            visibleStavesByPartId = mapOf("P1" to setOf(2))
        )
        assertTrue(filtered.contains("<step>C</step><octave>3</octave>"))
        assertFalse(filtered.contains("<step>C</step><octave>5</octave>"))
        assertTrue(filtered.contains("<sign>F</sign>"))
        assertFalse(filtered.contains("<sign>G</sign>"))
        assertFalse(filtered.contains("<staves>2</staves>"))
    }
}
