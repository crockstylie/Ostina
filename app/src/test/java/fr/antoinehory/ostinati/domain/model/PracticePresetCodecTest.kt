package fr.antoinehory.ostinati.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PracticePresetCodecTest {

    @Test
    fun decode_invalidJson_fallsBackToDefaults() {
        val decoded = PracticePresetCodec.decode("{not-valid-json")
        assertEquals(PracticePreset(), decoded)
    }

    @Test
    fun decode_clampsOutOfRangeValues() {
        val json = """
            {"zoomScale":5.0,"tempoRatio":0.01,"focusDuckDb":-99.0,"countInBars":9,"hiddenTrackIndices":[0,2]}
        """.trimIndent()
        val decoded = PracticePresetCodec.decode(json)
        assertEquals(1.80f, decoded.zoomScale, 0.001f)
        assertEquals(0.25f, decoded.tempoRatio, 0.001f)
        assertEquals(-24.0f, decoded.focusDuckDb, 0.001f)
        assertEquals(2, decoded.countInBars)
        assertEquals(setOf(0, 2), decoded.hiddenTrackIndices)
    }
}
