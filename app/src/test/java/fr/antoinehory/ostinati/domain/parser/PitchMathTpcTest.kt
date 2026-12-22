package fr.antoinehory.ostinati.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class PitchMathTpcTest {

    @Test
    fun `natural notes map accurately from TPC`() {
        assertEquals('C' to 0, PitchMathTpc.stepAndAlterFromTpc(14))
        assertEquals('G' to 0, PitchMathTpc.stepAndAlterFromTpc(15))
        assertEquals('D' to 0, PitchMathTpc.stepAndAlterFromTpc(16))
        assertEquals('F' to 0, PitchMathTpc.stepAndAlterFromTpc(13))
        assertEquals('B' to 0, PitchMathTpc.stepAndAlterFromTpc(19))
    }

    @Test
    fun `enharmonic spelling is preserved between C# and Db`() {
        val cSharp = PitchMathTpc.toPitchValue(midiPitch = 61, tpc = 21)
        val dFlat = PitchMathTpc.toPitchValue(midiPitch = 61, tpc = 9)

        assertEquals('C', cSharp.step)
        assertEquals(1, cSharp.alter)
        assertEquals(4, cSharp.octave)

        assertEquals('D', dFlat.step)
        assertEquals(-1, dFlat.alter)
        assertEquals(4, dFlat.octave)
    }

    @Test
    fun `edge octaves B#3 and Cb4 compute accurately`() {
        val bSharp = PitchMathTpc.toPitchValue(midiPitch = 60, tpc = 26)
        assertEquals('B', bSharp.step)
        assertEquals(1, bSharp.alter)
        assertEquals(3, bSharp.octave)

        val cFlat = PitchMathTpc.toPitchValue(midiPitch = 59, tpc = 7)
        assertEquals('C', cFlat.step)
        assertEquals(-1, cFlat.alter)
        assertEquals(4, cFlat.octave)
    }
}
