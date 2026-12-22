package fr.antoinehory.ostinati.domain.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TessituraReportTest {

    @Test
    fun analyze_computesComfortTenseOutOfRangeAndCriticalMeasures() {
        // Euphonium comfort = 46..70, extreme = 38..74
        val notes = listOf(
            1 to 48, // comfort
            2 to 55, // comfort
            3 to 42, // tense (below comfort)
            4 to 34  // out of range (below extreme)
        )
        val report = TessituraAnalyzer.analyze(notes, InstrumentCatalog.EUPHONIUM_BB_TREBLE)

        assertEquals(4, report.totalNotes)
        assertEquals(34, report.lowestConcertMidi)
        assertEquals(55, report.highestConcertMidi)
        assertEquals(50, report.comfortPercent)
        assertEquals(25, report.tensePercent)
        assertEquals(25, report.outOfRangePercent)
        assertEquals(2, report.notesBelowComfort)
        assertEquals(0, report.notesAboveComfort)
        assertEquals(listOf(3, 4), report.criticalMeasures)
        assertFalse(report.isComfortable)
        // Monter de +8va ramène 34->46, 42->54, 48->60, 55->67 : 100 % confort !
        assertEquals(1, report.recommendedOctaveShift)

        val shiftedReport = TessituraAnalyzer.analyze(
            concertNotes = notes,
            targetInstrument = InstrumentCatalog.EUPHONIUM_BB_TREBLE,
            appliedOctaveShift = 1
        )
        assertEquals(100, shiftedReport.comfortPercent)
        assertEquals(0, shiftedReport.outOfRangePercent)
        assertTrue(shiftedReport.isComfortable)
    }

    @Test
    fun analyze_recommendsMinus8vaWhenNotesAreTooHigh() {
        // Tuba comfort = 29..58, extreme = 24..62
        val highNotes = listOf(1 to 64, 2 to 67, 3 to 70)
        val report = TessituraAnalyzer.analyze(highNotes, InstrumentCatalog.TUBA_C)
        assertEquals(-1, report.recommendedOctaveShift)
        assertEquals(3, report.notesAboveComfort)
    }

    @Test
    fun analyze_emptyScoreReturnsFullComfort() {
        val report = TessituraAnalyzer.analyze(emptyList(), InstrumentCatalog.FLUTE_C)
        assertEquals(100, report.comfortPercent)
        assertEquals(0, report.recommendedOctaveShift)
        assertEquals("—", report.rangeLabel)
    }
}
