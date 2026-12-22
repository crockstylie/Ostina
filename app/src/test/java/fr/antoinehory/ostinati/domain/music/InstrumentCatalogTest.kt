package fr.antoinehory.ostinati.domain.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentCatalogTest {

    @Test
    fun autoDetect_identifiesBrassWoodwindStringsAndVoices() {
        assertEquals(
            InstrumentCatalog.TUBA_C,
            InstrumentCatalog.autoDetectSourceInstrument("Tuba en Ut", "F", 4, 0, 58)
        )
        assertEquals(
            InstrumentCatalog.TUBA_BB_TREBLE,
            InstrumentCatalog.autoDetectSourceInstrument("Tuba Sib", "G", 2, -26, 58)
        )
        assertEquals(
            InstrumentCatalog.EUPHONIUM_BB_TREBLE,
            InstrumentCatalog.autoDetectSourceInstrument("Euphonium Bb", "G", 2, -14, 58)
        )
        assertEquals(
            InstrumentCatalog.EUPHONIUM_C_BASS,
            InstrumentCatalog.autoDetectSourceInstrument("Euphonium", "F", 4, 0, 58)
        )
        assertEquals(
            InstrumentCatalog.TRUMPET_BB,
            InstrumentCatalog.autoDetectSourceInstrument("Trumpet in Bb", "G", 2, -2, 56)
        )
        assertEquals(
            InstrumentCatalog.SAX_ALTO_EB,
            InstrumentCatalog.autoDetectSourceInstrument("Alto Saxophone", "G", 2, -9, 65)
        )
        assertEquals(
            InstrumentCatalog.HORN_F,
            InstrumentCatalog.autoDetectSourceInstrument("French Horn", "G", 2, -7, 60)
        )
        assertEquals(
            InstrumentCatalog.CELLO,
            InstrumentCatalog.autoDetectSourceInstrument("Violoncelle", "F", 4, 0, 42)
        )
        assertEquals(
            InstrumentCatalog.GUITAR,
            InstrumentCatalog.autoDetectSourceInstrument("Guitare", "G", 2, -12, 24)
        )
    }

    @Test
    fun autoDetect_fallsBackToTransposeAndClefWhenNameIsGeneric() {
        assertEquals(
            InstrumentCatalog.TRUMPET_BB,
            InstrumentCatalog.autoDetectSourceInstrument("Voice 1", "G", 2, -2, 0)
        )
        assertEquals(
            InstrumentCatalog.TROMBONE_C,
            InstrumentCatalog.autoDetectSourceInstrument("Part 2", "F", 4, 0, 0)
        )
        assertEquals(
            InstrumentCatalog.VIOLA,
            InstrumentCatalog.autoDetectSourceInstrument("Inner Part", "C", 3, 0, 0)
        )
    }

    @Test
    fun search_matchesFrenchAndEnglishKeywords() {
        val brass = InstrumentCatalog.search("euphonium")
        assertTrue(brass.contains(InstrumentCatalog.EUPHONIUM_BB_TREBLE))
        assertTrue(brass.contains(InstrumentCatalog.EUPHONIUM_C_BASS))

        val recorders = InstrumentCatalog.search("sopranino")
        assertEquals(listOf(InstrumentCatalog.RECORDER_SOPRANINO), recorders)

        val diato = InstrumentCatalog.search("diatonique")
        assertEquals(listOf(InstrumentCatalog.DIATONIC_ACCORDION), diato)
    }
}
